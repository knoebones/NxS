package com.nuvio.tv.livetv.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.nuvio.tv.ui.theme.NuvioColorScheme

/**
 * The guide follows the app's theme colours (and its black surfaces) without changing its
 * saved backdrop. "Match Theme" (auto) keeps the theme's colours even when AMOLED blacks
 * the app background; only an explicit Onyx backdrop goes solid black.
 */
internal object GuideColors {
    // Resolved drawing key only: never a saved backdrop choice.
    const val BLACK_BACKDROP = "amoled:black"

    fun backdrop(style: String, colors: NuvioColorScheme): String {
        val key = GuideBackdrops.normalize(style)
        if (key == BLACK_BACKDROP) return key
        if (colors.Background == Color.Black && key == "onyx") {
            return BLACK_BACKDROP
        }
        if (key != "auto") return key
        // NxS: the standard look is true black (OLED), like the rest of the app. The coloured
        // backdrops are still there to pick in Live TV's settings.
        if (key == "auto") return BLACK_BACKDROP
        val a = lerp(colors.Secondary, Color.Black, 0.25f)
        val b = lerp(colors.SecondaryVariant, Color.Black, 0.25f)
        return "auto:${a.toArgb().toLong() and 0xFFFFFFFFL}:${b.toArgb().toLong() and 0xFFFFFFFFL}"
    }

    private fun base(colors: NuvioColorScheme): Color = when {
        colors.BackgroundElevated == Color.Black -> Color.Black
        colors.Background.luminance() < 0.003f -> Color(0xFF0E0E12)
        else -> colors.Background
    }

    // NxS: guide tiles are a faint white lift on the black (like the mockup), not tinted glass.
    // Solid dark-grey tiles with white text, like a cable box's guide (not see-through: a
    // see-through white turned light grey wherever it was dimmed further).
    fun surface(colors: NuvioColorScheme, level: String): Color = when (level) {
        "solid" -> Color(0xFF2A2B30)
        "standard" -> Color(0xFF232429)
        else -> Color(0xFF26272C)
    }

    fun surfaceVariant(colors: NuvioColorScheme, level: String): Color {
        val base = base(colors)
        val raised = if (colors.BackgroundElevated == Color.Black) base else lerp(base, Color.White, 0.10f)
        return raised.copy(alpha = when (level) {
            "solid" -> 0.96f
            "standard" -> 0.58f
            else -> 0.72f
        })
    }

    fun infoGlass(colors: NuvioColorScheme, level: String): Color = base(colors).copy(
        alpha = when (level) {
            "solid" -> 0.97f
            "darker" -> 0.86f
            else -> 0.66f
        }
    )
}
