package com.nuvio.tv.livetv.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** NxS: "Country  USA ▾" above the groups; OK opens the list of countries. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CountryChip(label: String, modifier: Modifier = Modifier, onFocused: () -> Unit, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .clip(shape)
            .background(if (focused) Color(0xFF2E3035) else Color(0x10FFFFFF))
            .border(if (focused) 2.dp else 1.dp, if (focused) Color.White else Color(0x24FFFFFF), shape)
            .onFocusChanged { focused = it.isFocused; if (it.isFocused) onFocused() }
            .combinedClickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LiveText("Country", color = Color(0xFF9B9FA5), size = 13.sp)
        Spacer(Modifier.width(8.dp))
        LiveText(label, color = Color.White, size = 14.sp, weight = FontWeight.SemiBold, modifier = Modifier.weight(1f), marquee = focused)
        LiveText("▾", color = Color.White, size = 13.sp)
    }
}

/**
 * NxS: the countries the playlist's groups are named by, with how many groups each has, plus
 * "All countries". The one listed now is ticked and has the cursor when it opens.
 */
@Composable
internal fun CountryPickerDialog(
    countries: List<Pair<String, Int>>,
    current: String,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit
) {
    val entries = listOf(GroupCountry.ALL to countries.sumOf { it.second }) + countries
    val start = entries.indexOfFirst { it.first == current }.coerceAtLeast(0)
    val focus = remember { FocusRequester() }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (start - 2).coerceAtLeast(0))
    LiveDialog(onDismiss = onDismiss, width = 440.dp) {
        LiveText("Show groups from", size = 20.sp, weight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        LiveText("Your playlist names its groups by country", size = 13.sp, color = Color(0xFF9B9FA5))
        Spacer(Modifier.height(12.dp))
        LazyColumn(
            state = listState,
            modifier = Modifier.heightIn(max = 420.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            itemsIndexed(entries, key = { _, e -> e.first }) { i, (code, groups) ->
                LiveFocusRow(
                    modifier = Modifier.fillMaxWidth().then(if (i == start) Modifier.focusRequester(focus) else Modifier),
                    onClick = { onPick(code) }
                ) { f ->
                    LiveText(
                        (if (code == current) "✓  " else "") + GroupCountry.label(code),
                        color = focusedTextColor(f),
                        size = 16.sp,
                        weight = if (code == current) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.weight(1f)
                    )
                    LiveText("$groups groups", color = focusedTextColor(f).copy(alpha = 0.7f), size = 13.sp)
                }
            }
        }
    }
    LaunchedEffect(Unit) {
        delay(80)
        runCatching { focus.requestFocus() }
    }
}
