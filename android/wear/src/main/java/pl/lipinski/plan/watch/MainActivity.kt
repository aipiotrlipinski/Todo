package pl.lipinski.plan.watch

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class MainActivity : ComponentActivity() {
    private val model: PlanModel by viewModels()
    private var dictate by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) fromTile(intent)
        setContent {
            val state by model.state.collectAsState()
            PlanTheme(green = state.snapshot?.green == true) {
                PlanApp(
                    state, onMark = model::mark, onToggle = model::toggle, onAdd = model::add, onDiscard = model::discard,
                    dictate = dictate, onDictate = { dictate = false },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        fromTile(intent)
    }

    private fun fromTile(intent: Intent) {
        dictate = intent.getStringExtra(EXTRA_OPEN) == OPEN_ADD
    }

    override fun onResume() {
        super.onResume()
        model.tick()
    }
}
