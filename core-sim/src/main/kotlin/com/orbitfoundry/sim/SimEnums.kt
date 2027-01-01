package com.orbitfoundry.sim

import kotlinx.serialization.Serializable

@Serializable
enum class BodyId(val index: Int) {
    EARTH(0),
    MOON(1),
    MARS(2),
    BELT(3),
    EUROPA(4)
}

@Serializable
enum class ResourceType {
    ORE,
    ALLOYS,
    COMPONENTS,
    HULLS,
    FUEL,
    HELIUM3,
    SILICA,
    TITANIUM,
    CRYO_ICE
}

@Serializable
enum class ModuleType {
    ORE_EXTRACTOR,
    ALLOY_SMELTER,
    COMPONENT_FAB,
    HULL_SHIPYARD,
    FUEL_REFINERY,
    SOLAR_ARRAY,
    RADIATOR_FIN,
    LAUNCH_PAD,
    HELIUM3_HARVESTER,
    BATTERY_BANK,
    FUSION_REACTOR,
    SILICA_SIFTER,
    WIND_TURBINE,
    ROBOT_HUB,
    TITANIUM_MINER,
    RECLAIMER,
    ICE_DRILL,
    SUPERCONDUCTOR
}

/** Things the player has learned. Knowledge belongs to the player, not to a planet or a universe. */
@Serializable
enum class TechId {
    ROCKETRY,
    FUSION,
    WIND_POWER,
    ROBOTICS,
    RECYCLING,
    SUPERCONDUCTORS
}

@Serializable
enum class UniverseId {
    HOME
}

@Serializable
enum class Difficulty {
    RELAXED
}

@Serializable
enum class StatusHealth {
    BALANCED,
    POWER_SOFT_THROTTLED,
    HEAT_SOFT_THROTTLED,
    BOTH_THROTTLED,
    HOLDING_CARGO,

    /** A drill stands in the cold. */
    FROZEN
}

@Serializable
enum class ThemeId {
    DEEP_SPACE_INDIGO,
    OLED_NEON,
    NASA_CERAMIC
}

@Serializable
enum class NumberFormatMode {
    SHORT_SUFFIX,
    SCIENTIFIC
}

/** How large the bar, the panels and all text are. */
@Serializable
enum class DisplaySize {
    SMALL,
    MEDIUM,
    LARGE
}

@Serializable
enum class RejectionReason {
    INSUFFICIENT_RESOURCES,
    BODY_LOCKED,
    DISTRICT_LOCKED,
    INVALID_PAD,
    PAD_OCCUPIED,
    PAD_EMPTY,
    MODULE_NOT_AVAILABLE,
    MAX_LEVEL_REACHED,
    OVERDRIVE_ON_COOLDOWN,
    SHUTTLE_GONE,
    CHOICE_NOT_OPEN,
    PROJECT_NOT_READY,
    INVALID_SPLIT,
    UNKNOWN_CODE
}

/** From which loss on the player is asked before the space in the silo is split anew. [share] is of the whole silo. */
@Serializable
enum class LossWarning(val share: Double) {
    ALWAYS(0.0),
    TINY(0.001),
    SMALL(0.01),
    LARGE(0.05),
    NEVER(Double.POSITIVE_INFINITY)
}
