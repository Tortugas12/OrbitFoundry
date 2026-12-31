package com.orbitfoundry.ui.diorama

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.ui.theme.OrbitColorTokens
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val FULL_CIRCLE = (2.0 * PI).toFloat()
private const val HEX_SIDES = 6
private const val HALF_DEGREES = 180f

private val STEEL_LIGHT = Color(0xFFCBD5E1)
private val STEEL_MID = Color(0xFF64748B)
private val STEEL_DARK = Color(0xFF334155)
private val PIT_BROWN = Color(0xFF451A03)
private val EXCAVATOR_YELLOW = Color(0xFFF59E0B)
private val MOLTEN_ORANGE = Color(0xFFF97316)
private val MOLTEN_GOLD = Color(0xFFFDE047)
private val SOLAR_BLUE = Color(0xFF1E40AF)
private val SOLAR_CELL = Color(0xFF38BDF8)
private val GLASS_CYAN = Color(0xFF67E8F9)
private val ROCKET_WHITE = Color(0xFFF8FAFC)
private val ROCKET_ACCENT = Color(0xFFEF4444)

private val SIDE_PAIR = listOf(-1f, 1f)
private val SMELTER_SHIFTS = listOf(-0.42f, 0.36f)
private val FAB_BAY_SHIFTS = listOf(-0.22f, 0.18f)

/**
 * Draws an empty build pad marker (flat hexagonal pad with subtle pulse, zero text pills).
 */
fun DrawScope.drawEmptyBuildPad(
    center: Offset,
    radius: Float,
    isSelected: Boolean,
    tokens: OrbitColorTokens,
    animPhase: Float
) {
    val pulse = 0.72f + 0.28f * sin(animPhase * FULL_CIRCLE)
    val padR = radius * 0.88f
    val path = hexPath(center, padR)
    val fillAlpha = if (isSelected) 0.55f else 0.34f
    drawPath(path = path, color = tokens.surfaceElevated.copy(alpha = fillAlpha))
    val borderColor = if (isSelected) tokens.primaryAccent else tokens.border.copy(alpha = pulse)
    val borderW = if (isSelected) 3.2f else 1.8f
    drawPath(path = path, color = borderColor, style = Stroke(width = borderW))
    val innerR = padR * 0.32f
    val dotAlpha = 0.45f * pulse
    drawCircle(color = tokens.primaryAccent.copy(alpha = dotAlpha), radius = innerR, center = center)
}

/**
 * Renders a 3-tier evolving building silhouette at [center] (zero 3-letter pills).
 * Supports upgrade bounce [scaleFactor] and animated [animPhase] (0f when reduced motion).
 * A bundled [sprite] replaces the procedural building on its pad.
 */
fun DrawScope.drawTieredBuilding(
    moduleType: ModuleType,
    tier: BuildingTier,
    center: Offset,
    radius: Float,
    isSelected: Boolean,
    tokens: OrbitColorTokens,
    animPhase: Float,
    scaleFactor: Float = 1f,
    sprite: ImageBitmap? = null
) {
    scale(scale = scaleFactor, pivot = center) {
        drawFoundationPad(center, radius, isSelected, tokens)
        if (sprite != null) {
            drawBuildingSprite(sprite, center, radius)
            return@scale
        }
        when (moduleType) {
            ModuleType.ORE_EXTRACTOR,
            ModuleType.HELIUM3_HARVESTER,
            ModuleType.TITANIUM_MINER,
            ModuleType.CRYO_EXTRACTOR -> drawExtractorBuilding(tier, center, radius, tokens, animPhase)
            ModuleType.ALLOY_SMELTER,
            ModuleType.SILICA_REFINERY,
            ModuleType.FUEL_REFINERY -> drawSmelterBuilding(tier, center, radius, tokens, animPhase)
            ModuleType.COMPONENT_FAB,
            ModuleType.HULL_SHIPYARD -> drawFabricatorBuilding(tier, center, radius, tokens, animPhase)
            ModuleType.SOLAR_ARRAY,
            ModuleType.FUSION_REACTOR -> drawPowerBuilding(moduleType, tier, center, radius, tokens, animPhase)
            ModuleType.CARGO_SILO,
            ModuleType.RADIATOR_FIN,
            ModuleType.CRYO_SINK -> drawStorageOrCoolingBuilding(moduleType, tier, center, radius, tokens, animPhase)
            ModuleType.LAUNCH_PAD -> drawLaunchPadBuilding(tier, center, radius, tokens, animPhase)
        }
    }
}

private fun DrawScope.drawBuildingSprite(
    sprite: ImageBitmap,
    center: Offset,
    radius: Float
) {
    val sideRatio = 2f
    val liftRatio = 1.25f
    val fit = radius * sideRatio / maxOf(sprite.width, sprite.height)
    val left = center.x - sprite.width * fit * 0.5f
    val top = center.y - radius * liftRatio
    withTransform({
        translate(left, top)
        scale(scaleX = fit, scaleY = fit, pivot = Offset.Zero)
    }) {
        drawImage(image = sprite)
    }
}

private fun DrawScope.drawFoundationPad(
    center: Offset,
    radius: Float,
    isSelected: Boolean,
    tokens: OrbitColorTokens
) {
    val padW = radius * 1.95f
    val padH = radius * 1.15f
    val padAlpha = 0.78f
    val topLeft = Offset(center.x - padW * 0.5f, center.y - padH * 0.25f)
    val corner = CornerRadius(radius * 0.28f, radius * 0.28f)
    drawRoundRect(
        color = STEEL_DARK.copy(alpha = padAlpha),
        topLeft = topLeft,
        size = Size(padW, padH),
        cornerRadius = corner
    )
    if (isSelected) {
        val ringR = radius * 1.18f
        val ringStroke = 3f
        val ringTopLeft = Offset(center.x - ringR, center.y - ringR * 0.62f)
        val ringSize = Size(ringR * 2f, ringR * 1.24f)
        drawOval(
            color = tokens.primaryAccent,
            topLeft = ringTopLeft,
            size = ringSize,
            style = Stroke(width = ringStroke)
        )
    }
}

private fun DrawScope.drawExtractorBuilding(
    tier: BuildingTier,
    center: Offset,
    r: Float,
    tokens: OrbitColorTokens,
    animPhase: Float
) {
    val pitW = r * 1.25f
    val pitH = r * 0.58f
    val pitAlpha = 0.85f
    val pitTopLeft = Offset(center.x - pitW * 0.5f, center.y + r * 0.08f)
    drawOval(color = PIT_BROWN.copy(alpha = pitAlpha), topLeft = pitTopLeft, size = Size(pitW, pitH))
    val spinJitter = sin(animPhase * FULL_CIRCLE * 4f) * r * 0.04f
    when (tier) {
        BuildingTier.TIER_1 -> drawExtractorTier1(center, r, spinJitter)
        BuildingTier.TIER_2 -> drawExtractorTier2(center, r, spinJitter)
        BuildingTier.TIER_3 -> drawExtractorTier3(center, r, tokens, animPhase)
    }
}

private fun DrawScope.drawExtractorTier1(
    center: Offset,
    r: Float,
    spinJitter: Float
) {
    val top = Offset(center.x, center.y - r * 0.85f)
    val legW = r * 0.52f
    val baseY = center.y + r * 0.32f
    val legStroke = 2.6f
    val drillStroke = 3.2f
    val drillBot = Offset(center.x + spinJitter, baseY + r * 0.12f)
    val genPos = Offset(center.x - r * 0.82f, center.y + r * 0.05f)
    val genSize = Size(r * 0.34f, r * 0.28f)
    drawLine(STEEL_LIGHT, top, Offset(center.x - legW, baseY), strokeWidth = legStroke)
    drawLine(STEEL_LIGHT, top, Offset(center.x + legW, baseY), strokeWidth = legStroke)
    drawLine(EXCAVATOR_YELLOW, top, drillBot, strokeWidth = drillStroke)
    drawRect(EXCAVATOR_YELLOW, genPos, genSize)
}

private fun DrawScope.drawExtractorTier2(
    center: Offset,
    r: Float,
    spinJitter: Float
) {
    val cabPos = Offset(center.x - r * 0.72f, center.y - r * 0.42f)
    val cabSize = Size(r * 0.68f, r * 0.52f)
    val cabCorner = CornerRadius(4f, 4f)
    val boomStart = Offset(center.x - r * 0.18f, center.y - r * 0.35f)
    val boomEnd = Offset(center.x + r * 0.28f, center.y - r * 0.78f)
    val boomStroke = 4.2f
    val bitEnd = Offset(center.x + r * 0.28f + spinJitter, center.y + r * 0.38f)
    val bitStroke = 3.4f
    val convStart = Offset(center.x + r * 0.15f, center.y + r * 0.35f)
    val convEnd = Offset(center.x + r * 0.84f, center.y - r * 0.08f)
    val convStroke = 5f
    drawRoundRect(color = EXCAVATOR_YELLOW, topLeft = cabPos, size = cabSize, cornerRadius = cabCorner)
    drawLine(
        color = EXCAVATOR_YELLOW,
        start = boomStart,
        end = boomEnd,
        strokeWidth = boomStroke,
        cap = StrokeCap.Round
    )
    drawLine(color = STEEL_LIGHT, start = boomEnd, end = bitEnd, strokeWidth = bitStroke)
    drawLine(color = STEEL_MID, start = convStart, end = convEnd, strokeWidth = convStroke, cap = StrokeCap.Round)
}

private fun DrawScope.drawExtractorTier3(
    center: Offset,
    r: Float,
    tokens: OrbitColorTokens,
    animPhase: Float
) {
    val beamAlpha = 0.70f + 0.30f * sin(animPhase * FULL_CIRCLE * 2f)
    val haloAlpha = beamAlpha * 0.45f
    val haloTop = Offset(center.x, center.y - r * 0.95f)
    val coreTop = Offset(center.x, center.y - r * 0.92f)
    val beamBot = Offset(center.x, center.y + r * 0.45f)
    val haloW = r * 0.28f
    val coreW = r * 0.10f
    drawLine(color = tokens.primaryAccent.copy(alpha = haloAlpha), start = haloTop, end = beamBot, strokeWidth = haloW)
    drawLine(color = MOLTEN_GOLD.copy(alpha = beamAlpha), start = coreTop, end = beamBot, strokeWidth = coreW)

    val derrickDx = r * 0.52f
    val derrickTopY = center.y - r * 0.88f
    val derrickBotY = center.y + r * 0.30f
    val braceY = center.y - r * 0.72f
    val legShift = r * 0.16f
    val legW = 3f
    val braceW = 2.4f
    for (side in SIDE_PAIR) {
        val dx = center.x + side * derrickDx
        drawLine(STEEL_LIGHT, Offset(dx, derrickTopY), Offset(dx - side * legShift, derrickBotY), legW)
        drawLine(EXCAVATOR_YELLOW, Offset(dx, derrickTopY), Offset(center.x, braceY), braceW)
    }
    val glowR = r * 0.24f
    val glowCenter = Offset(center.x, center.y + r * 0.35f)
    drawCircle(color = MOLTEN_GOLD.copy(alpha = beamAlpha), radius = glowR, center = glowCenter)
}

private fun DrawScope.drawSmelterBuilding(
    tier: BuildingTier,
    center: Offset,
    r: Float,
    tokens: OrbitColorTokens,
    animPhase: Float
) {
    val glowPulse = 0.75f + 0.25f * sin(animPhase * FULL_CIRCLE * 2f)
    when (tier) {
        BuildingTier.TIER_1 -> {
            val wallPos = Offset(center.x - r * 0.62f, center.y - r * 0.35f)
            val wallSize = Size(r * 1.24f, r * 0.68f)
            val roofY = center.y - r * 0.35f
            val roofPeakY = center.y - r * 0.78f
            val roofHalf = r * 0.72f
            drawRect(STEEL_LIGHT, wallPos, wallSize)
            val roof =
                Path().apply {
                    moveTo(center.x - roofHalf, roofY)
                    lineTo(center.x, roofPeakY)
                    lineTo(center.x + roofHalf, roofY)
                    close()
                }
            drawPath(roof, STEEL_MID)
            val chimPos = Offset(center.x + r * 0.25f, center.y - r * 0.92f)
            val chimSize = Size(r * 0.20f, r * 0.50f)
            val doorPos = Offset(center.x - r * 0.18f, center.y - r * 0.02f)
            val doorSize = Size(r * 0.36f, r * 0.34f)
            val puffPos = Offset(center.x + r * 0.35f, center.y - r * 0.98f)
            val puffR = r * 0.22f
            drawRect(STEEL_DARK, chimPos, chimSize)
            drawRect(MOLTEN_ORANGE.copy(alpha = glowPulse), doorPos, doorSize)
            drawSmokePuff(puffPos, puffR, animPhase, tokens)
        }
        BuildingTier.TIER_2 -> {
            val domeR = r * 0.68f
            val domePos = Offset(center.x - domeR, center.y - domeR * 0.85f)
            val domeSize = Size(domeR * 2f, domeR * 1.7f)
            drawArc(
                color = STEEL_MID,
                startAngle = HALF_DEGREES,
                sweepAngle = HALF_DEGREES,
                useCenter = true,
                topLeft = domePos,
                size = domeSize
            )
            val topVentR = r * 0.20f
            val topVent = Offset(center.x, center.y - r * 0.58f)
            val portR = r * 0.14f
            val portDx = r * 0.28f
            val portY = center.y - r * 0.12f
            val puffPos = Offset(center.x, center.y - r * 0.88f)
            val puffR = r * 0.28f
            drawCircle(MOLTEN_ORANGE.copy(alpha = glowPulse), topVentR, topVent)
            drawCircle(MOLTEN_GOLD.copy(alpha = glowPulse), portR, Offset(center.x - portDx, portY))
            drawCircle(MOLTEN_GOLD.copy(alpha = glowPulse), portR, Offset(center.x + portDx, portY))
            drawSmokePuff(puffPos, puffR, animPhase, tokens)
        }
        BuildingTier.TIER_3 -> drawSmelterTier3(center, r, glowPulse, animPhase, tokens)
    }
}

private fun DrawScope.drawSmelterTier3(
    center: Offset,
    r: Float,
    glowPulse: Float,
    animPhase: Float,
    tokens: OrbitColorTokens
) {
    val domeR = r * 0.56f
    val domeTopY = center.y - domeR * 0.95f
    val domeSize = Size(domeR * 2f, domeR * 1.85f)
    val ventR = r * 0.18f
    val ventY = center.y - r * 0.52f
    for (shift in SMELTER_SHIFTS) {
        val cx = center.x + r * shift
        drawArc(
            color = STEEL_MID,
            startAngle = HALF_DEGREES,
            sweepAngle = HALF_DEGREES,
            useCenter = true,
            topLeft = Offset(cx - domeR, domeTopY),
            size = domeSize
        )
        drawCircle(MOLTEN_GOLD.copy(alpha = glowPulse), ventR, Offset(cx, ventY))
    }
    val chanY = center.y + r * 0.30f
    val chanStart = Offset(center.x - r * 0.55f, chanY)
    val chanEnd = Offset(center.x + r * 0.62f, chanY)
    val chanStroke = 4.2f
    drawLine(
        color = MOLTEN_ORANGE.copy(alpha = glowPulse),
        start = chanStart,
        end = chanEnd,
        strokeWidth = chanStroke,
        cap = StrokeCap.Round
    )
    val puffY = center.y - r * 0.95f
    val puffR = r * 0.26f
    val secondPhase = (animPhase + 0.5f) % 1f
    val leftPuff = Offset(center.x - r * 0.42f, puffY)
    val rightPuff = Offset(center.x + r * 0.36f, puffY)
    drawSmokePuff(leftPuff, puffR, animPhase, tokens)
    drawSmokePuff(rightPuff, puffR, secondPhase, tokens)
}

private fun DrawScope.drawFabricatorBuilding(
    tier: BuildingTier,
    center: Offset,
    r: Float,
    tokens: OrbitColorTokens,
    animPhase: Float
) {
    val flashWave = sin(animPhase * FULL_CIRCLE * 6f)
    val flashGate = 0.65f
    val weldFlash = if (flashWave > flashGate) 1f else 0.35f
    when (tier) {
        BuildingTier.TIER_1 -> {
            val bodyPos = Offset(center.x - r * 0.58f, center.y - r * 0.42f)
            val bodySize = Size(r * 1.16f, r * 0.74f)
            val corner = CornerRadius(4f, 4f)
            val winAlpha = 0.65f
            val winPos = Offset(center.x - r * 0.35f, center.y - r * 0.20f)
            val winSize = Size(r * 0.70f, r * 0.28f)
            drawRoundRect(color = STEEL_LIGHT, topLeft = bodyPos, size = bodySize, cornerRadius = corner)
            drawRect(tokens.primaryAccent.copy(alpha = winAlpha), winPos, winSize)
        }
        BuildingTier.TIER_2 -> {
            val archPos = Offset(center.x - r * 0.80f, center.y - r * 0.74f)
            val archSize = Size(r * 1.60f, r * 1.50f)
            val glassAlpha = 0.55f
            val archStroke = 2.6f
            val sparkR = r * 0.16f
            val sparkCenter = Offset(center.x + r * 0.15f, center.y - r * 0.20f)
            drawArc(
                color = GLASS_CYAN.copy(alpha = glassAlpha),
                startAngle = HALF_DEGREES,
                sweepAngle = HALF_DEGREES,
                useCenter = true,
                topLeft = archPos,
                size = archSize
            )
            drawArc(
                color = STEEL_LIGHT,
                startAngle = HALF_DEGREES,
                sweepAngle = HALF_DEGREES,
                useCenter = false,
                topLeft = archPos,
                size = archSize,
                style = Stroke(width = archStroke)
            )
            drawCircle(color = Color.White.copy(alpha = weldFlash), radius = sparkR, center = sparkCenter)
        }
        BuildingTier.TIER_3 -> {
            val bayLeft = center.x - r * 0.86f
            val baySize = Size(r * 1.72f, r * 1.25f)
            val glassAlpha = 0.62f
            val bayStroke = 2.4f
            for (dy in FAB_BAY_SHIFTS) {
                val topY = center.y - r * 0.68f + r * dy
                val pos = Offset(bayLeft, topY)
                drawArc(
                    color = GLASS_CYAN.copy(alpha = glassAlpha),
                    startAngle = HALF_DEGREES,
                    sweepAngle = HALF_DEGREES,
                    useCenter = true,
                    topLeft = pos,
                    size = baySize
                )
                drawArc(
                    color = STEEL_LIGHT,
                    startAngle = HALF_DEGREES,
                    sweepAngle = HALF_DEGREES,
                    useCenter = false,
                    topLeft = pos,
                    size = baySize,
                    style = Stroke(width = bayStroke)
                )
            }
            val spark1R = r * 0.18f
            val spark1Pos = Offset(center.x - r * 0.22f, center.y - r * 0.18f)
            val spark2R = r * 0.16f
            val spark2Pos = Offset(center.x + r * 0.28f, center.y + r * 0.05f)
            drawCircle(Color.White.copy(alpha = weldFlash), spark1R, spark1Pos)
            drawCircle(tokens.primaryAccent.copy(alpha = weldFlash), spark2R, spark2Pos)
        }
    }
}

private fun DrawScope.drawPowerBuilding(
    moduleType: ModuleType,
    tier: BuildingTier,
    center: Offset,
    r: Float,
    tokens: OrbitColorTokens,
    animPhase: Float
) {
    val pulse = 0.70f + 0.30f * sin(animPhase * FULL_CIRCLE * 2f)
    if (moduleType == ModuleType.FUSION_REACTOR || tier == BuildingTier.TIER_3) {
        val domeScale = if (tier == BuildingTier.TIER_3) 0.78f else 0.62f
        val domeR = r * domeScale
        val domeCenter = Offset(center.x, center.y - r * 0.12f)
        val coreAlpha = 0.45f * pulse
        val coreR = domeR * 0.78f
        val ringR = domeR * 0.48f
        val ringStroke = 3.5f
        drawCircle(color = STEEL_MID, radius = domeR, center = domeCenter)
        drawCircle(color = tokens.primaryAccent.copy(alpha = coreAlpha), radius = coreR, center = domeCenter)
        drawCircle(
            color = GLASS_CYAN.copy(alpha = pulse),
            radius = ringR,
            center = domeCenter,
            style = Stroke(width = ringStroke)
        )
        return
    }
    val panelCount = if (tier == BuildingTier.TIER_1) 2 else 4
    val spacing = r * 0.44f
    val startX = center.x - spacing * (panelCount - 1) * 0.5f
    val panelW = r * 0.40f
    val panelH = r * 0.32f
    val halfW = r * 0.20f
    val halfH = r * 0.16f
    val baseY = center.y - r * 0.24f
    val staggerY = r * 0.18f
    val cellStroke = 1.6f
    for (i in 0 until panelCount) {
        val px = startX + i * spacing
        val py = baseY + (if (i % 2 == 0) 0f else staggerY)
        val topLeft = Offset(px - halfW, py - halfH)
        val panelSize = Size(panelW, panelH)
        drawRect(SOLAR_BLUE, topLeft, panelSize)
        drawRect(color = SOLAR_CELL, topLeft = topLeft, size = panelSize, style = Stroke(width = cellStroke))
    }
}

private fun DrawScope.drawStorageOrCoolingBuilding(
    moduleType: ModuleType,
    tier: BuildingTier,
    center: Offset,
    r: Float,
    tokens: OrbitColorTokens,
    animPhase: Float
) {
    val isCryo = moduleType == ModuleType.CRYO_SINK || moduleType == ModuleType.RADIATOR_FIN
    val accent = if (isCryo) GLASS_CYAN else tokens.primaryAccent
    val count = if (tier == BuildingTier.TIER_3) 3 else 2
    val height =
        when (tier) {
            BuildingTier.TIER_1 -> r * 0.45f
            BuildingTier.TIER_2 -> r * 0.92f
            BuildingTier.TIER_3 -> r * 1.05f
        }
    val width = r * 0.36f
    val halfW = width * 0.5f
    val step = r * 0.46f
    val startX = center.x - step * (count - 1) * 0.5f
    val corner = CornerRadius(width * 0.4f, width * 0.4f)
    val gaugeAlpha = 0.78f
    val gaugeHalf = width * 0.22f
    val gaugeW = width * 0.44f
    val gaugeTopFrac = 0.22f
    val gaugeH = height * 0.56f
    val puffOffset = r * 0.10f
    val puffR = r * 0.16f
    val phaseStep = 0.3f
    val baseY = center.y + r * 0.28f
    for (i in 0 until count) {
        val sx = startX + i * step
        val topY = baseY - height
        drawRoundRect(
            color = STEEL_LIGHT,
            topLeft = Offset(sx - halfW, topY),
            size = Size(width, height),
            cornerRadius = corner
        )
        drawRect(
            color = accent.copy(alpha = gaugeAlpha),
            topLeft = Offset(sx - gaugeHalf, topY + height * gaugeTopFrac),
            size = Size(gaugeW, gaugeH)
        )
        if (tier == BuildingTier.TIER_3 || isCryo) {
            val puffPhase = (animPhase + i * phaseStep) % 1f
            drawSmokePuff(Offset(sx, topY - puffOffset), puffR, puffPhase, tokens)
        }
    }
}

private fun DrawScope.drawLaunchPadBuilding(
    tier: BuildingTier,
    center: Offset,
    r: Float,
    tokens: OrbitColorTokens,
    animPhase: Float
) {
    val gantryScale = if (tier == BuildingTier.TIER_3) 1.35f else 1.05f
    val gantryH = r * gantryScale
    val gantryW = r * 0.22f
    val gantryY = center.y - gantryH + r * 0.22f
    val leftGantry = Offset(center.x - r * 0.72f, gantryY)
    val rightGantry = Offset(center.x + r * 0.50f, gantryY)
    drawRect(STEEL_MID, leftGantry, Size(gantryW, gantryH))
    if (tier == BuildingTier.TIER_3) {
        drawRect(STEEL_MID, rightGantry, Size(gantryW, gantryH))
    }
    val hoverBob = if (tier == BuildingTier.TIER_1) 0f else sin(animPhase * FULL_CIRCLE) * r * 0.06f
    if (tier == BuildingTier.TIER_3) {
        val twinH = r * 0.55f
        val leftPos = Offset(center.x - r * 0.22f, center.y - r * 0.42f + hoverBob)
        val rightPos = Offset(center.x + r * 0.22f, center.y - r * 0.52f - hoverBob)
        drawRocketSilhouette(leftPos, twinH, true, tokens)
        drawRocketSilhouette(rightPos, twinH, true, tokens)
    } else {
        val lit = tier == BuildingTier.TIER_2
        val singleH = r * 0.58f
        val pos = Offset(center.x + r * 0.08f, center.y - r * 0.36f + hoverBob)
        drawRocketSilhouette(pos, singleH, lit, tokens)
    }
}

fun DrawScope.drawRocketSilhouette(
    center: Offset,
    height: Float,
    ignited: Boolean,
    tokens: OrbitColorTokens
) {
    val halfW = height * 0.22f
    val topY = center.y - height * 0.65f
    val botY = center.y + height * 0.35f
    val shoulderY = topY + height * 0.32f
    val body =
        Path().apply {
            moveTo(center.x, topY)
            lineTo(center.x + halfW, shoulderY)
            lineTo(center.x + halfW, botY)
            lineTo(center.x - halfW, botY)
            lineTo(center.x - halfW, shoulderY)
            close()
        }
    drawPath(body, ROCKET_WHITE)
    val portR = halfW * 0.42f
    val portPos = Offset(center.x, topY + height * 0.44f)
    drawCircle(tokens.primaryAccent, portR, portPos)

    val finTopY = botY - height * 0.12f
    val finBotY = botY + height * 0.08f
    val finOuter = halfW * 1.6f
    val finStroke = 2.5f
    drawLine(ROCKET_ACCENT, Offset(center.x - halfW, finTopY), Offset(center.x - finOuter, finBotY), finStroke)
    drawLine(ROCKET_ACCENT, Offset(center.x + halfW, finTopY), Offset(center.x + finOuter, finBotY), finStroke)

    if (ignited) {
        val flameHalf = halfW * 0.75f
        val flameTipY = botY + height * 0.65f
        val flame =
            Path().apply {
                moveTo(center.x - flameHalf, botY)
                lineTo(center.x, flameTipY)
                lineTo(center.x + flameHalf, botY)
                close()
            }
        drawPath(flame, MOLTEN_ORANGE)
        val coreAlpha = 0.85f
        val coreR = halfW * 0.55f
        val corePos = Offset(center.x, botY + height * 0.16f)
        drawCircle(MOLTEN_GOLD.copy(alpha = coreAlpha), coreR, corePos)
    }
}

private fun DrawScope.drawSmokePuff(
    origin: Offset,
    radius: Float,
    phase: Float,
    tokens: OrbitColorTokens
) {
    val puffsPerCycle = 6f
    val drift = phase * puffsPerCycle % 1f
    val rise = drift * radius * 2.2f
    val alpha = (1f - drift) * 0.55f
    val tint = if (tokens.isDark) Color.White else STEEL_MID
    val puffR = radius * (0.7f + drift * 0.6f)
    val puffCenter = Offset(origin.x + rise * 0.25f, origin.y - rise)
    drawCircle(color = tint.copy(alpha = alpha), radius = puffR, center = puffCenter)
}

private fun hexPath(
    center: Offset,
    radius: Float
): Path {
    val ySquash = 0.62f
    val path = Path()
    for (i in 0 until HEX_SIDES) {
        val rad = i * FULL_CIRCLE / HEX_SIDES
        val px = center.x + cos(rad) * radius
        val py = center.y + sin(rad) * radius * ySquash
        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    path.close()
    return path
}
