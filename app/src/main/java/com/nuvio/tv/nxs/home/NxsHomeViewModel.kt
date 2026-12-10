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
    val badges: Map<String, NxsService> = emptyMap()
)

@HiltViewModel
class NxsHomeViewModel @Inject constructor(
    private val catalog: NxsCatalogRepository
) : ViewModel() {

    private val _state = MutableStateFlow(NxsHomeState())
    val state: StateFlow<NxsHomeState> = _state.asStateFlow()

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            if (!catalog.hasKey()) {
                _state.value = NxsHomeState(loading = false, hasKey = false)
                return@launch
            }
            _state.update { it.copy(loading = true, hasKey = true) }
            coroutineScope {
                val services = async { catalog.services() }
                val hero = async { catalog.heroCandidates() }
                val topTen = async { catalog.topTenShowsToday() }
                val movies = async { catalog.popularMovies() }
                val shows = async { catalog.popularShows() }
                _state.update {
                    it.copy(
                        loading = false,
                        hero = hero.await(),
                        services = services.await(),
                        topTen = topTen.await(),
                        rows = listOf(
                            NxsRow("Popular movies", items = movies.await()),
                            NxsRow("Popular shows", items = shows.await())
                        ).filter { row -> row.items.isNotEmpty() }
                    )
                }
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
