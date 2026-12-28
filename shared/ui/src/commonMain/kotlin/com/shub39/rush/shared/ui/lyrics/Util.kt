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

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.materialkolor.ktx.blend
import com.materialkolor.ktx.darken
import com.materialkolor.ktx.lighten
import com.shub39.rush.shared.core.dataclasses.Lyric
import com.shub39.rush.shared.core.dataclasses.Song
import com.shub39.rush.shared.core.dataclasses.SongUi
import com.shub39.rush.shared.core.dataclasses.WaveColors
import com.shub39.rush.shared.core.enums.LyricsAlignment
import com.shub39.rush.shared.core.enums.LyricsBackground
import com.shub39.rush.shared.core.util.TTMLParser
import com.shub39.rush.shared.ui.component.ArtFromUrl
import com.shub39.rush.shared.ui.component.CurveVisualizer
import com.shub39.rush.shared.ui.component.GradientVisualizer
import com.shub39.rush.shared.ui.component.HypnoticVisualizer
import com.shub39.rush.shared.ui.component.WaveVisualizer
import com.shub39.rush.shared.ui.generateGradientColors
import com.shub39.rush.shared.ui.lyrics.component.CanvasVideoBackground
import com.shub39.rush.shared.ui.lyrics.component.rememberIsWifiConnected

expect fun calculateGlowMultiplier(waveData: List<Byte>?): Float

@Composable expect fun ManageSystemBars(fullscreen: Boolean)

fun breakLyrics(lyrics: String): List<Map.Entry<Int, String>> {
    if (lyrics.isEmpty()) return emptyList()
    val lines = lyrics.lines()
    val map = mutableMapOf<Int, String>()
    for (i in lines.indices) {
        map[i] = lines[i].trim()
    }
    return map.entries.toList()
}

fun parseLyrics(lyricsString: String): List<Lyric>? {
    val seenTimes = mutableSetOf<Long>()

    return try {
        listOf(Lyric(0, ""))
            .plus(
                lyricsString.lines().mapNotNull { line ->
                    val parts = line.split("]")
                    if (parts.size == 2) {
                        val time =
                            parts[0].removePrefix("[").split(":").let { (minutes, seconds) ->
                                minutes.toLong() * 60 * 1000 + (seconds.toDouble() * 1000).toLong()
                            }
                        if (time in seenTimes) {
                            null
                        } else {
                            seenTimes.add(time)
                            val text = parts[1]
                            Lyric(time, text.trim())
                        }
                    } else {
                        null
                    }
                }
            )
    } catch (_: Exception) {
        null
    }
}

fun updateSelectedLines(
    selectedLines: Map<Int, String>,
    key: Int,
    value: String,
    maxSelections: Int = 6,
): Map<Int, String> {
    return if (!selectedLines.contains(key) && selectedLines.size < maxSelections) {
        selectedLines.plus(key to value)
    } else {
        selectedLines.minus(key)
    }
}

fun getCurrentLyricIndex(playbackPosition: Long, lyrics: List<Lyric>): Int {
    val started = lyrics.indexOfLast { it.time <= playbackPosition }
    if (started < 0) return 0
    if (lyrics[started].text.isNotBlank()) return started

    // Empty line = instrumental gap. Providers often stamp it before the
    // previous line has finished, or only a moment before the next line,
    // which yanked the highlight to the dots mid-lyric. Stay on the
    // previous sung line unless this is a real, long gap.
    val previous = (started - 1 downTo 0).firstOrNull { lyrics[it].text.isNotBlank() }
        ?: return started
    val next = lyrics.getOrNull(started + 1)
    val gapMs = (next?.time ?: Long.MAX_VALUE) - lyrics[started].time
    return if (gapMs < INSTRUMENTAL_MIN_GAP_MS) previous else started
}

const val INSTRUMENTAL_MIN_GAP_MS = 4_000L

fun calculateLineProgress(currentTime: Long, startTime: Double, nextTime: Double?): Float {
    return nextTime?.let { nt ->
        val currentSecs = currentTime / 1000.0
        val denom = (nt - startTime).toFloat()
        if (denom <= 0f) 1f else ((currentSecs - startTime).toFloat() / denom).coerceIn(0f, 1f)
    } ?: 1f
}

fun getNextLyricTime(index: Int, lyrics: List<Lyric>): Long? {
    return lyrics.getOrNull(index + 1)?.time
}

@Composable
fun getHypnoticColors(state: LyricsPageState): Pair<Color, Color> {
    val hypnoticColor1 by
        animateColorAsState(
            targetValue =
                when (state.cardColors) {
                    MUTED -> Color(state.extractedColors.cardBackgroundMuted)
                    CUSTOM -> Color(state.mCardBackground)
                    VIBRANT -> Color(state.extractedColors.cardBackgroundDominant)
                }.lighten(2f),
            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
            label = "hypnotic color 1",
        )
    val hypnoticColor2 by
        animateColorAsState(
            targetValue =
                when (state.cardColors) {
                    MUTED -> Color(state.extractedColors.cardBackgroundMuted)
                    CUSTOM -> Color(state.mCardBackground)
                    VIBRANT -> Color(state.extractedColors.cardBackgroundDominant)
                }.darken(2f),
            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
            label = "hypnotic color 2",
        )
    return Pair(hypnoticColor1, hypnoticColor2)
}

@Composable
fun getCardColors(state: LyricsPageState): Pair<Color, Color> {
    val cardBackground by
        animateColorAsState(
            targetValue =
                when (state.cardColors) {
                    MUTED -> Color(state.extractedColors.cardBackgroundMuted)
                    CUSTOM -> Color(state.mCardBackground)
                    VIBRANT -> Color(state.extractedColors.cardBackgroundDominant)
                },
            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
            label = "cardBackground",
        )
    val cardContent by
        animateColorAsState(
            // Lyrics text is always white, regardless of extracted colors.
            targetValue = Color.White,
            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
            label = "cardContent",
        )
    return Pair(cardBackground.copy(alpha = 1f), cardContent.copy(alpha = 1f))
}

@Composable
fun getWaveColors(state: LyricsPageState): WaveColors {
    val cardBackground by
        animateColorAsState(
            targetValue =
                when (state.cardColors) {
                    MUTED -> Color(state.extractedColors.cardBackgroundMuted)
                    VIBRANT -> Color(state.extractedColors.cardBackgroundDominant)
                    CUSTOM -> Color(state.mCardBackground)
                },
            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        )
    val cardWaveBackground by
        animateColorAsState(
            targetValue =
                when (state.cardColors) {
                    MUTED ->
                        Color(state.extractedColors.cardBackgroundMuted)
                            .blend(Color(state.extractedColors.cardBackgroundDominant), 0.25f)
                            .darken(1.5f)

                    VIBRANT ->
                        Color(state.extractedColors.cardBackgroundDominant)
                            .blend(Color(state.extractedColors.cardBackgroundMuted), 0.25f)
                            .lighten(1.5f)

                    CUSTOM -> Color(state.mCardBackground).blend(Color(state.mCardContent), 0.25f)
                },
            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        )

    return WaveColors(
        cardBackground = cardBackground.toArgb(),
        cardWaveBackground = cardWaveBackground.toArgb(),
    )
}

fun LyricsAlignment.toTransformOrigin(): TransformOrigin {
    return when (this) {
        START -> TransformOrigin(0f, 0.5f)
        CENTER -> TransformOrigin(0.5f, 0.5f)
        END -> TransformOrigin(1f, 0.5f)
    }
}


/**
 * Fades content in only around the vertical center: transparent at the top
 * and bottom edges, fully visible in the middle. Layered over a strongly
 * blurred copy of the same artwork, this gives a background whose blur is
 * heavy at the edges and light in the center, where the cover art shows
 * through almost clearly.
 */
private fun Modifier.centerFadeMask(): Modifier =
    this.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithContent {
            drawContent()
            drawRect(
                brush =
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.32f to Color.Black,
                        0.68f to Color.Black,
                        1f to Color.Transparent,
                    ),
                blendMode = BlendMode.DstIn,
            )
        }

@Composable
fun BoxScope.ApplyLyricsBackground(
    background: LyricsBackground,
    artUrl: String?,
    canvasUrl: String? = null,
    canvasWifiOnly: Boolean = true,
    cardBackground: Color,
    waveData: List<Byte>?,
    waveColors: WaveColors,
    hypnoticColor1: Color,
    hypnoticColor2: Color,
    // False = artwork/Canvas only, completely clear (lock screen with
    // lyrics toggled off).
    blurred: Boolean = true,
) {
    when (background) {
        ALBUM_ART -> {
            // Heavy blur everywhere, then a lightly blurred copy faded in
            // around the center so the cover art is almost clear there.
            // (Restored: the glow is worth the transition cost.)
            ArtFromUrl(
                imageUrl = artUrl,
                modifier =
                    Modifier.matchParentSize()
                        .scale(1.3f)
                        .blur(36.dp, BlurredEdgeTreatment.Unbounded),
            )
            ArtFromUrl(
                imageUrl = artUrl,
                modifier =
                    Modifier.matchParentSize()
                        .scale(1.3f)
                        .blur(6.dp, BlurredEdgeTreatment.Unbounded)
                        .centerFadeMask(),
            )

            Box(
                modifier =
                    Modifier.matchParentSize().background(color = cardBackground.copy(alpha = 0.5f))
            )
        }

        SPOTIFY_CANVAS -> {
            // Stream the Canvas video only on Wi-Fi; on mobile data show the
            // cover art instead so the loop does not eat the data plan.
            // A single Canvas layer: layering cover art over it made the
            // video visibly move behind a static image.
            if (canvasUrl != null && (!canvasWifiOnly || rememberIsWifiConnected())) {
                CanvasVideoBackground(
                    url = canvasUrl,
                    modifier =
                        if (blurred) {
                            Modifier.matchParentSize()
                                .scale(1.25f)
                                .blur(6.dp, BlurredEdgeTreatment.Unbounded)
                        } else {
                            Modifier.matchParentSize()
                        },
                )
                // Heavier scrim toward the edges, clearer in the center.
                Box(
                    modifier =
                        Modifier.matchParentSize()
                            .background(
                                brush =
                                    Brush.verticalGradient(
                                        0f to cardBackground.copy(alpha = if (blurred) 0.55f else 0f),
                                        0.32f to cardBackground.copy(alpha = if (blurred) 0.18f else 0f),
                                        0.68f to cardBackground.copy(alpha = if (blurred) 0.18f else 0f),
                                        1f to cardBackground.copy(alpha = if (blurred) 0.55f else 0f),
                                    )
                            )
                )
            } else if (!blurred) {
                // Artwork only, completely clear.
                ArtFromUrl(
                    imageUrl = artUrl,
                    modifier = Modifier.matchParentSize(),
                )
            } else {
                // No Canvas for this song, or on mobile data: gradient-blurred artwork.
                ArtFromUrl(
                    imageUrl = artUrl,
                    modifier =
                        Modifier.matchParentSize()
                            .scale(1.35f)
                            .blur(48.dp, BlurredEdgeTreatment.Unbounded),
                )
                ArtFromUrl(
                    imageUrl = artUrl,
                    modifier =
                        Modifier.matchParentSize()
                            .scale(1.35f)
                            .blur(6.dp, BlurredEdgeTreatment.Unbounded)
                            .centerFadeMask(),
                )
                Box(
                    modifier =
                        Modifier.matchParentSize()
                            .background(color = cardBackground.copy(alpha = 0.35f))
                )
            }
        }

        WAVE -> {
            WaveVisualizer(
                waveData = waveData,
                colors = waveColors,
                modifier = Modifier.matchParentSize(),
            )
        }

        GRADIENT -> {
            GradientVisualizer(
                waveData = waveData,
                colors = waveColors,
                modifier = Modifier.matchParentSize(),
            )
        }

        HYPNOTIC -> {
            HypnoticVisualizer(
                modifier = Modifier.matchParentSize(),
                colors = generateGradientColors(hypnoticColor1, hypnoticColor2),
            )
        }

        SOLID_COLOR -> {
            Box(modifier = Modifier.matchParentSize().background(cardBackground))
        }

        CURVE -> {
            CurveVisualizer(
                modifier = Modifier.matchParentSize(),
                waveData = waveData,
                colors = waveColors,
            )
        }
    }

    // Muse's touch: a soft vignette so the background melts into the edges
    // and the lyrics sit in a pool of light in the middle.
    Box(
        modifier =
            Modifier.matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0f to cardBackground.copy(alpha = if (blurred) 0.55f else 0f),
                        0.28f to Color.Transparent,
                        0.72f to Color.Transparent,
                        1f to cardBackground.copy(alpha = 0.65f),
                    )
                )
    )
}

fun Song.toSongUi(): SongUi {
    return SongUi(
        id = id,
        title = title,
        artists = artists,
        album = album,
        sourceUrl = sourceUrl,
        artUrl = artUrl,
        lyrics = breakLyrics(lyrics),
        // An empty/unparseable synced payload must count as absent: as a
        // non-null empty list it switched the page to the synced view and
        // rendered nothing even when plain lyrics existed.
        syncedLyrics =
            syncedLyrics?.let { parseLyrics(it) }?.takeIf { lines ->
                lines.any { it.text.isNotBlank() }
            },
        geniusLyrics = geniusLyrics?.let { breakLyrics(it) },
        ttmlLyrics =
            ttmlLyrics?.let { TTMLParser.parseTTML(it) }?.takeIf { lines ->
                lines.any { it.words.isNotEmpty() || it.text.isNotBlank() }
            },
    )
}

/** Romanized variants of every lyric source, derived from the loaded song and the preference. */
@Immutable
data class RomanizedLyrics(
    val plain: Map<Int, String> = emptyMap(),
    val genius: Map<Int, String> = emptyMap(),
    val synced: Map<Long, String> = emptyMap(),
    val ttml: Map<Double, String> = emptyMap(),
) {
    val isEmpty: Boolean
        get() = plain.isEmpty() && genius.isEmpty() && synced.isEmpty() && ttml.isEmpty()
}

fun SongUi.withRomanization(romanized: RomanizedLyrics): SongUi =
    if (romanized.isEmpty) {
        this
    } else {
        copy(
            romanizedLyrics = romanized.plain,
            romanizedGeniusLyrics = romanized.genius,
            romanizedSyncedLyrics = romanized.synced,
            romanizedTtmlLyrics = romanized.ttml,
        )
    }
