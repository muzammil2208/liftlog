package com.liftlog.app.ui.screens

import android.app.Activity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liftlog.app.data.*
import com.liftlog.app.ui.LocalNav
import com.liftlog.app.ui.Screen
import com.liftlog.app.ui.components.*
import com.liftlog.app.ui.theme.C
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun rememberNow(periodMs: Long = 1000): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(periodMs) { while (true) { delay(periodMs); now = System.currentTimeMillis() } }
    return now
}

@Composable
fun ActiveWorkoutScreen() {
    val nav = LocalNav.current
    val d by com.liftlog.app.data.Repository.state.collectAsState()
    val a = d.active
    if (a == null) { LaunchedEffect(Unit) { nav.popWhile { it == Screen.ActiveWorkout || it == Screen.FinishWorkout } }; return }
    val w = a.workout
    val lk = d.lookup()
    val st = d.settings
    val now = rememberNow()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var plateFor by remember { mutableStateOf<Double?>(null) }
    var showPlates by remember { mutableStateOf(false) }
    var restPicker by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var noSets by remember { mutableStateOf(false) }

    val ctx = LocalContext.current
    DisposableEffect(st.keepAwake) {
        val win = (ctx as? Activity)?.window
        if (st.keepAwake) win?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { win?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    val prSetIds = remember(w, d.workouts) { workoutPrs(w, d.workouts, lk).map { it.setId }.toSet() }
    val R = com.liftlog.app.data.Repository
    fun edit(f: (List<WorkoutExercise>) -> List<WorkoutExercise>) = R.updateActiveWorkout { it.copy(exercises = f(it.exercises)) }

    Scaffold(
        containerColor = C.Bg,
        snackbarHost = { SnackbarHost(snackbar) { Snackbar(it, containerColor = C.Surface3, contentColor = C.Text) } },
        topBar = {
            TopBar("Log Workout", onBack = { nav.pop() }) {
                IconButton(onClick = { restPicker = true }) { Icon(Icons.Outlined.Timer, "Rest timer") }
                Button(
                    onClick = { if (w.setCount() == 0) noSets = true else nav.push(Screen.FinishWorkout) },
                    colors = ButtonDefaults.buttonColors(containerColor = C.Accent), shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 16.dp), modifier = Modifier.padding(end = 8.dp).height(36.dp)
                ) { Text("Finish", fontWeight = FontWeight.SemiBold, color = Color.White) }
            }
        },
        bottomBar = {
            val end = a.restEndMs
            if (end != null && end > now) RestTimerBar(((end - now) / 1000).toInt() + 1, a.restTotalSec)
        }
    ) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 32.dp)) {
            item {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile("Duration", Fmt.clock(((now - w.startMs) / 1000).toInt()), Modifier.weight(1f))
                    StatTile("Volume", Fmt.bigWeight(w.volumeKg(lk), st.weightUnit), Modifier.weight(1.25f))
                    StatTile("Sets", w.setCount().toString(), Modifier.weight(0.75f))
                }
            }
            if (w.exercises.isEmpty()) item {
                EmptyState(Icons.Default.FitnessCenter, "Get started", "Add an exercise to start your workout", Modifier.padding(top = 24.dp))
            }
            items(w.exercises, key = { it.id }) { we ->
                val ex = lk[we.exerciseId]
                val prev = remember(we.exerciseId, d.workouts, st.previousMode) { previousSets(we.exerciseId, d.workouts, w.routineId, st.previousMode) }
                ExerciseCard(
                    we = we, ex = ex, mode = EditorMode.LIVE, settings = st, previous = prev, prSetIds = prSetIds,
                    isFirst = w.exercises.first().id == we.id, isLast = w.exercises.last().id == we.id,
                    stopwatchSetId = a.stopwatchSetId, stopwatchStartMs = a.stopwatchStartMs,
                    cb = ExerciseCallbacks(
                        onSet = { sid, f -> R.updateSet(we.id, sid, f) },
                        onToggle = { sid ->
                            val prs = R.toggleSetComplete(we.id, sid)
                            if (prs.isNotEmpty()) scope.launch { snackbar.showSnackbar("🏆 New PR · ${ex.name}: ${prs.joinToString { it.label }}") }
                            // smart superset scrolling
                            val g = we.supersetGroup
                            val nowDone = R.data.active?.workout?.exercises?.firstOrNull { it.id == we.id }?.sets?.firstOrNull { it.id == sid }?.completed == true
                            if (st.smartSupersetScroll && g != null && nowDone) {
                                val exs = R.data.active?.workout?.exercises.orEmpty()
                                val group = exs.filter { it.supersetGroup == g }
                                if (group.size > 1) {
                                    val next = group[(group.indexOfFirst { it.id == we.id } + 1) % group.size]
                                    val idx = exs.indexOfFirst { it.id == next.id }
                                    if (idx >= 0) scope.launch { listState.animateScrollToItem(idx + 1) }
                                }
                            }
                        },
                        onAddSet = { R.addSet(we.id) },
                        onRemoveSet = { R.removeSet(we.id, it) },
                        onNotes = { n -> edit { l -> ExOps.mapEx(l, we.id) { it.copy(notes = n) } } },
                        onRest = { s -> edit { l -> ExOps.mapEx(l, we.id) { it.copy(restSec = s) } } },
                        onStopwatch = { sid -> if (a.stopwatchSetId == sid) R.stopStopwatch(we.id) else { if (a.stopwatchSetId != null) R.stopStopwatch(w.exercises.first { e -> e.sets.any { it.id == a.stopwatchSetId } }.id); R.startStopwatch(we.id, sid) } },
                        onMenu = { m ->
                            when (m) {
                                ExMenu.OPEN -> nav.push(Screen.ExerciseDetail(we.exerciseId))
                                ExMenu.MOVE_UP -> edit { ExOps.move(it, we.id, -1) }
                                ExMenu.MOVE_DOWN -> edit { ExOps.move(it, we.id, 1) }
                                ExMenu.REPLACE -> nav.push(Screen.ExercisePicker("Replace Exercise", multi = false) { ids -> ids.firstOrNull()?.let { id -> edit { ExOps.replace(it, we.id, id) } } })
                                ExMenu.SUPERSET_NEXT -> edit { ExOps.supersetNext(it, we.id) }
                                ExMenu.REMOVE_SUPERSET -> edit { ExOps.removeSuperset(it, we.id) }
                                ExMenu.WARMUP -> edit { ExOps.addWarmups(it, we.id, st, prev) }
                                ExMenu.PLATES -> { plateFor = we.sets.mapNotNull { it.weightKg }.maxOrNull() ?: prev.mapNotNull { it.weightKg }.maxOrNull(); showPlates = true }
                                ExMenu.REMOVE -> edit { ExOps.remove(it, we.id) }
                            }
                        },
                    )
                )
            }
            item {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryButton("Add Exercise", Modifier.fillMaxWidth(), icon = Icons.Default.Add) {
                        nav.push(Screen.ExercisePicker { ids -> R.addExercisesToActive(ids) })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SecondaryButton("Settings", Modifier.weight(1f), icon = Icons.Default.Settings) { nav.push(Screen.Settings) }
                        SecondaryButton("Discard", Modifier.weight(1f), icon = Icons.Default.Delete, textColor = C.Red) { confirmDiscard = true }
                    }
                }
            }
        }
    }

    if (showPlates) PlateCalculatorDialog(plateFor, st) { showPlates = false }
    if (restPicker) RestPickerDialog(st.defaultRestSec, { restPicker = false }) { if (it > 0) R.startRest(it) else R.skipRest() }
    if (confirmDiscard) ConfirmDialog("Discard workout?", "Everything you logged in this workout will be lost.", "Discard", true, { confirmDiscard = false }) {
        R.discardWorkout(); nav.popWhile { it == Screen.ActiveWorkout }
    }
    if (noSets) AlertDialog(
        onDismissRequest = { noSets = false }, containerColor = C.Surface,
        title = { Text("No completed sets") },
        text = { Text("Tick off at least one set before finishing, or discard the workout.", color = C.Text2) },
        confirmButton = { TextButton({ noSets = false }) { Text("OK", color = C.Accent) } },
        dismissButton = { TextButton({ noSets = false; confirmDiscard = true }) { Text("Discard workout", color = C.Red) } }
    )
}

@Composable
private fun RestTimerBar(remaining: Int, total: Int) {
    val R = com.liftlog.app.data.Repository
    Column(Modifier.fillMaxWidth().background(C.Surface).navigationBarsPadding()) {
        LinearProgressIndicator(
            progress = { (remaining.toFloat() / total.coerceAtLeast(1)).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(4.dp), color = C.Accent, trackColor = C.Surface3, drawStopIndicator = {}
        )
        Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Rest", color = C.Text2, fontSize = 12.sp)
                Text(Fmt.clock(remaining), fontSize = 26.sp, fontWeight = FontWeight.Bold)
            }
            SecondaryButton("-15", Modifier.width(64.dp)) { R.adjustRest(-15) }
            Spacer(Modifier.width(8.dp))
            SecondaryButton("+15", Modifier.width(64.dp)) { R.adjustRest(15) }
            Spacer(Modifier.width(8.dp))
            PrimaryButton("Skip", Modifier.width(80.dp)) { R.skipRest() }
        }
    }
}

/** Small bar shown above the tabs while a workout is running. */
@Composable
fun ActiveWorkoutBanner(a: ActiveWorkout, onResume: () -> Unit, onDiscard: () -> Unit) {
    val now = rememberNow()
    Row(
        Modifier.fillMaxWidth().background(C.Surface2).clickable(onClick = onResume).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text("Workout in progress", fontWeight = FontWeight.SemiBold)
            val rest = a.restEndMs?.takeIf { it > now }?.let { " · Rest ${Fmt.clock(((it - now) / 1000).toInt() + 1)}" } ?: ""
            Text(a.workout.name + " · " + Fmt.clock(((now - a.workout.startMs) / 1000).toInt()) + rest, color = C.Text2, fontSize = 13.sp)
        }
        TextButton(onClick = onDiscard) { Text("Discard", color = C.Red) }
        Button(onClick = onResume, colors = ButtonDefaults.buttonColors(containerColor = C.Accent), shape = RoundedCornerShape(8.dp)) {
            Icon(Icons.Default.PlayArrow, null, tint = Color.White); Text("Resume", color = Color.White)
        }
    }
}

@Composable
fun FinishWorkoutScreen() {
    val nav = LocalNav.current
    val d by com.liftlog.app.data.Repository.state.collectAsState()
    val a = d.active ?: run { LaunchedEffect(Unit) { nav.popWhile { it == Screen.FinishWorkout || it == Screen.ActiveWorkout } }; return }
    val w = a.workout
    val lk = d.lookup()
    var name by remember { mutableStateOf(w.name) }
    var notes by remember { mutableStateOf(w.notes) }
    val routine = d.routines.firstOrNull { it.id == w.routineId }
    var updateRoutine by remember { mutableStateOf(false) }
    var effort by remember { mutableStateOf<Int?>(null) }
    val incomplete = w.exercises.sumOf { we -> we.sets.count { !it.completed } }
    val now = rememberNow()
    Scaffold(containerColor = C.Bg, topBar = { TopBar("Save Workout", onBack = { nav.pop() }) }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState())) {
            OutlinedTextField(name, { name = it }, label = { Text("Workout title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(16.dp))
            Panel {
                Row {
                    StatCol("Duration", Fmt.duration(now - w.startMs), Modifier.weight(1f))
                    StatCol("Volume", Fmt.bigWeight(w.volumeKg(lk), d.settings.weightUnit), Modifier.weight(1.2f))
                    StatCol("Sets", w.setCount().toString(), Modifier.weight(0.8f))
                }
                Spacer(Modifier.height(10.dp))
                Text("Started " + Fmt.dateFull(w.startMs) + " at " + Fmt.time(w.startMs), color = C.Text2, fontSize = 13.sp)
            }
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(notes, { notes = it }, label = { Text("Description") }, placeholder = { Text("How did your workout go?") },
                minLines = 3, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(16.dp))
            Text("How hard was it?", fontWeight = FontWeight.SemiBold)
            Text("Optional · 1 is easy, 10 is all-out", color = C.Text2, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (1..10).forEach { n -> Chip("$n", effort == n) { effort = if (effort == n) null else n } }
            }
            if (routine != null) {
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { updateRoutine = !updateRoutine }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(updateRoutine, { updateRoutine = it }, colors = CheckboxDefaults.colors(checkedColor = C.Accent))
                    Column {
                        Text("Update routine \"${routine.name}\"")
                        Text("Save these exercises, sets and weights to the routine", color = C.Text2, fontSize = 13.sp)
                    }
                }
            }
            if (incomplete > 0) {
                Spacer(Modifier.height(12.dp))
                Text("$incomplete incomplete set${if (incomplete > 1) "s" else ""} will not be saved.", color = C.Warmup, fontSize = 14.sp)
            }
            Spacer(Modifier.height(24.dp))
            PrimaryButton("Save Workout", Modifier.fillMaxWidth(), icon = Icons.Default.Check) {
                val id = com.liftlog.app.data.Repository.finishWorkout(name, notes, updateRoutine, effort)
                if (id != null) { nav.popToRoot(); nav.push(Screen.WorkoutDetail(id, justFinished = true)) }
            }
        }
    }
}
