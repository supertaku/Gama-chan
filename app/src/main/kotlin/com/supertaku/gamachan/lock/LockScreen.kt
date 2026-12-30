package com.supertaku.gamachan.lock

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.supertaku.gamachan.R

/** What is shown instead of the app until the owner has proved who they are. Nothing of the records is on it. */
@Composable
fun LockScreen(asking: Boolean, onUnlock: () -> Unit) {
    // Back leaves the app without closing it, so a half-typed form is still there afterwards.
    val activity = LocalActivity.current as ComponentActivity
    BackHandler { activity.moveTaskToBack(true) }
    // The phone asks by itself once, each time the app is come to. After a refusal there is the button.
    var asked by remember { mutableStateOf(false) }
    val waiting by rememberUpdatedState(asking)
    val ask by rememberUpdatedState(onUnlock)
    DisposableEffect(activity) {
        // Told at once of the state the activity is in already.
        val watch = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && !asked) {
                asked = true
                ask()
            }
            // The phone's own screen lock screen stops this one too: that is not the owner leaving.
            if (event == Lifecycle.Event.ON_STOP && !waiting) asked = false
        }
        activity.lifecycle.addObserver(watch)
        onDispose { activity.lifecycle.removeObserver(watch) }
    }

    Surface(Modifier.fillMaxSize().testTag("screen_Lock")) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() },
            )
            Text(stringResource(R.string.lock_locked), style = MaterialTheme.typography.bodyLarge)
            Button(onUnlock, Modifier.heightIn(min = 48.dp).testTag("unlock")) {
                Text(stringResource(R.string.lock_unlock))
            }
        }
    }
}
