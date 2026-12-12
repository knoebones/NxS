package com.nuvio.tv.livetv.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.tv.livetv.data.CatchupUrlBuilder
import com.nuvio.tv.livetv.model.ChannelGroup
import com.nuvio.tv.livetv.model.EpgProgram
import com.nuvio.tv.livetv.model.LiveChannel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val SLOT_MS = 30 * 60_000L
private const val SPAN_MS = 2 * SLOT_MS // one hour across: wide cards for long IPTV titles
private val ROW_H = 57.dp
private val CHANNEL_W = 312.dp
private val SIDE = 48.dp

private fun floorSlot(ms: Long): Long = ms - Math.floorMod(ms, SLOT_MS)

/** One piece of a channel's row in the window: a listed show, or a stretch with nothing listed. */
private data class Seg(val start: Long, val stop: Long, val program: EpgProgram?)

/** The shows (and gaps) of [programs] (sorted) across [from]..[to], in order, with no holes. */
private fun segments(programs: List<EpgProgram>, from: Long, to: Long): List<Seg> {
    val out = ArrayList<Seg>()
    var t = from
    for (p in programs) {
        if (p.stopMs <= t) continue
        if (p.startMs >= to) break
        if (p.startMs > t) out += Seg(t, p.startMs, null)
        out += Seg(maxOf(p.startMs, t), p.stopMs, p)
        t = p.stopMs
        if (t >= to) break
    }
    if (t < to) out += Seg(t, to, null)
    return out
}

/** The show (or unlisted half hour) at [time] on a channel. */
private fun blockAt(programs: List<EpgProgram>, time: Long): Seg {
    programs.firstOrNull { time >= it.startMs && time < it.stopMs }?.let { return Seg(it.startMs, it.stopMs, it) }
    var start = floorSlot(time)
    var stop = start + SLOT_MS
    programs.forEach { p ->
        if (p.stopMs in (start + 1)..time) start = p.stopMs
        if (p.startMs in (time + 1) until stop) stop = p.startMs
    }
    return Seg(start, stop, null)
}

/**
 * NxS Live TV guide ("Option A"): built like TiviMate, dressed like a cable box.
 *
 * Top: the show you're on (channel, LIVE, times, title, a line of story, progress) and the channel
 * you're watching, small, in the corner. Then the group you're in with Groups / Search and the
 * tools, the hour across, and big rows: number, logo and name, and the shows as wide cards.
 *
 * ▲▼ channels (held: fast; CH+/− a page) · ▶ later · ◀ earlier, and from what's on now the
 * Groups panel · OK: watch / a later show's choices / catch-up · hold OK: the channel's options ·
 * Back: back to now, then leave · 0–9: a channel number · Search: search channels.
 * (◀ goes into earlier shows only on channels with catch-up; elsewhere it opens Groups.)
 */
@Composable
internal fun NxsGuide(
    channels: List<LiveChannel>,
    programsFor: (LiveChannel) -> List<EpgProgram>,
    channelName: (LiveChannel) -> String,
    now: Long,
    row: Int,
    onRow: (Int) -> Unit,
    groups: List<ChannelGroup>,
    selectedGroupId: String?,
    countryLabel: String?,
    favorites: Set<String>,
    playingKey: String?,
    playingLabel: String?,
    buffering: Boolean,
    playbackError: String?,
    use24h: Boolean,
    showNumbers: Boolean,
    emptyTitle: String?,
    emptyBody: String?,
    gridFocus: FocusRequester,
    gearFocus: FocusRequester,
    onPreviewBounds: (Rect?) -> Unit,
    onWatch: (LiveChannel) -> Unit,
    onLater: (LiveChannel, EpgProgram) -> Unit,
    onEarlier: (LiveChannel, EpgProgram) -> Unit,
    onMenu: (LiveChannel, EpgProgram?) -> Unit,
    onDigit: (Int) -> Unit,
    onPickGroup: (ChannelGroup) -> Unit,
    onGroupMenu: (ChannelGroup) -> Unit,
    onSearch: () -> Unit,
    onCountry: () -> Unit,
    onGear: () -> Unit,
    onRecordings: () -> Unit,
    onMultiview: () -> Unit,
    onLastChannel: () -> Unit,
    groupsOpen: Boolean,
    onGroupsOpen: (Boolean) -> Unit
) {
    var windowStart by remember { mutableLongStateOf(floorSlot(now)) }
    var focusTime by remember { mutableLongStateOf(now) }
    var gridFocused by remember { mutableStateOf(false) }
    var okDownAt by remember { mutableLongStateOf(0L) }
    var okHandled by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val safeRow = row.coerceIn(0, (channels.size - 1).coerceAtLeast(0))
    val channel = channels.getOrNull(safeRow)
    val rawPrograms = channel?.let(programsFor).orEmpty()
    val programs = remember(rawPrograms) { rawPrograms.sortedBy { it.startMs } }
    // The show under the cursor (with the cursor elsewhere: what's on now on that channel).
    val focus = blockAt(programs, if (gridFocused) focusTime.coerceAtLeast(windowStart) else now)
    val groupName = groups.firstOrNull { it.id == selectedGroupId }?.let { groupLabel(it) } ?: ""

    // While you haven't moved off "now", the cursor and the window follow the clock.
    LaunchedEffect(now) {
        val atNow = focusTime <= now + 60_000L
        if (atNow) focusTime = now
        if (atNow && windowStart != floorSlot(now)) windowStart = floorSlot(now)
    }
    // The selected channel stays on screen with a row of room above and below: one step glides,
    // a jump (held key, a page, a number) goes straight there.
    LaunchedEffect(safeRow, channels.size) {
        val layout = listState.layoutInfo
        val info = layout.visibleItemsInfo
        if (info.isEmpty()) { runCatching { listState.scrollToItem((safeRow - 1).coerceAtLeast(0)) }; return@LaunchedEffect }
        val first = listState.firstVisibleItemIndex
        val fully = info.count { it.offset >= 0 && it.offset + it.size <= layout.viewportEndOffset }.coerceAtLeast(3)
        val last = first + fully - 1
        val target = when {
            safeRow < first + 1 -> (safeRow - 1).coerceAtLeast(0)
            safeRow > last - 1 -> (safeRow - fully + 2).coerceAtLeast(0)
            else -> return@LaunchedEffect
        }
        val rowPx = with(density) { ROW_H.toPx() }
        if (kotlin.math.abs(target - first) == 1 && listState.firstVisibleItemScrollOffset == 0) {
            runCatching { listState.animateScrollBy((target - first) * rowPx, tween(110)) }
        } else {
            runCatching { listState.scrollToItem(target) }
        }
    }

    fun showTime(t: Long) {
        focusTime = t
        if (t < windowStart) windowStart = floorSlot(t)
        if (t >= windowStart + SPAN_MS) windowStart = floorSlot(t) - SLOT_MS
    }
    fun backToNow(): Boolean {
        val atNow = windowStart == floorSlot(now) && focus.start <= now && focus.stop > now
        if (atNow) return false
        windowStart = floorSlot(now)
        focusTime = now
        return true
    }
    fun activate() {
        val ch = channel ?: return
        val p = focus.program
        when {
            p == null || (now >= p.startMs && now < p.stopMs) -> onWatch(ch)
            p.startMs > now -> onLater(ch, p)
            CatchupUrlBuilder.isAvailable(ch, p, now) -> onEarlier(ch, p)
            else -> onWatch(ch)
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            // -------------------------------------------------------------- the show you're on
            Row(
                modifier = Modifier.fillMaxWidth().height(150.dp).padding(start = SIDE, end = SIDE, top = 4.dp),
                verticalAlignment = Alignment.Top
            ) {
                Column(Modifier.weight(1f).padding(end = 28.dp)) {
                    if (channel != null) {
                        val p = focus.program
                        val live = focus.start <= now && focus.stop > now
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ChannelLogo(channel.logo, size = 24.dp, backup = channel.logoBackup)
                            Spacer(Modifier.width(10.dp))
                            LiveText(
                                (if (showNumbers) "${channel.number} · " else "") + channelName(channel),
                                size = 15.sp, weight = FontWeight.Bold, color = Color(0xFF9B9FA5),
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(Modifier.width(10.dp))
                            when {
                                live -> LiveText("● LIVE", size = 15.sp, weight = FontWeight.ExtraBold, color = Color(0xFFFF453A))
                                focus.start > now -> LiveText("LATER", size = 15.sp, weight = FontWeight.ExtraBold, color = Color(0xFFF5C451))
                                else -> LiveText("EARLIER", size = 15.sp, weight = FontWeight.ExtraBold, color = Color(0xFF9B9FA5))
                            }
                            Spacer(Modifier.width(10.dp))
                            val times = buildString {
                                append(formatRange(focus.start, focus.stop, use24h))
                                when {
                                    p == null -> append(" · No guide info")
                                    live -> append(" · ${minutesText(focus.stop - now)} left")
                                    focus.start > now -> append(" · in ${minutesText(focus.start - now)}")
                                    CatchupUrlBuilder.isAvailable(channel, p, now) -> append(" · OK plays it from the start")
                                }
                            }
                            LiveText(times, size = 15.sp, weight = FontWeight.SemiBold, color = Color(0xFF9B9FA5))
                        }
                        Spacer(Modifier.height(8.dp))
                        LiveText(
                            p?.title?.ifBlank { null } ?: channelName(channel),
                            size = 30.sp, weight = FontWeight.ExtraBold, color = Color.White
                        )
                        Spacer(Modifier.height(6.dp))
                        LiveText(
                            p?.description?.ifBlank { null } ?: if (p == null) "Your provider's guide has nothing listed for this time" else " ",
                            size = 16.sp, color = Color(0xFFAEAEB2)
                        )
                        if (live && p != null) {
                            Spacer(Modifier.height(10.dp))
                            ProgressBar(((now - p.startMs).toFloat() / (p.stopMs - p.startMs).coerceAtLeast(1)).coerceIn(0f, 1f), Modifier.width(380.dp))
                        }
                    }
                }
                // The channel you're watching keeps playing here (the Live TV screen draws the
                // video over this spot).
                Box(
                    modifier = Modifier
                        .size(width = 256.dp, height = 144.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF111215))
                ) {
                    Box(Modifier.fillMaxSize().onGloballyPositioned { onPreviewBounds(it.boundsInRoot()) })
                    DisposableEffect(Unit) { onDispose { onPreviewBounds(null) } }
                    val overlay = when {
                        playingKey == null -> "OK on a channel to watch"
                        playbackError != null -> "Reconnecting…"
                        buffering -> "Loading…"
                        else -> null
                    }
                    overlay?.let { LiveText(it, modifier = Modifier.align(Alignment.Center), color = Color(0xFFC9CCD2), size = 14.sp) }
                    if (playingKey != null && playingLabel != null) {
                        LiveText(
                            playingLabel,
                            modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
                                .clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.65f))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            size = 12.sp, weight = FontWeight.Bold, color = Color.White
                        )
                    }
                }
            }

            // -------------------------------------------------------------- group line + tools
            Row(
                modifier = Modifier.fillMaxWidth().height(46.dp).padding(start = SIDE, end = SIDE),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NxsChipButton("◀  Groups", onClick = { onGroupsOpen(true) }, downTo = gridFocus)
                Spacer(Modifier.width(14.dp))
                LiveText(groupName, size = 20.sp, weight = FontWeight.ExtraBold, color = Color.White)
                Spacer(Modifier.width(10.dp))
                LiveText(
                    "· ${"%,d".format(channels.size)} ${if (channels.size == 1) "channel" else "channels"}" + (countryLabel?.let { " · $it" } ?: ""),
                    size = 15.sp, color = Color(0xFF8E8E93)
                )
                Spacer(Modifier.weight(1f))
                NxsChipButton("🔍  Search", onClick = onSearch, downTo = gridFocus)
                Spacer(Modifier.width(8.dp))
                GuideMultiviewButton(onOpen = onMultiview, onDown = { runCatching { gridFocus.requestFocus() } })
                Spacer(Modifier.width(6.dp))
                GuideRecordingsButton(onOpen = onRecordings, onDown = { runCatching { gridFocus.requestFocus() } })
                Spacer(Modifier.width(6.dp))
                GuideGearButton(Modifier.focusRequester(gearFocus), onOpen = onGear, onDown = { runCatching { gridFocus.requestFocus() } })
            }

            // -------------------------------------------------------------- the hour across
            Row(
                modifier = Modifier.fillMaxWidth().height(30.dp).padding(start = SIDE, end = SIDE),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiveText(dayLabel(windowStart, now), modifier = Modifier.width(CHANNEL_W), size = 15.sp, weight = FontWeight.Bold, color = Color(0xFF8E8E93))
                BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                    val w = maxWidth
                    for (i in 0 until (SPAN_MS / SLOT_MS).toInt()) {
                        LiveText(
                            formatClock(windowStart + i * SLOT_MS, use24h),
                            modifier = Modifier.offset(x = w * (i * SLOT_MS.toFloat() / SPAN_MS) + 12.dp).align(Alignment.CenterStart),
                            size = 15.sp, weight = FontWeight.SemiBold, color = Color(0xFF8E8E93)
                        )
                    }
                    if (now in windowStart until windowStart + SPAN_MS) {
                        val x = w * ((now - windowStart).toFloat() / SPAN_MS)
                        Box(
                            Modifier.offset(x = x - 22.dp).align(Alignment.CenterStart)
                                .clip(RoundedCornerShape(6.dp)).background(Color(0xFFFF3B30))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) { LiveText(formatClock(now, use24h), size = 12.sp, weight = FontWeight.ExtraBold, color = Color.White) }
                    }
                }
            }

            // -------------------------------------------------------------- the grid
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(start = SIDE, end = SIDE, top = 4.dp)
                    .focusRequester(gridFocus)
                    .onFocusChanged { gridFocused = it.isFocused }
                    .onPreviewKeyEvent { e ->
                        val native = e.nativeKeyEvent
                        val isOk = e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter
                        if (isOk) {
                            when (e.type) {
                                KeyEventType.KeyDown -> {
                                    if (native.repeatCount == 0) {
                                        okDownAt = native.eventTime
                                        okHandled = false
                                    } else if (!okHandled && native.eventTime - okDownAt >= 550) {
                                        // Held: the channel's options, straight away (not on release).
                                        okHandled = true
                                        channel?.let { onMenu(it, focus.program) }
                                    }
                                }
                                KeyEventType.KeyUp -> {
                                    if (!okHandled && okDownAt != 0L) activate()
                                    okDownAt = 0L
                                    okHandled = false
                                }
                                else -> Unit
                            }
                            return@onPreviewKeyEvent true
                        }
                        if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        val code = native.keyCode
                        val held = native.repeatCount > 0
                        when {
                            e.key == Key.DirectionUp -> {
                                if (safeRow > 0) onRow(safeRow - 1)
                                else if (!held) runCatching { gearFocus.requestFocus() }
                                true
                            }
                            e.key == Key.DirectionDown -> { if (safeRow < channels.lastIndex) onRow(safeRow + 1); true }
                            e.key == Key.ChannelUp || e.key == Key.PageUp -> { onRow((safeRow - 6).coerceAtLeast(0)); true }
                            e.key == Key.ChannelDown || e.key == Key.PageDown -> { onRow((safeRow + 6).coerceAtMost(channels.lastIndex.coerceAtLeast(0))); true }
                            e.key == Key.DirectionRight -> {
                                val next = focus.stop
                                if (next < floorSlot(now) + 24 * 3_600_000L) showTime(next)
                                true
                            }
                            e.key == Key.DirectionLeft -> {
                                val ch = channel
                                val keepsDays = ch?.catchup?.days ?: 0
                                val earliest = if (keepsDays > 0) floorSlot(now) - keepsDays * 24L * 3_600_000L else now
                                val prev = focus.start - 1
                                when {
                                    // Later shows: back towards now.
                                    focus.start > now -> showTime(maxOf(blockAt(programs, prev).start, now))
                                    // Channels that keep earlier shows (catch-up): on into them.
                                    keepsDays > 0 && prev >= earliest -> showTime(maxOf(blockAt(programs, prev).start, earliest))
                                    // Otherwise (and at the earliest): the Groups panel.
                                    !held -> onGroupsOpen(true)
                                }
                                true
                            }
                            e.key == Key.Back -> backToNow()
                            e.key == Key.Menu || e.key == Key.Info -> { channel?.let { onMenu(it, focus.program) }; true }
                            e.key == Key.Search -> { onSearch(); true }
                            code in android.view.KeyEvent.KEYCODE_0..android.view.KeyEvent.KEYCODE_9 -> {
                                onDigit(code - android.view.KeyEvent.KEYCODE_0); true
                            }
                            code == android.view.KeyEvent.KEYCODE_LAST_CHANNEL -> { onLastChannel(); true }
                            else -> false
                        }
                    }
                    .focusable()
            ) {
                if (channels.isEmpty()) {
                    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        LiveText(emptyTitle ?: "No channels here", size = 24.sp, weight = FontWeight.Bold)
                        emptyBody?.let { Spacer(Modifier.height(8.dp)); LiveText(it, size = 16.sp, color = Color(0xFFC9CCD2), maxLines = 3) }
                    }
                } else {
                    LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), userScrollEnabled = false) {
                        itemsIndexed(channels, key = { _, c -> c.key }) { index, ch ->
                            GridRow(
                                channel = ch,
                                name = channelName(ch),
                                programs = programsFor(ch),
                                windowStart = windowStart,
                                now = now,
                                showNumber = showNumbers,
                                favorite = ch.key in favorites,
                                playing = ch.key == playingKey,
                                focusedSeg = if (index == safeRow && gridFocused) focus else null,
                                rowSelected = index == safeRow
                            )
                        }
                    }
                }
            }
            NxsGuideHintBar()
        }

        // ------------------------------------------------------------------ Groups panel
        if (groupsOpen) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)))
        AnimatedVisibility(
            visible = groupsOpen,
            enter = slideInHorizontally(tween(180)) { -it / 3 } + fadeIn(tween(140)),
            exit = slideOutHorizontally(tween(140)) { -it / 3 } + fadeOut(tween(120))
        ) {
            NxsGroupsPanel(
                groups = groups,
                selectedId = selectedGroupId,
                countryLabel = countryLabel,
                onSearch = { onGroupsOpen(false); onSearch() },
                onCountry = onCountry,
                onPick = { g ->
                    onGroupsOpen(false)
                    onPickGroup(g)
                    showTime(now)
                    scope.launch { delay(60); runCatching { gridFocus.requestFocus() } }
                },
                onMenu = onGroupMenu,
                onClose = {
                    onGroupsOpen(false)
                    scope.launch { delay(30); runCatching { gridFocus.requestFocus() } }
                }
            )
        }
    }
}

/** NxS: a small pill button (Groups, Search) in the guide's tool line. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NxsChipButton(label: String, onClick: () -> Unit, downTo: FocusRequester) {
    var focused by remember { mutableStateOf(false) }
    val bg by animateColorAsState(if (focused) Color.White else Color(0xFF2C2C2E), tween(110), label = "chip")
    Box(
        modifier = Modifier
            .focusProperties { down = downTo }
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(50))
            .background(bg)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        LiveText(label, size = 14.sp, weight = FontWeight.Bold, color = if (focused) Color(0xFF0B0C0E) else Color.White)
    }
}

private fun groupLabel(g: ChannelGroup): String = when (g.id) {
    ChannelGroup.FAVORITES -> "Favorites"
    ChannelGroup.RECENT -> "Recently watched"
    ChannelGroup.ALL -> "All channels"
    ChannelGroup.SEARCH -> "Search results"
    else -> g.title
}

/**
 * NxS: the Groups panel, over the left of the guide. Search and Country at the top, then
 * Recently watched, Favorites and All channels, then the groups (each with its channel count).
 * ▲▼ groups · OK open · ▶ or Back close · hold OK: hide, lock, rename.
 */
@Composable
internal fun NxsGroupsPanel(
    groups: List<ChannelGroup>,
    selectedId: String?,
    countryLabel: String?,
    onSearch: () -> Unit,
    onCountry: () -> Unit,
    onPick: (ChannelGroup) -> Unit,
    onMenu: (ChannelGroup) -> Unit,
    onClose: () -> Unit
) {
    val specials = remember(groups) {
        listOfNotNull(
            groups.firstOrNull { it.id == ChannelGroup.RECENT },
            groups.firstOrNull { it.id == ChannelGroup.FAVORITES },
            groups.firstOrNull { it.id == ChannelGroup.ALL }
        )
    }
    val normal = remember(groups) { groups.filter { !it.special } }
    val all = specials + normal
    val startIndex = all.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)
    val selectedFocus = remember { FocusRequester() }
    // The list starts with the open group in view (3 rows sit above the groups).
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (startIndex + 3 - 4).coerceAtLeast(0))
    LaunchedEffect(Unit) {
        repeat(8) {
            delay(30)
            if (runCatching { selectedFocus.requestFocus() }.isSuccess) return@LaunchedEffect
        }
    }
    Box(
        modifier = Modifier
            .padding(start = 32.dp, top = 8.dp, bottom = 52.dp)
            .width(340.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF121214))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
            .onPreviewKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown && (e.key == Key.Back || e.key == Key.DirectionRight)) { onClose(); true }
                else if (e.type == KeyEventType.KeyUp && (e.key == Key.Back || e.key == Key.DirectionRight)) true
                else false
            }
            .focusProperties { onExit = { cancelFocusChange() } }
            .focusGroup()
            .padding(horizontal = 14.dp, vertical = 16.dp)
    ) {
        LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            item(key = "search") { PanelRow("🔍", "Search channels", null, selected = false, onClick = onSearch) }
            if (countryLabel != null) item(key = "country") { PanelRow("🌎", "Country", "$countryLabel ▾", selected = false, onClick = onCountry) }
            item(key = "gap1") { Spacer(Modifier.height(6.dp)) }
            itemsIndexed(all, key = { _, g -> g.id }) { i, g ->
                Column {
                    if (i == specials.size && specials.isNotEmpty()) {
                        Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp).height(1.dp).background(Color.White.copy(alpha = 0.08f)))
                    }
                    val icon = when (g.id) {
                        ChannelGroup.RECENT -> "⟲"
                        ChannelGroup.FAVORITES -> "★"
                        ChannelGroup.ALL -> "▦"
                        else -> null
                    }
                    PanelRow(
                        icon = icon,
                        title = groupLabel(g) + if (g.locked) "  🔒" else "",
                        trailing = if (g.count > 0) "%,d".format(g.count) else null,
                        selected = g.id == selectedId,
                        modifier = if (i == startIndex) Modifier.focusRequester(selectedFocus) else Modifier,
                        onClick = { onPick(g) },
                        onLongClick = { onMenu(g) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PanelRow(
    icon: String?,
    title: String,
    trailing: String?,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    var focused by remember { mutableStateOf(false) }
    val bg by animateColorAsState(
        when {
            focused -> Color(0xFFF5F5F7)
            selected -> Color(0xFF2C2C2E)
            else -> Color.Transparent
        }, tween(110), label = "panelRow"
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .onFocusChanged { focused = it.isFocused }
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            LiveText(icon, size = 15.sp, color = if (icon == "★") Color(0xFFFFD60A) else if (focused) Color(0xFF3A3A3C) else Color(0xFF8E8E93), modifier = Modifier.width(26.dp))
        }
        LiveText(
            title,
            modifier = Modifier.weight(1f),
            size = 16.sp,
            weight = if (focused) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = if (focused) Color(0xFF0B0C0E) else Color(0xFFE5E5EA),
            marquee = focused
        )
        if (trailing != null) LiveText(trailing, size = 13.sp, color = if (focused) Color(0xFF3A3A3C) else Color(0xFF636366))
    }
}

@Composable
private fun GridRow(
    channel: LiveChannel,
    name: String,
    programs: List<EpgProgram>,
    windowStart: Long,
    now: Long,
    showNumber: Boolean,
    favorite: Boolean,
    playing: Boolean,
    focusedSeg: Seg?,
    rowSelected: Boolean
) {
    val sorted = remember(programs) { programs.sortedBy { it.startMs } }
    Row(Modifier.fillMaxWidth().height(ROW_H).padding(vertical = 2.5.dp)) {
        // Channel: number, logo, name.
        Row(
            modifier = Modifier
                .width(CHANNEL_W - 8.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(9.dp))
                .background(if (rowSelected) Color(0xFF2C2C2E) else Color(0xFF1C1C1E))
                .then(if (playing) Modifier.border(2.dp, Color(0xFFFF3B30), RoundedCornerShape(9.dp)) else Modifier)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showNumber) {
                LiveText(channel.number.toString(), modifier = Modifier.width(54.dp), size = 16.sp, weight = FontWeight.Bold, color = Color(0xFF8E8E93))
            }
            Box(Modifier.size(width = 46.dp, height = 30.dp), contentAlignment = Alignment.Center) {
                ChannelLogo(channel.logo, size = 30.dp, backup = channel.logoBackup)
            }
            Spacer(Modifier.width(12.dp))
            LiveText(name, modifier = Modifier.weight(1f), size = 16.sp, weight = FontWeight.SemiBold, color = Color.White, marquee = rowSelected)
            if (favorite) LiveText("★", size = 14.sp, color = Color(0xFFFFD60A))
        }
        Spacer(Modifier.width(8.dp))
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
            val w = maxWidth
            val to = windowStart + SPAN_MS
            fun xOf(t: Long): Dp = w * ((t.coerceIn(windowStart, to) - windowStart).toFloat() / SPAN_MS)
            segments(sorted, windowStart, to).forEach { s ->
                val x = xOf(s.start)
                val width = xOf(s.stop) - x
                if (width < 2.dp) return@forEach
                val focused = focusedSeg != null && focusedSeg.start < s.stop && focusedSeg.stop > s.start && focusedSeg.program == s.program
                val live = s.start <= now && s.stop > now
                val past = s.stop <= now
                val bg = when {
                    focused -> Color(0xFFF5F5F7)
                    s.program == null -> Color(0xFF161618)
                    live -> Color(0xFF2C2C2E)
                    else -> Color(0xFF1C1C1E)
                }
                val text = when {
                    focused -> Color.Black
                    s.program == null || past -> Color(0xFF8E8E93)
                    live -> Color.White
                    else -> Color(0xFFAEAEB2)
                }
                Box(
                    modifier = Modifier
                        .offset(x = x)
                        .width(width)
                        .fillMaxHeight()
                        .padding(end = 5.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(bg)
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (width > 40.dp) {
                        val title = s.program?.title?.ifBlank { null } ?: if (programs.isEmpty()) name else "No information"
                        LiveText(
                            (if (s.program != null && s.program.startMs < windowStart) "‹ " else "") + title,
                            size = 16.sp,
                            weight = if (focused || live) FontWeight.Bold else FontWeight.Medium,
                            color = text,
                            marquee = focused
                        )
                    }
                    if (live && s.program != null) {
                        val f = ((now - s.program.startMs).toFloat() / (s.program.stopMs - s.program.startMs).coerceAtLeast(1)).coerceIn(0f, 1f)
                        Box(
                            Modifier.align(Alignment.BottomStart).padding(bottom = 7.dp).fillMaxWidth().height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (focused) Color.Black.copy(alpha = 0.15f) else Color.White.copy(alpha = 0.15f))
                        ) {
                            Box(Modifier.fillMaxWidth(f).fillMaxHeight().background(if (focused) Color.Black else Color.White))
                        }
                    }
                }
            }
            if (now in windowStart until to) {
                Box(Modifier.offset(x = xOf(now) - 1.dp).width(2.dp).fillMaxHeight().background(Color(0xFFFF3B30)))
            }
        }
    }
}

private fun minutesText(ms: Long): String {
    val m = (ms / 60_000L).coerceAtLeast(1)
    return if (m >= 60) "${m / 60} hr ${m % 60} min" else "$m min"
}

private fun dayLabel(t: Long, now: Long): String {
    val zone = java.time.ZoneId.systemDefault()
    val d = java.time.Instant.ofEpochMilli(t).atZone(zone).toLocalDate()
    val today = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return when (d) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        today.minusDays(1) -> "Yesterday"
        else -> d.format(java.time.format.DateTimeFormatter.ofPattern("EEE, MMM d"))
    }
}

/**
 * NxS, while watching: the channel list (like TiviMate). OK opens it over the left of the picture,
 * on the channel you're watching. ▲▼ channels (held: fast) · OK switches to it (OK on the one
 * you're watching closes the list) · ◀ the Groups panel · ▶ or Back closes. It closes by itself
 * after a while without a press.
 */
@Composable
internal fun NxsWatchList(
    channels: List<LiveChannel>,
    programsFor: (LiveChannel) -> List<EpgProgram>,
    channelName: (LiveChannel) -> String,
    now: Long,
    playingKey: String?,
    groups: List<ChannelGroup>,
    selectedGroupId: String?,
    countryLabel: String?,
    showNumbers: Boolean,
    use24h: Boolean,
    onSwitch: (LiveChannel) -> Unit,
    onPickGroup: (ChannelGroup) -> Unit,
    onCountry: () -> Unit,
    onSearch: () -> Unit,
    onClose: () -> Unit
) {
    val listFocus = remember { FocusRequester() }
    var index by remember { mutableStateOf(channels.indexOfFirst { it.key == playingKey }.coerceAtLeast(0)) }
    var groupsMode by remember { mutableStateOf(false) }
    var lastPress by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (index - 3).coerceAtLeast(0))
    val density = LocalDensity.current
    // A new group: start at its top (or on the channel you're watching, if it's in there).
    LaunchedEffect(channels) {
        index = channels.indexOfFirst { it.key == playingKey }.coerceAtLeast(0).coerceAtMost((channels.size - 1).coerceAtLeast(0))
        runCatching { listState.scrollToItem((index - 3).coerceAtLeast(0)) }
    }
    LaunchedEffect(groupsMode) {
        if (!groupsMode) {
            repeat(6) { delay(30); if (runCatching { listFocus.requestFocus() }.isSuccess) return@LaunchedEffect }
        }
    }
    // Closes by itself after 12 seconds without a press.
    LaunchedEffect(lastPress) {
        delay(12_000)
        onClose()
    }
    LaunchedEffect(index) {
        val info = listState.layoutInfo.visibleItemsInfo
        if (info.isEmpty()) return@LaunchedEffect
        val first = listState.firstVisibleItemIndex
        val last = info.last().index
        val target = when {
            index < first + 1 -> (index - 1).coerceAtLeast(0)
            index > last - 1 -> (first + (index - (last - 1))).coerceAtLeast(0)
            else -> return@LaunchedEffect
        }
        if (kotlin.math.abs(target - first) == 1 && listState.firstVisibleItemScrollOffset == 0) {
            val px = with(density) { 66.dp.toPx() }
            runCatching { listState.animateScrollBy((target - first) * px, tween(110)) }
        } else runCatching { listState.scrollToItem(target) }
    }
    val focusedChannel = channels.getOrNull(index)
    val groupName = groups.firstOrNull { it.id == selectedGroupId }?.let { groupLabel(it) } ?: ""

    Box(Modifier.fillMaxSize()) {
        // Darkens the left of the picture behind the list.
        Box(
            Modifier.fillMaxHeight().width(if (groupsMode) 820.dp else 520.dp).background(
                androidx.compose.ui.graphics.Brush.horizontalGradient(
                    0f to Color.Black.copy(alpha = 0.92f), 0.72f to Color.Black.copy(alpha = 0.88f), 1f to Color.Transparent
                )
            )
        )
        if (groupsMode) {
            NxsGroupsPanel(
                groups = groups,
                selectedId = selectedGroupId,
                countryLabel = countryLabel,
                onSearch = { groupsMode = false; onSearch() },
                onCountry = onCountry,
                onPick = { g -> onPickGroup(g); groupsMode = false; lastPress = System.currentTimeMillis() },
                onMenu = { },
                onClose = { groupsMode = false; lastPress = System.currentTimeMillis() }
            )
        } else {
            Column(
                modifier = Modifier
                    .padding(start = 36.dp, top = 28.dp, bottom = 28.dp)
                    .width(440.dp)
                    .fillMaxHeight()
                    .focusRequester(listFocus)
                    .onPreviewKeyEvent { e ->
                        if (e.type == KeyEventType.KeyDown) lastPress = System.currentTimeMillis()
                        val isOk = e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter
                        if (isOk) {
                            if (e.type == KeyEventType.KeyUp) {
                                val ch = channels.getOrNull(index)
                                if (ch == null || ch.key == playingKey) onClose() else onSwitch(ch)
                            }
                            return@onPreviewKeyEvent true
                        }
                        if (e.type == KeyEventType.KeyUp && (e.key == Key.Back || e.key == Key.DirectionLeft || e.key == Key.DirectionRight)) return@onPreviewKeyEvent true
                        if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (e.key) {
                            Key.DirectionUp -> { if (index > 0) index-- ; true }
                            Key.DirectionDown -> { if (index < channels.lastIndex) index++ ; true }
                            Key.ChannelUp, Key.PageUp -> { index = (index - 7).coerceAtLeast(0); true }
                            Key.ChannelDown, Key.PageDown -> { index = (index + 7).coerceAtMost(channels.lastIndex.coerceAtLeast(0)); true }
                            Key.DirectionLeft -> { groupsMode = true; true }
                            Key.DirectionRight, Key.Back -> { onClose(); true }
                            else -> true
                        }
                    }
                    .focusable()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LiveText(groupName, size = 22.sp, weight = FontWeight.ExtraBold, color = Color.White, modifier = Modifier.weight(1f))
                    LiveText("◀ Groups", size = 14.sp, color = Color(0xFF8E8E93))
                }
                Spacer(Modifier.height(10.dp))
                LazyColumn(state = listState, modifier = Modifier.weight(1f), userScrollEnabled = false) {
                    itemsIndexed(channels, key = { _, c -> c.key }) { i, ch ->
                        val sel = i == index
                        val watching = ch.key == playingKey
                        val nowShow = programsFor(ch).firstOrNull { now >= it.startMs && now < it.stopMs }
                        val bg by animateColorAsState(
                            when {
                                sel -> Color(0xFFF5F5F7)
                                watching -> Color.White.copy(alpha = 0.10f)
                                else -> Color.Transparent
                            }, tween(100), label = "watchRow"
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(66.dp)
                                .padding(vertical = 3.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(bg)
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (showNumbers) LiveText(ch.number.toString(), modifier = Modifier.width(52.dp), size = 15.sp, weight = FontWeight.Bold, color = if (sel) Color(0xFF3A3A3C) else Color(0xFF8E8E93))
                            Box(Modifier.size(width = 44.dp, height = 30.dp), contentAlignment = Alignment.Center) {
                                ChannelLogo(ch.logo, size = 30.dp, backup = ch.logoBackup)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                LiveText(
                                    nowShow?.title?.ifBlank { null } ?: channelName(ch),
                                    size = 16.sp, weight = FontWeight.Bold,
                                    color = if (sel) Color.Black else Color.White, marquee = sel
                                )
                                LiveText(
                                    channelName(ch) + if (watching) " · watching" else "",
                                    size = 12.5.sp, color = if (sel) Color(0xFF3A3A3C) else Color(0xFF8E8E93)
                                )
                            }
                        }
                    }
                }
            }
            // What's on the channel you're on, with what's next.
            focusedChannel?.let { ch ->
                val list = programsFor(ch).sortedBy { it.startMs }
                val on = list.firstOrNull { now >= it.startMs && now < it.stopMs }
                val next = list.firstOrNull { it.startMs >= (on?.stopMs ?: now) }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 48.dp, bottom = 40.dp)
                        .width(700.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFF141416).copy(alpha = 0.9f))
                        .padding(horizontal = 26.dp, vertical = 20.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LiveText(
                            (if (showNumbers) "${ch.number} · " else "") + channelName(ch).uppercase(),
                            size = 13.sp, weight = FontWeight.Bold, color = Color(0xFF8E8E93), modifier = Modifier.weight(1f, fill = false)
                        )
                        if (on != null) { Spacer(Modifier.width(8.dp)); LiveText("● LIVE", size = 13.sp, weight = FontWeight.ExtraBold, color = Color(0xFFFF453A)) }
                    }
                    Spacer(Modifier.height(4.dp))
                    LiveText(on?.title?.ifBlank { null } ?: channelName(ch), size = 26.sp, weight = FontWeight.ExtraBold, color = Color.White)
                    Spacer(Modifier.height(4.dp))
                    LiveText(
                        buildString {
                            if (on != null) {
                                append(formatRange(on.startMs, on.stopMs, use24h))
                                append(" · ${minutesText(on.stopMs - now)} left")
                            } else append("No guide information")
                            if (next != null) append(" · Next: ${next.title}")
                        },
                        size = 15.sp, color = Color(0xFFAEAEB2)
                    )
                    Spacer(Modifier.height(10.dp))
                    LiveText(
                        if (ch.key == playingKey) "OK closes this list" else "OK switches to this channel",
                        size = 13.sp, color = Color(0xFF8E8E93)
                    )
                }
            }
        }
    }
}
