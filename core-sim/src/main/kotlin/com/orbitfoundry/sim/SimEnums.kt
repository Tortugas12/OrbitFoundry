package com.orbitfoundry.sim

import kotlinx.serialization.Serializable

@Serializable
enum class BodyId(val index: Int) {
    EARTH(0),
    MOON(1),
    MARS(2),
    ASTEROID_BELT(3),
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
    SOLAR_ARRAY,
    FUSION_REACTOR,
    RADIATOR_FIN,
    CRYO_SINK,
    ORE_EXTRACTOR,
    ALLOY_SMELTER,
    COMPONENT_FAB,
    HULL_SHIPYARD,
    FUEL_REFINERY,
    HELIUM3_HARVESTER,
    SILICA_REFINERY,
    TITANIUM_MINER,
    CRYO_EXTRACTOR,
    CARGO_SILO,
    LAUNCH_PAD
}

@Serializable
enum class StatusHealth {
    BALANCED,
    POWER_SOFT_THROTTLED,
    HEAT_SOFT_THROTTLED,
    BOTH_THROTTLED,
    HOLDING_CARGO
}

@Serializable
enum class TechPairId {
    ENERGY_DOCTRINE,
    EXPANSION_DOCTRINE
}

@Serializable
enum class TechChoiceId(val pairId: TechPairId) {
    SOLAR_SUPERCONDUCTORS(TechPairId.ENERGY_DOCTRINE),
    MAGNETIC_CONFINEMENT(TechPairId.ENERGY_DOCTRINE),
    MASS_DRIVER_NETWORK(TechPairId.EXPANSION_DOCTRINE),
    ORBITAL_NANOFAB(TechPairId.EXPANSION_DOCTRINE)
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

@Serializable
enum class FtueStep {
    BUILD_ORE_EXTRACTOR,
    BUILD_ALLOY_SMELTER,
    EXPAND_PRODUCTION,
    ZOOM_OUT_SOLAR_SYSTEM,
    COMPLETE
}

@Serializable
enum class RejectionReason {
    INSUFFICIENT_RESOURCES,
    BODY_LOCKED,
    INVALID_SLOT,
    SLOT_OCCUPIED,
    SLOT_EMPTY,
    MODULE_NOT_ALLOWED_ON_BODY,
    MAX_LEVEL_REACHED,
    MAX_SLOTS_REACHED,
    TECH_CONFLICT,
    TECH_ALREADY_SELECTED,
    OVERDRIVE_ON_COOLDOWN,
    BOOST_NOT_READY,
    DYSON_INCOMPLETE,
    NO_LAUNCH_PAD,
    INVALID_ROUTE,
    NO_PENDING_FTL_PERK,
    PERK_MAXED
}
