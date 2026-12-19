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
package com.shub39.rush.shared.core.interfaces

import com.shub39.rush.shared.core.Result
import com.shub39.rush.shared.core.SourceError
import com.shub39.rush.shared.core.dataclasses.SearchResult
import com.shub39.rush.shared.core.dataclasses.Song
import kotlinx.coroutines.flow.Flow

interface SongRepository {
    // network
    suspend fun fetchSong(result: SearchResult): Result<Song, SourceError>

    suspend fun searchGenius(query: String): Result<List<SearchResult>, SourceError>

    suspend fun updateGenius(id: Long): Result<String, SourceError>

    suspend fun searchCorrections(
        track: String,
        artist: String,
    ): Result<List<CorrectionSearchResult>, SourceError>

    /**
     * Looks for syllable-synced (TTML) lyrics for a saved song and stores them
     * when found. Returns true when the song now has syllable lyrics.
     */
    suspend fun ensureSyllableLyrics(
        id: Long,
        title: String,
        artist: String,
        album: String?,
    ): Boolean = false

    /** Finds and stores cover art for a saved song that has none. */
    suspend fun ensureArtwork(id: Long, title: String, artist: String): String? = null

    /** Spotify Canvas video URL for the song, or null when unavailable. */
    suspend fun getSpotifyCanvas(title: String, artist: String, album: String?): String? = null

    // database input/ output
    suspend fun insertSong(song: Song)

    suspend fun getSongs(): Flow<List<Song>>

    suspend fun getAllSongs(): List<Song>

    /**
     * Reads [limit] songs starting at [offset], ordered by id.
     *
     * Lets the backup export walk the library a page at a time; [getAllSongs] holds every saved
     * lyric in memory, which is too much once a library grows large.
     */
    suspend fun getSongsPage(limit: Int, offset: Int): List<Song>

    suspend fun getSong(id: Long): Song

    suspend fun getSong(query: String): List<Song>

    suspend fun deleteSong(id: Long)

    suspend fun correctLyrics(id: Long, searchResult: CorrectionSearchResult)

    suspend fun deleteAllSongs()
}
