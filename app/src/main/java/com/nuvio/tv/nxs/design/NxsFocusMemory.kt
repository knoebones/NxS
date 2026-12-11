package com.nuvio.tv.nxs.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import kotlinx.coroutines.delay

/**
 * Remembers which card you were on in a page (by a name like "svc:netflix"), so that coming back
 * to the page — from a title, a service page or the player — puts the cursor back on that card
 * instead of the top. Kept with the page's saved state, so it survives going away and back.
 */
@Stable
class NxsFocusMemory internal constructor(private val saved: MutableState<String?>) {
    internal val requester = FocusRequester()
    val key: String? get() = saved.value
    internal fun note(key: String) { saved.value = key }
}

val LocalNxsFocusMemory = staticCompositionLocalOf<NxsFocusMemory?> { null }

/** Set while a tab has just been picked: then the cursor stays on the tab (see the tab bar). */
object NxsTabHold {
    @Volatile var until: Long = 0L
    val active: Boolean get() = System.currentTimeMillis() < until
}

@Composable
fun rememberNxsFocusMemory(): NxsFocusMemory {
    val saved = rememberSaveable { mutableStateOf<String?>(null) }
    return remember(saved) { NxsFocusMemory(saved) }
}

/**
 * When the page comes back with a remembered card, puts the cursor on it (trying for about a
 * second while the page lays out). Not after a tab was just picked: that keeps the cursor on the tab.
 */
@Composable
fun NxsRestoreFocus(memory: NxsFocusMemory) {
    LaunchedEffect(memory) {
        if (memory.key == null) return@LaunchedEffect
        repeat(24) {
            withFrameNanos { }
            if (NxsTabHold.active) return@LaunchedEffect
            if (runCatching { memory.requester.requestFocus() }.isSuccess) return@LaunchedEffect
            delay(40)
        }
    }
}

/** Marks a card for [NxsFocusMemory] under [key]. */
@Composable
fun Modifier.nxsRemembered(key: String): Modifier {
    val memory = LocalNxsFocusMemory.current ?: return this
    val target = if (memory.key == key) Modifier.focusRequester(memory.requester) else Modifier
    return this.then(target).onFocusChanged { if (it.isFocused) memory.note(key) }
}
