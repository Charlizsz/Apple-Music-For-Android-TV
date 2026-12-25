package com.applemusicktv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.*
import com.applemusicktv.ui.components.TouchSurface
import com.applemusicktv.ui.components.pageHorizontalInset
import com.applemusicktv.ui.viewmodel.ArtistDetailUiState
import kotlinx.coroutines.launch

// Adapted from amtv v2.0 ArtistDetailScreenV2, retaining AMATV's focus and touch handling.
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun ArtistAbout(state: ArtistDetailUiState, title: String, bio: String?, facts: Boolean, english: Boolean) {
    var showAbout by remember(state.name) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = pageHorizontalInset, end = pageHorizontalInset, top = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        if (bio != null) {
            TouchSurface(onClick = { showAbout = true },
                modifier = Modifier.weight(1f).heightIn(min = 130.dp),
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
                colors = ClickableSurfaceDefaults.colors(containerColor = Color(0x14FFFFFF), focusedContainerColor = Color(0x24FFFFFF)),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.01f)) {
                Column(Modifier.padding(18.dp)) {
                    Text(bio, fontSize = 13.sp, color = Color(0xFF9A9AA0), lineHeight = 20.sp, maxLines = 8,
                        overflow = TextOverflow.Ellipsis)
                    Text(if (english) "Read more" else "阅读更多", fontSize = 11.sp, color = Color(0xFFFF453A),
                        fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
        if (facts) {
            Column(Modifier.then(if (bio == null) Modifier.fillMaxWidth().focusable() else Modifier.fillMaxWidth(.28f).widthIn(max = 220.dp)),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                state.origin?.let { AboutFact(if (english) "FROM" else "来自", it) }
                state.born?.let { AboutFact(if (english) "BORN" else "出生或成立于", it) }
                if (state.genres.isNotEmpty()) AboutFact(if (english) "GENRE" else "流派", state.genres.joinToString(", "))
            }
        }
    }
    if (showAbout) {
        val fullBio = bio.orEmpty()
        val scroll = rememberScrollState()
        val overlayFocus = remember { FocusRequester() }
        val scope = rememberCoroutineScope()
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { showAbout = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        ) {
            LaunchedEffect(Unit) { runCatching { overlayFocus.requestFocus() } }
            Box(Modifier.fillMaxSize().background(Color(0xF2000000)), contentAlignment = Alignment.Center) {
                Column(
                    Modifier.fillMaxWidth(0.72f).fillMaxHeight(0.82f)
                        .clip(RoundedCornerShape(20.dp)).background(Color(0x24FFFFFF)).padding(32.dp)
                        .focusRequester(overlayFocus)
                        .focusable()
                        .onPreviewKeyEvent { ev ->
                            if (ev.type != androidx.compose.ui.input.key.KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            when (ev.key) {
                                androidx.compose.ui.input.key.Key.DirectionDown -> { scope.launch { scroll.animateScrollBy(320f) }; true }
                                androidx.compose.ui.input.key.Key.DirectionUp -> { scope.launch { scroll.animateScrollBy(-320f) }; true }
                                androidx.compose.ui.input.key.Key.Back, androidx.compose.ui.input.key.Key.DirectionCenter,
                                androidx.compose.ui.input.key.Key.Enter -> { showAbout = false; true }
                                else -> true
                            }
                        },
                ) {
                    Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Spacer(Modifier.height(16.dp))
                    Text(fullBio, fontSize = 15.sp, color = Color(0xFFBFBFC5), lineHeight = 24.sp,
                        modifier = Modifier.weight(1f).verticalScroll(scroll))
                    Spacer(Modifier.height(14.dp))
                    Text(if (english) "Press OK or Back to close  ·  Up/Down to scroll" else "确定或返回关闭  ·  上下滚动", fontSize = 11.sp, color = Color(0xFF8A8A8E))
                }
            }
        }
    }
}

internal fun stripHtml(s: String): String =
    s.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("<[^>]+>"), "")
        .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
        .replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'").replace("&nbsp;", " ")
        .trim()

/** One labelled fact in the artist About column (FROM / BORN / GENRE). */
@Composable
private fun AboutFact(label: String, value: String) {
    Column {
        Text(label, fontSize = 10.sp, color = Color(0xFFB9B9C0), fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp)
        Text(value, fontSize = 14.sp, color = Color.White, modifier = Modifier.padding(top = 2.dp))
    }
}
