package com.orbitfoundry.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.orbitfoundry.sim.ResourceType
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
