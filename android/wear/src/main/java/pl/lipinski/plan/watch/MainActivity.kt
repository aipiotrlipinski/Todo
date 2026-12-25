package pl.lipinski.plan.watch

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue

class MainActivity : ComponentActivity() {
    private val model: PlanModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val state by model.state.collectAsState()
            PlanTheme(green = state.snapshot?.green == true) {
                PlanApp(state, onMark = model::mark, onToggle = model::toggle, onAdd = model::add, onDiscard = model::discard)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        model.tick()
    }
}
