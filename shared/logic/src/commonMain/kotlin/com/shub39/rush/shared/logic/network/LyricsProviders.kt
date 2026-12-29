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
import com.shub39.rush.shared.core.util.TTMLParser
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import org.koin.core.annotation.Single

/**
 * Lyrics fetched from an external provider, normalized to the formats Rush stores.
 *
 * At most one of [ttmlLyrics] / [syncedLyrics] is normally set; [plainLyrics] is always
 * derived when possible so the plain view and sharing keep working.
 */
data class ProviderLyrics(
    val source: Sources,
    val plainLyrics: String,
    val syncedLyrics: String? = null,
    val ttmlLyrics: String? = null,
    val attribution: String? = null,
)

/**
 * What this answer can actually show, or null when it is empty. TTML without timings becomes
 * plain lyrics, so it cannot stand in the way of a synced answer from another provider.
 */
internal fun ProviderLyrics.usable(): ProviderLyrics? {
    // LyricsPlus writes 00:00 on every line of an untimed song, which is not a timing either.
    val timed =
        ttmlLyrics?.takeIf { ttml -> TTMLParser.parseTTML(ttml).any { it.startTime > 0.0 } }
    val synced = syncedLyrics?.takeIf { it.isNotBlank() }
    val plain = plainLyrics.ifBlank { ttmlLyrics?.let(LyricsFormat::ttmlToPlain).orEmpty() }
    if (timed == null && synced == null && plain.isBlank()) return null
    return copy(plainLyrics = plain, syncedLyrics = synced, ttmlLyrics = timed)
}

/** A song candidate found by a provider's own search, for the search page. */
data class ProviderSearchCandidate(
    val source: Sources,
    val title: String,
    val artist: String,
    val album: String? = null,
    val artUrl: String = "",
    val url: String = "",
)

interface LyricsProviderClient {
    val source: Sources

    /** Returns null when the provider has no (confident) match or the request fails. */
    suspend fun fetch(title: String, artist: String, album: String?): ProviderLyrics?
}

internal const val PROVIDER_USER_AGENT =
    "Lyrixa (https://github.com/Shion6491/Lyrixa)"

// One shared client for every provider: connection reuse and far less
// memory than a client per provider.
internal val sharedProviderHttpClient: HttpClient by lazy {
    HttpClient {
        install(HttpTimeout) {
            socketTimeoutMillis = 5_000
            requestTimeoutMillis = 5_000
            connectTimeoutMillis = 5_000
        }
        expectSuccess = false
    }.withCooldown()
}

internal fun providerHttpClient(): HttpClient = sharedProviderHttpClient

internal suspend fun <T> providerCall(block: suspend () -> T?): T? =
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

internal val providerJson = Json {
    isLenient = true
    ignoreUnknownKeys = true
}

internal fun JsonObject.string(key: String): String? =
    (this[key] as? JsonPrimitive)?.contentOrNull

internal fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

internal fun JsonObject.array(key: String): JsonArray? = this[key] as? JsonArray

@Single
class LyricsProviders(
    private val lrcRed: LrcRedApi,
    biniLyrics: BiniLyricsApi,
    betterLyrics: BetterLyricsApi,
    portato: BetterLyricsPortatoApi,
    lyricsPlus: LyricsPlusApi,
    unison: UnisonApi,
    youTubeCaptions: YouTubeCaptionsApi,
    kugou: KugouApi,
    qqMusic: QQMusicApi,
    private val netEase: NetEaseApi,
    petitLyrics: PetitLyricsApi,
    private val vocaDb: VocaDbApi,
    amll: AmllApi,
) {
    val chain: List<LyricsProviderClient> = listOf(
        amll,
        lrcRed,
        biniLyrics,
        betterLyrics,
        portato,
        lyricsPlus,
        unison,
        youTubeCaptions,
        kugou,
        qqMusic,
        netEase,
        vocaDb,
        petitLyrics,
    )

    private fun orderedChain(preferred: Sources?): List<LyricsProviderClient> =
        if (preferred == null) chain
        else chain.sortedByDescending { it.source == preferred }

    companion object {
        /** Providers that can return syllable-synced (TTML) lyrics. */
        val TTML_SOURCES =
            setOf(
                Sources.AMLL,
                Sources.LRC_RED,
                Sources.BINI_LYRICS,
                Sources.BETTER_LYRICS,
                Sources.LYRICS_PLUS,
                Sources.UNISON,
            )

        /**
         * Hard cap per provider. Several providers make two or three sequential
         * requests, so the 5s HTTP timeout alone allowed 10-15s per provider,
         * and every caller awaits the slowest one.
         */
        const val PROVIDER_TIMEOUT_MS = 6_000L
    }

    /**
     * Queries the selected providers in parallel (preferred first) and returns
     * every match in chain order. [only] restricts to those sources, [exclude]
     * skips sources a previous round already tried, so callers never pay for
     * the same provider twice for one song.
     */
    suspend fun fetchChain(
        title: String,
        artist: String,
        album: String?,
        preferred: Sources? = null,
        only: Set<Sources>? = null,
        exclude: Set<Sources> = emptySet(),
    ): List<ProviderLyrics> = coroutineScope {
        orderedChain(preferred)
            .filter { (only == null || it.source in only) && it.source !in exclude }
            .map { provider ->
                async {
                    withTimeoutOrNull(PROVIDER_TIMEOUT_MS) {
                        provider.fetch(title, artist, album)
                    }
                }
            }
            .mapNotNull { it.await()?.usable() }
    }

    /** Fetches only the preferred provider, when it is one of the chain providers. */
    suspend fun fetchPreferred(
        title: String,
        artist: String,
        album: String?,
        preferred: Sources?,
    ): ProviderLyrics? =
        if (preferred == null) null
        else fetchChain(title, artist, album, preferred, only = setOf(preferred)).firstOrNull()

    /** First provider result that carries synced (TTML or LRC) lyrics, else first plain. */
    suspend fun fetchFirst(
        title: String,
        artist: String,
        album: String?,
        preferred: Sources? = null,
    ): ProviderLyrics? {
        val results = fetchChain(title, artist, album, preferred)
        return results.firstOrNull { it.ttmlLyrics != null || it.syncedLyrics != null }
            ?: results.firstOrNull { it.plainLyrics.isNotBlank() }
    }

    /**
     * First syllable-synced (TTML) result from the TTML-capable providers,
     * queried in parallel and picked in chain order (preferred first).
     */
    suspend fun fetchSyllable(
        title: String,
        artist: String,
        album: String?,
        preferred: Sources? = null,
        exclude: Sources? = null,
        excludeSources: Set<Sources> = emptySet(),
    ): ProviderLyrics? =
        fetchChain(
                title,
                artist,
                album,
                preferred,
                only = TTML_SOURCES,
                exclude = setOfNotNull(exclude) + excludeSources,
            )
            .let { results ->
                results.firstOrNull {
                    it.ttmlLyrics?.let { ttml ->
                        com.shub39.rush.shared.core.util.TTMLParser.hasWordTiming(ttml)
                    } == true
                } ?: results.firstOrNull { it.ttmlLyrics != null }
            }

    /** Song candidates from providers that have their own search (lrc.red, NetEase). */
    suspend fun searchCandidates(query: String): List<ProviderSearchCandidate> =
        coroutineScope {
            val lrcRedResults = async { lrcRed.searchCandidates(query) }
            val netEaseResults = async { netEase.searchCandidates(query) }
            lrcRedResults.await() + netEaseResults.await()
        }

    /** Album artwork via the iTunes Search API, for candidates without art. */
    private val artworkClient by lazy { providerHttpClient() }

    suspend fun searchArtwork(title: String, artist: String): String? {
        // Artwork comes from the iTunes Search API. Its catalog is full of
        // karaoke / instrumental / tribute versions of Japanese songs, and
        // artist names often differ in script (Yorushika vs ヨルシカ), so
        // results are scored instead of taking the first hit: banned
        // version markers are rejected outright, exact title+artist wins,
        // and an exact-title non-karaoke result is the last resort.
        val parenthetical =
            Regex("""\(([^)]+)\)""").find(artist)?.groupValues?.get(1)?.trim()
        val terms =
            listOf(
                    "$artist $title",
                    "${getMainArtist(artist)} ${getMainTitle(title)}",
                    parenthetical?.let { "$it ${getMainTitle(title)}" },
                    "${getMainTitle(title)} ${getMainArtist(artist)}",
                    getMainTitle(title),
                )
                .filterNotNull()
                .distinct()
        val banned =
            listOf(
                "karaoke", "カラオケ", "ガイド", "guide melody", "no guide",
                "instrumental", "インスト", "オルゴール", "music box",
                "tribute", "トリビュート", "originally performed",
                "piano ver", "cover", "カバー", "uta-cha", "manekineko",
            )
        fun isBanned(result: JsonObject): Boolean {
            val haystack =
                listOf("trackName", "artistName", "collectionName")
                    .joinToString(" ") { result.string(it).orEmpty() }
                    .lowercase()
            val wanted = "$title $artist".lowercase()
            return banned.any { it in haystack && it !in wanted }
        }
        var exactTitleFallback: String? = null
        for (term in terms) {
            val art = providerCall {
                val response = artworkClient.get("https://itunes.apple.com/search") {
                    header(HttpHeaders.UserAgent, PROVIDER_USER_AGENT)
                    parameter("term", term)
                    parameter("entity", "song")
                    parameter("limit", "25")
                    parameter("country", "JP")
                }
                if (!response.status.isSuccess()) return@providerCall null
                val results =
                    providerJson.parseToJsonElement(response.bodyAsText()).jsonObject
                        .array("results")
                        ?.filterIsInstance<JsonObject>()
                        .orEmpty()
                        .filterNot { isBanned(it) }
                val match =
                    results.firstOrNull {
                        LyricsFormat.matches(
                            title,
                            artist,
                            it.string("trackName"),
                            it.string("artistName"),
                        )
                    }
                if (match == null && exactTitleFallback == null) {
                    exactTitleFallback =
                        results
                            .firstOrNull {
                                LyricsFormat.normalize(
                                    getMainTitle(it.string("trackName").orEmpty())
                                ) == LyricsFormat.normalize(getMainTitle(title))
                            }
                            ?.string("artworkUrl100")
                            ?.replace("100x100", "600x600")
                }
                match?.string("artworkUrl100")?.replace("100x100", "600x600")
            }
            if (art != null) return art
        }
        return exactTitleFallback ?: vocaDb.searchArtwork(title, artist)
    }

    /**
     * The title and artist as the Japanese store writes them, for a song the player names in
     * Latin letters ("New Genesis" by Ado is 新時代 in Japan). Apple track ids are the same in
     * every storefront. Null when there is no confident match or nothing differs.
     */
    suspend fun japaneseNames(title: String, artist: String): Pair<String, String>? {
        if ((title + artist).any { it.isJapanese() }) return null
        return providerCall {
            suspend fun itunes(url: String, vararg params: Pair<String, String>): List<JsonObject> {
                val response = artworkClient.get(url) {
                    header(HttpHeaders.UserAgent, PROVIDER_USER_AGENT)
                    params.forEach { (key, value) -> parameter(key, value) }
                }
                if (!response.status.isSuccess()) return emptyList()
                return providerJson.parseToJsonElement(response.bodyAsText()).jsonObject
                    .array("results")?.filterIsInstance<JsonObject>().orEmpty()
            }
            val id =
                itunes(
                        "https://itunes.apple.com/search",
                        "term" to "${getMainArtist(artist)} ${getMainTitle(title)}",
                        "entity" to "song",
                        "limit" to "10",
                        "country" to "US",
                    )
                    .firstOrNull {
                        LyricsFormat.matches(title, artist, it.string("trackName"), it.string("artistName"))
                    }
                    ?.string("trackId") ?: return@providerCall null
            val local =
                itunes(
                        "https://itunes.apple.com/lookup",
                        "id" to id,
                        "country" to "JP",
                        "lang" to "ja_jp",
                    )
                    .firstOrNull() ?: return@providerCall null
            val name = local.string("trackName") ?: return@providerCall null
            val by = local.string("artistName") ?: return@providerCall null
            if ((name + by).none { it.isJapanese() }) null else name to by
        }
    }

    private fun Char.isJapanese() = this in '\u3040'..'\u30FF' || this in '\u4E00'..'\u9FFF'

    /** One result per provider that has a match, preferred first (for corrections UI). */
    suspend fun fetchAll(
        title: String,
        artist: String,
        album: String?,
        preferred: Sources? = null,
        excludeSources: Set<Sources> = emptySet(),
    ): List<ProviderLyrics> =
        fetchChain(title, artist, album, preferred, exclude = excludeSources)
}
