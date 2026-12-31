package com.orbitfoundry.app.ui

import androidx.annotation.StringRes
import com.orbitfoundry.app.R
import com.orbitfoundry.app.viewmodel.GameTab
import com.orbitfoundry.app.viewmodel.TabEntry
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.CrewLine
import com.orbitfoundry.sim.CrewMember
import com.orbitfoundry.sim.EvolutionOption
import com.orbitfoundry.sim.EvolutionTier
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.ProjectId

@StringRes
internal fun worldNameRes(id: BodyId): Int =
    when (id) {
        BodyId.EARTH -> R.string.world_earth
        BodyId.MOON -> R.string.world_moon
        BodyId.MARS -> R.string.world_mars
    }

/** The world's name as it stands in a sentence. */
@StringRes
internal fun worldInTextRes(id: BodyId): Int =
    when (id) {
        BodyId.EARTH -> R.string.world_earth_in_text
        BodyId.MOON -> R.string.world_moon_in_text
        BodyId.MARS -> R.string.world_mars_in_text
    }

/** A factory's tab is called after the world it stands on. */
@StringRes
internal fun tabNameRes(entry: TabEntry): Int =
    when (entry.tab) {
        GameTab.FACTORY -> worldNameRes(entry.world ?: BodyId.EARTH)
        GameTab.SOLAR_SYSTEM -> R.string.tab_solar_system
        GameTab.RESEARCH -> R.string.tab_research
    }

@StringRes
internal fun projectNameRes(id: ProjectId): Int =
    when (id) {
        ProjectId.BETTER_DRILLING -> R.string.project_better_drilling
        ProjectId.ENGINE_TEST_STAND -> R.string.project_engine_test_stand
        ProjectId.TEST_ROCKET -> R.string.project_test_rocket
        ProjectId.SATELLITE -> R.string.project_satellite
        ProjectId.MOON_LANDING -> R.string.project_moon_landing
        ProjectId.FUSION -> R.string.project_fusion
        ProjectId.MARS_LANDING -> R.string.project_mars_landing
        ProjectId.WEATHER_MAST -> R.string.project_weather_mast
        ProjectId.ROBOTICS -> R.string.project_robotics
    }

@StringRes
internal fun projectDescRes(id: ProjectId): Int =
    when (id) {
        ProjectId.BETTER_DRILLING -> R.string.project_better_drilling_desc
        ProjectId.ENGINE_TEST_STAND -> R.string.project_engine_test_stand_desc
        ProjectId.TEST_ROCKET -> R.string.project_test_rocket_desc
        ProjectId.SATELLITE -> R.string.project_satellite_desc
        ProjectId.MOON_LANDING -> R.string.project_moon_landing_desc
        ProjectId.FUSION -> R.string.project_fusion_desc
        ProjectId.MARS_LANDING -> R.string.project_mars_landing_desc
        ProjectId.WEATHER_MAST -> R.string.project_weather_mast_desc
        ProjectId.ROBOTICS -> R.string.project_robotics_desc
    }

@StringRes
internal fun projectRewardRes(id: ProjectId): Int =
    when (id) {
        ProjectId.BETTER_DRILLING -> R.string.project_better_drilling_reward
        ProjectId.ENGINE_TEST_STAND -> R.string.project_engine_test_stand_reward
        ProjectId.TEST_ROCKET -> R.string.project_test_rocket_reward
        ProjectId.SATELLITE -> R.string.project_satellite_reward
        ProjectId.MOON_LANDING -> R.string.project_moon_landing_reward
        ProjectId.FUSION -> R.string.project_fusion_reward
        ProjectId.MARS_LANDING -> R.string.project_mars_landing_reward
        ProjectId.WEATHER_MAST -> R.string.project_weather_mast_reward
        ProjectId.ROBOTICS -> R.string.project_robotics_reward
    }

@StringRes
internal fun projectClueRes(id: ProjectId): Int =
    when (id) {
        ProjectId.BETTER_DRILLING -> R.string.project_better_drilling_clue
        ProjectId.ENGINE_TEST_STAND -> R.string.project_engine_test_stand_clue
        ProjectId.TEST_ROCKET -> R.string.project_test_rocket_clue
        ProjectId.SATELLITE -> R.string.project_satellite_clue
        ProjectId.MOON_LANDING -> R.string.project_moon_landing_clue
        ProjectId.FUSION -> R.string.project_fusion_clue
        ProjectId.MARS_LANDING -> R.string.project_mars_landing_clue
        ProjectId.WEATHER_MAST -> R.string.project_weather_mast_clue
        ProjectId.ROBOTICS -> R.string.project_robotics_clue
    }

@StringRes
internal fun crewNameRes(member: CrewMember): Int =
    when (member) {
        CrewMember.DOT -> R.string.crew_dot
        CrewMember.ELLIS -> R.string.crew_ellis
        CrewMember.JUNO -> R.string.crew_juno
    }

private val crewLines: Map<CrewLine, Int> =
    mapOf(
        CrewLine.WELCOME to R.string.crew_line_welcome,
        CrewLine.FIRST_ALLOYS to R.string.crew_line_first_alloys,
        CrewLine.FOUNDRY_ROW to R.string.crew_line_foundry_row,
        CrewLine.FIRST_HEAT to R.string.crew_line_first_heat,
        CrewLine.LOW_POWER to R.string.crew_line_low_power,
        CrewLine.DRILLING_IDEA to R.string.crew_line_drilling_idea,
        CrewLine.DRILLING_DONE to R.string.crew_line_drilling_done,
        CrewLine.FIRST_CHOICE to R.string.crew_line_first_choice,
        CrewLine.POWER_RIDGE to R.string.crew_line_power_ridge,
        CrewLine.FIRST_HULL to R.string.crew_line_first_hull,
        CrewLine.SPACEPORT to R.string.crew_line_spaceport,
        CrewLine.ENGINE_IDEA to R.string.crew_line_engine_idea,
        CrewLine.ENGINE_DONE to R.string.crew_line_engine_done,
        CrewLine.ROCKET_IDEA to R.string.crew_line_rocket_idea,
        CrewLine.ROCKET_SHORT to R.string.crew_line_rocket_short,
        CrewLine.ROCKET_DONE to R.string.crew_line_rocket_done,
        CrewLine.SATELLITE_DONE to R.string.crew_line_satellite_done,
        CrewLine.MOON_IDEA to R.string.crew_line_moon_idea,
        CrewLine.MOON_DONE to R.string.crew_line_moon_done,
        CrewLine.FIRST_NIGHT to R.string.crew_line_first_night,
        CrewLine.FIRST_HELIUM to R.string.crew_line_first_helium,
        CrewLine.FIRST_CARGO to R.string.crew_line_first_cargo,
        CrewLine.FUSION_IDEA to R.string.crew_line_fusion_idea,
        CrewLine.FUSION_DONE to R.string.crew_line_fusion_done,
        CrewLine.FIRST_MODERN to R.string.crew_line_first_modern,
        CrewLine.MARS_IDEA to R.string.crew_line_mars_idea,
        CrewLine.MARS_DONE to R.string.crew_line_mars_done,
        CrewLine.FIRST_STORM to R.string.crew_line_first_storm,
        CrewLine.FIRST_SILICA to R.string.crew_line_first_silica,
        CrewLine.MAST_DONE to R.string.crew_line_mast_done,
        CrewLine.ROBOTS_IDEA to R.string.crew_line_robots_idea,
        CrewLine.ROBOTS_DONE to R.string.crew_line_robots_done
    )

@StringRes
internal fun crewLineRes(line: CrewLine): Int = crewLines.getValue(line)

internal data class EvolutionText(
    @StringRes val name: Int,
    @StringRes val desc: Int
)

private val evolutionTexts: Map<Pair<ModuleType, EvolutionTier>, List<EvolutionText>> =
    mapOf(
        (ModuleType.ORE_EXTRACTOR to EvolutionTier.VERSION) to
            listOf(
                EvolutionText(R.string.evo_thermal_drill, R.string.evo_thermal_drill_desc),
                EvolutionText(R.string.evo_electric_bore, R.string.evo_electric_bore_desc)
            ),
        (ModuleType.ORE_EXTRACTOR to EvolutionTier.SPECIALTY) to
            listOf(
                EvolutionText(R.string.evo_deep_vein, R.string.evo_deep_vein_desc),
                EvolutionText(R.string.evo_sorter, R.string.evo_sorter_desc)
            ),
        (ModuleType.ALLOY_SMELTER to EvolutionTier.VERSION) to
            listOf(
                EvolutionText(R.string.evo_blast_furnace, R.string.evo_blast_furnace_desc),
                EvolutionText(R.string.evo_induction_smelter, R.string.evo_induction_smelter_desc)
            ),
        (ModuleType.ALLOY_SMELTER to EvolutionTier.SPECIALTY) to
            listOf(
                EvolutionText(R.string.evo_bulk_pour, R.string.evo_bulk_pour_desc),
                EvolutionText(R.string.evo_recycler, R.string.evo_recycler_desc)
            ),
        (ModuleType.COMPONENT_FAB to EvolutionTier.VERSION) to
            listOf(
                EvolutionText(R.string.evo_stamping_press, R.string.evo_stamping_press_desc),
                EvolutionText(R.string.evo_laser_fab, R.string.evo_laser_fab_desc)
            ),
        (ModuleType.COMPONENT_FAB to EvolutionTier.SPECIALTY) to
            listOf(
                EvolutionText(R.string.evo_mass_line, R.string.evo_mass_line_desc),
                EvolutionText(R.string.evo_precision_line, R.string.evo_precision_line_desc)
            ),
        (ModuleType.HULL_SHIPYARD to EvolutionTier.VERSION) to
            listOf(
                EvolutionText(R.string.evo_welding_yard, R.string.evo_welding_yard_desc),
                EvolutionText(R.string.evo_magnetic_dock, R.string.evo_magnetic_dock_desc)
            ),
        (ModuleType.HULL_SHIPYARD to EvolutionTier.SPECIALTY) to
            listOf(
                EvolutionText(R.string.evo_freighter_yard, R.string.evo_freighter_yard_desc),
                EvolutionText(R.string.evo_prototype_yard, R.string.evo_prototype_yard_desc)
            ),
        (ModuleType.FUEL_REFINERY to EvolutionTier.VERSION) to
            listOf(
                EvolutionText(R.string.evo_cracking_tower, R.string.evo_cracking_tower_desc),
                EvolutionText(R.string.evo_electrolyzer, R.string.evo_electrolyzer_desc)
            ),
        (ModuleType.FUEL_REFINERY to EvolutionTier.SPECIALTY) to
            listOf(
                EvolutionText(R.string.evo_booster_fuel, R.string.evo_booster_fuel_desc),
                EvolutionText(R.string.evo_generator_fuel, R.string.evo_generator_fuel_desc)
            ),
        (ModuleType.SOLAR_ARRAY to EvolutionTier.VERSION) to
            listOf(
                EvolutionText(R.string.evo_concentrator, R.string.evo_concentrator_desc),
                EvolutionText(R.string.evo_wide_array, R.string.evo_wide_array_desc)
            ),
        (ModuleType.SOLAR_ARRAY to EvolutionTier.SPECIALTY) to
            listOf(
                EvolutionText(R.string.evo_baseload, R.string.evo_baseload_desc),
                EvolutionText(R.string.evo_reserve, R.string.evo_reserve_desc)
            ),
        (ModuleType.RADIATOR_FIN to EvolutionTier.VERSION) to
            listOf(
                EvolutionText(R.string.evo_radiator_bank, R.string.evo_radiator_bank_desc),
                EvolutionText(R.string.evo_cryo_loop, R.string.evo_cryo_loop_desc)
            ),
        (ModuleType.RADIATOR_FIN to EvolutionTier.SPECIALTY) to
            listOf(
                EvolutionText(R.string.evo_focused, R.string.evo_focused_desc),
                EvolutionText(R.string.evo_heat_pipe, R.string.evo_heat_pipe_desc)
            ),
        (ModuleType.LAUNCH_PAD to EvolutionTier.VERSION) to
            listOf(
                EvolutionText(R.string.evo_rocket_pad, R.string.evo_rocket_pad_desc),
                EvolutionText(R.string.evo_rail_launcher, R.string.evo_rail_launcher_desc)
            ),
        (ModuleType.LAUNCH_PAD to EvolutionTier.SPECIALTY) to
            listOf(
                EvolutionText(R.string.evo_heavy_lifter, R.string.evo_heavy_lifter_desc),
                EvolutionText(R.string.evo_express, R.string.evo_express_desc)
            ),
        (ModuleType.HELIUM3_HARVESTER to EvolutionTier.VERSION) to
            listOf(
                EvolutionText(R.string.evo_sun_baker, R.string.evo_sun_baker_desc),
                EvolutionText(R.string.evo_magnetic_sieve, R.string.evo_magnetic_sieve_desc)
            ),
        (ModuleType.HELIUM3_HARVESTER to EvolutionTier.SPECIALTY) to
            listOf(
                EvolutionText(R.string.evo_deep_plow, R.string.evo_deep_plow_desc),
                EvolutionText(R.string.evo_dust_sorter, R.string.evo_dust_sorter_desc)
            ),
        (ModuleType.BATTERY_BANK to EvolutionTier.VERSION) to
            listOf(
                EvolutionText(R.string.evo_molten_salt, R.string.evo_molten_salt_desc),
                EvolutionText(R.string.evo_flywheels, R.string.evo_flywheels_desc)
            ),
        (ModuleType.BATTERY_BANK to EvolutionTier.SPECIALTY) to
            listOf(
                EvolutionText(R.string.evo_big_bank, R.string.evo_big_bank_desc),
                EvolutionText(R.string.evo_trickle_cells, R.string.evo_trickle_cells_desc)
            ),
        (ModuleType.FUSION_REACTOR to EvolutionTier.VERSION) to
            listOf(
                EvolutionText(R.string.evo_hot_core, R.string.evo_hot_core_desc),
                EvolutionText(R.string.evo_wide_ring, R.string.evo_wide_ring_desc)
            ),
        (ModuleType.FUSION_REACTOR to EvolutionTier.SPECIALTY) to
            listOf(
                EvolutionText(R.string.evo_baseload, R.string.evo_baseload_desc),
                EvolutionText(R.string.evo_reserve, R.string.evo_reserve_desc)
            ),
        (ModuleType.SILICA_SIFTER to EvolutionTier.VERSION) to
            listOf(
                EvolutionText(R.string.evo_shaker, R.string.evo_shaker_desc),
                EvolutionText(R.string.evo_static_screen, R.string.evo_static_screen_desc)
            ),
        (ModuleType.SILICA_SIFTER to EvolutionTier.SPECIALTY) to
            listOf(
                EvolutionText(R.string.evo_wide_funnel, R.string.evo_wide_funnel_desc),
                EvolutionText(R.string.evo_grit_sorter, R.string.evo_grit_sorter_desc)
            ),
        (ModuleType.WIND_TURBINE to EvolutionTier.VERSION) to
            listOf(
                EvolutionText(R.string.evo_fast_rotor, R.string.evo_fast_rotor_desc),
                EvolutionText(R.string.evo_broad_blades, R.string.evo_broad_blades_desc)
            ),
        (ModuleType.WIND_TURBINE to EvolutionTier.SPECIALTY) to
            listOf(
                EvolutionText(R.string.evo_high_tower, R.string.evo_high_tower_desc),
                EvolutionText(R.string.evo_air_mover, R.string.evo_air_mover_desc)
            ),
        (ModuleType.ROBOT_HUB to EvolutionTier.VERSION) to
            listOf(
                EvolutionText(R.string.evo_hydraulic_arms, R.string.evo_hydraulic_arms_desc),
                EvolutionText(R.string.evo_electric_arms, R.string.evo_electric_arms_desc)
            ),
        (ModuleType.ROBOT_HUB to EvolutionTier.SPECIALTY) to
            listOf(
                EvolutionText(R.string.evo_specialists, R.string.evo_specialists_desc),
                EvolutionText(R.string.evo_roaming_robots, R.string.evo_roaming_robots_desc)
            )
    )

private val siloVersions =
    listOf(
        EvolutionText(R.string.evo_deep_vault, R.string.evo_deep_vault_desc),
        EvolutionText(R.string.evo_quick_depot, R.string.evo_quick_depot_desc)
    )

internal fun siloVersionText(option: EvolutionOption): EvolutionText = siloVersions[option.ordinal]

/** Null for a choice this building doesn't have. */
internal fun evolutionTextOf(
    type: ModuleType,
    tier: EvolutionTier,
    option: EvolutionOption
): EvolutionText? = evolutionTexts[type to tier]?.get(option.ordinal)
