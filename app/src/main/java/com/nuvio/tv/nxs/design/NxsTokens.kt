package com.nuvio.tv.nxs.design

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.tv.ui.theme.InterFamily

/**
 * NxS design system: every colour, size, font and timing the new screens use.
 *
 * Colours were sampled from the approved reference screenshots. Sizes are in dp on Android TV's
 * 960 x 540 dp screen, which the screenshots match almost one to one.
 * No NxS screen picks its own colour or size; it takes them from here.
 */
object NxsColors {
    /** Every screen's background: true black, so it vanishes on OLED and matches every page. */
    val Canvas = Color(0xFF000000)
    /** Settings groups, the guide's channel column, sports cards. */
    val Surface1 = Color(0xFF12141A)
    /** Guide programme cells, cards without artwork. */
    val Surface2 = Color(0xFF1A1D26)
    /** Secondary buttons (Trailer, Sources, Record). */
    val Control = Color(0xFF2A2C2F)
    /** A focused settings row. */
    val ControlFocused = Color(0xFF2E3035)
    /** Season pills, tab pills, filters. */
    val Chip = Color(0xFF1A1B1E)

    val TextPrimary = Color(0xFFF4F5F7)
    val TextSecondary = Color(0xFF9B9FA5)
    val TextTertiary = Color(0xFF767B88)
    /** Text on a white (focused or primary) surface. */
    val TextOnLight = Color(0xFF07080B)

    /** Eyebrows ("NEW ON…"), progress bars, "Apply all". Never used to show focus. */
    val Gold = Color(0xFFF2C98A)
    /** The guide's "now" line. */
    val GoldLine = Color(0xFFE7C084)
    /** Background of a gold callout card. */
    val GoldTint = Color(0xFF1A1712)
    /** Toggles on, "match", links between sports and the guide. */
    val Green = Color(0xFF7BE0A6)
    /** LIVE pills and dots. */
    val LiveRed = Color(0xFFFF4D4D)

    /** Panels over video (live bar, channel list, cast panel). */
    val Glass = Color(0xE6111619)
    /** The focus ring and the focused/primary fill. */
    val Focus = Color(0xFFFFFFFF)
    /** A faint outline for badges. */
    val BadgeOutline = Color(0x59F4F5F7)
    /** Unfilled part of a progress bar. */
    val Track = Color(0x33F4F5F7)
}

object NxsSpace {
    val xxs = 4.dp
    val xs = 8.dp
    val sm = 12.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
    val xxl = 48.dp

    /** Width of the icon side rail. */
    val railWidth = 64.dp
    /** Where screen content starts, measured from the left edge of the TV. */
    val contentStart = 90.dp
    /** Right-hand safe margin. */
    val contentEnd = 36.dp
    /** Top safe margin. */
    val contentTop = 28.dp
    /** Gap between cards in a row. */
    val cardGap = 18.dp
}

object NxsSize {
    /** Continue Watching / landscape card (16:9). */
    val landscapeCardWidth = 158.dp
    val landscapeCardHeight = 89.dp
    /** Episode card. */
    val episodeCardWidth = 180.dp
    val episodeCardHeight = 101.dp
    /** Poster card (2:3). */
    val posterWidth = 86.dp
    val posterHeight = 129.dp
    val buttonHeight = 34.dp
    val pillHeight = 26.dp
    val progressHeight = 3.dp
    val focusRingWidth = 2.dp
    val focusRingGap = 3.dp
}

object NxsShapes {
    val card = RoundedCornerShape(10.dp)
    val panel = RoundedCornerShape(12.dp)
    val button = RoundedCornerShape(8.dp)
    val badge = RoundedCornerShape(5.dp)
    val pill = RoundedCornerShape(50)
}

object NxsType {
    private val base = TextStyle(fontFamily = InterFamily, color = NxsColors.TextPrimary)

    val hero = base.copy(fontSize = 48.sp, lineHeight = 52.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
    val screenTitle = base.copy(fontSize = 40.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp)
    val sectionTitle = base.copy(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
    val cardTitle = base.copy(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold)
    val body = base.copy(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal)
    /** No colour of its own: takes the button's (dark on white, light on grey). */
    val button = base.copy(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = Color.Unspecified)
    val meta = base.copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, color = NxsColors.TextSecondary)
    val hint = base.copy(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Normal, color = NxsColors.TextTertiary)
    val eyebrow = base.copy(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, color = NxsColors.Gold)
    val badge = base.copy(fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp)
}

object NxsMotion {
    /** Focus moving between items. */
    const val focusMs = 150
    /** Hero and backdrop crossfades. */
    const val crossfadeMs = 400
    /** Panels sliding up (player options, channel info). */
    const val panelMs = 250
    /** How much a focused card grows. */
    const val focusedScale = 1.04f
    /** Apple-style ease: quick start, gentle stop. */
    val ease = CubicBezierEasing(0.2f, 0f, 0f, 1f)
}
