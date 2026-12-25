package com.applemusicktv.ui.viewmodel

import com.applemusicktv.data.model.Song
import com.applemusicktv.data.repository.playlistResourceType
import com.applemusicktv.lyrics.spicy.romanization.RomanizationService
import org.junit.Assert.*
import org.junit.Test

class AmatvPortTest {
    private val track = Song("123", "test", "", "", 90000, null, null, null)

    @Test fun playlistTypeFollowsIdAndMediaKind() {
        assertEquals("songs", track.playlistResourceType)
        assertEquals("library-songs", track.copy(id = "i.123").playlistResourceType)
        val video = track.copy(type = "music-videos")
        assertEquals("music-videos", video.playlistResourceType)
        assertEquals("library-music-videos", video.copy(id = "l.123").playlistResourceType)
    }

    @Test fun stationSurvivesTrackMetadata() {
        val station = track.copy(id = "ra.123", title = "Radio")
        val saved = playbackBookmark(track, listOf(track), 0, 38972L, true, station)
        assertEquals(station, saved.song)
        assertEquals(listOf(station), saved.queue)
        assertEquals(0L, saved.positionMs)
    }

    @Test fun normalSongKeepsEvenShortPosition() {
        for (position in listOf(1L, 2500L, 41700L)) {
            assertEquals(position, playbackBookmark(track, listOf(track), 0, position, true, null).positionMs)
        }
    }

    @Test fun japaneseContextCoversKanjiOnlyLines() {
        val result = RomanizationService.romanize(listOf(listOf("こんにちは"), listOf("東京"), listOf("abc")))
        assertTrue(result[0].single().orEmpty().isNotBlank())
        assertTrue(result[1].single().orEmpty().startsWith("t", ignoreCase = true))
        assertNull(result[2].single())
    }
}
