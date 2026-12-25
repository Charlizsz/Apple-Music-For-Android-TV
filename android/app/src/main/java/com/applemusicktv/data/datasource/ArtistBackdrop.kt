package com.applemusicktv.data.datasource

internal data class ArtistBackdrop(val photo: String?, val video: String?, val poster: String?, val logo: String?)

/** The trimmed wordmark is an image with transparency, not a font. */
internal fun artistBackdrop(attributes: Map<*, *>): ArtistBackdrop {
    fun Any?.image(w: Int = 1600, h: Int = 900, format: String = "jpg"): String? =
        ((this as? Map<*, *>)?.get("url") as? String)?.takeIf { it.startsWith("https://") }
            ?.replace("{w}", w.toString())?.replace("{h}", h.toString())
            ?.replace("{c}", "bb")?.replace("{f}", format)
    val art = attributes["editorialArtwork"] as? Map<*, *>
    val photo = listOf("subscriptionHero", "bannerUber", "centeredFullscreenBackground",
        "storeFlowcase", "superHeroWide", "brickPlus").firstNotNullOfOrNull { art?.get(it).image() }
    val mark = art?.get("musicContentColorLogoTrimmed") as? Map<*, *>
    val width = (mark?.get("width") as? Number)?.toDouble() ?: 0.0
    val height = (mark?.get("height") as? Number)?.toDouble() ?: 0.0
    val logo = if (width > 0 && height > 0)
        mark.image(1200, (1200 * height / width).toInt().coerceIn(1,2400), "png")
            ?.replace(Regex("""[.](jpg|webp)$"""), ".png") else null
    val motion = (attributes["editorialVideo"] as? Map<*, *>)?.get("motionArtistFullscreen16x9") as? Map<*, *>
    return ArtistBackdrop(photo, (motion?.get("video") as? String)?.takeIf { it.startsWith("https://") },
        motion?.get("previewFrame").image(), logo)
}
