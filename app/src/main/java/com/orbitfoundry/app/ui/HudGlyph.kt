package com.orbitfoundry.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.orbitfoundry.sim.ResourceType

internal enum class HudGlyph {
    POWER,
    ORE,
    ALLOYS,
    COMPONENTS,
    HULLS,
    FUEL,
    GEM
}

private fun glyphFor(resource: ResourceType): HudGlyph =
    when (resource) {
        ResourceType.ORE -> HudGlyph.ORE
        ResourceType.ALLOYS -> HudGlyph.ALLOYS
        ResourceType.COMPONENTS -> HudGlyph.COMPONENTS
        ResourceType.HULLS -> HudGlyph.HULLS
        ResourceType.FUEL -> HudGlyph.FUEL
        ResourceType.HELIUM3 -> HudGlyph.GEM
    }

@Composable
internal fun ResourceIcon(
    resource: ResourceType,
    tint: Color
) = GlyphIcon(glyphFor(resource), tint)

/** Each has its own shape, so none has to be told apart by color. */
@Composable
internal fun GlyphIcon(
    glyph: HudGlyph,
    tint: Color
) {
    Canvas(modifier = Modifier.size(14.dp)) {
        when (glyph) {
            HudGlyph.COMPONENTS -> drawGearGlyph(tint)
            HudGlyph.FUEL -> drawFuelGlyph(tint)
            else -> drawPath(outlineGlyph(glyph), tint)
        }
    }
}

private val glyphOutlines: Map<HudGlyph, List<Offset>> =
    mapOf(
        // Lightning bolt
        HudGlyph.POWER to
            listOf(
                Offset(0.58f, 0f),
                Offset(0.20f, 0.56f),
                Offset(0.48f, 0.56f),
                Offset(0.42f, 1f),
                Offset(0.82f, 0.42f),
                Offset(0.52f, 0.42f)
            ),
        // Lump of rock
        HudGlyph.ORE to
            listOf(
                Offset(0.30f, 0.12f),
                Offset(0.72f, 0.18f),
                Offset(0.96f, 0.58f),
                Offset(0.76f, 0.92f),
                Offset(0.20f, 0.88f),
                Offset(0.04f, 0.48f)
            ),
        // Metal bar
        HudGlyph.ALLOYS to
            listOf(Offset(0.24f, 0.26f), Offset(0.76f, 0.26f), Offset(1f, 0.78f), Offset(0f, 0.78f)),
        // Ship hull seen from the side
        HudGlyph.HULLS to
            listOf(
                Offset(0f, 0.36f),
                Offset(0.62f, 0.36f),
                Offset(1f, 0.56f),
                Offset(0.80f, 0.80f),
                Offset(0.16f, 0.80f)
            ),
        // Cut gem
        HudGlyph.GEM to
            listOf(Offset(0.5f, 0.04f), Offset(0.92f, 0.42f), Offset(0.5f, 0.96f), Offset(0.08f, 0.42f))
    )

private fun DrawScope.outlineGlyph(kind: HudGlyph): Path =
    Path().apply {
        glyphOutlines.getValue(kind).forEachIndexed { index, point ->
            val x = point.x * size.width
            val y = point.y * size.height
            if (index == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }

private fun DrawScope.drawGearGlyph(tint: Color) {
    val teeth = 8
    val fullTurnDeg = 360f
    val toothWidth = size.width * 0.18f
    val toothTip = Offset(center.x, size.height * 0.02f)
    val toothBase = Offset(center.x, size.height * 0.24f)
    for (tooth in 0 until teeth) {
        rotate(degrees = tooth * fullTurnDeg / teeth) {
            drawLine(tint, toothTip, toothBase, toothWidth)
        }
    }
    val wheelRadius = size.width * 0.26f
    drawCircle(tint, wheelRadius, style = Stroke(width = toothWidth))
}

private fun DrawScope.drawFuelGlyph(tint: Color) {
    val bulbRadius = size.width * 0.32f
    val bulb = Offset(center.x, size.height * 0.66f)
    val shoulderY = size.height * 0.52f
    val tip =
        Path().apply {
            moveTo(center.x, 0f)
            lineTo(center.x + bulbRadius * 0.92f, shoulderY)
            lineTo(center.x - bulbRadius * 0.92f, shoulderY)
            close()
        }
    drawPath(tip, tint)
    drawCircle(tint, bulbRadius, bulb)
}
