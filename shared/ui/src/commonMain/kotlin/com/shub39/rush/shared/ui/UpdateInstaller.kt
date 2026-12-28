package com.shub39.rush.shared.ui

import androidx.compose.runtime.Composable

/**
 * Returns a function that downloads the APK at the given URL and opens the
 * system installer. Returns false when in-app install is not supported on
 * this platform, so callers can fall back to opening the URL in a browser.
 */
@Composable
expect fun rememberUpdateInstaller(): (String) -> Boolean
