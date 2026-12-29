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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.koin.core.annotation.Single

/**
 * BiniLyrics — Apple Music TTML matched on the recording.
 * Lookup: `GET https://lyrics-api.binimum.org/?track=&artist=&album=&duration=`
 * returns results with `lyricsUrl` (TTML), `timing_type`, and track metadata.
 */
@Single
class BiniLyricsApi : LyricsProviderClient {
    override val source = Sources.BINI_LYRICS
    private val client by lazy { providerHttpClient() }

    override suspend fun fetch(title: String, artist: String, album: String?): ProviderLyrics? =
        providerCall {
            val lookup = client.get("https://lyrics-api.binimum.org/") {
                header(HttpHeaders.UserAgent, PROVIDER_USER_AGENT)
                parameter("track", getMainTitle(title))
                parameter("artist", getMainArtist(artist))
                album?.takeIf { it.isNotBlank() }?.let { parameter("album", it) }
            }
            if (!lookup.status.isSuccess()) return@providerCall null
            val results = providerJson.parseToJsonElement(lookup.bodyAsText()).jsonObject
                .array("results") ?: return@providerCall null
            val match = results.mapNotNull { it as? JsonObject }
                .filter {
                    LyricsFormat.matches(
                        title, artist,
                        it.string("track_name"), it.string("artist_name"),
                    )
                }
                .sortedByDescending { it.string("timing_type") == "word" }
                .firstOrNull() ?: return@providerCall null
            val url = match.string("lyricsUrl")?.takeIf { it.startsWith("https://") }
                ?: return@providerCall null
            val ttmlResponse = client.get(url) {
                header(HttpHeaders.UserAgent, PROVIDER_USER_AGENT)
            }
            if (!ttmlResponse.status.isSuccess()) return@providerCall null
            val ttml = ttmlResponse.bodyAsText().trim()
            if (!LyricsFormat.isTtml(ttml)) return@providerCall null
            ProviderLyrics(
                source = source,
                plainLyrics = LyricsFormat.ttmlToPlain(ttml),
                ttmlLyrics = ttml,
                attribution = "Lyrics from BiniLyrics",
            )
        }
}
