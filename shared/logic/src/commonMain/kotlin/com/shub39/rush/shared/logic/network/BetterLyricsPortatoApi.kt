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
import kotlinx.serialization.json.jsonObject
import org.koin.core.annotation.Single

/**
 * BetterLyrics Portato — QQ Music karaoke (QRC) timings served through the BetterLyrics
 * API at `GET https://api.betterlyrics.org/qq/getLyrics?s=&a=`. No direct QQ client.
 * QRC is converted to line-synced LRC for storage.
 */
@Single
class BetterLyricsPortatoApi : LyricsProviderClient {
    override val source = Sources.BETTER_LYRICS_PORTATO
    private val client by lazy { providerHttpClient() }

    override suspend fun fetch(title: String, artist: String, album: String?): ProviderLyrics? =
        providerCall {
            val response = client.get("https://api.betterlyrics.org/qq/getLyrics") {
                header(HttpHeaders.UserAgent, PROVIDER_USER_AGENT)
                parameter("s", getMainTitle(title))
                parameter("a", getMainArtist(artist))
                album?.takeIf { it.isNotBlank() }?.let { parameter("al", it) }
            }
            if (!response.status.isSuccess()) return@providerCall null
            val body = response.bodyAsText().trim()
            val qrc = extractLyricsText(body) ?: return@providerCall null
            val lrc = LyricsFormat.qrcToLrc(qrc)
                ?: qrc.takeIf { LyricsFormat.isLrc(it) }
                ?: return@providerCall null
            ProviderLyrics(
                source = source,
                plainLyrics = LyricsFormat.lrcToPlain(lrc),
                syncedLyrics = lrc,
                attribution = "Lyrics from BetterLyrics Portato",
            )
        }

    companion object {
        fun extractLyricsText(body: String): String? {
            if (body.startsWith("[")) return body
            val root = runCatching { providerJson.parseToJsonElement(body).jsonObject }.getOrNull()
                ?: return null
            return root.string("lyrics") ?: root.obj("data")?.string("lyrics")
        }
    }
}
