package com.orbitfoundry.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.orbitfoundry.sim.CrewMember
import com.orbitfoundry.ui.R

@DrawableRes
private fun portraitOf(member: CrewMember): Int =
    when (member) {
        CrewMember.DOT -> R.drawable.crew_engineer
        CrewMember.ELLIS -> R.drawable.crew_scientist
        CrewMember.JUNO -> R.drawable.crew_pilot
    }

/** The name is always written next to it, so a screen reader has nothing to say here. */
@Composable
fun CrewPortrait(
    member: CrewMember,
    modifier: Modifier = Modifier
) = Image(
    painter = painterResource(portraitOf(member)),
    contentDescription = null,
    contentScale = ContentScale.Crop,
    modifier = modifier.clip(CircleShape)
)
