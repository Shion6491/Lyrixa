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
fun ColorScheme.lyrixa(
    isDark: Boolean,
    seedColor: Int = 0xFFFFFF,
    uiStyle: com.shub39.rush.shared.core.enums.UiStyle =
        com.shub39.rush.shared.core.enums.UiStyle.MATERIAL,
): ColorScheme {
    // A chosen seed color drives the accents through the generated scheme;
    // the default white seed keeps Lyrixa's cyan/violet identity. Surfaces
    // always stay deep navy / silver.
    val useSeed = seedColor != 0xFFFFFF && seedColor != 0xFF000000.toInt()
    if (uiStyle == com.shub39.rush.shared.core.enums.UiStyle.IOS) {
        return if (isDark) {
            copy(
                primary = Color(0xFF0A84FF),
                onPrimary = Color.White,
                primaryContainer = Color(0xFF0A84FF),
                onPrimaryContainer = Color.White,
                secondary = Color(0xFF64D2FF),
                tertiary = Color(0xFFBF5AF2),
                background = Color.Black,
                onBackground = Color.White,
                surface = Color.Black,
                onSurface = Color.White,
                surfaceVariant = Color(0xFF1C1C1E),
                onSurfaceVariant = Color(0xFF98989F),
                outline = Color(0xFF38383A),
                outlineVariant = Color(0xFF38383A),
                surfaceDim = Color.Black,
                surfaceBright = Color(0xFF2C2C2E),
                surfaceContainerLowest = Color.Black,
                surfaceContainerLow = Color(0xFF1C1C1E),
                surfaceContainer = Color(0xFF1C1C1E),
                surfaceContainerHigh = Color(0xFF2C2C2E),
                surfaceContainerHighest = Color(0xFF3A3A3C),
            )
        } else {
            copy(
                primary = Color(0xFF007AFF),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFDCEEFF),
                onPrimaryContainer = Color(0xFF003E7E),
                secondary = Color(0xFF32ADE6),
                tertiary = Color(0xFFAF52DE),
                background = Color(0xFFF2F2F7),
                onBackground = Color.Black,
                surface = Color(0xFFF2F2F7),
                onSurface = Color.Black,
                surfaceVariant = Color(0xFFE5E5EA),
                onSurfaceVariant = Color(0xFF8E8E93),
                outline = Color(0xFFC6C6C8),
                outlineVariant = Color(0xFFD1D1D6),
                surfaceDim = Color(0xFFE5E5EA),
                surfaceBright = Color.White,
                surfaceContainerLowest = Color.White,
                surfaceContainerLow = Color.White,
                surfaceContainer = Color.White,
                surfaceContainerHigh = Color.White,
                surfaceContainerHighest = Color(0xFFE5E5EA),
            )
        }
    }
    return if (isDark) {
        copy(
            primary = if (useSeed) primary else Color(0xFF67E8F9),
            onPrimary = if (useSeed) onPrimary else Color(0xFF062A33),
            primaryContainer = if (useSeed) primaryContainer else Color(0xFF0E3A4A),
            onPrimaryContainer = if (useSeed) onPrimaryContainer else Color(0xFFCFFAFE),
            secondary = if (useSeed) secondary else Color(0xFFA5B4FC),
            onSecondary = if (useSeed) onSecondary else Color(0xFF1E1B4B),
            secondaryContainer = if (useSeed) secondaryContainer else Color(0xFF2A2A5E),
            onSecondaryContainer = if (useSeed) onSecondaryContainer else Color(0xFFE0E7FF),
            tertiary = if (useSeed) tertiary else Color(0xFFC4B5FD),
            onTertiary = if (useSeed) onTertiary else Color(0xFF2E1065),
            tertiaryContainer = if (useSeed) tertiaryContainer else Color(0xFF3B2A6B),
            onTertiaryContainer = if (useSeed) onTertiaryContainer else Color(0xFFEDE9FE),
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
            primary = if (useSeed) primary else Color(0xFF0369A1),
            onPrimary = Color.White,
            primaryContainer = if (useSeed) primaryContainer else Color(0xFFCFFAFE),
            onPrimaryContainer = if (useSeed) onPrimaryContainer else Color(0xFF083344),
            secondary = if (useSeed) secondary else Color(0xFF4F46E5),
            onSecondary = Color.White,
            secondaryContainer = if (useSeed) secondaryContainer else Color(0xFFE0E7FF),
            onSecondaryContainer = if (useSeed) onSecondaryContainer else Color(0xFF1E1B4B),
            tertiary = if (useSeed) tertiary else Color(0xFF7C3AED),
            onTertiary = Color.White,
            tertiaryContainer = if (useSeed) tertiaryContainer else Color(0xFFEDE9FE),
            onTertiaryContainer = if (useSeed) onTertiaryContainer else Color(0xFF2E1065),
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
    }}
