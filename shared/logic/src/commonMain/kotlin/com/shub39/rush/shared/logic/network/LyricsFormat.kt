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

import com.shub39.rush.shared.core.getMainArtist
import com.shub39.rush.shared.core.getMainTitle
import io.ktor.client.request.get
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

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
