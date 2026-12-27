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

import android.Manifest
import android.app.NotificationManager
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.ComposeRuntimeFlags
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ExperimentalComposeApi
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import coil3.ImageLoader
import com.shub39.rush.app.App
import com.shub39.rush.shared.ui.LocalWindowSizeClass
import com.shub39.rush.shared.core.interfaces.LyricsPagePreferences
import com.shub39.rush.shared.ui.lyrics.PipMode
import com.shub39.rush.shared.ui.rushmode.RushAction
import com.shub39.rush.shared.ui.rushmode.RushController
import com.skydoves.landscapist.coil3.LocalCoilImageLoader
import org.koin.compose.koinInject
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.koin.core.context.GlobalContext

class MainActivity : ComponentActivity() {
    /**
     * Rush mode is application scoped: starting it here (instead of from a screen) is what makes it
     * work on app startup and keep working while the user navigates.
     */
    private val rushController: RushController by lazy { GlobalContext.get().get() }

    private var fullScreenSettingsOpened = false
    private var overlaySettingsOpened = false
    private var lockScreenAutoEnabled = false

    private fun checkLockScreenPermissions() {
        if (!lockScreenAutoEnabled) return
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 4203)
            return
        }
        if (!overlaySettingsOpened && !Settings.canDrawOverlays(this)) {
            overlaySettingsOpened = true
            runCatching {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName"),
                    )
                )
            }
            return
        }
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                !fullScreenSettingsOpened &&
                !getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
        ) {
            fullScreenSettingsOpened = true
            runCatching {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                        Uri.parse("package:$packageName"),
                    )
                )
            }
        }
    }

    /** Starts/stops the lock-screen watcher and asks for the permissions it needs. */
    private fun observeLockScreenAuto() {
        val prefs: LyricsPagePreferences = GlobalContext.get().get()
        lifecycleScope.launch {
            prefs.getLockScreenAutoFlow().distinctUntilChanged().collect { enabled ->
                lockScreenAutoEnabled = enabled
                if (enabled) {
                    checkLockScreenPermissions()
                    LockScreenService.start(this@MainActivity)
                } else {
                    LockScreenService.stop(this@MainActivity)
                }
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Lyrics stay visible in a floating window when leaving the app.
        if (
            PipMode.enabled &&
                PipMode.lyricsVisible &&
                PipMode.playing &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                !isFinishing
        ) {
            runCatching {
                enterPictureInPictureMode(
                    PictureInPictureParams.Builder()
                        .setAspectRatio(Rational(16, 9))
                        .build()
                )
            }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: android.content.res.Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        PipMode.active = isInPictureInPictureMode
    }

    @OptIn(ExperimentalComposeApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installSplashScreen()
        enableEdgeToEdge()

        ComposeRuntimeFlags.isLinkBufferComposerEnabled = true

        rushController.start()
        observeLockScreenAuto()

        setContent {
            val windowSizeClass = currentWindowAdaptiveInfoV2().windowSizeClass
            val imageLoader = koinInject<ImageLoader>()

            CompositionLocalProvider(
                LocalWindowSizeClass provides windowSizeClass,
                LocalCoilImageLoader provides imageLoader,
            ) {
                App()
            }
        }
    }

    override fun onResume() {
        super.onResume()

        // Re-reads media access and re-arms the platform media session listener when granted
        rushController.onAction(RushAction.RefreshMediaAccess)
        checkLockScreenPermissions()
    }
}
