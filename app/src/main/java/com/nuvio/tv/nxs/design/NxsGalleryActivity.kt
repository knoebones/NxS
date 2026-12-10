package com.nuvio.tv.nxs.design

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * NxS design preview: every design-system piece on one screen, arranged like the approved
 * reference screenshots, so the look can be judged on the TV before real screens use it.
 * Opened from Settings > About > "NxS design preview". Uses sample text only.
 */
class NxsGalleryActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { NxsGallery(onBack = { finish() }) }
    }
}

@Composable
fun NxsGallery(onBack: () -> Unit) {
    var openService by remember { mutableStateOf<SampleService?>(null) }
    val service = openService
    if (service != null) {
        androidx.activity.compose.BackHandler { openService = null }
        GalleryServicePage(service)
        return
    }
    Row(
        Modifier
            .fillMaxSize()
            .background(NxsColors.Canvas)
    ) {
        NxsRail(
            logo = {
                androidx.compose.foundation.Image(
                    painter = androidx.compose.ui.res.painterResource(com.nuvio.tv.R.drawable.nxs_logo_mark),
                    contentDescription = "Nuvio × SOVA",
                    modifier = Modifier.size(22.dp)
                )
            },
            bottom = { NxsRailItem(Icons.Outlined.Settings, "Settings", selected = false, onClick = onBack) }
        ) {
            NxsRailItem(Icons.Outlined.Search, "Search", selected = false, onClick = {})
            NxsRailItem(Icons.Outlined.Home, "Home", selected = true, onClick = {})
            NxsRailItem(Icons.Outlined.VideoLibrary, "Library", selected = false, onClick = {})
            NxsRailItem(Icons.Outlined.LiveTv, "Live TV", selected = false, onClick = {})
            NxsRailItem(Icons.Outlined.EmojiEvents, "Sports", selected = false, onClick = {})
            NxsRailItem(Icons.Outlined.CalendarMonth, "Calendar", selected = false, onClick = {})
        }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    start = NxsSpace.contentStart - NxsSpace.railWidth,
                    end = NxsSpace.contentEnd,
                    top = NxsSpace.contentTop,
                    bottom = NxsSpace.xxl
                ),
            verticalArrangement = Arrangement.spacedBy(NxsSpace.lg)
        ) {
            GalleryHero()
            GalleryContinueWatching()
            GalleryServices(onOpen = { openService = it })
            GalleryServiceRow("Popular on Netflix", "updated today", "N", Color(0xFFE50914), 0)
            GalleryServiceRow("New on Hulu", null, "hulu", Color(0xFF1CE783), 3)
            GalleryServiceRow("Apple TV+ originals", null, "tv+", Color(0xFF2B2B2E), 6)
            GalleryTopTen()
            GalleryPosterRow("Popular movies", 1)
            GalleryPosterRow("Popular shows", 4)
            NxsSectionHeader("Other pieces", note = "details, sports, live and settings")
            GalleryEpisodes()
            GalleryLive()
            GallerySettings()
            NxsHintBar("NxS design preview · sample content only · Back: close")
        }
    }
}

@Composable
private fun GalleryHero() {
    Box(Modifier.fillMaxWidth().height(250.dp)) {
        // Stand-in artwork, like the flat shapes in the reference mockups.
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .size(width = 420.dp, height = 250.dp)
                .clip(NxsShapes.panel)
                .background(Brush.verticalGradient(listOf(Color(0xFF0D262F), Color(0xFF07080B))))
        ) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .offset(x = 60.dp, y = (-10).dp)
                    .size(150.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFE5BF85))
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.horizontalGradient(0f to NxsColors.Canvas, 0.45f to Color.Transparent))
            )
        }
        Row(Modifier.align(Alignment.TopEnd), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .clip(NxsShapes.pill)
                    .background(Color(0xFF203A43))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(NxsColors.Green))
                Spacer(Modifier.width(6.dp))
                NxsText("Preview playing · muted", NxsType.hint, color = NxsColors.TextPrimary)
            }
            Spacer(Modifier.width(NxsSpace.md))
            NxsText("10:15 AM", NxsType.meta, color = NxsColors.TextPrimary)
        }
        Column(Modifier.align(Alignment.TopStart).padding(top = 28.dp).widthIn(max = 380.dp)) {
            NxsText("NEW ON APPLE TV+", NxsType.eyebrow)
            Spacer(Modifier.height(6.dp))
            NxsText("Low Tide", NxsType.hero, maxLines = 1)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NxsText("★ 8.4", NxsType.meta, color = NxsColors.Green)
                NxsText("2026", NxsType.meta)
                NxsText("Drama · Mystery", NxsType.meta)
                NxsBadge("4K")
                NxsBadge("DOLBY VISION")
            }
            Spacer(Modifier.height(10.dp))
            NxsText(
                "A coastal town hides one summer's secret until the sea gives it back. Season 1 · 8 episodes.",
                NxsType.body,
                color = NxsColors.TextSecondary,
                maxLines = 2
            )
            Spacer(Modifier.height(NxsSpace.md))
            Row(horizontalArrangement = Arrangement.spacedBy(NxsSpace.xs)) {
                NxsButton("Play", onClick = {}, style = NxsButtonStyle.Primary, icon = Icons.Rounded.PlayArrow)
                NxsButton("Trailer", onClick = {})
                NxsIconButton(Icons.Rounded.Add, "Add to library", onClick = {})
            }
            Spacer(Modifier.height(NxsSpace.md))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.size(width = 16.dp, height = 3.dp).clip(NxsShapes.pill).background(NxsColors.TextPrimary))
                repeat(4) {
                    Box(Modifier.size(width = 6.dp, height = 3.dp).clip(NxsShapes.pill).background(NxsColors.TextTertiary))
                }
            }
        }
    }
}

@Composable
private fun GalleryContinueWatching() {
    Column(verticalArrangement = Arrangement.spacedBy(NxsSpace.sm)) {
        NxsSectionHeader("Continue Watching")
        NxsRow {
            NxsContinueCard("The Quiet Year", "S2:E3 · 32m left", 0.4f, {}, badge = "4K", artColor = Color(0xFF5A2E2A))
            NxsContinueCard("Northbound", "1h 12m left", 0.35f, {}, badge = "4K · DV", artColor = Color(0xFF1F4A3D))
            NxsContinueCard("Glass Harbor", "S1:E6 · 18m left", 0.7f, {}, badge = "1080p", artColor = Color(0xFF2E3A52))
            NxsContinueCard("Kingmaker", "S3:E1 · Next up", 0.02f, {}, badge = "4K", artColor = Color(0xFF6B4A1E))
            NxsContinueCard("Afterlight", "45m left", 0.6f, {}, artColor = Color(0xFF1E3A5A))
        }
    }
}

@Composable
private fun GalleryEpisodes() {
    var season by remember { mutableStateOf(2) }
    Column(verticalArrangement = Arrangement.spacedBy(NxsSpace.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(NxsSpace.xs)) {
            NxsText("Episodes", NxsType.sectionTitle)
            Spacer(Modifier.width(NxsSpace.xs))
            NxsPill("Season 1", selected = season == 1, onClick = { season = 1 })
            NxsPill("Season 2", selected = season == 2, onClick = { season = 2 })
        }
        NxsRow {
            NxsEpisodeCard("1. First Frost", "Watched", "52m", 1f, {}, artColor = Color(0xFF3B2A22))
            NxsEpisodeCard("2. The Ledger", "Watched", "48m", 1f, {}, artColor = Color(0xFF2E3440))
            NxsEpisodeCard("3. Open Late", "32m left", "55m", 0.4f, {}, artColor = Color(0xFF41302A))
            NxsEpisodeCard("4. Thaw", "Next up", "50m", 0f, {}, artColor = Color(0xFF263B36))
        }
    }
}

@Composable
private fun GalleryLive() {
    var tab by remember { mutableStateOf(0) }
    Column(verticalArrangement = Arrangement.spacedBy(NxsSpace.sm)) {
        Row(horizontalArrangement = Arrangement.spacedBy(NxsSpace.xs), verticalAlignment = Alignment.CenterVertically) {
            NxsPill("My Sports", selected = tab == 0, onClick = { tab = 0 })
            NxsPill("Schedule", selected = tab == 1, onClick = { tab = 1 })
            NxsPill("Standings", selected = tab == 2, onClick = { tab = 2 })
            NxsPill("All leagues", selected = false, onClick = {}, icon = Icons.Rounded.FilterList)
        }
        NxsGlassPanel(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(52.dp)
                        .clip(NxsShapes.card)
                        .background(NxsColors.TextPrimary),
                    contentAlignment = Alignment.Center
                ) { NxsText("FS1", NxsType.cardTitle, color = NxsColors.TextOnLight) }
                Spacer(Modifier.width(NxsSpace.md))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NxsLivePill()
                        Spacer(Modifier.width(NxsSpace.xs))
                        NxsText("Arsenal vs Real Madrid", NxsType.sectionTitle, maxLines = 1)
                    }
                    Spacer(Modifier.height(8.dp))
                    NxsProgressBar(0.55f, color = NxsColors.TextPrimary)
                    Spacer(Modifier.height(6.dp))
                    NxsText("Next · 4:00 PM Post-Match Analysis", NxsType.hint, color = NxsColors.TextSecondary)
                }
                Spacer(Modifier.width(NxsSpace.md))
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(NxsSpace.xs)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        NxsBadge("1080p", filled = true)
                        NxsBadge("60 FPS", filled = true)
                        NxsBadge("DOLBY 5.1", filled = true)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(NxsSpace.xs)) {
                        NxsButton("Catch-up", onClick = {}, style = NxsButtonStyle.Primary)
                        NxsButton("Record", onClick = {})
                        NxsButton("Guide", onClick = {})
                    }
                }
            }
        }
    }
}

@Composable
private fun GallerySettings() {
    var frameRate by remember { mutableStateOf(true) }
    var bestSource by remember { mutableStateOf(true) }
    var advanced by remember { mutableStateOf(false) }
    Column(
        Modifier.widthIn(max = 600.dp),
        verticalArrangement = Arrangement.spacedBy(NxsSpace.sm)
    ) {
        NxsText("Playback", NxsType.screenTitle)
        NxsText("How movies, shows and channels look and sound on this TV.", NxsType.meta)
        NxsCallout(
            title = "Set up for this TV",
            text = "Google TV Streamer 4K · 3 suggestions for your screen and sound",
            action = "Apply all",
            onAction = {}
        )
        NxsGroup {
            NxsSettingsRow(
                "Match frame rate",
                onClick = { frameRate = !frameRate },
                subtitle = "Switches your TV to the movie's frame rate for smoother motion",
                toggle = frameRate
            )
            NxsSettingsRow(
                "Audio passthrough",
                onClick = {},
                subtitle = "Sends Dolby Atmos and DTS straight to your speakers",
                value = "Atmos · DTS-HD"
            )
        }
        NxsGroup {
            NxsSettingsRow(
                "Play the best source automatically",
                onClick = { bestSource = !bestSource },
                subtitle = "Skips the list and picks by your quality rules",
                toggle = bestSource
            )
            NxsSettingsRow(
                "Quality rules",
                onClick = {},
                subtitle = "Prefer 4K, Dolby Vision, then 1080p",
                value = "3 rules"
            )
        }
        NxsSettingsRow("Show advanced options", onClick = { advanced = !advanced }, toggle = advanced)
    }
}

// ---------------------------------------------------------------- Home: catalogs

/** Placeholder art colours, like the flat shapes in the reference mockups. */
private val sampleArt = listOf(
    Color(0xFF2E3A52), Color(0xFF5A2E2A), Color(0xFF1F4A3D), Color(0xFF3E2F5C),
    Color(0xFF6B4A1E), Color(0xFF4A1F2E), Color(0xFF1E3A5A), Color(0xFF3B2A22),
    Color(0xFF263B36), Color(0xFF41302A)
)

private val sampleTitles = listOf(
    "Low Tide", "The Quiet Year", "Northbound", "Glass Harbor", "Kingmaker", "Afterlight",
    "First Frost", "Open Late", "The Ledger", "Thaw", "Saltwater", "Night Ferry"
)

/** One tile per streaming service; opens that service's catalog. Real logos come from TMDB. */
private data class SampleService(val name: String, val mark: String, val color: Color, val text: Color)

private val sampleServices = listOf(
    SampleService("Netflix", "NETFLIX", Color(0xFF141414), Color(0xFFE50914)),
    SampleService("Hulu", "hulu", Color(0xFF0B0C0F), Color(0xFF1CE783)),
    SampleService("Apple TV+", "tv+", Color(0xFF000000), Color(0xFFF5F5F7)),
    SampleService("Prime Video", "prime video", Color(0xFF0F171E), Color(0xFF00A8E1)),
    SampleService("Disney+", "Disney+", Color(0xFF0E1A47), Color(0xFFF5F5F7)),
    SampleService("Max", "max", Color(0xFF0026FF), Color(0xFFF5F5F7)),
    SampleService("Paramount+", "Paramount+", Color(0xFF0064FF), Color(0xFFF5F5F7)),
    SampleService("Peacock", "peacock", Color(0xFF000000), Color(0xFFF5F5F7))
)

@Composable
private fun GalleryServices(onOpen: (SampleService) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(NxsSpace.sm)) {
        NxsSectionHeader("Streaming services", note = "logos load from TMDB in the real app")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(NxsSpace.cardGap)) {
            itemsIndexed(sampleServices) { _, service ->
                NxsCard(
                    onClick = { onOpen(service) },
                    background = { Box(Modifier.fillMaxSize().background(service.color)) }
                ) {
                    NxsText(
                        service.mark,
                        NxsType.sectionTitle.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                        color = service.text,
                        modifier = Modifier.align(Alignment.Center),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/** A poster card with an optional small service badge in the corner. */
@Composable
private fun GalleryPoster(index: Int, badge: String? = null, badgeColor: Color = Color.Transparent) {
    NxsCard(
        onClick = {},
        width = NxsSize.posterWidth,
        height = NxsSize.posterHeight,
        background = {
            Box(Modifier.fillMaxSize().background(sampleArt[index % sampleArt.size]))
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color(0xCC000000)))
            )
        }
    ) {
        if (badge != null) {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(NxsShapes.badge)
                    .background(badgeColor)
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            ) { NxsText(badge, NxsType.badge, color = Color.White, maxLines = 1) }
        }
        NxsText(
            sampleTitles[index % sampleTitles.size],
            NxsType.hint.copy(fontWeight = FontWeight.SemiBold),
            color = NxsColors.TextPrimary,
            modifier = Modifier.align(Alignment.BottomStart).padding(7.dp),
            maxLines = 2
        )
    }
}

@Composable
private fun GalleryServiceRow(title: String, note: String?, badge: String, badgeColor: Color, offset: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(NxsSpace.sm)) {
        NxsSectionHeader(title, note = note)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(NxsSpace.sm)) {
            itemsIndexed(List(12) { it }) { _, i -> GalleryPoster(i + offset, badge, badgeColor) }
        }
    }
}

@Composable
private fun GalleryPosterRow(title: String, offset: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(NxsSpace.sm)) {
        NxsSectionHeader(title)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(NxsSpace.sm)) {
            itemsIndexed(List(12) { it }) { _, i -> GalleryPoster(i + offset) }
        }
    }
}

/** Netflix-style Top 10: a big outlined rank number beside each poster. */
@Composable
private fun GalleryTopTen() {
    Column(verticalArrangement = Arrangement.spacedBy(NxsSpace.sm)) {
        NxsSectionHeader("Top 10 shows today")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(NxsSpace.xs)) {
            itemsIndexed(List(10) { it }) { _, i ->
                Row(verticalAlignment = Alignment.Bottom) {
                    NxsText(
                        "${i + 1}",
                        NxsType.hero.copy(fontSize = 88.sp, lineHeight = 88.sp, fontWeight = FontWeight.Black),
                        color = NxsColors.Surface2,
                        maxLines = 1
                    )
                    Spacer(Modifier.width(2.dp))
                    GalleryPoster(i + 2)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- a service's own page

/**
 * What opens when a streaming-service tile is selected: that service's catalog, laid out like
 * its own app. In the real app every row is a TMDB query limited to titles streaming on that
 * service in your country (TMDB / JustWatch data), sorted by popularity or date.
 */
@Composable
private fun GalleryServicePage(service: SampleService) {
    val rows = listOf(
        "Popular on ${service.name}" to "most watched right now",
        "${service.name} Originals" to "made by ${service.name}",
        "Top shows" to null,
        "Top movies" to null,
        "New on ${service.name}" to "recently added",
        "Crime" to null,
        "Action & Adventure" to null,
        "Drama" to null,
        "Comedy" to null,
        "Reality" to null,
        "Documentaries" to null
    )
    Column(
        Modifier
            .fillMaxSize()
            .background(NxsColors.Canvas)
            .verticalScroll(rememberScrollState())
            .padding(
                start = NxsSpace.contentStart,
                end = NxsSpace.contentEnd,
                top = NxsSpace.contentTop,
                bottom = NxsSpace.xxl
            ),
        verticalArrangement = Arrangement.spacedBy(NxsSpace.lg)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(120.dp)
                .clip(NxsShapes.panel)
                .background(Brush.horizontalGradient(listOf(service.color, NxsColors.Canvas)))
                .padding(horizontal = NxsSpace.xl),
            contentAlignment = Alignment.CenterStart
        ) {
            Column {
                NxsText(
                    service.mark,
                    NxsType.screenTitle.copy(fontWeight = FontWeight.Black),
                    color = service.text,
                    maxLines = 1
                )
                NxsText("Everything on ${service.name}, sorted like its own app · Back: Home", NxsType.meta)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(NxsSpace.xs)) {
            var filter by remember { mutableStateOf(0) }
            NxsPill("All", selected = filter == 0, onClick = { filter = 0 })
            NxsPill("Shows", selected = filter == 1, onClick = { filter = 1 })
            NxsPill("Movies", selected = filter == 2, onClick = { filter = 2 })
            NxsPill("Genres", selected = filter == 3, onClick = { filter = 3 })
        }
        rows.forEachIndexed { index, (title, note) ->
            Column(verticalArrangement = Arrangement.spacedBy(NxsSpace.sm)) {
                NxsSectionHeader(title, note = note)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(NxsSpace.sm)) {
                    itemsIndexed(List(12) { it }) { _, i -> GalleryPoster(i + index * 3) }
                }
            }
        }
        NxsHintBar("Streaming availability: TMDB, powered by JustWatch")
    }
}
