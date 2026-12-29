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
package com.shub39.rush.shared.ui.session

import com.shub39.rush.shared.core.Result
import com.shub39.rush.shared.core.SourceError
import com.shub39.rush.shared.core.dataclasses.SearchResult
import com.shub39.rush.shared.core.dataclasses.SongUi
import com.shub39.rush.shared.core.enums.Sources
import com.shub39.rush.shared.core.interfaces.CorrectionSearchResult
import com.shub39.rush.shared.core.interfaces.PaletteGenerator
import com.shub39.rush.shared.core.interfaces.SongRepository
import com.shub39.rush.shared.ui.errorStringRes
import com.shub39.rush.shared.ui.lyrics.breakLyrics
import com.shub39.rush.shared.ui.lyrics.toSongUi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.koin.core.annotation.Single

/**
 * The single owner of the song the app is currently showing.
 *
 * Every screen (lyrics, saved, share) reads [state] instead of keeping its own copy, so there is
 * exactly one place that decides what "the loaded song" means. Runs on an application scoped
 * coroutine scope so a load survives navigation.
 */
@Single
class SessionController(
    private val repo: SongRepository,
    private val paletteGenerator: PaletteGenerator,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(SessionState())
    val state: StateFlow<SessionState> = _state.asStateFlow()

    private val loadMutex = Mutex()
    private var requestId = 0L

    /**
     * Loads a song that already lives in the local database, without touching the network.
     *
     * @return `true` when the song was loaded and is now in [state].
     */
    suspend fun loadSaved(id: Long, autoSync: Boolean = false, silent: Boolean = false): Boolean =
        loadMutex.withLock {
            val request = beginLoad(loadingLabel = "", silent = silent)

            val song =
                try {
                    repo.getSong(id).toSongUi()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failLoad(request, SourceError.Data.UNKNOWN, e.message)
                    return@withLock false
                }

            // A song saved when every provider missed (or before a provider
            // existed) has no lyrics at all; serving it from cache forever
            // showed a blank page even though lyrics are available now.
            // Refetch once instead.
            if (!song.hasAnyLyrics()) {
                val refetched =
                    repo.fetchSong(
                        SearchResult(
                            id = song.id,
                            title = song.title,
                            artist = song.artists,
                            album = song.album,
                            artUrl = song.artUrl ?: "",
                            url = song.sourceUrl,
                        )
                    )
                if (refetched is Result.Success) {
                    succeedLoad(request, refetched.data.toSongUi(), autoSync)
                    return@withLock true
                }
                if (refetched is Result.Error && refetched.error is SourceError.Network) {
                    failLoad(request, refetched.error, refetched.message)
                    return@withLock false
                }
            }

            succeedLoad(request, song, autoSync)
            true
        }

    /**
     * Fetches a search result from the network and stores it locally.
     *
     * @return `true` when the song was loaded and is now in [state].
     */
    suspend fun loadRemote(
        result: SearchResult,
        autoSync: Boolean = false,
        silent: Boolean = false,
    ): Boolean =
        loadMutex.withLock {
            val request = beginLoad("${result.title} - ${result.artist}", silent = silent)

            when (val fetched = repo.fetchSong(result)) {
                is Result.Error -> {
                    failLoad(request, fetched.error, fetched.message)
                    return@withLock false
                }

                is Result.Success -> {
                    val song = fetched.data.toSongUi()

                    succeedLoad(request, song, autoSync)

                    return@withLock true
                }
            }
        }

    /** Re-downloads the Genius lyrics of the loaded song. */
    fun refreshGenius(id: Long) {
        scope.launch {
            _state.update { it.copy(geniusLoading = true, geniusError = null) }

            when (val result = repo.updateGenius(id)) {
                is Result.Error ->
                    _state.update {
                        it.copy(
                            geniusLoading = false,
                            geniusError = SessionError(errorStringRes(result.error), result.message),
                        )
                    }

                is Result.Success ->
                    _state.update { current ->
                        current.copy(
                            geniusLoading = false,
                            geniusError = null,
                            song = current.song?.copy(geniusLyrics = breakLyrics(result.data)),
                        )
                    }
            }
        }
    }

    /** Replaces the plain/synced lyrics of a saved song with a user picked correction. */
    fun correctLyrics(id: Long, searchResult: CorrectionSearchResult) {
        scope.launch {
            repo.correctLyrics(id, searchResult)

            val song = repo.getSong(id).toSongUi()
            val syncedAvailable = song.hasSyncedLyrics()

            _state.update {
                it.copy(
                    song = song,
                    error = null,
                    source = Sources.LRCLIB,
                    // Picking a synced correction must switch to the synced
                    // view; otherwise a song with no plain lyrics keeps
                    // showing the empty LRCLIB state after saving.
                    sync =
                        when (searchResult) {
                            is CorrectionSearchResult.PlainLyricsSearchResult -> false
                            is CorrectionSearchResult.LineSyncedLyricsSearchResult,
                            is CorrectionSearchResult.SyllableSyncedLyricsSearchResult ->
                                syncedAvailable
                        },
                    syncedAvailable = syncedAvailable,
                    selectedLines = emptyMap(),
                )
            }
        }
    }

    /**
     * For a loaded song without syllable lyrics, looks for TTML in the
     * background and swaps it in when found, so syllable sync applies by
     * default even for songs saved before it existed.
     */
    private val artworkCheckedIds = mutableSetOf<Long>()

    /** Fills in missing artwork; runs whether or not syllable lyrics exist. */
    fun ensureArtwork(id: Long, title: String, artist: String) {
        if (id in artworkCheckedIds) return
        artworkCheckedIds += id
        scope.launch {
            repo.ensureArtwork(id, title, artist)?.let { artUrl ->
                if (_state.value.song?.id == id) {
                    _state.update { current ->
                        current.copy(song = current.song?.copy(artUrl = artUrl))
                    }
                }
            }
        }
    }

    fun ensureSyllableLyrics(id: Long, title: String, artist: String, album: String?) {
        scope.launch {
            val found = repo.ensureSyllableLyrics(id, title, artist, album)
            if (!found) return@launch
            if (_state.value.song?.id != id) return@launch
            val song = repo.getSong(id).toSongUi()
            val syncedAvailable = song.hasSyncedLyrics()
            _state.update {
                it.copy(
                    song = song,
                    error = null,
                    source =
                        if (song.lyrics.isNotEmpty() || syncedAvailable) Sources.LRCLIB
                        else it.source,
                    sync = it.sync || (song.lyrics.isEmpty() && syncedAvailable),
                    syncedAvailable = syncedAvailable,
                )
            }
        }
    }

    fun selectSource(source: Sources) {
        _state.update { it.copy(source = source, selectedLines = emptyMap()) }
    }

    fun setSync(sync: Boolean) {
        _state.update { it.copy(sync = sync) }
    }

    fun setSelectedLines(lines: Map<Int, String>) {
        _state.update { it.copy(selectedLines = lines) }
    }

    fun updateExtractedColors(url: String) {
        scope.launch(Dispatchers.Default) {
            val colors = paletteGenerator.generatePaletteFromUrl(url)

            _state.update { it.copy(extractedColors = colors) }
        }
    }

    private fun beginLoad(loadingLabel: String, silent: Boolean): Long {
        this.requestId += 1

        _state.update {
            it.copy(
                // Auto mode already shows its own searching chip; a second
                // full-screen loading state right after it reads as the
                // search running twice.
                isLoading = !silent,
                loadingLabel = loadingLabel,
                error = null,
                selectedLines = emptyMap(),
            )
        }

        return this.requestId
    }

    private fun succeedLoad(request: Long, song: SongUi, autoSync: Boolean) {
        if (request != requestId) return

        val syncedAvailable = song.hasSyncedLyrics()
        _state.update {
            it.copy(
                song = song,
                isLoading = false,
                loadingLabel = "",
                error = null,
                source =
                    if (song.lyrics.isNotEmpty() || syncedAvailable) Sources.LRCLIB
                    else Sources.GENIUS,
                syncedAvailable = syncedAvailable,
                // With no plain lyrics there is nothing for the plain view
                // to show, so fall through to synced lyrics even when the
                // song was opened manually instead of via now playing.
                sync = syncedAvailable && (autoSync || song.lyrics.isEmpty()),
                selectedLines = emptyMap(),
            )
        }
    }

    private fun failLoad(request: Long, error: SourceError, debug: String?) {
        if (request != requestId) return

        _state.update {
            it.copy(
                isLoading = false,
                loadingLabel = "",
                error = SessionError(errorStringRes(error), debug),
            )
        }
    }
}

private fun SongUi.hasSyncedLyrics(): Boolean =
    syncedLyrics?.any { it.text.isNotBlank() } == true ||
        ttmlLyrics?.any { it.words.isNotEmpty() || it.text.isNotBlank() } == true

private fun SongUi.hasAnyLyrics(): Boolean =
    lyrics.any { it.value.isNotBlank() } ||
        geniusLyrics?.any { it.value.isNotBlank() } == true ||
        hasSyncedLyrics()
