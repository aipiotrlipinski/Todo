package pl.lipinski.plan.watch

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.concurrent.futures.CallbackToFutureAdapter
import androidx.wear.protolayout.DeviceParametersBuilders.DeviceParameters
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import com.google.common.util.concurrent.ListenableFuture
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** The tile "Plan – dziś": progress of the day, the next routine and task to tick, dictating a new task. */
class PlanTileService : TileService() {
    // One thread, so ticks tapped quickly one after another are applied in order.
    private val worker = Executors.newSingleThreadExecutor()

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }

    private fun <T : Any> later(name: String, job: () -> T): ListenableFuture<T> = CallbackToFutureAdapter.getFuture { result ->
        worker.execute {
            try {
                result.set(job())
            } catch (e: Exception) {
                result.setException(e)
            }
        }
        name
    }

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest) = later("kafelek") {
        tile(this, requestParams.deviceConfiguration, requestParams.currentState.lastClickableId)
    }

    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> = later("obrazki") {
        tileImages(this, requestParams.deviceConfiguration, requestParams.version)
    }
}

/** The phone sent a new list, or something was ticked in the watch app: the tile shows it at once. */
class PlanListener : WearableListenerService() {
    override fun onDataChanged(events: DataEventBuffer) = refreshTile(this)
}

fun refreshTile(context: Context) = TileService.getUpdater(context).requestUpdate(PlanTileService::class.java)

/** How long the undo button stays on the tile. */
private const val UNDO_MS = 2 * 60_000L

private fun tile(context: Context, screen: DeviceParameters, tap: String): TileBuilders.Tile {
    val link = PlanLink(context)
    val memory = context.getSharedPreferences("tile", Context.MODE_PRIVATE)
    val at = System.currentTimeMillis()
    val now = LocalDateTime.now()
    val (snapshot, waiting) = link.read()
    var pending = waiting

    // The system may hand over the same tap again with a later refresh, hence "last".
    if (snapshot != null && tap.contains(':') && tap != memory.getString("last", null)) {
        val undo = tap.startsWith("undo:")
        val change = if (undo) memory.undo(at)?.undone(at) else tapAction(tap, dayView(snapshot, pending, now), at)
        val e = memory.edit().putString("last", tap)
        if (change != null) {
            link.send(change)
            pending = pending + (change.path to change)
            e.putInt("taps", memory.getInt("taps", 0) + 1)
            if (undo) e.remove("undo") else e.putString("undo", change.json())
        }
        e.commit()
    }

    val layouts = TileLayout(context.packageName, screen)
    val timeline = TimelineBuilders.Timeline.Builder()
    var next = now.plusDays(1)
    if (snapshot == null) {
        timeline.addTimelineEntry(TimelineBuilders.TimelineEntry.Builder().setLayout(layouts.noList()).build())
    } else {
        val taps = memory.getInt("taps", 0)
        val undoEnds = memory.undo(at)?.let { LocalDateTime.ofInstant(Instant.ofEpochMilli(it.at + UNDO_MS), ZoneId.systemDefault()) }
        val moments = (listOfNotNull(undoEnds) + tileMoments(snapshot, now)).distinct().sorted()
        next = moments.last()
        (listOf(now) + moments).forEachIndexed { i, from ->
            val entry = TimelineBuilders.TimelineEntry.Builder().setLayout(
                layouts.layout(snapshot.green, skyAt(from.hour), tileFace(dayView(snapshot, pending, from), from), taps, undoEnds != null && from < undoEnds),
            )
            val time = TimelineBuilders.TimeInterval.Builder().setStartMillis(if (i == 0) 0 else millis(from))
            if (i < moments.size) time.setEndMillis(millis(moments[i]))
            timeline.addTimelineEntry(entry.setValidity(time.build()).build())
        }
    }
    return TileBuilders.Tile.Builder()
        .setResourcesVersion("${context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode}-${screen.screenWidthDp}-${screen.screenDensity}")
        .setFreshnessIntervalMillis(millis(next) - at)
        .setTileTimeline(timeline.build())
        .build()
}

private fun millis(t: LocalDateTime) = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

/** The last tick made on the tile, while it can still be taken back. */
private fun SharedPreferences.undo(at: Long): Action? = getString("undo", null)?.let(Action::parse)?.takeIf { at - it.at in 0 until UNDO_MS }

/** One look into the Data Layer and one write, waiting for the result. The open app listens all the time instead (PlanModel). */
private class PlanLink(context: Context) {
    private val client: DataClient = Wearable.getDataClient(context)
    private val cache = context.getSharedPreferences("plan", Context.MODE_PRIVATE)

    fun read(): Pair<Snapshot?, Map<String, Action>> {
        var snapshot = cache.getString("snapshot", null)?.let(Snapshot::parse)
        val pending = mutableMapOf<String, Action>()
        try {
            val items = Tasks.await(client.getDataItems(Uri.parse("wear://*/plan/"), DataClient.FILTER_PREFIX), 4, TimeUnit.SECONDS)
            try {
                for (item in items) {
                    val path = item.uri.path ?: continue
                    val json = DataMapItem.fromDataItem(item).dataMap.getString("json") ?: continue
                    if (path == SNAPSHOT) {
                        val s = Snapshot.parse(json) ?: continue
                        if (s.at < (snapshot?.at ?: 0)) continue
                        if (s.at > (snapshot?.at ?: 0)) cache.edit().putString("snapshot", json).apply()
                        snapshot = s
                    } else if (path.startsWith(ACTIONS)) {
                        val a = Action.parse(json) ?: continue
                        if ((pending[path]?.at ?: 0) <= a.at) pending[path] = a
                    }
                }
            } finally {
                items.release()
            }
        } catch (e: Exception) {
            // Play services did not answer: the last list is still good.
        }
        return snapshot to pending
    }

    fun send(a: Action) {
        val req = PutDataMapRequest.create(a.path)
        req.dataMap.putString("json", a.json())
        try {
            Tasks.await(client.putDataItem(req.asPutDataRequest().setUrgent()), 3, TimeUnit.SECONDS)
        } catch (e: Exception) {
            // Play services queue it themselves; the tile shows the tick either way.
        }
    }
}
