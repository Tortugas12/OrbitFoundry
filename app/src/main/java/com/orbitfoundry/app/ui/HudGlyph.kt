package com.orbitfoundry.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.ui.theme.HeatRed
import com.orbitfoundry.ui.theme.LocalOrbitColors
import com.orbitfoundry.ui.theme.PowerYellow
import com.orbitfoundry.ui.theme.resourcePicture

/** Each picture has its own shape as well as its own color. The text beside it names the resource. */
@Composable
internal fun ResourceIcon(
    resource: ResourceType,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp
) = Image(painterResource(resourcePicture(resource)), contentDescription = null, modifier = modifier.size(size))

private val bolt =
    listOf(
        Offset(0.58f, 0f),
        Offset(0.20f, 0.56f),
        Offset(0.48f, 0.56f),
        Offset(0.42f, 1f),
        Offset(0.82f, 0.42f),
        Offset(0.52f, 0.42f)
    )

@Composable
internal fun PowerIcon(modifier: Modifier = Modifier) {
    val rim = LocalOrbitColors.current.onSurface
    Canvas(modifier = modifier.size(18.dp)) {
        val shape =
            Path().apply {
                bolt.forEachIndexed { nth, point ->
                    val x = point.x * size.width
                    val y = point.y * size.height
                    if (nth == 0) moveTo(x, y) else lineTo(x, y)
                }
                close()
            }
        drawPath(shape, PowerYellow)
        drawPath(shape, rim, style = Stroke(1.dp.toPx()))
    }
}

/** Red whether a building warms or cools: it only says that the number beside it is about heat. */
@Composable
internal fun HeatIcon(modifier: Modifier = Modifier) {
    val rim = LocalOrbitColors.current.onSurface
    val glass = LocalOrbitColors.current.surface
    Canvas(modifier = modifier.size(18.dp)) {
        val line = 1.dp.toPx()
        val middle = size.width / 2f
        val bulb = Offset(middle, size.height * 0.76f)
        val bulbRadius = size.height * 0.2f
        val top = Offset(middle, size.height * 0.16f)
        val tube = size.width * 0.24f
        // Each shape once wider in the color of the rim and once in its own.
        drawLine(rim, top, bulb, tube + line * 2f, StrokeCap.Round)
        drawCircle(rim, bulbRadius + line, bulb)
        drawLine(glass, top, bulb, tube, StrokeCap.Round)
        drawCircle(HeatRed, bulbRadius, bulb)
        drawLine(HeatRed, Offset(middle, size.height * 0.36f), bulb, tube * 0.6f, StrokeCap.Round)
    }
}

/** An arrow to the left. */
@Composable
internal fun BackIcon(modifier: Modifier = Modifier) {
    val color = LocalOrbitColors.current.primaryAccent
    Canvas(modifier = modifier.size(20.dp)) {
        val line = 2.4.dp.toPx()
        val middle = size.height / 2f
        val tip = Offset(size.width * 0.12f, middle)
        val reach = size.width * 0.32f
        drawLine(color, tip, Offset(size.width * 0.9f, middle), line, StrokeCap.Round)
        drawLine(color, tip, tip + Offset(reach, -reach), line, StrokeCap.Round)
        drawLine(color, tip, tip + Offset(reach, reach), line, StrokeCap.Round)
    }
}
