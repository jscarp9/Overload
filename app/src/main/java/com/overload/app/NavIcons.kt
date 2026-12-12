package com.overload.app

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.toPath

/**
 * Hand-drawn line icons matching the web app's bottom nav + settings-gear SVGs (0.29: the whole
 * app dropped emojis there in favor of these). Paths are the same "d" data as the web <path>/<circle>
 * elements (circles converted to two-arc paths), drawn in a 24x24 viewBox like the originals.
 */
private const val PATH_TODAY = "M6 7v10M18 7v10M3 10v4M21 10v4M6 12h12"
private const val PATH_CREW =
    "M5.8 8 A3.2 3.2 0 1 0 12.2 8 A3.2 3.2 0 1 0 5.8 8" +
    "M3 19c.6-3.3 3-5 6-5s5.4 1.7 6 5" +
    "M14.6 9 A2.4 2.4 0 1 0 19.4 9 A2.4 2.4 0 1 0 14.6 9" +
    "M16 14.2c2.6-.2 4.5 1.4 5 4.3"
private const val PATH_PROFILE =
    "M8.4 8 A3.6 3.6 0 1 0 15.6 8 A3.6 3.6 0 1 0 8.4 8" +
    "M4.5 20c.8-4 3.8-6 7.5-6s6.7 2 7.5 6"
private const val PATH_STATS = "M5 20V11M12 20V5M19 20v-6"
private const val PATH_PLAN = "M4 6h16M4 12h10M4 18h7"
private const val PATH_GEAR =
    "M9 12 A3 3 0 1 0 15 12 A3 3 0 1 0 9 12" +
    "M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z"

enum class NavGlyph(val path: String, val strokeWidth: Float) {
    Today(PATH_TODAY, 2.2f), Crew(PATH_CREW, 2.2f), Profile(PATH_PROFILE, 2.2f),
    Stats(PATH_STATS, 2.2f), Plan(PATH_PLAN, 2.2f), Gear(PATH_GEAR, 2f)
}

@Composable
fun NavIcon(glyph: NavGlyph, color: Color, modifier: Modifier = Modifier) {
    val path = remember(glyph) { addPathNodes(glyph.path).toPath() }
    Canvas(modifier) {
        val s = size.minDimension / 24f
        scale(s, s, pivot = Offset.Zero) {
            drawPath(path, color, style = Stroke(width = glyph.strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
