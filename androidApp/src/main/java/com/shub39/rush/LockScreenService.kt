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

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import com.shub39.rush.shared.core.listener.MediaListener

/**
 * Watches for the screen turning off/on while music is playing and posts a full-screen
 * intent notification, which launches [LockScreenActivity] over the lock screen.
 * This is the same mechanism alarm/call apps (and Musixmatch-style lock screens) use;
 * it needs the USE_FULL_SCREEN_INTENT special access on Android 14+.
 */
class LockScreenService : Service() {
    private var receiver: BroadcastReceiver? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        MediaListener.startListening(this)
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_SERVICE,
                "Lock screen lyrics",
                NotificationManager.IMPORTANCE_MIN,
            )
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_FULL_SCREEN,
                "Lock screen lyrics (full screen)",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setSound(null, null)
                enableVibration(false)
            }
        )
        val notification =
            Notification.Builder(this, CHANNEL_SERVICE)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle("Lyrixa lock screen lyrics")
                .setContentText("Lyrics will show over the lock screen while music plays")
                .setOngoing(true)
                .setVisibility(Notification.VISIBILITY_SECRET)
                .build()
        startForeground(
            NOTIFICATION_SERVICE,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
        )

        val screenReceiver =
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    when (intent.action) {
                        Intent.ACTION_SCREEN_OFF -> {
                            // Never relaunch on screen-off: the full-screen
                            // intent would turn the display back on after the
                            // user pressed power to sleep, draining battery.
                            // Lyrics reappear on the next manual screen-on.
                            getSystemService(NotificationManager::class.java)
                                .cancel(NOTIFICATION_FULL_SCREEN)
                        }
                        Intent.ACTION_SCREEN_ON -> {
                            val keyguard = getSystemService(KeyguardManager::class.java)
                            if (keyguard?.isKeyguardLocked == true) maybeShow()
                        }
                        Intent.ACTION_USER_PRESENT ->
                            getSystemService(NotificationManager::class.java)
                                .cancel(NOTIFICATION_FULL_SCREEN)
                    }
                }
            }
        receiver = screenReceiver
        val filter =
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(screenReceiver, filter)
        }
    }

    private fun maybeShow() {
        val power = getSystemService(android.os.PowerManager::class.java)
        if (power?.isInteractive != true) return
        val speed = MediaListener.playbackSpeedFlow.replayCache.firstOrNull() ?: 0f
        if (speed == 0f) return
        val intent =
            Intent(this, LockScreenActivity::class.java).apply {
                flags =
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
        // With the "display over other apps" permission, Android lets us launch
        // directly from the background; the full-screen intent below is the fallback.
        runCatching { startActivity(intent) }
        // Direct launch works with the overlay permission; the full-screen
        // notification is only a fallback and must not linger (it also
        // blocks powering the screen off right after lyrics appear).
        if (android.provider.Settings.canDrawOverlays(this)) return
        val pendingIntent =
            PendingIntent.getActivity(
                this,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val notification =
            Notification.Builder(this, CHANNEL_FULL_SCREEN)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle("Lyrixa")
                .setContentText("Lyrics")
                .setCategory(Notification.CATEGORY_CALL)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setFullScreenIntent(pendingIntent, true)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                // The activity usually launches directly; this notification is
                // only the fallback, so it must not linger as a heads-up
                // banner over the lyrics. LockScreenActivity cancels it on
                // start, and it times out on its own as a backstop.
                .setTimeoutAfter(1000)
                .build()
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_FULL_SCREEN, notification)
    }

    override fun onDestroy() {
        receiver?.let { runCatching { unregisterReceiver(it) } }
        receiver = null
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_SERVICE = "lock_screen_service_v2"
        private const val CHANNEL_FULL_SCREEN = "lock_screen_full_screen"
        private const val NOTIFICATION_SERVICE = 4201
        const val NOTIFICATION_FULL_SCREEN = 4202

        fun start(context: Context) {
            val intent = Intent(context, LockScreenService::class.java)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, LockScreenService::class.java))
        }
    }
}
