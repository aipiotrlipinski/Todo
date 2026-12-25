package pl.lipinski.plan.watch

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.widget.FrameLayout
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.wear.protolayout.DeviceParametersBuilders.DeviceParameters
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.tiles.renderer.TileRenderer
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Test

/** Pictures of the tile in every state. The real tile in the watch's own carousel is checked by tile-test.sh. */
class TileTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val app: Context = inst.targetContext
    private val d = LocalDate.now()

    private fun screen(fontScale: Float): DeviceParameters {
        val m = app.resources.displayMetrics
        return DeviceParameters.Builder().setScreenWidthDp((m.widthPixels / m.density).toInt()).setScreenHeightDp((m.heightPixels / m.density).toInt())
            .setScreenDensity(m.density).setFontScale(fontScale).build()
    }

    private fun shot(name: String, layout: LayoutElementBuilders.Layout, fontScale: Float = 1f) {
        val images = tileImages(app, screen(fontScale), "1")
        ActivityScenario.launch(MainActivity::class.java).use { a ->
            a.onActivity { activity ->
                val context = activity.createConfigurationContext(android.content.res.Configuration(activity.resources.configuration).also { it.fontScale = fontScale })
                val root = FrameLayout(activity)
                activity.setContentView(root)
                TileRenderer(context, Executors.newSingleThreadExecutor()) { }.inflateAsync(layout, images, root)
            }
            Thread.sleep(1200)
            val b = inst.uiAutomation.takeScreenshot()
            val dir = File(app.getExternalFilesDir(null), "shots").apply { mkdirs() }
            File(dir, "stan-$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun face(json: String, now: LocalDateTime) = tileFace(dayView(Snapshot.parse(json)!!, emptyMap(), now), now)

    @Test fun states() {
        val t = TileLayout(app.packageName, screen(1f))
        for ((name, hour) in listOf("rano" to 7, "dzien" to 13, "wieczor" to 18, "noc" to 22)) {
            val now = d.atTime(hour, 5)
            shot("zielen-$name", t.layout(true, skyAt(hour), face(sample("zielen", 1), now), 0, hour == 18))
        }
        shot("granat-cofnij", t.layout(false, Sky.DAY, face(sample("granat", 1), d.atTime(13, 5)), 0, true))
        shot("granat-duza-czcionka", t.layout(false, Sky.DAY, face(sample("granat", 1), d.atTime(13, 5)), 0, false), 1.24f)
        shot("wszystko", t.layout(true, Sky.EVENING, TileFace(9, 9, 0, emptyList()), 0, true))
        shot("koniec-z-nieudanymi", t.layout(false, Sky.EVENING, TileFace(8, 9, 0, emptyList()), 0, false))
        shot("pusto", t.layout(false, Sky.DAY, TileFace(0, 0, 0, emptyList()), 0, false))
        shot("jedno", t.layout(true, Sky.DAY, face(sample("zielen", 1), d.atTime(13, 5)).let { it.copy(items = it.items.take(1)) }, 0, false))
        shot("bez-listy", t.noList())
    }
}

/** What the phone does: a fresh list in the Data Layer. Run by tile-test.sh before it looks at the real tile, not with the other tests. */
class TileSeed {
    private val app: Context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun seedNavy() = seed("granat")
    @Test fun seedGreen() = seed("zielen")

    private fun seed(style: String) {
        app.getSharedPreferences("plan", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("tile", Context.MODE_PRIVATE).edit().clear().commit()
        val client = Wearable.getDataClient(app)
        Tasks.await(client.deleteDataItems(Uri.parse("wear://*/plan/"), DataClient.FILTER_PREFIX), 20, TimeUnit.SECONDS)
        val req = PutDataMapRequest.create(SNAPSHOT)
        req.dataMap.putString("json", sample(style, System.currentTimeMillis()))
        Tasks.await(client.putDataItem(req.asPutDataRequest().setUrgent()), 20, TimeUnit.SECONDS)
        Thread.sleep(1500)
    }
}
