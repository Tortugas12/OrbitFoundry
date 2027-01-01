package com.orbitfoundry.ui.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size

/** The shots of a trip from one world to another. */
enum class VoyageStage {
    LIFTOFF,
    SPACE,
    LANDING,

    /** Only on the first visit: a moment to be proud of. */
    ARRIVED
}

data class VoyageMoment(
    val stage: VoyageStage,
    /** From 0 to 1 within the shot. */
    val progress: Float
)

/** What happens when during a trip. The first one to a world takes its time, all later ones are short. */
class VoyageFilm(val isFirst: Boolean) {
    private val lengths: List<Pair<VoyageStage, Float>> =
        if (isFirst) {
            listOf(VoyageStage.LIFTOFF to 7.5f, VoyageStage.SPACE to 6.5f, VoyageStage.LANDING to 7.5f)
        } else {
            listOf(VoyageStage.LIFTOFF to 2.5f, VoyageStage.SPACE to 3f, VoyageStage.LANDING to 2.5f)
        }

    val seconds: Float = lengths.map { it.second }.sum()

    /** The countdown and the first flame. */
    private val ignition = if (isFirst) 0.45f else 0.18f

    fun at(sec: Float): VoyageMoment {
        var start = 0f
        for ((stage, length) in lengths) {
            if (sec < start + length) return VoyageMoment(stage, ((sec - start) / length).coerceIn(0f, 1f))
            start += length
        }
        return VoyageMoment(VoyageStage.ARRIVED, 1f)
    }

    /** Counts down to the liftoff of a first trip. Null when there is nothing to say. */
    fun countdown(moment: VoyageMoment): Int? {
        if (!isFirst || moment.stage != VoyageStage.LIFTOFF || moment.progress >= ignition) return null
        val left = COUNT * (1f - moment.progress / ignition)
        return left.toInt() + 1
    }

    /** How dark it is at the start and the end of a shot, from 0 to 1. */
    fun fade(moment: VoyageMoment): Float {
        if (moment.stage == VoyageStage.ARRIVED) return if (isFirst) 0f else 1f
        // The world that is left comes out of the dark as well, and so does the factory after the landing.
        val fadesOut = moment.stage != VoyageStage.LANDING || !isFirst
        val start = 1f - moment.progress / FADE
        val end = if (fadesOut) 1f - (1f - moment.progress) / FADE else 0f
        return maxOf(start, end).coerceIn(0f, 1f)
    }

    /** 0 on the ground, 1 out of sight. */
    fun height(moment: VoyageMoment): Float =
        when (moment.stage) {
            VoyageStage.LIFTOFF -> {
                val climb = ((moment.progress - ignition) / (1f - ignition)).coerceAtLeast(0f)
                climb * climb
            }
            VoyageStage.SPACE -> 1f
            VoyageStage.LANDING -> {
                val left = (1f - moment.progress / TOUCHDOWN).coerceAtLeast(0f)
                left * left
            }
            VoyageStage.ARRIVED -> 0f
        }

    fun flame(moment: VoyageMoment): Float =
        when (moment.stage) {
            VoyageStage.LIFTOFF -> ((moment.progress / ignition - FLAME_AFTER) / (1f - FLAME_AFTER)).coerceIn(0f, 1f)
            VoyageStage.SPACE -> 1f
            VoyageStage.LANDING -> ((TOUCHDOWN - moment.progress) / FLAME_OUT).coerceIn(0f, 1f)
            VoyageStage.ARRIVED -> 0f
        }

    /** Follows the ship while it is near the ground. */
    fun camera(
        moment: VoyageMoment,
        craft: Rect,
        scene: Size
    ): SceneCamera {
        val near = if (isFirst) FIRST_ZOOM else ZOOM
        val high = height(moment)
        val scale = near + (1f - near) * high
        val middle = Offset(scene.width / 2f, scene.height * CRAFT_AT)
        val target = craft.center - Offset(0f, high * craft.bottom)
        return SceneCamera.clamp(SceneCamera(scale, middle - target * scale), scene, scene)
    }

    private companion object {
        const val COUNT = 3f
        const val FADE = 0.12f
        const val TOUCHDOWN = 0.86f
        const val FLAME_OUT = 0.04f
        const val FLAME_AFTER = 0.45f
        const val FIRST_ZOOM = 2.3f
        const val ZOOM = 1.5f
        const val CRAFT_AT = 0.52f
    }
}
