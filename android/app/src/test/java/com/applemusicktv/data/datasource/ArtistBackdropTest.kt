package com.applemusicktv.data.datasource

import org.junit.Assert.*
import org.junit.Test

class ArtistBackdropTest {
    private val picture = mapOf("url" to "https://example.com/{w}x{h}{c}.{f}")
    @Test fun keepsTransparentWordmarkAndWideMotion() {
        val art = mapOf("bannerUber" to picture, "musicContentColorLogoTrimmed" to
            (picture + mapOf("width" to 800.0, "height" to 200.0)))
        val video = mapOf("motionArtistFullscreen16x9" to mapOf("video" to "https://example.com/clip.m3u8", "previewFrame" to picture))
        val result = artistBackdrop(mapOf("editorialArtwork" to art, "editorialVideo" to video))
        assertEquals("https://example.com/1200x300bb.png", result.logo)
        assertEquals("https://example.com/1600x900bb.jpg", result.photo)
        assertEquals(result.photo, result.poster)
        assertEquals("https://example.com/clip.m3u8", result.video)
    }
    @Test fun missingAssetsLeaveOrdinaryPortraitAndNameAvailable() {
        assertEquals(ArtistBackdrop(null,null,null,null), artistBackdrop(emptyMap<String,Any>()))
        val art = mapOf("subscriptionHero" to false, "bannerUber" to picture, "musicContentColorLogoTrimmed" to picture)
        val result = artistBackdrop(mapOf("editorialArtwork" to art))
        assertNull(result.logo)
        assertNotNull(result.photo)
        assertNull(result.video)
    }
}
