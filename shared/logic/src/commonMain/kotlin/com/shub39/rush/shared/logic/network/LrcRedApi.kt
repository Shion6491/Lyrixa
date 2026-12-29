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
 * lrc.red — Apple Music timings by recording.
 * Search: `GET https://lrc.red/search.json?q=<title artist>`, then
 * `GET https://lrc.red/s/{isrc}.ttml`. An identifying User-Agent is required by their terms,
 * and displayed lyrics must credit lrc.red.
 */
@Single
class LrcRedApi : LyricsProviderClient {
    override val source = Sources.LRC_RED
    private val client by lazy { providerHttpClient() }

    override suspend fun fetch(title: String, artist: String, album: String?): ProviderLyrics? =
        providerCall {
            val query = "${getMainTitle(title)} ${getMainArtist(artist)}".trim()
            val search = client.get("https://lrc.red/search.json") {
                header(HttpHeaders.UserAgent, PROVIDER_USER_AGENT)
                parameter("q", query)
            }
            if (!search.status.isSuccess()) return@providerCall null
            val hits = providerJson.parseToJsonElement(search.bodyAsText()).jsonObject
                .array("hits") ?: return@providerCall null
            val hit = hits.mapNotNull { it as? JsonObject }.firstOrNull { candidate ->
                val isrc = candidate.string("isrc")
                !isrc.isNullOrBlank() &&
                    LyricsFormat.matches(title, artist, candidate.string("title"), candidate.string("artist"))
            } ?: return@providerCall null
            val isrc = hit.string("isrc")!!
            val ttmlResponse = client.get("https://lrc.red/s/$isrc.ttml") {
                header(HttpHeaders.UserAgent, PROVIDER_USER_AGENT)
            }
            if (!ttmlResponse.status.isSuccess()) return@providerCall null
            val ttml = ttmlResponse.bodyAsText().trim()
            if (!LyricsFormat.isTtml(ttml)) return@providerCall null
            ProviderLyrics(
                source = source,
                plainLyrics = LyricsFormat.ttmlToPlain(ttml),
                ttmlLyrics = ttml,
                attribution = "Lyrics from lrc.red (https://lrc.red)",
            )
        }

    suspend fun searchCandidates(query: String): List<ProviderSearchCandidate> =
        providerCall {
            val search = client.get("https://lrc.red/search.json") {
                header(HttpHeaders.UserAgent, PROVIDER_USER_AGENT)
                parameter("q", query)
            }
            if (!search.status.isSuccess()) return@providerCall emptyList()
            val hits = providerJson.parseToJsonElement(search.bodyAsText()).jsonObject
                .array("hits") ?: return@providerCall emptyList()
            hits.mapNotNull { it as? JsonObject }.mapNotNull { hit ->
                val title = hit.string("title")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val artist = hit.string("artist")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                ProviderSearchCandidate(
                    source = source,
                    title = title,
                    artist = artist,
                    album = hit.string("album"),
                    artUrl = hit.string("artwork") ?: hit.string("artworkUrl") ?: "",
                )
            }
        } ?: emptyList()
}
