package com.orbitfoundry.sim

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plays the real rules for days, so a change that makes the game drag, rush or get stuck fails here. */
class PacingTest {
    private data class Run(
        val name: String,
        val style: PlayStyle,
        val player: CasualPlayer
    )

    private val runs =
        PlayStyle.entries.flatMap { style -> listOf(1, 2, 4).map { style to it } }.sideBySide { (style, sittings) ->
            Run("$style with $sittings sittings", style, CasualPlayer(style, sittings).also { it.play(DAYS) })
        }

    @Test
    fun `every play style opens all of Earth and builds the whole chain`() {
        for (run in runs) {
            val earth = run.player.state.body(BodyId.EARTH)
            assertTrue("${run.name}: districts", earth.openDistricts.size == Districts.forBody(BodyId.EARTH).size)
            for (type in chain) assertNotNull("${run.name}: $type", run.player.playMinuteOf[type.name])
        }
    }

    @Test
    fun `districts open at the planned moments of play`() {
        for (run in runs) {
            assertMinute(run, DistrictId.EARTH_FOUNDRY_ROW.name, 6..28)
            // Time away fills the storage too, so people who look in often are ready earlier.
            assertMinute(run, DistrictId.EARTH_POWER_RIDGE.name, 25..120)
            assertMinute(run, DistrictId.EARTH_SPACEPORT.name, 25..150)
            assertMinute(run, "LEVEL_5", 12..60)
        }
    }

    @Test
    fun `whatever the shuttles bring, everybody sees the third district in a first long evening`() {
        for (style in PlayStyle.entries) {
            for (seed in 1L..12L) {
                val player = CasualPlayer(style, sessionsPerDay = 1, seed = seed).also { it.play(days = 1) }
                val minute = player.playMinuteOf[DistrictId.EARTH_POWER_RIDGE.name]
                assertTrue("$style with seed $seed: $minute", minute != null && minute in 25..120)
            }
        }
    }

    @Test
    fun `something new happens at least every 45 minutes of play until the spaceport`() {
        for (run in runs) {
            val spaceport = checkNotNull(run.player.playMinuteOf[DistrictId.EARTH_SPACEPORT.name])
            val firsts = run.player.growthMinutes + run.player.playMinuteOf.values
            val moments = firsts.filter { it <= spaceport }.sorted()
            val gap = moments.zipWithNext { a, b -> b - a }.max()
            assertTrue("${run.name}: a gap of $gap minutes", gap <= 45)
        }
    }

    @Test
    fun `the satellite flies on the second or third day`() {
        for (run in runs) {
            val day = run.player.dayOf["DONE_${ProjectId.SATELLITE}"]
            assertTrue("${run.name}: satellite on day $day", day != null && day in 0.4..2.3)
        }
    }

    @Test
    fun `growing players find something new at least every 50 minutes until the satellite`() {
        for (run in runs.filter { it.style != PlayStyle.WIDE }) {
            val satellite = checkNotNull(run.player.playMinuteOf["DONE_${ProjectId.SATELLITE}"])
            val moments = (run.player.growthMinutes + run.player.playMinuteOf.values).filter { it <= satellite }
            val gap = moments.sorted().zipWithNext { a, b -> b - a }.max()
            assertTrue("${run.name}: a gap of $gap minutes", gap <= 50)
        }
    }

    @Test
    fun `every idea comes to every play style and leads to Europa and its Superconductors`() {
        val players =
            PlayStyle.entries.sideBySide { style ->
                // Whoever stays at level 6 on purpose needs more patience.
                val days = if (style == PlayStyle.WIDE) WIDE_DAYS else PATIENT_DAYS
                CasualPlayer(style, sessionsPerDay = 1).also { it.play(days) }
            }
        for ((style, player) in PlayStyle.entries.zip(players)) {
            val journey = player.state.journey
            assertTrue("$style: ${journey.projects}", ProjectId.entries.all { journey.isDone(it) })
        }
    }

    @Test
    fun `growing players reach Mars within a week and find something to do there`() {
        for (run in listOf(
            PlayStyle.GUIDED,
            PlayStyle.CARELESS
        ).sideBySide { it to CasualPlayer(it).also { it.play(7) } }) {
            val (style, player) = run
            val landing = player.dayOf["DONE_${ProjectId.MARS_LANDING}"]
            assertTrue("$style: Mars on day $landing", landing != null && landing in 2.0..7.0)
        }
    }

    @Test
    fun `with some saving, each new planet takes an evening or two`() {
        val styles = listOf(PlayStyle.GUIDED, PlayStyle.CARELESS)
        val players =
            styles.sideBySide { style ->
                CasualPlayer(style, sessionsPerDay = 1, minutesPerDay = WHOLE_DAY).also { it.play(days = 2) }
            }
        for ((style, player) in styles.zip(players)) {
            val worlds =
                listOf(ProjectId.MOON_LANDING, ProjectId.MARS_LANDING, ProjectId.BELT_LANDING, ProjectId.EUROPA_LANDING)
            val landings = worlds.map { checkNotNull(player.playMinuteOf["DONE_$it"]) { "$style: no $it" } }
            for ((from, to) in landings.zipWithNext()) assertTrue("$style: $landings", to - from in 240..600)
        }
    }

    @Test
    fun `nobody maxes out Earth within days and nobody stops growing`() {
        for (run in runs) {
            val pads = run.player.state.body(BodyId.EARTH).builtPads()
            assertTrue("${run.name}: maxed", pads.any { it.level < Catalog.MAX_LEVEL })
            if (run.style != PlayStyle.WIDE) {
                assertTrue("${run.name}: stuck at ${pads.map { it.level }}", pads.map { it.level }.average() >= 12)
            }
        }
    }

    /** Hours in which the factory runs, played in one go. Time away counts for a quarter. */
    @Test
    fun `the Moon takes six to eight hours of a running factory, and there is always something to raise until then`() {
        for (style in PlayStyle.entries) {
            val player = CasualPlayer(style, sessionsPerDay = 1, minutesPerDay = LONG_DAY).also { it.play(days = 1) }
            val landing = checkNotNull(player.playMinuteOf["DONE_${ProjectId.MOON_LANDING}"]) { "$style: no Moon" }
            // Staying at level 6 on purpose takes longer, but gets there.
            val latest = if (style == PlayStyle.WIDE) 660 else 510
            assertTrue("$style: Moon at minute $landing", landing in 330..latest)
            if (style == PlayStyle.WIDE) continue
            val moments = (player.stepMinutes + player.playMinuteOf.values).filter { it <= landing }.sorted()
            val gap = moments.zipWithNext { a, b -> b - a }.max()
            assertTrue("$style: a gap of $gap minutes", gap <= 50)
        }
    }

    @Test
    fun `days of play never produce broken numbers`() {
        for (run in runs) {
            for ((resource, amount) in run.player.state.body(BodyId.EARTH).stockpiles) {
                assertTrue("${run.name}: $resource is $amount", amount.isFinite() && amount >= 0.0)
            }
        }
    }

    private fun assertMinute(
        run: Run,
        event: String,
        range: IntRange
    ) {
        val minute = run.player.playMinuteOf[event]
        assertTrue("${run.name}: $event at minute $minute, planned $range", minute != null && minute in range)
    }

    /** The players don't know of each other, so they can play at the same time. */
    private fun <T, R> List<T>.sideBySide(play: (T) -> R): List<R> = parallelStream().map(play).toList()

    private companion object {
        const val DAYS = 5
        const val PATIENT_DAYS = 16
        const val WIDE_DAYS = 48
        const val LONG_DAY = 720
        const val WHOLE_DAY = 1_440
        val chain =
            listOf(
                ModuleType.ORE_EXTRACTOR,
                ModuleType.ALLOY_SMELTER,
                ModuleType.COMPONENT_FAB,
                ModuleType.HULL_SHIPYARD,
                ModuleType.FUEL_REFINERY,
                ModuleType.RADIATOR_FIN
            )
    }
}
