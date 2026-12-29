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
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.koin.core.annotation.Single

/**
 * Ordered fallback chain after LRCLIB: screenshot order first
 * (lrc.red, BiniLyrics, BetterLyrics, Portato, LyricsPlus, Unison, YouTube captions),
 * then NetEase and PetitLyrics.
 *
 * Musixmatch is intentionally not included: its desktop token flow
 * (apic-desktop.musixmatch.com) is unofficial, rate-limited, and token issuance is
 * unreliable without an account, so it would mostly add latency and breakage.
 */
/**
 * Kugou — line-synced LRC. Search by keyword for the song hash, then the
 * lyrics candidate download returns base64 LRC. The search endpoint only
 * answers over plain HTTP.
 */
@Single
class KugouApi : LyricsProviderClient {
    override val source = Sources.KUGOU
    private val client by lazy { providerHttpClient() }

    @OptIn(ExperimentalEncodingApi::class)
    override suspend fun fetch(title: String, artist: String, album: String?): ProviderLyrics? =
        providerCall {
            val keyword = "${getMainTitle(title)} ${getMainArtist(artist)}".trim()
            val search =
                client.get("https://mobilecdn.kugou.com/api/v3/search/song") {
                    header(HttpHeaders.UserAgent, PROVIDER_USER_AGENT)
                    parameter("format", "json")
                    parameter("keyword", keyword)
                    parameter("page", 1)
                    parameter("pagesize", 10)
                }
            if (!search.status.isSuccess()) return@providerCall null
            val infos =
                providerJson.parseToJsonElement(search.bodyAsText()).jsonObject
                    .obj("data")?.array("info") ?: return@providerCall null
            val hit =
                infos.mapNotNull { it as? JsonObject }.firstOrNull { candidate ->
                    !candidate.string("hash").isNullOrBlank() &&
                        LyricsFormat.matches(
                            title, artist,
                            candidate.string("songname"), candidate.string("singername"),
                        )
                } ?: return@providerCall null
            val hash = hit.string("hash")!!
            val candidateSearch =
                client.get("https://lyrics.kugou.com/search") {
                    header(HttpHeaders.UserAgent, PROVIDER_USER_AGENT)
                    parameter("ver", 1)
                    parameter("man", "yes")
                    parameter("client", "mobi")
                    parameter("hash", hash)
                }
            if (!candidateSearch.status.isSuccess()) return@providerCall null
            val candidate =
                providerJson.parseToJsonElement(candidateSearch.bodyAsText()).jsonObject
                    .array("candidates")?.firstOrNull() as? JsonObject
                    ?: return@providerCall null
            val id = candidate.string("id") ?: return@providerCall null
            val accessKey = candidate.string("accesskey") ?: return@providerCall null
            val download =
                client.get("https://lyrics.kugou.com/download") {
                    header(HttpHeaders.UserAgent, PROVIDER_USER_AGENT)
                    parameter("ver", 1)
                    parameter("client", "pc")
                    parameter("id", id)
                    parameter("accesskey", accessKey)
                    parameter("fmt", "lrc")
                    parameter("charset", "utf8")
                }
            if (!download.status.isSuccess()) return@providerCall null
            val content =
                providerJson.parseToJsonElement(download.bodyAsText()).jsonObject
                    .string("content") ?: return@providerCall null
            val lrc = Base64.Default.decode(content).decodeToString().trim().trim('\uFEFF')
            if (!LyricsFormat.isLrc(lrc)) return@providerCall null
            ProviderLyrics(
                source = source,
                plainLyrics = LyricsFormat.lrcToPlain(lrc),
                syncedLyrics = lrc,
                attribution = "Lyrics from Kugou",
            )
        }
}
