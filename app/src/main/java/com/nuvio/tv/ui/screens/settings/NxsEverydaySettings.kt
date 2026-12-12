package com.nuvio.tv.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.domain.model.ExperienceMode
import com.nuvio.tv.livetv.data.LiveTvPreferences
import com.nuvio.tv.livetv.model.LiveTvSettings
import com.nuvio.tv.livetv.model.effectiveGuideSize
import com.nuvio.tv.nxs.settings.NxsPrefs
import com.nuvio.tv.ui.theme.NuvioTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The Live TV settings the Everyday page changes. */
@HiltViewModel
internal class NxsEverydayViewModel @Inject constructor(
    private val prefs: LiveTvPreferences
) : ViewModel() {
    val settings: StateFlow<LiveTvSettings?> = prefs.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    fun update(transform: (LiveTvSettings) -> LiveTvSettings) {
        viewModelScope.launch { prefs.updateSettings(transform) }
    }
}

/**
 * NxS simple Settings (Essential): "Everyday", the handful of things people actually change, on
 * one page. Each choice opens its list of options; everything else is under "Show all settings".
 */
@Composable
internal fun NxsEverydaySettingsContent(
    onSetMode: (ExperienceMode) -> Unit,
    initialFocusRequester: FocusRequester?,
    viewModel: NxsEverydayViewModel = hiltViewModel()
) {
    val live by viewModel.settings.collectAsStateWithLifecycle()
    val trailersOn by NxsPrefs.trailersOn.flow.collectAsStateWithLifecycle()
    val trailerSound by NxsPrefs.trailerSound.flow.collectAsStateWithLifecycle()
    val trendingSource by NxsPrefs.trendingSource.flow.collectAsStateWithLifecycle()
    val country by NxsPrefs.liveCountry.flow.collectAsStateWithLifecycle()
    val countriesRaw by NxsPrefs.liveCountries.flow.collectAsStateWithLifecycle()
    val hideDividers by NxsPrefs.liveHideDividers.flow.collectAsStateWithLifecycle()
    val countries = countriesRaw.split(',').map { it.trim() }.filter { it.isNotEmpty() }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md)
    ) {
        SettingsDetailHeader(
            title = "Everyday",
            subtitle = "The things you'll actually change. Everything else is under Show all settings"
        )
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item(key = "guide") {
                SettingsGroupCard(title = "TV guide") {
                    val s = live
                    if (s != null) {
                        SettingsPickerRow(
                            title = "Text size",
                            subtitle = "How big the guide's rows and words are",
                            options = listOf(
                                SettingsPickerOption("COMPACT", "Small"),
                                SettingsPickerOption("STANDARD", "Normal"),
                                SettingsPickerOption("LARGE", "Large"),
                                SettingsPickerOption("XLARGE", "Extra large")
                            ),
                            selected = s.effectiveGuideSize,
                            onSelect = { v -> viewModel.update { it.copy(guideSize = v, compactRows = v == "COMPACT") } },
                            modifier = if (initialFocusRequester != null) Modifier.focusRequester(initialFocusRequester) else Modifier
                        )
                    }
                    if (countries.isNotEmpty()) {
                        val all = listOf("" to "Automatic (USA)", "ALL" to "All countries") +
                            countries.map { it to labelOfCountry(it) }
                        SettingsPickerRow(
                            title = "Country",
                            subtitle = "Which country's channel groups the guide lists",
                            options = all.map { SettingsPickerOption(it.first, it.second) },
                            selected = country.takeIf { c -> all.any { it.first == c } } ?: "",
                            onSelect = { v -> NxsPrefs.liveCountry.set(v) }
                        )
                    }
                    if (s != null) {
                        SettingsPickerRow(
                            title = "Play behind live",
                            subtitle = "Saves up a few seconds before playing, so a slow server doesn't stop the picture. Channels take that long to start",
                            options = listOf(
                                SettingsPickerOption("", "Off (normal buffer)"),
                                SettingsPickerOption("delay5", "5 seconds"),
                                SettingsPickerOption("delay10", "10 seconds"),
                                SettingsPickerOption("delay15", "15 seconds"),
                                SettingsPickerOption("delay20", "20 seconds"),
                                SettingsPickerOption("delay30", "30 seconds")
                            ),
                            selected = s.bufferSize.takeIf { it.startsWith("delay") } ?: "",
                            onSelect = { v -> viewModel.update { it.copy(bufferSize = v.ifEmpty { "normal" }) } }
                        )
                    }
                    SettingsToggleRow(
                        title = "Hide divider channels",
                        subtitle = "Leaves out empty rows like \"##### AT&T #####\"",
                        checked = hideDividers,
                        onToggle = { NxsPrefs.liveHideDividers.set(!hideDividers) }
                    )
                    if (s != null) {
                        SettingsToggleRow(
                            title = "OK watches right away",
                            subtitle = if (s.openFullscreenOnSelect) "OK on what's on now plays it full screen" else "Off: the first OK plays it in the small window",
                            checked = s.openFullscreenOnSelect,
                            onToggle = { viewModel.update { it.copy(openFullscreenOnSelect = !it.openFullscreenOnSelect) } }
                        )
                    }
                }
            }
            item(key = "home") {
                SettingsGroupCard(title = "Home") {
                    SettingsToggleRow(
                        title = "Play trailers",
                        subtitle = "On the big picture at the top of Home",
                        checked = trailersOn,
                        onToggle = { NxsPrefs.trailersOn.set(!trailersOn) }
                    )
                    SettingsToggleRow(
                        title = "Trailer sound",
                        subtitle = if (trailerSound) "Trailers play with sound" else "Off keeps it quiet while you look around",
                        checked = trailerSound,
                        onToggle = { NxsPrefs.trailerSound.set(!trailerSound) }
                    )
                    SettingsPickerRow(
                        title = "Top 10 lists",
                        subtitle = "Netflix always uses Netflix's own official list",
                        options = listOf(
                            SettingsPickerOption("trakt", "Trakt: what US viewers watch"),
                            SettingsPickerOption("tmdb", "TMDB: most popular")
                        ),
                        selected = if (trendingSource == "tmdb") "tmdb" else "trakt",
                        onSelect = { v -> NxsPrefs.trendingSource.set(v) }
                    )
                }
            }
            item(key = "all") {
                SettingsGroupCard(title = "More") {
                    SettingsActionRow(
                        title = "Show all settings",
                        subtitle = "Every setting and page (Advanced). You can come back to simple settings at the top of Home & Trailers",
                        onClick = { onSetMode(ExperienceMode.ADVANCED) }
                    )
                }
            }
        }
    }
}

private fun labelOfCountry(c: String): String =
    if (c.length <= 3) c else c.lowercase().replaceFirstChar { it.titlecase() }
