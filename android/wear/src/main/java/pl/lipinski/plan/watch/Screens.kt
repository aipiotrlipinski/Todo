package pl.lipinski.plan.watch

import android.app.Activity
import android.app.RemoteInput
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width

import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnItemScope
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnScope
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.foundation.pager.HorizontalPager
import androidx.wear.compose.foundation.pager.rememberPagerState
import androidx.wear.compose.material3.AnimatedPage
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.HorizontalPageIndicator
import androidx.wear.compose.material3.HorizontalPagerScaffold
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.lazy.rememberTransformationSpec
import androidx.wear.compose.material3.lazy.transformedHeight
import androidx.wear.input.RemoteInputIntentHelper
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val DAYS = listOf("pon.", "wt.", "śr.", "czw.", "pt.", "sob.", "nd.")
private val MONTHS = listOf("sty", "lut", "mar", "kwi", "maj", "cze", "lip", "sie", "wrz", "paź", "lis", "gru")
fun short(d: LocalDate) = "${d.dayOfMonth} ${MONTHS[d.monthValue - 1]}"
private fun withDay(d: LocalDate) = "${DAYS[d.dayOfWeek.value - 1]} ${short(d)}"

private val SIDE = 9.dp
private const val ADD_PAGE = 2

@Composable
fun PlanApp(
    state: PlanState,
    onMark: (RoutineRow, Mark) -> Unit,
    onToggle: (TaskRow) -> Unit,
    onAdd: (String) -> Unit,
    onDiscard: (Action.Add) -> Unit,
    /** opened with the microphone on the tile: go to "Dodaj" and listen */
    dictate: Boolean = false,
    onDictate: () -> Unit = {},
) {
    val snapshot = state.snapshot
    AppScaffold {
        if (snapshot == null) {
            if (state.loaded) ScreenScaffold { NoList() }
            return@AppScaffold
        }
        val day = dayView(snapshot, state.pending, state.now)
        val hour = state.now.hour
        val pager = rememberPagerState(initialPage = if (dictate) ADD_PAGE else 0) { 3 }
        LaunchedEffect(dictate) { if (dictate) pager.scrollToPage(ADD_PAGE) }
        HorizontalPagerScaffold(pagerState = pager, pageIndicator = { HorizontalPageIndicator(pagerState = pager) }) {
            HorizontalPager(state = pager) { page ->
                AnimatedPage(pageIndex = page, pagerState = pager) {
                    when (page) {
                        0 -> Routines(day, hour, onMark)
                        1 -> Today(day, hour, snapshot.at, onToggle)
                        else -> Add(day, hour, onAdd, onDiscard, dictate, onDictate)
                    }
                }
            }
        }
    }
}

@Composable
private fun NoList() {
    val look = LocalLook.current
    Column(
        Modifier.fillMaxSize().padding(horizontal = 26.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Otwórz Plan na telefonie", look.text, 17.sp, bold = true, align = TextAlign.Center)
        Spacer(Modifier.size(6.dp))
        Text("Lista pojawi się tu sama.", look.muted, 14.sp, align = TextAlign.Center)
    }
}

/** Rows get smaller near the top and bottom, so the round edge does not cut them. */
@Composable
private fun TransformingLazyColumnItemScope.Fit(content: @Composable () -> Unit) {
    val spec = rememberTransformationSpec()
    Box(Modifier.fillMaxWidth().transformedHeight(this, spec).graphicsLayer { with(spec) { applyContainerTransformation(scrollProgress) } }) { content() }
}

/** A scrolling page; the rotating bezel scrolls it. */
@Composable
private fun Page(content: TransformingLazyColumnScope.() -> Unit) {
    val list = rememberTransformingLazyColumnState()
    ScreenScaffold(scrollState = list) {
        TransformingLazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 44.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
            content = content,
        )
    }
}

@Composable
private fun Routines(day: DayView, hour: Int, onMark: (RoutineRow, Mark) -> Unit) = Page {
    item(key = "head") {
        val sub = if (day.routinesTotal > 0) "${day.routinesDone} z ${day.routinesTotal} · ${withDay(day.date)}" else withDay(day.date)
        Header("Rutyny", sub, day.routinesDone, day.routinesTotal, hour)
    }
    if (day.routinesTotal == 0) item(key = "empty") { Note("Na dziś nie ma rutyn. Dodasz je w Planie na telefonie.") }
    for ((part, rows) in day.routines) {
        item(key = "part-$part") { Fit { Label(part.label, LocalLook.current.part(part).first) } }
        items(rows.size, key = { rows[it].routine.id }) { i -> Fit { RoutineItem(rows[i], part, onMark) } }
    }
}

@Composable
private fun Today(day: DayView, hour: Int, at: Long, onToggle: (TaskRow) -> Unit) = Page {
    item(key = "head") {
        val sub = if (day.tasksTotal > 0) "${day.tasksDone} z ${day.tasksTotal} · ${withDay(day.date)}" else withDay(day.date)
        Header("Dziś", sub, day.tasksDone, day.tasksTotal, hour)
    }
    if (day.overdue.isNotEmpty()) {
        item(key = "l-overdue") { Fit { Label("Zaległe", LocalLook.current.danger) } }
        items(day.overdue.size, key = { day.overdue[it].task.id }) { i -> Fit { TaskItem(day.overdue[i], day.date, onToggle) } }
    }
    if (day.today.isNotEmpty()) {
        if (day.overdue.isNotEmpty()) item(key = "l-today") { Fit { Label("Na dziś", LocalLook.current.accent) } }
        items(day.today.size, key = { day.today[it].task.id }) { i -> Fit { TaskItem(day.today[i], day.date, onToggle) } }
    }
    if (day.overdue.isEmpty() && day.today.isEmpty()) {
        item(key = "empty") { Note(if (day.done.isEmpty()) "Na dziś nie ma zadań." else "Wszystko na dziś zrobione.") }
    }
    if (day.done.isNotEmpty()) {
        item(key = "l-done") { Fit { Label("Zrobione", LocalLook.current.muted) } }
        items(day.done.size, key = { day.done[it].task.id }) { i -> Fit { TaskItem(day.done[i], day.date, onToggle) } }
    }
    item(key = "foot") {
        val t = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault())
        val from = "Lista z telefonu: ${short(t.toLocalDate())}, ${t.format(DateTimeFormatter.ofPattern("HH:mm"))}"
        Note(if (day.waiting > 0) "$from\nZmiany czekają na otwarcie Planu w telefonie: ${day.waiting}" else from, small = true)
    }
}

@Composable
private fun Label(text: String, color: Color) {
    Text(text, color, 13.sp, Modifier.fillMaxWidth().padding(top = 4.dp), bold = true, align = TextAlign.Center)
}

@Composable
private fun Note(text: String, small: Boolean = false) {
    Text(text, LocalLook.current.muted, if (small) 12.sp else 15.sp, Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 8.dp), align = TextAlign.Center)
}

@Composable
private fun Icon(id: Int, color: Color, size: Dp) =
    androidx.compose.foundation.Image(painterResource(id), contentDescription = null, colorFilter = ColorFilter.tint(color), modifier = Modifier.size(size))

/** Ring to tick; filled with a check mark when done. */
@Composable
private fun Ring(on: Boolean, color: Color) {
    val base = Modifier.size(26.dp).clip(CircleShape)
    Box(if (on) base.background(color) else base.border(2.5.dp, color, CircleShape), contentAlignment = Alignment.Center) {
        if (on) Icon(R.drawable.ic_check, LocalLook.current.onPart, 18.dp)
    }
}

/** Tap the row = ✓, tap ✗ on the right = missed; tapping the same again clears it. */
@Composable
private fun RoutineItem(row: RoutineRow, part: Part, onMark: (RoutineRow, Mark) -> Unit) {
    val look = LocalLook.current
    val view = LocalView.current
    val (strong, soft) = look.part(part)
    val name = row.routine.name
    Row(
        Modifier.fillMaxWidth().padding(horizontal = SIDE).heightIn(min = 52.dp).clip(RoundedCornerShape(26.dp)).background(soft),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).heightIn(min = 52.dp)
                .toggleable(value = row.mark == Mark.DONE, role = Role.Checkbox) {
                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                    onMark(row, Mark.DONE)
                }
                .padding(start = 13.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Ring(row.mark == Mark.DONE, strong)
            Spacer(Modifier.width(10.dp))
            Text(name, if (row.mark == null) look.text else look.muted, 15.sp, line = 18.sp, maxLines = 3)
        }
        val missed = row.mark == Mark.MISSED
        Box(
            Modifier.size(46.dp).clip(CircleShape)
                .toggleable(value = missed, role = Role.Checkbox) {
                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                    onMark(row, Mark.MISSED)
                }
                .semantics { contentDescription = "Nie udało się: $name" },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(28.dp).clip(CircleShape).background(if (missed) look.danger else Color.Transparent),
                contentAlignment = Alignment.Center,
            ) { Icon(R.drawable.ic_close, if (missed) look.onPart else look.muted, 18.dp) }
        }
    }
}

@Composable
private fun TaskItem(row: TaskRow, today: LocalDate, onToggle: (TaskRow) -> Unit) {
    val look = LocalLook.current
    val view = LocalView.current
    val t = row.task
    val color = look.project(t.color)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = SIDE).heightIn(min = 52.dp).clip(RoundedCornerShape(26.dp)).background(look.card)
            .toggleable(value = row.done, role = Role.Checkbox) {
                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                onToggle(row)
            }
            .padding(start = 13.dp, end = 16.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Ring(row.done, color)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(t.title, if (row.done) look.muted else look.text, 15.sp, line = 18.sp, maxLines = 3, strike = row.done)
            val late = t.due != null && t.due < today && !row.done
            val time = t.time?.takeIf { !row.done }
            val prio = t.priority in 1..3 && !row.done
            if (late || time != null || prio || t.project != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (prio) Icon(R.drawable.ic_flag, look.priority(t.priority), 12.dp)
                    if (late) Text(short(t.due!!), look.danger, 13.sp, bold = true, maxLines = 1)
                    else if (time != null) Text(time, look.accent, 13.sp, bold = true, maxLines = 1)
                    if (t.project != null) Text(t.project, color, 13.sp, maxLines = 1)
                }
            }
        }
    }
}

private const val INPUT = "zadanie"

@Composable
private fun Add(day: DayView, hour: Int, onAdd: (String) -> Unit, onDiscard: (Action.Add) -> Unit, dictate: Boolean, onDictate: () -> Unit) {
    val look = LocalLook.current
    val view = LocalView.current
    val added = { text: String? ->
        if (!text.isNullOrBlank()) {
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
            onAdd(text)
        }
    }
    val keyboard = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val b: Bundle? = r.data?.let(RemoteInput::getResultsFromIntent)
        added(b?.getCharSequence(INPUT)?.toString())
    }
    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) added(r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull())
    }
    // The watch's own input screen: keyboard, handwriting and dictation.
    val type = {
        val intent = RemoteInputIntentHelper.createActionRemoteInputIntent()
        RemoteInputIntentHelper.putRemoteInputsExtra(intent, listOf(RemoteInput.Builder(INPUT).setLabel("Nowe zadanie").build()))
        keyboard.launch(intent)
    }
    val speak = {
        try {
            voice.launch(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pl-PL"),
            )
        } catch (e: ActivityNotFoundException) {
            type()
        }
    }
    LaunchedEffect(dictate) {
        if (dictate) {
            onDictate()
            speak()
        }
    }
    Page {
        item(key = "head") {
            val last = day.added.firstOrNull()
            Header("Dodaj", if (last != null) "Dodano: ${last.text}" else "np. „kup mleko jutro o 17”", null, 0, hour)
        }
        item(key = "mic") {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(64.dp).clip(CircleShape).background(look.accent).clickable(role = Role.Button, onClick = speak)
                        .semantics { contentDescription = "Podyktuj zadanie" },
                    contentAlignment = Alignment.Center,
                ) { Icon(R.drawable.ic_mic, look.onAccent, 34.dp) }
                Box(
                    Modifier.padding(top = 4.dp).heightIn(min = 44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = type).padding(horizontal = 20.dp),
                    contentAlignment = Alignment.Center,
                ) { Text("Napisz", look.accent, 15.sp, bold = true) }
            }
        }
        if (day.added.isEmpty()) item(key = "hint") { Note("Bez daty trafi do Skrzynki.", small = true) }
        else {
            item(key = "l-added") { Fit { Label("Czeka na telefon", look.muted) } }
            items(day.added.size, key = { day.added[it].id }) { i -> Fit { AddedItem(day.added[i], onDiscard) } }
        }
    }
}

@Composable
private fun AddedItem(a: Action.Add, onDiscard: (Action.Add) -> Unit) {
    val look = LocalLook.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = SIDE).heightIn(min = 52.dp).clip(RoundedCornerShape(26.dp)).background(look.card),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(a.text, look.text, 15.sp, Modifier.weight(1f).padding(start = 18.dp, top = 7.dp, bottom = 7.dp), line = 18.sp, maxLines = 3)
        Box(
            Modifier.size(46.dp).clip(CircleShape).clickable(role = Role.Button) { onDiscard(a) }.semantics { contentDescription = "Usuń: ${a.text}" },
            contentAlignment = Alignment.Center,
        ) { Icon(R.drawable.ic_close, look.muted, 18.dp) }
    }
}
