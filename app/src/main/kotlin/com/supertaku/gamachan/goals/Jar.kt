package com.supertaku.gamachan.goals

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.ui.theme.LocalMotion
import kotlinx.coroutines.delay

/** The jar from empty to full, one tenth of its coins more in each. They are made in Blender by `art/cards/jar.py`. */
private val JARS = listOf(
    R.drawable.jar_00, R.drawable.jar_01, R.drawable.jar_02, R.drawable.jar_03, R.drawable.jar_04, R.drawable.jar_05,
    R.drawable.jar_06, R.drawable.jar_07, R.drawable.jar_08, R.drawable.jar_09, R.drawable.jar_10,
)

/** How long each tenth takes to drop in. */
private const val POUR_MILLIS = 75L

/** Which of the jars shows this [part] of a goal. The first coins show at once, and it is full only when all is there. */
internal fun jarLevel(part: Float): Int = when {
    part <= 0f -> 0
    part >= 1f -> JARS.lastIndex
    else -> (part * JARS.lastIndex).toInt().coerceIn(1, JARS.lastIndex - 1)
}

/** What is saved of a goal, as coins in a glass jar. It fills up when it is first seen. The words beside it say the same. */
@Composable
internal fun SavingsJar(part: Float, modifier: Modifier = Modifier) {
    val level = jarLevel(part)
    val motion = LocalMotion.current
    var shown by rememberSaveable { mutableIntStateOf(if (motion) 0 else level) }
    LaunchedEffect(level, motion) {
        if (!motion) shown = level
        while (shown != level) {
            delay(POUR_MILLIS)
            shown += if (shown < level) 1 else -1
        }
    }
    Image(painterResource(JARS[shown]), contentDescription = null, modifier.height(136.dp), contentScale = ContentScale.Fit)
}
