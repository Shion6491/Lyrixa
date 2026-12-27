package com.shub39.rush.shared.ui.lyrics

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Picture-in-picture state shared between the Android activity and the lyrics UI. */
object PipMode {
    var active by mutableStateOf(false)
    var enabled by mutableStateOf(true)

    /** True only while the lyrics screen itself is composed (not home/settings). */
    var lyricsVisible by mutableStateOf(false)

    /** True only while music is actually playing and lyrics are loaded. */
    var playing by mutableStateOf(false)
}
