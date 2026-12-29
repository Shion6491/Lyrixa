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
package com.shub39.rush.shared.core

import com.shub39.rush.shared.core.listener.estimatePlaybackPosition
import com.shub39.rush.shared.core.listener.pickSession
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlaybackRulesTest {
    @Test
    fun playingPositionAdvancesFromLastUpdate() {
        assertEquals(15_000, estimatePlaybackPosition(10_000, 1_000, 6_000, 1f, true))
        assertEquals(20_000, estimatePlaybackPosition(10_000, 1_000, 6_000, 2f, true))
    }

    @Test
    fun pausedOrUnknownUpdateTimeDoesNotAdvance() {
        assertEquals(10_000, estimatePlaybackPosition(10_000, 1_000, 6_000, 1f, false))
        assertEquals(10_000, estimatePlaybackPosition(10_000, 0, 6_000, 1f, true))
        assertEquals(0, estimatePlaybackPosition(-1, 0, 6_000, 1f, false))
    }

    @Test
    fun anotherPausedAppDoesNotTakeOver() {
        val playing = setOf("music")
        assertEquals("music", pickSession(listOf("video", "music"), "music") { it in playing })
    }

    @Test
    fun switchesToThePlayingAppWhenCurrentPauses() {
        val playing = setOf("video")
        assertEquals("video", pickSession(listOf("music", "video"), "music") { it in playing })
    }

    @Test
    fun staysOnPausedCurrentWhenNothingPlays() {
        assertEquals("b", pickSession(listOf("a", "b"), "b") { false })
        assertEquals("a", pickSession(listOf("a"), "gone") { false })
        assertNull(pickSession(emptyList<String>(), "gone") { false })
    }
}
