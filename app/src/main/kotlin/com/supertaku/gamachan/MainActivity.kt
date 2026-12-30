package com.supertaku.gamachan

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.supertaku.gamachan.setup.SetupDraft
import com.supertaku.gamachan.setup.SetupScreen
import com.supertaku.gamachan.ui.theme.GamachanTheme
import java.time.LocalDate
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as GamachanApplication
        setContent {
            GamachanTheme {
                // Kept here, above the loading step, so it is restored at once after a rotation.
                var draft by rememberSaveable { mutableStateOf(SetupDraft()) }
                // Null while the database is being read, so setup does not flash on every start.
                val setupFinished by app.store.setupFinished.collectAsState(initial = null)

                when (setupFinished) {
                    null -> Surface(Modifier.fillMaxSize()) {}
                    false -> SetupScreen(
                        draft = draft,
                        onChange = { draft = it },
                        onFinish = {
                            val typed = draft
                            app.saving.launch {
                                app.store.finishSetup(typed.newAccounts(), typed.paySchedule(), LocalDate.now())
                            }
                        },
                    )
                    true -> GamachanApp()
                }
            }
        }
    }
}
