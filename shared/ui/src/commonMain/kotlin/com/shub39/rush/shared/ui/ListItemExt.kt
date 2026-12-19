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
package com.shub39.rush.shared.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

private const val connectedCornerRadius = 8
private const val endCornerRadius = 24

@Composable
fun listItemColors(): ListItemColors {
    val ios = LocalUiStyle.current == com.shub39.rush.shared.core.enums.UiStyle.IOS
    return ListItemDefaults.colors(
        containerColor =
            if (ios) MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.9f)
            else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        supportingContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
fun leadingItemShape(): Shape {
    val style = LocalUiStyle.current
    val end =
        when (style) {
            com.shub39.rush.shared.core.enums.UiStyle.MONOLITH -> 10
            com.shub39.rush.shared.core.enums.UiStyle.ACOUSTIC -> 28
            com.shub39.rush.shared.core.enums.UiStyle.MATERIAL -> endCornerRadius
            else -> 20
        }
    val connected = if (style == com.shub39.rush.shared.core.enums.UiStyle.MATERIAL) connectedCornerRadius else 4
    return RoundedCornerShape(
        topStart = end.dp,
        topEnd = end.dp,
        bottomEnd = connected.dp,
        bottomStart = connected.dp,
    )
}

@Composable
fun middleItemShape(): Shape {
    val connected =
        if (LocalUiStyle.current == com.shub39.rush.shared.core.enums.UiStyle.IOS) 4
        else connectedCornerRadius
    return RoundedCornerShape(
        topStart = connected.dp,
        topEnd = connected.dp,
        bottomStart = connected.dp,
        bottomEnd = connected.dp,
    )
}

@Composable
fun endItemShape(): Shape {
    val style = LocalUiStyle.current
    val end =
        when (style) {
            com.shub39.rush.shared.core.enums.UiStyle.MONOLITH -> 10
            com.shub39.rush.shared.core.enums.UiStyle.ACOUSTIC -> 28
            com.shub39.rush.shared.core.enums.UiStyle.MATERIAL -> endCornerRadius
            else -> 20
        }
    val connected = if (style == com.shub39.rush.shared.core.enums.UiStyle.MATERIAL) connectedCornerRadius else 4
    return RoundedCornerShape(
        topStart = connected.dp,
        topEnd = connected.dp,
        bottomEnd = end.dp,
        bottomStart = end.dp,
    )
}

@Composable
fun detachedItemShape(): Shape =
    RoundedCornerShape(
        (if (LocalUiStyle.current == com.shub39.rush.shared.core.enums.UiStyle.IOS) 20
         else endCornerRadius).dp
    )

@Composable
fun segmentedListItemShapes(
    index: Int,
    count: Int,
    singleElement: Boolean = count == 1,
): ListItemShapes =
    ListItemDefaults.segmentedShapes(
        index,
        count,
        ListItemDefaults.shapes(
            shape = if (singleElement) shapes.large else shapes.extraSmall,
            selectedShape = shapes.extraLarge,
            pressedShape = shapes.extraLargeIncreased,
            focusedShape = shapes.large,
            hoveredShape = shapes.extraLargeIncreased,
            draggedShape = shapes.extraLarge,
        ),
    )
