package com.nuvio.tv.nxs.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.nxs.catalog.NxsCatalogRepository
import com.nuvio.tv.nxs.catalog.NxsRow
import com.nuvio.tv.nxs.catalog.NxsService
import com.nuvio.tv.nxs.catalog.NxsTitle
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class NxsHomeState(
    val loading: Boolean = true,
    val hasKey: Boolean = true,
    val hero: List<NxsTitle> = emptyList(),
    val services: List<NxsService> = emptyList(),
    val topTen: List<NxsTitle> = emptyList(),
    val rows: List<NxsRow> = emptyList(),
    /** Title key -> the service it streams on (filled in after the rows show). */
    val badges: Map<String, NxsService> = emptyMap(),
    /** Set when nothing could be loaded, with the reason. */
    val error: String? = null
)

private val ROW_ORDER = listOf("Popular movies", "Popular shows")

@HiltViewModel
class NxsHomeViewModel @Inject constructor(
    private val catalog: NxsCatalogRepository,
    private val trailers: com.nuvio.tv.data.trailer.TrailerService,
    private val tmdbService: com.nuvio.tv.core.tmdb.TmdbService
) : ViewModel() {

    // Trailer links from YouTube stop working after a few hours, so they're kept for one.
    private class CachedTrailer(val source: com.nuvio.tv.data.trailer.TrailerPlaybackSource?, val at: Long)
    private val trailerCache = java.util.concurrent.ConcurrentHashMap<String, CachedTrailer>()
    private val trailerInFlight = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.Deferred<com.nuvio.tv.data.trailer.TrailerPlaybackSource?>>()
    private val imdbIds = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** A trailer that's already been found (so it can start straight away), or null. */
    fun cachedTrailer(title: NxsTitle): com.nuvio.tv.data.trailer.TrailerPlaybackSource? =
        trailerCache[title.key]?.takeIf { System.currentTimeMillis() - it.at < TRAILER_TTL_MS }?.source

    /** Starts finding [title]'s trailer in the background, so it's ready when the hero shows it. */
    fun prefetchTrailer(title: NxsTitle) {
        viewModelScope.launch { trailerFor(title) }
    }

    /**
     * Works out the title's IMDb id while it's focused, so opening it goes straight to the
     * details instead of looking that up first (and add-ons recognise IMDb ids best).
     */
    fun prefetchIds(title: NxsTitle) {
        if (imdbIds.containsKey(title.key)) return
        viewModelScope.launch {
            runCatching { tmdbService.tmdbToImdb(title.tmdbId, title.detailType) }
                .getOrNull()?.takeIf { it.startsWith("tt") }?.let { imdbIds[title.key] = it }
        }
    }

    /** [title] with its IMDb id filled in when it's known, for opening its details. */
    fun withIds(title: NxsTitle): NxsTitle = imdbIds[title.key]?.let { title.copy(imdbId = it) } ?: title

    /** The title's logo artwork for the hero, or null to show its name as text. */
    suspend fun logoFor(title: NxsTitle): String? = catalog.titleLogo(title)

    /** Card artwork with the title written on it, when TMDB has it. */
    suspend fun artFor(title: NxsTitle): com.nuvio.tv.nxs.catalog.NxsTitleArt = catalog.titleArt(title)

    suspend fun wordmarkFor(service: NxsService): String? = catalog.wordmarkFor(service)

    /** A trailer for the hero (TMDB's YouTube trailer, played in-app), or null. */
    suspend fun trailerFor(title: NxsTitle): com.nuvio.tv.data.trailer.TrailerPlaybackSource? {
        trailerCache[title.key]?.takeIf { System.currentTimeMillis() - it.at < TRAILER_TTL_MS }?.let { return it.source }
        // One lookup per title at a time, however many times it's asked for.
        val job = trailerInFlight.getOrPut(title.key) {
            viewModelScope.async {
                val source = runCatching {
                    trailers.getTrailerPlaybackSourceFromTmdbId(
                        tmdbId = title.tmdbId.toString(),
                        type = title.detailType,
                        title = title.title,
                        year = title.year
                    )
                }.getOrNull()
                trailerCache[title.key] = CachedTrailer(source, System.currentTimeMillis())
                trailerInFlight.remove(title.key)
                source
            }
        }
        return job.await()
    }

    private val _state = MutableStateFlow(NxsHomeState())
    val state: StateFlow<NxsHomeState> = _state.asStateFlow()

    init {
        // Open straight onto what Home showed last time, then refresh it in the background.
        catalog.readHomeSnapshot()?.let { snap ->
            val byKey = snap.services.associateBy { it.key }
            _state.value = NxsHomeState(
                loading = false,
                hasKey = catalog.hasKey(),
                hero = snap.hero,
                services = snap.services,
                topTen = snap.topTen,
                rows = snap.rows,
                badges = snap.badges.mapNotNull { (k, v) -> byKey[v]?.let { k to it } }.toMap()
            )
            snap.hero.firstOrNull()?.let { first -> viewModelScope.launch { trailerFor(first) } }
        }
        refresh()
        // A different country in Settings means different streaming catalogs: load them afresh.
        viewModelScope.launch {
            kotlinx.coroutines.flow.merge(
                com.nuvio.tv.nxs.settings.NxsPrefs.region.flow.drop(1),
                com.nuvio.tv.nxs.settings.NxsPrefs.trendingSource.flow.drop(1)
            ).collect {
                catalog.clearMemory()
                _state.update { it.copy(badges = emptyMap()) }
                refresh()
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            if (!catalog.hasKey()) {
                _state.value = NxsHomeState(loading = false, hasKey = false)
                return@launch
            }
            _state.update { it.copy(loading = it.hero.isEmpty() && it.rows.isEmpty(), hasKey = true, error = null) }
            // Each part fills in as soon as it arrives; one slow or failing request never holds
            // up the rest of the page.
            kotlinx.coroutines.coroutineScope {
                launch {
                    val services = catalog.services()
                    if (services.isNotEmpty()) _state.update { it.copy(services = services) }
                }
                launch {
                    val hero = catalog.heroCandidates()
                    if (hero.isNotEmpty()) _state.update { it.copy(hero = hero) }
                    // Have the first picks' trailers ready before they're shown, one at a time
                    // (asking YouTube for many at once gets the app rate limited).
                    viewModelScope.launch { hero.take(3).forEach { trailerFor(it) } }
                }
                launch {
                    val top = catalog.topTenShowsToday()
                    if (top.isNotEmpty()) _state.update { it.copy(topTen = top) }
                }
                launch {
                    val movies = catalog.popularMovies()
                    if (movies.isNotEmpty()) _state.update { it.copy(rows = (it.rows.filter { r -> r.title != "Popular movies" } +
                        NxsRow("Popular movies", items = movies)).filter { r -> r.items.isNotEmpty() }.sortedBy { r -> ROW_ORDER.indexOf(r.title) }) }
                }
                launch {
                    val shows = catalog.popularShows()
                    if (shows.isNotEmpty()) _state.update { it.copy(rows = (it.rows.filter { r -> r.title != "Popular shows" } +
                        NxsRow("Popular shows", items = shows)).filter { r -> r.items.isNotEmpty() }.sortedBy { r -> ROW_ORDER.indexOf(r.title) }) }
                }
            }
            _state.update {
                val empty = it.hero.isEmpty() && it.topTen.isEmpty() && it.rows.isEmpty()
                it.copy(
                    loading = false,
                    error = if (empty) catalog.lastError ?: "Couldn't load movies and shows." else null
                )
            }
            saveSnapshot()
            loadBadges()
        }
    }

    private fun saveSnapshot() {
        val s = _state.value
        if (s.hero.isEmpty() && s.rows.isEmpty()) return
        catalog.writeHomeSnapshot(
            com.nuvio.tv.nxs.catalog.NxsHomeSnapshot(
                hero = s.hero,
                services = s.services,
                topTen = s.topTen,
                rows = s.rows,
                badges = s.badges.mapValues { it.value.key }
            )
        )
    }

    /** Looks up each visible title's streaming service, a few at a time, and shows badges as they come. */
    private fun loadBadges() {
        val s = _state.value
        val titles = (s.hero + s.topTen + s.rows.flatMap { it.items }).distinctBy { it.key }
        viewModelScope.launch {
            coroutineScope {
                titles.forEach { title ->
                    launch {
                        val service = catalog.serviceFor(title) ?: return@launch
                        _state.update { it.copy(badges = it.badges + (title.key to service)) }
                    }
                }
            }
            saveSnapshot()
        }
    }

    private companion object {
        const val TRAILER_TTL_MS = 60L * 60 * 1000
    }
}
