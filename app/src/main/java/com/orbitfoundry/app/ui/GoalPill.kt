package com.orbitfoundry.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.orbitfoundry.app.R
import com.orbitfoundry.sim.Advice
import com.orbitfoundry.sim.BodyId
import com.orbitfoundry.sim.BodyState
import com.orbitfoundry.sim.BottleneckAdvisor
import com.orbitfoundry.sim.Catalog
import com.orbitfoundry.sim.DistrictId
import com.orbitfoundry.sim.Districts
import com.orbitfoundry.sim.GameState
import com.orbitfoundry.sim.Goal
import com.orbitfoundry.sim.GoalTracker
import com.orbitfoundry.sim.ModuleType
import com.orbitfoundry.sim.NumberFormatMode
import com.orbitfoundry.sim.NumberFormatter
import com.orbitfoundry.sim.Problem
import com.orbitfoundry.sim.SiloInputEvent
import com.orbitfoundry.sim.SimInputEvent
import com.orbitfoundry.sim.StatusHealth
import com.orbitfoundry.ui.components.StatusBadgeDot
import com.orbitfoundry.ui.theme.LocalOrbitColors

/** The one thing the pill talks about. */
internal sealed interface PillTopic {
    data class Fix(val advice: Advice) : PillTopic

    data class Next(val goal: Goal) : PillTopic
}

/** Where a tap on the pill leads. */
internal sealed interface PillTarget {
    data class AtPad(val padIndex: Int) : PillTarget

    data class AtDistrict(val district: DistrictId) : PillTarget

    data object InSilo : PillTarget

    data object InResearch : PillTarget
}

internal object PillLogic {
    /** A problem comes first only if the player can do something about it now. Otherwise the goal stays in view. */
    fun topic(
        state: GameState,
        bodyId: BodyId
    ): PillTopic? {
        val advice = BottleneckAdvisor.advise(state.body(bodyId), state)
        // Without space nothing comes of saving up either, so that is always worth a word.
        return if (advice != null && (advice.affordable || advice.problem is Problem.NoSpace)) {
            PillTopic.Fix(advice)
        } else {
            GoalTracker.current(state, bodyId)?.let { PillTopic.Next(it) }
        }
    }

    fun target(
        body: BodyState,
        topic: PillTopic
    ): PillTarget? =
        when (topic) {
            is PillTopic.Fix ->
                if (topic.advice.action is SiloInputEvent || topic.advice.problem is Problem.NoSpace) {
                    PillTarget.InSilo
                } else {
                    topic.advice.action?.let { padOf(it) }?.let { PillTarget.AtPad(it) }
                }
            is PillTopic.Next ->
                when (val goal = topic.goal) {
                    is Goal.BuildFirst -> GoalTracker.placeFor(body, goal.type)?.let { PillTarget.AtPad(it) }
                    is Goal.OpenDistrict -> PillTarget.AtDistrict(goal.district)
                    is Goal.ReachLevel -> PillTarget.AtPad(goal.padIndex)
                    is Goal.Deliver, is Goal.Launch -> PillTarget.InResearch
                }
        }

    /** The building worth pointing out in the menu of an empty pad. */
    fun suggestedBuild(topic: PillTopic?): ModuleType? =
        when (topic) {
            is PillTopic.Fix -> (topic.advice.action as? SimInputEvent.BuildModule)?.moduleType
            is PillTopic.Next -> (topic.goal as? Goal.BuildFirst)?.type
            null -> null
        }

    private fun padOf(action: SimInputEvent): Int? =
        when (action) {
            is SimInputEvent.BuildModule -> action.padIndex
            is SimInputEvent.UpgradeModule -> action.padIndex
            is SimInputEvent.SwapModule -> action.padIndex
            is SimInputEvent.MoveModule -> action.fromPad
            is SimInputEvent.ConvertToFusion -> action.padIndex
            else -> null
        }
}

@Composable
internal fun GoalPill(
    topic: PillTopic,
    body: BodyState,
    mode: NumberFormatMode,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitColors.current
    val shape = RoundedCornerShape(22.dp)
    val problem = (topic as? PillTopic.Fix)?.advice?.problem
    Row(
        modifier =
            modifier
                .widthIn(max = 400.dp)
                .heightIn(min = 44.dp)
                .testTag(OrbitTestTags.GOAL_PILL)
                .clip(shape)
                .background(tokens.surface.copy(alpha = 0.94f))
                .border(1.dp, if (problem == null) tokens.border else tokens.warningAmber, shape)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (problem != null) {
            val label = stringResource(R.string.pill_problem_label)
            StatusBadgeDot(status = badgeFor(problem), contentDescriptionText = label)
        }
        Column(modifier = Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            when (topic) {
                is PillTopic.Fix -> {
                    Text(problemText(topic.advice.problem, body.id), style = MaterialTheme.typography.labelMedium)
                    val fix = topic.advice.action?.let { actionText(it, body) }
                    Text(
                        text = fix ?: stringResource(R.string.advice_space),
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.onSurfaceMuted
                    )
                }
                is PillTopic.Next -> {
                    Text(goalText(topic.goal, mode), style = MaterialTheme.typography.labelMedium)
                    if (topic.goal !is Goal.BuildFirst) GoalProgress(topic.goal.progress.toFloat())
                }
            }
        }
    }
}

@Composable
private fun GoalProgress(fraction: Float) {
    val tokens = LocalOrbitColors.current
    val shape = RoundedCornerShape(3.dp)
    Box(modifier = Modifier.width(200.dp).height(5.dp).clip(shape).background(tokens.background)) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .background(tokens.primaryAccent, shape)
        )
    }
}

private fun badgeFor(problem: Problem): StatusHealth =
    when (problem) {
        is Problem.Overheating -> StatusHealth.HEAT_SOFT_THROTTLED
        is Problem.Freezing -> StatusHealth.FROZEN
        else -> StatusHealth.POWER_SOFT_THROTTLED
    }

@Composable
private fun problemText(
    problem: Problem,
    world: BodyId
): String =
    when (problem) {
        Problem.LowPower -> stringResource(R.string.problem_low_power)
        Problem.DarkNight ->
            stringResource(if (Catalog.bodyDef(world).hasStorms) R.string.problem_storm else R.string.problem_dark)
        is Problem.Overheating ->
            stringResource(R.string.problem_heat, stringResource(districtNameRes(problem.district)))
        is Problem.Freezing ->
            stringResource(R.string.problem_freezing, stringResource(districtNameRes(problem.district)))
        is Problem.MissingInput ->
            stringResource(
                R.string.problem_input,
                stringResource(moduleNameRes(problem.consumer)),
                stringResource(resourceNameRes(problem.resource))
            )
        is Problem.StorageTooSmall ->
            stringResource(R.string.problem_storage, stringResource(resourceNameRes(problem.resource)))
        is Problem.NoSpace ->
            stringResource(R.string.problem_no_space, stringResource(resourceNameRes(problem.resource)))
        is Problem.EmptyRock ->
            stringResource(R.string.problem_rock, stringResource(moduleNameRes(problem.miner)))
    }

@Composable
private fun nameAt(
    body: BodyState,
    padIndex: Int
): String = body.pads[padIndex].activeType?.let { stringResource(moduleNameRes(it)) }.orEmpty()

@Composable
private fun actionText(
    action: SimInputEvent,
    body: BodyState
): String =
    when (action) {
        is SimInputEvent.BuildModule ->
            stringResource(R.string.advice_build, stringResource(moduleNameRes(action.moduleType)))
        is SimInputEvent.UpgradeModule -> stringResource(R.string.advice_upgrade, nameAt(body, action.padIndex))
        is SimInputEvent.SwapModule ->
            stringResource(
                R.string.advice_swap,
                nameAt(body, action.padIndex),
                stringResource(moduleNameRes(action.newModuleType))
            )
        is SimInputEvent.MoveModule -> {
            val district = Districts.districtOf(body.id, action.toPad)
            val place = district?.let { stringResource(districtNameRes(it)) }.orEmpty()
            stringResource(R.string.advice_move, nameAt(body, action.fromPad), place)
        }
        is SimInputEvent.ConvertToFusion -> stringResource(R.string.advice_convert)
        is SiloInputEvent.Upgrade -> stringResource(R.string.advice_upgrade, stringResource(R.string.silo_name))
        is SiloInputEvent.AssignSpace -> stringResource(R.string.advice_space)
        else -> ""
    }

@Composable
private fun goalText(
    goal: Goal,
    mode: NumberFormatMode
): String =
    when (goal) {
        is Goal.BuildFirst -> stringResource(R.string.goal_build, stringResource(moduleNameRes(goal.type)))
        is Goal.OpenDistrict ->
            if (goal.progress >= 1.0) {
                stringResource(R.string.goal_open_ready, stringResource(districtNameRes(goal.district)))
            } else {
                stringResource(
                    R.string.goal_open,
                    stringResource(districtNameRes(goal.district)),
                    NumberFormatter.format(goal.have, mode),
                    NumberFormatter.format(goal.needed, mode),
                    stringResource(resourceNameRes(goal.resource))
                )
            }
        is Goal.Deliver ->
            if (goal.progress >= 1.0) {
                stringResource(R.string.goal_deliver_ready, stringResource(projectNameRes(goal.project)))
            } else {
                stringResource(
                    R.string.goal_deliver,
                    stringResource(projectNameRes(goal.project)),
                    NumberFormatter.format(goal.have, mode),
                    NumberFormatter.format(goal.needed, mode),
                    stringResource(resourceNameRes(goal.resource))
                )
            }
        is Goal.Launch -> stringResource(R.string.goal_launch, stringResource(projectNameRes(goal.project)))
        is Goal.ReachLevel ->
            stringResource(
                R.string.goal_level,
                stringResource(moduleNameRes(goal.type)),
                goal.targetLevel,
                goal.level
            )
    }
