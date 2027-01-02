package com.orbitfoundry.sim

/**
 * Codes for trying things out, typed into the settings. Upper and lower case and spaces don't matter.
 *
 * - `SPACEPORT`: all of Earth is open and built, with the way to space still ahead.
 * - `LIFTOFF`: the Moon rocket stands ready to go.
 * - `MOON`: the crew lands on the Moon.
 * - `FUSION`: the same, and Earth knows how to build Fusion Reactors.
 * - `MARS`: the Moon is built up as well, and the crew lands on Mars.
 * - `ROBOTS`: the same, and every world knows how to build Robot Hubs.
 * - `BELT`: Mars is built up as well, and the crew lands in the Belt.
 * - `RECLAIMERS`: the same, and every world knows how to build Reclaimers.
 * - `EUROPA`: the Belt is built up as well, and the crew lands on Europa.
 * - `SUPERCONDUCTORS`: the same, and every world knows how to build Superconductors.
 * - `DYSON`: Europa is built up as well, and the Dyson Sphere can be begun.
 * - `SPHERE`: five parts are at the Sun, and the sixth is ready to switch the sphere on.
 * - `LEVEL 10`: every building and silo is at this level, 1 to 25.
 * - `FILL`: every silo is full.
 * - `HOUR`: one hour goes by at full speed.
 *
 * Codes belong to the standard game. In any other difficulty or challenge mode they do nothing.
 */
object CheatCodes {
    private const val HOUR_MINUTES = 60
    private const val MINUTE_SEC = 60.0
    private const val LEVEL_WORD = "LEVEL"

    internal fun enter(
        state: GameState,
        text: String,
        events: MutableList<SimEmittedEvent>
    ): GameState {
        val isStandard = state.difficulty == Difficulty.RELAXED
        val code = if (isStandard) text.filterNot { it.isWhitespace() }.uppercase() else ""
        val after =
            when {
                code == "HOUR" -> hourLater(state, events)
                code in jumps -> jumps.getValue(code)(state)
                else -> levelIn(code)?.let { atLevel(state, it) } ?: state
            }
        val worked = after != state
        events.add(if (worked) SimEmittedEvent.CodeWorked else rejected)
        return after
    }

    private val jumps: Map<String, (GameState) -> GameState> =
        mapOf(
            "SPACEPORT" to CheatWorlds::withSpaceport,
            "LIFTOFF" to CheatWorlds::readyForMoon,
            "MOON" to CheatWorlds::onMoon,
            "FUSION" to CheatWorlds::withFusion,
            "MARS" to CheatWorlds::onMars,
            "ROBOTS" to CheatWorlds::withRobots,
            "BELT" to CheatWorlds::onBelt,
            "RECLAIMERS" to CheatWorlds::withReclaimers,
            "EUROPA" to CheatWorlds::onEuropa,
            "SUPERCONDUCTORS" to CheatWorlds::withSuperconductors,
            "DYSON" to DysonCheats::withStation,
            "STATION" to DysonCheats::withStation,
            "RING" to { DysonCheats.readyForPart(it, ProjectId.DYSON_RING) },
            "COLLECTOR" to { DysonCheats.readyForPart(it, ProjectId.DYSON_COLLECTOR) },
            "SAIL" to { DysonCheats.readyForPart(it, ProjectId.DYSON_SAIL) },
            "COOLING" to { DysonCheats.readyForPart(it, ProjectId.DYSON_COOLING) },
            "CONTROL" to { DysonCheats.readyForPart(it, ProjectId.DYSON_STATION) },
            "CORE" to { DysonCheats.readyForPart(it, ProjectId.DYSON_CORE) },
            "SPHERE" to { DysonCheats.readyForPart(it, ProjectId.DYSON_CORE) },
            "FILL" to { CheatLevels.onWorlds(it, CheatLevels::filled) }
        )

    private val rejected = SimEmittedEvent.ActionRejected(RejectionReason.UNKNOWN_CODE)

    private fun levelIn(code: String): Int? =
        code.removePrefix(LEVEL_WORD).toIntOrNull()?.takeIf {
            code.startsWith(LEVEL_WORD) && it in 1..Catalog.MAX_LEVEL
        }

    private fun hourLater(
        state: GameState,
        events: MutableList<SimEmittedEvent>
    ): GameState =
        (1..HOUR_MINUTES).fold(state) { current, _ ->
            val step = SimulationEngine.step(current, MINUTE_SEC, shuttlesFly = false)
            events.addAll(step.emittedEvents)
            step.state
        }

    private fun atLevel(
        state: GameState,
        level: Int
    ): GameState {
        val raised =
            CheatLevels.onWorlds(state) { body ->
                val pads = body.pads.map { if (it.activeType == null) it else CheatLevels.atLevel(it, level, body.id) }
                body.copy(pads = pads, silo = CheatLevels.atLevel(body.silo, level, body.id))
            }
        // What is taken down again gives everything back, and that needs a place.
        return raised.bodies.values.filter { it.unlocked }.fold(raised) { current, body ->
            val sources = (1..level).mapNotNull { Modernization.sourceFor(it, body.id) }.distinct()
            val new = sources.mapNotNull { Modernization.materialOf(it) }.filter { it !in body.silo.shares }
            current.withBody(StoragePlanner.withRoomFor(body, current, new))
        }
    }
}
