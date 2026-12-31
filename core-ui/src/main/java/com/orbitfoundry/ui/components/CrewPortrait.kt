package com.orbitfoundry.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.orbitfoundry.sim.CrewMember

private const val HALF_TURN = 180f

/** One look per person: skin, hair or helmet, clothes and what is behind them. */
private class Look(
    val skin: Color,
    val top: Color,
    val clothes: Color,
    val backdrop: Color
)

private val looks: Map<CrewMember, Look> =
    mapOf(
        CrewMember.DOT to Look(Color(0xFFD9A07A), Color(0xFFF2B33D), Color(0xFF3F6FB5), Color(0xFF7C4A2D)),
        CrewMember.ELLIS to Look(Color(0xFF8A5A3C), Color(0xFF2B2230), Color(0xFFF1F4F8), Color(0xFF2F7F79)),
        CrewMember.JUNO to Look(Color(0xFFF0C6A4), Color(0xFF8C3F2B), Color(0xFF5B4636), Color(0xFF3B4C8C))
    )

/** A simple drawn face, until the portraits arrive. */
@Composable
fun CrewPortrait(
    member: CrewMember,
    modifier: Modifier = Modifier
) {
    val look = looks.getValue(member)
    Canvas(modifier = modifier.clip(CircleShape)) {
        drawRect(look.backdrop)
        val shoulders = Offset(size.width * 0.14f, size.height * 0.74f)
        drawOval(look.clothes, shoulders, Size(size.width * 0.72f, size.height * 0.6f))
        val face = Offset(size.width * 0.5f, size.height * 0.48f)
        val faceRadius = size.width * 0.235f
        drawCircle(look.skin, faceRadius, face)
        drawHead(member, look.top, face, faceRadius)
        val eye = Color(0xFF23202A)
        val eyeRadius = size.width * 0.026f
        for (side in listOf(-1f, 1f)) drawCircle(eye, eyeRadius, face + Offset(side * faceRadius * 0.4f, 0f))
        val smile = Size(faceRadius * 0.8f, faceRadius * 0.6f)
        val smileAt = face + Offset(-smile.width / 2f, faceRadius * 0.12f)
        val line = Stroke(size.width * 0.028f, cap = StrokeCap.Round)
        drawArc(eye, 0f, HALF_TURN, useCenter = false, topLeft = smileAt, size = smile, style = line)
    }
}

/** A hard hat, round glasses under dark hair, or a headset. */
private fun DrawScope.drawHead(
    member: CrewMember,
    color: Color,
    face: Offset,
    radius: Float
) {
    val cap = Size(radius * 2.2f, radius * 2.1f)
    val capAt = face - Offset(cap.width / 2f, radius * 1.25f)
    drawArc(color, HALF_TURN, HALF_TURN, useCenter = true, topLeft = capAt, size = cap)
    val line = radius * 0.14f
    when (member) {
        CrewMember.DOT -> {
            val brim = face.y - radius * 0.2f
            val from = Offset(face.x - radius * 1.25f, brim)
            val to = Offset(face.x + radius * 1.25f, brim)
            val thick = radius * 0.22f
            drawLine(color, from, to, thick, StrokeCap.Round)
        }
        CrewMember.ELLIS -> {
            val frame = Color(0xFFF1F4F8)
            val size = radius * 0.3f
            for (side in listOf(-1f, 1f)) {
                val lens = face + Offset(side * radius * 0.4f, 0f)
                drawCircle(frame, size, lens, style = Stroke(line))
            }
        }
        CrewMember.JUNO -> {
            val metal = Color(0xFFD5DAE4)
            val cup = radius * 0.28f
            val arm = face + Offset(radius, radius * 0.1f)
            for (side in listOf(-1f, 1f)) drawCircle(metal, cup, face + Offset(side * radius, 0f))
            val mouth = face + Offset(radius * 0.35f, radius * 0.72f)
            drawLine(metal, arm, mouth, line, StrokeCap.Round)
        }
    }
}
