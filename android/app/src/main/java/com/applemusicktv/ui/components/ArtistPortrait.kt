package com.applemusicktv.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.*
import coil.compose.AsyncImage
import com.applemusicktv.ui.theme.AppPalette

/** All artist entry points keep a stationary label and hit area. Only the portrait scales. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun ArtistTarget(modifier: Modifier, openArtist: () -> Unit, content: @Composable (Float) -> Unit) {
    TouchSurface(
        onClick = openArtist, modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(RectangleShape),
        colors = ClickableSurfaceDefaults.colors(containerColor = Color.Transparent,
            focusedContainerColor = Color.Transparent, pressedContainerColor = Color.Transparent),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 1f),
        border = ClickableSurfaceDefaults.border(border = Border.None, focusedBorder = Border.None, pressedBorder = Border.None),
        glow = ClickableSurfaceDefaults.glow(glow = Glow.None, focusedGlow = Glow.None, pressedGlow = Glow.None),
    ) {
        val focused = LocalArtworkFocused.current
        val progress by animateFloatAsState(if (focused) 1f else 0f,
            animationSpec = tween(if (focused) 180 else 130), label = "artistPortraitFocus")
        content(progress)
    }
}

@Composable
private fun Portrait(url: String?, diameter: Dp, progress: Float, dark: Boolean) {
    val ring = if (dark) Color.White else Color(0xFF333338)
    val contrast = if (dark) Color.Black else Color.White
    Box(Modifier.size(diameter).graphicsLayer {
        val zoom = 1f + .07f * progress
        scaleX = zoom
        scaleY = zoom
    }.drawBehind {
        if (progress > 0f) {
            val radius = size.minDimension / 2f + 3.dp.toPx()
            drawCircle(contrast.copy(alpha = .38f * progress), radius, style = Stroke(4.dp.toPx()))
            drawCircle(ring.copy(alpha = .96f * progress), radius, style = Stroke(2.dp.toPx()))
        }
    }.clip(CircleShape).background(if (dark) Color(0xFF38383D) else Color(0xFFE8E8ED))) {
        if (url != null) {
            val pixels = if (diameter >= 100.dp) "240" else (diameter.value * 2.2f).toInt().toString()
            AsyncImage(model = url.replace("{w}", pixels).replace("{h}", pixels).replace("{f}", "jpg"),
                contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
internal fun ArtistPortraitCard(
    name: String, url: String?, width: Dp, diameter: Dp, subtitle: String? = null,
    onDarkArtwork: Boolean = false, openArtist: () -> Unit,
) {
    val dark = onDarkArtwork || AppPalette.isDark
    val primary = if (dark) Color.White else AppPalette.primary
    ArtistTarget(Modifier.width(width), openArtist) { progress ->
        // Reserve space inside the surface for the ring, including the largest search portrait.
        Column(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Portrait(url, diameter, progress, dark)
            Spacer(Modifier.height(12.dp))
            Text(name, fontSize = if (diameter < 100.dp) 11.sp else 12.sp, fontWeight = FontWeight.Medium,
                color = primary.copy(alpha = .78f + .22f * progress), maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 3.dp))
            if (subtitle != null) Text(subtitle, fontSize = 10.sp, color = AppPalette.secondary)
        }
    }
}

@Composable
internal fun ArtistPortraitRow(name: String, url: String?, modifier: Modifier, openArtist: () -> Unit) {
    ArtistTarget(modifier, openArtist) { progress ->
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Portrait(url, 44.dp, progress, AppPalette.isDark)
            Text(name, fontSize = 14.sp, color = AppPalette.primary.copy(alpha = .78f + .22f * progress),
                fontWeight = FontWeight.Medium)
        }
    }
}
