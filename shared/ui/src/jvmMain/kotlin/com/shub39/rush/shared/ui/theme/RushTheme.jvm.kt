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

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import com.materialkolor.DynamicMaterialTheme
import com.shub39.rush.shared.core.dataclasses.Theme
import com.shub39.rush.shared.core.enums.AppTheme
import com.shub39.rush.shared.ui.LocalProgressiveBlurEnabled
import com.shub39.rush.shared.ui.toFontRes
import com.shub39.rush.shared.ui.toMPaletteStyle

@Composable
actual fun RushTheme(theme: Theme, content: @Composable (() -> Unit)) {
    val isDark =
        when (theme.appTheme) {
            AppTheme.SYSTEM -> isSystemInDarkTheme()
            AppTheme.DARK -> true
            AppTheme.LIGHT -> false
        }

    val styleTypography =
        when (theme.uiStyle) {
            com.shub39.rush.shared.core.enums.UiStyle.MONOLITH ->
                provideTypography(androidx.compose.ui.text.font.FontFamily.Monospace)
            com.shub39.rush.shared.core.enums.UiStyle.ACOUSTIC ->
                provideTypography(androidx.compose.ui.text.font.FontFamily.Serif)
            else -> null
        }

    CompositionLocalProvider(
        LocalProgressiveBlurEnabled provides theme.isProgressiveBlurEnabled,
        com.shub39.rush.shared.ui.LocalUiStyle provides theme.uiStyle,
    ) {
        DynamicMaterialTheme(
            seedColor = Color(theme.seedColor),
            isDark = isDark,
            isAmoled = theme.withAmoled,
            style = theme.style.toMPaletteStyle(),
            typography =
                styleTypography
                    ?: if (theme.font == com.shub39.rush.shared.core.enums.Fonts.CUSTOM) {
                    theme.customFontPath?.let { loadCustomFontFamily(it) }
                        ?.let { provideTypography(it) }
                        ?: provideTypography(theme.font.toFontRes())
                } else {
                    provideTypography(theme.font.toFontRes())
                },
        ) {
            MaterialTheme(
                colorScheme = MaterialTheme.colorScheme.lyrixa(isDark, theme.seedColor, theme.uiStyle),
                typography = MaterialTheme.typography,
                content = content,
            )
        }
    }
}
