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
    private val trailers: com.nuvio.tv.data.trailer.TrailerService
) : ViewModel() {

    private val trailerCache = java.util.concurrent.ConcurrentHashMap<String, Any>()
    private object NoTrailer

    /** The title's logo artwork for the hero, or null to show its name as text. */
    suspend fun logoFor(title: NxsTitle): String? = catalog.titleLogo(title)

    /** Card artwork with the title written on it, when TMDB has it. */
    suspend fun artFor(title: NxsTitle): com.nuvio.tv.nxs.catalog.NxsTitleArt = catalog.titleArt(title)

    /** A trailer for the hero (TMDB's YouTube trailer, played in-app), or null. */
    suspend fun trailerFor(title: NxsTitle): com.nuvio.tv.data.trailer.TrailerPlaybackSource? {
        when (val hit = trailerCache[title.key]) {
            is com.nuvio.tv.data.trailer.TrailerPlaybackSource -> return hit
            NoTrailer -> return null
        }
        val source = runCatching {
            trailers.getTrailerPlaybackSourceFromTmdbId(
                tmdbId = title.tmdbId.toString(),
                type = title.detailType,
                title = title.title,
                year = title.year
            )
        }.getOrNull()
        trailerCache[title.key] = source ?: NoTrailer
        return source
    }

    private val _state = MutableStateFlow(NxsHomeState())
    val state: StateFlow<NxsHomeState> = _state.asStateFlow()

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            if (!catalog.hasKey()) {
                _state.value = NxsHomeState(loading = false, hasKey = false)
                return@launch
            }
            _state.update { it.copy(loading = true, hasKey = true, error = null) }
            // Each part fills in as soon as it arrives; one slow or failing request never holds
            // up the rest of the page.
            kotlinx.coroutines.coroutineScope {
                launch {
                    val services = catalog.services()
                    _state.update { it.copy(services = services) }
                }
                launch {
                    val hero = catalog.heroCandidates()
                    _state.update { it.copy(hero = hero) }
                }
                launch {
                    val top = catalog.topTenShowsToday()
                    _state.update { it.copy(topTen = top) }
                }
                launch {
                    val movies = catalog.popularMovies()
                    _state.update { it.copy(rows = (it.rows.filter { r -> r.title != "Popular movies" } +
                        NxsRow("Popular movies", items = movies)).filter { r -> r.items.isNotEmpty() }.sortedBy { r -> ROW_ORDER.indexOf(r.title) }) }
                }
                launch {
                    val shows = catalog.popularShows()
                    _state.update { it.copy(rows = (it.rows.filter { r -> r.title != "Popular shows" } +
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
            loadBadges()
        }
    }

    /** Looks up each visible title's streaming service, a few at a time, and shows badges as they come. */
    private fun loadBadges() {
        val s = _state.value
        val titles = (s.hero + s.topTen + s.rows.flatMap { it.items }).distinctBy { it.key }
        titles.forEach { title ->
            viewModelScope.launch {
                val service = catalog.serviceFor(title) ?: return@launch
                _state.update { it.copy(badges = it.badges + (title.key to service)) }
            }
        }
    }
}
