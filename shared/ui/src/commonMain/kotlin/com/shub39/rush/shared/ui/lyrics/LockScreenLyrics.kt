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
package com.shub39.rush.shared.ui.lyrics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.shub39.rush.shared.core.enums.LyricsBackground
import com.shub39.rush.shared.ui.conditional
import com.shub39.rush.shared.ui.fadeTopToBottom
import com.shub39.rush.shared.ui.lyrics.component.LineSyncedLyrics
import com.shub39.rush.shared.ui.lyrics.component.SyllableSyncedLyrics
import org.jetbrains.compose.resources.painterResource
import rush.shared.ui.generated.resources.*

/**
 * Lock-screen view: Spotify Canvas (or artwork) full-bleed, synced lyrics over it, and a
 * playback card at the bottom. The quote button toggles between Canvas-only and
 * Canvas + lyrics, like the iOS lock screen.
 */
@Composable
fun LockScreenLyrics(
    state: LyricsPageState,
    playbackInfo: PlaybackInfo,
    action: (LyricsPageAction) -> Unit,
    onPauseOrResume: () -> Unit,
    onPlayNext: () -> Unit,
    onPlayPrevious: () -> Unit,
) {
    val song = (state.lyricsState as? LyricsState.Loaded)?.song
    var showLyrics by remember { mutableStateOf(true) }

    val playing = playbackInfo.speed != 0f
    val lazyListState = rememberLazyListState()
    val backdrop = rememberLayerBackdrop()

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
      Box(modifier = Modifier.fillMaxSize().layerBackdrop(backdrop)) {
        ApplyLyricsBackground(
            background = LyricsBackground.SPOTIFY_CANVAS,
            artUrl = song?.artUrl,
            canvasUrl = state.canvasUrl,
            canvasWifiOnly = state.canvasWifiOnly,
            cardBackground = Color.Black,
            waveData = null,
            waveColors = getWaveColors(state),
            hypnoticColor1 = Color.White,
            hypnoticColor2 = Color.Gray,
            blurred = showLyrics,
        )

        if (showLyrics && song != null) {
            // Same full-screen synced lyrics as the app: syllable sync when TTML is
            // available, line sync otherwise.
            val lyricsModifier =
                Modifier.fillMaxSize()
                    .statusBarsPadding()
                    .padding(top = 48.dp, bottom = 104.dp)
                    .fadeTopToBottom(progressiveBlur = false)
            when {
                song.ttmlLyrics != null ->
                    SyllableSyncedLyrics(
                        state = state,
                        playbackInfo = playbackInfo,
                        lazyListState = lazyListState,
                        cardContent = Color.White,
                        action = action,
                        modifier = lyricsModifier,
                    )
                song.syncedLyrics != null ->
                    LineSyncedLyrics(
                        state = state,
                        playbackInfo = playbackInfo,
                        lazyListState = lazyListState,
                        cardContent = Color.White,
                        action = action,
                        modifier = lyricsModifier,
                    )
                song.lyrics.isNotEmpty() ->
                    Text(
                        text = song.lyrics.joinToString("\n") { it.value },
                        color = Color.White.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier =
                            lyricsModifier
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 24.dp),
                    )
            }
        }

      }

        Row(
            modifier =
                Modifier.align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 20.dp)
                    .conditional(state.liquidGlass) {
                        drawBackdrop(
                            backdrop = backdrop,
                            shape = { RoundedCornerShape(50) },
                            effects = {
                                vibrancy()
                                blur(2.dp.toPx())
                                lens(16.dp.toPx(), 32.dp.toPx())
                            },
                            onDrawSurface = { drawRect(Color.White.copy(alpha = 0.18f)) },
                        )
                    }
                    .conditional(!state.liquidGlass) {
                        clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.45f))
                    }
                    .padding(start = 18.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song?.title ?: "Lyrixa",
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = song?.artists.orEmpty(),
                    color = Color.White.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onPlayPrevious, modifier = Modifier.size(40.dp)) {
                Icon(
                    painter = painterResource(Res.drawable.skip_previous),
                    contentDescription = "Previous",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp),
                )
            }
            IconButton(onClick = onPauseOrResume, modifier = Modifier.size(44.dp)) {
                Icon(
                    painter =
                        painterResource(if (playing) Res.drawable.pause else Res.drawable.play),
                    contentDescription = if (playing) "Pause" else "Play",
                    tint = Color.White,
                    modifier = Modifier.size(30.dp),
                )
            }
            IconButton(onClick = onPlayNext, modifier = Modifier.size(40.dp)) {
                Icon(
                    painter = painterResource(Res.drawable.skip_next),
                    contentDescription = "Next",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp),
                )
            }
            IconButton(
                onClick = { showLyrics = !showLyrics },
                modifier =
                    Modifier.size(40.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (showLyrics) Color.White.copy(alpha = 0.85f)
                            else Color.Transparent
                        ),
            ) {
                Icon(
                    painter = painterResource(Res.drawable.quote),
                    contentDescription = "Toggle lyrics",
                    tint = if (showLyrics) Color.Black else Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
