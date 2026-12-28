package com.shub39.rush.shared.ui

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import java.io.File

/** Downloads an update APK and opens the system installer when done. */
object UpdateInstaller {
    fun downloadAndInstall(context: Context, url: String): Boolean =
        runCatching { downloadAndInstallInternal(context, url) }.getOrDefault(false)

    private fun downloadAndInstallInternal(rawContext: Context, url: String): Boolean {
        // Application context: the completion receiver must not leak an Activity.
        val context = rawContext.applicationContext
        if (!url.startsWith("https://github.com/Shion6491/Lyrixa/releases/download/")) return false
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                !context.packageManager.canRequestPackageInstalls()
        ) {
            runCatching {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + context.packageName),
                    )
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            Toast.makeText(
                    context,
                    "Allow installing apps from Lyrixa, then tap update again",
                    Toast.LENGTH_LONG,
                )
                .show()
            return true
        }
        // DownloadManager runs in another process and cannot write to the
        // app's internal cache; external files dir is the writable spot.
        val dir =
            File(context.getExternalFilesDir(null), "updates").apply { mkdirs() }
        val file = File(dir, "Lyrixa-update.apk")
        if (file.exists()) file.delete()
        val request =
            DownloadManager.Request(Uri.parse(url))
                .setTitle("Lyrixa update")
                .setDescription("Downloading update")
                .setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                )
                .setDestinationUri(Uri.fromFile(file))
                .setMimeType("application/vnd.android.package-archive")
        val manager = context.getSystemService(DownloadManager::class.java)
        val downloadId = manager.enqueue(request)
        val receiver =
            object : BroadcastReceiver() {
                override fun onReceive(ctx: Context, intent: Intent) {
                    val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
                    if (id != downloadId) return
                    runCatching { ctx.unregisterReceiver(this) }
                    val successful =
                        runCatching {
                            manager.query(DownloadManager.Query().setFilterById(downloadId)).use {
                                cursor ->
                                cursor.moveToFirst() &&
                                    cursor.getInt(
                                        cursor.getColumnIndexOrThrow(
                                            DownloadManager.COLUMN_STATUS
                                        )
                                    ) == DownloadManager.STATUS_SUCCESSFUL
                            }
                        }
                            .getOrDefault(false)
                    if (!successful || !file.exists()) {
                        Toast.makeText(
                                ctx,
                                "Update download failed. Try again from About.",
                                Toast.LENGTH_LONG,
                            )
                            .show()
                        return
                    }
                    val uri =
                        FileProvider.getUriForFile(
                            ctx,
                            ctx.packageName + ".provider",
                            file,
                        )
                    val install =
                        Intent(Intent.ACTION_VIEW)
                            .setDataAndType(uri, "application/vnd.android.package-archive")
                            .addFlags(
                                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                                    Intent.FLAG_ACTIVITY_NEW_TASK
                            )
                    runCatching { ctx.startActivity(install) }
                }
            }
        val filter = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            context.registerReceiver(receiver, filter)
        }
        // Backstop: never leave the receiver registered forever if the
        // download is cancelled without a completion broadcast.
        android.os.Handler(android.os.Looper.getMainLooper())
            .postDelayed({ runCatching { context.unregisterReceiver(receiver) } }, 10 * 60_000L)
        Toast.makeText(context, "Downloading update...", Toast.LENGTH_SHORT).show()
        return true
    }
}

@Composable
actual fun rememberUpdateInstaller(): (String) -> Boolean {
    val context = LocalContext.current
    return remember(context) { { url -> UpdateInstaller.downloadAndInstall(context, url) } }
}
