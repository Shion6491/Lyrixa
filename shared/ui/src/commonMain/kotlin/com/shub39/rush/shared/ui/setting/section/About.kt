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
package com.shub39.rush.shared.ui.setting.section

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.unit.dp
import com.shub39.rush.shared.logic.network.UpdateChecker
import com.shub39.rush.shared.ui.ContentMaxWidth
import com.shub39.rush.shared.ui.rememberUpdateInstaller
import kotlinx.coroutines.launch
import com.shub39.rush.shared.ui.component.ExpressiveTopBar
import com.shub39.rush.shared.ui.component.LazierColumn
import com.shub39.rush.shared.ui.component.PageFill
import com.shub39.rush.shared.ui.detachedItemShape
import com.shub39.rush.shared.ui.endItemShape
import com.shub39.rush.shared.ui.leadingItemShape
import com.shub39.rush.shared.ui.listItemColors
import com.shub39.rush.shared.ui.setting.component.LicenseBottomSheet
import com.shub39.rush.shared.ui.theme.flexFontEmphasis
import com.shub39.rush.shared.ui.theme.flexFontRounded
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import rush.shared.ui.generated.resources.*

@Composable
fun About(versionName: String, onNavigateBack: () -> Unit, modifier: Modifier = Modifier) =
    PageFill(modifier = modifier) {
        val uriHandler = LocalUriHandler.current

        var showLicenseBottomSheet by remember { mutableStateOf(false) }

        if (showLicenseBottomSheet) {
            LicenseBottomSheet(onDismissRequest = { showLicenseBottomSheet = false })
        }

        Scaffold(
            modifier = Modifier.widthIn(max = ContentMaxWidth),
            containerColor = MaterialTheme.colorScheme.surface,
            topBar = {
                ExpressiveTopBar(
                    title = {
                        Text(
                            text = stringResource(Res.string.about),
                            fontFamily = flexFontEmphasis(),
                        )
                    },
                    navigationIcon = {
                        FilledTonalIconButton(onClick = onNavigateBack) {
                            Icon(
                                painter = painterResource(Res.drawable.arrow_back),
                                contentDescription = "Navigate Back",
                            )
                        }
                    },
                )
            },
        ) { padding ->
            LazierColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = padding,
            ) {
                aboutApp(versionName = versionName, uriHandler = uriHandler)
                item {
                    var updateStatus by remember { mutableStateOf<String?>(null) }
                    var updateUrl by remember { mutableStateOf<String?>(null) }
                    var checking by remember { mutableStateOf(false) }
                    val installUpdate = rememberUpdateInstaller()
                    val scope = rememberCoroutineScope()
                    ListItem(
                        colors = listItemColors(),
                        leadingContent = {
                            Icon(
                                painter = painterResource(Res.drawable.search),
                                contentDescription = null,
                            )
                        },
                        content = { Text(text = "Check for updates") },
                        supportingContent = {
                            Text(
                                text =
                                    updateStatus
                                        ?: "Current version " + versionName
                            )
                        },
                        modifier =
                            Modifier.clip(detachedItemShape()).clickable {
                                val url = updateUrl
                                if (url != null) {
                                    if (!installUpdate(url)) uriHandler.openUri(url)
                                } else if (!checking) {
                                    checking = true
                                    updateStatus = "Checking..."
                                    scope.launch {
                                        val info = UpdateChecker.checkLatest()
                                        when {
                                            info == null ->
                                                updateStatus = "Could not check for updates"
                                            UpdateChecker.isNewer(info.version, versionName) -> {
                                                updateUrl = info.apkUrl
                                                updateStatus =
                                                    "Version " + info.version +
                                                        " available \u00b7 Tap to install"
                                            }
                                            else ->
                                                updateStatus = "You are up to date"
                                        }
                                        checking = false
                                    }
                                }
                            },
                    )
                }
                engagementLinks(uriHandler)
                item {
                    ListItem(
                        colors = listItemColors(),
                        leadingContent = {
                            Icon(
                                painter = painterResource(Res.drawable.license),
                                contentDescription = null,
                            )
                        },
                        content = { Text(text = "License") },
                        supportingContent = { Text(text = "GPL-3.0 License") },
                        modifier =
                            Modifier.clip(detachedItemShape()).clickable {
                                showLicenseBottomSheet = true
                            },
                    )
                }
            }
        }
    }

private fun LazyListScope.engagementLinks(uriHandler: UriHandler) {
    item {
        ListItem(
            colors = listItemColors(),
            leadingContent = {
                Icon(
                    painter = painterResource(Res.drawable.github),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                )
            },
            trailingContent = {
                Icon(
                    painter = painterResource(Res.drawable.open_link),
                    contentDescription = null,
                )
            },
            content = { Text(text = "GitHub") },
            supportingContent = { Text(text = stringResource(Res.string.github_repo_desc)) },
            modifier =
                Modifier.clip(detachedItemShape()).clickable {
                    uriHandler.openUri("https://github.com/Shion6491/Lyrixa")
                },
        )
    }
}

private fun LazyListScope.aboutApp(versionName: String, uriHandler: UriHandler) {
    item {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            // App card
            Card(shape = leadingItemShape()) {
                Row(
                    modifier = Modifier.padding(16.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier =
                            Modifier.size(64.dp)
                                .background(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = MaterialShapes.Cookie12Sided.toShape(),
                                ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.lyrixa_icon),
                            contentDescription = null,
                            tint = Color.Unspecified,
                            modifier = Modifier.size(48.dp),
                        )
                    }

                    Spacer(modifier = Modifier.width(16.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Lyrixa",
                            style =
                                MaterialTheme.typography.headlineMedium.copy(
                                    fontFamily = flexFontRounded()
                                ),
                        )
                        Text(
                            text = "Forked from Rush",
                            style =
                                MaterialTheme.typography.titleSmall.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                        )
                        Text(
                            text = versionName,
                            style =
                                MaterialTheme.typography.titleMedium.copy(
                                    color = MaterialTheme.colorScheme.primary
                                ),
                        )
                    }

                    FilledTonalIconButton(
                        onClick = { uriHandler.openUri("https://github.com/Shion6491/Lyrixa") }
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.github),
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }

            // dev card
            Card(shape = endItemShape()) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier =
                                Modifier.size(64.dp)
                                    .background(
                                        color = MaterialTheme.colorScheme.tertiaryContainer,
                                        shape = MaterialShapes.Square.toShape(),
                                    ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.dev_icon),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(48.dp),
                            )
                        }

                        Spacer(modifier = Modifier.width(16.dp))

                        Column {
                            Text(
                                text = "Shion",
                                style =
                                    MaterialTheme.typography.headlineSmall.copy(
                                        fontFamily = flexFontRounded()
                                    ),
                            )
                            Text(
                                text = "Developer",
                                style =
                                    MaterialTheme.typography.titleSmall.copy(
                                        color = MaterialTheme.colorScheme.tertiary
                                    ),
                            )
                        }
                    }

                    FlowRow(
                        modifier = Modifier.padding(start = 80.dp, top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf("https://github.com/Shion6491" to Res.drawable.github)
                            .forEach { pair ->
                                FilledTonalIconButton(
                                    onClick = { uriHandler.openUri(pair.first) },
                                    modifier =
                                        Modifier.size(
                                            IconButtonDefaults.smallContainerSize(
                                                widthOption =
                                                    IconButtonDefaults.IconButtonWidthOption.Wide
                                            )
                                        ),
                                ) {
                                    Icon(
                                        painter = painterResource(pair.second),
                                        contentDescription = null,
                                        modifier = Modifier.size(IconButtonDefaults.smallIconSize),
                                    )
                                }
                            }
                    }
                }
            }
        }
    }
}
