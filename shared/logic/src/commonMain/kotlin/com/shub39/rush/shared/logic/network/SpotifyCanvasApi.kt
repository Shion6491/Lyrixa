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

import com.shub39.rush.shared.core.getMainArtist
import com.shub39.rush.shared.core.getMainTitle
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.coroutines.delay
import kotlinx.serialization.json.jsonObject
import org.koin.core.annotation.Single

/**
 * Spotify Canvas lookup through the public AuraMusic canvas service
 * (https://canvas.auramusic.site), which resolves a song to its Canvas video.
 * Only the title, artist and album are sent. The returned URL is accepted only
 * when it is an HTTPS MP4 on Spotify's CDN.
 */
@Single
class SpotifyCanvasApi {
    private val client by lazy { providerHttpClient() }

    suspend fun fetchCanvasUrl(title: String, artist: String, album: String?): String? {
        // The resolver is picky about metadata, so retry with looser variants:
        // full title/artist, main title/artist, then without the album.
        // "前島麻由 (Mayu Maeshima)" style metadata: Spotify usually lists
        // the latin name, so try the parenthetical as an artist variant too.
        val parenthetical =
            Regex("""[\(\uff08]([^\)\uff09]+)[\)\uff09]""").find(artist)?.groupValues?.get(1)?.trim()
        val attempts =
            listOf(
                    Triple(title, artist, album),
                    Triple(getMainTitle(title), getMainArtist(artist), album),
                    Triple(getMainTitle(title), getMainArtist(artist), null),
                    Triple(title, getMainArtist(artist), null),
                    Triple(getMainTitle(title), parenthetical ?: artist, null),
                    Triple(title, parenthetical ?: artist, null),
                )
                .distinct()
        // Two rounds: the second only runs when the first hit a transient
        // failure (timeout / 5xx), not when the service definitively
        // answered "no canvas" (404) for every variant.
        var pending = attempts
        repeat(2) { round ->
            val failedTransiently = mutableListOf<Triple<String, String, String?>>()
            for ((song, singer, record) in pending) {
                var sawResponse = false
                val url = providerCall {
                    val response =
                        client.get("https://canvas.auramusic.site/api/canvas") {
                            header(HttpHeaders.UserAgent, PROVIDER_USER_AGENT)
                            parameter("song", song)
                            parameter("artist", singer)
                            if (!record.isNullOrBlank()) parameter("album", record)
                        }
                    sawResponse = true
                    if (!response.status.isSuccess()) {
                        if (response.status.value >= 500) {
                            failedTransiently += Triple(song, singer, record)
                        }
                        return@providerCall null
                    }
                    val root = providerJson.parseToJsonElement(response.bodyAsText()).jsonObject
                    val found = root.string("canvasUrl") ?: root.string("url")
                    found?.takeIf { isSpotifyCanvasUrl(it) }
                }
                if (!sawResponse) failedTransiently += Triple(song, singer, record)
                if (url != null) return url
            }
            // Retry only the variants that actually failed transiently,
            // not the whole pattern list.
            if (failedTransiently.isEmpty() || round == 1) return null
            pending = failedTransiently.distinct()
            delay(3_000)
        }
        return null
    }

    companion object {
        fun isSpotifyCanvasUrl(url: String): Boolean {
            // Parse properly: string splitting let
            // "https://evil.com@scdn.co/a.mp4" pass the host check.
            val parsed = runCatching { io.ktor.http.Url(url) }.getOrNull() ?: return false
            val host = parsed.host.lowercase()
            return parsed.protocol.name == "https" &&
                (host == "scdn.co" || host.endsWith(".scdn.co")) &&
                parsed.encodedPath.endsWith(".mp4", ignoreCase = true)
        }
    }
}
