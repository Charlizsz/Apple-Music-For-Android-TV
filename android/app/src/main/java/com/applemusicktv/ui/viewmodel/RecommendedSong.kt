package com.applemusicktv.ui.viewmodel

import com.applemusicktv.data.model.Album
import com.applemusicktv.data.model.Song

/** Only enrich from the same recording. Never guess a release by title alone. */
internal fun Album.recommendedSong(detail: Song?): Song {
    val exact = detail?.takeIf { it.id == id && !it.isMusicVideo }
    return Song(
        id = id, type = type,
        title = exact?.title?.takeIf { it.isNotBlank() } ?: title,
        artistName = exact?.artistName?.takeIf { it.isNotBlank() } ?: artistName,
        albumName = exact?.albumName?.takeIf { it.isNotBlank() } ?: songAlbum,
        durationMs = exact?.durationMs?.takeIf { it > 0 } ?: songDuration,
        artworkUrl = exact?.artworkUrl ?: artworkUrl,
        artworkBgColor = exact?.artworkBgColor ?: artworkBgColor,
        previewUrl = exact?.previewUrl,
        hasLyrics = exact?.hasLyrics ?: false, trackNumber = exact?.trackNumber,
        genreNames = exact?.genreNames ?: genreNames, artistId = exact?.artistId ?: artistId,
        albumId = exact?.albumId, dateAdded = exact?.dateAdded
    )
}
