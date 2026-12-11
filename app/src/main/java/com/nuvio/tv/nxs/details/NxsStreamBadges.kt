package com.nuvio.tv.nxs.details

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Text
import com.nuvio.tv.core.network.NetworkResult
import com.nuvio.tv.domain.model.AddonStreams
import com.nuvio.tv.domain.repository.StreamRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/** Picture and sound formats a title is available in, as shown on its Details page. */
enum class NxsFormat { UHD, DOLBY_VISION, HDR10_PLUS, HDR, DOLBY_ATMOS, DTS_X, DTS_HD, IMAX, SURROUND_71, SURROUND_51 }

/**
 * Works out which formats a title's streams come in (4K, Dolby Vision, Atmos, IMAX…) from what
 * your add-ons call them ("2160p DV Atmos…"). TMDB doesn't know this, so it's read from the same
 * stream search the Play button uses; that search is started a moment after the page opens, and
 * kept, so pressing Play also opens straight onto the results.
 */
@HiltViewModel
class NxsStreamBadgesViewModel @Inject constructor(
    private val streams: StreamRepository
) : ViewModel() {
    private val _formats = MutableStateFlow<List<NxsFormat>>(emptyList())
    val formats: StateFlow<List<NxsFormat>> = _formats.asStateFlow()
    private var key: String? = null
    private var job: Job? = null

    fun load(type: String, videoId: String, season: Int?, episode: Int?, contentId: String?) {
        val k = "$type|$videoId"
        if (k == key) return
        key = k
        job?.cancel()
        _formats.value = emptyList()
        job = viewModelScope.launch {
            // Already searched (e.g. from the stream list): use that straight away.
            runCatching { streams.getCachedStreamsFromAllAddons(type, videoId, season, episode) }
                .getOrNull()?.let { update(it) }
            // A short wait, so flicking past titles doesn't search each one.
            delay(1200)
            withTimeoutOrNull(30_000) {
                streams.getStreamsFromAllAddons(type, videoId, season, episode, contentId = contentId)
                    .collect { result -> if (result is NetworkResult.Success) update(result.data) }
            }
        }
    }

    private fun update(groups: List<AddonStreams>) {
        val text = groups.flatMap { g ->
            g.streams.map { s ->
                val raw = (listOfNotNull(s.name, s.title, s.description, s.quality, s.behaviorHints?.filename, s.behaviorHints?.bingeGroup) +
                    s.badges.map { it.name }).joinToString(" ")
                // Add-ons often write in fancy letters (𝟰𝗞 𝗗𝗩 𝗔𝘁𝗺𝗼𝘀); this turns them into plain ones, and
                // dots and underscores (2160p.DV.Atmos) into spaces.
                java.text.Normalizer.normalize(raw, java.text.Normalizer.Form.NFKC).replace('.', ' ').replace('_', ' ')
            }
        }
        _formats.value = formatsIn(text)
    }

    companion object {
        private val RULES: List<Pair<NxsFormat, Regex>> = listOf(
            NxsFormat.UHD to Regex("""\b(2160p|4k|uhd)\b""", RegexOption.IGNORE_CASE),
            NxsFormat.DOLBY_VISION to Regex("""\b(dv|dovi|dolby[ ._-]?vision)\b""", RegexOption.IGNORE_CASE),
            NxsFormat.HDR10_PLUS to Regex("""hdr10(\+|plus)""", RegexOption.IGNORE_CASE),
            NxsFormat.HDR to Regex("""\bhdr(10)?\b""", RegexOption.IGNORE_CASE),
            NxsFormat.DOLBY_ATMOS to Regex("""\batmos\b""", RegexOption.IGNORE_CASE),
            NxsFormat.DTS_X to Regex("""\bdts[ :._-]?x\b""", RegexOption.IGNORE_CASE),
            NxsFormat.DTS_HD to Regex("""\bdts[ ._-]?hd""", RegexOption.IGNORE_CASE),
            NxsFormat.IMAX to Regex("""\bimax\b""", RegexOption.IGNORE_CASE),
            NxsFormat.SURROUND_71 to Regex("""\b7[ .]1\b""", RegexOption.IGNORE_CASE),
            NxsFormat.SURROUND_51 to Regex("""\b5[ .]1\b""", RegexOption.IGNORE_CASE)
        )

        fun formatsIn(texts: List<String>): List<NxsFormat> {
            val found = RULES.filter { (_, rx) -> texts.any { rx.containsMatchIn(it) } }.map { it.first }.toMutableList()
            // Show only the best of each kind: HDR10+ over HDR, DTS:X over DTS-HD, 7.1 over 5.1.
            if (NxsFormat.HDR10_PLUS in found || NxsFormat.DOLBY_VISION in found) found -= NxsFormat.HDR
            if (NxsFormat.DTS_X in found) found -= NxsFormat.DTS_HD
            if (NxsFormat.SURROUND_71 in found) found -= NxsFormat.SURROUND_51
            if (NxsFormat.DOLBY_ATMOS in found || NxsFormat.DTS_X in found) {
                found -= NxsFormat.SURROUND_71; found -= NxsFormat.SURROUND_51
            }
            return found
        }
    }
}

/**
 * The format badges: each format's name set as a two-weight mark on dark glass. NxS's own
 * drawing, not the licensed logos.
 */
@Composable
fun NxsStreamBadges(
    type: String,
    videoId: String?,
    season: Int?,
    episode: Int?,
    contentId: String?,
    modifier: Modifier = Modifier
) {
    val vm: NxsStreamBadgesViewModel = hiltViewModel(key = "nxs_badges")
    LaunchedEffect(type, videoId) {
        if (!videoId.isNullOrBlank()) vm.load(type, videoId, season, episode, contentId)
    }
    val formats by vm.formats.collectAsStateWithLifecycle()
    if (formats.isEmpty()) return
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        formats.forEach { BadgeChip(it) }
    }
}

@Composable
private fun BadgeChip(format: NxsFormat) {
    val strong = format in setOf(NxsFormat.UHD, NxsFormat.DOLBY_VISION, NxsFormat.DOLBY_ATMOS, NxsFormat.IMAX, NxsFormat.DTS_X)
    val shape = RoundedCornerShape(6.dp)
    Row(
        modifier = Modifier
            .height(26.dp)
            .background(Color.White.copy(alpha = if (strong) 0.12f else 0.06f), shape)
            .border(1.dp, Color.White.copy(alpha = if (strong) 0.28f else 0.2f), shape)
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        val heavy = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp, color = Color.White)
        val light = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Light, letterSpacing = 1.2.sp, color = Color.White)
        val small = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp, color = Color(0xFFC9CCD2))
        val quiet = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFC9CCD2))
        when (format) {
            NxsFormat.UHD -> { Text("4K", style = heavy.copy(fontSize = 14.sp, letterSpacing = 0.5.sp)); Text("UHD", style = small) }
            NxsFormat.DOLBY_VISION -> { Text("DOLBY", style = heavy); Text("VISION", style = light) }
            NxsFormat.DOLBY_ATMOS -> { Text("DOLBY", style = heavy); Text("ATMOS", style = light) }
            NxsFormat.IMAX -> Text("IMAX", style = heavy.copy(fontSize = 15.sp, letterSpacing = 2.sp))
            NxsFormat.DTS_X -> Text("DTS:X", style = heavy.copy(fontStyle = FontStyle.Italic, letterSpacing = 0.5.sp))
            NxsFormat.DTS_HD -> Text("DTS-HD", style = quiet)
            NxsFormat.HDR10_PLUS -> Text("HDR10+", style = quiet)
            NxsFormat.HDR -> Text("HDR", style = quiet)
            NxsFormat.SURROUND_71 -> Text("7.1", style = quiet)
            NxsFormat.SURROUND_51 -> Text("5.1", style = quiet)
        }
    }
}
