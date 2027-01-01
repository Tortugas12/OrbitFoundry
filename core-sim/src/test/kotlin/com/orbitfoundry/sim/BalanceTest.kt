package com.orbitfoundry.sim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A choice where one side is simply bigger is no choice, and a problem that solves itself is no puzzle. */
class BalanceTest {
    private val delta = 1e-6
    private val rich = ResourceType.entries.associateWith { 100_000.0 }
    private val solar = ModuleType.SOLAR_ARRAY
    private val radiator = ModuleType.RADIATOR_FIN
    private val factories =
        listOf(
            ModuleType.ORE_EXTRACTOR,
            ModuleType.ALLOY_SMELTER,
            ModuleType.COMPONENT_FAB,
            ModuleType.HULL_SHIPYARD,
            ModuleType.FUEL_REFINERY
        )

    private fun earth(
        vararg modules: Pair<Int, ModuleType>,
        level: Int = 10
    ): GameState =
        TestStates.stateWith(TestStates.body(BodyId.EARTH, *modules, stock = rich, level = level))
            .copy(
                journey = JourneyState(mapOf(ProjectId.BETTER_DRILLING to ProjectState(delivered = 2, isDone = true)))
            )

    private fun GameState.with(
        type: ModuleType,
        tier: EvolutionTier,
        option: EvolutionOption
    ): GameState {
        val body = body(BodyId.EARTH)
        val pads = body.pads.map { if (it.activeType == type) it.withChoice(tier, option) else it }
        return withBody(body.copy(pads = pads))
    }

    /** Lots of power that needs no cooling, one panel on each pad of the ridge. */
    private fun GameState.sunny(): GameState = with(solar, EvolutionTier.VERSION, EvolutionOption.SECOND)

    private val ridge = (9..12).map { it to solar }.toTypedArray()

    private fun budget(state: GameState) = ThrottleCalculator.computeBodyBudget(state.body(BodyId.EARTH), state)

    private fun rate(
        state: GameState,
        type: ModuleType
    ): Double {
        val product = Catalog.moduleDef(type).outputsPerSec.keys.first()
        return BodyProductionStep.computeNetRatesPerSec(state.body(BodyId.EARTH), state).getValue(product)
    }

    /** How the first and the second option do by [measure] in the same place. */
    private fun GameState.compare(
        type: ModuleType,
        tier: EvolutionTier,
        measure: (GameState) -> Double
    ): Pair<Double, Double> =
        measure(with(type, tier, EvolutionOption.FIRST)) to measure(with(type, tier, EvolutionOption.SECOND))

    private fun assertFirst(
        label: String,
        pair: Pair<Double, Double>
    ) = assertTrue("$label: $pair", pair.first > pair.second * CLEARLY)

    private fun assertSecond(
        label: String,
        pair: Pair<Double, Double>
    ) = assertTrue("$label: $pair", pair.second > pair.first * CLEARLY)

    /** Everything good about a building, bigger is better. */
    private fun virtues(
        type: ModuleType,
        tier: EvolutionTier,
        option: EvolutionOption
    ): List<Double> {
        val pad = Pad(0, type, tier.level).withChoice(tier, option)
        val def = checkNotNull(Evolutions.workingDef(pad))
        val perk = checkNotNull(Evolutions.of(type, tier, option)).perk
        val launches = if (def.launchSec > 0.0) def.cargo / def.launchSec else 0.0
        val perFuel = if (def.cargo > 0.0) -def.launchFuel / def.cargo else 0.0
        return ResourceType.entries.map { def.outputsPerSec[it] ?: 0.0 } +
            ResourceType.entries.map { -(def.inputsPerSec[it] ?: 0.0) } +
            EvolutionPerk.entries.map { if (perk == it) 1.0 else 0.0 } +
            listOf(def.powerProduced, -def.powerDemand, -def.heatGenerated, def.coolingProvided) +
            listOf(def.coolingProvided * def.sharedCooling, def.storage, launches, perFuel) +
            listOf(def.help, def.saves, def.savesPower, if (def.helpsEverywhere) 1.0 else 0.0)
    }

    @Test
    fun `no option is simply bigger than the other`() {
        for (type in ModuleType.entries) {
            for (tier in EvolutionTier.entries) {
                if (Evolutions.of(type, tier, EvolutionOption.FIRST) == null) continue
                val both = EvolutionOption.entries.map { virtues(type, tier, it) }
                assertTrue("$type $tier first", both[0].indices.any { both[0][it] > both[1][it] + delta })
                assertTrue("$type $tier second", both[0].indices.any { both[1][it] > both[0][it] + delta })
            }
        }
    }

    @Test
    fun `hot factories win without power and cool ones without cooling`() {
        val tier = EvolutionTier.VERSION
        for (type in factories) {
            val three = (4..6).map { it to type }.toTypedArray()
            // The hottest ones need some help either way.
            val help = if (Catalog.moduleDef(type).heatGenerated > 6.0) arrayOf(8 to radiator) else emptyArray()
            val sunny = earth(*three, *help, *ridge).sunny()
            val cooled = earth(*three, 7 to radiator, 8 to radiator, 9 to solar)
            assertSecond("$type without cooling", sunny.compare(type, tier) { rate(it, type) })
            assertFirst("$type without power", cooled.compare(type, tier) { rate(it, type) })
        }
    }

    @Test
    fun `more goods win with plenty in stock and thrift wins when it runs short`() {
        for (type in listOf(ModuleType.ALLOY_SMELTER, ModuleType.COMPONENT_FAB)) {
            val input = Catalog.moduleDef(type).inputsPerSec.keys.first()
            val state = earth(4 to type, 9 to solar, 5 to radiator)
            val full = state.compare(type, EvolutionTier.SPECIALTY) { rate(it, type) }
            val perInput =
                state.compare(type, EvolutionTier.SPECIALTY) {
                    rate(it, type) /
                        -BodyProductionStep.computeNetRatesPerSec(it.body(BodyId.EARTH), it).getValue(input)
                }
            assertFirst("$type with plenty", full)
            assertSecond("$type for the same goods", perInput)
        }
    }

    @Test
    fun `mirrors need spare cooling and flat panels need none`() {
        val made = { state: GameState -> budget(state).powerProduced }
        val alone = earth(*ridge)
        val cooled = earth(9 to solar, 10 to solar, 11 to radiator)
        assertSecond("four panels without cooling", alone.compare(solar, EvolutionTier.VERSION, made))
        assertFirst("next to a radiator", cooled.compare(solar, EvolutionTier.VERSION, made))
    }

    @Test
    fun `a cryo loop is for few pads and a radiator bank for little power`() {
        val smelter = ModuleType.ALLOY_SMELTER
        val works = arrayOf(4, 5, 6, 7).map { it to smelter }.toTypedArray()
        val fewPads = earth(*works, 8 to radiator, *ridge).sunny()
        val littlePower = earth(4 to smelter, 5 to smelter, 8 to radiator, 9 to solar)
        assertSecond("one pad left", fewPads.compare(radiator, EvolutionTier.VERSION) { rate(it, smelter) })
        assertFirst("one panel", littlePower.compare(radiator, EvolutionTier.VERSION) { rate(it, smelter) })
    }

    @Test
    fun `a focused radiator is best at home and a heat pipe for the whole planet`() {
        val start = earth(4 to radiator, 9 to solar)
        val home = { state: GameState -> budget(state).districts.getValue(DistrictId.EARTH_FOUNDRY_ROW).cooling }
        val everywhere = { state: GameState -> budget(state).districts.values.sumOf { it.cooling } }
        assertFirst("at home", start.compare(radiator, EvolutionTier.SPECIALTY, home))
        assertSecond("everywhere", start.compare(radiator, EvolutionTier.SPECIALTY, everywhere))
    }

    @Test
    fun `baseload is for the quiet hours and a reserve for busy ones`() {
        val smelter = ModuleType.ALLOY_SMELTER
        val start = earth(4 to smelter, 0 to smelter, 5 to radiator, 1 to radiator, 9 to solar)
        assertFirst("quiet", start.compare(solar, EvolutionTier.SPECIALTY) { budget(it).powerProduced })
        val push = SimInputEvent.TriggerOverdrive(DistrictId.EARTH_FOUNDRY_ROW)
        val busy = start.compare(solar, EvolutionTier.SPECIALTY) { rate(TestStates.send(it, push).state, smelter) }
        assertSecond("busy", busy)
    }

    @Test
    fun `reserves push every district and each further one lasts longer`() {
        val one = earth(9 to solar, 0 to solar).with(solar, EvolutionTier.SPECIALTY, EvolutionOption.SECOND)
        val pads = one.body(BodyId.EARTH).pads.map { if (it.index == 0) it.copy(specialty = null) else it }
        val single = one.withBody(one.body(BodyId.EARTH).copy(pads = pads))
        val plain = Overdrive.reachOf(earth(9 to solar).body(BodyId.EARTH))
        val reach = listOf(single, one).map { Overdrive.reachOf(it.body(BodyId.EARTH)) }
        assertEquals(1, plain.districts)
        assertTrue("$reach", reach.all { it.districts == Districts.forBody(BodyId.EARTH).size })
        assertEquals(plain.seconds, reach[0].seconds, delta)
        assertTrue("$reach", reach[1].seconds > reach[0].seconds)
        val pushed = TestStates.send(one, SimInputEvent.TriggerOverdrive(DistrictId.EARTH_QUARRY)).state
        assertTrue(Districts.forBody(BodyId.EARTH).all { Overdrive.isOn(pushed, it.id) })
        assertTrue(Districts.forBody(BodyId.MOON).none { Overdrive.isOn(pushed, it.id) })
        assertEquals(pushed, SaveCodec.decode(SaveCodec.encode(pushed)))
    }

    /** The whole chain on fifteen pads, with four panels on the ridge and two radiators. */
    private fun wholeChain(level: Int): GameState =
        earth(
            0 to ModuleType.ORE_EXTRACTOR,
            1 to ModuleType.ORE_EXTRACTOR,
            2 to ModuleType.ORE_EXTRACTOR,
            3 to radiator,
            4 to ModuleType.ALLOY_SMELTER,
            5 to ModuleType.ALLOY_SMELTER,
            6 to ModuleType.COMPONENT_FAB,
            7 to ModuleType.HULL_SHIPYARD,
            8 to radiator,
            9 to solar,
            10 to solar,
            11 to solar,
            12 to solar,
            13 to ModuleType.FUEL_REFINERY,
            14 to ModuleType.FUEL_REFINERY,
            level = level
        )

    @Test
    fun `power and heat never stop mattering as levels rise`() {
        val young = budget(wholeChain(level = 1))
        assertTrue("four panels just about do: ${young.powerRatio}", young.powerRatio in 1.0..1.2)
        for (level in 2..Catalog.MAX_LEVEL) {
            val grown = budget(wholeChain(level))
            assertTrue("power at level $level", grown.powerRatio <= young.powerRatio + delta)
            for ((id, district) in grown.districts) {
                val before = young.districts.getValue(id)
                assertTrue("$id at level $level", district.thermalRatio <= before.thermalRatio + delta)
            }
        }
    }

    @Test
    fun `heat slows panels and the advice is to cool them`() {
        val hot = earth(9 to solar, 10 to solar, 11 to solar, 0 to ModuleType.ORE_EXTRACTOR, level = 1)
        val state = hot.with(solar, EvolutionTier.VERSION, EvolutionOption.FIRST)
        val spare = budget(state)
        val district = spare.districts.getValue(DistrictId.EARTH_POWER_RIDGE)
        val full = 3 * 12.0 * 1.25 * 1.5
        assertEquals(full * district.thermalThrottle, spare.powerProduced, delta)
        val advice = checkNotNull(BottleneckAdvisor.advise(state.body(BodyId.EARTH), state))
        val fixed = TestStates.send(state, checkNotNull(advice.action))
        assertNull(TestStates.rejection(fixed))
        assertTrue("$advice", budget(fixed.state).powerProduced > spare.powerProduced)
    }

    @Test
    fun `the wind on the ridge carries cooling everywhere, and power wants the same pads`() {
        val here = budget(earth(9 to radiator))
        val elsewhere = budget(earth(4 to radiator))
        val quarry = DistrictId.EARTH_QUARRY
        assertTrue(here.districts.getValue(quarry).cooling > elsewhere.districts.getValue(quarry).cooling)
        for (type in listOf(solar, radiator)) assertTrue(Districts.isFit(DistrictId.EARTH_POWER_RIDGE, type))
    }

    @Test
    fun `higher levels take goods from further down the chain`() {
        for (type in ModuleType.entries) {
            val prices = (1..Catalog.MAX_LEVEL).map { Catalog.moduleCostForLevel(type, it) }
            for ((lower, higher) in prices.zipWithNext()) {
                assertTrue("$type", lower.all { (resource, amount) -> (higher[resource] ?: 0.0) > amount })
            }
            assertTrue("$type", (prices[5][ResourceType.COMPONENTS] ?: 0.0) > 0.0)
            assertTrue("$type", (prices[8][ResourceType.HULLS] ?: 0.0) > 0.0)
        }
        assertEquals(setOf(ResourceType.ORE), Catalog.moduleCostForLevel(ModuleType.ORE_EXTRACTOR, 5).keys)
    }

    @Test
    fun `a full planet still finds a place for its first launch pad`() {
        val types = List(Districts.padCount(BodyId.EARTH)) { factories[it % factories.size] }
        val state = earth(*types.mapIndexed { index, type -> index to type }.toTypedArray())
        val body = state.body(BodyId.EARTH)
        val place = checkNotNull(GoalTracker.placeFor(body, ModuleType.LAUNCH_PAD))
        assertTrue(body.pads.count { it.activeType == body.pads[place].activeType } > 1)
        assertEquals(DistrictId.EARTH_SPACEPORT, Districts.districtOf(BodyId.EARTH, place))
    }

    private companion object {
        /** By how much the better one has to win. */
        const val CLEARLY = 1.05
    }
}
