package com.orbitfoundry.ui.diorama

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.DeterministicRng
import com.orbitfoundry.ui.canvas.drawStarfield
import com.orbitfoundry.ui.theme.OrbitColorTokens
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val FULL_CIRCLE = (2.0 * PI).toFloat()
private const val DYSON_LATTICE_SPOKES = 9
private const val MOON_CRATER_COUNT = 10
private const val MOON_SEED = 50213L
private const val BELT_ROCK_COUNT = 16
private const val BELT_SEED = 88421L
private const val EUROPA_CRACK_COUNT = 8
private const val EUROPA_SEED = 33917L
private const val TREE_COUNT = 7
private const val TREE_SEED = 19283L
private const val ROCK_SIDES = 6

private val EARTH_TERRAIN_TOP = Color(0xFF4ADE80)
private val EARTH_TERRAIN_MID = Color(0xFF2F855A)
private val EARTH_OCEAN = Color(0xFF1D6FA5)
private val EARTH_RIM = Color(0xFF38BDF8)
private val EARTH_TREE_DARK = Color(0xFF166534)
private val EARTH_TREE_LIGHT = Color(0xFF22C55E)
private val MOON_REGOLITH_LIGHT = Color(0xFF94A3B8)
private val MOON_REGOLITH_DARK = Color(0xFF475569)
private val MOON_CRATER_SHADOW = Color(0xFF1E293B)
private val MARS_SURFACE_TOP = Color(0xFFD97742)
private val MARS_SURFACE_DEEP = Color(0xFF7C2D12)
private val MARS_HAZE = Color(0xFFFB923C)
private val MARS_CANYON = Color(0xFF5C1D0C)
private val EUROPA_ICE_TOP = Color(0xFFE0F2FE)
private val EUROPA_ICE_DEEP = Color(0xFF7DD3FC)
private val EUROPA_FISSURE = Color(0xFF0284C7)
private val JUPITER_CREAM = Color(0xFFEAD5B7)
private val JUPITER_BAND = Color(0xFFC27D4E)
private val JUPITER_RUST = Color(0xFF9A4E2A)
private val BELT_ROCK_LIGHT = Color(0xFF94A3B8)
private val BELT_ROCK_DARK = Color(0xFF475569)

private val JUPITER_BAND_OFFSETS = listOf(-0.48f, -0.14f, 0.20f, 0.52f)
private val ASTEROID_SCALES = floatArrayOf(1.0f, 0.80f, 1.05f, 0.86f, 0.96f, 0.78f)

/**
 * Renders the full-bleed sky, orbital ring / Dyson Sphere dome, curved planetary horizon,
 * body-specific surface terrain, and tier-evolving road / tether network.
 */
fun DrawScope.drawPlanetHorizonBackdrop(
    bodyId: BodyId,
    layout: DioramaLayout,
    campusTier: BuildingTier,
    dysonProgress: Float,
    tokens: OrbitColorTokens,
    animPhase: Float,
    backdrop: ImageBitmap? = null
) {
    if (backdrop != null) {
        drawBackdropImage(backdrop)
        val minProgress = 0.01f
        if (dysonProgress > minProgress) {
            drawDysonSkyDome(layout, dysonProgress, tokens)
        }
        drawCampusRoads(bodyId, layout, campusTier, tokens, animPhase)
        return
    }
    drawSkyAndOrbitalArc(bodyId, layout, campusTier, dysonProgress, tokens)
    if (bodyId == BodyId.ASTEROID_BELT) {
        drawAsteroidBeltBackdrop(layout, tokens, animPhase)
        return
    }
    drawCurvedPlanetSurface(bodyId, layout, tokens)
    drawCampusRoads(bodyId, layout, campusTier, tokens, animPhase)
}

private fun DrawScope.drawBackdropImage(backdrop: ImageBitmap) {
    val imgW = backdrop.width.toFloat().coerceAtLeast(1f)
    val imgH = backdrop.height.toFloat().coerceAtLeast(1f)
    val scale = maxOf(size.width / imgW, size.height / imgH)
    val drawW = imgW * scale
    val drawH = imgH * scale
    val left = (size.width - drawW) * 0.5f
    val top = (size.height - drawH) * 0.5f
    withTransform({
        translate(left, top)
        scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero)
    }) {
        drawImage(image = backdrop)
    }
}

private fun DrawScope.drawSkyAndOrbitalArc(
    bodyId: BodyId,
    layout: DioramaLayout,
    campusTier: BuildingTier,
    dysonProgress: Float,
    tokens: OrbitColorTokens
) {
    drawRect(color = tokens.background, size = size)
    drawStarfield(tokens)

    when (bodyId) {
        BodyId.MOON -> drawEarthInMoonSky(layout, tokens)
        BodyId.EUROPA -> drawJupiterInEuropaSky(layout, tokens)
        BodyId.MARS -> drawMarsAtmosphericHaze(layout, tokens)
        else -> Unit
    }

    val minProgress = 0.01f
    val showDysonDome = dysonProgress > minProgress || campusTier == BuildingTier.TIER_3
    if (showDysonDome) {
        val tierFloor = if (campusTier == BuildingTier.TIER_3) 0.35f else 0f
        drawDysonSkyDome(layout, dysonProgress.coerceAtLeast(tierFloor), tokens)
    }
    drawOrbitalRingBand(layout, campusTier, tokens)
}

private fun DrawScope.drawOrbitalRingBand(
    layout: DioramaLayout,
    campusTier: BuildingTier,
    tokens: OrbitColorTokens
) {
    val w = size.width
    val h = layout.horizonTopY
    val arcColor = if (campusTier == BuildingTier.TIER_3) tokens.warningAmber else tokens.primaryAccent
    val bandAlpha = if (tokens.isDark) 0.55f else 0.45f
    val glowAlpha = bandAlpha * 0.38f
    val startX = -w * 0.08f
    val startY = h * 0.92f
    val ctrlX = w * 0.52f
    val ctrlY = h * 0.16f
    val endX = w * 1.08f
    val endY = h * 0.58f
    val arcPath =
        Path().apply {
            moveTo(startX, startY)
            quadraticTo(ctrlX, ctrlY, endX, endY)
        }
    val glowWidth = if (campusTier == BuildingTier.TIER_3) 14f else 8f
    val coreWidth = if (campusTier == BuildingTier.TIER_3) 4.5f else 2.5f
    drawPath(path = arcPath, color = arcColor.copy(alpha = glowAlpha), style = Stroke(width = glowWidth))
    drawPath(path = arcPath, color = arcColor.copy(alpha = bandAlpha), style = Stroke(width = coreWidth))
}

private fun DrawScope.drawDysonSkyDome(
    layout: DioramaLayout,
    progress: Float,
    tokens: OrbitColorTokens
) {
    val domeCenter = Offset(size.width * 0.36f, layout.horizonTopY * 0.92f)
    val domeRadius = size.width * 0.42f
    val alpha = (0.18f + progress * 0.34f).coerceIn(0.15f, 0.55f)
    val latticeColor = tokens.warningAmber.copy(alpha = alpha)
    val innerAlpha = alpha * 0.8f
    val strokeW = 1.4f
    val topLeft = Offset(domeCenter.x - domeRadius, domeCenter.y - domeRadius)
    val domeSize = Size(domeRadius * 2f, domeRadius * 2f)
    val startDeg = 190f
    val sweepDeg = 160f
    drawArc(
        color = latticeColor,
        startAngle = startDeg,
        sweepAngle = sweepDeg,
        useCenter = false,
        topLeft = topLeft,
        size = domeSize,
        style = Stroke(width = strokeW)
    )
    val innerR = domeRadius * 0.72f
    drawArc(
        color = tokens.primaryAccent.copy(alpha = innerAlpha),
        startAngle = startDeg,
        sweepAngle = sweepDeg,
        useCenter = false,
        topLeft = Offset(domeCenter.x - innerR, domeCenter.y - innerR),
        size = Size(innerR * 2f, innerR * 2f),
        style = Stroke(width = strokeW)
    )
    for (i in 1 until DYSON_LATTICE_SPOKES) {
        val frac = i.toFloat() / DYSON_LATTICE_SPOKES
        val angle = (PI + frac * PI).toFloat()
        val end = Offset(domeCenter.x + cos(angle) * domeRadius, domeCenter.y + sin(angle) * domeRadius)
        drawLine(color = latticeColor, start = domeCenter, end = end, strokeWidth = strokeW)
    }
}

private fun DrawScope.drawEarthInMoonSky(
    layout: DioramaLayout,
    tokens: OrbitColorTokens
) {
    val earthRadius = minOf(size.width * 0.11f, layout.horizonTopY * 0.20f)
    val center = Offset(size.width * 0.24f, layout.horizonTopY * 0.76f)
    val haloR = earthRadius * 1.35f
    val haloAlpha = if (tokens.isDark) 0.30f else 0.18f
    val landAlpha = 0.75f
    val landR = earthRadius * 0.45f
    val landOffset = Offset(center.x - earthRadius * 0.25f, center.y - earthRadius * 0.2f)
    val shadowAlpha = 0.72f
    val shadowR = earthRadius * 0.92f
    val shadowCenter = Offset(center.x + earthRadius * 0.42f, center.y + earthRadius * 0.24f)

    drawCircle(color = EARTH_RIM.copy(alpha = haloAlpha), radius = haloR, center = center)
    drawCircle(color = EARTH_OCEAN, radius = earthRadius, center = center)
    drawCircle(color = EARTH_TERRAIN_TOP.copy(alpha = landAlpha), radius = landR, center = landOffset)
    drawCircle(color = tokens.background.copy(alpha = shadowAlpha), radius = shadowR, center = shadowCenter)
}

private fun DrawScope.drawJupiterInEuropaSky(
    layout: DioramaLayout,
    tokens: OrbitColorTokens
) {
    val r = minOf(size.width * 0.28f, layout.horizonTopY * 0.46f)
    val center = Offset(size.width * 0.24f, layout.horizonTopY * 0.62f)
    val bandAlpha = 0.72f
    val bandH = r * 0.20f
    val shadeAlpha = if (tokens.isDark) 0.45f else 0.22f
    val shadeR = r * 1.05f
    val shadeCenter = Offset(center.x + r * 0.55f, center.y + r * 0.25f)
    val sphere = Path().apply { addOval(Rect(center.x - r, center.y - r, center.x + r, center.y + r)) }
    clipPath(sphere) {
        drawCircle(color = JUPITER_CREAM, radius = r, center = center)
        for ((idx, dy) in JUPITER_BAND_OFFSETS.withIndex()) {
            val bandColor = if (idx % 2 == 0) JUPITER_BAND else JUPITER_RUST
            drawRect(
                color = bandColor.copy(alpha = bandAlpha),
                topLeft = Offset(center.x - r, center.y + r * dy),
                size = Size(r * 2f, bandH)
            )
        }
        drawCircle(color = tokens.background.copy(alpha = shadeAlpha), radius = shadeR, center = shadeCenter)
    }
}

private fun DrawScope.drawMarsAtmosphericHaze(
    layout: DioramaLayout,
    tokens: OrbitColorTokens
) {
    val hazeAlpha = if (tokens.isDark) 0.28f else 0.18f
    val hazeTop = layout.horizonTopY * 0.48f
    val hazeHeight = layout.horizonTopY * 0.75f
    drawRect(
        brush =
            Brush.verticalGradient(
                colors = listOf(Color.Transparent, MARS_HAZE.copy(alpha = hazeAlpha), Color.Transparent),
                startY = hazeTop,
                endY = hazeTop + hazeHeight
            ),
        topLeft = Offset(0f, hazeTop),
        size = Size(size.width, hazeHeight)
    )
}

private fun DrawScope.drawCurvedPlanetSurface(
    bodyId: BodyId,
    layout: DioramaLayout,
    tokens: OrbitColorTokens
) {
    val center = layout.planetArcCenter
    val radius = layout.planetArcRadius
    val rimColor = horizonRimColor(bodyId, tokens)
    val rimGlowRadius = radius + size.height * 0.045f
    val rimAlpha = if (tokens.isDark) 0.46f else 0.30f

    drawCircle(
        brush =
            Brush.radialGradient(
                colors = listOf(rimColor.copy(alpha = rimAlpha), Color.Transparent),
                center = center,
                radius = rimGlowRadius
            ),
        radius = rimGlowRadius,
        center = center
    )

    val domePath =
        Path().apply {
            addOval(Rect(center.x - radius, center.y - radius, center.x + radius, center.y + radius))
        }
    clipPath(domePath) {
        when (bodyId) {
            BodyId.EARTH -> drawEarthTerrain(layout)
            BodyId.MOON -> drawMoonTerrain(layout)
            BodyId.MARS -> drawMarsTerrain(layout)
            BodyId.EUROPA -> drawEuropaTerrain(layout)
            BodyId.ASTEROID_BELT -> Unit
        }
    }
    val rimWidth = 3.5f
    val rimStrokeAlpha = 0.75f
    drawCircle(
        color = rimColor.copy(alpha = rimStrokeAlpha),
        radius = radius,
        center = center,
        style = Stroke(width = rimWidth)
    )
}

private fun horizonRimColor(
    bodyId: BodyId,
    tokens: OrbitColorTokens
): Color =
    when (bodyId) {
        BodyId.EARTH -> EARTH_RIM
        BodyId.MOON -> MOON_REGOLITH_LIGHT
        BodyId.MARS -> MARS_HAZE
        BodyId.EUROPA -> tokens.primaryAccent
        BodyId.ASTEROID_BELT -> tokens.ringLine
    }

private fun DrawScope.drawEarthTerrain(layout: DioramaLayout) {
    val topY = layout.horizonTopY
    drawRect(
        brush =
            Brush.verticalGradient(
                colors = listOf(EARTH_TERRAIN_TOP, EARTH_TERRAIN_MID),
                startY = topY,
                endY = size.height
            ),
        topLeft = Offset(0f, topY),
        size = Size(size.width, size.height - topY)
    )
    val leftAlpha = 0.85f
    val coastLeft = Offset(-size.width * 0.12f, size.height * 0.42f)
    val coastLeftSize = Size(size.width * 0.42f, size.height * 0.22f)
    drawOval(color = EARTH_OCEAN.copy(alpha = leftAlpha), topLeft = coastLeft, size = coastLeftSize)

    val botAlpha = 0.88f
    val coastBottom = Offset(-size.width * 0.05f, size.height * 0.84f)
    val coastBottomSize = Size(size.width * 0.46f, size.height * 0.22f)
    drawOval(color = EARTH_OCEAN.copy(alpha = botAlpha), topLeft = coastBottom, size = coastBottomSize)

    val rightAlpha = 0.78f
    val coastRight = Offset(size.width * 0.72f, size.height * 0.40f)
    val coastRightSize = Size(size.width * 0.40f, size.height * 0.16f)
    drawOval(color = EARTH_OCEAN.copy(alpha = rightAlpha), topLeft = coastRight, size = coastRightSize)

    var rng = TREE_SEED
    val tr = layout.slotRadius * 0.22f
    val highlightR = tr * 0.65f
    val highlightDx = tr * 0.18f
    val highlightDy = tr * 0.22f
    for (idx in 0 until TREE_COUNT) {
        val (rx, s1) = DeterministicRng.nextDouble(rng)
        val (ry, s2) = DeterministicRng.nextDouble(s1)
        rng = s2
        val tx = (0.08f + rx.toFloat() * 0.84f) * size.width
        val ty = (0.48f + ry.toFloat() * 0.42f) * size.height
        drawCircle(color = EARTH_TREE_DARK, radius = tr, center = Offset(tx, ty))
        drawCircle(color = EARTH_TREE_LIGHT, radius = highlightR, center = Offset(tx - highlightDx, ty - highlightDy))
    }
}

private fun DrawScope.drawMoonTerrain(layout: DioramaLayout) {
    val topY = layout.horizonTopY
    drawRect(
        brush =
            Brush.verticalGradient(
                colors = listOf(MOON_REGOLITH_LIGHT, MOON_REGOLITH_DARK),
                startY = topY,
                endY = size.height
            ),
        topLeft = Offset(0f, topY),
        size = Size(size.width, size.height - topY)
    )
    var rng = MOON_SEED
    val shadowAlpha = 0.42f
    val rimAlpha = 0.24f
    val rimStroke = 1.6f
    for (idx in 0 until MOON_CRATER_COUNT) {
        val (rx, s1) = DeterministicRng.nextDouble(rng)
        val (ry, s2) = DeterministicRng.nextDouble(s1)
        val (rr, s3) = DeterministicRng.nextDouble(s2)
        rng = s3
        val cx = (0.08f + rx.toFloat() * 0.84f) * size.width
        val cy = topY + (0.08f + ry.toFloat() * 0.82f) * (size.height - topY)
        val cr = layout.slotRadius * (0.35f + rr.toFloat() * 0.55f)
        val halfY = cr * 0.55f
        val ovalSize = Size(cr * 2f, cr * 1.1f)
        val innerX = cr * 0.92f
        val innerY = cr * 0.48f
        val innerSize = Size(cr * 1.84f, cr * 0.96f)
        drawOval(
            color = MOON_CRATER_SHADOW.copy(alpha = shadowAlpha),
            topLeft = Offset(cx - cr, cy - halfY),
            size = ovalSize
        )
        drawOval(
            color = Color.White.copy(alpha = rimAlpha),
            topLeft = Offset(cx - innerX, cy - innerY),
            size = innerSize,
            style = Stroke(width = rimStroke)
        )
    }
}

private fun DrawScope.drawMarsTerrain(layout: DioramaLayout) {
    val topY = layout.horizonTopY
    drawRect(
        brush =
            Brush.verticalGradient(
                colors = listOf(MARS_SURFACE_TOP, MARS_SURFACE_DEEP),
                startY = topY,
                endY = size.height
            ),
        topLeft = Offset(0f, topY),
        size = Size(size.width, size.height - topY)
    )
    val canyonY1 = topY + (size.height - topY) * 0.22f
    val canyonY2 = topY + (size.height - topY) * 0.58f
    val c1Alpha = 0.45f
    val c1Pos = Offset(-size.width * 0.1f, canyonY1)
    val c1Size = Size(size.width * 1.2f, size.height * 0.12f)
    val c2Alpha = 0.38f
    val c2Pos = Offset(size.width * 0.15f, canyonY2)
    val c2Size = Size(size.width * 0.95f, size.height * 0.14f)
    drawOval(color = MARS_CANYON.copy(alpha = c1Alpha), topLeft = c1Pos, size = c1Size)
    drawOval(color = MARS_CANYON.copy(alpha = c2Alpha), topLeft = c2Pos, size = c2Size)
}

private fun DrawScope.drawEuropaTerrain(layout: DioramaLayout) {
    val topY = layout.horizonTopY
    drawRect(
        brush =
            Brush.verticalGradient(
                colors = listOf(EUROPA_ICE_TOP, EUROPA_ICE_DEEP),
                startY = topY,
                endY = size.height
            ),
        topLeft = Offset(0f, topY),
        size = Size(size.width, size.height - topY)
    )
    var rng = EUROPA_SEED
    val fissureAlpha = 0.55f
    val fissureWidth = 2.6f
    val midShiftX = 16f
    val midShiftY = 10f
    for (idx in 0 until EUROPA_CRACK_COUNT) {
        val (x1, s1) = DeterministicRng.nextDouble(rng)
        val (y1, s2) = DeterministicRng.nextDouble(s1)
        val (x2, s3) = DeterministicRng.nextDouble(s2)
        val (y2, s4) = DeterministicRng.nextDouble(s3)
        rng = s4
        val start = Offset(x1.toFloat() * size.width, topY + y1.toFloat() * (size.height - topY))
        val end = Offset(x2.toFloat() * size.width, topY + y2.toFloat() * (size.height - topY))
        val midX = (start.x + end.x) * 0.5f + midShiftX
        val midY = (start.y + end.y) * 0.5f - midShiftY
        val path =
            Path().apply {
                moveTo(start.x, start.y)
                lineTo(midX, midY)
                lineTo(end.x, end.y)
            }
        drawPath(
            path = path,
            color = EUROPA_FISSURE.copy(alpha = fissureAlpha),
            style = Stroke(width = fissureWidth, cap = StrokeCap.Round)
        )
    }
}

private fun DrawScope.drawAsteroidBeltBackdrop(
    layout: DioramaLayout,
    tokens: OrbitColorTokens,
    animPhase: Float
) {
    val pulseAlpha = 0.20f + 0.14f * sin(animPhase * FULL_CIRCLE)
    val tetherWidth = 1.8f
    val curveLift = 12f
    for ((from, to) in layout.roadSegments) {
        val ctrlX = (from.x + to.x) * 0.5f
        val ctrlY = (from.y + to.y) * 0.5f - curveLift
        val tetherPath =
            Path().apply {
                moveTo(from.x, from.y)
                quadraticTo(ctrlX, ctrlY, to.x, to.y)
            }
        drawPath(
            path = tetherPath,
            color = tokens.primaryAccent.copy(alpha = pulseAlpha),
            style = Stroke(width = tetherWidth, cap = StrokeCap.Round)
        )
    }
    val rockScale = 1.38f
    val rotStep = 0.45f
    for ((idx, center) in layout.slotCenters.withIndex()) {
        val rockR = layout.slotRadius * rockScale
        val rot = idx * rotStep
        val baseColor = if (idx % 2 == 0) BELT_ROCK_LIGHT else BELT_ROCK_DARK
        drawFacetedAsteroid(center, rockR, rot, baseColor, tokens.border)
    }
    var rng = BELT_SEED
    val drift = sin(animPhase * FULL_CIRCLE) * 8f
    val topBand = layout.horizonTopY * 0.6f
    val bgAlpha = 0.52f
    for (idx in 0 until BELT_ROCK_COUNT) {
        val (rx, s1) = DeterministicRng.nextDouble(rng)
        val (ry, s2) = DeterministicRng.nextDouble(s1)
        val (rr, s3) = DeterministicRng.nextDouble(s2)
        rng = s3
        val cx = rx.toFloat() * size.width + (if (idx % 2 == 0) drift else -drift)
        val cy = topBand + ry.toFloat() * (size.height - topBand)
        val r = 6f + rr.toFloat() * 14f
        drawFacetedAsteroid(Offset(cx, cy), r, idx.toFloat(), BELT_ROCK_DARK.copy(alpha = bgAlpha), Color.Transparent)
    }
}

private fun DrawScope.drawFacetedAsteroid(
    center: Offset,
    radius: Float,
    rotation: Float,
    fill: Color,
    stroke: Color
) {
    val yFlatten = 0.74f
    val path = Path()
    for (i in 0 until ROCK_SIDES) {
        val angle = rotation + i * (FULL_CIRCLE / ROCK_SIDES)
        val r = radius * ASTEROID_SCALES[i]
        val px = center.x + cos(angle) * r
        val py = center.y + sin(angle) * r * yFlatten
        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    path.close()
    drawPath(path = path, color = fill)
    if (stroke != Color.Transparent) {
        val borderAlpha = 0.65f
        val borderWidth = 1.6f
        drawPath(path = path, color = stroke.copy(alpha = borderAlpha), style = Stroke(width = borderWidth))
    }
}

private fun roadGlowColor(
    bodyId: BodyId,
    campusTier: BuildingTier,
    tokens: OrbitColorTokens
): Color =
    when (bodyId) {
        BodyId.MARS -> tokens.warningAmber
        BodyId.EUROPA -> tokens.primaryAccent
        else -> if (campusTier == BuildingTier.TIER_3) tokens.primaryAccent else tokens.balanced
    }

private fun DrawScope.drawCampusRoads(
    bodyId: BodyId,
    layout: DioramaLayout,
    campusTier: BuildingTier,
    tokens: OrbitColorTokens,
    animPhase: Float
) {
    val connectorWidth = 2.0f
    val baseAlpha = 0.24f
    val glowColor = roadGlowColor(bodyId, campusTier, tokens)
    val glowAlpha = 0.14f + 0.12f * sin(animPhase * FULL_CIRCLE)
    val glowWidth = 1.4f
    val curveLift = 12f

    for ((from, to) in layout.roadSegments) {
        val ctrlX = (from.x + to.x) * 0.5f
        val ctrlY = (from.y + to.y) * 0.5f - curveLift
        val roadPath =
            Path().apply {
                moveTo(from.x, from.y)
                quadraticTo(ctrlX, ctrlY, to.x, to.y)
            }
        drawPath(
            path = roadPath,
            color = tokens.ringLine.copy(alpha = baseAlpha),
            style = Stroke(width = connectorWidth, cap = StrokeCap.Round)
        )
        if (campusTier != BuildingTier.TIER_1) {
            drawPath(
                path = roadPath,
                color = glowColor.copy(alpha = glowAlpha),
                style = Stroke(width = glowWidth, cap = StrokeCap.Round)
            )
        }
    }
}
