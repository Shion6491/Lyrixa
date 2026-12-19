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
package com.shub39.rush.shared.ui.saved.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.shub39.rush.shared.core.dataclasses.Song
import com.shub39.rush.shared.ui.component.ArtFromUrl
import com.shub39.rush.shared.ui.navigation.getImageBoundsTransform
import com.shub39.rush.shared.ui.navigation.getTextBoundsTransform
import com.shub39.rush.shared.ui.navigation.rushSharedBounds
import org.jetbrains.compose.resources.painterResource
import rush.shared.ui.generated.resources.Res
import rush.shared.ui.generated.resources.delete

@Composable
fun SongCard(
    song: Song,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    liquidGlass: Boolean = false,
    liquidGlassAlpha: Float = 0.15f,
) {
    Card(
        modifier =
            modifier
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .rushSharedBounds(
                    "song_card_${song.title}_${song.artists}",
                    getTextBoundsTransform(),
                )
                .clickable { onClick() },
        shape =
            RoundedCornerShape(
                when (com.shub39.rush.shared.ui.LocalUiStyle.current) {
                    com.shub39.rush.shared.core.enums.UiStyle.MONOLITH -> 8.dp
                    com.shub39.rush.shared.core.enums.UiStyle.ACOUSTIC -> 32.dp
                    com.shub39.rush.shared.core.enums.UiStyle.IOS -> 20.dp
                    else -> 24.dp
                }
            ),
        colors =
            CardDefaults.cardColors(
                containerColor =
                    MaterialTheme.colorScheme.surfaceContainerHigh.copy(
                        alpha = if (liquidGlass) (0.1f + liquidGlassAlpha * 0.85f) else 0.72f
                    )
            ),
        border =
            BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(
                    alpha = if (liquidGlass) 0.85f else 0.55f
                ),
            ),
    ) {
        ListItem(
            colors =
                ListItemDefaults.colors(
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    supportingContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
        leadingContent = {
            ArtFromUrl(
                imageUrl = song.artUrl,
                modifier =
                    Modifier.rushSharedBounds(
                            "song_art_${song.title}_${song.artists}",
                            getImageBoundsTransform(),
                        )
                        .size(70.dp)
                        .clip(RoundedCornerShape(16.dp)),
            )
        },
        content = {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.rushSharedBounds("song_title_${song.title}_${song.artists}"),
            )
        },
        supportingContent = {
            Text(
                text = song.artists,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.rushSharedBounds("song_artist_${song.title}_${song.artists}"),
            )
        },
        trailingContent = {
            IconButton(onClick = { onDelete() }) {
                Icon(painter = painterResource(Res.drawable.delete), contentDescription = "Delete")
            }
        },
        )
    }
}
