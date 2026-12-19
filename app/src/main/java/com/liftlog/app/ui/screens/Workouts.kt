package com.liftlog.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liftlog.app.data.*
import com.liftlog.app.ui.LocalNav
import com.liftlog.app.ui.Screen
import com.liftlog.app.ui.retain
import com.liftlog.app.ui.components.*
import com.liftlog.app.ui.theme.C
import java.util.Calendar

fun shareText(w: Workout, d: AppData): String {
    val lk = d.lookup()
    val st = d.settings
    return buildString {
        appendLine("🏋️ ${w.name}")
        appendLine("${Fmt.dateFull(w.startMs)} · ${Fmt.duration(w.durationMs)} · ${Fmt.bigWeight(w.volumeKg(lk), st.weightUnit)}")
        appendLine()
        w.exercises.forEach { we ->
            val ex = lk[we.exerciseId]
            appendLine(ex.name)
            var n = 0
            we.sets.forEach { s ->
                if (s.type != SetType.WARMUP) n++
                appendLine("  ${if (s.type == SetType.NORMAL) "Set $n" else s.type.label}: ${describeSet(s, ex.type, st)}")
            }
        }
        if (w.notes.isNotBlank()) { appendLine(); appendLine(w.notes) }
        appendLine(); append("Logged with LiftLog")
    }
}

@Composable
fun WorkoutDetailScreen(s: Screen.WorkoutDetail) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val d by Repository.state.collectAsState()
    val w = d.workouts.firstOrNull { it.id == s.id } ?: run { LaunchedEffect(Unit) { nav.pop() }; return }
    val lk = d.lookup()
    val st = d.settings
    val prs = remember(w, d.workouts.size) { workoutPrs(w, d.workouts, lk) }
    val prSetIds = prs.map { it.setId }.toSet()
    val number = d.workouts.sortedBy { it.startMs }.indexOfFirst { it.id == w.id } + 1
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    Scaffold(containerColor = C.Bg, topBar = {
        TopBar(if (s.justFinished) "Workout Complete" else "Workout Detail", onBack = { nav.pop() }) {
            IconButton({
                ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, shareText(w, d)), "Share workout"))
            }) { Icon(Icons.Default.Share, "Share") }
            Box {
                IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                DropdownMenu(menu, { menu = false }, containerColor = C.Surface2) {
                    MenuItem("Edit workout", Icons.Default.Edit) { menu = false; nav.push(Screen.WorkoutEdit(w.id)) }
                    MenuItem("Repeat workout", Icons.Default.Replay) { menu = false; Repository.repeatWorkout(w.id).also { if (Repository.data.active != null) nav.push(Screen.ActiveWorkout) } }
                    MenuItem("Save as routine", Icons.Default.Assignment) { menu = false; Repository.saveWorkoutAsRoutine(w.id)?.let { nav.push(Screen.RoutineEditor(it)) } }
                    MenuItem("Delete workout", Icons.Default.Delete, C.Red) { menu = false; confirmDelete = true }
                }
            }
        }
    }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (s.justFinished) item {
                Panel {
                    Text("🎉 Great work!", style = MaterialTheme.typography.titleLarge)
                    Text("That's workout #$number. ${if (prs.isNotEmpty()) "You set ${prs.size} new record${if (prs.size > 1) "s" else ""}!" else "Keep it going."}", color = C.Text2)
                    val streak = weekStreak(d.workouts, st.firstDayOfWeek)
                    if (streak > 1) Text("🔥 $streak week streak", color = C.Accent, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                }
            }
            item {
                Text(w.name, style = MaterialTheme.typography.headlineMedium)
                Text(Fmt.dateFull(w.startMs) + " · " + Fmt.time(w.startMs), color = C.Text2)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (prs.isNotEmpty()) StatTile("PRs", prs.size.toString(), gold = true)
                    StatTile("Duration", Fmt.duration(w.durationMs))
                    StatTile("Volume", Fmt.bigWeight(w.volumeKg(lk), st.weightUnit))
                    StatTile("Sets", w.setCount().toString())
                    w.avgHr?.let { StatTile("Avg HR", "$it bpm") }
                }
                if (w.notes.isNotBlank()) Text(w.notes, modifier = Modifier.padding(top = 12.dp))
            }
            if (prs.isNotEmpty()) item {
                Panel {
                    Text("Personal Records", fontWeight = FontWeight.SemiBold)
                    prs.forEach { p ->
                        val ex = lk[p.exerciseId]
                        val v = when (p.kind) {
                            PrKind.REPS -> "${p.value.toInt()} reps"
                            PrKind.DURATION -> Fmt.clock(p.value.toInt())
                            PrKind.DISTANCE -> Fmt.dist(p.value, st.distanceUnit) + " " + st.distanceUnit.label
                            else -> Fmt.weightU(p.value, st.weightUnit)
                        }
                        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.EmojiEvents, null, tint = C.Gold, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) { Text(ex.name, fontSize = 14.sp); Text(p.kind.label, color = C.Text2, fontSize = 12.sp) }
                            Text(v, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            item {
                val ms = muscleSets(listOf(w), lk)
                val maxV = ms.values.maxOrNull() ?: 1.0
                Panel {
                    Text("Muscles worked", fontWeight = FontWeight.SemiBold)
                    BodyHeatmap(ms.mapValues { (it.value / maxV).toFloat() })
                }
            }
            items(w.exercises, key = { it.id }) { we ->
                val ex = lk[we.exerciseId]
                Panel(onClick = { nav.push(Screen.ExerciseDetail(ex.id)) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ExerciseAvatar(ex, 40.dp); Spacer(Modifier.width(12.dp))
                        Column {
                            Text(ex.name, color = C.Accent, fontWeight = FontWeight.SemiBold)
                            if (we.supersetGroup != null) Text("Superset ${supersetLetter(we.supersetGroup)}", color = C.Text2, fontSize = 12.sp)
                        }
                    }
                    if (we.notes.isNotBlank()) Text(we.notes, color = C.Text2, modifier = Modifier.padding(top = 6.dp))
                    Spacer(Modifier.height(8.dp))
                    Row { Text("SET", Modifier.width(48.dp), color = C.Text2, fontSize = 12.sp); Text("WEIGHT & REPS", color = C.Text2, fontSize = 12.sp) }
                    var n = 0
                    we.sets.forEach { set ->
                        if (set.type != SetType.WARMUP) n++
                        Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (set.type == SetType.NORMAL) "$n" else set.type.short, Modifier.width(48.dp), fontWeight = FontWeight.Bold,
                                color = when (set.type) { SetType.WARMUP -> C.Warmup; SetType.DROP -> C.Drop; SetType.FAILURE -> C.Failure; else -> C.Text })
                            Text(describeSet(set, ex.type, st))
                            set.rpe?.let { Text("  @ RPE ${Fmt.num(it, 1)}", color = C.Text2, fontSize = 13.sp) }
                            if (set.id in prSetIds) { Spacer(Modifier.width(6.dp)); Icon(Icons.Default.EmojiEvents, "PR", tint = C.Gold, modifier = Modifier.size(16.dp)) }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(30.dp)) }
        }
    }
    if (confirmDelete) ConfirmDialog("Delete workout?", "This can't be undone.", "Delete", true, { confirmDelete = false }) {
        Repository.deleteWorkout(w.id); nav.pop()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutEditScreen(id: String) {
    val nav = LocalNav.current
    val d by Repository.state.collectAsState()
    val original = retain("original") { Repository.data.workouts.firstOrNull { it.id == id } } ?: run { LaunchedEffect(Unit) { nav.pop() }; return }
    var w by retain("w") { mutableStateOf(original) }
    var durationMin by retain("dur") { mutableStateOf(((original.durationMs) / 60000).toString()) }
    var datePicker by remember { mutableStateOf(false) }
    var timePicker by remember { mutableStateOf(false) }
    val lk = d.lookup()
    val st = d.settings
    fun edit(f: (List<WorkoutExercise>) -> List<WorkoutExercise>) { w = w.copy(exercises = f(w.exercises)) }
    Scaffold(containerColor = C.Bg, topBar = {
        TopBar("Edit Workout", onBack = { nav.pop() }) {
            TextButton({
                val mins = durationMin.toIntOrNull() ?: (original.durationMs / 60000).toInt()
                Repository.saveWorkout(w.copy(endMs = w.startMs + mins * 60_000L, exercises = w.exercises.filter { it.sets.isNotEmpty() }))
                nav.pop()
            }) { Text("Save", color = C.Accent, fontWeight = FontWeight.SemiBold) }
        }
    }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(bottom = 40.dp)) {
            item {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(w.name, { w = w.copy(name = it) }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SecondaryButton(Fmt.dateMed(w.startMs), Modifier.weight(1f), icon = Icons.Default.CalendarMonth) { datePicker = true }
                        SecondaryButton(Fmt.time(w.startMs), Modifier.weight(1f), icon = Icons.Default.Schedule) { timePicker = true }
                    }
                    OutlinedTextField(durationMin, { durationMin = it.filter { c -> c.isDigit() } }, label = { Text("Duration (minutes)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(w.notes, { w = w.copy(notes = it) }, label = { Text("Description") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                }
                HorizontalDivider(color = C.Surface2)
            }
            items(w.exercises, key = { it.id }) { we ->
                val ex = lk[we.exerciseId]
                val prev = remember(we.exerciseId) { previousSets(we.exerciseId, d.workouts.filter { it.startMs < original.startMs }, w.routineId, st.previousMode) }
                ExerciseCard(
                    we, ex, EditorMode.EDIT, st, prev,
                    isFirst = w.exercises.first().id == we.id, isLast = w.exercises.last().id == we.id,
                    cb = ExerciseCallbacks(
                        onSet = { sid, f -> edit { ExOps.updateSet(it, we.id, sid, f) } },
                        onToggle = { sid -> edit { ExOps.updateSet(it, we.id, sid) { s -> s.copy(completed = !s.completed) } } },
                        onAddSet = { edit { l -> ExOps.mapEx(ExOps.addSet(l, we.id), we.id) { e -> e.copy(sets = e.sets.dropLast(1) + e.sets.last().copy(completed = true)) } } },
                        onRemoveSet = { sid -> edit { ExOps.removeSet(it, we.id, sid) } },
                        onNotes = { n -> edit { l -> ExOps.mapEx(l, we.id) { it.copy(notes = n) } } },
                        onRest = { sec -> edit { l -> ExOps.mapEx(l, we.id) { it.copy(restSec = sec) } } },
                        onMenu = { m ->
                            when (m) {
                                ExMenu.OPEN -> nav.push(Screen.ExerciseDetail(we.exerciseId))
                                ExMenu.MOVE_UP -> edit { ExOps.move(it, we.id, -1) }
                                ExMenu.MOVE_DOWN -> edit { ExOps.move(it, we.id, 1) }
                                ExMenu.REPLACE -> nav.push(Screen.ExercisePicker("Replace Exercise", false) { ids -> ids.firstOrNull()?.let { nid -> edit { ExOps.replace(it, we.id, nid) } } })
                                ExMenu.SUPERSET_NEXT -> edit { ExOps.supersetNext(it, we.id) }
                                ExMenu.REMOVE_SUPERSET -> edit { ExOps.removeSuperset(it, we.id) }
                                ExMenu.WARMUP -> edit { ExOps.addWarmups(it, we.id, st, prev) }
                                ExMenu.PLATES -> {}
                                ExMenu.REMOVE -> edit { ExOps.remove(it, we.id) }
                            }
                        }
                    )
                )
            }
            item {
                PrimaryButton("Add Exercise", Modifier.fillMaxWidth().padding(16.dp), icon = Icons.Default.Add) {
                    nav.push(Screen.ExercisePicker { ids -> edit { it + ids.map { id -> WorkoutExercise(exerciseId = id, sets = listOf(WorkoutSet(completed = true))) } } })
                }
            }
        }
    }
    if (datePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = w.startMs + Calendar.getInstance().get(Calendar.ZONE_OFFSET))
        DatePickerDialog(onDismissRequest = { datePicker = false }, confirmButton = {
            TextButton({
                state.selectedDateMillis?.let { utc ->
                    val sel = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply { timeInMillis = utc }
                    val c = Calendar.getInstance().apply { timeInMillis = w.startMs; set(sel.get(Calendar.YEAR), sel.get(Calendar.MONTH), sel.get(Calendar.DAY_OF_MONTH)) }
                    w = w.copy(startMs = c.timeInMillis)
                }
                datePicker = false
            }) { Text("OK", color = C.Accent) }
        }) { DatePicker(state) }
    }
    if (timePicker) {
        val c0 = Calendar.getInstance().apply { timeInMillis = w.startMs }
        val state = rememberTimePickerState(c0.get(Calendar.HOUR_OF_DAY), c0.get(Calendar.MINUTE))
        AlertDialog(onDismissRequest = { timePicker = false }, containerColor = C.Surface, text = { TimePicker(state) }, confirmButton = {
            TextButton({
                w = w.copy(startMs = Calendar.getInstance().apply { timeInMillis = w.startMs; set(Calendar.HOUR_OF_DAY, state.hour); set(Calendar.MINUTE, state.minute) }.timeInMillis)
                timePicker = false
            }) { Text("OK", color = C.Accent) }
        })
    }
}

@Composable
fun HistoryScreen() {
    val nav = LocalNav.current
    val d by Repository.state.collectAsState()
    val byMonth = d.workouts.groupBy { Cal.startOfMonth(it.startMs) }
    Scaffold(containerColor = C.Bg, topBar = { TopBar("History", onBack = { nav.pop() }) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (d.workouts.isEmpty()) item { EmptyState(Icons.Default.History, "No workouts yet", "Finished workouts show up here.") }
            byMonth.forEach { (m, ws) ->
                item(key = "m$m") { Text("${Fmt.month(m)} · ${ws.size} workout${if (ws.size > 1) "s" else ""}", color = C.Text2, modifier = Modifier.padding(top = 8.dp)) }
                items(ws, key = { it.id }) { w -> WorkoutCard(w, d) { nav.push(Screen.WorkoutDetail(w.id)) } }
            }
        }
    }
}
