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
package com.shub39.rush.shared.core.listener

/**
 * Where playback is now. A media session only reports the position at its last state update, so a
 * playing track has to be advanced by the time passed since then.
 */
fun estimatePlaybackPosition(
    position: Long,
    lastUpdateTime: Long,
    now: Long,
    speed: Float,
    advancing: Boolean,
): Long {
    val elapsed =
        if (advancing && lastUpdateTime > 0L) ((now - lastUpdateTime) * speed).toLong() else 0L
    return (position + elapsed).coerceAtLeast(0L)
}

/**
 * Which session to follow: keep the current one while it plays, else take one that is playing,
 * else stay on the current one (paused), else the first.
 */
fun <T> pickSession(sessions: List<T>, current: T?, isPlaying: (T) -> Boolean): T? {
    val kept = sessions.firstOrNull { it == current }
    if (kept != null && isPlaying(kept)) return kept
    return sessions.firstOrNull(isPlaying) ?: kept ?: sessions.firstOrNull()
}
