package com.shub39.rush.shared.ui.lyrics

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Picture-in-picture state shared between the Android activity and the lyrics UI. */
object PipMode {
    var active by mutableStateOf(false)
    var enabled by mutableStateOf(true)
}
