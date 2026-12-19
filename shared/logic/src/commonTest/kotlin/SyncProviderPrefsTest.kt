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
package com.shub39.rush.shared.logic.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.shub39.rush.shared.core.enums.Sources
import com.shub39.rush.shared.logic.network.SpotifyCanvasApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class SyncProviderPrefsTest {
    private class InMemoryDataStore : DataStore<Preferences> {
        private val current = MutableStateFlow(emptyPreferences())

        override val data: Flow<Preferences> = current

        override suspend fun updateData(
            transform: suspend (t: Preferences) -> Preferences
        ): Preferences = transform(current.value).also { current.value = it }
    }

    @Test
    fun offsetDefaultsToZeroAndIsClamped() = runBlocking {
        val prefs = LyricsPagePreferencesImpl(InMemoryDataStore())

        assertEquals(0, prefs.getLyricsOffsetMsFlow().first())

        prefs.updateLyricsOffsetMs(500)
        assertEquals(500, prefs.getLyricsOffsetMsFlow().first())
        assertEquals(500, prefs.getPreferencesFlow().first().lyricsOffsetMs)

        prefs.updateLyricsOffsetMs(9999)
        assertEquals(2000, prefs.getLyricsOffsetMsFlow().first())

        prefs.updateLyricsOffsetMs(-9999)
        assertEquals(-2000, prefs.getLyricsOffsetMsFlow().first())
    }

    @Test
    fun preferredProviderDefaultsToAutoAndCanBeCleared() = runBlocking {
        val prefs = LyricsPagePreferencesImpl(InMemoryDataStore())

        assertNull(prefs.getPreferredProviderFlow().first())

        prefs.updatePreferredProvider(Sources.LYRICS_PLUS)
        assertEquals(Sources.LYRICS_PLUS, prefs.getPreferredProviderFlow().first())
        assertEquals(Sources.LYRICS_PLUS, prefs.getPreferencesFlow().first().preferredProvider)

        prefs.updatePreferredProvider(null)
        assertNull(prefs.getPreferredProviderFlow().first())
    }

    @Test
    fun canvasWifiOnlyDefaultsToTrueAndCanBeTurnedOff() = runBlocking {
        val prefs = LyricsPagePreferencesImpl(InMemoryDataStore())

        assertTrue(prefs.getCanvasWifiOnlyFlow().first())
        assertTrue(prefs.getPreferencesFlow().first().canvasWifiOnly)

        prefs.updateCanvasWifiOnly(false)
        assertFalse(prefs.getCanvasWifiOnlyFlow().first())
        assertFalse(prefs.getPreferencesFlow().first().canvasWifiOnly)
    }

    @Test
    fun canvasUrlMustBeSpotifyCdnMp4() {
        assertTrue(
            SpotifyCanvasApi.isSpotifyCanvasUrl(
                "https://canvaz.scdn.co/upload/artist/x/video/y.cnvs.mp4"
            )
        )
        assertFalse(SpotifyCanvasApi.isSpotifyCanvasUrl("http://canvaz.scdn.co/x.mp4"))
        assertFalse(SpotifyCanvasApi.isSpotifyCanvasUrl("https://example.com/x.mp4"))
        assertFalse(SpotifyCanvasApi.isSpotifyCanvasUrl("https://canvaz.scdn.co/x.jpg"))
        assertFalse(SpotifyCanvasApi.isSpotifyCanvasUrl("https://scdn.co.evil.com/x.mp4"))
    }
}
