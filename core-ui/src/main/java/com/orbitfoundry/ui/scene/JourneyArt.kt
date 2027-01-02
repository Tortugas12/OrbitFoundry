package com.orbitfoundry.ui.scene

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.ui.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference

/** Where the flame comes out of a picture, and how wide it is there. Both in shares of the picture's sides. */
internal class Nozzle(
    val y: Float,
    val width: Float
)

/** Everything on the way to other worlds. Each picture is cut out tightly, so its bottom edge stands on the ground. */
internal enum class JourneyPicture(
    @DrawableRes val res: Int,
    val nozzle: Nozzle? = null
) {
    DRILL_RIG(R.drawable.prj_drill_rig),
    TEST_STAND(R.drawable.prj_engine_test_stand, Nozzle(0.83f, 0.27f)),
    TEST_ROCKET(R.drawable.prj_test_rocket, Nozzle(0.98f, 0.38f)),
    LAUNCH_TABLE(R.drawable.prj_launch_table),
    MOON_ROCKET(R.drawable.prj_moon_rocket, Nozzle(0.985f, 0.85f)),
    BOOSTER(R.drawable.prj_booster, Nozzle(0.98f, 0.75f)),
    SATELLITE(R.drawable.prj_satellite),
    LANDER(R.drawable.prj_moon_lander, Nozzle(0.90f, 0.19f)),
    REACTOR(R.drawable.bld_moon_fusion_reactor),
    PARACHUTE(R.drawable.prj_parachute),
    FLAG(R.drawable.prj_flag),
    EARTH_SHIP(R.drawable.ship_cargo_earth, Nozzle(0.92f, 0.30f)),
    MOON_SHIP(R.drawable.ship_cargo_moon, Nozzle(0.96f, 0.45f)),
    EARTH(R.drawable.planet_earth),
    EARTH_MAP(R.drawable.planet_earth_map),
    MOON(R.drawable.planet_moon),
    MOON_MAP(R.drawable.planet_moon_map),
    MARS_ROCKET(R.drawable.prj_mars_ship, Nozzle(0.985f, 0.42f)),
    MARS_LANDER(R.drawable.prj_mars_lander, Nozzle(0.90f, 0.14f)),
    MARS_SHIP(R.drawable.ship_cargo_mars, Nozzle(0.95f, 0.20f)),
    MARS(R.drawable.planet_mars),
    MARS_MAP(R.drawable.planet_mars_map),
    WEATHER_MAST(R.drawable.prj_weather_mast),
    ROBOTS(R.drawable.bld_mars_robot_hub),
    BELT_ROCKET(R.drawable.prj_belt_ship, Nozzle(0.985f, 0.80f)),
    BELT_LANDER(R.drawable.prj_belt_lander, Nozzle(0.88f, 0.14f)),
    BELT_SHIP(R.drawable.ship_cargo_belt, Nozzle(0.92f, 0.22f)),
    BELT(R.drawable.planet_belt),
    DRIFT_ROCK(R.drawable.prj_drift_rock),
    PROSPECTOR(R.drawable.prj_prospector),
    RECLAIMER(R.drawable.bld_belt_reclaimer),
    EUROPA_ROCKET(R.drawable.prj_europa_ship, Nozzle(0.985f, 0.31f)),
    EUROPA_LANDER(R.drawable.prj_europa_lander, Nozzle(0.90f, 0.14f)),
    EUROPA_SHIP(R.drawable.ship_cargo_europa, Nozzle(0.96f, 0.22f)),
    EUROPA(R.drawable.planet_europa),
    EUROPA_MAP(R.drawable.planet_europa_map),
    JUPITER(R.drawable.planet_jupiter),
    JUPITER_MAP(R.drawable.planet_jupiter_map),
    SUBMARINE(R.drawable.prj_submarine),
    SUPERCONDUCTOR(R.drawable.bld_europa_superconductor),
    FOUNDATION_RING(R.drawable.dys_foundation_ring),
    COLLECTOR(R.drawable.dys_power_collector),
    SAIL(R.drawable.dys_mirror_sail),
    COOLING_RING(R.drawable.dys_cooling_ring),
    STATION(R.drawable.dys_control_station),
    CORE(R.drawable.dys_core),
    SPHERE(R.drawable.dys_sphere),
    CONSTRUCTION_STATION(R.drawable.dys_construction_station)
}

/** The pictures of rockets, landers, cargo ships, projects and worlds. */
class JourneyArt internal constructor(private val pictures: Map<JourneyPicture, ImageBitmap>) {
    internal fun of(picture: JourneyPicture): ImageBitmap = pictures.getValue(picture)

    fun constructionStation(): ImageBitmap = of(JourneyPicture.CONSTRUCTION_STATION)

    fun world(world: BodyId): ImageBitmap =
        when (world) {
            BodyId.EARTH -> of(JourneyPicture.EARTH)
            BodyId.MOON -> of(JourneyPicture.MOON)
            BodyId.MARS -> of(JourneyPicture.MARS)
            BodyId.BELT -> of(JourneyPicture.BELT)
            BodyId.EUROPA -> of(JourneyPicture.EUROPA)
        }

    internal fun worldMap(world: BodyId): ImageBitmap? =
        when (world) {
            BodyId.EARTH -> of(JourneyPicture.EARTH_MAP)
            BodyId.MOON -> of(JourneyPicture.MOON_MAP)
            BodyId.MARS -> of(JourneyPicture.MARS_MAP)
            BodyId.EUROPA -> of(JourneyPicture.EUROPA_MAP)
            BodyId.BELT -> null
        }

    companion object {
        private val oneAtATime = Mutex()

        /** Kept while something still shows it. */
        private var decoded = WeakReference<JourneyArt>(null)

        internal val ready: JourneyArt?
            get() = decoded.get()

        internal suspend fun load(context: Context): JourneyArt =
            oneAtATime.withLock {
                ready ?: withContext(Dispatchers.IO) { decode(context) }.also { decoded = WeakReference(it) }
            }

        private fun decode(context: Context) =
            JourneyArt(
                JourneyPicture.entries.associateWith { picture ->
                    val bitmap = ImageBitmap.imageResource(context.resources, picture.res)
                    // They are also shown very small, where they would flicker otherwise.
                    bitmap.asAndroidBitmap().setHasMipMap(true)
                    bitmap
                }
            )
    }
}

/** Decodes the pictures off the main thread. Null until they are ready. */
@Composable
fun rememberJourneyArt(): State<JourneyArt?> {
    val context = LocalContext.current
    return produceState(JourneyArt.ready, context) { value = JourneyArt.load(context) }
}
