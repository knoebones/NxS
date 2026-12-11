@file:OptIn(ExperimentalTvMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.nuvio.tv.nxs.home

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import com.nuvio.tv.nxs.design.nxsRemembered
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.nuvio.tv.core.tmdb.TmdbKey
import com.nuvio.tv.nxs.catalog.NxsRow
import com.nuvio.tv.nxs.catalog.NxsService
import com.nuvio.tv.nxs.catalog.NxsTitle
import com.nuvio.tv.nxs.design.NxsBadge
import com.nuvio.tv.nxs.design.NxsButton
import com.nuvio.tv.nxs.design.NxsButtonStyle
import com.nuvio.tv.nxs.design.NxsCard
import com.nuvio.tv.nxs.design.NxsColors
import com.nuvio.tv.nxs.design.NxsContinueCard
import com.nuvio.tv.nxs.design.NxsHintBar
import com.nuvio.tv.nxs.design.NxsSectionHeader
import com.nuvio.tv.nxs.design.NxsShapes
import com.nuvio.tv.nxs.design.NxsSpace
import com.nuvio.tv.nxs.design.NxsText
import com.nuvio.tv.nxs.design.NxsType
import com.nuvio.tv.ui.screens.home.ContinueWatchingItem
import com.nuvio.tv.ui.screens.home.HomeViewModel
import kotlinx.coroutines.delay
import androidx.tv.material3.ExperimentalTvMaterial3Api

/** Where content starts, to the right of the side menu. */
private val PageStart = 40.dp
private val CardWidth = 200.dp
private val CardHeight = 113.dp

/**
 * The NxS Home screen: hero, Continue Watching, streaming services, Top 10 shows today,
 * popular movies and popular shows. Catalogs come from TMDB with the person's own key.
 */
@Composable
fun NxsHomeScreen(
    onOpenTitle: (NxsTitle) -> Unit,
    onPlayTitle: (NxsTitle) -> Unit,
    onOpenService: (String) -> Unit,
    onContinueWatching: (ContinueWatchingItem) -> Unit,
    viewModel: NxsHomeViewModel = hiltViewModel(),
    homeViewModel: HomeViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val homeState by homeViewModel.uiState.collectAsStateWithLifecycle()
    // Opening a title uses its IMDb id when it has been looked up already (see prefetchIds).
    val openTitle: (NxsTitle) -> Unit = { onOpenTitle(viewModel.withIds(it)) }
    val playTitle: (NxsTitle) -> Unit = { onPlayTitle(viewModel.withIds(it)) }

    // Tell the start-up screen Home is ready (once its rows load, or after 4 seconds at most),
    // otherwise the start-up splash stays up.
    val startupLoadingState = com.nuvio.tv.ui.components.LocalStartupLoadingState.current
    LaunchedEffect(state.loading, startupLoadingState) {
        if (!state.loading) startupLoadingState?.complete = true
    }
    LaunchedEffect(startupLoadingState) {
        delay(4000)
        startupLoadingState?.complete = true
    }
    val continueWatching = homeState.continueWatchingItems

    // First run: ask for the person's own TMDB key once.
    val context = LocalContext.current
    var askKey by rememberSaveable {
        mutableStateOf(TmdbKey.value.isBlank() && !TmdbKey.promptShown(context))
    }
    if (askKey) {
        com.nuvio.tv.ui.screens.settings.NxsTmdbKeyDialog(
            currentValue = "",
            welcome = true,
            onSave = {
                TmdbKey.markPromptShown(context)
                askKey = false
                viewModel.refresh()
            },
            onDismiss = {
                TmdbKey.markPromptShown(context)
                askKey = false
            }
        )
    }

    // The hero shows the focused title; otherwise today's pick, which only changes when you press
    // Left / Right on its buttons (it never moves on by itself).
    // NxS settings (Settings → Home & Trailers); changes show straight away.
    val prefTrailers by com.nuvio.tv.nxs.settings.NxsPrefs.trailersOn.flow.collectAsStateWithLifecycle()
    val prefSound by com.nuvio.tv.nxs.settings.NxsPrefs.trailerSound.flow.collectAsStateWithLifecycle()
    val prefTrailerStart by com.nuvio.tv.nxs.settings.NxsPrefs.trailerStart.flow.collectAsStateWithLifecycle()
    val prefFollow by com.nuvio.tv.nxs.settings.NxsPrefs.heroFollowsFocus.flow.collectAsStateWithLifecycle()
    val prefStartOnPlay by com.nuvio.tv.nxs.settings.NxsPrefs.startOnPlay.flow.collectAsStateWithLifecycle()
    val prefCw by com.nuvio.tv.nxs.settings.NxsPrefs.showContinueWatching.flow.collectAsStateWithLifecycle()
    val prefServices by com.nuvio.tv.nxs.settings.NxsPrefs.showServices.flow.collectAsStateWithLifecycle()
    val prefTop by com.nuvio.tv.nxs.settings.NxsPrefs.showTopTen.flow.collectAsStateWithLifecycle()
    val prefMovies by com.nuvio.tv.nxs.settings.NxsPrefs.showPopularMovies.flow.collectAsStateWithLifecycle()
    val prefShows by com.nuvio.tv.nxs.settings.NxsPrefs.showPopularShows.flow.collectAsStateWithLifecycle()
    val prefHidden by com.nuvio.tv.nxs.settings.NxsPrefs.hiddenServices.flow.collectAsStateWithLifecycle()
    val shownServices = remember(state.services, prefHidden, prefServices) {
        if (!prefServices) emptyList() else {
            val hidden = com.nuvio.tv.nxs.settings.NxsPrefs.hiddenServiceKeys(prefHidden)
            state.services.filterNot { it.key in hidden }
        }
    }
    val shownRows = remember(state.rows, prefMovies, prefShows) {
        state.rows.filter { r ->
            when (r.title) {
                "Popular movies" -> prefMovies
                "Popular shows" -> prefShows
                else -> true
            }
        }
    }
    val shownTopTen = if (prefTop) state.topTen else emptyList()
    val shownContinue = if (prefCw) continueWatching else emptyList()

    var focused by remember { mutableStateOf<NxsTitle?>(null) }
    var heroIndex by rememberSaveable { mutableIntStateOf(0) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    // Set once you've moved down into the rows (kept when you come back from a title).
    var enteredRows by rememberSaveable { mutableStateOf(false) }
    val playFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    var startFocusDone by rememberSaveable { mutableStateOf(false) }
    // The trailer plays only while you're on the hero or on a title card, like other streaming
    // apps: moving to the services row, Continue Watching or the tabs stops it.
    var heroFocused by remember { mutableStateOf(false) }
    var rowsFocused by remember { mutableStateOf(false) }
    val hero = (if (prefFollow) focused else null) ?: state.hero.getOrNull(heroIndex)
    val trailerActive = heroFocused || (rowsFocused && focused != null)

    val topTenKeys = remember(state.topTen) { state.topTen.map { it.key }.toSet() }
    // Coming back to Home puts the cursor back on the card you left from.
    val focusMemory = com.nuvio.tv.nxs.design.rememberNxsFocusMemory()
    com.nuvio.tv.nxs.design.NxsRestoreFocus(focusMemory)
    androidx.compose.runtime.CompositionLocalProvider(
        LocalTitleArt provides { t -> viewModel.artFor(t) },
        LocalServiceWordmark provides { svc -> viewModel.wordmarkFor(svc) },
        com.nuvio.tv.nxs.design.LocalNxsFocusMemory provides focusMemory
    ) {
    Box(
        Modifier
            .fillMaxSize()
            .background(NxsColors.Canvas)
    ) {
        // A trailer starts after resting on a title for a moment (muted, like the reference).
        val trailer by androidx.compose.runtime.produceState<com.nuvio.tv.data.trailer.TrailerPlaybackSource?>(
            null, hero?.key, prefTrailers, prefTrailerStart, trailerActive
        ) {
            value = null
            val title = hero ?: return@produceState
            if (!trailerActive) return@produceState
            // A short rest on the title first, so moving along a row doesn't start (and stop)
            // a trailer for every card passed. How long is set in Settings.
            val wait = com.nuvio.tv.nxs.settings.NxsPrefs.trailerStartValue().delayMs
            if (viewModel.cachedTrailer(title) != null) {
                delay(wait * 2 / 3)
            } else {
                // Start finding the trailer almost at once (after a quarter second, so flicking
                // past cards doesn't look each one up), and play it once the wait is over: the
                // lookup and the wait overlap instead of one after the other.
                delay(250)
                if (prefTrailers) viewModel.prefetchTrailer(title)
                delay((wait - 250).coerceAtLeast(0))
            }
            viewModel.prefetchIds(title)
            if (!prefTrailers) return@produceState
            value = viewModel.trailerFor(title)
        }
        // Rows are filled in as they arrive. A list keeps the row you're looking at in place
        // when rows appear above it, which made Home open scrolled down; until you move into
        // the rows yourself it stays at the top.
        val rowCount = (if (shownContinue.isNotEmpty()) 1 else 0) +
            (if (shownServices.isNotEmpty()) 1 else 0) + (if (shownTopTen.isNotEmpty()) 1 else 0) + shownRows.size
        LaunchedEffect(rowCount) {
            if (!enteredRows) runCatching { listState.scrollToItem(0) }
        }
        // Start on the hero's Play button, like Netflix.
        LaunchedEffect(hero != null) {
            if (hero != null && !startFocusDone) {
                if (!prefStartOnPlay) { startFocusDone = true; return@LaunchedEffect }
                delay(150)
                if (runCatching { playFocus.requestFocus() }.getOrDefault(false)) startFocusDone = true
            }
        }
        val logo by androidx.compose.runtime.produceState<String?>(null, hero?.key) {
            value = null
            hero?.let { value = viewModel.logoFor(it) }
        }
        HeroBackdrop(hero, trailer, sound = prefSound)
        Column(Modifier.fillMaxSize()) {
            HeroInfo(
                hero = hero,
                logo = logo,
                previewPlaying = trailer != null,
                previewSound = prefSound,
                rank = hero?.let { h -> state.topTen.indexOfFirst { it.key == h.key }.takeIf { it >= 0 }?.plus(1) },
                service = hero?.let { state.badges[it.key] },
                hasKey = state.hasKey,
                loading = state.loading,
                error = state.error,
                onRetry = { viewModel.refresh() },
                pages = if (focused == null) state.hero.size else 0,
                page = heroIndex,
                onPlay = { hero?.let(playTitle) },
                onInfo = { hero?.let(openTitle) },
                playFocus = playFocus,
                onAddKey = { askKey = true },
                onPrev = { if (state.hero.isNotEmpty()) heroIndex = (heroIndex - 1 + state.hero.size) % state.hero.size },
                onNext = { if (state.hero.isNotEmpty()) heroIndex = (heroIndex + 1) % state.hero.size },
                onButtonsFocus = { has ->
                    heroFocused = has
                    // Back on the hero: it shows today's picks again, not the last card.
                    if (has) focused = null
                }
            )
            Box(Modifier.fillMaxWidth().weight(1f)) {
            NxsRowsScrolling {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .onFocusChanged {
                        rowsFocused = it.hasFocus
                        if (it.hasFocus && startFocusDone) enteredRows = true
                    },
                contentPadding = PaddingValues(top = NxsSpace.xs, bottom = NxsSpace.xxl),
                verticalArrangement = Arrangement.spacedBy(NxsSpace.lg)
            ) {
                if (shownContinue.isNotEmpty()) {
                    item(key = "cw") {
                        RowSection("Continue Watching") {
                            items(shownContinue, key = { it.rowKey() }) { item ->
                                ContinueCard(item, onClick = { onContinueWatching(item) }, onFocus = { focused = null }, modifier = Modifier.nxsRemembered("cw:${item.rowKey()}"))
                            }
                        }
                    }
                }
                if (shownServices.isNotEmpty()) {
                    item(key = "services") {
                        RowSection("Streaming services") {
                            items(shownServices, key = { it.key }) { service ->
                                ServiceTile(service, onClick = { onOpenService(service.key) }, onFocus = { focused = null }, modifier = Modifier.nxsRemembered("svc:${service.key}"))
                            }
                        }
                    }
                }
                if (shownTopTen.isNotEmpty()) {
                    item(key = "top10") {
                        RowSection(if (com.nuvio.tv.nxs.settings.NxsPrefs.region.value.ifBlank { "US" } == "US") "Top 10 shows in the US today" else "Top 10 shows today") {
                            itemsIndexed(shownTopTen, key = { _, t -> t.key }) { index, title ->
                                Row(verticalAlignment = Alignment.Bottom) {
                                    NxsText(
                                        "${index + 1}",
                                        NxsType.hero.copy(fontSize = 84.sp, lineHeight = 84.sp, fontWeight = FontWeight.Black),
                                        color = Color(0xFF4A4E57),
                                        maxLines = 1
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    NxsTitleCard(title, state.badges[title.key], { openTitle(title) }, { focused = title }, modifier = Modifier.nxsRemembered("top:${title.key}"))
                                }
                            }
                        }
                    }
                }
                shownRows.forEach { row ->
                    item(key = "row:${row.title}") {
                        TitleRow(row, state.badges, openTitle, topTenKeys) { focused = it }
                    }
                }
                item(key = "credit") {
                    NxsHintBar(
                        "Movie and show data from TMDB · streaming availability by JustWatch",
                        Modifier.padding(start = PageStart)
                    )
                }
            }
            }
            }
        }
    }
    }
}

@Composable
private fun HeroBackdrop(hero: NxsTitle?, trailer: com.nuvio.tv.data.trailer.TrailerPlaybackSource?, sound: Boolean) {
    var trailerShowing by remember(trailer) { mutableStateOf(false) }
    Box(
        Modifier
            .fillMaxWidth()
            .height(400.dp)
    ) {
        Crossfade(targetState = hero?.heroUrl, animationSpec = tween(400), label = "hero") { url ->
            if (url != null) {
                AsyncImage(
                    model = url,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopEnd,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        if (trailer != null) {
            com.nuvio.tv.ui.components.TrailerPlayer(
                trailerUrl = trailer.videoUrl,
                trailerAudioUrl = trailer.audioUrl,
                isPlaying = true,
                muted = !sound,
                cropToFill = true,
                onEnded = { trailerShowing = false },
                onError = { trailerShowing = false },
                onFirstFrameRendered = { trailerShowing = true },
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0f to NxsColors.Canvas,
                        0.28f to NxsColors.Canvas.copy(alpha = 0.92f),
                        0.5f to NxsColors.Canvas.copy(alpha = 0.55f),
                        0.75f to Color.Transparent
                    )
                )
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to NxsColors.Canvas))
        )
    }
}

@Composable
private fun HeroInfo(
    hero: NxsTitle?,
    logo: String?,
    previewPlaying: Boolean,
    previewSound: Boolean = false,
    rank: Int?,
    service: NxsService?,
    hasKey: Boolean,
    loading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    pages: Int,
    page: Int,
    onPlay: () -> Unit,
    onInfo: () -> Unit,
    playFocus: androidx.compose.ui.focus.FocusRequester,
    onAddKey: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onButtonsFocus: (Boolean) -> Unit
) {
    var playFocused by remember { mutableStateOf(false) }
    var infoFocused by remember { mutableStateOf(false) }
    Column(
        Modifier
            .height(330.dp)
            .padding(start = PageStart, top = 92.dp)
            .widthIn(max = 560.dp),
        verticalArrangement = Arrangement.Top
    ) {
        if (!hasKey) {
            NxsText("WELCOME TO NXS", NxsType.eyebrow)
            Spacer(Modifier.height(6.dp))
            NxsText("Add your TMDB key", NxsType.hero, maxLines = 1)
            Spacer(Modifier.height(8.dp))
            NxsText(
                "Movies, shows and streaming-service catalogs need a free key from themoviedb.org. Continue Watching and Live TV work without it.",
                NxsType.body, color = NxsColors.TextSecondary, maxLines = 3
            )
            Spacer(Modifier.height(NxsSpace.md))
            NxsButton("Add key", onClick = onAddKey, style = NxsButtonStyle.Primary)
            return@Column
        }
        if (hero == null) {
            if (error != null) {
                NxsText("NOTHING TO SHOW", NxsType.eyebrow)
                Spacer(Modifier.height(6.dp))
                NxsText("Movies and shows didn't load", NxsType.hero.copy(fontSize = 34.sp, lineHeight = 38.sp), maxLines = 2)
                Spacer(Modifier.height(8.dp))
                NxsText(error, NxsType.body, color = NxsColors.TextSecondary, maxLines = 3)
                Spacer(Modifier.height(NxsSpace.md))
                NxsButton("Try again", onClick = onRetry, style = NxsButtonStyle.Primary)
            } else if (loading) {
                NxsText("Loading…", NxsType.body, color = NxsColors.TextSecondary)
            }
            return@Column
        }
        NxsText(
            service?.let { "ON ${it.name.uppercase()}" } ?: if (hero.isMovie) "MOVIE" else "SERIES",
            NxsType.eyebrow
        )
        Spacer(Modifier.height(8.dp))
        // The title's own logo artwork when TMDB has one, like Apple TV and Prime Video.
        if (logo != null) {
            AsyncImage(
                model = logo,
                contentDescription = hero.title,
                contentScale = ContentScale.Fit,
                alignment = Alignment.CenterStart,
                modifier = Modifier.height(78.dp).widthIn(max = 380.dp)
            )
        } else {
            NxsText(hero.title, NxsType.hero.copy(fontSize = 42.sp, lineHeight = 46.sp), maxLines = 1)
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (previewPlaying) {
                Box(
                    Modifier
                        .clip(NxsShapes.pill)
                        .background(Color(0x99000000))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) { NxsText(if (previewSound) "Preview" else "Preview · muted", NxsType.hint, color = NxsColors.TextPrimary) }
            }
            rank?.let {
                // Like Prime's "#1 in the US" (the Top 10 is US-based unless another country is chosen).
                val usa = com.nuvio.tv.nxs.settings.NxsPrefs.region.value.ifBlank { "US" } == "US"
                NxsText(if (usa) "#$it in the US today" else "#$it in TV today", NxsType.meta.copy(fontWeight = FontWeight.Bold), color = NxsColors.Green)
            }
            hero.rating?.let { NxsText("★ ${"%.1f".format(it)}", NxsType.meta, color = if (rank == null) NxsColors.Green else NxsColors.TextSecondary) }
            hero.year?.let { NxsText(it, NxsType.meta) }
            if (hero.genres.isNotEmpty()) NxsText(hero.genres.joinToString(" · "), NxsType.meta)
            NxsBadge(if (hero.isMovie) "MOVIE" else "SERIES")
        }
        Spacer(Modifier.height(10.dp))
        hero.overview?.let {
            NxsText(it, NxsType.body, color = NxsColors.TextSecondary, maxLines = 2)
        }
        Spacer(Modifier.height(NxsSpace.md))
        // Left on Play / Right on More info move through today's picks.
        Row(
            modifier = Modifier
                .onFocusChanged { onButtonsFocus(it.hasFocus) }
                .onPreviewKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown || pages < 2) return@onPreviewKeyEvent false
                    when {
                        e.key == Key.DirectionLeft && playFocused -> { onPrev(); true }
                        e.key == Key.DirectionRight && infoFocused -> { onNext(); true }
                        else -> false
                    }
                },
            horizontalArrangement = Arrangement.spacedBy(NxsSpace.xs)
        ) {
            NxsButton(
                "Play", onClick = onPlay, style = NxsButtonStyle.Primary, icon = Icons.Rounded.PlayArrow,
                modifier = Modifier
                    .focusRequester(playFocus)
                    .nxsRemembered("hero:play")
                    .onFocusChanged { playFocused = it.isFocused }
            )
            NxsButton(
                "More info", onClick = onInfo, icon = Icons.Outlined.Info,
                modifier = Modifier
                    .nxsRemembered("hero:info")
                    .onFocusChanged { infoFocused = it.isFocused }
            )
        }
        if (pages > 1) {
            Spacer(Modifier.height(NxsSpace.md))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(pages) { i ->
                    Box(
                        Modifier
                            .size(width = if (i == page) 16.dp else 6.dp, height = 3.dp)
                            .clip(NxsShapes.pill)
                            .background(if (i == page) NxsColors.TextPrimary else NxsColors.TextTertiary)
                    )
                }
                if (playFocused || infoFocused) {
                    Spacer(Modifier.width(NxsSpace.xs))
                    NxsText("◀ ▶  more picks", NxsType.hint)
                }
            }
        }
    }
}

/** A titled row whose cards scroll sideways without being cut off by the side menu. */
@Composable
private fun RowSection(
    title: String,
    note: String? = null,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(NxsSpace.sm)) {
        NxsSectionHeader(title, Modifier.padding(start = PageStart), note = note)
        // Sideways scrolling in a row keeps the normal behaviour (see NxsRowsScrolling).
        val default = LocalDefaultBringIntoView.current
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides (default ?: androidx.compose.foundation.gestures.LocalBringIntoViewSpec.current)
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = PageStart, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                content = content
            )
        }
    }
}

@Composable
internal fun TitleRow(
    row: NxsRow,
    badges: Map<String, NxsService>,
    onOpenTitle: (NxsTitle) -> Unit,
    topTenKeys: Set<String> = emptySet(),
    onFocusTitle: (NxsTitle) -> Unit
) {
    RowSection(row.title, row.note) {
        itemsIndexed(row.items, key = { _, t -> t.key }) { index, title ->
            val card = @Composable {
                NxsTitleCard(
                    title, badges[title.key], { onOpenTitle(title) }, { onFocusTitle(title) },
                    tag = if (row.ranked) null else cardTag(title, topTenKeys),
                    modifier = Modifier.nxsRemembered("row:${row.title}:${title.key}")
                )
            }
            if (row.ranked) {
                // A Top 10: big numbers beside the cards, as on Home.
                Row(verticalAlignment = Alignment.Bottom) {
                    NxsText(
                        "${index + 1}",
                        NxsType.hero.copy(fontSize = 84.sp, lineHeight = 84.sp, fontWeight = FontWeight.Black),
                        color = Color(0xFF4A4E57),
                        maxLines = 1
                    )
                    Spacer(Modifier.width(4.dp))
                    card()
                }
            } else {
                card()
            }
        }
    }
}

/** Loads a title's artwork for its card (provided by the page). */
/** Loads a streaming service's logo for its tile (provided by Home). */
internal val LocalServiceWordmark = androidx.compose.runtime.staticCompositionLocalOf<(suspend (NxsService) -> String?)?> { null }

internal val LocalTitleArt = androidx.compose.runtime.staticCompositionLocalOf<(suspend (NxsTitle) -> com.nuvio.tv.nxs.catalog.NxsTitleArt?)?> { null }

/** Prime-style tag in a card's corner. */
internal fun cardTag(title: NxsTitle, topTenKeys: Set<String>): String? = when {
    title.key in topTenKeys -> "TOP 10"
    title.isNew -> if (title.isMovie) "NEW MOVIE" else "NEW"
    else -> null
}

/**
 * A landscape title card like Prime Video's and Netflix's: the title's artwork with its name
 * written on it when TMDB has that, a small tag (TOP 10, NEW) and the service it streams on.
 */
@Composable
internal fun NxsTitleCard(
    title: NxsTitle,
    service: NxsService?,
    onClick: () -> Unit,
    onFocused: () -> Unit,
    width: Dp = CardWidth,
    height: Dp = CardHeight,
    tag: String? = null,
    modifier: Modifier = Modifier
) {
    val loadArt = LocalTitleArt.current
    val art by androidx.compose.runtime.produceState<com.nuvio.tv.nxs.catalog.NxsTitleArt?>(null, title.key) {
        value = loadArt?.invoke(title)
    }
    val showBadge by com.nuvio.tv.nxs.settings.NxsPrefs.serviceBadges.flow.collectAsStateWithLifecycle()
    val showTag by com.nuvio.tv.nxs.settings.NxsPrefs.cardTags.flow.collectAsStateWithLifecycle()
    val useTitledArt by com.nuvio.tv.nxs.settings.NxsPrefs.titledArtwork.flow.collectAsStateWithLifecycle()
    val badgeService = service.takeIf { showBadge }
    val shownTag = tag.takeIf { showTag }
    // Every card gets a finished title treatment: key art with the title on it when TMDB has
    // that; otherwise the picture with the title's logo over a soft shade (like Netflix); the
    // name in text only when there's no logo either.
    val titled = art?.titledBackdropUrl?.takeIf { useTitledArt }
    val picture = titled ?: title.backdropUrl ?: title.heroUrl
    val logo = if (titled == null) art?.logoUrl else null
    var logoFailed by remember(logo) { mutableStateOf(false) }
    NxsCard(
        onClick = onClick,
        modifier = modifier,
        width = width,
        height = height,
        onFocus = { if (it) onFocused() },
        background = {
            if (picture != null) {
                AsyncImage(
                    model = picture,
                    contentDescription = title.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Brush.linearGradient(listOf(NxsColors.Surface2, NxsColors.Surface1)))
                )
            }
            if (titled == null) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.35f to Color.Transparent, 1f to Color(0xD9000000)
                            )
                        )
                )
            }
        }
    ) {
        if (titled == null) {
            if (logo != null && !logoFailed) {
                AsyncImage(
                    model = logo,
                    contentDescription = title.title,
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.BottomStart,
                    onError = { logoFailed = true },
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 10.dp, end = 40.dp, bottom = 9.dp)
                        .height(34.dp)
                        .fillMaxWidth(0.72f)
                )
            } else {
                NxsText(
                    title.title,
                    NxsType.cardTitle.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 10.dp, end = 34.dp, bottom = 8.dp),
                    maxLines = 2
                )
            }
        }
        if (shownTag != null) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .clip(NxsShapes.badge)
                    .background(Color(0xF2FFFFFF))
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            ) { NxsText(shownTag, NxsType.badge, color = NxsColors.TextOnLight, maxLines = 1) }
        }
        if (badgeService?.logoUrl != null) {
            AsyncImage(
                model = badgeService.logoUrl,
                contentDescription = badgeService.name,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(7.dp)
                    .size(20.dp)
                    .clip(NxsShapes.badge)
            )
        }
    }
}

/** How a service's tile looks when its app isn't installed: its name set in its colours. */
internal data class TileStyle(
    val top: Color,
    val bottom: Color,
    val text: String,
    val textColor: Color,
    val size: Int,
    val weight: FontWeight = FontWeight.Black,
    val spacing: Float = 0f
)

internal fun tileStyle(service: NxsService): TileStyle = when (service.key) {
    "netflix" -> TileStyle(Color(0xFF1C1C1C), Color(0xFF050505), "NETFLIX", Color(0xFFE50914), 25, spacing = 0.5f)
    "hulu" -> TileStyle(Color(0xFF16181D), Color(0xFF07080A), "hulu", Color(0xFF1CE783), 36)
    "appletv" -> TileStyle(Color(0xFF3A3A3F), Color(0xFF151517), "Apple TV", Color.White, 24, FontWeight.Bold)
    "prime" -> TileStyle(Color(0xFF1A98FF), Color(0xFF0F6FD6), "prime video", Color.White, 23, FontWeight.ExtraBold)
    "disney" -> TileStyle(Color(0xFF1F3F96), Color(0xFF0A1A4A), "Disney+", Color.White, 27, FontWeight.ExtraBold)
    "max" -> TileStyle(Color(0xFF1F45FF), Color(0xFF0019A8), "max", Color.White, 36)
    "paramount" -> TileStyle(Color(0xFF1C6BFF), Color(0xFF0039B5), "Paramount+", Color.White, 21, FontWeight.ExtraBold)
    "peacock" -> TileStyle(Color(0xFF1C1C1C), Color(0xFF050505), "peacock", Color.White, 27, FontWeight.ExtraBold)
    else -> TileStyle(Color(service.tileColor), Color(service.tileColor), service.name, Color.White, 22)
}

@Composable
private fun ServiceTile(service: NxsService, onClick: () -> Unit, onFocus: () -> Unit, modifier: Modifier = Modifier) {
    // When the service's own app is installed, its tile is that app's TV banner (the same picture
    // as on the Google TV home screen). Otherwise its name, in its colours, fills the tile.
    val context = LocalContext.current
    val useBanners by com.nuvio.tv.nxs.settings.NxsPrefs.useInstalledBanners.flow.collectAsStateWithLifecycle()
    val banner = remember(service.key, useBanners) { if (useBanners) installedAppBanner(context, service.key) else null }
    val style = remember(service.key) { tileStyle(service) }
    // Not installed: the service's real logo (from TMDB) on its colours, like its TV banner.
    // Its name in text shows only until the logo arrives, or if it can't be loaded.
    val loadWordmark = LocalServiceWordmark.current
    val wordmark by androidx.compose.runtime.produceState<String?>(null, service.key, banner == null) {
        if (banner == null) value = loadWordmark?.invoke(service)
    }
    var wordmarkShown by remember(wordmark) { mutableStateOf(false) }
    NxsCard(
        onClick = onClick,
        modifier = modifier,
        width = 176.dp,
        height = 99.dp,
        onFocus = { if (it) onFocus() },
        background = {
            if (banner != null) {
                androidx.compose.foundation.Image(
                    bitmap = banner,
                    contentDescription = service.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(listOf(style.top, style.bottom)))
                )
            }
        }
    ) {
        if (banner == null && wordmark != null) {
            AsyncImage(
                model = wordmark,
                contentDescription = service.name,
                contentScale = ContentScale.Fit,
                // Colourful logos (Netflix red, Hulu green) as they are; the rest in white on
                // their brand colour, like their own TV banners.
                colorFilter = if (service.wordmarkWhite) {
                    androidx.compose.ui.graphics.ColorFilter.tint(Color.White)
                } else null,
                onSuccess = { wordmarkShown = true },
                onError = { wordmarkShown = false },
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth(0.68f)
                    .height(44.dp)
            )
        }
        if (banner == null && !wordmarkShown) {
            NxsText(
                style.text,
                NxsType.sectionTitle.copy(
                    fontSize = style.size.sp,
                    lineHeight = (style.size + 4).sp,
                    fontWeight = style.weight,
                    letterSpacing = style.spacing.sp
                ),
                color = style.textColor,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 12.dp),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ContinueCard(item: ContinueWatchingItem, onClick: () -> Unit, onFocus: () -> Unit, modifier: Modifier = Modifier) {
    val (name, subtitle, image, fraction) = when (item) {
        is ContinueWatchingItem.InProgress -> {
            val p = item.progress
            val frac = p.progressPercent?.div(100f)
                ?: if (p.duration > 0) p.position.toFloat() / p.duration else 0f
            val left = if (p.duration > 0) ((p.duration - p.position) / 60000L).coerceAtLeast(1) else null
            val leftText = left?.let { if (it >= 60) "${it / 60}h ${it % 60}m left" else "${it}m left" }
            val ep = if (p.season != null && p.episode != null) "S${p.season}:E${p.episode}" else null
            Quad(p.name, listOfNotNull(ep, leftText).joinToString(" · "), p.backdrop ?: p.poster, frac)
        }
        is ContinueWatchingItem.NextUp -> {
            val i = item.info
            Quad(i.name, "S${i.season}:E${i.episode} · Next up", i.thumbnail ?: i.backdrop ?: i.poster, 0f)
        }
    }
    Box(Modifier) {
        NxsContinueCard(
            title = name,
            subtitle = subtitle,
            progress = fraction,
            onClick = onClick,
            modifier = modifier.onFocusChanged { if (it.isFocused) onFocus() },
            art = if (image != null) {
                { AsyncImage(model = image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
            } else null
        )
    }
}

private data class Quad(val name: String, val subtitle: String, val image: String?, val fraction: Float)

private fun ContinueWatchingItem.rowKey(): String = when (this) {
    is ContinueWatchingItem.InProgress -> "p:${progress.contentId}:${progress.videoId}"
    is ContinueWatchingItem.NextUp -> "n:${info.contentId}:${info.videoId}"
}

/** The streaming services' Android TV apps, by NxS service key. */
private val SERVICE_PACKAGES = mapOf(
    "netflix" to listOf("com.netflix.ninja"),
    "hulu" to listOf("com.hulu.livingroomplus"),
    "appletv" to listOf("com.apple.atve.androidtv.appletv"),
    "prime" to listOf("com.amazon.amazonvideo.livingroom"),
    "disney" to listOf("com.disney.disneyplus"),
    "max" to listOf("com.wbd.stream", "com.hbo.hbonow"),
    "paramount" to listOf("com.cbs.ott"),
    "peacock" to listOf("com.peacocktv.peacockandroid")
)

/** The installed app's TV banner for a service, or null if its app isn't on this TV. */
private fun installedAppBanner(
    context: android.content.Context,
    serviceKey: String
): androidx.compose.ui.graphics.ImageBitmap? {
    val pm = context.packageManager
    SERVICE_PACKAGES[serviceKey].orEmpty().forEach { pkg ->
        val drawable = runCatching {
            pm.getApplicationBanner(pm.getApplicationInfo(pkg, 0))
        }.getOrNull() ?: return@forEach
        return runCatching {
            val w = 320
            val h = 180
            val bitmap = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bitmap)
            drawable.setBounds(0, 0, w, h)
            drawable.draw(canvas)
            bitmap.asImageBitmap()
        }.getOrNull()
    }
    return null
}

internal val LocalDefaultBringIntoView =
    androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.foundation.gestures.BringIntoViewSpec?> { null }

/**
 * Scrolling down a page of rows: when a card is selected, the page scrolls so the card's row
 * title stays in view above it (it was being cut in half at the top), with a little room below.
 */
@Composable
internal fun NxsRowsScrolling(content: @Composable () -> Unit) {
    val default = androidx.compose.foundation.gestures.LocalBringIntoViewSpec.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val topRoom = with(density) { 52.dp.toPx() }
    val bottomRoom = with(density) { 20.dp.toPx() }
    val spec = remember(default, topRoom, bottomRoom) {
        @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
        object : androidx.compose.foundation.gestures.BringIntoViewSpec {
            override val scrollAnimationSpec = default.scrollAnimationSpec
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = when {
                offset < topRoom -> offset - topRoom
                offset + size > containerSize - bottomRoom -> offset + size - (containerSize - bottomRoom)
                else -> 0f
            }
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides spec,
        LocalDefaultBringIntoView provides default
    ) { content() }
}
