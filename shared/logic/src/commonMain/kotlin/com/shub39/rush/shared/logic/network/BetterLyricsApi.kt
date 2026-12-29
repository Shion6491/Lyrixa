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
 * BetterLyrics — syllable TTML via `GET https://api.betterlyrics.org/getLyrics?s=&a=&al=&d=`.
 * Cached songs are served without a key; uncached queries currently require an
 * `X-API-Key` the service is not issuing, so misses simply fall through the chain.
 */
@Single
class BetterLyricsApi : LyricsProviderClient {
    override val source = Sources.BETTER_LYRICS
    private val client by lazy { providerHttpClient() }

    override suspend fun fetch(title: String, artist: String, album: String?): ProviderLyrics? =
        providerCall {
            val response = client.get("https://api.betterlyrics.org/getLyrics") {
                header(HttpHeaders.UserAgent, PROVIDER_USER_AGENT)
                parameter("s", getMainTitle(title))
                parameter("a", getMainArtist(artist))
                album?.takeIf { it.isNotBlank() }?.let { parameter("al", it) }
            }
            if (!response.status.isSuccess()) return@providerCall null
            val body = response.bodyAsText().trim()
            val ttml = extractTtml(body) ?: return@providerCall null
            ProviderLyrics(
                source = source,
                plainLyrics = LyricsFormat.ttmlToPlain(ttml),
                ttmlLyrics = ttml,
                attribution = "Lyrics from BetterLyrics",
            )
        }

    companion object {
        /** The API returns raw TTML or JSON wrapping it in a `ttml`/`lyrics` field. */
        fun extractTtml(body: String): String? {
            if (LyricsFormat.isTtml(body)) return body
            val root = runCatching { providerJson.parseToJsonElement(body).jsonObject }.getOrNull()
                ?: return null
            val candidate = root.string("ttml") ?: root.string("lyrics")
                ?: root.obj("data")?.string("ttml") ?: root.obj("data")?.string("lyrics")
            return candidate?.trim()?.takeIf { LyricsFormat.isTtml(it) }
        }
    }
}
