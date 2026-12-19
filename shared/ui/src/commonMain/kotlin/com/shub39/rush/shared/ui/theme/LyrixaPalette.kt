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
package com.shub39.rush.shared.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Lyrixa's visual identity: deep matte navy, silver text, cyan and violet accents.
 *
 * Applied on top of the generated scheme so light/dark mode, AMOLED and font choices keep
 * working, while the surfaces and accents always read as Lyrixa.
 */
fun ColorScheme.lyrixa(isDark: Boolean): ColorScheme =
    if (isDark) {
        copy(
            primary = Color(0xFF67E8F9),
            onPrimary = Color(0xFF062A33),
            primaryContainer = Color(0xFF0E3A4A),
            onPrimaryContainer = Color(0xFFCFFAFE),
            secondary = Color(0xFFA5B4FC),
            onSecondary = Color(0xFF1E1B4B),
            secondaryContainer = Color(0xFF2A2A5E),
            onSecondaryContainer = Color(0xFFE0E7FF),
            tertiary = Color(0xFFC4B5FD),
            onTertiary = Color(0xFF2E1065),
            tertiaryContainer = Color(0xFF3B2A6B),
            onTertiaryContainer = Color(0xFFEDE9FE),
            background = Color(0xFF050914),
            onBackground = Color(0xFFE6EDF7),
            surface = Color(0xFF070D1C),
            onSurface = Color(0xFFE6EDF7),
            surfaceVariant = Color(0xFF16213A),
            onSurfaceVariant = Color(0xFFA9B7CC),
            surfaceTint = Color(0xFF67E8F9),
            inverseSurface = Color(0xFFE6EDF7),
            inverseOnSurface = Color(0xFF0B1224),
            outline = Color(0xFF5B6B85),
            outlineVariant = Color(0xFF26334D),
            surfaceDim = Color(0xFF050914),
            surfaceBright = Color(0xFF1B2947),
            surfaceContainerLowest = Color(0xFF03060F),
            surfaceContainerLow = Color(0xFF0A1122),
            surfaceContainer = Color(0xFF0E172E),
            surfaceContainerHigh = Color(0xFF14203C),
            surfaceContainerHighest = Color(0xFF1B2947),
        )
    } else {
        copy(
            primary = Color(0xFF0369A1),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFCFFAFE),
            onPrimaryContainer = Color(0xFF083344),
            secondary = Color(0xFF4F46E5),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFE0E7FF),
            onSecondaryContainer = Color(0xFF1E1B4B),
            tertiary = Color(0xFF7C3AED),
            onTertiary = Color.White,
            tertiaryContainer = Color(0xFFEDE9FE),
            onTertiaryContainer = Color(0xFF2E1065),
            background = Color(0xFFF2F6FC),
            onBackground = Color(0xFF0B1B33),
            surface = Color(0xFFF7FAFF),
            onSurface = Color(0xFF0B1B33),
            surfaceVariant = Color(0xFFDCE7F5),
            onSurfaceVariant = Color(0xFF44546E),
            surfaceTint = Color(0xFF0369A1),
            inverseSurface = Color(0xFF0B1B33),
            inverseOnSurface = Color(0xFFE6EDF7),
            outline = Color(0xFF7A8CA6),
            outlineVariant = Color(0xFFC3D2E6),
            surfaceDim = Color(0xFFDCE7F5),
            surfaceBright = Color.White,
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = Color(0xFFEFF5FD),
            surfaceContainer = Color(0xFFE6EEF9),
            surfaceContainerHigh = Color(0xFFDCE7F5),
            surfaceContainerHighest = Color(0xFFCFDEF2),
        )
    }
