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
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.jsonObject
import org.koin.core.annotation.Single

/**
 * LyricsPlus — syllable timings on community mirrors.
 * `GET {mirror}/v1/ttml/get?title=&artist=&album=&duration=` returns JSON with `ttml`
 * and `selectedSongMetadata`; metadata is checked to reject wrong-song matches.
 */
@Single
class LyricsPlusApi : LyricsProviderClient {
    override val source = Sources.LYRICS_PLUS
    private val client by lazy { providerHttpClient() }

    override suspend fun fetch(title: String, artist: String, album: String?): ProviderLyrics? =
        coroutineScope {
            // Mirrors in parallel, picked in mirror order. Sequentially, five
            // dead mirrors meant five stacked request timeouts.
            val deferreds =
                MIRRORS.map { mirror -> async { fetchFromMirror(mirror, title, artist, album) } }
            var result: ProviderLyrics? = null
            val remaining = deferreds.toMutableList()
            while (remaining.isNotEmpty() && result == null) {
                val done =
                    kotlinx.coroutines.selects.select {
                        remaining.forEach { d -> d.onAwait { d to it } }
                    }
                remaining.remove(done.first)
                result = done.second
            }
            deferreds.forEach { it.cancel() }
            result
        }

    private suspend fun fetchFromMirror(
        mirror: String,
        title: String,
        artist: String,
        album: String?,
    ): ProviderLyrics? = providerCall {
        val response = client.get("$mirror/v1/ttml/get") {
            header(HttpHeaders.UserAgent, PROVIDER_USER_AGENT)
            parameter("title", getMainTitle(title))
            parameter("artist", getMainArtist(artist))
            album?.takeIf { it.isNotBlank() }?.let { parameter("album", it) }
        }
        if (!response.status.isSuccess()) return@providerCall null
        val root = providerJson.parseToJsonElement(response.bodyAsText()).jsonObject
        val metadata = root.obj("processingTime")?.obj("selectedSongMetadata")
        if (metadata != null &&
            !LyricsFormat.matches(title, artist, metadata.string("title"), metadata.string("artist"))
        ) {
            return@providerCall null
        }
        val ttml = root.string("ttml")?.trim()?.takeIf { LyricsFormat.isTtml(it) }
            ?: return@providerCall null
        ProviderLyrics(
            source = source,
            plainLyrics = LyricsFormat.ttmlToPlain(ttml),
            ttmlLyrics = ttml,
            attribution = "Lyrics from LyricsPlus",
        )
    }

    companion object {
        val MIRRORS = listOf(
            "https://lyricsplus.binimum.org",
            "https://lyricsplus.prjktla.my.id",
        )
    }
}
