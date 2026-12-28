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

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.datastore.core.DataStore
import androidx.datastore.core.IOException
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.shub39.rush.shared.core.dataclasses.LyricsPrefs
import com.shub39.rush.shared.core.enums.CardColors
import com.shub39.rush.shared.core.enums.LyricsAlignment
import com.shub39.rush.shared.core.enums.LyricsBackground
import com.shub39.rush.shared.core.enums.Sources
import com.shub39.rush.shared.core.interfaces.LyricsPagePreferences
import com.shub39.rush.shared.core.valueOfOrNull
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

class LyricsPagePreferencesImpl(private val dataStore: DataStore<Preferences>) :
    LyricsPagePreferences {

    companion object {
        private val cardBackground = intPreferencesKey("card_background")
        private val cardContent = intPreferencesKey("card_content")
        private val lyricsColor = stringPreferencesKey("lyrics_color")
        private val lyricAlignment = stringPreferencesKey("lyric_alignment")
        private val fontSize = floatPreferencesKey("font_size")
        private val lineHeight = floatPreferencesKey("line_height")
        private val letterSpacing = floatPreferencesKey("letter_spacing")
        private val maxLines = intPreferencesKey("max_lines")
        private val fullscreen = booleanPreferencesKey("fullscreen")
        private val lyricsBackground = stringPreferencesKey("lyrics_background")
        private val blurSynced = booleanPreferencesKey("blur_synced")
        private val expressiveSyllables = booleanPreferencesKey("expressive_syllables")
        private val romanizationEnabled = booleanPreferencesKey("romanization_enabled")
        private val romanizationLanguages = stringSetPreferencesKey("romanization_languages")
        private val hideUI = booleanPreferencesKey("hide_ui")
        private val fitToScreen = booleanPreferencesKey("fit_to_screen")
        private val lyricsOffsetMs = intPreferencesKey("lyrics_offset_ms")
        private val preferredProvider = stringPreferencesKey("preferred_provider")
        private val canvasWifiOnly = booleanPreferencesKey("canvas_wifi_only")
        private val pipEnabled = booleanPreferencesKey("pip_enabled")
        private val lockScreenAuto = booleanPreferencesKey("lock_screen_auto")
        private val liquidGlass = booleanPreferencesKey("liquid_glass")
        private val liquidGlassAlpha = floatPreferencesKey("liquid_glass_alpha")
        private val enabledProviders = stringSetPreferencesKey("enabled_providers")
    }

    override suspend fun reset() {
        dataStore.edit { it.clear() }
    }

    override fun getPreferencesFlow(): Flow<LyricsPrefs> =
        dataStore.data
            .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
            .map { prefs ->
                LyricsPrefs(
                    expressiveSyllables = prefs[expressiveSyllables] == true,
                    blurSyncedLyrics = prefs[blurSynced] ?: true,
                    fontSize = prefs[fontSize] ?: 28f,
                    lineHeight = prefs[lineHeight] ?: 32f,
                    letterSpacing = prefs[letterSpacing] ?: 0f,
                    alignment =
                        valueOfOrNull<LyricsAlignment>(
                            prefs[lyricAlignment] ?: LyricsAlignment.START.name
                        ) ?: LyricsAlignment.START,
                    cardColors =
                        valueOfOrNull<CardColors>(prefs[lyricsColor] ?: CardColors.VIBRANT.name)
                            ?: CardColors.VIBRANT,
                    lyricsBackground =
                        valueOfOrNull(prefs[lyricsBackground] ?: LyricsBackground.SOLID_COLOR.name)
                            ?: LyricsBackground.SOLID_COLOR,
                    maxLines = prefs[maxLines] ?: 6,
                    cardBackground = prefs[cardBackground] ?: Color.Black.toArgb(),
                    cardContent = prefs[cardContent] ?: Color.White.toArgb(),
                    fullscreen = prefs[fullscreen] == true,
                    romanizationEnabled = prefs[romanizationEnabled] ?: false,
                    romanizationLanguages =
                        prefs[romanizationLanguages]
                            ?.mapNotNull {
                                valueOfOrNull<com.shub39.rush.shared.core.enums.RomanizationLanguage>(it)
                            }
                            ?.toSet()
                            ?: emptySet(),
                    hideUI = prefs[hideUI] ?: false,
                    fitToScreen = prefs[fitToScreen] ?: false,
                    lyricsOffsetMs = (prefs[lyricsOffsetMs] ?: 0).coerceIn(-2000, 2000),
                    preferredProvider =
                        prefs[preferredProvider]?.let { valueOfOrNull<Sources>(it) },
                    canvasWifiOnly = prefs[canvasWifiOnly] ?: true,
                    pipEnabled = prefs[pipEnabled] ?: true,
                    lockScreenAuto = prefs[lockScreenAuto] ?: false,
                    liquidGlass = prefs[liquidGlass] ?: true,
                    enabledProviders =
                        prefs[enabledProviders]
                            ?.mapNotNull { valueOfOrNull<Sources>(it) }
                            ?.toSet()
                            ?: emptySet()
                )
            }

    override fun getMaxLinesFlow(): Flow<Int> =
        dataStore.data.map { preferences -> preferences[maxLines] ?: 6 }

    override suspend fun updateMaxLines(newMaxLines: Int) {
        dataStore.edit { settings -> settings[maxLines] = newMaxLines }
    }

    override fun getLyricsBackgroundFlow(): Flow<LyricsBackground> =
        dataStore.data.map {
            valueOfOrNull(it[lyricsBackground] ?: LyricsBackground.SOLID_COLOR.name)
                ?: LyricsBackground.SOLID_COLOR
        }

    override suspend fun updateLyricsBackground(background: LyricsBackground) {
        dataStore.edit { it[lyricsBackground] = background.name }
    }

    override fun getBlurSynced(): Flow<Boolean> = dataStore.data.map { it[blurSynced] ?: true }

    override suspend fun updateBlurSynced(pref: Boolean) {
        dataStore.edit { it[blurSynced] = pref }
    }

    override fun getExpressiveSyllablesPref(): Flow<Boolean> =
        dataStore.data.map { prefs -> prefs[expressiveSyllables] == true }

    override suspend fun updateExpressiveSyllablesPref(pref: Boolean) {
        dataStore.edit { prefs -> prefs[expressiveSyllables] = pref }
    }

    override fun getRomanizationEnabledFlow(): Flow<Boolean> =
        dataStore.data.map { it[romanizationEnabled] ?: false }

    override suspend fun updateRomanizationEnabled(enabled: Boolean) {
        dataStore.edit { it[romanizationEnabled] = enabled }
    }

    override fun getRomanizationLanguagesFlow():
        Flow<Set<com.shub39.rush.shared.core.enums.RomanizationLanguage>> =
        dataStore.data.map { prefs ->
            prefs[romanizationLanguages]
                ?.mapNotNull {
                    valueOfOrNull<com.shub39.rush.shared.core.enums.RomanizationLanguage>(it)
                }
                ?.toSet()
                ?: emptySet()
        }

    override suspend fun updateRomanizationLanguages(
        languages: Set<com.shub39.rush.shared.core.enums.RomanizationLanguage>
    ) {
        dataStore.edit { it[romanizationLanguages] = languages.map { l -> l.name }.toSet() }
    }

    override fun getHideUIFlow(): Flow<Boolean> = dataStore.data.map { it[hideUI] ?: false }

    override suspend fun updateHideUI(enabled: Boolean) {
        dataStore.edit { it[hideUI] = enabled }
    }

    override fun getFitToScreenFlow(): Flow<Boolean> =
        dataStore.data.map { it[fitToScreen] ?: false }

    override suspend fun updateFitToScreen(enabled: Boolean) {
        dataStore.edit { it[fitToScreen] = enabled }
    }

    override fun getLyricsOffsetMsFlow(): Flow<Int> =
        dataStore.data.map { (it[lyricsOffsetMs] ?: 0).coerceIn(-2000, 2000) }

    override suspend fun updateLyricsOffsetMs(offsetMs: Int) {
        dataStore.edit { it[lyricsOffsetMs] = offsetMs.coerceIn(-2000, 2000) }
    }

    override fun getPreferredProviderFlow(): Flow<Sources?> =
        dataStore.data.map { prefs ->
            prefs[preferredProvider]?.let { valueOfOrNull<Sources>(it) }
        }

    override suspend fun updatePreferredProvider(provider: Sources?) {
        dataStore.edit { prefs ->
            if (provider == null) prefs.remove(preferredProvider)
            else prefs[preferredProvider] = provider.name
        }
    }

    override fun getCanvasWifiOnlyFlow(): Flow<Boolean> =
        dataStore.data.map { it[canvasWifiOnly] ?: true }

    override suspend fun updateCanvasWifiOnly(enabled: Boolean) {
        dataStore.edit { it[canvasWifiOnly] = enabled }
    }

    override fun getPipEnabledFlow(): Flow<Boolean> =
        dataStore.data.map { it[pipEnabled] ?: true }

    override suspend fun updatePipEnabled(enabled: Boolean) {
        dataStore.edit { it[pipEnabled] = enabled }
    }

    override fun getLockScreenAutoFlow(): Flow<Boolean> =
        dataStore.data.map { it[lockScreenAuto] ?: false }

    override suspend fun updateLockScreenAuto(enabled: Boolean) {
        dataStore.edit { it[lockScreenAuto] = enabled }
    }

    override fun getLiquidGlassFlow(): Flow<Boolean> =
        dataStore.data.map { it[liquidGlass] ?: true }

    override suspend fun updateLiquidGlass(enabled: Boolean) {
        dataStore.edit { it[liquidGlass] = enabled }
    }

    override fun getLiquidGlassAlphaFlow(): Flow<Float> =
        dataStore.data.map { (it[liquidGlassAlpha] ?: 0.35f).coerceIn(0f, 1f) }

    override suspend fun updateLiquidGlassAlpha(alpha: Float) {
        dataStore.edit { it[liquidGlassAlpha] = alpha.coerceIn(0f, 1f) }
    }

    override fun getEnabledProvidersFlow(): Flow<Set<Sources>> =
        dataStore.data.map { prefs ->
            prefs[enabledProviders]?.mapNotNull { valueOfOrNull<Sources>(it) }?.toSet()
                ?: emptySet()
        }

    override suspend fun updateEnabledProviders(providers: Set<Sources>) {
        dataStore.edit { it[enabledProviders] = providers.map { p -> p.name }.toSet() }
    }

    override fun getFullScreenFlow(): Flow<Boolean> =
        dataStore.data.map { prefs -> prefs[fullscreen] == true }

    override suspend fun setFullScreen(pref: Boolean) {
        dataStore.edit { prefs -> prefs[fullscreen] = pref }
    }

    override fun getLyricsColorFlow(): Flow<CardColors> =
        dataStore.data.map { preferences ->
            valueOfOrNull(preferences[lyricsColor] ?: CardColors.VIBRANT.name) ?: CardColors.VIBRANT
        }

    override suspend fun updateLyricsColor(new: CardColors) {
        dataStore.edit { settings -> settings[lyricsColor] = new.name }
    }

    override fun getCardBackgroundFlow(): Flow<Int> =
        dataStore.data.map { preferences -> preferences[cardBackground] ?: Color.Black.toArgb() }

    override suspend fun updateCardBackground(newCardBackground: Int) {
        dataStore.edit { settings -> settings[cardBackground] = newCardBackground }
    }

    override fun getCardContentFlow(): Flow<Int> =
        dataStore.data.map { preferences -> preferences[cardContent] ?: Color.White.toArgb() }

    override suspend fun updateCardContent(newCardContent: Int) {
        dataStore.edit { settings -> settings[cardContent] = newCardContent }
    }

    override fun getLyricAlignmentFlow(): Flow<LyricsAlignment> =
        dataStore.data.map { prefs ->
            val alignment = prefs[lyricAlignment] ?: LyricsAlignment.START.name
            valueOfOrNull<LyricsAlignment>(alignment) ?: LyricsAlignment.START
        }

    override suspend fun updateLyricAlignment(alignment: LyricsAlignment) {
        dataStore.edit { prefs -> prefs[lyricAlignment] = alignment.toString() }
    }

    override fun getFontSizeFlow(): Flow<Float> =
        dataStore.data.map { prefs -> prefs[fontSize] ?: 28f }

    override suspend fun updateFontSize(newFontSize: Float) {
        dataStore.edit { prefs -> prefs[fontSize] = newFontSize }
    }

    override fun getLineHeightFlow(): Flow<Float> =
        dataStore.data.map { prefs -> prefs[lineHeight] ?: 32f }

    override suspend fun updateLineHeight(newLineHeight: Float) {
        dataStore.edit { prefs -> prefs[lineHeight] = newLineHeight }
    }

    override fun getLetterSpacingFlow(): Flow<Float> =
        dataStore.data.map { prefs -> prefs[letterSpacing] ?: 0f }

    override suspend fun updateLetterSpacing(newLetterSpacing: Float) {
        dataStore.edit { prefs -> prefs[letterSpacing] = newLetterSpacing }
    }
}
