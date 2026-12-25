package pl.lipinski.plan.watch

import java.time.LocalDateTime
import java.time.LocalTime

// What the tile shows and what a tap on it means. Drawing: TileLayout.kt, the service: PlanTileService.kt.

/** One row of the tile, always something still to do. */
sealed interface TileItem {
    val title: String
    /** short name used in the id of the tap */
    val key: String

    data class OfRoutine(val routine: Routine) : TileItem {
        override val title get() = routine.name
        override val key get() = "r:${routine.id}"
    }

    data class OfTask(val task: Task, val late: Boolean) : TileItem {
        override val title get() = task.title
        override val key get() = "t:${task.id}"
    }
}

/** The day at one moment: progress of routines and tasks together, and the next two things to tick. */
data class TileFace(val done: Int, val total: Int, val late: Int, val items: List<TileItem>)

/** A task with an hour jumps to the front this long before it. */
private const val SOON = 60

private fun minutes(t: LocalTime) = t.hour * 60 + t.minute
private fun Task.minute(): Int? = try {
    time?.let { minutes(LocalTime.parse(it)) }
} catch (e: java.time.DateTimeException) {
    null
}

fun tileFace(day: DayView, now: LocalDateTime): TileFace {
    // DayView puts the current part first. After it: any time, what was left from earlier, and only then what is still ahead.
    val current = partAt(now.hour)
    val routines = day.routines.sortedBy { (p, _) ->
        when {
            p == current -> 0
            p == Part.ANY -> 1
            p < current -> 2
            else -> 3
        }
    }.flatMap { it.second }.filter { it.mark == null }.map { TileItem.OfRoutine(it.routine) }

    // The plan for today first, so a pile of old tasks does not hide it.
    val open = day.today.filter { !it.done }.map { it.task }
    val soon = open.filter { t -> t.minute()?.let { it <= minutes(now.toLocalTime()) + SOON } == true }.sortedBy { it.minute() }
    val late = day.overdue.filter { !it.done }.map { it.task }
    val tasks = (soon + (open - soon.toSet())).map { TileItem.OfTask(it, false) } + late.map { TileItem.OfTask(it, true) }

    val items = when {
        routines.isEmpty() -> tasks.take(2)
        tasks.isEmpty() -> routines.take(2)
        else -> listOf(routines.first(), tasks.first())
    }
    return TileFace(day.routinesDone + day.tasksDone, day.routinesTotal + day.tasksTotal, late.size, items)
}

/** Moments in the next 24 hours when the tile must look different without anyone touching it. */
fun tileMoments(s: Snapshot, now: LocalDateTime): List<LocalDateTime> {
    val end = now.plusDays(1)
    val days = listOf(now.toLocalDate(), end.toLocalDate())
    val hours = days.flatMap { d -> listOf(0, 4, 10, 16, 21).map { d.atTime(it, 0) } } // midnight and skyAt()
    val tasks = s.tasks.filter { it.doneOn == null && it.due in days }.mapNotNull { t ->
        t.minute()?.let { t.due!!.atStartOfDay().plusMinutes((it - SOON).toLong()) }
    }
    return (hours + tasks).filter { it > now && it <= end }.distinct().sorted().take(16)
}

/** Ids of taps carry the number of taps so far, so the same row can be ticked again after an undo. */
fun tapId(item: TileItem, count: Int) = "tick:$count:${item.key}"
fun undoId(count: Int) = "undo:$count"

/** The change a tap on a row makes, or null when the row is not there to tick any more. */
fun tapAction(tap: String, day: DayView, at: Long): Action? {
    val p = tap.split(":", limit = 4)
    if (p.size != 4 || p[0] != "tick") return null
    return when (p[2]) {
        "r" -> day.routines.flatMap { it.second }.find { it.routine.id == p[3] && it.mark == null }
            ?.let { Action.RoutineMark(it.routine.id, day.date, Mark.DONE, at) }
        "t" -> (day.today + day.overdue).find { it.task.id == p[3] && !it.done }
            ?.let { Action.TaskDone(it.task.id, it.task.due, true, day.date, at) }
        else -> null
    }
}

/** Takes back a tick made with [tapAction]. */
fun Action.undone(at: Long): Action? = when (this) {
    is Action.RoutineMark -> copy(mark = null, at = at)
    is Action.TaskDone -> copy(done = false, at = at)
    is Action.Add -> null
}
