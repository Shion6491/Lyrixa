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
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import org.koin.core.annotation.Single

/**
 * AMLL TTML DB — community hand-timed syllable TTML (CC0), the same idea as
 * Spicy Lyrics' community syncs. No search API: download the static index
 * (~1.7MB, cached in memory) and score entries by normalized title/artist/
 * album, penalizing version markers (live/remix/cover...) the wanted song
 * does not have — Spicy's exact/likely/version tiers in miniature.
 */
@Single
class AmllApi : LyricsProviderClient {
    override val source = Sources.AMLL
    private val client by lazy { providerHttpClient() }

    private data class Entry(
        val title: String,
        val artists: List<String>,
        val albums: List<String>,
        val file: String,
    )

    override suspend fun fetch(title: String, artist: String, album: String?): ProviderLyrics? =
        providerCall {
            val entries = index() ?: return@providerCall null
            val best = entries
                .map { it to score(title, artist, album, it) }
                .filter { it.second >= 70 }
                .maxByOrNull { it.second }
                ?.first ?: return@providerCall null
            val response = client.get("$BASE/raw-lyrics/${best.file}") {
                header(HttpHeaders.UserAgent, PROVIDER_USER_AGENT)
            }
            if (!response.status.isSuccess()) return@providerCall null
            val ttml = response.bodyAsText().trim()
            if (!LyricsFormat.isTtml(ttml)) return@providerCall null
            ProviderLyrics(
                source = source,
                plainLyrics = LyricsFormat.ttmlToPlain(ttml),
                ttmlLyrics = ttml,
                attribution = "Lyrics from AMLL TTML DB (CC0)",
            )
        }

    private fun score(title: String, artist: String, album: String?, entry: Entry): Int {
        val wt = LyricsFormat.normalize(getMainTitle(title))
        val t = LyricsFormat.normalize(getMainTitle(entry.title))
        if (wt.isEmpty() || t.isEmpty()) return 0
        var score = when {
            t == wt -> 60
            t.contains(wt) || wt.contains(t) -> 40
            else -> return 0
        }
        val wantedArtists = listOf(getMainArtist(artist)) +
            Regex("""\(([^)]+)\)""").findAll(artist).map { it.groupValues[1] }.toList()
        val artistOk = entry.artists.any { candidate ->
            val a = LyricsFormat.normalize(candidate)
            a.isNotEmpty() && wantedArtists.any { wanted ->
                val wa = LyricsFormat.normalize(wanted)
                wa.isNotEmpty() && (a.contains(wa) || wa.contains(a))
            }
        }
        if (!artistOk) return 0
        score += 30
        if (!album.isNullOrBlank()) {
            val wal = LyricsFormat.normalize(album)
            if (entry.albums.any { LyricsFormat.normalize(it) == wal }) score += 10
        }
        val versionMarkers = listOf(
            "live", "remix", "cover", "acoustic", "instrumental", "karaoke",
            "カラオケ", "ライブ", "インスト",
        )
        val wantedLower = title.lowercase()
        val entryLower = entry.title.lowercase()
        if (versionMarkers.any { it in entryLower && it !in wantedLower }) score -= 25
        return score
    }

    private suspend fun index(): List<Entry>? {
        cached?.let { return it }
        val response = client.get("$BASE/metadata/raw-lyrics-index.jsonl") {
            header(HttpHeaders.UserAgent, PROVIDER_USER_AGENT)
        }
        if (!response.status.isSuccess()) return null
        val entries = response.bodyAsText().lineSequence().mapNotNull { line ->
            val root = runCatching {
                providerJson.parseToJsonElement(line).jsonObject
            }.getOrNull() ?: return@mapNotNull null
            val file = root.string("rawLyricFile") ?: return@mapNotNull null
            val meta = mutableMapOf<String, List<String>>()
            root.array("metadata")?.forEach { pair ->
                val arr = pair as? JsonArray ?: return@forEach
                val key = (arr.getOrNull(0) as? JsonPrimitive)?.contentOrNull
                    ?: return@forEach
                val values = (arr.getOrNull(1) as? JsonArray)
                    ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                    .orEmpty()
                meta[key] = values
            }
            val name = meta["musicName"]?.firstOrNull() ?: return@mapNotNull null
            Entry(
                title = name,
                artists = meta["artists"].orEmpty(),
                albums = meta["album"].orEmpty(),
                file = file,
            )
        }.toList()
        if (entries.isNotEmpty()) cached = entries
        return entries.ifEmpty { null }
    }

    private companion object {
        const val BASE = "https://raw.githubusercontent.com/amll-dev/amll-ttml-db/main"
        var cached: List<Entry>? = null
    }
}
