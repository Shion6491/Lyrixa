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

    suspend fun fetchCanvasUrl(title: String, artist: String, album: String?): String? =
        providerCall {
            val response =
                client.get("https://canvas.auramusic.site/api/canvas") {
                    header(HttpHeaders.UserAgent, PROVIDER_USER_AGENT)
                    parameter("song", getMainTitle(title))
                    parameter("artist", getMainArtist(artist))
                    if (!album.isNullOrBlank()) parameter("album", album)
                }
            if (!response.status.isSuccess()) return@providerCall null
            val root = providerJson.parseToJsonElement(response.bodyAsText()).jsonObject
            val url = root.string("canvasUrl") ?: root.string("url")
            url?.takeIf { isSpotifyCanvasUrl(it) }
        }

    companion object {
        fun isSpotifyCanvasUrl(url: String): Boolean {
            if (!url.startsWith("https://")) return false
            val host = url.removePrefix("https://").substringBefore('/').substringBefore(':')
            val path = url.substringBefore('?').substringBefore('#')
            return (host == "scdn.co" || host.endsWith(".scdn.co")) &&
                path.endsWith(".mp4", ignoreCase = true)
        }
    }
}
