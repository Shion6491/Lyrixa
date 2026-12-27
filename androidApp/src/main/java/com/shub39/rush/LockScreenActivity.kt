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
package com.shub39.rush

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shub39.rush.shared.ui.lyrics.LockScreenLyrics
import com.shub39.rush.shared.ui.lyrics.LyricsPageAction
import com.shub39.rush.shared.ui.viewmodels.LyricsVM
import org.koin.compose.viewmodel.koinViewModel

/**
 * Shown over the lock screen (Canvas + lyrics). Android does not let a third-party app
 * replace the playing app's lock-screen controls, so this is opened from the lyrics
 * screen's menu and then stays visible when the device is locked and woken.
 */
class LockScreenActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(false)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }
        enableEdgeToEdge()
        setContent {
            val viewModel = koinViewModel<LyricsVM>()
            val state by viewModel.state.collectAsStateWithLifecycle()
            val playbackInfo by viewModel.playbackInfo.collectAsStateWithLifecycle()
            MaterialTheme(colorScheme = darkColorScheme()) {
                LockScreenLyrics(
                    state = state,
                    playbackInfo = playbackInfo,
                    onPauseOrResume = { viewModel.onAction(LyricsPageAction.OnPauseOrResume) },
                    onPlayNext = { viewModel.onAction(LyricsPageAction.OnPlayNext) },
                    onPlayPrevious = { viewModel.onAction(LyricsPageAction.OnPlayPrevious) },
                )
            }
        }
    }
}
