package pl.lipinski.plan.watch

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import java.time.LocalDateTime
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlanState(
    /** false until the first look into the Data Layer, so "open Plan on the phone" does not flash at start */
    val loaded: Boolean = false,
    val snapshot: Snapshot? = null,
    val pending: Map<String, Action> = emptyMap(),
    val now: LocalDateTime = LocalDateTime.now(),
)

class PlanModel(app: Application) : AndroidViewModel(app), DataClient.OnDataChangedListener {
    private val client = Wearable.getDataClient(app)
    private val cache = app.getSharedPreferences("plan", Application.MODE_PRIVATE)
    private val _state = MutableStateFlow(PlanState())
    val state: StateFlow<PlanState> = _state

    init {
        cache.getString("snapshot", null)?.let(Snapshot::parse)?.let { s -> _state.update { it.copy(snapshot = s, loaded = true) } }
        client.addListener(this).addOnFailureListener { }
        client.getDataItems(Uri.parse("wear://*/plan/"), DataClient.FILTER_PREFIX)
            .addOnSuccessListener { items ->
                items.forEach(::take)
                items.release()
                _state.update { it.copy(loaded = true) }
            }
            .addOnFailureListener { _state.update { it.copy(loaded = true) } }
        viewModelScope.launch {
            while (true) {
                delay(60_000L - System.currentTimeMillis() % 60_000L)
                tick()
            }
        }
    }

    override fun onCleared() {
        client.removeListener(this).addOnFailureListener { }
    }

    /** Keeps "today" right after the watch slept or midnight passed. */
    fun tick() = _state.update { it.copy(now = LocalDateTime.now()) }

    override fun onDataChanged(events: DataEventBuffer) {
        for (e in events) {
            val path = e.dataItem.uri.path ?: continue
            if (e.type == DataEvent.TYPE_CHANGED) take(e.dataItem)
            else if (path.startsWith(ACTIONS)) _state.update { it.copy(pending = it.pending - path) }
        }
    }

    private fun take(item: DataItem) {
        val path = item.uri.path ?: return
        if (path != SNAPSHOT && !path.startsWith(ACTIONS)) return
        val json = DataMapItem.fromDataItem(item).dataMap.getString("json") ?: return
        if (path == SNAPSHOT) {
            val s = Snapshot.parse(json) ?: return
            // Two phones could have written one each; the newer wins.
            if (s.at < (_state.value.snapshot?.at ?: 0)) return
            cache.edit().putString("snapshot", json).apply()
            _state.update { it.copy(snapshot = s) }
        } else {
            val a = Action.parse(json) ?: return
            _state.update { s -> if ((s.pending[path]?.at ?: 0) > a.at) s else s.copy(pending = s.pending + (path to a)) }
        }
    }

    private fun send(a: Action) {
        _state.update { it.copy(pending = it.pending + (a.path to a)) } // show it at once
        val req = PutDataMapRequest.create(a.path)
        req.dataMap.putString("json", a.json())
        client.putDataItem(req.asPutDataRequest().setUrgent()).addOnFailureListener { }
    }

    fun mark(row: RoutineRow, mark: Mark) {
        val date = _state.value.now.toLocalDate()
        send(Action.RoutineMark(row.routine.id, date, if (row.mark == mark) null else mark, System.currentTimeMillis()))
    }

    fun toggle(row: TaskRow) {
        val date = _state.value.now.toLocalDate()
        send(Action.TaskDone(row.task.id, row.task.due, !row.done, date, System.currentTimeMillis()))
    }

    fun add(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        send(Action.Add(UUID.randomUUID().toString(), clean, LocalDateTime.now().toLocalDate(), System.currentTimeMillis()))
    }

    /** Takes back a task that was dictated but not yet picked up by the phone. */
    fun discard(a: Action.Add) {
        _state.update { it.copy(pending = it.pending - a.path) }
        client.deleteDataItems(Uri.parse("wear://*" + a.path)).addOnFailureListener { }
    }
}
