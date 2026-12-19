package com.shub39.rush.shared.ui.theme

import android.content.Context
import android.graphics.Typeface
import androidx.compose.ui.text.font.FontFamily
import java.io.File
import org.koin.mp.KoinPlatform

actual suspend fun saveCustomFont(bytes: ByteArray, extension: String): String {
    val context = KoinPlatform.getKoin().get<Context>()
    val dir = File(context.filesDir, "fonts").apply { mkdirs() }
    val file = File(dir, "custom_font.$extension")
    file.writeBytes(bytes)
    return file.absolutePath
}

actual fun loadCustomFontFamily(path: String): FontFamily? =
    try {
        val file = File(path)
        if (!file.exists()) null
        else FontFamily(Typeface.createFromFile(file))
    } catch (_: Exception) {
        null
    }
