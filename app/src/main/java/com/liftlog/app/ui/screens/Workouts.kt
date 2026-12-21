package com.liftlog.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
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

private fun ordinal(n: Int): String {
    val suffix = if (n % 100 in 11..13) "th" else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }
    return "$n$suffix"
}

private fun prLabel(k: PrKind) = when (k) {
    PrKind.HEAVIEST -> "Weight"; PrKind.ONE_RM -> "1RM"; PrKind.SET_VOLUME -> "Volume"
    PrKind.REPS -> "Reps"; PrKind.DURATION -> "Time"; PrKind.DISTANCE -> "Distance"
}

@Composable
private fun SectionLabel(text: String) {
    Text(text.uppercase(), color = C.Text2, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp,
        modifier = Modifier.padding(top = 24.dp, bottom = 10.dp))
}

/** Highlight tile: label on top, icon + bold value under it. */
@Composable
private fun HighlightTile(label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: androidx.compose.ui.graphics.Color,
                          modifier: Modifier = Modifier, unit: String = "", onClick: (() -> Unit)? = null) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).border(1.dp, C.Border, RoundedCornerShape(16.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        Text(label, color = C.Text2, fontSize = 14.sp, maxLines = 1)
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(5.dp))
            Text(value, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            if (unit.isNotEmpty()) Text(" $unit", fontSize = 12.sp, color = C.Text2, maxLines = 1, softWrap = false)
        }
    }
}

/** Bordered grid of stats, three per row, like a small table. */
@Composable
private fun StatGrid(cells: List<Pair<String, String>>) {
    val rows = cells.chunked(3)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).border(1.dp, C.Border, RoundedCornerShape(16.dp))) {
        rows.forEachIndexed { ri, row ->
            if (ri > 0) HorizontalDivider(color = C.Border)
            Row(Modifier.height(IntrinsicSize.Min)) {
                (0 until 3).forEach { ci ->
                    if (ci > 0) VerticalDivider(color = C.Border)
                    val cell = row.getOrNull(ci)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 12.dp)) {
                        if (cell != null) {
                            Text(cell.first, color = C.Text2, fontSize = 14.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            Spacer(Modifier.height(4.dp))
                            val (num, unit) = splitUnit(cell.second)
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(num, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                if (unit.isNotEmpty()) Text(" $unit", fontSize = 13.sp, color = C.Text2, maxLines = 1, softWrap = false,
                                    modifier = Modifier.padding(bottom = 2.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ExerciseThumb(ex: Exercise, size: androidx.compose.ui.unit.Dp = 46.dp) {
    val color = muscleColor(ex.primary)
    val initials = ex.name.split(' ', '-', '(').filter { it.isNotBlank() && it[0].isLetter() }.take(2).joinToString("") { it.take(1).uppercase() }
    Box(Modifier.size(size).clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
        Text(initials, color = color, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.32f).sp)
    }
}

@Composable
private fun EffortDialog(current: Int?, onDismiss: () -> Unit, onPick: (Int?) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = C.Surface, title = { Text("How hard was it?") },
        text = {
            Column {
                Text("Rate the whole session from 1 (easy) to 10 (all-out).", color = C.Text2, fontSize = 14.sp)
                Spacer(Modifier.height(12.dp))
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    (1..10).forEach { n -> Chip("$n", n == current) { onPick(n); onDismiss() } }
                }
            }
        },
        confirmButton = { TextButton({ onPick(null); onDismiss() }) { Text("Clear", color = C.Text2) } },
        dismissButton = { TextButton(onDismiss) { Text("Close", color = C.Accent) } }
    )
}

@Composable
fun WorkoutDetailScreen(s: Screen.WorkoutDetail) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val d by Repository.state.collectAsState()
    val w = d.workouts.firstOrNull { it.id == s.id } ?: run { LaunchedEffect(Unit) { nav.popSelf(s) }; return }
    val lk = d.lookup()
    val st = d.settings
    val prs = d.prsOf(w)
    val prBySet = prs.groupBy { it.setId }.mapValues { e -> e.value.map { prLabel(it.kind) } }
    val number = d.workouts.sortedBy { it.startMs }.indexOfFirst { it.id == w.id } + 1
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var effortDialog by remember { mutableStateOf(false) }
    // Confetti plays once, the first time the page opens after finishing.
    val celebrated = retain("celebrated") { mutableStateOf(false) }
    val share = {
        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, shareText(w, d)), "Share workout"))
    }
    val groups = remember(w) { groupSets(listOf(w), lk).filterValues { it > 0 } }
    val groupTotal = groups.values.sum().takeIf { it > 0 } ?: 1.0
    val ms = remember(w) { muscleSets(listOf(w), lk) }
    val maxMs = ms.values.maxOrNull() ?: 1.0

    Surface(color = C.Bg, contentColor = C.Text) { Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 0.dp, bottom = 110.dp)
        ) {
            item { Spacer(Modifier.statusBarsPadding().height(72.dp)) }
            if (s.justFinished) item {
                // Greeting that rises in while the confetti bursts.
                val enter = remember { androidx.compose.animation.core.Animatable(if (celebrated.value) 1f else 0f) }
                LaunchedEffect(Unit) { enter.animateTo(1f, androidx.compose.animation.core.tween(420, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
                Column(
                    Modifier.fillMaxWidth().padding(bottom = 22.dp).graphicsLayer {
                        alpha = enter.value; translationY = (1f - enter.value) * 18.dp.toPx()
                        val sc = 0.92f + 0.08f * enter.value; scaleX = sc; scaleY = sc
                    },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val first = d.profile.name.trim().split(' ').firstOrNull().orEmpty().ifBlank { "athlete" }
                    Text("Great work, $first", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    val streak = weekStreak(d.workouts, st.firstDayOfWeek)
                    Text("This is your ${ordinal(number)} workout" + if (streak > 1) " · 🔥 $streak week streak" else "",
                        color = C.Text2, fontSize = 16.sp)
                }
            }
            item {
                // who and when
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { nav.popToRoot(); nav.tab = 2 }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(C.Surface2), contentAlignment = Alignment.Center) {
                        Text(d.profile.name.take(1).uppercase(), fontWeight = FontWeight.Bold, color = C.Text2)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(d.profile.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text("Profile", color = C.Text2, fontSize = 15.sp)
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = C.Text2)
                }
                Spacer(Modifier.height(14.dp))
                Text(w.name, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Schedule, null, tint = C.Text2, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("${Fmt.dateMed(w.startMs)}, ${Fmt.time(w.startMs)} · workout #$number", color = C.Text2, fontSize = 15.sp)
                }
                w.source?.let { Text("Imported from $it", color = C.Text2, fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp)) }
                if (w.notes.isNotBlank()) Text(w.notes, fontSize = 15.sp, modifier = Modifier.padding(top = 10.dp))
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HighlightTile("PRs", prs.size.toString(), Icons.Default.EmojiEvents, C.Gold, Modifier.weight(1f))
                    HighlightTile("Effort", w.effortScore()?.toString() ?: "–", Icons.Default.TrackChanges, C.Gold, Modifier.weight(1f), unit = "/ 10") { effortDialog = true }
                    HighlightTile("Calories", w.estimatedKcal(d).toString(), Icons.Default.Bolt, C.Gold, Modifier.weight(1.1f), unit = "kcal")
                }
            }
            item {
                SectionLabel("Stats")
                val reps = w.totalReps()
                val vol = w.volumeKg(lk)
                StatGrid(buildList {
                    add("Total time" to Fmt.durationSec(w.durationMs))
                    val km = w.distanceKm()
                    if (km > 0) add("Distance" to "${Fmt.dist(km, st.distanceUnit)} ${st.distanceUnit.label}")
                    if (w.isCardio(lk)) {
                        if (km > 0) add("Pace" to Fmt.pace(w.durationMs, km, st.distanceUnit))
                    } else if (w.externalId == null) {
                        add("Exercises" to w.exercises.size.toString())
                        add("Volume" to Fmt.bigWeight(vol, st.weightUnit))
                        add("Sets" to w.setCount().toString())
                        add("Reps" to reps.toString())
                    }
                    w.steps?.let { add("Steps" to "%,d".format(it)) }
                    w.avgHr?.let { add("Avg HR" to "$it bpm") }
                    w.maxHr?.let { add("Max HR" to "$it bpm") }
                })
            }
            if (groups.isNotEmpty()) item {
                SectionLabel("Muscle distribution")
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(
                        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(16.dp)).border(1.dp, C.Border, RoundedCornerShape(16.dp)).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        groups.entries.sortedByDescending { it.value }.forEach { (g, v) ->
                            Row {
                                Text(g.label, fontSize = 17.sp, modifier = Modifier.weight(1f))
                                Text("${Math.round(v / groupTotal * 100)}%", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Box(
                        Modifier.weight(0.95f).clip(RoundedCornerShape(16.dp)).border(1.dp, C.Border, RoundedCornerShape(16.dp)).padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) { BodyHeatmap(ms.mapValues { (it.value / maxMs).toFloat() }, figureWidth = 70, showLabels = false) }
                }
            }
            item { SectionLabel("Performed exercises") }
            items(w.exercises, key = { it.id }) { we ->
                val ex = lk[we.exerciseId]
                Column(Modifier.padding(bottom = 22.dp)) {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { nav.push(Screen.ExerciseDetail(ex.id)) },
                        verticalAlignment = Alignment.CenterVertically) {
                        ExerciseThumb(ex)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(ex.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            if (we.supersetGroup != null) Text("Superset ${supersetLetter(we.supersetGroup)}", color = C.Text2, fontSize = 13.sp)
                        }
                    }
                    if (we.notes.isNotBlank()) Text(we.notes, color = C.Text2, fontSize = 16.sp, modifier = Modifier.padding(top = 10.dp))
                    Spacer(Modifier.height(8.dp))
                    var n = 0
                    we.sets.forEach { set ->
                        if (set.type != SetType.WARMUP) n++
                        Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            val badgeColor = when (set.type) { SetType.WARMUP -> C.Warmup; SetType.DROP -> C.Drop; SetType.FAILURE -> C.Failure; else -> C.Text }
                            Box(Modifier.size(26.dp).clip(RoundedCornerShape(6.dp)).background(C.Surface2), contentAlignment = Alignment.Center) {
                                Text(if (set.type == SetType.NORMAL) "$n" else set.type.short, color = badgeColor, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                            Spacer(Modifier.width(16.dp))
                            @OptIn(ExperimentalLayoutApi::class)
                            FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(setLine(set, ex.type, st) + (set.rpe?.let { "  @${Fmt.num(it, 1)}" } ?: ""), fontSize = 17.sp, color = C.Text)
                                prBySet[set.id]?.forEach { label ->
                                    Row(Modifier.align(Alignment.CenterVertically), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.EmojiEvents, null, tint = C.Gold, modifier = Modifier.size(16.dp))
                                        Text(" $label", color = C.Gold, fontSize = 15.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // floating top buttons
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp)) {
            CircleIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Back") { nav.pop() }
            Spacer(Modifier.weight(1f))
            Box {
                CircleIconButton(Icons.Default.MoreVert, "More") { menu = true }
                DropdownMenu(menu, { menu = false }, containerColor = C.Surface2) {
                    MenuItem("Edit workout", Icons.Default.Edit) { menu = false; nav.push(Screen.WorkoutEdit(w.id)) }
                    MenuItem("Rate effort", Icons.Default.TrackChanges) { menu = false; effortDialog = true }
                    MenuItem("Save as routine", Icons.Default.Assignment) { menu = false; Repository.saveWorkoutAsRoutine(w.id)?.let { nav.push(Screen.RoutineEditor(it)) } }
                    MenuItem("Delete workout", Icons.Default.Delete, C.Red) { menu = false; confirmDelete = true }
                }
            }
        }

        // floating action pill
        Row(
            Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(18.dp)
                .clip(RoundedCornerShape(50)).background(C.Surface2).border(1.dp, C.Border, RoundedCornerShape(50)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PillAction(Icons.Default.Replay, "Repeat") { Repository.repeatWorkout(w.id); if (Repository.data.active != null) nav.push(Screen.ActiveWorkout) }
            Box(Modifier.width(1.dp).height(26.dp).background(C.Border))
            PillAction(Icons.Default.Edit, "Edit") { nav.push(Screen.WorkoutEdit(w.id)) }
            Box(Modifier.width(1.dp).height(26.dp).background(C.Border))
            PillAction(Icons.Default.Share, "Share") { share() }
        }
        if (s.justFinished && !celebrated.value) ConfettiBurst(Modifier.fillMaxSize()) { celebrated.value = true }
    } }
    if (effortDialog) EffortDialog(w.effort ?: w.effortScore(), { effortDialog = false }) { v -> Repository.saveWorkout(w.copy(effort = v)) }
    if (confirmDelete) ConfirmDialog("Delete workout?", "This can't be undone.", "Delete", true, { confirmDelete = false }) {
        Repository.deleteWorkout(w.id); nav.pop()
    }
}

@Composable
private fun PillAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Row(Modifier.clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, label, tint = C.Text, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** "80 kg × 11 reps" style line for the detail page. */
private fun setLine(s: WorkoutSet, t: ExerciseType, st: Settings): String {
    val w = s.weightKg?.let { Fmt.weight(it, st.weightUnit) + " " + st.weightUnit.label }
    val reps = "${s.reps ?: 0} reps"
    val dist = s.distanceKm?.let { Fmt.dist(it, st.distanceUnit) + " " + st.distanceUnit.label }
    val time = s.durationSec?.let { Fmt.clock(it) }
    return when (t) {
        ExerciseType.WEIGHT_REPS -> "${w ?: "0 ${st.weightUnit.label}"} × $reps"
        ExerciseType.REPS_ONLY -> reps
        ExerciseType.WEIGHTED_BODYWEIGHT -> "+${w ?: "0"} × $reps"
        ExerciseType.ASSISTED_BODYWEIGHT -> "−${w ?: "0"} × $reps"
        ExerciseType.DURATION -> time ?: "0:00"
        ExerciseType.DISTANCE_DURATION -> listOfNotNull(dist, time).joinToString(" · ")
        ExerciseType.WEIGHT_DISTANCE -> listOfNotNull(w, dist).joinToString(" · ")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutEditScreen(id: String) {
    val nav = LocalNav.current
    val d by Repository.state.collectAsState()
    val me = com.liftlog.app.ui.LocalScreen.current
    val original = retain("original") { Repository.data.workouts.firstOrNull { it.id == id } } ?: run { LaunchedEffect(Unit) { nav.popSelf(me) }; return }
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
