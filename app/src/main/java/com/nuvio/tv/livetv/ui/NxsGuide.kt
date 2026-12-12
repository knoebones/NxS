package com.nuvio.tv.livetv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.tv.livetv.data.CatchupUrlBuilder
import com.nuvio.tv.livetv.model.ChannelGroup
import com.nuvio.tv.livetv.model.EpgProgram
import com.nuvio.tv.livetv.model.LiveChannel

private const val SLOT_MS = 30 * 60_000L
private const val SPAN_MS = 3 * SLOT_MS
private val ROW_H = 66.dp
private val CHANNEL_W = 300.dp

private fun floorSlot(ms: Long): Long = ms - Math.floorMod(ms, SLOT_MS)

/** One piece of a channel's row in the window: a listed show, or a stretch with nothing listed. */
private data class Seg(val start: Long, val stop: Long, val program: EpgProgram?)

/** The shows (and gaps) of [programs] across [from]..[to], in order, with no holes. */
private fun segments(programs: List<EpgProgram>, from: Long, to: Long): List<Seg> {
    val out = ArrayList<Seg>()
    var t = from
    for (p in programs.sortedBy { it.startMs }) {
        if (p.stopMs <= t || p.stopMs <= from) continue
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
    // Nothing listed: the half hour around it, trimmed to the shows either side.
    var start = floorSlot(time)
    var stop = start + SLOT_MS
    programs.forEach { p ->
        if (p.stopMs in (start + 1)..time) start = p.stopMs
        if (p.startMs in (time + 1) until stop) stop = p.startMs
    }
    return Seg(start, stop, null)
}

/**
 * NxS: the TV guide, built new, laid out like a cable box's guide. At the top, what you're on
 * (big title, times, how long is left) with the picture you're watching beside it; below, the
 * categories; then the grid: channel number, logo and name, and an hour and a half of shows.
 *
 * Up / Down: channels. Left / Right: earlier / later shows. OK: what's on now plays full screen;
 * a later show offers Remind / Record / Watch the channel / My Channels; an earlier one plays
 * from catch-up when the channel has it. Hold OK (or Menu): the channel's options. Back: back to
 * now; Back again leaves. Number keys: jump to a channel.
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
    favorites: Set<String>,
    playingKey: String?,
    playingName: String?,
    buffering: Boolean,
    playbackError: String?,
    use24h: Boolean,
    showNumbers: Boolean,
    emptyTitle: String?,
    emptyBody: String?,
    gridFocus: FocusRequester,
    categoryFocus: FocusRequester,
    gearFocus: FocusRequester,
    onPreviewBounds: (Rect?) -> Unit,
    onWatch: (LiveChannel) -> Unit,
    onLater: (LiveChannel, EpgProgram) -> Unit,
    onEarlier: (LiveChannel, EpgProgram) -> Unit,
    onMenu: (LiveChannel, EpgProgram?) -> Unit,
    onDigit: (Int) -> Unit,
    onPickGroup: (ChannelGroup, Boolean) -> Unit,
    onSearch: () -> Unit,
    onMoreGroups: () -> Unit,
    onGear: () -> Unit,
    onRecordings: () -> Unit,
    onMultiview: () -> Unit,
    onLastChannel: () -> Unit
) {
    var windowStart by remember { mutableLongStateOf(floorSlot(now)) }
    var focusTime by remember { mutableLongStateOf(now) }
    var gridFocused by remember { mutableStateOf(false) }
    var okDownAt by remember { mutableLongStateOf(0L) }
    val listState = rememberLazyListState()
    val safeRow = row.coerceIn(0, (channels.size - 1).coerceAtLeast(0))
    val channel = channels.getOrNull(safeRow)
    val programs = channel?.let(programsFor).orEmpty()
    // The show the cursor is on (or, with the cursor elsewhere, what's on now on that channel).
    val focus = blockAt(programs, if (gridFocused) focusTime.coerceAtLeast(windowStart) else now)

    // Keeps the time and the window following "now" while you haven't moved off it.
    LaunchedEffect(now) {
        if (focusTime < now && blockAt(programs, focusTime).stop <= now && focusTime >= floorSlot(now) - SLOT_MS) {
            focusTime = now
        }
        if (windowStart < floorSlot(now) && focusTime >= now) windowStart = floorSlot(now)
    }
    // The selected channel stays on screen (a couple of rows of room above it).
    LaunchedEffect(safeRow, channels.size) {
        val visible = listState.layoutInfo.visibleItemsInfo
        val first = visible.firstOrNull()?.index ?: 0
        val last = visible.lastOrNull()?.index ?: 0
        if (visible.isEmpty() || safeRow < first || safeRow > last - 1) {
            runCatching { listState.scrollToItem((safeRow - 1).coerceAtLeast(0)) }
        }
    }

    fun earliest(ch: LiveChannel?): Long {
        val days = ch?.catchup?.days ?: 0
        return if (days > 0) floorSlot(now) - days * 24L * 3_600_000L else floorSlot(now)
    }
    fun showTime(t: Long) {
        focusTime = t
        if (t < windowStart) windowStart = floorSlot(t)
        if (t >= windowStart + SPAN_MS) windowStart = floorSlot(t) - SLOT_MS * 2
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

    Column(Modifier.fillMaxSize()) {
        // ------------------------------------------------------------------ what you're on
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .padding(start = 56.dp, end = 56.dp, top = 8.dp, bottom = 10.dp)
        ) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                val p = focus.program
                if (channel != null) {
                    val live = focus.start <= now && focus.stop > now
                    val (kicker, kColor) = when {
                        live -> "● ON NOW" to Color(0xFFFF453A)
                        focus.start > now -> "LATER" to Color(0xFFF5C451)
                        else -> "EARLIER" to Color(0xFF9B9FA5)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LiveText(kicker, color = kColor, size = 15.sp, weight = FontWeight.ExtraBold)
                        LiveText(
                            "  ·  CHANNEL ${channel.number}  ·  ${channelName(channel).uppercase()}",
                            color = Color(0xFFF5C451), size = 15.sp, weight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    LiveText(
                        p?.titleForNxs() ?: channelName(channel),
                        size = 36.sp, weight = FontWeight.ExtraBold, color = Color.White
                    )
                    Spacer(Modifier.height(6.dp))
                    val timeLine = buildString {
                        append(formatRange(focus.start, focus.stop, use24h))
                        when {
                            p == null -> append("  ·  No guide information")
                            live -> append("  ·  ${minutesText(focus.stop - now)} left")
                            focus.start > now -> append("  ·  starts in ${minutesText(focus.start - now)}")
                            CatchupUrlBuilder.isAvailable(channel, p, now) -> append("  ·  OK plays it from the start")
                        }
                    }
                    LiveText(timeLine, size = 19.sp, color = Color(0xFFE6E7EA), weight = FontWeight.SemiBold)
                    if (live && p != null) {
                        Spacer(Modifier.height(10.dp))
                        ProgressBar(((now - p.startMs).toFloat() / (p.stopMs - p.startMs).coerceAtLeast(1)).coerceIn(0f, 1f), Modifier.width(420.dp))
                    }
                    p?.description?.takeIf { it.isNotBlank() }?.let {
                        Spacer(Modifier.height(10.dp))
                        LiveText(it, size = 16.sp, color = Color(0xFFC9CCD2), maxLines = 2, lineHeight = 22.sp)
                    }
                }
            }
            Spacer(Modifier.width(24.dp))
            Column(horizontalAlignment = Alignment.End) {
                Row {
                    GuideMultiviewButton(onOpen = onMultiview, onDown = { runCatching { categoryFocus.requestFocus() } })
                    Spacer(Modifier.width(6.dp))
                    GuideRecordingsButton(onOpen = onRecordings, onDown = { runCatching { categoryFocus.requestFocus() } })
                    Spacer(Modifier.width(6.dp))
                    GuideGearButton(Modifier.focusRequester(gearFocus), onOpen = onGear, onDown = { runCatching { categoryFocus.requestFocus() } })
                }
                Spacer(Modifier.height(8.dp))
                // The picture you're watching keeps playing here (the video is drawn over this spot).
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF111215))
                ) {
                    Box(Modifier.fillMaxSize().onGloballyPositioned { onPreviewBounds(it.boundsInRoot()) })
                    DisposableEffect(Unit) { onDispose { onPreviewBounds(null) } }
                    val overlay = when {
                        playingKey == null -> "Press OK on a channel to watch"
                        playbackError != null -> "Reconnecting…"
                        buffering -> "Loading…"
                        else -> null
                    }
                    overlay?.let { LiveText(it, modifier = Modifier.align(Alignment.Center), color = Color(0xFFC9CCD2), size = 14.sp) }
                    if (playingKey != null && playingName != null) {
                        LiveText(
                            "Watching: $playingName",
                            modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
                                .clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.65f))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            size = 13.sp, weight = FontWeight.Bold, color = Color.White
                        )
                    }
                }
            }
        }

        // ------------------------------------------------------------------ categories
        NxsGuideCategoryBar(
            groups = groups,
            selectedId = selectedGroupId,
            focusRequester = categoryFocus,
            upRequester = gearFocus,
            onPick = onPickGroup,
            onSearch = onSearch,
            onMore = onMoreGroups,
            onDown = { runCatching { gridFocus.requestFocus() } },
            modifier = Modifier.padding(start = 56.dp, end = 56.dp)
        )

        // ------------------------------------------------------------------ times
        Row(
            modifier = Modifier.fillMaxWidth().height(34.dp).padding(start = 56.dp, end = 56.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LiveText(dayLabel(windowStart, now), modifier = Modifier.width(CHANNEL_W), size = 16.sp, weight = FontWeight.Bold, color = Color.White)
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                val w = maxWidth
                for (i in 0 until 3) {
                    val t = windowStart + i * SLOT_MS
                    LiveText(
                        formatClock(t, use24h),
                        modifier = Modifier.offset(x = w * (i / 3f) + 10.dp).align(Alignment.CenterStart),
                        size = 16.sp, weight = FontWeight.Bold, color = Color(0xFF9B9FA5)
                    )
                }
                if (now in windowStart until windowStart + SPAN_MS) {
                    val x = w * ((now - windowStart).toFloat() / SPAN_MS)
                    Box(
                        Modifier.offset(x = x - 26.dp).align(Alignment.CenterStart)
                            .clip(RoundedCornerShape(5.dp)).background(Color(0xFFFF453A))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) { LiveText(formatClock(now, use24h), size = 12.sp, weight = FontWeight.ExtraBold, color = Color.White) }
                }
            }
        }

        // ------------------------------------------------------------------ the grid
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(start = 56.dp, end = 56.dp)
                .focusRequester(gridFocus)
                .onFocusChanged { gridFocused = it.isFocused }
                .onPreviewKeyEvent { e ->
                    val native = e.nativeKeyEvent
                    val isOk = e.key == Key.DirectionCenter || e.key == Key.Enter || e.key == Key.NumPadEnter
                    if (isOk) {
                        if (e.type == KeyEventType.KeyDown) {
                            if (native.repeatCount == 0) okDownAt = native.eventTime
                        } else if (e.type == KeyEventType.KeyUp && okDownAt != 0L) {
                            val held = native.eventTime - okDownAt >= 550
                            okDownAt = 0L
                            val ch = channel
                            if (ch != null) { if (held) onMenu(ch, focus.program) else activate() }
                        }
                        return@onPreviewKeyEvent true
                    }
                    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val code = native.keyCode
                    when {
                        e.key == Key.DirectionUp -> {
                            if (safeRow == 0) runCatching { categoryFocus.requestFocus() } else onRow(safeRow - 1)
                            true
                        }
                        e.key == Key.DirectionDown -> { if (safeRow < channels.lastIndex) onRow(safeRow + 1); true }
                        e.key == Key.ChannelUp || e.key == Key.PageUp -> { onRow((safeRow - 7).coerceAtLeast(0)); true }
                        e.key == Key.ChannelDown || e.key == Key.PageDown -> { onRow((safeRow + 7).coerceAtMost(channels.lastIndex.coerceAtLeast(0))); true }
                        e.key == Key.DirectionRight -> {
                            val limit = floorSlot(now) + 24 * 3_600_000L
                            val next = focus.stop
                            if (next < limit) showTime(next)
                            true
                        }
                        e.key == Key.DirectionLeft -> {
                            val prev = focus.start - 1
                            if (prev >= earliest(channel)) showTime(blockAt(programs, prev).start.coerceAtLeast(earliest(channel)))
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
    Row(Modifier.fillMaxWidth().height(ROW_H).padding(vertical = 3.dp)) {
        // Channel: number, logo, name.
        Row(
            modifier = Modifier
                .width(CHANNEL_W - 8.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(8.dp))
                .background(if (rowSelected) Color(0xFF2A2B30) else Color(0xFF1B1C20))
                .then(if (playing) Modifier.border(2.dp, Color(0xFFFF453A), RoundedCornerShape(8.dp)) else Modifier)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showNumber) {
                LiveText(channel.number.toString(), modifier = Modifier.width(52.dp), size = 18.sp, weight = FontWeight.ExtraBold, color = Color(0xFFC9CCD2))
            }
            Box(Modifier.size(width = 48.dp, height = 32.dp), contentAlignment = Alignment.Center) {
                ChannelLogo(channel.logo, size = 32.dp, backup = channel.logoBackup)
            }
            Spacer(Modifier.width(10.dp))
            LiveText(name, modifier = Modifier.weight(1f), size = 17.sp, weight = FontWeight.Bold, color = Color.White)
            if (favorite) LiveText("★", size = 15.sp, color = Color(0xFFF5C451))
        }
        Spacer(Modifier.width(8.dp))
        // Shows across the hour and a half on screen.
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
            val w = maxWidth
            val to = windowStart + SPAN_MS
            fun xOf(t: Long): Dp = w * ((t.coerceIn(windowStart, to) - windowStart).toFloat() / SPAN_MS)
            val segs = segments(programs, windowStart, to)
            segs.forEach { s ->
                val x = xOf(s.start)
                val width = xOf(s.stop) - x
                if (width < 2.dp) return@forEach
                val focused = focusedSeg != null && focusedSeg.start < s.stop && focusedSeg.stop > s.start &&
                    (focusedSeg.program == s.program)
                val live = s.start <= now && s.stop > now
                val past = s.stop <= now
                val bg = when {
                    focused -> Color.White
                    s.program == null -> Color(0xFF17181B)
                    live -> Color(0xFF2C2D32)
                    else -> Color(0xFF222327)
                }
                val text = when {
                    focused -> Color(0xFF0B0C0E)
                    s.program == null -> Color(0xFF8A8E95)
                    past -> Color(0xFF9B9FA5)
                    else -> Color.White
                }
                Box(
                    modifier = Modifier
                        .offset(x = x)
                        .width(width)
                        .fillMaxHeight()
                        .padding(horizontal = 2.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(bg)
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (width > 36.dp) {
                        val title = s.program?.titleForNxs() ?: if (programs.isEmpty()) name else "No information"
                        LiveText(
                            (if (s.program != null && s.program.startMs < windowStart) "‹ " else "") + title,
                            size = 18.sp,
                            weight = if (focused || live) FontWeight.Bold else FontWeight.SemiBold,
                            color = text,
                            marquee = focused
                        )
                    }
                    if (live && s.program != null) {
                        val f = ((now - s.program.startMs).toFloat() / (s.program.stopMs - s.program.startMs).coerceAtLeast(1)).coerceIn(0f, 1f)
                        Box(
                            Modifier.align(Alignment.BottomStart).padding(bottom = 6.dp).fillMaxWidth(f).height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (focused) Color(0xFF0B0C0E) else Color.White.copy(alpha = 0.8f))
                        )
                    }
                }
            }
            if (now in windowStart until to) {
                Box(Modifier.offset(x = xOf(now) - 1.dp).width(2.dp).fillMaxHeight().background(Color(0xFFFF453A)))
            }
        }
    }
}

private fun EpgProgram.titleForNxs(): String = title.ifBlank { "No title" }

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
