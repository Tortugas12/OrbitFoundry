package com.orbitfoundry.app

import androidx.compose.ui.geometry.Size
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.ui.canvas.SkyCamera
import com.orbitfoundry.ui.canvas.SkyView
import com.orbitfoundry.ui.scene.VoyageFilm
import com.orbitfoundry.ui.scene.VoyageStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SolarOrbitAndVoyageFixTest {
    @Test
    fun europaOrbitNeverClipsJupiterOnPhoneOrDesktop() {
        val windows = listOf(Size(390f, 844f), Size(1280f, 800f))
        for (window in windows) {
            for (step in 0 until 24) {
                val sec = step * 50.0
                val view = SkyView(SkyCamera.whole(window), sec)
                val dist = (view.center(BodyId.EUROPA) - view.giant).getDistance()
                val minClear = view.giantRadius + view.radius(BodyId.EUROPA)
                assertTrue(
                    "Europa clipped Jupiter at sec=$sec on $window: dist=$dist, minClear=$minClear",
                    dist > minClear
                )
            }
        }
    }

    @Test
    fun repeatVoyageFilmReachesArrivedCleanly() {
        val film = VoyageFilm(isFirst = false)
        assertEquals(VoyageStage.LIFTOFF, film.at(0f).stage)
        assertEquals(VoyageStage.ARRIVED, film.at(film.seconds).stage)
        assertEquals(1f, film.fade(film.at(film.seconds)), 0.001f)
    }
}
