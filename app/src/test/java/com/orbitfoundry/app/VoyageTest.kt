package com.orbitfoundry.app

import com.orbitfoundry.ui.scene.VoyageFilm
import com.orbitfoundry.ui.scene.VoyageStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The trip between two worlds. */
class VoyageTest {
    private val first = VoyageFilm(isFirst = true)
    private val later = VoyageFilm(isFirst = false)

    private fun moments(film: VoyageFilm) = (0..(film.seconds * 20).toInt()).map { it / 20f to film.at(it / 20f) }

    @Test
    fun aFirstTripTakesItsTimeAndLaterOnesAreShort() {
        assertTrue(first.seconds > 2.5f * later.seconds)
        assertTrue(later.seconds < 9f)
    }

    @Test
    fun everyTripStartsAndEndsOnTheGround() {
        for (film in listOf(first, later)) {
            assertEquals(0f, film.height(film.at(0f)), 0f)
            val end = film.at(film.seconds)
            assertEquals(VoyageStage.ARRIVED, end.stage)
            assertEquals(0f, film.height(end), 0f)
            assertEquals("the engine is off", 0f, film.flame(end), 0f)
            val stages = moments(film).map { it.second.stage }.distinct()
            assertEquals(VoyageStage.entries.toList(), stages)
        }
    }

    @Test
    fun theShipNeverJumpsWhileItCanBeSeen() {
        for (film in listOf(first, later)) {
            for ((before, after) in moments(film).zipWithNext()) {
                if (before.second.stage != after.second.stage) continue
                val step = film.height(after.second) - film.height(before.second)
                assertTrue("at ${after.first}: $step", step in -0.1f..0.1f)
            }
        }
    }

    @Test
    fun everyCutIsDark() {
        for (film in listOf(first, later)) {
            val cuts = moments(film).zipWithNext().filter { (a, b) -> a.second.stage != b.second.stage }
            // The first crew goes on to celebrate where it has landed. Later ones are back in the factory.
            for ((before, after) in cuts.filter { !film.isFirst || it.second.second.stage != VoyageStage.ARRIVED }) {
                assertTrue(film.fade(before.second) > 0.6f)
                assertTrue(film.fade(after.second) > 0.6f)
            }
        }
    }

    @Test
    fun onlyAFirstTripCountsDown() {
        val counted = moments(first).mapNotNull { first.countdown(it.second) }.distinct().filter { it <= 3 }
        assertEquals(listOf(3, 2, 1), counted)
        for ((_, moment) in moments(later)) assertNull(later.countdown(moment))
    }
}
