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
package com.shub39.rush.shared.logic.repository

import com.shub39.rush.logic.IS_PRIVATE_TOKEN_AVAILABLE
import com.shub39.rush.shared.core.Result
import com.shub39.rush.shared.core.RushLogger
import com.shub39.rush.shared.core.SourceError
import com.shub39.rush.shared.core.dataclasses.SearchResult
import com.shub39.rush.shared.core.dataclasses.Song
import com.shub39.rush.shared.core.enums.Sources
import com.shub39.rush.shared.core.interfaces.CorrectionSearchResult
import com.shub39.rush.shared.core.interfaces.LyricsPagePreferences
import com.shub39.rush.shared.core.interfaces.SongRepository
import com.shub39.rush.shared.logic.database.SongDao
import com.shub39.rush.shared.logic.mappers.toSong
import com.shub39.rush.shared.logic.mappers.toSongEntity
import com.shub39.rush.shared.logic.network.GeniusApi
import com.shub39.rush.shared.logic.network.LrcLibApi
import com.shub39.rush.shared.logic.network.LyricsFormat
import com.shub39.rush.shared.core.util.TTMLParser
import com.shub39.rush.shared.logic.network.LyricsProviders
import com.shub39.rush.shared.logic.network.ProviderLyrics
import com.shub39.rush.shared.logic.network.SpotifyCanvasApi
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.koin.core.annotation.Single

@Single(binds = [SongRepository::class])
class RushRepository(
    private val localDao: SongDao,
    private val geniusApi: GeniusApi,
    private val lrcLibApi: LrcLibApi,
    private val lyricsProviders: LyricsProviders,
    private val lyricsPrefs: LyricsPagePreferences,
    private val spotifyCanvasApi: SpotifyCanvasApi,
) : SongRepository {
    companion object {
        private const val TAG = "RushRepository"
    }

    /** Providers the user disabled in the multi-select source setting. */
    private suspend fun disabledProviders(): Set<Sources> {
        val enabled = lyricsPrefs.getEnabledProvidersFlow().first()
        if (enabled.isEmpty()) return emptySet()
        return Sources.entries.toSet() - enabled
    }

    /** Song ids already checked for syllable lyrics this session. */
    private val syllableCheckedIds = mutableSetOf<Long>()

    override suspend fun fetchSong(result: SearchResult): Result<Song, SourceError> {
        try {
            val preferred = lyricsPrefs.getPreferredProviderFlow().first()
            val disabled = disabledProviders()
            // One parallel round: the TTML providers plus the preferred one,
            // alongside LRCLIB and Genius. The fallback below then only asks
            // the providers this round did not already try, instead of
            // re-querying everyone a second time.
            val firstRoundSources =
                (LyricsProviders.TTML_SOURCES +
                    setOfNotNull(preferred?.takeIf { it != Sources.LRCLIB })) - disabled
            val (firstRound, lrcLibAnswer, geniusLyrics) =
                withContext(Dispatchers.IO) {
                    coroutineScope {
                        val providersAsync = async {
                            lyricsProviders.fetchChain(
                                title = result.title,
                                artist = result.artist,
                                album = result.album,
                                preferred = preferred,
                                only = firstRoundSources,
                            )
                        }
                        val lrcLibAsync = async {
                            if (Sources.LRCLIB in disabled) null
                            else lrcLibApi.getLrcLyrics(
                                trackName = result.title,
                                artistName = result.artist,
                                durationMs = result.durationMs,
                            )
                        }
                        val geniusAsync = async {
                            if (
                                IS_PRIVATE_TOKEN_AVAILABLE && result.id > 0 &&
                                    Sources.GENIUS !in disabled
                            ) {
                                when (val genius = geniusApi.getGeniusLyrics(result.id)) {
                                    is Result.Success -> genius.data
                                    is Result.Error -> null
                                }
                            } else null
                        }
                        Triple(providersAsync.await(), lrcLibAsync.await(), geniusAsync.await())
                    }
                }
            var lrcLibLyrics = (lrcLibAnswer as? Result.Success)?.data
            val preferredLyrics = firstRound.firstOrNull { it.source == preferred }
            val syllableLyrics =
                firstRound.firstOrNull {
                    it.ttmlLyrics?.let { ttml -> TTMLParser.hasWordTiming(ttml) } == true
                } ?: firstRound.firstOrNull { it.ttmlLyrics != null }
            val preferredHasSynced =
                preferredLyrics?.ttmlLyrics != null || preferredLyrics?.syncedLyrics != null
            var providerLyrics =
                when {
                    preferredHasSynced -> preferredLyrics
                    syllableLyrics != null -> syllableLyrics
                    lrcLibLyrics?.syncedLyrics == null -> {
                        val rest =
                            withContext(Dispatchers.IO) {
                                lyricsProviders.fetchChain(
                                    title = result.title,
                                    artist = result.artist,
                                    album = result.album,
                                    preferred = preferred,
                                    exclude = firstRoundSources + disabled,
                                )
                            }
                        val all = firstRound + rest
                        all.firstOrNull { it.ttmlLyrics != null || it.syncedLyrics != null }
                            ?: all.firstOrNull { it.plainLyrics.isNotBlank() }
                            ?: preferredLyrics
                    }
                    else -> preferredLyrics
                }
            // Nothing anywhere: the player may be showing a Japanese song in Latin letters.
            if (
                providerLyrics == null &&
                    syllableLyrics == null &&
                    lrcLibLyrics == null &&
                    geniusLyrics == null
            ) {
                withContext(Dispatchers.IO) {
                    val (title, artist) =
                        lyricsProviders.japaneseNames(result.title, result.artist)
                            ?: return@withContext
                    if (Sources.LRCLIB !in disabled) {
                        lrcLibLyrics =
                            (lrcLibApi.getLrcLyrics(title, artist, result.durationMs)
                                    as? Result.Success)
                                ?.data
                    }
                    val found =
                        lyricsProviders.fetchChain(
                            title = title,
                            artist = artist,
                            album = null,
                            preferred = preferred,
                            exclude = disabled,
                        )
                    providerLyrics =
                        found.firstOrNull { it.ttmlLyrics != null || it.syncedLyrics != null }
                            ?: found.firstOrNull()
                }
            }

            // "Could not ask" must not be saved as "has no lyrics".
            val failed = lrcLibAnswer as? Result.Error
            if (
                failed != null &&
                    providerLyrics == null &&
                    syllableLyrics == null &&
                    lrcLibLyrics == null &&
                    geniusLyrics == null
            ) {
                return Result.Error(failed.error, failed.message)
            }

            // Only remember the check when TTML was actually found. Marking
            // every fetch blocked the background syllable lookup for songs
            // whose TTML provider merely timed out in this round, leaving
            // them stuck on line sync even though syllable lyrics exist.
            if (syllableLyrics?.ttmlLyrics != null || providerLyrics?.ttmlLyrics != null) {
                syllableCheckedIds += result.id
            }

            val artUrl =
                result.artUrl.ifBlank {
                    withContext(Dispatchers.IO) {
                        lyricsProviders.searchArtwork(result.title, result.artist)
                    } ?: ""
                }

            val plainLyrics =
                if (preferred != null && preferred != Sources.LRCLIB)
                    providerLyrics?.plainLyrics ?: lrcLibLyrics?.plainLyrics
                        ?: syllableLyrics?.plainLyrics ?: ""
                else
                    lrcLibLyrics?.plainLyrics ?: providerLyrics?.plainLyrics
                        ?: syllableLyrics?.plainLyrics ?: ""

            return Result.Success<Song, SourceError>(
                    Song(
                        id = result.id,
                        title = result.title,
                        artists = result.artist,
                        lyrics = plainLyrics,
                        album = result.album,
                        sourceUrl = result.url,
                        artUrl = artUrl,
                        geniusLyrics = geniusLyrics ?: plainLyrics.ifBlank { null },
                        syncedLyrics =
                            if (preferred != null && preferred != Sources.LRCLIB)
                                providerLyrics?.syncedLyrics ?: lrcLibLyrics?.syncedLyrics
                            else
                                lrcLibLyrics?.syncedLyrics ?: providerLyrics?.syncedLyrics,
                        ttmlLyrics = syllableLyrics?.ttmlLyrics ?: providerLyrics?.ttmlLyrics,
                        dateAdded = Clock.System.now().epochSeconds,
                    )
                )
                .also { localDao.insertSong(it.data.toSongEntity()) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            RushLogger.e(TAG, "Unexpected exception", e)
            return Result.Error(SourceError.Data.UNKNOWN, "Unexpected exception: $e")
        }
    }

    /**
     * Song search across Genius, LRCLIB, lrc.red and NetEase, merged and
     * deduplicated by title/artist. Genius results come first (they carry
     * artwork); provider-only songs get a negative synthetic id so they never
     * collide with Genius ids in the database.
     */
    override suspend fun searchGenius(query: String): Result<List<SearchResult>, SourceError> {
        val (geniusResults, lrcLibResults, providerResults) =
            withContext(Dispatchers.IO) {
                coroutineScope {
                    val genius = async { geniusApi.geniusSearch(query) }
                    val lrcLib = async { lrcLibApi.searchLrcLyrics(query, "") }
                    val providers = async { lyricsProviders.searchCandidates(query) }
                    Triple(genius.await(), lrcLib.await(), providers.await())
                }
            }

        val merged = linkedMapOf<String, SearchResult>()
        fun add(result: SearchResult) {
            val key =
                LyricsFormat.normalize(result.title) + "|" + LyricsFormat.normalize(result.artist)
            val existing = merged[key]
            merged[key] =
                if (existing == null) result
                else
                    existing.copy(
                        album = existing.album ?: result.album,
                        artUrl = existing.artUrl.ifBlank { result.artUrl },
                        url = existing.url.ifBlank { result.url },
                    )
        }

        if (geniusResults is Result.Success) {
            geniusResults.data.response.hits
                .filter { it.type == "song" }
                .forEach { hit ->
                    add(
                        SearchResult(
                            title = hit.result.title,
                            artist = hit.result.artistNames,
                            album = null,
                            artUrl = hit.result.songArtImageURL,
                            url = hit.result.url,
                            id = hit.result.id,
                        )
                    )
                }
        }
        if (lrcLibResults is Result.Success) {
            lrcLibResults.data
                .filter { it.instrumental != true && !it.artistName.isNullOrBlank() }
                .forEach { dto ->
                    add(
                        SearchResult(
                            title = dto.trackName,
                            artist = dto.artistName!!,
                            album = dto.albumName,
                            artUrl = "",
                            url = "",
                            id = syntheticId(Sources.LRCLIB, dto.trackName, dto.artistName),
                        )
                    )
                }
        }
        providerResults.forEach { candidate ->
            add(
                SearchResult(
                    title = candidate.title,
                    artist = candidate.artist,
                    album = candidate.album,
                    artUrl = candidate.artUrl,
                    url = candidate.url,
                    id = syntheticId(candidate.source, candidate.title, candidate.artist),
                )
            )
        }

        if (merged.isEmpty()) {
            return if (geniusResults is Result.Error)
                Result.Error(error = geniusResults.error, message = geniusResults.message)
            else Result.Success(emptyList())
        }

        // Fill missing artwork for the first results via iTunes search.
        val results =
            withContext(Dispatchers.IO) {
                coroutineScope {
                    merged.values.take(20).map { result ->
                        async {
                            if (result.artUrl.isNotBlank()) result
                            else
                                result.copy(
                                    artUrl =
                                        lyricsProviders.searchArtwork(
                                            result.title,
                                            result.artist,
                                        ) ?: ""
                                )
                        }
                    }.map { it.await() }
                }
            }
        return Result.Success(results)
    }

    override suspend fun updateGenius(id: Long): Result<String, SourceError> {
        if (!IS_PRIVATE_TOKEN_AVAILABLE) {
            // FOSS builds have no Genius token, so the Genius tab used to
            // fail on every song. Fall back to the plain lyrics already
            // fetched from the other providers instead of erroring.
            val saved = runCatching { localDao.getSongById(id) }.getOrNull()
            val plain = saved?.lyrics?.takeIf { it.isNotBlank() }
            return if (plain != null) Result.Success(plain)
            else Result.Error(SourceError.Data.NO_RESULTS)
        }

        val geniusLyrics = withContext(Dispatchers.IO) { geniusApi.getGeniusLyrics(id) }
        return when (geniusLyrics) {
            is Result.Success -> {
                localDao.updateGeniusLyrics(id, geniusLyrics.data)
                Result.Success(geniusLyrics.data)
            }
            is Result.Error -> Result.Error(SourceError.Data.UNKNOWN)
        }
    }

    override suspend fun searchCorrections(
        track: String,
        artist: String,
    ): Result<List<CorrectionSearchResult>, SourceError> {
        var searchResults = listOf<CorrectionSearchResult>()

        // LRCLIB and the provider chain in parallel; provider results are
        // appended after LRCLIB so the corrections dialog can offer TTML/LRC
        // alternatives from every source.
        val preferred = lyricsPrefs.getPreferredProviderFlow().first()
        val disabled = disabledProviders()
        val (lrcResults, providerResults) =
            withContext(Dispatchers.IO) {
                coroutineScope {
                    val lrcAsync = async {
                        if (Sources.LRCLIB in disabled)
                            Result.Success(emptyList())
                        else lrcLibApi.searchLrcLyrics(track, artist)
                    }
                    val providersAsync = async {
                        lyricsProviders.fetchAll(track, artist, null, preferred, disabled)
                    }
                    lrcAsync.await() to
                        providersAsync.await().map { provider ->
                            provider.toCorrectionSearchResult(track, artist)
                        }
                }
            }

        when (lrcResults) {
            is Result.Success -> {
                lrcResults.data
                    .filter { it.instrumental != true }
                    .forEach { dto ->
                        if (dto.syncedLyrics != null) {
                            searchResults =
                                searchResults.plus(
                                    CorrectionSearchResult.LineSyncedLyricsSearchResult(
                                        title = track,
                                        artist = artist,
                                        plainLyrics = dto.plainLyrics ?: "",
                                        lineSyncedLyrics = dto.syncedLyrics,
                                    )
                                )
                        } else {
                            searchResults =
                                searchResults.plus(
                                    CorrectionSearchResult.PlainLyricsSearchResult(
                                        title = track,
                                        artist = artist,
                                        plainLyrics = dto.plainLyrics ?: "",
                                    )
                                )
                        }
                    }

                return Result.Success(
                    if (preferred != null && preferred != Sources.LRCLIB)
                        (providerResults + searchResults).distinct()
                    else (searchResults + providerResults).distinct()
                )
            }

            is Result.Error -> {
                if (providerResults.isNotEmpty()) {
                    return Result.Success(providerResults.distinct())
                }
                return Result.Error(error = lrcResults.error, message = lrcResults.message)
            }
        }
    }

    override suspend fun ensureArtwork(id: Long, title: String, artist: String): String? {
        val artUrl =
            withContext(Dispatchers.IO) { lyricsProviders.searchArtwork(title, artist) }
                ?: return null
        runCatching {
            val entity = localDao.getSongById(id)
            localDao.updateSong(entity.copy(artUrl = artUrl))
        }
        return artUrl
    }

    override suspend fun ensureSyllableLyrics(
        id: Long,
        title: String,
        artist: String,
        album: String?,
    ): Boolean {
        if (id in syllableCheckedIds) return false
        val preferred = lyricsPrefs.getPreferredProviderFlow().first()
        val syllable =
            withContext(Dispatchers.IO) {
                lyricsProviders.fetchSyllable(title, artist, album, preferred, excludeSources = disabledProviders())
            } ?: return false
        val ttml = syllable.ttmlLyrics ?: return false
        syllableCheckedIds += id
        localDao.updateTTMLLyricsById(id, ttml)
        // A song saved with no plain lyrics (e.g. LRCLIB had nothing) would
        // otherwise keep showing the empty plain view even after TTML arrives.
        val existing = runCatching { localDao.getSongById(id) }.getOrNull()
        if (existing != null && existing.lyrics.isBlank() && syllable.plainLyrics.isNotBlank()) {
            localDao.updatePlainLyricsById(id, syllable.plainLyrics)
        }
        return true
    }

    override suspend fun getSpotifyCanvas(
        title: String,
        artist: String,
        album: String?,
    ): String? = withContext(Dispatchers.IO) { spotifyCanvasApi.fetchCanvasUrl(title, artist, album) }

    override suspend fun insertSong(song: Song) {
        localDao.insertSong(song.toSongEntity())
    }

    override suspend fun getSongs(): Flow<List<Song>> {
        return localDao.getAllSongs().map { entities -> entities.map { it.toSong() } }
    }

    override suspend fun getAllSongs(): List<Song> {
        return localDao.getAllSongs().first().map { it.toSong() }
    }

    override suspend fun getSongsPage(limit: Int, offset: Int): List<Song> {
        return localDao.getSongsPage(limit = limit, offset = offset).map { it.toSong() }
    }

    override suspend fun getSong(id: Long): Song {
        return localDao.getSongById(id).toSong()
    }

    override suspend fun getSong(query: String): List<Song> {
        return localDao.searchSong(query).map { it.toSong() }
    }

    override suspend fun deleteSong(id: Long) {
        localDao.deleteSong(id)
    }

    override suspend fun correctLyrics(id: Long, searchResult: CorrectionSearchResult) {
        when (searchResult) {
            is LineSyncedLyricsSearchResult -> {
                localDao.updateSyncedLyricsById(id, searchResult.lineSyncedLyrics)
                localDao.updatePlainLyricsById(
                    id,
                    searchResult.plainLyrics.ifBlank {
                        LyricsFormat.lrcToPlain(searchResult.lineSyncedLyrics)
                    },
                )
            }

            is PlainLyricsSearchResult ->
                localDao.updatePlainLyricsById(id, searchResult.plainLyrics)

            is SyllableSyncedLyricsSearchResult -> {
                localDao.updateTTMLLyricsById(id, searchResult.syllableSyncedLyrics)
                localDao.updatePlainLyricsById(
                    id,
                    searchResult.plainLyrics.ifBlank {
                        LyricsFormat.ttmlToPlain(searchResult.syllableSyncedLyrics)
                    },
                )
            }
        }
    }

    override suspend fun deleteAllSongs() {
        localDao.deleteAllSongs()
    }
}


/** Negative id for non-Genius search results, stable per source/title/artist. */
internal fun syntheticId(source: Sources, title: String, artist: String): Long {
    // FNV-1a 64-bit, kept negative so it never collides with Genius ids.
    var hash = -3750763034362895579L // 14695981039346656037 unsigned
    val key = "${source.name}|${LyricsFormat.normalize(title)}|${LyricsFormat.normalize(artist)}"
    for (c in key) {
        hash = hash xor c.code.toLong()
        hash *= 1099511628211L
    }
    return if (hash == Long.MIN_VALUE) -1L else -(kotlin.math.abs(hash) + 1)
}

private fun ProviderLyrics.toCorrectionSearchResult(
    track: String,
    artist: String,
): CorrectionSearchResult =
    when {
        ttmlLyrics != null ->
            CorrectionSearchResult.SyllableSyncedLyricsSearchResult(
                syllableSyncedLyrics = ttmlLyrics,
                plainLyrics = plainLyrics,
                title = track,
                source = source,
                artist = artist,
            )
        syncedLyrics != null ->
            CorrectionSearchResult.LineSyncedLyricsSearchResult(
                title = track,
                source = source,
                artist = artist,
                plainLyrics = plainLyrics,
                lineSyncedLyrics = syncedLyrics,
            )
        else ->
            CorrectionSearchResult.PlainLyricsSearchResult(
                plainLyrics = plainLyrics,
                title = track,
                source = source,
                artist = artist,
            )
    }
