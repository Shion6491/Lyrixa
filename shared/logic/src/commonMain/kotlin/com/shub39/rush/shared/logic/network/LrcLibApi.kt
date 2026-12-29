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
package com.shub39.rush.shared.logic.network

import com.shub39.rush.shared.core.Result
import com.shub39.rush.shared.core.SourceError
import com.shub39.rush.shared.core.getMainArtist
import com.shub39.rush.shared.core.getMainTitle
import com.shub39.rush.shared.logic.network.dto.lrclib.LrcGetDto
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.http.HttpHeaders
import io.ktor.serialization.kotlinx.json.json
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import org.koin.core.annotation.Single

@Single
class LrcLibApi {
    private val client by lazy {
        HttpClient {
            install(ContentNegotiation) {
                json(
                    Json {
                        isLenient = true
                        ignoreUnknownKeys = true
                    }
                )
            }

            install(HttpTimeout) {
                socketTimeoutMillis = 10_000
                requestTimeoutMillis = 10_000
                connectTimeoutMillis = 10_000
            }

            defaultRequest {
                url("https://lrclib.net")
                header(HttpHeaders.UserAgent, "Lyrixa (https://github.com/Shion6491/Lyrixa)")
            }

            expectSuccess = true
        }.withCooldown()
    }

    /**
     * The best record for a track: LRCLIB's exact lookup by length first, then search. An error
     * means LRCLIB could not be asked, so the caller must not read it as "this song has none".
     */
    suspend fun getLrcLyrics(
        trackName: String,
        artistName: String,
        durationMs: Long? = null,
    ): Result<LrcGetDto?, SourceError> {
        val seconds = durationMs?.let { (it + 500) / 1000 }?.takeIf { it in 1..3600 }
        if (seconds != null) {
            val exact = runCatching {
                    client
                        .get("/api/get") {
                            parameter("track_name", getMainTitle(trackName))
                            parameter("artist_name", getMainArtist(artistName))
                            parameter("duration", seconds)
                        }
                        .body<LrcGetDto>()
                }
                .onFailure { if (it is CancellationException) throw it }
                .getOrNull()
            if (!exact?.syncedLyrics.isNullOrBlank()) return Result.Success(exact)
        }
        return when (val result = searchLrcLyrics(trackName, artistName)) {
            is Result.Success -> Result.Success(bestRecord(result.data, seconds))
            is Result.Error ->
                if (result.error == SourceError.Data.NO_RESULTS) Result.Success(null)
                else Result.Error(result.error, result.message)
        }
    }

    suspend fun searchLrcLyrics(
        trackName: String,
        artistName: String,
        albumName: String? = null,
    ): Result<List<LrcGetDto>, SourceError> {
        val cleanedTitle = getMainTitle(trackName)
        val cleanedArtist = getMainArtist(artistName)
        var failure: Throwable? = null

        suspend fun query(
            track: String? = null,
            artist: String? = null,
            album: String? = null,
            q: String? = null,
        ): List<LrcGetDto> =
            runCatching { queryLyricsWithParams(track, artist, album, q) }
                .onFailure {
                    if (it is CancellationException) throw it
                    failure = it
                }
                .getOrDefault(emptyList())
                .filter { !it.syncedLyrics.isNullOrBlank() || !it.plainLyrics.isNullOrBlank() }

        // Strategy 1: Search with cleaned title and artist
        var results = query(track = cleanedTitle, artist = cleanedArtist, album = albumName)

        // Strategy 2: Use q parameter with combined search
        if (results.isEmpty()) results = query(q = "$cleanedArtist $cleanedTitle")

        // Strategy 3: Try original title if different from cleaned
        if (results.isEmpty() && cleanedTitle != trackName.trim()) {
            results = query(track = trackName.trim(), artist = artistName.trim())
        }

        if (results.isNotEmpty()) return Result.Success(results)

        val cause = failure ?: return Result.Error(SourceError.Data.NO_RESULTS)
        val offline = cause::class.simpleName.orEmpty().let {
            it.contains("UnknownHost") || it.contains("UnresolvedAddress")
        }
        return Result.Error(
            if (offline) SourceError.Network.NO_INTERNET else SourceError.Network.REQUEST_FAILED,
            "LRCLIB: ${cause.message}",
        )
    }

    private suspend fun queryLyricsWithParams(
        trackName: String?,
        artistName: String?,
        albumName: String?,
        query: String?,
    ): List<LrcGetDto> =
        client
            .get("/api/search") {
                if (query != null) parameter("q", query)
                if (trackName != null) parameter("track_name", trackName)
                if (artistName != null) parameter("artist_name", artistName)
                if (albumName != null) parameter("album_name", albumName)
            }
            .body<List<LrcGetDto>>()
}

/**
 * Picks among search hits. With a known length, a record within two seconds beats one that is not,
 * since another length is usually another edit. Then synced beats plain; otherwise LRCLIB's order.
 */
internal fun bestRecord(records: List<LrcGetDto>, seconds: Long?): LrcGetDto? =
    records.sortedWith(
            compareByDescending<LrcGetDto> {
                    seconds != null && it.duration != null && abs(it.duration - seconds) <= 2.0
                }
                .thenByDescending { !it.syncedLyrics.isNullOrBlank() }
        )
        .firstOrNull()
