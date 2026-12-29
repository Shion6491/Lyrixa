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
import com.shub39.rush.shared.core.getMainTitle
import com.shub39.rush.shared.logic.network.dto.lrclib.LrcGetDto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LyricsMissTest {
    private val untimed =
        "<tt xmlns=\"http://www.w3.org/ns/ttml\"><body><div><p>Staying up</p><p>For so long</p></div></body></tt>"

    @Test
    fun untimedTtmlBecomesPlainLyrics() {
        val answer = ProviderLyrics(Sources.LRC_RED, plainLyrics = "", ttmlLyrics = untimed).usable()!!

        assertEquals("Staying up\nFor so long", answer.plainLyrics)
        assertNull(answer.ttmlLyrics)
    }

    @Test
    fun allZeroTimingsAreNotSynced() {
        val zero = untimed.replace("<p>", "<p begin=\"00:00.000\" end=\"00:00.000\">")
        val answer = ProviderLyrics(Sources.LYRICS_PLUS, plainLyrics = "", ttmlLyrics = zero).usable()!!

        assertEquals("Staying up\nFor so long", answer.plainLyrics)
        assertNull(answer.ttmlLyrics)
    }

    @Test
    fun emptyAnswerIsAMiss() {
        assertNull(ProviderLyrics(Sources.LRC_RED, plainLyrics = "", syncedLyrics = " ").usable())
    }

    @Test
    fun recordOfTheSameLengthWins() {
        fun record(id: Long, duration: Double, synced: String?) =
            LrcGetDto(id, "t", "t", "a", null, duration, false, "words", synced)
        val records = listOf(record(1, 250.0, "[00:01.00]x"), record(2, 209.0, null), record(3, 207.0, "[00:01.00]x"))

        assertEquals(3L, bestRecord(records, 208)?.id)
        assertEquals(1L, bestRecord(records, null)?.id)
    }

    @Test
    fun releaseTagsAreDroppedButOtherRecordingsAreNot() {
        assertEquals("Song", getMainTitle("Song - Remastered 2011"))
        assertEquals("Song", getMainTitle("Song - 2011 Remaster"))
        assertEquals("Song", getMainTitle("Song - Radio Edit"))
        assertEquals("Song - Live", getMainTitle("Song - Live"))
    }

    @Test
    fun busyHostIsRested() {
        val cooldown = HostCooldown()
        cooldown.rest("lrclib.net", 60)

        assertTrue(cooldown.isResting("lrclib.net"))
        assertTrue(!cooldown.isResting("lrc.red"))
    }
}
