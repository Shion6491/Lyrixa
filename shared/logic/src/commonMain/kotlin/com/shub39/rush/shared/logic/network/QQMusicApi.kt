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
 * QQ Music — line-synced LRC. Smartbox search for the song mid, then the
 * lyric endpoint with a y.qq.com referer.
 */
@Single
class QQMusicApi : LyricsProviderClient {
    override val source = Sources.QQ_MUSIC
    private val client by lazy { providerHttpClient() }

    override suspend fun fetch(title: String, artist: String, album: String?): ProviderLyrics? =
        providerCall {
            val keyword = "${getMainTitle(title)} ${getMainArtist(artist)}".trim()
            val search =
                client.get("https://c.y.qq.com/splcloud/fcgi-bin/smartbox_new.fcg") {
                    header(HttpHeaders.UserAgent, PROVIDER_USER_AGENT)
                    header(HttpHeaders.Referrer, "https://y.qq.com/")
                    parameter("key", keyword)
                    parameter("format", "json")
                }
            if (!search.status.isSuccess()) return@providerCall null
            val songs =
                providerJson.parseToJsonElement(search.bodyAsText()).jsonObject
                    .obj("data")?.obj("song")?.array("itemlist") ?: return@providerCall null
            val hit =
                songs.mapNotNull { it as? JsonObject }.firstOrNull { candidate ->
                    !candidate.string("mid").isNullOrBlank() &&
                        LyricsFormat.matches(
                            title, artist,
                            candidate.string("name"), candidate.string("singer"),
                        )
                } ?: return@providerCall null
            val mid = hit.string("mid")!!
            val lyricResponse =
                client.get("https://c.y.qq.com/lyric/fcgi-bin/fcg_query_lyric_new.fcg") {
                    header(HttpHeaders.UserAgent, PROVIDER_USER_AGENT)
                    header(HttpHeaders.Referrer, "https://y.qq.com/portal/player.html")
                    parameter("songmid", mid)
                    parameter("format", "json")
                    parameter("nobase64", 1)
                    parameter("g_tk", 5381)
                }
            if (!lyricResponse.status.isSuccess()) return@providerCall null
            val lrc =
                providerJson.parseToJsonElement(lyricResponse.bodyAsText()).jsonObject
                    .string("lyric")?.trim() ?: return@providerCall null
            if (!LyricsFormat.isLrc(lrc)) return@providerCall null
            ProviderLyrics(
                source = source,
                plainLyrics = LyricsFormat.lrcToPlain(lrc),
                syncedLyrics = lrc,
                attribution = "Lyrics from QQ Music",
            )
        }
}
