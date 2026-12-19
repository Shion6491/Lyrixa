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
package com.shub39.rush.shared.ui.component

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.shub39.rush.shared.core.enums.UiStyle
import com.shub39.rush.shared.ui.LocalUiStyle
import org.jetbrains.compose.resources.painterResource
import rush.shared.ui.generated.resources.*

@Composable
fun ExpressiveSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val uiStyle = LocalUiStyle.current
    val ios = uiStyle == UiStyle.IOS
    val accent =
        when (uiStyle) {
            UiStyle.IOS -> Color(0xFF34C759)
            UiStyle.HYPEROS -> Color(0xFF0B84FF)
            UiStyle.ACOUSTIC -> Color(0xFFB07D2B)
            UiStyle.MONOLITH -> Color(0xFFE60012)
            UiStyle.MATERIAL -> null
        }
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        colors =
            if (accent != null)
                SwitchDefaults.colors(
                    checkedTrackColor = accent,
                    checkedThumbColor = Color.White,
                    checkedBorderColor = Color.Transparent,
                    uncheckedTrackColor = Color(0xFFE9E9EA),
                    uncheckedThumbColor = Color.White,
                    uncheckedBorderColor = Color.Transparent,
                )
            else SwitchDefaults.colors(),
        thumbContent =
            if (accent != null) null
            else {
                {
                    Icon(
                painter = painterResource(if (checked) Res.drawable.check else Res.drawable.close),
                contentDescription = null,
                        modifier = Modifier.size(SwitchDefaults.IconSize),
                    )
                }
            },
    )
}
