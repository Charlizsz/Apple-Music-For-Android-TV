package com.applemusicktv.ui.viewmodel

import com.applemusicktv.data.model.Album
import com.applemusicktv.data.model.Song
import org.junit.Assert.*
import org.junit.Test

class RecommendedSongTest {
    private val card = Album("42","Track","Artist",artworkUrl="cover",type="songs",
        songAlbum="Record", songDuration=187907)
    private val detail = Song("42","Track","Artist","Record",187907,null,null,"preview",albumId="51")
    @Test fun cardRetainsReleaseWhenLookupUnavailable() {
        val s = card.recommendedSong(null)
        assertEquals(187907L,s.durationMs)
        assertEquals("Record",s.albumName)
        assertEquals("42",s.id)
    }
    @Test fun staleCardReceivesSameRecordingDetails() {
        val s = card.copy(songAlbum="",songDuration=0).recommendedSong(detail)
        assertEquals(detail.copy(artworkUrl="cover"),s)
    }
    @Test fun differentRecordingsAndVideosAreNotSubstituted() {
        assertEquals(card.recommendedSong(null),card.recommendedSong(detail.copy(id="43")))
        assertEquals(card.recommendedSong(null),card.recommendedSong(detail.copy(type="music-videos")))
    }
    @Test fun distinguishesContentRestrictionsFromMissingItems() {
        assertTrue(com.applemusicktv.media.isExplicitRestriction("Remove the explicit content restriction for Apple Music."))
        assertFalse(com.applemusicktv.media.isExplicitRestriction("Item no longer available"))
        assertFalse(com.applemusicktv.media.isExplicitRestriction(null))
    }
}
