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
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import org.koin.core.annotation.Single

/**
 * NetEase Cloud Music — line-synced LRC.
 * Search: `GET https://music.163.com/api/search/pc?s=&type=1`, lyrics:
 * `GET https://music.163.com/api/song/lyric?id=&lv=-1&kv=-1&tv=-1`.
 * The search endpoint sometimes demands phone verification depending on IP/region;
 * failures fall through the chain.
 */
@Single
class NetEaseApi : LyricsProviderClient {
    override val source = Sources.NETEASE
    private val client by lazy { providerHttpClient() }

    override suspend fun fetch(title: String, artist: String, album: String?): ProviderLyrics? =
        providerCall {
            val search = client.get("https://music.163.com/api/search/pc") {
                header(HttpHeaders.UserAgent, YouTubeCaptionsApi.BROWSER_USER_AGENT)
                header(HttpHeaders.Referrer, "https://music.163.com/")
                parameter("s", "${getMainArtist(artist)} ${getMainTitle(title)}")
                parameter("type", "1")
                parameter("limit", "10")
            }
            if (!search.status.isSuccess()) return@providerCall null
            val songs = providerJson.parseToJsonElement(search.bodyAsText()).jsonObject
                .obj("result")?.array("songs") ?: return@providerCall null
            val song = songs.mapNotNull { it as? JsonObject }.firstOrNull { candidate ->
                val artists = candidate.array("artists")
                    ?.mapNotNull { (it as? JsonObject)?.string("name") }
                    ?.joinToString(", ")
                LyricsFormat.matches(title, artist, candidate.string("name"), artists)
            } ?: return@providerCall null
            val id = (song["id"] as? JsonPrimitive)?.longOrNull ?: return@providerCall null
            val lyricResponse = client.get("https://music.163.com/api/song/lyric") {
                header(HttpHeaders.UserAgent, YouTubeCaptionsApi.BROWSER_USER_AGENT)
                header(HttpHeaders.Referrer, "https://music.163.com/")
                parameter("id", id.toString())
                parameter("lv", "-1")
                parameter("kv", "-1")
                parameter("tv", "-1")
            }
            if (!lyricResponse.status.isSuccess()) return@providerCall null
            val lrc = providerJson.parseToJsonElement(lyricResponse.bodyAsText()).jsonObject
                .obj("lrc")?.string("lyric")?.trim()
                ?.takeIf { LyricsFormat.isLrc(it) }
                ?: return@providerCall null
            ProviderLyrics(
                source = source,
                plainLyrics = LyricsFormat.lrcToPlain(lrc),
                syncedLyrics = lrc,
                attribution = "Lyrics from NetEase Cloud Music",
            )
        }

    suspend fun searchCandidates(query: String): List<ProviderSearchCandidate> =
        providerCall {
            val search = client.get("https://music.163.com/api/search/pc") {
                header(HttpHeaders.UserAgent, YouTubeCaptionsApi.BROWSER_USER_AGENT)
                header(HttpHeaders.Referrer, "https://music.163.com/")
                parameter("s", query)
                parameter("type", "1")
                parameter("limit", "10")
            }
            if (!search.status.isSuccess()) return@providerCall emptyList()
            val songs = providerJson.parseToJsonElement(search.bodyAsText()).jsonObject
                .obj("result")?.array("songs") ?: return@providerCall emptyList()
            songs.mapNotNull { it as? JsonObject }.mapNotNull { song ->
                val title = song.string("name")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val artist = song.array("artists")
                    ?.mapNotNull { (it as? JsonObject)?.string("name") }
                    ?.joinToString(", ")
                    ?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val album = song.obj("album")
                ProviderSearchCandidate(
                    source = source,
                    title = title,
                    artist = artist,
                    album = album?.string("name"),
                    artUrl = album?.string("picUrl") ?: "",
                )
            }
        } ?: emptyList()
}
