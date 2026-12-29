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

import com.shub39.rush.shared.core.enums.Sources
import com.shub39.rush.shared.core.getMainArtist
import com.shub39.rush.shared.core.getMainTitle
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import org.koin.core.annotation.Single

/**
 * YouTube captions — timed captions matched to a searched video, no API key.
 * Searches youtube.com/results for the first video id, then reads
 * `youtube.com/api/timedtext?v=<id>&lang=<ja|en>&fmt=json3`.
 * Fragile by nature (consent walls / bot checks / auto-captions); failures fall through.
 */
@Single
class YouTubeCaptionsApi : LyricsProviderClient {
    override val source = Sources.YOUTUBE_CAPTIONS
    private val client by lazy { providerHttpClient() }

    override suspend fun fetch(title: String, artist: String, album: String?): ProviderLyrics? =
        providerCall {
            val query = "${getMainArtist(artist)} ${getMainTitle(title)} lyrics"
            val searchPage = client.get("https://www.youtube.com/results") {
                header(HttpHeaders.UserAgent, BROWSER_USER_AGENT)
                header(HttpHeaders.AcceptLanguage, "ja,en;q=0.8")
                parameter("search_query", query)
            }
            if (!searchPage.status.isSuccess()) return@providerCall null
            val videoId = VIDEO_ID_REGEX.find(searchPage.bodyAsText())?.groupValues?.get(1)
                ?: return@providerCall null
            for (lang in listOf("ja", "en")) {
                val captions = client.get("https://www.youtube.com/api/timedtext") {
                    header(HttpHeaders.UserAgent, BROWSER_USER_AGENT)
                    parameter("v", videoId)
                    parameter("lang", lang)
                    parameter("fmt", "json3")
                }
                if (!captions.status.isSuccess()) continue
                val lrc = LyricsFormat.youtubeJson3ToLrc(captions.bodyAsText()) ?: continue
                return@providerCall ProviderLyrics(
                    source = source,
                    plainLyrics = LyricsFormat.lrcToPlain(lrc),
                    syncedLyrics = lrc,
                    attribution = "Captions from YouTube (https://www.youtube.com/watch?v=$videoId)",
                )
            }
            null
        }

    companion object {
        const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/126.0 Mobile Safari/537.36"
        val VIDEO_ID_REGEX = Regex(""""videoId":"([A-Za-z0-9_-]{11})"""")
    }
}
