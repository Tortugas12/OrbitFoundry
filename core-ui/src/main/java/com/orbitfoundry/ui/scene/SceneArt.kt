package com.orbitfoundry.ui.scene

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import com.orbitfoundry.sim.ResourceType
import com.orbitfoundry.ui.R
import com.orbitfoundry.ui.theme.resourcePicture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The pictures that every planet uses: the silo, the belts, what they carry and the builder drone. */
class SceneArt internal constructor(
    val silo: ImageBitmap,
    val drone: ImageBitmap,
    internal val sorter: ImageBitmap,
    internal val closedSorter: ImageBitmap,
    internal val cargo: Map<ResourceType, ImageBitmap>,
    rails: ImageBitmap,
    tread: ImageBitmap
) {
    /** One picture of a belt repeats along its length. */
    internal val beltHeight = rails.height.toFloat()
    internal val beltTile = rails.width.toFloat()
    internal val railBrush = repeating(rails)
    internal val treadBrush = repeating(tread)

    companion object {
        private fun repeating(picture: ImageBitmap) =
            ShaderBrush(ImageShader(picture, TileMode.Repeated, TileMode.Clamp))

        internal fun load(context: Context): SceneArt {
            fun picture(
                @DrawableRes id: Int
            ) = ImageBitmap.imageResource(context.resources, id)
            return SceneArt(
                silo = picture(R.drawable.bld_earth_common_silo),
                drone = picture(R.drawable.drone_builder),
                sorter = picture(R.drawable.belt_sorter),
                closedSorter = picture(R.drawable.belt_sorter_closed),
                cargo = ResourceType.entries.associateWith { picture(resourcePicture(it)) },
                rails = picture(R.drawable.belt_rails),
                tread = picture(R.drawable.belt_tread)
            )
        }
    }
}

/** Decodes the pictures off the main thread. Null until they are ready. */
@Composable
fun rememberSceneArt(): State<SceneArt?> {
    val context = LocalContext.current
    return produceState<SceneArt?>(null, context) {
        value = withContext(Dispatchers.IO) { SceneArt.load(context) }
    }
}

/** Draws a whole picture into [frame], stretched to fill it. */
internal fun DrawScope.drawPicture(
    picture: ImageBitmap,
    frame: Rect,
    alpha: Float = 1f,
    filter: ColorFilter? = null
) {
    withTransform({
        translate(frame.left, frame.top)
        scale(frame.width / picture.width, frame.height / picture.height, Offset.Zero)
    }) {
        drawImage(picture, alpha = alpha, colorFilter = filter)
    }
}

/** The same with the middle and the size given. */
internal fun DrawScope.drawPicture(
    picture: ImageBitmap,
    center: Offset,
    size: Size,
    alpha: Float = 1f
) = drawPicture(picture, Rect(center - Offset(size.width / 2f, size.height / 2f), size), alpha)
