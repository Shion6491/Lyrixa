package com.shub39.rush.shared.ui.theme

import androidx.compose.ui.text.font.FontFamily

/** Saves an imported font file into app storage and returns its path. */
expect suspend fun saveCustomFont(bytes: ByteArray, extension: String): String

/** Loads a FontFamily from a saved custom font file, or null if unreadable. */
expect fun loadCustomFontFamily(path: String): FontFamily?
