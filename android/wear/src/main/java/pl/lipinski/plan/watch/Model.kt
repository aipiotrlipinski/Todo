package pl.lipinski.plan.watch

import java.time.LocalDate
import java.time.LocalDateTime
import org.json.JSONArray
import org.json.JSONObject

// Format shared with src/watch.ts — change both sides together.

const val ACTIONS = "/plan/actions/"
const val SNAPSHOT = "/plan/snapshot"

enum class Part(val key: String?, val label: String) {
    MORNING("morning", "Rano"),
    DAY("day", "W ciągu dnia"),
    EVENING("evening", "Wieczorem"),
    ANY(null, "Kiedykolwiek"),
}

/** The same hours as dayPart() in src/theme.ts. */
enum class Sky { MORNING, DAY, EVENING, NIGHT }

fun skyAt(hour: Int) = when (hour) {
    in 4..9 -> Sky.MORNING
    in 10..15 -> Sky.DAY
    in 16..20 -> Sky.EVENING
    else -> Sky.NIGHT
}

/** The part of the day routines are meant for right now. */
fun partAt(hour: Int) = when (skyAt(hour)) {
    Sky.MORNING -> Part.MORNING
    Sky.DAY -> Part.DAY
    else -> Part.EVENING
}

data class Routine(val id: String, val name: String, val weekdays: Set<Int>, val part: Part) {
    /** 0 = Monday; empty = every day */
    fun appliesOn(d: LocalDate) = weekdays.isEmpty() || (d.dayOfWeek.value - 1) in weekdays
}

data class Task(
    val id: String,
    val title: String,
    val due: LocalDate?,
    val time: String?,
    val priority: Int,
    val estimate: Int?,
    val color: String?,
    val project: String?,
    val repeats: Boolean,
    val doneOn: LocalDate?,
)

data class Snapshot(
    val green: Boolean,
    val at: Long,
    val routines: List<Routine>,
    val marks: Map<String, Boolean>,
    val tasks: List<Task>,
) {
    companion object {
        fun parse(json: String): Snapshot? = try {
            val o = JSONObject(json)
            Snapshot(
                green = o.optString("style") == "zielen",
                at = o.optLong("at"),
                routines = o.getJSONArray("routines").objects().map { r ->
                    val w = r.optJSONArray("weekdays") ?: JSONArray()
                    Routine(
                        r.getString("id"),
                        r.getString("name"),
                        (0 until w.length()).map { w.getInt(it) }.toSet(),
                        Part.entries.first { it.key == r.text("part") },
                    )
                },
                marks = o.getJSONObject("marks").let { m -> m.keys().asSequence().associateWith { m.getBoolean(it) } },
                tasks = o.getJSONArray("tasks").objects().map { t ->
                    Task(
                        id = t.getString("id"),
                        title = t.getString("title"),
                        due = t.text("due")?.let(LocalDate::parse),
                        time = t.text("time"),
                        priority = t.optInt("priority", 4),
                        estimate = t.optInt("estimate", 0).takeIf { it > 0 },
                        color = t.text("color"),
                        project = t.text("project"),
                        repeats = t.optBoolean("repeats"),
                        doneOn = t.text("doneOn")?.let(LocalDate::parse),
                    )
                },
            )
        } catch (e: Exception) {
            null
        }
    }
}

private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
private fun JSONObject.text(key: String): String? = if (isNull(key)) null else optString(key).ifEmpty { null }

enum class Mark(val key: String) { DONE("done"), MISSED("missed") }

/** Something done on the watch. It waits in the Data Layer until the phone app applies and deletes it. */
sealed interface Action {
    val at: Long
    val path: String
    fun json(): String

    data class RoutineMark(val id: String, val date: LocalDate, val mark: Mark?, override val at: Long) : Action {
        override val path = ACTIONS + "routine-" + safe(id) + "-" + date
        override fun json() = JSONObject().put("type", "routine").put("id", id).put("date", date.toString())
            .put("mark", mark?.key ?: JSONObject.NULL).put("at", at).toString()
    }

    data class TaskDone(val id: String, val due: LocalDate?, val done: Boolean, val day: LocalDate, override val at: Long) : Action {
        override val path = ACTIONS + "task-" + safe(id)
        override fun json() = JSONObject().put("type", "task").put("id", id).put("due", due?.toString() ?: JSONObject.NULL)
            .put("done", done).put("day", day.toString()).put("at", at).toString()
    }

    data class Add(val id: String, val text: String, val day: LocalDate, override val at: Long) : Action {
        override val path = ACTIONS + "add-" + safe(id)
        override fun json() = JSONObject().put("type", "add").put("id", id).put("text", text)
            .put("day", day.toString()).put("at", at).toString()
    }

    companion object {
        private fun safe(id: String) = id.replace(Regex("[^A-Za-z0-9-]"), "_")

        fun parse(json: String): Action? = try {
            val o = JSONObject(json)
            val at = o.getLong("at")
            when (o.getString("type")) {
                "routine" -> RoutineMark(o.getString("id"), LocalDate.parse(o.getString("date")), Mark.entries.find { it.key == o.text("mark") }, at)
                "task" -> TaskDone(o.getString("id"), o.text("due")?.let(LocalDate::parse), o.getBoolean("done"), LocalDate.parse(o.getString("day")), at)
                "add" -> Add(o.getString("id"), o.getString("text"), LocalDate.parse(o.getString("day")), at)
                else -> null
            }
        } catch (e: Exception) {
            null
        }
    }
}

data class RoutineRow(val routine: Routine, val mark: Mark?)
data class TaskRow(val task: Task, val done: Boolean)

/** What the screens show for one day: the phone's list with the watch's own ticks laid over it. */
data class DayView(
    val date: LocalDate,
    /** the current part of the day first, then the rest in order */
    val routines: List<Pair<Part, List<RoutineRow>>>,
    val overdue: List<TaskRow>,
    val today: List<TaskRow>,
    val done: List<TaskRow>,
    val added: List<Action.Add>,
    /** ticks and new tasks the phone has not taken over yet */
    val waiting: Int,
) {
    val routinesDone get() = routines.sumOf { (_, l) -> l.count { it.mark == Mark.DONE } }
    val routinesTotal get() = routines.sumOf { it.second.size }
    val tasksDone get() = done.size + overdue.count { it.done } + today.count { it.done }
    val tasksTotal get() = done.size + overdue.size + today.size
}

fun dayView(s: Snapshot, pending: Map<String, Action>, now: LocalDateTime): DayView {
    val date = now.toLocalDate()
    val marks = pending.values.filterIsInstance<Action.RoutineMark>().filter { it.date == date }.associateBy { it.id }
    val ticks = pending.values.filterIsInstance<Action.TaskDone>().associateBy { it.id }

    val current = partAt(now.hour)
    val rows = s.routines.filter { it.appliesOn(date) }.map { r ->
        val own = marks[r.id]
        val phone = s.marks["${r.id}|$date"]?.let { if (it) Mark.DONE else Mark.MISSED }
        RoutineRow(r, if (own != null) own.mark else phone)
    }.groupBy { it.routine.part }
    val order = listOf(current) + (Part.entries - current)

    val overdue = mutableListOf<TaskRow>()
    val today = mutableListOf<TaskRow>()
    val done = mutableListOf<TaskRow>()
    for (t in s.tasks) {
        val tick = ticks[t.id]?.takeIf { it.due == t.due }
        if (t.doneOn != null && tick?.done != false) {
            if (t.doneOn == date) done += TaskRow(t, true)
            continue
        }
        val due = t.due ?: continue
        if (due > date) continue
        if (tick?.done == true && tick.day != date) continue // ticked on an earlier day, the phone just does not know yet
        val row = TaskRow(t, tick?.done == true)
        if (due < date) overdue += row else today += row
    }
    return DayView(
        date = date,
        routines = order.mapNotNull { p -> rows[p]?.let { p to it } },
        overdue = overdue,
        today = today,
        done = done,
        added = pending.values.filterIsInstance<Action.Add>().sortedByDescending { it.at },
        waiting = pending.size,
    )
}
