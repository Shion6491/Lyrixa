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
package com.shub39.rush.shared.ui.lyrics.component

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.dp
import com.shub39.rush.shared.core.dataclasses.SongUi
import com.shub39.rush.shared.core.enums.Sources
import com.shub39.rush.shared.ui.copyToClipboard
import com.shub39.rush.shared.ui.lyrics.LyricsPageAction
import com.shub39.rush.shared.ui.lyrics.rememberLockScreenLauncher
import com.shub39.rush.shared.ui.sortMapByKeys
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import rush.shared.ui.generated.resources.*

data class ActionsState(
    val song: SongUi?,
    val selectedLines: Map<Int, String>,
    val source: Sources,
    val syncedAvailable: Boolean,
    val sync: Boolean,
    val rushEnabled: Boolean,
    val fitToScreen: Boolean,
    val pipEnabled: Boolean = true,
)

@Composable
fun Actions(
    state: ActionsState,
    action: (LyricsPageAction) -> Unit,
    notificationAccess: Boolean,
    cardBackground: Color,
    cardContent: Color,
    onShare: () -> Unit,
    onEdit: () -> Unit,
    isCustomisationsOpened: Boolean,
) {
    val clipboardManager = LocalClipboard.current
    val coroutineScope = rememberCoroutineScope()

    var menuExpanded by remember { mutableStateOf(false) }
    val openLockScreen = rememberLockScreenLauncher()
    val uriHandler = LocalUriHandler.current
    IconButton(onClick = { menuExpanded = true }) {
        Icon(painter = painterResource(Res.drawable.more_vert), contentDescription = "More")
    }
    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
        DropdownMenuItem(
            text = { Text("Customize") },
            leadingIcon = {
                Icon(painter = painterResource(Res.drawable.palette), contentDescription = null)
            },
            enabled = !isCustomisationsOpened,
            onClick = {
                menuExpanded = false
                onEdit()
            },
        )
        DropdownMenuItem(
            text = { Text("Picture-in-picture") },
            leadingIcon = {
                Icon(painter = painterResource(Res.drawable.fit_screen), contentDescription = null)
            },
            trailingIcon = {
                androidx.compose.material3.Switch(
                    checked = state.pipEnabled,
                    onCheckedChange = { action(LyricsPageAction.OnPipEnabledChange(it)) },
                )
            },
            onClick = { action(LyricsPageAction.OnPipEnabledChange(!state.pipEnabled)) },
        )
        DropdownMenuItem(
            text = { Text("Lock screen lyrics") },
            leadingIcon = {
                Icon(painter = painterResource(Res.drawable.quote), contentDescription = null)
            },
            enabled = state.song != null,
            onClick = {
                menuExpanded = false
                openLockScreen()
            },
        )
        DropdownMenuItem(
            text = { Text("Open on YouTube") },
            leadingIcon = {
                Icon(painter = painterResource(Res.drawable.search), contentDescription = null)
            },
            enabled = state.song != null,
            onClick = {
                menuExpanded = false
                state.song?.let { song ->
                    val query =
                        (song.title + " " + song.artists)
                            .encodeToByteArray()
                            .joinToString("") { byte ->
                                val c = byte.toInt().toChar()
                                if (c.isLetterOrDigit() || c in "-_.~") c.toString()
                                else "%" + (byte.toInt() and 0xFF).toString(16).uppercase().padStart(2, '0')
                            }
                    uriHandler.openUri(
                        "https://www.youtube.com/results?search_query=" + query
                    )
                }
            },
        )
    }

    IconButton(
        onClick = {
            if (state.song != null) {
                coroutineScope.launch {
                    clipboardManager.copyToClipboard(
                        if (state.selectedLines.isEmpty()) {
                                buildAnnotatedString {
                                    append(
                                        if (state.source == Sources.LRCLIB) {
                                            state.song.lyrics.joinToString("\n") { it.value }
                                        } else {
                                            state.song.geniusLyrics?.joinToString("\n") { it.value }
                                                ?: ""
                                        }
                                    )
                                }
                            } else {
                                buildAnnotatedString {
                                    append(
                                        state.selectedLines
                                            .sortMapByKeys()
                                            .values
                                            .joinToString("\n")
                                    )
                                }
                            }
                            .toString()
                    )
                }
            }
        }
    ) {
        Icon(painter = painterResource(Res.drawable.copy), contentDescription = "Copy")
    }

    if (state.selectedLines.isEmpty()) {
        IconButton(
            onClick = {
                action(
                    LyricsPageAction.OnSourceChange(
                        if (state.source == Sources.LRCLIB) Sources.GENIUS else Sources.LRCLIB
                    )
                )

                action(LyricsPageAction.OnSync(false))
            }
        ) {
            if (state.source == Sources.GENIUS) {
                Icon(painter = painterResource(Res.drawable.quote), contentDescription = "LrcLib")
            } else {
                Icon(painter = painterResource(Res.drawable.genius), contentDescription = "Genius")
            }
        }
    }

    if (state.source == Sources.LRCLIB && state.selectedLines.isEmpty()) {
        IconButton(
            onClick = {
                action(LyricsPageAction.OnLyricsCorrect(true))
                action(LyricsPageAction.OnSync(false))
                if (state.rushEnabled) action(LyricsPageAction.OnDisableRushMode)
            }
        ) {
            Icon(
                painter = painterResource(Res.drawable.search),
                contentDescription = "Correct Lyrics",
            )
        }
    }

    if (
        state.syncedAvailable &&
            state.selectedLines.isEmpty() &&
            state.source == Sources.LRCLIB &&
            notificationAccess
    ) {
        Row {
            IconButton(
                onClick = { action(LyricsPageAction.OnSync(!state.sync)) },
                colors =
                    if (state.sync) {
                        IconButtonDefaults.iconButtonColors(
                            contentColor = cardBackground,
                            containerColor = cardContent,
                        )
                    } else {
                        IconButtonDefaults.iconButtonColors()
                    },
            ) {
                Icon(
                    painter = painterResource(Res.drawable.sync),
                    contentDescription = "Synced Lyrics",
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }

    if (!state.sync && state.selectedLines.isEmpty()) {
        IconToggleButton(
            checked = state.fitToScreen,
            onCheckedChange = { action(LyricsPageAction.OnFitToScreenToggle(it)) },
            colors =
                IconButtonDefaults.iconToggleButtonColors(
                    checkedContentColor = cardBackground,
                    checkedContainerColor = cardContent,
                ),
        ) {
            Icon(
                painter = painterResource(Res.drawable.fit_screen),
                contentDescription = stringResource(Res.string.fit_to_screen),
            )
        }
    }

    if (notificationAccess) {
        IconButton(
            onClick = { action(LyricsPageAction.OnToggleRushMode) },
            colors =
                if (state.rushEnabled) {
                    IconButtonDefaults.iconButtonColors(
                        contentColor = cardBackground,
                        containerColor = cardContent,
                    )
                } else {
                    IconButtonDefaults.iconButtonColors()
                },
        ) {
            Icon(
                painter = painterResource(Res.drawable.music),
                contentDescription = "Now Playing",
                modifier = Modifier.size(20.dp),
            )
        }
    }

    if (state.selectedLines.isNotEmpty()) {
        IconButton(onClick = { onShare() }) {
            Icon(painter = painterResource(Res.drawable.share), contentDescription = "Share")
        }
    }

    if (state.selectedLines.isNotEmpty()) {
        IconButton(onClick = { action(LyricsPageAction.OnChangeSelectedLines(emptyMap())) }) {
            Icon(painter = painterResource(Res.drawable.close), contentDescription = null)
        }
    }
}
