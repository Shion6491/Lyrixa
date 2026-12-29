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
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import org.koin.core.annotation.Single

/**
 * VocaDB — Vocaloid song database (public API, no key).
 * Plain lyrics only (original Japanese preferred over translations),
 * plus the PV thumbnail as artwork fallback. Search is exact-name first
 * because relevance ordering surfaces covers/remixes of famous songs.
 */
@Single
class VocaDbApi : LyricsProviderClient {
    override val source = Sources.VOCADB
    private val client by lazy { providerHttpClient() }

    override suspend fun fetch(title: String, artist: String, album: String?): ProviderLyrics? {
        val item = search(title, artist) ?: return null
        val lyrics = pickLyrics(item) ?: return null
        return ProviderLyrics(
            source = source,
            plainLyrics = lyrics,
            attribution = "Lyrics from VocaDB",
        )
    }

    /** PV thumbnail for the matched song, used as an artwork fallback. */
    suspend fun searchArtwork(title: String, artist: String): String? {
        val thumb = search(title, artist)?.string("thumbUrl") ?: return null
        return thumb.replace("default.jpg", "hqdefault.jpg")
    }

    private suspend fun search(title: String, artist: String): JsonObject? {
        val mainTitle = getMainTitle(title)
        val queries =
            listOf(
                mainTitle to "Exact",
                "$mainTitle ${getMainArtist(artist)}" to "Auto",
            )
        for ((query, mode) in queries) {
            val items = providerCall {
                val response =
                    client.get("https://vocadb.net/api/songs") {
                        header(HttpHeaders.UserAgent, PROVIDER_USER_AGENT)
                        parameter("query", query)
                        parameter("nameMatchMode", mode)
                        parameter("fields", "Lyrics,ThumbUrl,Names")
                        parameter("maxResults", "10")
                        parameter("sort", "RatingScore")
                        parameter("lang", "Japanese")
                    }
                if (!response.status.isSuccess()) return@providerCall null
                providerJson.parseToJsonElement(response.bodyAsText()).jsonObject
                    .array("items")
                    ?.filterIsInstance<JsonObject>()
            } ?: continue
            val match =
                items.firstOrNull { item ->
                    val names =
                        listOfNotNull(item.string("name"), item.string("defaultName")) +
                            item.array("names")
                                ?.filterIsInstance<JsonObject>()
                                ?.mapNotNull { it.string("value") }
                                .orEmpty()
                    val titleOk =
                        names.any {
                            LyricsFormat.normalize(it) == LyricsFormat.normalize(mainTitle) ||
                                LyricsFormat.normalize(it) == LyricsFormat.normalize(title)
                        }
                    val artistString = item.string("artistString").orEmpty()
                    val mainArtist = getMainArtist(artist)
                    val artistOk =
                        artistString.contains(mainArtist, ignoreCase = true) ||
                            mainArtist.contains(
                                artistString.substringBefore(" feat").trim(),
                                ignoreCase = true,
                            ) ||
                            LyricsFormat.matches(title, artist, item.string("name"), artistString)
                    titleOk && artistOk
                }
            if (match != null) return match
        }
        return null
    }

    private fun pickLyrics(item: JsonObject): String? {
        val entries =
            item.array("lyrics")?.filterIsInstance<JsonObject>().orEmpty()
        if (entries.isEmpty()) return null
        fun score(entry: JsonObject): Int {
            val codes =
                entry.array("cultureCodes")
                    ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                    .orEmpty()
            var score = 0
            if (entry.string("translationType") == "Original") score += 4
            if ("ja" in codes) score += 2
            if (codes.isEmpty() || codes.all { it.isBlank() }) score += 1
            return score
        }
        return entries
            .sortedByDescending { score(it) }
            .firstNotNullOfOrNull { it.string("value")?.trim()?.takeIf { v -> v.isNotBlank() } }
    }
}
