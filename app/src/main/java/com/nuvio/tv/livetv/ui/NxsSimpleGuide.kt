package com.nuvio.tv.livetv.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.tv.livetv.model.ChannelGroup
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * NxS simple guide: the categories in a row above the guide, always on screen. Up from the top
 * channel lands here; Left/Right move between them and the guide switches to the one you're on
 * (after a short pause, so passing over one doesn't load it); OK or Down goes back into the guide.
 * "Search" opens channel search; "More…" opens the full list of groups.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun NxsGuideCategoryBar(
    groups: List<ChannelGroup>,
    selectedId: String?,
    focusRequester: FocusRequester,
    upRequester: FocusRequester?,
    onPick: (ChannelGroup, fromOk: Boolean) -> Unit,
    onSearch: () -> Unit,
    onMore: () -> Unit,
    onDown: () -> Unit,
    modifier: Modifier = Modifier
) {
    // My Channels, Recent, then this country's groups (the special lists stay out of the way).
    val shown = remember(groups) {
        val fav = groups.firstOrNull { it.id == ChannelGroup.FAVORITES }
        val recent = groups.firstOrNull { it.id == ChannelGroup.RECENT }
        val all = groups.firstOrNull { it.id == ChannelGroup.ALL }
        listOfNotNull(fav, recent) + groups.filter { !it.special } + listOfNotNull(all)
    }
    data class Pill(val key: String, val label: String, val group: ChannelGroup?)
    val pills = remember(shown) {
        listOf(Pill("search", "🔍  Search", null)) +
            shown.map { g ->
                val label = when (g.id) {
                    ChannelGroup.FAVORITES -> "★  My Channels"
                    ChannelGroup.RECENT -> "Recent"
                    ChannelGroup.ALL -> "All channels"
                    else -> g.title
                }
                Pill(g.id, label, g)
            } + Pill("more", "More…", null)
    }
    val selectedIndex = pills.indexOfFirst { it.key == selectedId }.let { if (it < 0) 1 else it }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (selectedIndex - 2).coerceAtLeast(0))
    val scope = rememberCoroutineScope()
    var dwell by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(selectedIndex) {
        // Keep the category showing in view (e.g. after a number jump changed it).
        val visible = listState.layoutInfo.visibleItemsInfo.map { it.index }
        if (selectedIndex !in visible) runCatching { listState.scrollToItem((selectedIndex - 2).coerceAtLeast(0)) }
    }
    LazyRow(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        itemsIndexed(pills, key = { _, p -> p.key }) { i, p ->
            var focused by remember { mutableStateOf(false) }
            val selected = p.key == selectedId
            val shape = RoundedCornerShape(50)
            Box(
                modifier = Modifier
                    .then(if (i == selectedIndex) Modifier.focusRequester(focusRequester) else Modifier)
                    .focusProperties {
                        down = FocusRequester.Cancel // handled below (back into the guide)
                        if (upRequester != null) up = upRequester
                        if (i == 0) left = FocusRequester.Cancel
                        if (i == pills.lastIndex) right = FocusRequester.Cancel
                    }
                    .onPreviewKeyEvent { e ->
                        if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionDown) { onDown(); true } else false
                    }
                    .onFocusChanged {
                        focused = it.isFocused
                        if (it.isFocused) {
                            dwell?.cancel()
                            val g = p.group
                            // Moving across: the guide follows after a short pause (locked groups
                            // wait for OK, which asks for the PIN).
                            if (g != null && !g.locked && g.id != selectedId) {
                                dwell = scope.launch { delay(450); onPick(g, false) }
                            }
                        }
                    }
                    .clip(shape)
                    .background(
                        when {
                            focused -> Color.White
                            selected -> Color(0xFF2E3035)
                            else -> Color.Transparent
                        }
                    )
                    .border(
                        if (focused || selected) 0.dp else 1.dp,
                        if (focused || selected) Color.Transparent else Color.White.copy(alpha = 0.18f),
                        shape
                    )
                    .combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            dwell?.cancel()
                            when {
                                p.key == "search" -> onSearch()
                                p.key == "more" -> onMore()
                                p.group != null -> onPick(p.group, true)
                            }
                        }
                    )
                    .padding(horizontal = 18.dp, vertical = 9.dp)
            ) {
                LiveText(
                    p.label,
                    color = if (focused) Color(0xFF0B0C0E) else if (selected) Color.White else Color(0xFFC9CCD2),
                    size = 17.sp,
                    weight = if (focused || selected) FontWeight.Bold else FontWeight.SemiBold
                )
            }
        }
    }
}

/**
 * NxS guide: what the buttons do, at the bottom. Small and quiet (no bar behind it): the keys in
 * thin outlined capsules, the words in soft grey.
 */
@Composable
internal fun NxsGuideHintBar(
    modifier: Modifier = Modifier,
    items: List<Pair<String, String>> = listOf(
        "OK" to "Watch", "◀" to "Groups", "▶" to "Later", "Hold OK" to "Options", "0–9" to "Channel"
    )
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(30.dp)
            .padding(start = 50.dp, end = 50.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        items.forEach { (k, v) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(5.dp))
                        .padding(horizontal = 6.dp, vertical = 1.dp)
                ) { LiveText(k, color = Color(0xFFAEAEB2), size = 11.sp, weight = FontWeight.SemiBold) }
                Spacer(Modifier.width(6.dp))
                LiveText(v, color = Color(0xFF8E8E93), size = 12.sp)
            }
        }
    }
}

/**
 * NxS simple guide: OK on a show that's on later. Four big, plain choices; Back closes it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun NxsShowOptionsDialog(
    kicker: String,
    title: String,
    whenText: String,
    reminderSet: Boolean,
    recordLabel: String?,
    channelNumber: String,
    isFavorite: Boolean,
    onDismiss: () -> Unit,
    onRemind: () -> Unit,
    onRecord: (() -> Unit)?,
    onWatchNow: () -> Unit,
    onFavorite: () -> Unit
) {
    val first = remember { FocusRequester() }
    LiveDialog(onDismiss = onDismiss, width = 620.dp) {
        LiveText(kicker, color = Color(0xFFF5C451), size = 15.sp, weight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        LiveText(title, size = 30.sp, weight = FontWeight.ExtraBold, maxLines = 2)
        Spacer(Modifier.height(4.dp))
        LiveText(whenText, color = Color(0xFFC9CCD2), size = 18.sp)
        Spacer(Modifier.height(20.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BigChoice(if (reminderSet) "🔔  Remove the reminder" else "🔔  Remind me when it starts", Modifier.focusRequester(first), onRemind)
            if (onRecord != null) BigChoice("●  " + (if (recordLabel == null || recordLabel == "Record") "Record it" else recordLabel), Modifier, onRecord)
            BigChoice("▶  Watch channel $channelNumber now", Modifier, onWatchNow)
            BigChoice(if (isFavorite) "★  Take channel $channelNumber off My Channels" else "★  Add channel $channelNumber to My Channels", Modifier, onFavorite)
        }
        Spacer(Modifier.height(14.dp))
        LiveText("BACK closes this", color = Color(0xFF9B9FA5), size = 15.sp)
    }
    LaunchedEffect(Unit) {
        delay(60)
        runCatching { first.requestFocus() }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BigChoice(label: String, modifier: Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(if (focused) Color.White else Color(0xFF2E3035))
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 20.dp, vertical = 15.dp)
    ) {
        LiveText(
            label,
            color = if (focused) Color(0xFF0B0C0E) else Color.White,
            size = 20.sp,
            weight = if (focused) FontWeight.ExtraBold else FontWeight.SemiBold
        )
    }
}

/**
 * NxS guide: "More…": every group in a plain list (with how many channels each has), plus the
 * Country choice at the top when the playlist names its groups by country.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun NxsGroupsDialog(
    groups: List<ChannelGroup>,
    selectedId: String?,
    countryLabel: String?,
    onCountry: () -> Unit,
    onDismiss: () -> Unit,
    onPick: (ChannelGroup) -> Unit
) {
    val list = remember(groups) { groups.filter { it.id != ChannelGroup.SEARCH } }
    val start = list.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)
    val first = remember { FocusRequester() }
    val state = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = (start - 2).coerceAtLeast(0))
    LiveDialog(onDismiss = onDismiss, width = 560.dp) {
        LiveText("All categories", size = 26.sp, weight = FontWeight.ExtraBold)
        Spacer(Modifier.height(12.dp))
        if (countryLabel != null) {
            BigChoice("🌎  Country: $countryLabel  ▾", Modifier, onCountry)
            Spacer(Modifier.height(10.dp))
        }
        androidx.compose.foundation.lazy.LazyColumn(
            state = state,
            modifier = Modifier.height(420.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            itemsIndexed(list, key = { _, g -> g.id }) { i, g ->
                val label = when (g.id) {
                    ChannelGroup.FAVORITES -> "★  My Channels"
                    ChannelGroup.RECENT -> "Recent"
                    ChannelGroup.ALL -> "All channels"
                    else -> g.title
                } + (if (g.locked) "  🔒" else "") + (if (g.id == selectedId) "  ✓" else "")
                BigChoice(
                    label + if (g.count > 0) "   (${g.count})" else "",
                    if (i == start) Modifier.focusRequester(first) else Modifier
                ) { onPick(g) }
            }
        }
    }
    LaunchedEffect(Unit) {
        delay(80)
        runCatching { first.requestFocus() }
    }
}
