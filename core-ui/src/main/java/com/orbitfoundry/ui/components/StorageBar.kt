package com.orbitfoundry.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.ui.theme.LocalOrbitColors
import com.orbitfoundry.ui.theme.resourceColor

private val emptyPart = Color(0xFF10131C)
private val freePart = Color(0xFF56617A)
private val barHeight = 18.dp
private const val NO_LONGER_FITS = 0.35f

/** How full the space of one resource is. Dark behind in every theme, so that pearl white shows on a light one too. */
@Composable
fun StorageBar(
    resource: ResourceType,
    share: Float,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp
) {
    val shape = RoundedCornerShape(height / 2)
    Box(
        modifier =
            modifier
                .height(height)
                .clip(shape)
                .background(emptyPart)
                .border(1.dp, LocalOrbitColors.current.border, shape)
    ) {
        Box(Modifier.fillMaxWidth(share.coerceIn(0f, 1f)).fillMaxHeight().background(resourceColor(resource)))
    }
}

/**
 * The space of one resource as part of the whole silo: dark is what others have, the lighter part up to [space] is what
 * it may fill, and the colored part is what it has. Faint color past the limit is what would no longer fit.
 */
@Composable
fun SpaceBar(
    resource: ResourceType,
    space: Float,
    filled: Float,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(barHeight / 2)
    val color = resourceColor(resource)
    Canvas(
        modifier =
            modifier
                .height(barHeight)
                .clip(shape)
                .background(emptyPart)
                .border(1.dp, LocalOrbitColors.current.border, shape)
    ) {
        val stock = filled.coerceIn(0f, 1f)

        fun part(
            end: Float,
            shade: Color
        ) = drawRect(shade, size = size.copy(width = size.width * end))
        part(stock, color.copy(alpha = NO_LONGER_FITS))
        part(space, freePart)
        part(minOf(stock, space), color)
    }
}
