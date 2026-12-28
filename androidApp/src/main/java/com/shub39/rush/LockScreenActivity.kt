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

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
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
 * [LockScreenService] via a full-screen intent when the device locks during playback.
 */
class LockScreenActivity : ComponentActivity() {
    private val unlockReceiver =
        object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == Intent.ACTION_USER_PRESENT) finish()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        // We are on screen now; remove the full-screen-intent notification so
        // it does not sit as a banner over the lyrics.
        super.onCreate(savedInstanceState)
        runCatching {
            getSystemService(android.app.NotificationManager::class.java).cancel(4202)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(
                unlockReceiver,
                IntentFilter(Intent.ACTION_USER_PRESENT),
                Context.RECEIVER_NOT_EXPORTED,
            )
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(unlockReceiver, IntentFilter(Intent.ACTION_USER_PRESENT))
        }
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
                    action = viewModel::onAction,
                    onPauseOrResume = { viewModel.onAction(LyricsPageAction.OnPauseOrResume) },
                    onPlayNext = { viewModel.onAction(LyricsPageAction.OnPlayNext) },
                    onPlayPrevious = { viewModel.onAction(LyricsPageAction.OnPlayPrevious) },
                )
            }
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(unlockReceiver) }
        super.onDestroy()
    }
}
