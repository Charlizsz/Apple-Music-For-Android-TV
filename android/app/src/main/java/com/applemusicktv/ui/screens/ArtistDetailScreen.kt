package com.applemusicktv.ui.screens

import com.applemusicktv.i18n.tr
import com.applemusicktv.R

import com.applemusicktv.ui.components.ArtistPortraitCard
import com.applemusicktv.ui.components.pageHorizontalInset
import com.applemusicktv.ui.components.FadeThrough
import com.applemusicktv.ui.components.TouchSurface as Surface

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.*
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.applemusicktv.ui.components.Glyph
import com.applemusicktv.ui.components.MotionArtwork
import com.applemusicktv.ui.viewmodel.ArtistDetailUiState
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.*
import com.applemusicktv.ui.navigation.ReturnLazyColumn as LazyColumn
import com.applemusicktv.ui.components.FirstTabReturnItem
import com.applemusicktv.ui.components.tabReturnItem
import com.applemusicktv.ui.components.rememberTabAwareListState
import com.applemusicktv.ui.navigation.ReturnLazyRow as LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.*
import coil.compose.AsyncImage
import com.applemusicktv.data.model.Album
import com.applemusicktv.data.model.Song
import com.applemusicktv.ui.components.AlbumCard
import com.applemusicktv.ui.viewmodel.ArtistDetailViewModel
import com.applemusicktv.ui.viewmodel.PlayerViewModel

@OptIn(ExperimentalTvMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun ArtistDetailScreen(
    playerVm: PlayerViewModel,
    onAlbumClick: (String) -> Unit,
    onArtistClick: (String) -> Unit,
    onPlaylistClick: (String, String, String) -> Unit,
    modifier: Modifier = Modifier,
    onReturnToTab: (() -> Unit)? = null,
    tabBarFocused: Boolean = false,
) {
    val vm: ArtistDetailViewModel = hiltViewModel()
    val state by vm.state.collectAsState()
    val listState = rememberTabAwareListState(tabBarFocused)
    val playEntryFocus = com.applemusicktv.ui.navigation.rememberDetailPlayEntryFocus(
        ready = !state.isLoading && state.error == null && state.topSongs.isNotEmpty(),
        loading = state.isLoading,
        beforeFocus = { listState.scrollToItem(0) },
    )

    FadeThrough(state, modifier = modifier.fillMaxSize(), contentKey = { when { it.isLoading -> "loading"; it.error != null -> "error"; else -> "content" } }) { state ->
        if (state.isLoading) {
            Box(Modifier.fillMaxSize().background(com.applemusicktv.ui.theme.AppPalette.adaptive(Color(0xFFFFFFFF), Color(0xFF101012))), Alignment.Center) {
                CircularProgressIndicator(color = Color(0xFFFA233B))
            }
            return@FadeThrough
        }
        if (state.error != null) {
            Box(Modifier.fillMaxSize().background(com.applemusicktv.ui.theme.AppPalette.adaptive(Color(0xFFFFFFFF), Color(0xFF101012))), Alignment.Center) {
                Text(tr(R.string.msg_096, com.applemusicktv.i18n.AppLanguage.message(state.error)), color = Color(0xFFFF3B30), fontSize = 14.sp)
            }
            return@FadeThrough
        }

        val english = com.applemusicktv.i18n.AppLanguage.code == "en"
        val about = remember(state.bio) { state.bio?.let(::stripHtml)?.takeIf { it.isNotBlank() } }
        val facts = state.origin != null || state.born != null || state.genres.isNotEmpty()
        val scope = rememberCoroutineScope()
        val heroFocus = remember { androidx.compose.ui.focus.FocusRequester() }
        val firstSong = remember { androidx.compose.ui.focus.FocusRequester() }
        var moving by remember { mutableStateOf(false) }
        // TV Compose normally places a focused control near the top third. The hero
        // owns the entire viewport, so keep its buttons anchored at the bottom.
        var heroFocused by remember { mutableStateOf(false) }
        val normalScroll = LocalBringIntoViewSpec.current
        val artistScroll = remember(normalScroll) {
            object : BringIntoViewSpec {
                override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                    if (moving || heroFocused) return 0f
                    return normalScroll.calculateScrollDistance(offset, size, containerSize)
                }
            }
        }
        fun move(toSongs: Boolean) {
            if (moving) return
            moving = true
            scope.launch {
                try {
                    listState.animateScrollToItem(if (toSongs) 1 else 0)
                    withFrameNanos { }
                    val target = if (toSongs) firstSong else heroFocus
                    if (listState.layoutInfo.visibleItemsInfo.any { it.index == (if (toSongs) 2 else 0) })
                        target.requestFocus()
                    withFrameNanos { }
                } finally { moving = false }
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF101012))) {
            val height = maxHeight
            val width = maxWidth
            val dim = remember(listState) { derivedStateOf {
                if (listState.firstVisibleItemIndex > 0) 1f
                else (listState.firstVisibleItemScrollOffset / (listState.layoutInfo.viewportSize.height
                    .coerceAtLeast(1) * .65f)).coerceIn(0f, 1f)
            } }
            val lowPower by remember(playerVm) { playerVm.state.map { it.lowPowerMode }.distinctUntilChanged() }
                .collectAsState(initial = playerVm.state.value.lowPowerMode)
            ArtistCanvas(state, width, height, dim, !lowPower)
            CompositionLocalProvider(LocalBringIntoViewSpec provides artistScroll) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().onPreviewKeyEvent {
                        moving && (it.key == Key.DirectionDown || it.key == Key.DirectionUp)
                    },
                    state = listState,
                    contentPadding = PaddingValues(bottom = 80.dp),
                ) {
                    val firstInteractive = FirstTabReturnItem(onReturnToTab)
                    val hasSongs = state.topSongs.isNotEmpty()
                    tabReturnItem(if (hasSongs) firstInteractive.claim() else null) {
                        Box(Modifier.fillMaxWidth().height(height), contentAlignment = Alignment.BottomCenter) {
                            Column(Modifier.padding(bottom = (height * .085f).coerceAtLeast(16.dp)),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                ArtistWordmark(state, width, height)
                                if (hasSongs) {
                                    Spacer(Modifier.height(14.dp))
                                    Row(Modifier.onFocusChanged { heroFocused = it.hasFocus }.onPreviewKeyEvent {
                                        if (it.key != Key.DirectionDown) false else {
                                            if (it.type == KeyEventType.KeyDown) move(true)
                                            true
                                        }
                                    }.focusGroup(), verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                                        ArtistControl(Glyph.SHUFFLE, tr(R.string.msg_098)) {
                                            playerVm.playAlbum(state.topSongs, state.topSongs.indices.random(), shuffle = true)
                                        }
                                        ArtistControl(Glyph.PLAY, tr(R.string.msg_001),
                                            playEntryFocus.focusRequester(heroFocus)) { playerVm.playAlbum(state.topSongs, 0) }
                                        ArtistControl(Glyph.RADIO, tr(R.string.msg_099)) {
                                            val request = playerVm.reserveStationRequest("artist-station:${state.name}",
                                                tr(R.string.msg_033, state.name), state.artworkUrl?.replace("{w}", "600")
                                                    ?.replace("{h}", "600")?.replace("{f}", "jpg"))
                                            val job = vm.playStation { songs -> playerVm.playAlbumIfCurrent(request, songs) }
                                            playerVm.watchStationRequest(request, job)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (hasSongs) {
                        item {
                            Spacer(Modifier.height(68.dp))
                            SectionTitle(tr(R.string.msg_097))
                        }
                        item {
                            ArtistTopSongs(state.topSongs, playerVm, Modifier.focusRequester(firstSong)) {
                                move(false)
                            }
                        }
                    }
                    state.latestRelease?.let { latest ->
                        item { SectionTitle(tr(R.string.msg_101)) }
                        tabReturnItem(firstInteractive.claim()) {
                            Box(Modifier.padding(horizontal = pageHorizontalInset, vertical = 8.dp)) {
                                AlbumCard(onDarkArtwork = true, album = latest, size = 180, onClick = { onAlbumClick(latest.id) })
                            }
                        }
                    }

                    if (state.albums.isNotEmpty()) {
                        item { SectionTitle(tr(R.string.msg_070)) }
                        tabReturnItem(firstInteractive.claim()) { AlbumRow(state.albums, onAlbumClick) }
                    }
                    if (state.featuredAlbums.isNotEmpty()) {
                        item { SectionTitle(tr(R.string.msg_102)) }
                        tabReturnItem(firstInteractive.claim()) { AlbumRow(state.featuredAlbums, onAlbumClick) }
                    }

                    if (state.playlists.isNotEmpty()) {
                        item { SectionTitle(if (english) "Playlists" else "歌单") }
                        tabReturnItem(firstInteractive.claim()) {
                            LazyRow(contentPadding = PaddingValues(horizontal = pageHorizontalInset, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                items(state.playlists, key = { it.id }) { pl ->
                                    AlbumCard(album = pl, size = 156, onDarkArtwork = true,
                                        onClick = { onPlaylistClick(pl.id, pl.title, pl.artworkUrl(500).orEmpty()) })
                                }
                            }
                        }
                    }
                    if (about != null || facts) {
                        val title = if (english) "About ${state.name}" else "关于 ${state.name}"
                        item { SectionTitle(title) }
                        tabReturnItem(firstInteractive.claim()) {
                            ArtistAbout(state, title, about, facts, english)
                        }
                    }
                    if (state.similarArtists.isNotEmpty()) {
                        item { SectionTitle(tr(R.string.msg_103)) }
                        tabReturnItem(firstInteractive.claim()) {
                            LazyRow(contentPadding = PaddingValues(horizontal = pageHorizontalInset), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                                items(state.similarArtists, key = { it.id }) { a ->
                                    ArtistPortraitCard(a.name, a.artworkUrl, 120.dp, 100.dp, onDarkArtwork = true) { onArtistClick(a.id) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF5F5F7),
        modifier = Modifier.padding(start = pageHorizontalInset, end = pageHorizontalInset, top = 24.dp, bottom = 12.dp))
}

@Composable
private fun ArtistCanvas(state: ArtistDetailUiState, width: androidx.compose.ui.unit.Dp,
                         height: androidx.compose.ui.unit.Dp, dim: State<Float>, animate: Boolean) {
    val images = remember(state) { listOfNotNull(state.heroUrl, state.heroPosterUrl,
        state.artworkUrl?.replace("{w}", "1400")?.replace("{h}", "1400")?.replace("{f}", "jpg")).distinct() }
    var photo by remember(images) { mutableIntStateOf(0) }
    Box(Modifier.fillMaxSize().clip(androidx.compose.ui.graphics.RectangleShape)) {
        images.getOrNull(photo)?.let { url ->
            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize(), onError = { photo++ })
        }
        if (animate) state.heroVideoUrl?.let { url ->
            val w = maxOf(width, height * (16f / 9f))
            MotionArtwork(url, play = true, startDelayMs = 120L, maxVideoSize = 1920, artistBackground = true,
                modifier = Modifier.align(Alignment.Center).requiredSize(w, w * (9f / 16f)))
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to Color(0x66000000), .24f to Color.Transparent, .38f to Color.Transparent,
            .60f to Color(0x55000000), .75f to Color(0x70000000), 1f to Color(0xE6000000))))
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = dim.value }.background(Color(0xB8000000)))
    }
}

@Composable
private fun ArtistWordmark(state: ArtistDetailUiState, width: androidx.compose.ui.unit.Dp,
                           height: androidx.compose.ui.unit.Dp) {
    var failed by remember(state.logoUrl) { mutableStateOf(false) }
    if (state.logoUrl != null && !failed) {
        AsyncImage(model = state.logoUrl, contentDescription = state.name, contentScale = ContentScale.Fit,
            modifier = Modifier.size(minOf(390.dp, width * .70f), minOf(106.dp, height * .20f)),
            onError = { failed = true },
            onSuccess = { if (com.applemusicktv.BuildConfig.DEBUG) android.util.Log.i("ArtistPage", "Wordmark ready") })
    } else Text(state.name, fontSize = 44.sp, lineHeight = 49.sp, fontWeight = FontWeight.Bold,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = Color.White, maxLines = 2,
        modifier = Modifier.padding(horizontal = pageHorizontalInset))
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun ArtistControl(glyph: Glyph, label: String, modifier: Modifier = Modifier, action: () -> Unit) {
    val play = glyph == Glyph.PLAY
    var focused by remember { mutableStateOf(false) }
    Surface(onClick = action, modifier = modifier.size(if (play) 72.dp else 52.dp)
        .onFocusChanged { focused = it.isFocused }.semantics { contentDescription = label },
        shape = ClickableSurfaceDefaults.shape(CircleShape),
        colors = ClickableSurfaceDefaults.colors(containerColor = if (play) Color(0xFFFA233B) else Color(0x55FFFFFF),
            focusedContainerColor = if (play) Color(0xFFFF364E) else Color(0x77FFFFFF)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.09f)) {
        Box(Modifier.fillMaxSize().then(if (focused) Modifier.border(2.dp, Color.White, CircleShape) else Modifier),
            contentAlignment = Alignment.Center) {
            com.applemusicktv.ui.components.Icon(glyph, if (play) 26.dp else 19.dp, Color.White)
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun AlbumRow(albums: List<Album>, onAlbumClick: (String) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = pageHorizontalInset), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        items(albums, key = { it.id }) { album ->
            AlbumCard(onDarkArtwork = true, album = album, size = 150, onClick = { onAlbumClick(album.id) })
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ArtistTopSongs(
    songs: List<Song>,
    playerVm: PlayerViewModel,
    firstModifier: Modifier,
    returnToHero: () -> Unit,
) {
    val visible = remember(songs) { songs.take(9) }
    val inset = pageHorizontalInset
    val gap = 18.dp
    val margin = with(androidx.compose.ui.platform.LocalDensity.current) { inset.toPx() }
    // Do not shift the middle column while it is already fully readable.
    val edges = remember(margin) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                val right = offset + size - containerSize + margin
                return when {
                    offset < margin - 1f -> offset - margin
                    right > 1f -> right
                    else -> 0f
                }
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Two full columns and one third of the next at TV widths.
        val columnWidth = ((maxWidth - inset - gap * 2) * (3f / 7f))
            .coerceAtLeast(216.dp).coerceAtMost((maxWidth - inset * 2).coerceAtLeast(1.dp))
        CompositionLocalProvider(LocalBringIntoViewSpec provides edges) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = inset),
                horizontalArrangement = Arrangement.spacedBy(gap)) {
                repeat((visible.size + 2) / 3) { column ->
                    Column(Modifier.width(columnWidth), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        repeat(minOf(3, visible.size - column * 3)) { row ->
                            val index = column * 3 + row
                            val song = visible[index]
                            val focus = (if (index == 0) firstModifier else Modifier).onPreviewKeyEvent {
                                if (row != 0 || it.key != Key.DirectionUp) false else {
                                    if (it.type == KeyEventType.KeyDown) returnToHero()
                                    true
                                }
                            }
                            Surface(
                                onClick = { playerVm.playAlbum(visible, index) },
                                onLongClick = { playerVm.addToQueue(song) },
                                modifier = focus.fillMaxWidth(),
                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(9.dp)),
                                colors = ClickableSurfaceDefaults.colors(containerColor = Color.Transparent,
                                    focusedContainerColor = Color(0x40FFFFFF)),
                                scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                            ) {
                                Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Box(Modifier.size(46.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF38383D))) {
                                        if (song.artworkUrl != null) AsyncImage(model = song.artworkUrl(120),
                                            contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                    }
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(song.title, fontSize = 14.sp, color = Color.White, maxLines = 1,
                                            fontWeight = FontWeight.Medium, overflow = TextOverflow.Ellipsis)
                                        Text(song.albumName, fontSize = 12.sp, color = Color(0xFFD0D0D5),
                                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
