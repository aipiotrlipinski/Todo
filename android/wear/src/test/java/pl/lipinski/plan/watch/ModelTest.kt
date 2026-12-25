package pl.lipinski.plan.watch

import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ModelTest {
    private val friday = LocalDate.parse("2026-12-25")
    private fun at(hour: Int, d: LocalDate = friday) = LocalDateTime.of(d, java.time.LocalTime.of(hour, 0))
    private fun task(id: String, due: String?, doneOn: String? = null) =
        Task(id, id, due?.let(LocalDate::parse), null, 4, null, null, null, false, doneOn?.let(LocalDate::parse))
    private fun snap(tasks: List<Task> = emptyList(), routines: List<Routine> = emptyList(), marks: Map<String, Boolean> = emptyMap()) =
        Snapshot(false, 1, routines, marks, tasks)
    private fun pending(vararg a: Action) = a.associateBy { it.path }

    @Test fun readsWhatThePhoneSends() {
        // The shape produced by buildSnapshot() in src/watch.ts
        val s = Snapshot.parse(
            """{"v":1,"style":"zielen","at":5,"routines":[{"id":"r","name":"Woda","weekdays":[],"part":null},{"id":"g","name":"Siłownia","weekdays":[0,4],"part":"evening"}],
            "marks":{"r|2026-12-25":false},"tasks":[{"id":"t","title":"Raport","due":"2026-12-24","time":"17:00","priority":1,"estimate":30,"color":"#1f5fae","project":"Magazyn","repeats":true,"doneOn":null}]}""",
        )!!
        assertEquals(true, s.green)
        assertEquals(listOf(Part.ANY, Part.EVENING), s.routines.map { it.part })
        assertEquals(LocalDate.parse("2026-12-24"), s.tasks[0].due)
        assertNull(s.tasks[0].doneOn)
        assertNull(Snapshot.parse("{}"))
    }

    @Test fun splitsTasksByDayAndMovesOnWithoutThePhone() {
        val s = snap(listOf(task("late", "2026-12-23"), task("now", "2026-12-25"), task("next", "2026-12-26"), task("done", "2026-12-25", "2026-12-25")))
        val today = dayView(s, emptyMap(), at(9))
        assertEquals(listOf("late"), today.overdue.map { it.task.id })
        assertEquals(listOf("now"), today.today.map { it.task.id })
        assertEquals(1 to 3, today.tasksDone to today.tasksTotal)
        val tomorrow = dayView(s, emptyMap(), at(9, friday.plusDays(1)))
        assertEquals(listOf("late", "now"), tomorrow.overdue.map { it.task.id })
        assertEquals(listOf("next"), tomorrow.today.map { it.task.id })
        assertEquals(0, tomorrow.done.size)
    }

    @Test fun ownTicksShowAtOnceAndCanBeUndone() {
        val s = snap(listOf(task("a", "2026-12-25"), task("b", "2026-12-25", "2026-12-25")))
        val v = dayView(s, pending(Action.TaskDone("a", friday, true, friday, 9), Action.TaskDone("b", friday, false, friday, 9)), at(9))
        assertEquals(listOf("a" to true, "b" to false), v.today.map { it.task.id to it.done })
        assertEquals(0, v.done.size)
        // ticked yesterday, phone still closed: does not come back as overdue
        val next = dayView(s, pending(Action.TaskDone("a", friday, true, friday, 9)), at(9, friday.plusDays(1)))
        assertEquals(0, next.overdue.size)
        // a repeating task already moved by the phone: the old tick does not cover the new date
        val moved = dayView(snap(listOf(task("a", "2026-12-25"))), pending(Action.TaskDone("a", friday.minusDays(1), true, friday, 9)), at(9))
        assertEquals(false, moved.today[0].done)
    }

    @Test fun routinesForTheDayWithTheCurrentPartFirst() {
        val rs = listOf(
            Routine("m", "Woda", emptySet(), Part.MORNING), Routine("e", "Siłownia", setOf(0, 4), Part.EVENING), Routine("w", "Sobota", setOf(5), Part.DAY),
        )
        val v = dayView(snap(routines = rs, marks = mapOf("m|2026-12-25" to true)), pending(Action.RoutineMark("e", friday, Mark.MISSED, 3)), at(19))
        assertEquals(listOf(Part.EVENING, Part.MORNING), v.routines.map { it.first })
        assertEquals(listOf(Mark.MISSED, Mark.DONE), v.routines.map { it.second[0].mark })
        val cleared = dayView(snap(routines = rs, marks = mapOf("m|2026-12-25" to true)), pending(Action.RoutineMark("m", friday, null, 3)), at(8))
        assertNull(cleared.routines[0].second[0].mark)
    }

    @Test fun actionsSurviveTheTrip() {
        val all = listOf(
            Action.RoutineMark("r", friday, null, 1), Action.RoutineMark("r", friday, Mark.DONE, 1),
            Action.TaskDone("t", null, true, friday, 2), Action.Add("n", "kup „mleko”", friday, 3),
        )
        assertEquals(all, all.map { Action.parse(it.json()) })
        assertNull(Action.parse("nic"))
    }
}
