package com.orbitfoundry.app

import com.orbitfoundry.app.ui.crewLineRes
import com.orbitfoundry.app.ui.districtDescRes
import com.orbitfoundry.app.ui.districtNameRes
import com.orbitfoundry.app.ui.evolutionTextOf
import com.orbitfoundry.app.ui.moduleDescRes
import com.orbitfoundry.app.ui.moduleNameRes
import com.orbitfoundry.app.ui.projectClueRes
import com.orbitfoundry.app.ui.projectDescRes
import com.orbitfoundry.app.ui.projectNameRes
import com.orbitfoundry.app.ui.projectRewardRes
import com.orbitfoundry.sim.CrewLine
import com.orbitfoundry.sim.DistrictId
import com.orbitfoundry.sim.EvolutionOption
import com.orbitfoundry.sim.EvolutionTier
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.ProjectId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class TextsTest {
    @Test
    fun everyBuildingHasItsOwnNameAndDescription() {
        val texts = ModuleType.entries.flatMap { listOf(moduleNameRes(it), moduleDescRes(it)) }
        assertEquals(texts.size, texts.toSet().size)
    }

    @Test
    fun everyDistrictAndProjectHasItsOwnTexts() {
        val texts =
            DistrictId.entries.flatMap { listOf(districtNameRes(it), districtDescRes(it)) } +
                ProjectId.entries.flatMap {
                    listOf(projectNameRes(it), projectDescRes(it), projectRewardRes(it), projectClueRes(it))
                }
        assertEquals(texts.size, texts.toSet().size)
    }

    @Test
    fun everyCrewLineHasItsOwnText() {
        assertEquals(CrewLine.entries.size, CrewLine.entries.map { crewLineRes(it) }.toSet().size)
    }

    @Test
    fun everyChoiceHasAText() {
        for (type in ModuleType.entries) {
            for (tier in EvolutionTier.entries) {
                for (option in EvolutionOption.entries) assertNotNull(
                    "$type $tier",
                    evolutionTextOf(type, tier, option)
                )
            }
        }
    }
}
