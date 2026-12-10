@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.nuvio.tv.nxs.design

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text

/*
 * NxS components. Every NxS screen is built from these, so focus, spacing and colour behave the
 * same everywhere:
 *  - a focused button, pill or row turns solid white with dark text;
 *  - a focused card gets a 2 dp white ring with a small gap and grows slightly;
 *  - nothing else changes on focus (no glow, no colour shift), and gold never means focus.
 */

private val NoBorder = Border(border = BorderStroke(0.dp, Color.Transparent))

private fun focusRing(shape: androidx.compose.ui.graphics.Shape) = Border(
    border = BorderStroke(NxsSize.focusRingWidth, NxsColors.Focus),
    inset = NxsSize.focusRingGap,
    shape = shape
)

// ---------------------------------------------------------------- text

@Composable
fun NxsText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = style.color,
    maxLines: Int = Int.MAX_VALUE
) {
    Text(
        text = text,
        modifier = modifier,
        style = style,
        color = color,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
fun NxsSectionHeader(title: String, modifier: Modifier = Modifier, note: String? = null) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        NxsText(title, NxsType.sectionTitle)
        if (note != null) {
            Spacer(Modifier.width(NxsSpace.xs))
            NxsText("· $note", NxsType.hint, color = NxsColors.TextSecondary)
        }
    }
}

// ---------------------------------------------------------------- buttons

enum class NxsButtonStyle { Primary, Secondary }

/** Play, Trailer, Sources, Record… Primary is white; Secondary is grey and turns white on focus. */
@Composable
fun NxsButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: NxsButtonStyle = NxsButtonStyle.Secondary,
    icon: ImageVector? = null
) {
    val primary = style == NxsButtonStyle.Primary
    Surface(
        onClick = onClick,
        modifier = modifier.height(NxsSize.buttonHeight),
        shape = ClickableSurfaceDefaults.shape(NxsShapes.button),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (primary) NxsColors.Focus else NxsColors.Control,
            contentColor = if (primary) NxsColors.TextOnLight else NxsColors.TextPrimary,
            focusedContainerColor = NxsColors.Focus,
            focusedContentColor = NxsColors.TextOnLight
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
        border = ClickableSurfaceDefaults.border(
            border = NoBorder,
            focusedBorder = if (primary) focusRing(NxsShapes.button) else NoBorder
        )
    ) {
        Row(
            modifier = Modifier.fillMaxHeight().padding(horizontal = NxsSpace.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(NxsSpace.xs))
            }
            Text(text = text, style = NxsType.button, maxLines = 1)
        }
    }
}

/** A square icon-only button (the "+" add-to-library button). */
@Composable
fun NxsIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.size(NxsSize.buttonHeight),
        shape = ClickableSurfaceDefaults.shape(NxsShapes.button),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = NxsColors.Control,
            contentColor = NxsColors.TextPrimary,
            focusedContainerColor = NxsColors.Focus,
            focusedContentColor = NxsColors.TextOnLight
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f)
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(16.dp))
        }
    }
}

// ---------------------------------------------------------------- pills and badges

/** Tabs and filters (Season 1, My Sports, Favorites). Selected = white. Focused = white. */
@Composable
fun NxsPill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    /** Bigger, for the main tabs across the top. */
    large: Boolean = false,
    /** Sits in the glass tab bar: no fill of its own until it is focused or selected. */
    onGlass: Boolean = false
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(if (large) 34.dp else NxsSize.pillHeight),
        shape = ClickableSurfaceDefaults.shape(NxsShapes.pill),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = when {
                selected -> NxsColors.Focus
                onGlass -> Color.Transparent
                else -> NxsColors.Chip
            },
            contentColor = if (selected) NxsColors.TextOnLight else NxsColors.TextPrimary,
            // Focus keeps the selected look and adds a ring, so "selected" and "where I am"
            // never look the same.
            focusedContainerColor = if (selected) NxsColors.Focus else NxsColors.ControlFocused,
            focusedContentColor = if (selected) NxsColors.TextOnLight else NxsColors.TextPrimary
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        border = ClickableSurfaceDefaults.border(
            border = NoBorder,
            focusedBorder = focusRing(NxsShapes.pill)
        )
    ) {
        Row(
            modifier = Modifier.fillMaxHeight().padding(horizontal = if (large) NxsSpace.md else NxsSpace.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(if (large) 16.dp else 13.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = text,
                style = (if (large) NxsType.button else NxsType.meta),
                // Dark on the white "selected" pill, light otherwise (focus never changes it).
                color = if (selected) NxsColors.TextOnLight else NxsColors.TextPrimary,
                maxLines = 1
            )
        }
    }
}

/** 4K, DOLBY VISION, 1080p… Outlined on artwork-free backgrounds, filled over pictures. */
@Composable
fun NxsBadge(text: String, modifier: Modifier = Modifier, filled: Boolean = false) {
    val base = modifier.clip(NxsShapes.badge)
    val styled = if (filled) {
        base.background(Color(0xB3000000))
    } else {
        base.border(1.dp, NxsColors.BadgeOutline, NxsShapes.badge)
    }
    Box(styled.padding(horizontal = 5.dp, vertical = 2.dp)) {
        NxsText(text, NxsType.badge, color = NxsColors.TextPrimary, maxLines = 1)
    }
}

/** The red LIVE pill. */
@Composable
fun NxsLivePill(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(NxsShapes.pill)
            .background(NxsColors.LiveRed)
            .padding(horizontal = 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(5.dp).clip(CircleShape).background(NxsColors.TextPrimary))
        Spacer(Modifier.width(4.dp))
        NxsText("LIVE", NxsType.badge)
    }
}

/** A thin gold progress bar. [fraction] is 0..1. */
@Composable
fun NxsProgressBar(fraction: Float, modifier: Modifier = Modifier, color: Color = NxsColors.Gold) {
    Box(
        modifier
            .fillMaxWidth()
            .height(NxsSize.progressHeight)
            .clip(NxsShapes.pill)
            .background(NxsColors.Track)
    ) {
        Box(
            Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .fillMaxHeight()
                .clip(NxsShapes.pill)
                .background(color)
        )
    }
}

/** The quiet line of remote hints at the bottom of a screen ("OK: game info · Hold OK: …"). */
@Composable
fun NxsHintBar(text: String, modifier: Modifier = Modifier) {
    NxsText(text, NxsType.hint, modifier = modifier)
}

// ---------------------------------------------------------------- cards

/**
 * A focusable card: rounded, flat, with the white focus ring and a slight grow on focus.
 * [background] draws the artwork (or a plain colour); [content] draws on top of it.
 */
@Composable
fun NxsCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = NxsSize.landscapeCardWidth,
    height: Dp = NxsSize.landscapeCardHeight,
    onFocus: (Boolean) -> Unit = {},
    background: @Composable BoxScope.() -> Unit = {
        Box(Modifier.fillMaxSize().background(NxsColors.Surface2))
    },
    content: @Composable BoxScope.() -> Unit = {}
) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .size(width, height)
            .onFocusChanged { onFocus(it.isFocused) },
        shape = ClickableSurfaceDefaults.shape(NxsShapes.card),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = NxsColors.Surface2,
            focusedContainerColor = NxsColors.Surface2
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = NxsMotion.focusedScale),
        border = ClickableSurfaceDefaults.border(
            border = NoBorder,
            focusedBorder = focusRing(NxsShapes.card)
        )
    ) {
        background()
        content()
    }
}

/**
 * Continue Watching card: artwork, a quality badge top-right, title and progress at the bottom
 * over a soft shade so the text stays readable on any picture.
 */
@Composable
fun NxsContinueCard(
    title: String,
    subtitle: String,
    progress: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: String? = null,
    artColor: Color = NxsColors.Surface2,
    art: (@Composable BoxScope.() -> Unit)? = null
) {
    NxsCard(
        onClick = onClick,
        modifier = modifier,
        background = {
            if (art != null) art() else Box(Modifier.fillMaxSize().background(artColor))
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.35f to Color.Transparent,
                            1f to Color(0xE6000000)
                        )
                    )
            )
        }
    ) {
        if (badge != null) {
            NxsBadge(badge, filled = true, modifier = Modifier.align(Alignment.TopEnd).padding(7.dp))
        }
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(start = 10.dp, end = 10.dp, bottom = 9.dp)
        ) {
            NxsText(title, NxsType.cardTitle, maxLines = 1)
            NxsText(subtitle, NxsType.hint, color = NxsColors.TextSecondary, maxLines = 1)
            Spacer(Modifier.height(6.dp))
            NxsProgressBar(progress)
        }
    }
}

/** Episode card: artwork with a duration badge, progress along the bottom edge, text below. */
@Composable
fun NxsEpisodeCard(
    title: String,
    status: String,
    duration: String,
    progress: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    artColor: Color = NxsColors.Surface2,
    art: (@Composable BoxScope.() -> Unit)? = null
) {
    Column(modifier = modifier.width(NxsSize.episodeCardWidth)) {
        NxsCard(
            onClick = onClick,
            width = NxsSize.episodeCardWidth,
            height = NxsSize.episodeCardHeight,
            background = {
                if (art != null) art() else Box(Modifier.fillMaxSize().background(artColor))
            }
        ) {
            NxsBadge(duration, filled = true, modifier = Modifier.align(Alignment.TopEnd).padding(7.dp))
            if (progress > 0f) {
                NxsProgressBar(progress, modifier = Modifier.align(Alignment.BottomStart))
            }
        }
        Spacer(Modifier.height(NxsSpace.xs))
        NxsText(title, NxsType.cardTitle, maxLines = 1)
        NxsText(status, NxsType.hint, color = NxsColors.TextSecondary, maxLines = 1)
    }
}

// ---------------------------------------------------------------- settings

/** One settings row: title, description, and a value or switch on the right. Focused = lighter. */
@Composable
fun NxsSettingsRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    value: String? = null,
    toggle: Boolean? = null
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = ClickableSurfaceDefaults.shape(NxsShapes.button),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = NxsColors.TextPrimary,
            focusedContainerColor = NxsColors.ControlFocused,
            focusedContentColor = NxsColors.TextPrimary
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        border = ClickableSurfaceDefaults.border(
            border = NoBorder,
            focusedBorder = Border(BorderStroke(1.5.dp, NxsColors.Focus), shape = NxsShapes.button)
        )
    ) {
        Row(
            Modifier.padding(horizontal = NxsSpace.sm, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                NxsText(title, NxsType.cardTitle)
                if (subtitle != null) NxsText(subtitle, NxsType.hint)
            }
            Spacer(Modifier.width(NxsSpace.md))
            when {
                toggle != null -> NxsToggle(toggle)
                value != null -> Row(verticalAlignment = Alignment.CenterVertically) {
                    NxsText(value, NxsType.meta, color = NxsColors.TextPrimary)
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = NxsColors.TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

/** The green-when-on switch used in settings rows (display only; the row handles the press). */
@Composable
fun NxsToggle(on: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(width = 30.dp, height = 18.dp)
            .clip(NxsShapes.pill)
            .background(if (on) NxsColors.Green else NxsColors.Control)
            .padding(2.dp),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(Modifier.size(14.dp).clip(CircleShape).background(NxsColors.TextPrimary))
    }
}

/** A group of settings rows on a flat dark panel. */
@Composable
fun NxsGroup(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(NxsShapes.panel)
            .background(NxsColors.Surface1)
            .padding(4.dp)
    ) { content() }
}

/** The gold "Set up for this TV" style callout with an action button. */
@Composable
fun NxsCallout(
    title: String,
    text: String,
    action: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(NxsShapes.panel)
            .background(NxsColors.GoldTint)
            .border(1.dp, NxsColors.Gold.copy(alpha = 0.25f), NxsShapes.panel)
            .padding(horizontal = NxsSpace.md, vertical = NxsSpace.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            NxsText(title, NxsType.cardTitle, color = NxsColors.Gold)
            NxsText(text, NxsType.hint, color = NxsColors.TextSecondary)
        }
        Surface(
            onClick = onAction,
            modifier = Modifier.height(30.dp),
            shape = ClickableSurfaceDefaults.shape(NxsShapes.button),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = NxsColors.Gold,
                contentColor = NxsColors.TextOnLight,
                focusedContainerColor = NxsColors.Focus,
                focusedContentColor = NxsColors.TextOnLight
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f)
        ) {
            Box(Modifier.fillMaxHeight().padding(horizontal = NxsSpace.md), contentAlignment = Alignment.Center) {
                Text(action, style = NxsType.button)
            }
        }
    }
}

// ---------------------------------------------------------------- panels and navigation

/** A dark panel for use over video (live bar, channel list, cast panel). */
@Composable
fun NxsGlassPanel(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(NxsSpace.md),
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier
            .clip(NxsShapes.panel)
            .background(NxsColors.Glass)
            .border(1.dp, Color(0x14FFFFFF), NxsShapes.panel)
            .padding(padding),
        content = content
    )
}

/** One icon in the side rail. Focused = white rounded square behind a dark icon. */
@Composable
fun NxsRailItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.size(34.dp),
        shape = ClickableSurfaceDefaults.shape(NxsShapes.button),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) NxsColors.Control else Color.Transparent,
            contentColor = if (selected) NxsColors.TextPrimary else NxsColors.TextSecondary,
            focusedContainerColor = NxsColors.Focus,
            focusedContentColor = NxsColors.TextOnLight
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f)
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(17.dp))
        }
    }
}

/** The left icon rail: logo on top, main destinations, settings pinned to the bottom. */
@Composable
fun NxsRail(
    modifier: Modifier = Modifier,
    logo: @Composable () -> Unit,
    bottom: @Composable () -> Unit,
    items: @Composable () -> Unit
) {
    Column(
        modifier
            .fillMaxHeight()
            .width(NxsSpace.railWidth)
            .padding(vertical = NxsSpace.contentTop),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        logo()
        Spacer(Modifier.height(NxsSpace.xl))
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(NxsSpace.sm)
        ) { items() }
        Spacer(Modifier.weight(1f))
        bottom()
    }
}

/** A row of items with the standard card gap. */
@Composable
fun NxsRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(NxsSpace.cardGap),
        content = content
    )
}

/** Remembers whether something is focused, for components that react to focus. */
@Composable
fun rememberFocusFlag(): Pair<Boolean, (Boolean) -> Unit> {
    var focused by remember { mutableStateOf(false) }
    return focused to { value: Boolean -> focused = value }
}
