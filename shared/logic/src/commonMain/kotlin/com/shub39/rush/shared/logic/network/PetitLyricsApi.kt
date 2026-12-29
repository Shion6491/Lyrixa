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
package com.shub39.rush.shared.logic.network

import com.shub39.rush.shared.core.enums.Sources
import com.shub39.rush.shared.core.getMainArtist
import com.shub39.rush.shared.core.getMainTitle
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import io.ktor.http.parameters
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import org.koin.core.annotation.Single

/**
 * PetitLyrics — Japanese word-synced (WSY) lyrics.
 * `POST https://p0.petitlyrics.com/api/GetLyrics` (form: clientAppId, terminalType,
 * lyricsType=3, key_title, key_artist, key_album) returns XML whose lyricsData is
 * base64 WSY. The endpoint requires a registered clientAppId issued to an app;
 * Rush does not ship one, so this provider stays disabled until [CLIENT_APP_ID] is
 * filled with an ID registered for this fork. WSY parsing is implemented and tested.
 */
@Single
class PetitLyricsApi : LyricsProviderClient {
    override val source = Sources.PETIT_LYRICS
    private val client by lazy { providerHttpClient() }

    override suspend fun fetch(title: String, artist: String, album: String?): ProviderLyrics? {
        if (CLIENT_APP_ID.isBlank()) return null
        return providerCall {
            val response = client.submitForm(
                url = "https://p0.petitlyrics.com/api/GetLyrics",
                formParameters = parameters {
                    append("clientAppId", CLIENT_APP_ID)
                    append("terminalType", "10")
                    append("lyricsType", "3")
                    append("key_title", getMainTitle(title))
                    append("key_artist", getMainArtist(artist))
                    append("key_album", album ?: "")
                },
            ) {
                header(HttpHeaders.UserAgent, PROVIDER_USER_AGENT)
            }
            if (!response.status.isSuccess()) return@providerCall null
            val wsy = extractWsy(response.bodyAsText()) ?: return@providerCall null
            val lrc = LyricsFormat.wsyToLrc(wsy) ?: return@providerCall null
            ProviderLyrics(
                source = source,
                plainLyrics = LyricsFormat.lrcToPlain(lrc),
                syncedLyrics = lrc,
                attribution = "Lyrics from PetitLyrics",
            )
        }
    }

    companion object {
        /** Register an app with PetitLyrics and put its clientAppId here to enable. */
        const val CLIENT_APP_ID = ""

        @OptIn(ExperimentalEncodingApi::class)
        fun extractWsy(xml: String): String? {
            val data = Regex("""(?s)<lyricsData>(.*?)</lyricsData>""")
                .find(xml)?.groupValues?.get(1)?.trim() ?: return null
            if (data.contains("<wsy")) return data
            val decoded = runCatching {
                Base64.Default.decode(data).decodeToString()
            }.getOrNull() ?: return null
            return decoded.takeIf { it.contains("<wsy") || it.contains("<line>") }
        }
    }
}
