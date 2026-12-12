package com.nuvio.tv.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.nuvio.tv.domain.model.ExperienceMode
import com.nuvio.tv.nxs.settings.NxsPrefs
import com.nuvio.tv.ui.theme.NuvioTheme

/**
 * Settings for everything NxS added: Home's rows, the hero, trailers (sound included), cards and
 * the streaming-service row, plus the Essential / Advanced switch for all of Settings.
 * Essential shows what most people need; Advanced adds the finer controls here and the extra
 * settings pages (Remote Buttons, Advanced) in the list.
 */
@Composable
internal fun NxsAppSettingsContent(
    isEssentialMode: Boolean,
    onSetMode: (ExperienceMode) -> Unit,
    initialFocusRequester: FocusRequester?
) {
    val context = LocalContext.current
    val advanced = !isEssentialMode

    val trailersOn by NxsPrefs.trailersOn.flow.collectAsStateWithLifecycle()
    val trailerSound by NxsPrefs.trailerSound.flow.collectAsStateWithLifecycle()
    val trailerStart by NxsPrefs.trailerStart.flow.collectAsStateWithLifecycle()
    val heroFollows by NxsPrefs.heroFollowsFocus.flow.collectAsStateWithLifecycle()
    val detailsAuto by NxsPrefs.detailsTrailerAuto.flow.collectAsStateWithLifecycle()
    val startOnPlay by NxsPrefs.startOnPlay.flow.collectAsStateWithLifecycle()
    val cw by NxsPrefs.showContinueWatching.flow.collectAsStateWithLifecycle()
    val services by NxsPrefs.showServices.flow.collectAsStateWithLifecycle()
    val top by NxsPrefs.showTopTen.flow.collectAsStateWithLifecycle()
    val movies by NxsPrefs.showPopularMovies.flow.collectAsStateWithLifecycle()
    val shows by NxsPrefs.showPopularShows.flow.collectAsStateWithLifecycle()
    val badges by NxsPrefs.serviceBadges.flow.collectAsStateWithLifecycle()
    val tags by NxsPrefs.cardTags.flow.collectAsStateWithLifecycle()
    val titledArt by NxsPrefs.titledArtwork.flow.collectAsStateWithLifecycle()
    val hiddenRaw by NxsPrefs.hiddenServices.flow.collectAsStateWithLifecycle()
    val banners by NxsPrefs.useInstalledBanners.flow.collectAsStateWithLifecycle()
    val region by NxsPrefs.region.flow.collectAsStateWithLifecycle()
    val trendingSource by NxsPrefs.trendingSource.flow.collectAsStateWithLifecycle()
    val showClassic by NxsClassicSettings.flow(context).collectAsStateWithLifecycle()
    val hidden = NxsPrefs.hiddenServiceKeys(hiddenRaw)
    val startChoice = runCatching { NxsPrefs.TrailerStart.valueOf(trailerStart) }.getOrDefault(NxsPrefs.TrailerStart.NORMAL)

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(NuvioTheme.spacing.md)
    ) {
        SettingsDetailHeader(
            title = "Home & Trailers",
            subtitle = "How NxS looks and plays: Home's rows, the hero, trailers and cards"
        )
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item(key = "mode") {
                SettingsGroupCard(
                    title = "Settings mode",
                    subtitle = if (advanced) {
                        "Advanced: every setting and page is shown"
                    } else {
                        "Essential: just what most people need. Choose Advanced for finer controls and extra pages"
                    }
                ) {
                    ChipRow {
                        item {
                            SettingsChoiceChip(
                                label = "Essential",
                                selected = !advanced,
                                onClick = { onSetMode(ExperienceMode.ESSENTIAL) },
                                modifier = if (initialFocusRequester != null) Modifier.focusRequester(initialFocusRequester) else Modifier
                            )
                        }
                        item {
                            SettingsChoiceChip(
                                label = "Advanced",
                                selected = advanced,
                                onClick = { onSetMode(ExperienceMode.ADVANCED) }
                            )
                        }
                    }
                }
            }

            item(key = "nxsguide") {
                val nxsGuide by NxsPrefs.nxsGuide.flow.collectAsStateWithLifecycle()
                SettingsGroupCard(title = "Live TV guide") {
                    SettingsToggleRow(
                        title = "New NxS guide",
                        subtitle = if (nxsGuide) "The cable-style guide. Turn off for the classic guide" else "Off: the classic guide",
                        checked = nxsGuide,
                        onToggle = { NxsPrefs.nxsGuide.set(!nxsGuide) }
                    )
                }
            }
            item(key = "trailers") {
                SettingsGroupCard(title = "Trailers") {
                    SettingsToggleRow(
                        title = "Play trailers",
                        subtitle = "The hero plays the trailer of the title you're on",
                        checked = trailersOn,
                        onToggle = { NxsPrefs.trailersOn.set(!trailersOn) }
                    )
                    SettingsToggleRow(
                        title = "Play trailers on Details by themselves",
                        subtitle = if (detailsAuto) "A title's page starts its trailer after a moment" else "Off: on a title's page, press Trailer to watch it",
                        checked = detailsAuto,
                        onToggle = { NxsPrefs.detailsTrailerAuto.set(!detailsAuto) }
                    )
                    SettingsToggleRow(
                        title = "Trailer sound",
                        subtitle = if (trailerSound) "Trailers play with sound" else "Trailers play muted",
                        checked = trailerSound,
                        enabled = trailersOn,
                        onToggle = { NxsPrefs.trailerSound.set(!trailerSound) }
                    )
                    if (advanced) {
                        SettingsRowLabel("Start trailers")
                        ChipRow {
                            items(NxsPrefs.TrailerStart.entries.toList(), key = { it.name }) { choice ->
                                SettingsChoiceChip(
                                    label = choice.label,
                                    selected = choice == startChoice,
                                    onClick = { NxsPrefs.trailerStart.set(choice.name) }
                                )
                            }
                        }
                    }
                }
            }

            item(key = "home") {
                SettingsGroupCard(title = "Home rows") {
                    SettingsToggleRow(
                        title = "Continue Watching",
                        subtitle = "What you're partway through",
                        checked = cw,
                        onToggle = { NxsPrefs.showContinueWatching.set(!cw) }
                    )
                    SettingsToggleRow(
                        title = "Streaming services",
                        subtitle = "Netflix, Hulu, Prime Video and the rest",
                        checked = services,
                        onToggle = { NxsPrefs.showServices.set(!services) }
                    )
                    SettingsToggleRow(
                        title = "Trending shows",
                        subtitle = null,
                        checked = top,
                        onToggle = { NxsPrefs.showTopTen.set(!top) }
                    )
                    SettingsToggleRow(
                        title = "Popular movies",
                        subtitle = null,
                        checked = movies,
                        onToggle = { NxsPrefs.showPopularMovies.set(!movies) }
                    )
                    SettingsToggleRow(
                        title = "Popular shows",
                        subtitle = null,
                        checked = shows,
                        onToggle = { NxsPrefs.showPopularShows.set(!shows) }
                    )
                }
            }

            item(key = "hero") {
                SettingsGroupCard(title = "Hero") {
                    SettingsToggleRow(
                        title = "Show the card you're on",
                        subtitle = "The big picture at the top changes to the title you've moved to. Off: it stays on today's pick",
                        checked = heroFollows,
                        onToggle = { NxsPrefs.heroFollowsFocus.set(!heroFollows) }
                    )
                    if (advanced) {
                        SettingsToggleRow(
                            title = "Start on Play",
                            subtitle = "When NxS opens, the hero's Play button is selected",
                            checked = startOnPlay,
                            onToggle = { NxsPrefs.startOnPlay.set(!startOnPlay) }
                        )
                    }
                }
            }

            item(key = "cards") {
                SettingsGroupCard(title = "Cards") {
                    SettingsToggleRow(
                        title = "Streaming service logo",
                        subtitle = "Shows which service a title is on, in the card's corner",
                        checked = badges,
                        onToggle = { NxsPrefs.serviceBadges.set(!badges) }
                    )
                    SettingsToggleRow(
                        title = "TOP 10 and NEW tags",
                        subtitle = null,
                        checked = tags,
                        onToggle = { NxsPrefs.cardTags.set(!tags) }
                    )
                    if (advanced) {
                        SettingsToggleRow(
                            title = "Artwork with the title on it",
                            subtitle = "Uses key art that has the title built in when there is some. Off: the picture with the title's logo",
                            checked = titledArt,
                            onToggle = { NxsPrefs.titledArtwork.set(!titledArt) }
                        )
                    }
                }
            }

            if (advanced) {
                item(key = "services") {
                    SettingsGroupCard(
                        title = "Streaming services",
                        subtitle = "Choose which services appear on Home"
                    ) {
                        NXS_SERVICES.forEach { (key, name) ->
                            val shown = key !in hidden
                            SettingsToggleRow(
                                title = name,
                                subtitle = null,
                                checked = shown,
                                onToggle = { NxsPrefs.setServiceHidden(key, shown) }
                            )
                        }
                        SettingsToggleRow(
                            title = "Use installed apps' banners",
                            subtitle = "Tiles for apps on this TV use the app's own banner, like the Google TV home screen",
                            checked = banners,
                            onToggle = { NxsPrefs.useInstalledBanners.set(!banners) }
                        )
                    }
                }

                item(key = "region") {
                    SettingsGroupCard(
                        title = "Country",
                        subtitle = "Which country's streaming catalogs and Top 10 to show (United States unless you change it)"
                    ) {
                        ChipRow {
                            items(NXS_REGIONS, key = { it.first }) { (code, label) ->
                                SettingsChoiceChip(
                                    label = label,
                                    selected = region == code,
                                    onClick = { NxsPrefs.region.set(code) }
                                )
                            }
                        }
                    }
                }

                item(key = "top10source") {
                    SettingsGroupCard(
                        title = "Top 10s & trending",
                        subtitle = "Netflix always uses Netflix's own official Top 10 (it updates weekly). " +
                            "The other services don't publish one, so their rows show what's trending, from:"
                    ) {
                        ChipRow {
                            items(listOf("trakt" to "Trakt: what US viewers are watching", "tmdb" to "TMDB: most popular on US services"), key = { it.first }) { (code, label) ->
                                SettingsChoiceChip(
                                    label = label,
                                    selected = trendingSource == code,
                                    onClick = { NxsPrefs.trendingSource.set(code) }
                                )
                            }
                        }
                    }
                }
            }

            item(key = "data") {
                SettingsGroupCard(title = "Movie & show info") {
                    NxsTmdbKeyRow()
                }
            }

            if (advanced) {
                item(key = "more") {
                    SettingsGroupCard(title = "More") {
                        SettingsToggleRow(
                            title = "Show classic settings",
                            subtitle = "Adds back settings pages for the old Nuvio screens, like the classic Home layouts",
                            checked = showClassic == true,
                            onToggle = { NxsClassicSettings.set(context, showClassic != true) }
                        )
                        SettingsActionRow(
                            title = "Reset Home & Trailers",
                            subtitle = "Puts everything on this page back to how it came",
                            onClick = { NxsPrefs.resetAll() }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsRowLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = NuvioTheme.colors.TextSecondary,
        modifier = Modifier.padding(start = 18.dp, top = 8.dp, bottom = 2.dp)
    )
}

@Composable
private fun ChipRow(content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

private val NXS_SERVICES = listOf(
    "netflix" to "Netflix",
    "hulu" to "Hulu",
    "appletv" to "Apple TV",
    "prime" to "Prime Video",
    "disney" to "Disney+",
    "max" to "Max",
    "paramount" to "Paramount+",
    "peacock" to "Peacock"
)

private val NXS_REGIONS = listOf(
    "" to "United States",
    "GB" to "United Kingdom",
    "CA" to "Canada",
    "AU" to "Australia",
    "IE" to "Ireland",
    "NZ" to "New Zealand",
    "DE" to "Germany",
    "FR" to "France",
    "ES" to "Spain",
    "IT" to "Italy",
    "NL" to "Netherlands",
    "BR" to "Brazil",
    "MX" to "Mexico",
    "IN" to "India"
)
