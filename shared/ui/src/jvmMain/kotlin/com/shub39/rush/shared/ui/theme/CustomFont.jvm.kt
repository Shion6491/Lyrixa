package com.shub39.rush.shared.ui.theme

import androidx.compose.ui.text.font.FontFamily
import java.awt.Font
import java.io.File

actual suspend fun saveCustomFont(bytes: ByteArray, extension: String): String {
    val dir = File(System.getProperty("user.home"), ".lyrixa/fonts").apply { mkdirs() }
    val file = File(dir, "custom_font.$extension")
    file.writeBytes(bytes)
    return file.absolutePath
}

actual fun loadCustomFontFamily(path: String): FontFamily? =
    try {
        val file = File(path)
        if (!file.exists()) null
        else FontFamily(Font.createFont(Font.TRUETYPE_FONT, file))
    } catch (_: Exception) {
        null
    }
