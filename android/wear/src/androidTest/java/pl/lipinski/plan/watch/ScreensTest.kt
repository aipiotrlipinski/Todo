package pl.lipinski.plan.watch

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import java.io.File
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import org.junit.Rule
import org.junit.Test

/** Opens the app with a sample day, taps through it and saves pictures of every screen. */
class ScreensTest {
    @get:Rule val ui = createEmptyComposeRule()
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val app: Context = inst.targetContext
    private val d = LocalDate.now()

    private fun seed(style: String, at: Long) {
        app.getSharedPreferences("plan", Context.MODE_PRIVATE).edit().putString("snapshot", sample(style, at)).commit()
    }

    private fun shot(name: String) {
        ui.waitForIdle()
        Thread.sleep(700)
        val b = inst.uiAutomation.takeScreenshot()
        val dir = File(app.getExternalFilesDir(null), "shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun walk(style: String) {
        seed(style, System.currentTimeMillis())
        ActivityScenario.launch(MainActivity::class.java).use {
            ui.waitForIdle()
            Thread.sleep(2500)
            shot("$style-1-rutyny")
            ui.onRoot().performTouchInput { swipeUp(durationMillis = 400) }
            shot("$style-2-rutyny-nizej")
            ui.onRoot().performTouchInput { swipeLeft() }
            shot("$style-3-dzis")
            ui.onRoot().performTouchInput { swipeUp(startY = centerY * 1.5f, endY = centerY * 0.7f, durationMillis = 600) }
            shot("$style-4-dzis-nizej")
            ui.onRoot().performTouchInput { swipeUp(durationMillis = 300) }
            shot("$style-5-dzis-dol")
            ui.onRoot().performTouchInput { swipeLeft() }
            shot("$style-6-dodaj")
        }
    }

    @Test fun navy() = walk("granat")
    @Test fun green() = walk("zielen")

    @Test fun timesOfDay() {
        for ((name, hour) in listOf("rano" to 7, "dzien" to 12, "wieczor" to 18)) {
            val now = d.atTime(hour, 0)
            ActivityScenario.launch(MainActivity::class.java).use { a ->
                a.onActivity { it.setContent { PlanTheme(true) { PlanApp(PlanState(true, Snapshot.parse(sample("zielen", 1)), emptyMap(), now), { _, _ -> }, {}, {}, {}) } } }
                Thread.sleep(1200)
                shot("pora-$name")
            }
        }
    }

    @Test fun addedTasksWait() {
        val a = listOf(Action.Add("1", "Kup mleko jutro o 17", d, 2), Action.Add("2", "Zadzwonić do Marka", d, 1)).associateBy { it.path }
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            s.onActivity { it.setContent { PlanTheme(false) { PlanApp(PlanState(true, Snapshot.parse(sample("granat", 1)), a), { _, _ -> }, {}, {}, {}) } } }
            ui.waitForIdle()
            repeat(2) { ui.onRoot().performTouchInput { swipeLeft() }; ui.waitForIdle(); Thread.sleep(500) }
            shot("test-dodane")
            ui.onRoot().performTouchInput { swipeUp(durationMillis = 400) }
            shot("test-dodane-nizej")
        }
    }

    @Test fun tickingWorks() {
        seed("granat", System.currentTimeMillis())
        ActivityScenario.launch(MainActivity::class.java).use {
            ui.waitForIdle()
            val row = isToggleable() and hasText("Siłownia")
            val cross = isToggleable() and hasContentDescription("Nie udało się: Siłownia")
            ui.onAllNodes(row).onFirst().assertIsOff().performClick()
            ui.onAllNodes(row).onFirst().assertIsOn()
            ui.onAllNodes(cross).onFirst().performClick().assertIsOn()
            ui.onAllNodes(row).onFirst().assertIsOff()
            shot("test-rutyna-x")
            ui.onAllNodes(cross).onFirst().performClick().assertIsOff()
        }
    }

    /** The real way in: a list written to the Data Layer; and out: a tick waiting there for the phone. */
    @Test fun dataLayer() {
        val client = Wearable.getDataClient(app)
        app.getSharedPreferences("plan", Context.MODE_PRIVATE).edit().clear().commit()
        ActivityScenario.launch(MainActivity::class.java).use {
            Thread.sleep(3000)
            shot("test-bez-listy")
            val req = PutDataMapRequest.create(SNAPSHOT)
            req.dataMap.putString("json", sample("zielen", System.currentTimeMillis()))
            val item = Tasks.await(client.putDataItem(req.asPutDataRequest().setUrgent()), 20, TimeUnit.SECONDS)
            Log.i("PlanTest", "snapshot written: ${item.uri}")
            ui.waitUntil(15_000) { ui.onAllNodes(hasText("Rutyny")).fetchSemanticsNodes().isNotEmpty() }
            ui.onAllNodes(isToggleable() and hasText("Siłownia")).onFirst().performClick()
            Thread.sleep(2000)
            val items = Tasks.await(client.dataItems, 20, TimeUnit.SECONDS)
            val paths = items.map { it.uri.path }
            items.release()
            Log.i("PlanTest", "items: $paths")
            check(paths.any { it == ACTIONS + "routine-r4-$d" }) { "no action in $paths" }
            // what the phone does after applying it
            Tasks.await(client.deleteDataItems(android.net.Uri.parse("wear://*" + ACTIONS + "routine-r4-$d")), 20, TimeUnit.SECONDS)
            Thread.sleep(1500)
            ui.onAllNodes(isToggleable() and hasText("Siłownia")).onFirst().assertIsOff()
        }
    }
}

/** A day as the phone would send it. */
fun sample(style: String, at: Long, d: LocalDate = LocalDate.now()) = """{"v":1,"style":"$style","at":$at,
  "routines":[
    {"id":"r1","name":"Szklanka wody","weekdays":[],"part":"morning"},
    {"id":"r2","name":"Śniadanie z synem bez telefonu","weekdays":[],"part":"morning"},
    {"id":"r3","name":"Spacer w przerwie","weekdays":[],"part":"day"},
    {"id":"r4","name":"Siłownia","weekdays":[],"part":"evening"},
    {"id":"r5","name":"30 min nauki AI","weekdays":[],"part":"evening"},
    {"id":"r6","name":"Czytanie","weekdays":[],"part":null}],
  "marks":{"r1|$d":true,"r3|$d":false},
  "tasks":[
    {"id":"t0","title":"Przegląd grafiku zmian","due":"$d","time":null,"priority":4,"estimate":null,"color":"#1f5fae","project":"Magazyn","repeats":false,"doneOn":"$d"},
    {"id":"t1","title":"Oddać dokumenty do księgowości","due":"${d.minusDays(2)}","time":null,"priority":1,"estimate":15,"color":"#8e2b4c","project":"Dom","repeats":false,"doneOn":null},
    {"id":"t2","title":"Raport dostaw za tydzień","due":"$d","time":"14:00","priority":2,"estimate":30,"color":"#1f5fae","project":"Magazyn","repeats":false,"doneOn":null},
    {"id":"t3","title":"Kupić mleko i chleb","due":"$d","time":null,"priority":4,"estimate":null,"color":null,"project":null,"repeats":false,"doneOn":null},
    {"id":"t4","title":"Lekcja o promptach","due":"$d","time":"20:30","priority":3,"estimate":30,"color":"#673b7c","project":"Nauka AI","repeats":true,"doneOn":null},
    {"id":"t5","title":"Na jutro","due":"${d.plusDays(1)}","time":null,"priority":4,"estimate":null,"color":null,"project":null,"repeats":false,"doneOn":null}]}"""
