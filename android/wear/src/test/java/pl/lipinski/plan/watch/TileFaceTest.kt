package pl.lipinski.plan.watch

import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TileFaceTest {
    private val friday = LocalDate.parse("2026-12-25")
    private fun at(hour: Int, minute: Int = 0): LocalDateTime = friday.atTime(hour, minute)
    private fun task(id: String, due: LocalDate = friday, time: String? = null, doneOn: LocalDate? = null) =
        Task(id, id, due, time, 4, null, null, null, false, doneOn)
    private val routines = listOf(
        Routine("rano", "Woda", emptySet(), Part.MORNING),
        Routine("dzien", "Spacer", emptySet(), Part.DAY),
        Routine("wieczor", "Siłownia", emptySet(), Part.EVENING),
        Routine("kiedys", "Czytanie", emptySet(), Part.ANY),
    )
    private fun day(now: LocalDateTime, tasks: List<Task> = emptyList(), rs: List<Routine> = emptyList(), marks: Map<String, Boolean> = emptyMap()) =
        dayView(Snapshot(false, 1, rs, marks, tasks), emptyMap(), now)
    private fun keys(now: LocalDateTime, d: DayView) = tileFace(d, now).items.map { it.key }

    @Test fun oneRoutineAndOneTask() {
        assertEquals(listOf("r:rano", "t:a"), keys(at(8), day(at(8), listOf(task("a"), task("b")), routines)))
        assertEquals(listOf("r:dzien", "t:a"), keys(at(12), day(at(12), listOf(task("a")), routines)))
        assertEquals(listOf("t:a", "t:b"), keys(at(8), day(at(8), listOf(task("a"), task("b"), task("c")))))
        assertEquals(listOf("r:rano", "r:kiedys"), keys(at(8), day(at(8), rs = routines)))
    }

    @Test fun routinesFromEarlierComeBeforeLaterOnes() {
        val marks = mapOf("dzien|$friday" to true, "kiedys|$friday" to false)
        assertEquals(listOf("r:rano", "r:wieczor"), keys(at(12), day(at(12), rs = routines, marks = marks)))
    }

    @Test fun taskWithAnHourJumpsAheadAnHourBefore() {
        val tasks = listOf(task("a"), task("spotkanie", time = "14:00"))
        assertEquals("t:a", keys(at(12, 59), day(at(12, 59), tasks)).first())
        assertEquals("t:spotkanie", keys(at(13), day(at(13), tasks)).first())
        assert(at(13) in tileMoments(Snapshot(false, 1, emptyList(), emptyMap(), tasks), at(9)))
    }

    @Test fun overdueWaitBehindTodayButAreCounted() {
        val tasks = listOf(task("stare", friday.minusDays(3)), task("dzis"), task("zrobione", doneOn = friday))
        val f = tileFace(day(at(9), tasks, routines, mapOf("rano|$friday" to true)), at(9))
        assertEquals(listOf("r:kiedys", "t:dzis"), f.items.map { it.key })
        assertEquals(Triple(2, 7, 1), Triple(f.done, f.total, f.late))
        assertEquals(listOf("1 zaległe", "3 zaległe", "5 zaległych", "12 zaległych", "22 zaległe"), listOf(1, 3, 5, 12, 22).map(::late))
    }

    @Test fun momentsCoverMidnightAndPartsOfTheDay() {
        val m = tileMoments(Snapshot(false, 1, emptyList(), emptyMap(), emptyList()), at(17, 30))
        assertEquals(listOf("2026-12-25T21:00", "2026-12-26T00:00", "2026-12-26T04:00", "2026-12-26T10:00", "2026-12-26T16:00"), m.map { it.toString() })
    }

    @Test fun tapTicksAndUndoTakesItBack() {
        val d = day(at(9), listOf(task("a")), routines)
        val f = tileFace(d, at(9))
        val routine = tapAction(tapId(f.items[0], 7), d, 5)!!
        assertEquals(Action.RoutineMark("rano", friday, Mark.DONE, 5), routine)
        assertEquals(Action.RoutineMark("rano", friday, null, 6), routine.undone(6))
        val task = tapAction(tapId(f.items[1], 7), d, 5)!!
        assertEquals(Action.TaskDone("a", friday, true, friday, 5), task)
        assertEquals(task.path, task.undone(6)!!.path)
        // tapped on an old picture of the tile: already ticked, or not ours
        assertNull(tapAction("tick:7:r:rano", day(at(9), rs = routines, marks = mapOf("rano|$friday" to true)), 5))
        assertNull(tapAction("open", d, 5))
        assertNull(tapAction(undoId(7), d, 5))
    }
}
