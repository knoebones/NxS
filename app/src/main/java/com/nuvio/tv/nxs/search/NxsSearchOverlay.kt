package com.nuvio.tv.nxs.search

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import coil3.compose.AsyncImage
import com.nuvio.tv.nxs.catalog.NxsCatalogRepository
import com.nuvio.tv.nxs.catalog.NxsTitle
import com.nuvio.tv.nxs.design.NxsColors
import com.nuvio.tv.nxs.design.NxsPill
import com.nuvio.tv.nxs.design.NxsText
import com.nuvio.tv.nxs.design.NxsType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class NxsSearchFilter(val label: String) { ALL("All"), MOVIES("Movies"), SHOWS("Shows") }

data class NxsSearchState(
    val query: String = "",
    val loading: Boolean = false,
    val results: List<NxsTitle> = emptyList(),
    val popular: List<NxsTitle> = emptyList()
)

@HiltViewModel
class NxsSearchViewModel @Inject constructor(
    private val catalog: NxsCatalogRepository
) : ViewModel() {
    private val _state = MutableStateFlow(NxsSearchState())
    val state: StateFlow<NxsSearchState> = _state.asStateFlow()
    private var job: Job? = null

    init {
        viewModelScope.launch {
            val popular = runCatching { catalog.popularNow() }.getOrDefault(emptyList())
            _state.update { it.copy(popular = popular) }
        }
    }

    fun setQuery(q: String) {
        _state.update { it.copy(query = q) }
        job?.cancel()
        if (q.trim().length < 2) {
            _state.update { it.copy(results = emptyList(), loading = false) }
            return
        }
        job = viewModelScope.launch {
            // Search as you type, once you pause for a moment.
            delay(350)
            _state.update { it.copy(loading = true) }
            val found = runCatching { catalog.search(q) }.getOrDefault(emptyList())
            _state.update { it.copy(results = found, loading = false) }
        }
    }
}

/**
 * NxS Search: a panel that slides in from the left over whatever page you're on (Home stays
 * dimmed behind it). Results show as you type; Back closes it and you're where you were.
 * "Full search" opens the full Search page (add-on catalogs, Live TV, people).
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun NxsSearchOverlay(
    visible: Boolean,
    onClose: () -> Unit,
    onOpenTitle: (NxsTitle) -> Unit,
    onOpenFullSearch: () -> Unit
) {
    // Opening a title closes the panel at once (no slide-out), so the details page gets the
    // cursor straight away and isn't left waiting behind a panel that's still on its way out.
    var instant by remember { mutableStateOf(false) }
    LaunchedEffect(visible) { if (visible) instant = false }
    val exitPanel = if (instant) androidx.compose.animation.ExitTransition.None else slideOutHorizontally { -it } + fadeOut()
    AnimatedVisibility(visible = visible, enter = fadeIn(), exit = if (instant) androidx.compose.animation.ExitTransition.None else fadeOut()) {
        Box(Modifier.fillMaxSize().background(Color(0x8C000000)))
    }
    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally { -it } + fadeIn(),
        exit = exitPanel
    ) {
        SearchPanel(
            open = visible,
            onClose = onClose,
            onOpenTitle = { title -> instant = true; onOpenTitle(title) },
            onOpenFullSearch = { instant = true; onOpenFullSearch() }
        )
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun SearchPanel(
    open: Boolean,
    onClose: () -> Unit,
    onOpenTitle: (NxsTitle) -> Unit,
    onOpenFullSearch: () -> Unit
) {
    val vm: NxsSearchViewModel = hiltViewModel(key = "nxs_search_overlay")
    val state by vm.state.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf(NxsSearchFilter.ALL) }
    val fieldFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var fieldFocused by remember { mutableStateOf(false) }

    BackHandler(enabled = open) { onClose() }
    LaunchedEffect(Unit) {
        // Into the search bar as soon as the panel is on screen (tried again in case the first
        // frame isn't laid out yet), so nothing behind it gets the cursor.
        repeat(5) {
            runCatching { fieldFocus.requestFocus() }
            delay(40)
            if (fieldFocused) return@LaunchedEffect
        }
    }

    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { vm.setQuery(it) }
        }
    }

    val shown = when {
        state.query.trim().length >= 2 -> state.results
        else -> state.popular
    }.filter {
        when (filter) {
            NxsSearchFilter.ALL -> true
            NxsSearchFilter.MOVIES -> it.isMovie
            NxsSearchFilter.SHOWS -> !it.isMovie
        }
    }

    // A new search (or filter) starts at the top of its results, and moving down from the
    // search bar or the pills always lands on the first result, never where you were last time.
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val firstResult = remember { FocusRequester() }
    val shownKeys = shown.map { it.key }
    LaunchedEffect(state.query, filter, shownKeys) {
        runCatching { listState.scrollToItem(0) }
    }
    val downToFirst: androidx.compose.ui.focus.FocusProperties.() -> Unit = {
        if (shownKeys.isNotEmpty()) down = firstResult
    }

    Column(
        modifier = Modifier
            // While Search is open the cursor can't leave the panel, so the page behind it
            // never moves. (Once it's closing, the trap lets go so the next page gets the cursor.)
            .focusProperties { onExit = { if (open) cancelFocusChange() } }
            .focusGroup()
            .fillMaxHeight()
            .width(480.dp)
            .background(Color(0xF00E0F13))
            .border(1.dp, Color(0x1AFFFFFF))
            .padding(start = 32.dp, end = 24.dp, top = 32.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // The search bar, with the voice button.
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF1A1D26))
                    .border(2.dp, if (fieldFocused) Color.White else Color(0x22FFFFFF), RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (state.query.isEmpty()) {
                        NxsText("Movies and shows", NxsType.body, color = NxsColors.TextSecondary, maxLines = 1)
                    }
                    BasicTextField(
                        value = state.query,
                        onValueChange = { vm.setQuery(it) },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Medium),
                        cursorBrush = SolidColor(Color.White),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(fieldFocus)
                            .focusProperties { up = FocusRequester.Cancel; left = FocusRequester.Cancel }
                            .onFocusChanged { fieldFocused = it.isFocused }
                    )
                }
            }
            Surface(
                onClick = {
                    runCatching {
                        voice.launch(
                            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                .putExtra(RecognizerIntent.EXTRA_PROMPT, "Say a movie or show")
                        )
                    }
                },
                modifier = Modifier
                    .size(52.dp)
                    .focusProperties { up = FocusRequester.Cancel; right = FocusRequester.Cancel },
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(50)),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = Color(0x29FFFFFF),
                    focusedContainerColor = Color.White,
                    contentColor = Color.White,
                    focusedContentColor = Color(0xFF0B0C0E)
                ),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f)
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Mic, contentDescription = "Search by voice", modifier = Modifier.size(22.dp))
                }
            }
        }

        // What to search in.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NxsSearchFilter.entries.forEach { f ->
                NxsPill(
                    f.label, selected = filter == f, onClick = { filter = f },
                    // The cursor stays in the panel.
                    modifier = Modifier.focusProperties {
                        if (f == NxsSearchFilter.entries.first()) left = FocusRequester.Cancel
                        if (f == NxsSearchFilter.entries.last()) right = FocusRequester.Cancel
                        downToFirst()
                    }
                )
            }
        }

        NxsText(
            when {
                state.query.trim().length < 2 -> "POPULAR RIGHT NOW"
                state.loading && state.results.isEmpty() -> "SEARCHING…"
                shown.isEmpty() -> "NOTHING FOUND"
                else -> "TOP RESULTS"
            },
            NxsType.badge.copy(fontSize = 13.sp, letterSpacing = 1.2.sp),
            color = NxsColors.TextSecondary
        )

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            itemsIndexed(shown, key = { _, t -> t.key }) { index, title ->
                ResultRow(
                    title,
                    onClick = { onOpenTitle(title) },
                    modifier = if (index == 0) Modifier.focusRequester(firstResult) else Modifier
                )
            }
        }

        // The full Search page: add-on catalogs, Live TV channels and people.
        Surface(
            onClick = onOpenFullSearch,
            modifier = Modifier.fillMaxWidth().focusProperties {
                down = FocusRequester.Cancel
                left = FocusRequester.Cancel
                right = FocusRequester.Cancel
            },
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = Color(0x14FFFFFF),
                focusedContainerColor = Color.White,
                contentColor = Color.White,
                focusedContentColor = Color(0xFF0B0C0E)
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f)
        ) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                androidx.tv.material3.Text(
                    "Full search: add-ons, Live TV and people",
                    style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                )
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun ResultRow(title: NxsTitle, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .focusProperties {
                right = FocusRequester.Cancel
                left = FocusRequester.Cancel
            },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            focusedContainerColor = Color(0xFF2E3035),
            contentColor = Color.White,
            focusedContentColor = Color.White
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = androidx.tv.material3.Border(
                border = androidx.compose.foundation.BorderStroke(2.dp, Color.White),
                shape = RoundedCornerShape(12.dp)
            )
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f)
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                Modifier
                    .size(width = 128.dp, height = 72.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(NxsColors.Surface2)
            ) {
                val pic = title.backdropUrl ?: title.heroUrl
                if (pic != null) {
                    AsyncImage(model = pic, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                NxsText(title.title, NxsType.cardTitle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold), maxLines = 2)
                NxsText(
                    listOfNotNull(if (title.isMovie) "Movie" else "Show", title.year, title.genres.firstOrNull()).joinToString(" · "),
                    NxsType.meta.copy(fontSize = 13.sp),
                    color = NxsColors.TextSecondary,
                    maxLines = 1
                )
            }
        }
    }
}

/** The magnifier at the start of the tabs (like Prime Video's): opens Search over the page. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun NxsSearchTab(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.size(width = 44.dp, height = 40.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(50)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            focusedContainerColor = Color(0xFF2E3035),
            contentColor = Color.White,
            focusedContentColor = Color.White
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = androidx.tv.material3.Border(
                border = androidx.compose.foundation.BorderStroke(2.dp, Color.White),
                shape = RoundedCornerShape(50)
            )
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f)
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Search, contentDescription = "Search", modifier = Modifier.size(22.dp))
        }
    }
}
