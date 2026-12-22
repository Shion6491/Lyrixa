package com.shub39.rush.auto

import android.content.ComponentName
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.SystemClock
import android.support.v4.media.MediaBrowserCompat
import android.support.v4.media.MediaDescriptionCompat
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.media.MediaBrowserServiceCompat
import com.shub39.rush.shared.core.Result
import com.shub39.rush.shared.core.dataclasses.SearchResult
import com.shub39.rush.shared.core.interfaces.SongRepository
import com.shub39.rush.shared.core.listener.NotificationListener
import com.shub39.rush.shared.core.util.TTMLParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.koin.mp.KoinPlatform

/**
 * Android Auto surface for Lyrixa.
 *
 * Android Auto has no lyrics app category, so Lyrixa presents itself as a
 * media app: it mirrors the currently playing session (e.g. Spotify) into
 * its own MediaSession and puts the current synced lyric line into the
 * subtitle/artist metadata, which the car's Now Playing screen renders.
 * Transport commands from the car are forwarded to the source session.
 */
class LyricsAutoService : MediaBrowserServiceCompat() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var session: MediaSessionCompat
    private var source: MediaController? = null
    private var sourceCallback: MediaController.Callback? = null
    private var pollJob: Job? = null
    private var fetchJob: Job? = null

    private var trackKey: String? = null
    private var title: String = "Lyrixa"
    private var artist: String = ""
    private var album: String? = null
    private var durationMs: Long = 0L
    private var artwork: Bitmap? = null
    private var lines: List<Pair<Long, String>> = emptyList()
    private var currentLine: String = ""
    private var nextLine: String = ""

    override fun onCreate() {
        super.onCreate()
        session =
            MediaSessionCompat(this, "LyrixaAuto").apply {
                setCallback(
                    object : MediaSessionCompat.Callback() {
                        override fun onPlay() {
                            source?.transportControls?.play()
                        }

                        override fun onPause() {
                            source?.transportControls?.pause()
                        }

                        override fun onSkipToNext() {
                            source?.transportControls?.skipToNext()
                        }

                        override fun onSkipToPrevious() {
                            source?.transportControls?.skipToPrevious()
                        }

                        override fun onSeekTo(pos: Long) {
                            source?.transportControls?.seekTo(pos)
                        }

                        override fun onPlayFromMediaId(mediaId: String?, extras: Bundle?) {
                            source?.transportControls?.play()
                        }
                    }
                )
                isActive = true
            }
        sessionToken = session.sessionToken
        attachToSource()
        startPolling()
    }

    override fun onDestroy() {
        pollJob?.cancel()
        fetchJob?.cancel()
        detachSource()
        session.release()
        scope.cancel()
        super.onDestroy()
    }

    override fun onGetRoot(
        clientPackageName: String,
        clientUid: Int,
        rootHints: Bundle?,
    ): BrowserRoot = BrowserRoot(ROOT_ID, null)

    override fun onLoadChildren(
        parentId: String,
        result: MediaBrowserServiceCompat.Result<MutableList<MediaBrowserCompat.MediaItem>>,
    ) {
        val item =
            MediaBrowserCompat.MediaItem(
                MediaDescriptionCompat.Builder()
                    .setMediaId(NOW_PLAYING_ID)
                    .setTitle(getString(com.shub39.rush.R.string.auto_now_playing_lyrics))
                    .setSubtitle(getString(com.shub39.rush.R.string.auto_now_playing_lyrics_desc))
                    .build(),
                MediaBrowserCompat.MediaItem.FLAG_PLAYABLE,
            )
        result.sendResult(mutableListOf(item))
    }

    /** Finds the active playback session that is not our own and follows it. */
    private fun attachToSource() {
        try {
            val manager = getSystemService(MediaSessionManager::class.java) ?: return
            val component = ComponentName(this, NotificationListener::class.java)
            val controllers =
                manager.getActiveSessions(component).filter { it.packageName != packageName }
            val chosen =
                controllers.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
                    ?: controllers.firstOrNull()
            if (chosen?.sessionToken == source?.sessionToken) return
            detachSource()
            source = chosen
            if (chosen != null) {
                val callback =
                    object : MediaController.Callback() {
                        override fun onMetadataChanged(metadata: MediaMetadata?) {
                            onSourceMetadata(chosen, metadata)
                        }

                        override fun onPlaybackStateChanged(state: PlaybackState?) {
                            publishPlaybackState(state)
                        }

                        override fun onSessionDestroyed() {
                            attachToSource()
                        }
                    }
                sourceCallback = callback
                chosen.registerCallback(callback)
                onSourceMetadata(chosen, chosen.metadata)
                publishPlaybackState(chosen.playbackState)
            }
        } catch (_: SecurityException) {
            // Notification access not granted yet; the car shows the placeholder.
            publishMetadata()
        }
    }

    private fun detachSource() {
        val callback = sourceCallback
        if (callback != null) source?.unregisterCallback(callback)
        sourceCallback = null
        source = null
    }

    private fun onSourceMetadata(controller: MediaController, metadata: MediaMetadata?) {
        if (metadata == null) return
        val newTitle = metadata.getString(MediaMetadata.METADATA_KEY_TITLE) ?: return
        val newArtist =
            metadata.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                ?: ""
        val key = "$newTitle|$newArtist"
        title = newTitle
        artist = newArtist
        album = metadata.getString(MediaMetadata.METADATA_KEY_ALBUM)
        durationMs = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION)
        artwork =
            metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        if (key != trackKey) {
            trackKey = key
            lines = emptyList()
            currentLine = ""
            nextLine = ""
            fetchLyrics(newTitle, newArtist, album)
        }
        publishMetadata()
        publishPlaybackState(controller.playbackState)
    }

    private fun fetchLyrics(title: String, artist: String, album: String?) {
        fetchJob?.cancel()
        fetchJob =
            scope.launch(Dispatchers.IO) {
                val repository = KoinPlatform.getKoin().get<SongRepository>()
                val result =
                    repository.fetchSong(
                        SearchResult(
                            // Unique negative id per track so car playback never
                            // overwrites a single shared DB row.
                            id = -(kotlin.math.abs("$title|$artist".hashCode().toLong()) + 2),
                            title = title,
                            artist = artist,
                            album = album,
                            artUrl = "",
                            url = "",
                        )
                    )
                if (result is Result.Success) {
                    val song = result.data
                    val parsed =
                        when {
                            !song.ttmlLyrics.isNullOrBlank() ->
                                TTMLParser.parseTTML(song.ttmlLyrics!!).map {
                                    (it.startTime * 1000).toLong() to it.text
                                }
                            !song.syncedLyrics.isNullOrBlank() ->
                                parseLrc(song.syncedLyrics!!)
                            else -> emptyList()
                        }
                    launch(Dispatchers.Main) {
                        lines = parsed.filter { it.second.isNotBlank() }.sortedBy { it.first }
                        updateCurrentLine()
                    }
                }
            }
    }

    private fun parseLrc(lrc: String): List<Pair<Long, String>> {
        val regex = Regex("""\[(\d+):(\d+)(?:[.:](\d+))?]""")
        return lrc.lines().flatMap { line ->
            val matches = regex.findAll(line).toList()
            val text = line.replace(regex, "").trim()
            matches.map { match ->
                val minutes = match.groupValues[1].toLong()
                val seconds = match.groupValues[2].toLong()
                val fraction = match.groupValues[3].padEnd(3, '0').take(3).toLongOrNull() ?: 0L
                (minutes * 60_000 + seconds * 1_000 + fraction) to text
            }
        }
    }

    private fun startPolling() {
        pollJob =
            scope.launch {
                while (isActive) {
                    if (source == null) attachToSource()
                    updateCurrentLine()
                    delay(500)
                }
            }
    }

    private fun currentPositionMs(): Long {
        val state = source?.playbackState ?: return 0L
        val elapsed =
            if (state.state == PlaybackState.STATE_PLAYING) {
                ((SystemClock.elapsedRealtime() - state.lastPositionUpdateTime) *
                        state.playbackSpeed)
                    .toLong()
            } else {
                0L
            }
        return (state.position + elapsed).coerceAtLeast(0L)
    }

    private fun updateCurrentLine() {
        if (lines.isEmpty()) return
        val position = currentPositionMs()
        val index = lines.indexOfLast { it.first <= position }
        val line = if (index >= 0) lines[index].second else ""
        val next = if (index + 1 in lines.indices) lines[index + 1].second else ""
        if (line != currentLine || next != nextLine) {
            currentLine = line
            nextLine = next
            publishMetadata()
        }
    }

    private fun publishMetadata() {
        // Head units render title + subtitle only; the description field
        // (where the next line used to go) is ignored, so both lines ride
        // in the subtitle.
        val lyric =
            when {
                currentLine.isBlank() -> artist
                nextLine.isBlank() -> currentLine
                else -> "$currentLine\n$nextLine"
            }
        val builder =
            MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, title)
                .putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_TITLE, title)
                // The current lyric line rides in the artist/subtitle fields,
                // which is what the car's Now Playing screen renders.
                .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, lyric)
                .putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_SUBTITLE, lyric)
                .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, artist)
                .putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_DESCRIPTION, nextLine)
                .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, durationMs)
        artwork?.let {
            builder.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, it)
            builder.putBitmap(MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON, it)
        }
        session.setMetadata(builder.build())
    }

    private fun publishPlaybackState(state: PlaybackState?) {
        val compatState =
            when (state?.state) {
                PlaybackState.STATE_PLAYING -> PlaybackStateCompat.STATE_PLAYING
                PlaybackState.STATE_PAUSED -> PlaybackStateCompat.STATE_PAUSED
                PlaybackState.STATE_BUFFERING -> PlaybackStateCompat.STATE_BUFFERING
                else -> PlaybackStateCompat.STATE_STOPPED
            }
        session.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setState(compatState, currentPositionMs(), state?.playbackSpeed ?: 1f)
                .setActions(
                    PlaybackStateCompat.ACTION_PLAY or
                        PlaybackStateCompat.ACTION_PAUSE or
                        PlaybackStateCompat.ACTION_PLAY_PAUSE or
                        PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
                        PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
                        PlaybackStateCompat.ACTION_SEEK_TO
                )
                .build()
        )
    }

    private companion object {
        const val ROOT_ID = "lyrixa_root"
        const val NOW_PLAYING_ID = "now_playing"
    }
}
