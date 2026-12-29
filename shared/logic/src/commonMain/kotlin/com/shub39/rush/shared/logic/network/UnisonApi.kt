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
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import org.koin.core.annotation.Single

/**
 * Unison — community-synced lyrics.
 * `GET https://unison.betterlyrics.org/lyrics?song=&artist=&album=` returns
 * `{success, data:{lyrics, format, syncType, submitter}}`. Attribution to Unison and
 * the submitter is required by their terms and is carried in [ProviderLyrics.attribution].
 */
@Single
class UnisonApi : LyricsProviderClient {
    override val source = Sources.UNISON
    private val client by lazy { providerHttpClient() }

    override suspend fun fetch(title: String, artist: String, album: String?): ProviderLyrics? =
        providerCall {
            val response = client.get("https://unison.betterlyrics.org/lyrics") {
                header(HttpHeaders.UserAgent, PROVIDER_USER_AGENT)
                parameter("song", getMainTitle(title))
                parameter("artist", getMainArtist(artist))
                album?.takeIf { it.isNotBlank() }?.let { parameter("album", it) }
            }
            if (!response.status.isSuccess()) return@providerCall null
            val root = providerJson.parseToJsonElement(response.bodyAsText()).jsonObject
            if ((root["success"] as? JsonPrimitive)?.contentOrNull != "true") {
                return@providerCall null
            }
            val data = root.obj("data") ?: return@providerCall null
            val lyrics = data.string("lyrics")?.trim()?.takeIf { it.isNotEmpty() }
                ?: return@providerCall null
            val format = data.string("format")?.lowercase()
            val submitter = data.obj("submitter")?.string("displayName")
            val attribution = buildString {
                append("Lyrics from Unison (https://unison.betterlyrics.org)")
                if (!submitter.isNullOrBlank()) append(", submitted by $submitter")
            }
            when {
                format == "ttml" || LyricsFormat.isTtml(lyrics) -> ProviderLyrics(
                    source = source,
                    plainLyrics = LyricsFormat.ttmlToPlain(lyrics),
                    ttmlLyrics = lyrics,
                    attribution = attribution,
                )
                format == "lrc" || LyricsFormat.isLrc(lyrics) -> ProviderLyrics(
                    source = source,
                    plainLyrics = LyricsFormat.lrcToPlain(lyrics),
                    syncedLyrics = lyrics,
                    attribution = attribution,
                )
                else -> ProviderLyrics(
                    source = source,
                    plainLyrics = lyrics,
                    attribution = attribution,
                )
            }
        }
}
