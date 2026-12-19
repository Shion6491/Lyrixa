/*
 * Copyright (C) 2026  Shubham Gorai
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package com.shub39.rush.shared.ui.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.shub39.rush.shared.core.Result
import com.shub39.rush.shared.core.SourceError
import com.shub39.rush.shared.core.interfaces.SongRepository
import com.shub39.rush.shared.ui.errorStringRes
import com.shub39.rush.shared.ui.searchsheet.SearchSheetAction
import com.shub39.rush.shared.ui.searchsheet.SearchSheetState
import com.shub39.rush.shared.ui.searchsheet.toSearchResult
import com.shub39.rush.shared.ui.session.SessionController
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.koin.core.annotation.KoinViewModel
import org.koin.core.annotation.Provided

/**
 * The search sheet: query in, results out. It no longer knows anything about rush mode, playback or
 * loading lyrics — picking a result delegates to [SessionController].
 */
@KoinViewModel
class SearchVM(
    private val sessionController: SessionController,
    @Provided private val repo: SongRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(SearchSheetState())
    val state = _state

    /**
     * The one in-flight (or debouncing) search. Managed manually instead of a query StateFlow:
     * a StateFlow swallows re-submitting the same query, and one thrown exception used to kill
     * the collector so every later keystroke searched nothing.
     */
    private var searchJob: Job? = null

    fun onAction(action: SearchSheetAction) {
        when (action) {
            is SearchSheetAction.OnQueryChange -> {
                _state.update { it.copy(searchQuery = action.query) }
                searchJob?.cancel()
                searchJob =
                    viewModelScope.launch {
                        delay(SEARCH_DEBOUNCE)
                        search(action.query.trim(), force = false)
                    }
            }

            SearchSheetAction.OnSearchSubmit -> {
                searchJob?.cancel()
                searchJob =
                    viewModelScope.launch { search(_state.value.searchQuery.trim(), force = true) }
            }

            is SearchSheetAction.OnSavedCardClicked ->
                viewModelScope.launch { sessionController.loadSaved(action.id) }

            is SearchSheetAction.OnResultClicked ->
                viewModelScope.launch { sessionController.loadRemote(action.result) }
        }
    }

    private suspend fun search(searchQuery: String, force: Boolean) {
        // Blank queries show nothing; automatic search also waits for 2+ chars so a single
        // keystroke does not fire the full provider fan-out. Explicit submit always runs.
        if (searchQuery.isBlank() || (!force && searchQuery.length < MIN_QUERY_LENGTH)) {
            _state.update {
                it.copy(
                    savedResults = emptyList(),
                    remoteResults = emptyList(),
                    isSearching = false,
                    error = null,
                )
            }

            return
        }

        _state.update { it.copy(isSearching = true, error = null) }

        try {
            _state.update { it.copy(savedResults = localResults(searchQuery)) }

            when (val result = repo.searchGenius(searchQuery)) {
                is Result.Error ->
                    _state.update {
                        it.copy(isSearching = false, error = errorStringRes(result.error))
                    }

                is Result.Success ->
                    _state.update {
                        it.copy(isSearching = false, remoteResults = result.data, error = null)
                    }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update {
                it.copy(
                    isSearching = false,
                    error = errorStringRes(SourceError.Data.UNKNOWN),
                )
            }
        }
    }

    private suspend fun localResults(searchQuery: String) =
        repo.getSong(searchQuery).map { it.toSearchResult() }

    private companion object {
        val SEARCH_DEBOUNCE = 500.milliseconds
        const val MIN_QUERY_LENGTH = 2
    }
}
