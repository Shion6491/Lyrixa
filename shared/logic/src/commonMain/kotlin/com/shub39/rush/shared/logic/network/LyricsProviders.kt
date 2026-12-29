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
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import io.ktor.http.parameters
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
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
    val timed = ttmlLyrics?.takeIf { TTMLParser.parseTTML(it).isNotEmpty() }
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

/** Format conversions shared by providers and covered by unit tests. */
object LyricsFormat {
    private val lrcTimestamp = Regex("""\[\d{1,3}:\d{2}(?:[.:]\d{1,3})?]""")
    private val qrcLine = Regex("""\[(\d+),(\d+)](.*)""")
    private val qrcWord = Regex("""\((\d+),(\d+)\)""")
    private val tagRegex = Regex("""<[^>]+>""")

    /**
     * Normalizes for matching: lowercase, full-width to half-width,
     * katakana folded to hiragana, punctuation and spaces dropped.
     * Japanese metadata varies a lot between services (ヨルシカ vs よるしか,
     * full-width Latin, wave dashes), and strict comparison was the main
     * cause of missed matches for Japanese songs.
     */
    fun normalize(value: String): String =
        value
            .lowercase()
            .map { c ->
                when {
                    c in '\uFF01'..'\uFF5E' -> (c.code - 0xFEE0).toChar()
                    c in '\u30A1'..'\u30F6' -> (c.code - 0x60).toChar()
                    else -> c
                }
            }
            .filter { it.isLetterOrDigit() }
            .joinToString("")

    /** Loose title/artist match used to reject wrong-song results from search APIs. */
    fun matches(wantedTitle: String, wantedArtist: String, title: String?, artist: String?): Boolean {
        if (title.isNullOrBlank() || artist.isNullOrBlank()) return false
        val wt = normalize(getMainTitle(wantedTitle))
        val t = normalize(getMainTitle(title))
        val a = normalize(artist)
        if (wt.isEmpty() || t.isEmpty() || a.isEmpty()) return false
        val titleOk = t == wt || t.contains(wt) || wt.contains(t)
        // Try the main artist and any parenthetical alias, e.g.
        // "前島麻由 (Mayu Maeshima)" should match either spelling.
        val aliases =
            listOf(getMainArtist(wantedArtist)) +
                Regex("""\(([^)]+)\)""")
                    .findAll(wantedArtist)
                    .map { it.groupValues[1] }
                    .toList()
        val artistOk =
            aliases.any { alias ->
                val wa = normalize(alias)
                wa.isNotEmpty() && (a.contains(wa) || wa.contains(a))
            }
        return titleOk && artistOk
    }

    fun lrcToPlain(lrc: String): String =
        lrc.lineSequence()
            .map { it.replace(lrcTimestamp, "").trim() }
            .filter { it.isNotEmpty() && !it.startsWith("[") }
            .joinToString("\n")

    fun isLrc(text: String): Boolean = lrcTimestamp.containsMatchIn(text)

    /** Extracts plain text lines from TTML `<p>` elements. */
    fun ttmlToPlain(ttml: String): String {
        // Untimed TTML (lrc.red) writes a bare <p>.
        val pRegex = Regex("""(?s)<p(?:\s[^>]*)?>(.*?)</p>""")
        return pRegex.findAll(ttml)
            .map { match ->
                unescapeXml(match.groupValues[1].replace(tagRegex, "")).trim()
            }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    }

    fun isTtml(text: String): Boolean =
        text.trimStart().startsWith("<") && text.contains("<tt") && text.contains("<p")

    /** Converts QQ-style QRC (`[startMs,durMs]word(startMs,durMs)...`) to line LRC. */
    fun qrcToLrc(qrc: String): String? {
        val lines = qrc.lineSequence().mapNotNull { raw ->
            val match = qrcLine.matchEntire(raw.trim()) ?: return@mapNotNull null
            val startMs = match.groupValues[1].toLongOrNull() ?: return@mapNotNull null
            val text = match.groupValues[3].replace(qrcWord, "").trim()
            if (text.isEmpty()) null else formatLrcTimestamp(startMs) + text
        }.toList()
        return lines.takeIf { it.isNotEmpty() }?.joinToString("\n")
    }

    /**
     * Converts PetitLyrics WSY XML to line LRC. WSY lines look like
     * `<line><linetime starttime="1234"/><word><starttime>..</starttime><endtime>..</endtime><text>..</text></word>...</line>`
     * with times in centiseconds in some payloads and milliseconds in others; values
     * above one hour in centiseconds are treated as milliseconds.
     */
    fun wsyToLrc(wsy: String): String? {
        val lineRegex = Regex("""(?s)<line>(.*?)</line>""")
        val wordRegex = Regex("""(?s)<word>(.*?)</word>""")
        val textRegex = Regex("""(?s)<text>(.*?)</text>""")
        val startRegex = Regex("""<starttime>(\d+)</starttime>""")
        val lines = lineRegex.findAll(wsy).mapNotNull { lineMatch ->
            val body = lineMatch.groupValues[1]
            val words = wordRegex.findAll(body).toList()
            if (words.isEmpty()) return@mapNotNull null
            val firstStart = words.firstNotNullOfOrNull {
                startRegex.find(it.groupValues[1])?.groupValues?.get(1)?.toLongOrNull()
            } ?: return@mapNotNull null
            val text = words.joinToString("") {
                unescapeXml(textRegex.find(it.groupValues[1])?.groupValues?.get(1) ?: "")
            }.trim()
            if (text.isEmpty()) return@mapNotNull null
            val startMs = if (firstStart > 360_000) firstStart else firstStart * 10
            formatLrcTimestamp(startMs) + text
        }.toList()
        return lines.takeIf { it.isNotEmpty() }?.joinToString("\n")
    }

    /** Converts YouTube timedtext json3 events to line LRC. */
    fun youtubeJson3ToLrc(jsonText: String): String? {
        val root = runCatching { providerJson.parseToJsonElement(jsonText).jsonObject }.getOrNull()
            ?: return null
        val events = root.array("events") ?: return null
        val lines = events.mapNotNull { element ->
            val event = element as? JsonObject ?: return@mapNotNull null
            val startMs = (event["tStartMs"] as? JsonPrimitive)?.longOrNull
                ?: return@mapNotNull null
            val segs = event.array("segs") ?: return@mapNotNull null
            val text = segs.joinToString("") { seg ->
                (seg as? JsonObject)?.string("utf8") ?: ""
            }.replace("\n", " ").trim()
            if (text.isEmpty()) null else formatLrcTimestamp(startMs) + text
        }
        return lines.takeIf { it.isNotEmpty() }?.joinToString("\n")
    }

    fun formatLrcTimestamp(ms: Long): String {
        val totalSeconds = ms / 1000
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        val centis = (ms % 1000) / 10
        fun pad(v: Long) = v.toString().padStart(2, '0')
        return "[${pad(minutes)}:${pad(seconds)}.${pad(centis)}]"
    }

    fun unescapeXml(text: String): String =
        text.replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
            .replace("&amp;", "&")
}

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

/**
 * BetterLyrics — syllable TTML via `GET https://api.betterlyrics.org/getLyrics?s=&a=&al=&d=`.
 * Cached songs are served without a key; uncached queries currently require an
 * `X-API-Key` the service is not issuing, so misses simply fall through the chain.
 */
@Single
class BetterLyricsApi : LyricsProviderClient {
    override val source = Sources.BETTER_LYRICS
    private val client by lazy { providerHttpClient() }

    override suspend fun fetch(title: String, artist: String, album: String?): ProviderLyrics? =
        providerCall {
            val response = client.get("https://api.betterlyrics.org/getLyrics") {
                header(HttpHeaders.UserAgent, PROVIDER_USER_AGENT)
                parameter("s", getMainTitle(title))
                parameter("a", getMainArtist(artist))
                album?.takeIf { it.isNotBlank() }?.let { parameter("al", it) }
            }
            if (!response.status.isSuccess()) return@providerCall null
            val body = response.bodyAsText().trim()
            val ttml = extractTtml(body) ?: return@providerCall null
            ProviderLyrics(
                source = source,
                plainLyrics = LyricsFormat.ttmlToPlain(ttml),
                ttmlLyrics = ttml,
                attribution = "Lyrics from BetterLyrics",
            )
        }

    companion object {
        /** The API returns raw TTML or JSON wrapping it in a `ttml`/`lyrics` field. */
        fun extractTtml(body: String): String? {
            if (LyricsFormat.isTtml(body)) return body
            val root = runCatching { providerJson.parseToJsonElement(body).jsonObject }.getOrNull()
                ?: return null
            val candidate = root.string("ttml") ?: root.string("lyrics")
                ?: root.obj("data")?.string("ttml") ?: root.obj("data")?.string("lyrics")
            return candidate?.trim()?.takeIf { LyricsFormat.isTtml(it) }
        }
    }
}

/**
 * BetterLyrics Portato — QQ Music karaoke (QRC) timings served through the BetterLyrics
 * API at `GET https://api.betterlyrics.org/qq/getLyrics?s=&a=`. No direct QQ client.
 * QRC is converted to line-synced LRC for storage.
 */
@Single
class BetterLyricsPortatoApi : LyricsProviderClient {
    override val source = Sources.BETTER_LYRICS_PORTATO
    private val client by lazy { providerHttpClient() }

    override suspend fun fetch(title: String, artist: String, album: String?): ProviderLyrics? =
        providerCall {
            val response = client.get("https://api.betterlyrics.org/qq/getLyrics") {
                header(HttpHeaders.UserAgent, PROVIDER_USER_AGENT)
                parameter("s", getMainTitle(title))
                parameter("a", getMainArtist(artist))
                album?.takeIf { it.isNotBlank() }?.let { parameter("al", it) }
            }
            if (!response.status.isSuccess()) return@providerCall null
            val body = response.bodyAsText().trim()
            val qrc = extractLyricsText(body) ?: return@providerCall null
            val lrc = LyricsFormat.qrcToLrc(qrc)
                ?: qrc.takeIf { LyricsFormat.isLrc(it) }
                ?: return@providerCall null
            ProviderLyrics(
                source = source,
                plainLyrics = LyricsFormat.lrcToPlain(lrc),
                syncedLyrics = lrc,
                attribution = "Lyrics from BetterLyrics Portato",
            )
        }

    companion object {
        fun extractLyricsText(body: String): String? {
            if (body.startsWith("[")) return body
            val root = runCatching { providerJson.parseToJsonElement(body).jsonObject }.getOrNull()
                ?: return null
            return root.string("lyrics") ?: root.obj("data")?.string("lyrics")
        }
    }
}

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

/**
 * YouTube captions — timed captions matched to a searched video, no API key.
 * Searches youtube.com/results for the first video id, then reads
 * `youtube.com/api/timedtext?v=<id>&lang=<ja|en>&fmt=json3`.
 * Fragile by nature (consent walls / bot checks / auto-captions); failures fall through.
 */
@Single
class YouTubeCaptionsApi : LyricsProviderClient {
    override val source = Sources.YOUTUBE_CAPTIONS
    private val client by lazy { providerHttpClient() }

    override suspend fun fetch(title: String, artist: String, album: String?): ProviderLyrics? =
        providerCall {
            val query = "${getMainArtist(artist)} ${getMainTitle(title)} lyrics"
            val searchPage = client.get("https://www.youtube.com/results") {
                header(HttpHeaders.UserAgent, BROWSER_USER_AGENT)
                header(HttpHeaders.AcceptLanguage, "ja,en;q=0.8")
                parameter("search_query", query)
            }
            if (!searchPage.status.isSuccess()) return@providerCall null
            val videoId = VIDEO_ID_REGEX.find(searchPage.bodyAsText())?.groupValues?.get(1)
                ?: return@providerCall null
            for (lang in listOf("ja", "en")) {
                val captions = client.get("https://www.youtube.com/api/timedtext") {
                    header(HttpHeaders.UserAgent, BROWSER_USER_AGENT)
                    parameter("v", videoId)
                    parameter("lang", lang)
                    parameter("fmt", "json3")
                }
                if (!captions.status.isSuccess()) continue
                val lrc = LyricsFormat.youtubeJson3ToLrc(captions.bodyAsText()) ?: continue
                return@providerCall ProviderLyrics(
                    source = source,
                    plainLyrics = LyricsFormat.lrcToPlain(lrc),
                    syncedLyrics = lrc,
                    attribution = "Captions from YouTube (https://www.youtube.com/watch?v=$videoId)",
                )
            }
            null
        }

    companion object {
        const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/126.0 Mobile Safari/537.36"
        val VIDEO_ID_REGEX = Regex(""""videoId":"([A-Za-z0-9_-]{11})"""")
    }
}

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

/**
 * PetitLyrics — Japanese word-synced (WSY) lyrics.
 * `POST https://p0.petitlyrics.com/api/GetLyrics` (form: clientAppId, terminalType,
 * lyricsType=3, key_title, key_artist, key_album) returns XML whose lyricsData is
 * base64 WSY. The endpoint requires a registered clientAppId issued to an app;
 * Rush does not ship one, so this provider stays disabled until [CLIENT_APP_ID] is
 * filled with an ID registered for this fork. WSY parsing is implemented and tested.
 */
@Single
class PetitLyricsApi : LyricsProviderClient {
    override val source = Sources.PETIT_LYRICS
    private val client by lazy { providerHttpClient() }

    override suspend fun fetch(title: String, artist: String, album: String?): ProviderLyrics? {
        if (CLIENT_APP_ID.isBlank()) return null
        return providerCall {
            val response = client.submitForm(
                url = "https://p0.petitlyrics.com/api/GetLyrics",
                formParameters = parameters {
                    append("clientAppId", CLIENT_APP_ID)
                    append("terminalType", "10")
                    append("lyricsType", "3")
                    append("key_title", getMainTitle(title))
                    append("key_artist", getMainArtist(artist))
                    append("key_album", album ?: "")
                },
            ) {
                header(HttpHeaders.UserAgent, PROVIDER_USER_AGENT)
            }
            if (!response.status.isSuccess()) return@providerCall null
            val wsy = extractWsy(response.bodyAsText()) ?: return@providerCall null
            val lrc = LyricsFormat.wsyToLrc(wsy) ?: return@providerCall null
            ProviderLyrics(
                source = source,
                plainLyrics = LyricsFormat.lrcToPlain(lrc),
                syncedLyrics = lrc,
                attribution = "Lyrics from PetitLyrics",
            )
        }
    }

    companion object {
        /** Register an app with PetitLyrics and put its clientAppId here to enable. */
        const val CLIENT_APP_ID = ""

        @OptIn(ExperimentalEncodingApi::class)
        fun extractWsy(xml: String): String? {
            val data = Regex("""(?s)<lyricsData>(.*?)</lyricsData>""")
                .find(xml)?.groupValues?.get(1)?.trim() ?: return null
            if (data.contains("<wsy")) return data
            val decoded = runCatching {
                Base64.Default.decode(data).decodeToString()
            }.getOrNull() ?: return null
            return decoded.takeIf { it.contains("<wsy") || it.contains("<line>") }
        }
    }
}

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
     * Latin letters ("Say It" by Yorushika is 言って。 by ヨルシカ). Apple track ids are the same in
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
