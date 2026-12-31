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
import java.lang.ref.WeakReference

/** The pictures that a world uses apart from its buildings: the silo, the belts, what they carry and the drone. */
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

        /** Kept while something still shows it, so that a world seen a moment ago is there at once. */
        internal val decoded = mutableMapOf<Boolean, WeakReference<SceneArt>>()

        internal fun load(
            context: Context,
            isModern: Boolean
        ): SceneArt {
            fun picture(
                @DrawableRes id: Int
            ) = ImageBitmap.imageResource(context.resources, id)
            return SceneArt(
                silo = picture(if (isModern) R.drawable.bld_moon_common_silo else R.drawable.bld_earth_common_silo),
                drone = picture(R.drawable.drone_builder),
                sorter = picture(if (isModern) R.drawable.belt_moon_sorter else R.drawable.belt_sorter),
                closedSorter =
                    picture(if (isModern) R.drawable.belt_moon_sorter_closed else R.drawable.belt_sorter_closed),
                cargo = ResourceType.entries.associateWith { picture(resourcePicture(it)) },
                rails = picture(R.drawable.belt_rails),
                tread = picture(R.drawable.belt_tread)
            )
        }
    }
}

/**
 * Decodes the pictures off the main thread. Null until they are ready. The sorters are built along with the silo, so
 * they look as modern as it does.
 */
@Composable
fun rememberSceneArt(isModern: Boolean): State<SceneArt?> {
    val context = LocalContext.current
    return produceState(SceneArt.decoded[isModern]?.get(), context, isModern) {
        val art = SceneArt.decoded[isModern]?.get()
        value = art ?: withContext(Dispatchers.IO) { SceneArt.load(context, isModern) }
        SceneArt.decoded[isModern] = WeakReference(value)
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
