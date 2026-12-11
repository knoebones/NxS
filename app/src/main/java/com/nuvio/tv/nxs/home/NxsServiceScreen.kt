package com.nuvio.tv.nxs.home

import androidx.compose.ui.focus.onFocusChanged
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import com.nuvio.tv.nxs.catalog.NxsCatalogRepository
import com.nuvio.tv.nxs.catalog.NxsRow
import com.nuvio.tv.nxs.catalog.NxsService
import com.nuvio.tv.nxs.catalog.NxsTitle
import com.nuvio.tv.nxs.design.NxsColors
import com.nuvio.tv.nxs.design.NxsHintBar
import com.nuvio.tv.nxs.design.NxsPill
import com.nuvio.tv.nxs.design.NxsShapes
import com.nuvio.tv.nxs.design.NxsSpace
import com.nuvio.tv.nxs.design.NxsText
import com.nuvio.tv.nxs.design.NxsType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class NxsServiceState(
    val loading: Boolean = true,
    val service: NxsService? = null,
    val rows: List<NxsRow> = emptyList(),
    val badges: Map<String, NxsService> = emptyMap()
)

@HiltViewModel
class NxsServiceViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val catalog: NxsCatalogRepository
) : ViewModel() {
    private val serviceKey: String = savedStateHandle.get<String>("serviceKey").orEmpty()

    suspend fun artFor(title: NxsTitle) = catalog.titleArt(title)
    suspend fun wordmarkFor(service: com.nuvio.tv.nxs.catalog.NxsService) = catalog.wordmarkFor(service)
    private val _state = MutableStateFlow(NxsServiceState())
    val state: StateFlow<NxsServiceState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val service = catalog.service(serviceKey)
            if (service == null) {
                _state.value = NxsServiceState(loading = false)
                return@launch
            }
            _state.update { it.copy(service = service) }
            val rows = catalog.servicePage(service)
            // Everything on this page streams on this service, so every card gets its badge.
            val badges = rows.flatMap { it.items }.associate { it.key to service }
            _state.value = NxsServiceState(loading = false, service = service, rows = rows, badges = badges)
        }
    }
}

private enum class ServiceFilter(val label: String) { ALL("All"), SHOWS("Shows"), MOVIES("Movies") }

/** A streaming service's own catalog page: Popular, Originals, Top, New, then genre rows. */
@Composable
fun NxsServiceScreen(
    onOpenTitle: (NxsTitle) -> Unit,
    onBack: () -> Unit,
    viewModel: NxsServiceViewModel = hiltViewModel()
) {
    BackHandler(onBack = onBack)
    val state by viewModel.state.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf(ServiceFilter.ALL) }
    val service = state.service
    val rows = state.rows.map { row ->
        row.copy(items = row.items.filter {
            when (filter) {
                ServiceFilter.ALL -> true
                ServiceFilter.SHOWS -> !it.isMovie
                ServiceFilter.MOVIES -> it.isMovie
            }
        })
    }.filter { it.items.isNotEmpty() }

    // The service's real logo for the header (as on its Home tile).
    val wordmark by androidx.compose.runtime.produceState<String?>(null, service?.key) {
        value = service?.let { viewModel.wordmarkFor(it) }
    }
    var wordmarkShown by remember(wordmark) { mutableStateOf(false) }
    // Coming back here puts the cursor back on the card you left from.
    val focusMemory = com.nuvio.tv.nxs.design.rememberNxsFocusMemory()
    com.nuvio.tv.nxs.design.NxsRestoreFocus(focusMemory)
    androidx.compose.runtime.CompositionLocalProvider(
        LocalTitleArt provides { t -> viewModel.artFor(t) },
        com.nuvio.tv.nxs.design.LocalNxsFocusMemory provides focusMemory
    ) {
    // Moving back up to the first row scrolls all the way to the top, so the service's logo and
    // the All / Shows / Movies pills are never left cut off above it.
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    NxsRowsScrolling {
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(NxsColors.Canvas),
        contentPadding = PaddingValues(top = NxsSpace.contentTop, bottom = NxsSpace.xxl),
        verticalArrangement = Arrangement.spacedBy(NxsSpace.lg)
    ) {
        item(key = "header") {
            Column(Modifier.padding(horizontal = 40.dp), verticalArrangement = Arrangement.spacedBy(NxsSpace.md)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        // The service's own wordmark, like opening its app.
                        if (service != null && wordmark != null) {
                            AsyncImage(
                                model = wordmark,
                                onSuccess = { wordmarkShown = true },
                                contentDescription = service.name,
                                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                                alignment = Alignment.CenterStart,
                                colorFilter = if (service.wordmarkWhite) {
                                    androidx.compose.ui.graphics.ColorFilter.tint(androidx.compose.ui.graphics.Color.White)
                                } else null,
                                modifier = Modifier.height(52.dp).width(260.dp)
                            )
                            Spacer(Modifier.height(6.dp))
                        }
                        if (service != null && !wordmarkShown) {
                            // The service's name set in its own colours, as on its Home tile.
                            val brand = tileStyle(service)
                            NxsText(
                                brand.text,
                                NxsType.screenTitle.copy(
                                    fontSize = (brand.size * 1.6f).sp,
                                    lineHeight = (brand.size * 1.6f + 6).sp,
                                    fontWeight = brand.weight,
                                    letterSpacing = brand.spacing.sp
                                ),
                                color = brand.textColor,
                                maxLines = 1
                            )
                        }
                        NxsText(
                            when {
                                state.loading -> "Loading what's on ${service?.name ?: "this service"}…"
                                service == null -> "This service isn't available."
                                else -> "What's streaming on ${service.name} right now"
                            },
                            NxsType.meta
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(NxsSpace.xs)) {
                    ServiceFilter.entries.forEach { f ->
                        NxsPill(f.label, selected = filter == f, onClick = { filter = f })
                    }
                }
            }
        }
        rows.forEachIndexed { index, row ->
            item(key = "row:${row.title}") {
                Box(
                    if (index == 0) Modifier.onFocusChanged {
                        if (it.hasFocus) scope.launch {
                            kotlinx.coroutines.delay(30) // after the card has been brought into view
                            listState.animateScrollToItem(0)
                        }
                    } else Modifier
                ) {
                    TitleRow(row, state.badges, onOpenTitle) { }
                }
            }
        }
        if (!state.loading && rows.isEmpty() && service != null) {
            item(key = "empty") {
                Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                    NxsText("Nothing found. Check your TMDB key in Settings › TMDB.", NxsType.body, color = NxsColors.TextSecondary)
                }
            }
        }
        item(key = "credit") {
            NxsHintBar(
                "Movie and show data from TMDB · streaming availability by JustWatch",
                Modifier.padding(start = 40.dp)
            )
        }
    }
    }
    }
}
