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
package com.shub39.rush.shared.core.dataclasses

data class ParsedLine(
    val text: String,
    val startTime: Double,
    val words: List<ParsedWord>,
    val agent: String? = null,
    /** Line end from the TTML `end` attribute; 0 when unknown. */
    val endTime: Double = 0.0,
    val isBackground: Boolean = false,
    val backgroundLines: List<ParsedLine> = emptyList(),
)

/** Effective end: explicit line end, else last word end, else start. */
val ParsedLine.effectiveEndTime: Double
    get() = maxOf(endTime, words.lastOrNull()?.endTime ?: 0.0, startTime)
