package com.liftlog.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liftlog.app.data.*
import com.liftlog.app.ui.theme.C
import kotlinx.coroutines.delay

enum class EditorMode { LIVE, TEMPLATE, EDIT }

enum class ExMenu { OPEN, MOVE_UP, MOVE_DOWN, REPLACE, SUPERSET_NEXT, REMOVE_SUPERSET, WARMUP, PLATES, REMOVE }

/** Pure list operations shared by every editor. */
object ExOps {
    fun mapEx(l: List<WorkoutExercise>, weId: String, f: (WorkoutExercise) -> WorkoutExercise) = l.map { if (it.id == weId) f(it) else it }
    fun updateSet(l: List<WorkoutExercise>, weId: String, setId: String, f: (WorkoutSet) -> WorkoutSet) =
        mapEx(l, weId) { we -> we.copy(sets = we.sets.map { if (it.id == setId) f(it) else it }) }
    fun addSet(l: List<WorkoutExercise>, weId: String) = mapEx(l, weId) { it.withAddedSet() }
    fun removeSet(l: List<WorkoutExercise>, weId: String, setId: String) = mapEx(l, weId) { we -> we.copy(sets = we.sets.filterNot { it.id == setId }) }
    fun move(l: List<WorkoutExercise>, weId: String, delta: Int): List<WorkoutExercise> {
        val i = l.indexOfFirst { it.id == weId }; val j = i + delta
        if (i < 0 || j !in l.indices) return l
        return l.toMutableList().also { val t = it[i]; it[i] = it[j]; it[j] = t }
    }
    fun remove(l: List<WorkoutExercise>, weId: String) = l.filterNot { it.id == weId }
    fun replace(l: List<WorkoutExercise>, weId: String, exId: String) =
        mapEx(l, weId) { it.copy(exerciseId = exId, sets = it.sets.map { s -> s.copy(weightKg = null, reps = null, durationSec = null, distanceKm = null, completed = false) }) }
    fun supersetNext(l: List<WorkoutExercise>, weId: String): List<WorkoutExercise> {
        val i = l.indexOfFirst { it.id == weId }
        if (i < 0 || i == l.lastIndex) return l
        val group = l[i].supersetGroup ?: l[i + 1].supersetGroup ?: ((l.mapNotNull { it.supersetGroup }.maxOrNull() ?: -1) + 1)
        return l.mapIndexed { k, we -> if (k == i || k == i + 1) we.copy(supersetGroup = group) else we }
    }
    fun removeSuperset(l: List<WorkoutExercise>, weId: String): List<WorkoutExercise> {
        val g = l.firstOrNull { it.id == weId }?.supersetGroup ?: return l
        val out = l.map { if (it.id == weId) it.copy(supersetGroup = null) else it }
        return if (out.count { it.supersetGroup == g } < 2) out.map { if (it.supersetGroup == g) it.copy(supersetGroup = null) else it } else out
    }
    fun addWarmups(l: List<WorkoutExercise>, weId: String, s: Settings, prev: List<WorkoutSet>) = mapEx(l, weId) { we ->
        val working = we.sets.filter { it.type != SetType.WARMUP }.mapNotNull { it.weightKg }.maxOrNull()
            ?: prev.filter { it.type != SetType.WARMUP }.mapNotNull { it.weightKg }.maxOrNull() ?: return@mapEx we
        we.copy(sets = warmupSets(working, s) + we.sets.filter { it.type != SetType.WARMUP })
    }
}

class ExerciseCallbacks(
    val onSet: (setId: String, (WorkoutSet) -> WorkoutSet) -> Unit,
    val onToggle: (setId: String) -> Unit = {},
    val onAddSet: () -> Unit,
    val onRemoveSet: (String) -> Unit,
    val onNotes: (String) -> Unit,
    val onRest: (Int) -> Unit,
    val onMenu: (ExMenu) -> Unit,
    val onRepRange: ((Int?, Int?) -> Unit)? = null,
    val onStopwatch: ((setId: String) -> Unit)? = null,
)

fun supersetLetter(g: Int) = ('A' + (g % 26)).toString()

@Composable
fun ExerciseCard(
    we: WorkoutExercise,
    ex: Exercise,
    mode: EditorMode,
    settings: Settings,
    previous: List<WorkoutSet>,
    cb: ExerciseCallbacks,
    prSetIds: Set<String> = emptySet(),
    isFirst: Boolean = false,
    isLast: Boolean = false,
    stopwatchSetId: String? = null,
    stopwatchStartMs: Long? = null,
) {
    var menu by remember { mutableStateOf(false) }
    var restDialog by remember { mutableStateOf(false) }
    val ssColor = we.supersetGroup?.let { C.Superset[it % C.Superset.size] }
    Row(
        Modifier.padding(horizontal = 12.dp, vertical = 6.dp).fillMaxWidth().height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(24.dp)).background(C.Surface)
            .border(1.dp, ssColor?.copy(alpha = 0.7f) ?: C.Border, RoundedCornerShape(24.dp))
    ) {
        if (ssColor != null) Box(Modifier.width(5.dp).fillMaxHeight().background(ssColor))
        Column(Modifier.weight(1f).padding(vertical = 12.dp)) {
            // header
            Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clickable { cb.onMenu(ExMenu.OPEN) }) { ExerciseAvatar(ex, 40.dp) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f).clickable { cb.onMenu(ExMenu.OPEN) }) {
                    Text(ex.name, color = C.Accent, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (we.supersetGroup != null) Text("Superset ${supersetLetter(we.supersetGroup)}", color = ssColor ?: C.Text2, fontSize = 12.sp)
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Exercise options") }
                    DropdownMenu(menu, { menu = false }, containerColor = C.Surface2) {
                        if (!isFirst) MenuItem("Move up", Icons.Default.ArrowUpward) { menu = false; cb.onMenu(ExMenu.MOVE_UP) }
                        if (!isLast) MenuItem("Move down", Icons.Default.ArrowDownward) { menu = false; cb.onMenu(ExMenu.MOVE_DOWN) }
                        MenuItem("Replace exercise", Icons.Default.SwapHoriz) { menu = false; cb.onMenu(ExMenu.REPLACE) }
                        if (!isLast) MenuItem("Superset with next", Icons.Default.Link) { menu = false; cb.onMenu(ExMenu.SUPERSET_NEXT) }
                        if (we.supersetGroup != null) MenuItem("Remove from superset", Icons.Default.LinkOff) { menu = false; cb.onMenu(ExMenu.REMOVE_SUPERSET) }
                        if (ex.type.hasWeight) MenuItem("Add warm-up sets", Icons.Default.Whatshot) { menu = false; cb.onMenu(ExMenu.WARMUP) }
                        if (settings.plateCalculator && (ex.equipment == Equipment.BARBELL || ex.equipment == Equipment.SMITH))
                            MenuItem("Plate calculator", Icons.Default.Calculate) { menu = false; cb.onMenu(ExMenu.PLATES) }
                        MenuItem("Remove exercise", Icons.Default.Close, C.Red) { menu = false; cb.onMenu(ExMenu.REMOVE) }
                    }
                }
            }
            // notes
            NotesField(we.notes, cb.onNotes)
            // rest timer
            Row(
                Modifier.padding(horizontal = 16.dp).clip(RoundedCornerShape(6.dp)).clickable { restDialog = true }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Timer, null, tint = C.Accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                val rest = we.restSec
                Text("Rest Timer: " + if (rest == null) "Default (${Fmt.rest(settings.defaultRestSec)})" else Fmt.rest(rest), color = C.Accent, fontSize = 14.sp)
            }
            if (cb.onRepRange != null && ex.type.hasReps) RepRangeRow(we.repMin, we.repMax, cb.onRepRange)
            Spacer(Modifier.height(6.dp))
            // column headers
            val showCheck = mode != EditorMode.TEMPLATE
            val showRpe = settings.rpeTracking && mode != EditorMode.TEMPLATE && ex.type.hasReps
            Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                HeaderText("SET", Modifier.width(40.dp))
                HeaderText("PREVIOUS", Modifier.weight(1f))
                fieldLabels(ex.type, settings).forEach { HeaderText(it, Modifier.width(72.dp)) }
                if (showRpe) HeaderText("RPE", Modifier.width(44.dp))
                if (showCheck) Box(Modifier.width(44.dp), contentAlignment = Alignment.Center) { Icon(Icons.Default.Check, null, tint = C.Text2, modifier = Modifier.size(16.dp)) }
            }
            var normalIdx = 0
            we.sets.forEachIndexed { i, s ->
                if (s.type != SetType.WARMUP) normalIdx++
                val setLabel = if (s.type == SetType.NORMAL) normalIdx.toString() else s.type.short
                key(s.id) { SetRow(
                    set = s, label = setLabel, ex = ex, settings = settings,
                    prev = previous.getOrNull(i), mode = mode, showRpe = showRpe, isPr = s.id in prSetIds,
                    onChange = { f -> cb.onSet(s.id, f) }, onToggle = { cb.onToggle(s.id) }, onRemove = { cb.onRemoveSet(s.id) },
                    stopwatchRunning = stopwatchSetId == s.id, stopwatchStartMs = stopwatchStartMs,
                    onStopwatch = cb.onStopwatch?.takeIf { settings.inlineTimer && ex.type.hasDuration && mode == EditorMode.LIVE }?.let { f -> { f(s.id) } },
                ) }
            }
            Spacer(Modifier.height(6.dp))
            SecondaryButton("Add set", Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(44.dp), icon = Icons.Default.Add) { cb.onAddSet() }
        }
    }
    if (restDialog) RestPickerDialog(we.restSec ?: settings.defaultRestSec, { restDialog = false }) { cb.onRest(it) }
}

@Composable
private fun HeaderText(t: String, modifier: Modifier) =
    Text(t, modifier, color = C.Text2, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)

fun fieldLabels(t: ExerciseType, s: Settings): List<String> {
    val w = s.weightUnit.label.uppercase()
    val d = s.distanceUnit.label.uppercase()
    return when (t) {
        ExerciseType.WEIGHT_REPS -> listOf(w, "REPS")
        ExerciseType.REPS_ONLY -> listOf("REPS")
        ExerciseType.WEIGHTED_BODYWEIGHT -> listOf("+$w", "REPS")
        ExerciseType.ASSISTED_BODYWEIGHT -> listOf("-$w", "REPS")
        ExerciseType.DURATION -> listOf("TIME")
        ExerciseType.DISTANCE_DURATION -> listOf(d, "TIME")
        ExerciseType.WEIGHT_DISTANCE -> listOf(w, d)
    }
}

fun describeSet(s: WorkoutSet, t: ExerciseType, st: Settings): String {
    val w = s.weightKg?.let { Fmt.weight(it, st.weightUnit) + st.weightUnit.label } ?: ""
    return when (t) {
        ExerciseType.WEIGHT_REPS -> "$w x ${s.reps ?: 0}"
        ExerciseType.REPS_ONLY -> "${s.reps ?: 0} reps"
        ExerciseType.WEIGHTED_BODYWEIGHT -> "+$w x ${s.reps ?: 0}"
        ExerciseType.ASSISTED_BODYWEIGHT -> "-$w x ${s.reps ?: 0}"
        ExerciseType.DURATION -> Fmt.clock(s.durationSec ?: 0)
        ExerciseType.DISTANCE_DURATION -> (s.distanceKm?.let { "${Fmt.dist(it, st.distanceUnit)}${st.distanceUnit.label} · " } ?: "") + Fmt.clock(s.durationSec ?: 0)
        ExerciseType.WEIGHT_DISTANCE -> "$w · ${Fmt.dist(s.distanceKm ?: 0.0, st.distanceUnit)}${st.distanceUnit.label}"
    }
}

fun parseClock(s: String): Int? {
    val t = s.trim()
    if (t.isEmpty()) return null
    val parts = t.split(':').map { it.toIntOrNull() ?: return null }
    return when (parts.size) { 1 -> parts[0]; 2 -> parts[0] * 60 + parts[1]; 3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]; else -> null }
}

@Composable
private fun SetRow(
    set: WorkoutSet, label: String, ex: Exercise, settings: Settings, prev: WorkoutSet?, mode: EditorMode, showRpe: Boolean, isPr: Boolean,
    onChange: ((WorkoutSet) -> WorkoutSet) -> Unit, onToggle: () -> Unit, onRemove: () -> Unit,
    stopwatchRunning: Boolean, stopwatchStartMs: Long?, onStopwatch: (() -> Unit)?,
) {
    val t = ex.type
    val done = set.completed && mode != EditorMode.TEMPLATE
    var typeMenu by remember { mutableStateOf(false) }
    var rpeMenu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().background(if (done) C.Done else Color.Transparent).padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(40.dp)) {
            Row(Modifier.clip(RoundedCornerShape(6.dp)).clickable { typeMenu = true }.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    label, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                    color = when (set.type) { SetType.WARMUP -> C.Warmup; SetType.DROP -> C.Drop; SetType.FAILURE -> C.Failure; else -> C.Text }
                )
                if (isPr) Icon(Icons.Default.EmojiEvents, "PR", tint = C.Gold, modifier = Modifier.size(13.dp))
            }
            DropdownMenu(typeMenu, { typeMenu = false }, containerColor = C.Surface2) {
                SetType.entries.forEach { st ->
                    MenuItem(st.label, color = if (st == set.type) C.Accent else C.Text) { typeMenu = false; onChange { it.copy(type = st) } }
                }
                MenuItem("Remove set", Icons.Default.Delete, C.Red) { typeMenu = false; onRemove() }
            }
        }
        // previous
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (onStopwatch != null) {
                IconButton(onClick = onStopwatch, modifier = Modifier.size(28.dp)) {
                    Icon(if (stopwatchRunning) Icons.Default.Stop else Icons.Default.PlayArrow, "Stopwatch", tint = C.Accent)
                }
            }
            if (stopwatchRunning && stopwatchStartMs != null) {
                var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
                LaunchedEffect(Unit) { while (true) { delay(250); now = System.currentTimeMillis() } }
                Text(Fmt.clock(((now - stopwatchStartMs) / 1000).toInt() + (set.durationSec ?: 0)), color = C.Accent, fontWeight = FontWeight.Bold)
            } else {
                Text(
                    prev?.let { describeSet(it, t, settings) } ?: "-", color = C.Text2, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(enabled = prev != null && mode != EditorMode.TEMPLATE) {
                        prev?.let { p -> onChange { it.copy(weightKg = p.weightKg, reps = p.reps, durationSec = p.durationSec, distanceKm = p.distanceKm) } }
                    }.padding(4.dp)
                )
            }
        }
        // value fields
        if (t.hasWeight) WeightField(set.weightKg, prev?.weightKg, settings.weightUnit) { v -> onChange { it.copy(weightKg = v) } }
        if (t == ExerciseType.DISTANCE_DURATION) DistanceField(set.distanceKm, prev?.distanceKm, settings.distanceUnit) { v -> onChange { it.copy(distanceKm = v) } }
        if (t.hasReps) IntField(set.reps, prev?.reps) { v -> onChange { it.copy(reps = v) } }
        if (t.hasDuration) ClockField(set.durationSec, prev?.durationSec) { v -> onChange { it.copy(durationSec = v) } }
        if (t == ExerciseType.WEIGHT_DISTANCE) DistanceField(set.distanceKm, prev?.distanceKm, settings.distanceUnit) { v -> onChange { it.copy(distanceKm = v) } }
        if (showRpe) {
            Box(Modifier.width(44.dp), contentAlignment = Alignment.Center) {
                Text(set.rpe?.let { Fmt.num(it, 1) } ?: "–", color = if (set.rpe != null) C.Text else C.Text3,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { rpeMenu = true }.padding(6.dp))
                DropdownMenu(rpeMenu, { rpeMenu = false }, containerColor = C.Surface2) {
                    listOf(10.0, 9.5, 9.0, 8.5, 8.0, 7.5, 7.0, 6.5, 6.0).forEach { r ->
                        MenuItem(Fmt.num(r, 1)) { rpeMenu = false; onChange { it.copy(rpe = r) } }
                    }
                    MenuItem("Clear") { rpeMenu = false; onChange { it.copy(rpe = null) } }
                }
            }
        }
        if (mode != EditorMode.TEMPLATE) {
            Box(Modifier.width(44.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).background(if (done) C.Green else C.Surface2).clickable(onClick = onToggle),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Default.Check, "Complete set", tint = if (done) Color.White else C.Text2, modifier = Modifier.size(20.dp)) }
            }
        }
    }
}

@Composable
private fun InputBox(text: String, placeholder: String, keyboard: KeyboardType, onText: (String) -> Unit) {
    Box(Modifier.width(72.dp).padding(horizontal = 4.dp)) {
        BasicTextField(
            value = text, onValueChange = onText, singleLine = true,
            textStyle = TextStyle(color = C.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
            cursorBrush = SolidColor(C.Accent),
            keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = androidx.compose.ui.text.input.ImeAction.Next),
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(C.Surface2.copy(alpha = 0.6f)).padding(vertical = 7.dp),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.Center) {
                    if (text.isEmpty()) Text(placeholder, color = C.Text3, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    inner()
                }
            }
        )
    }
}

/** Text state that keeps what the user typed ("62.") while syncing external changes. */
@Composable
private fun SyncedText(value: String, parse: (String) -> Any?, content: @Composable (String, (String) -> Unit) -> Unit, onParsed: (String) -> Unit) {
    var text by remember { mutableStateOf(value) }
    LaunchedEffect(value) { if (parse(text) != parse(value)) text = value }
    content(text) { text = it; onParsed(it) }
}

@Composable
private fun WeightField(kg: Double?, prevKg: Double?, u: WeightUnit, onValue: (Double?) -> Unit) {
    val shown = kg?.let { Fmt.num(Units.toDisplay(it, u), 2) } ?: ""
    val parse: (String) -> Any? = { it.replace(',', '.').toDoubleOrNull()?.let { v -> Math.round(v * 100) } }
    SyncedText(shown, parse, { t, set -> InputBox(t, prevKg?.let { Fmt.weight(it, u) } ?: "0", KeyboardType.Decimal, set) }) { s ->
        val v = s.replace(',', '.').toDoubleOrNull()
        onValue(v?.let { Units.fromDisplay(it, u) })
    }
}

@Composable
private fun DistanceField(km: Double?, prevKm: Double?, u: DistanceUnit, onValue: (Double?) -> Unit) {
    val shown = km?.let { Fmt.num(Units.distToDisplay(it, u), 2) } ?: ""
    val parse: (String) -> Any? = { it.replace(',', '.').toDoubleOrNull()?.let { v -> Math.round(v * 100) } }
    SyncedText(shown, parse, { t, set -> InputBox(t, prevKm?.let { Fmt.dist(it, u) } ?: "0", KeyboardType.Decimal, set) }) { s ->
        onValue(s.replace(',', '.').toDoubleOrNull()?.let { Units.distFromDisplay(it, u) })
    }
}

@Composable
private fun IntField(v: Int?, prev: Int?, onValue: (Int?) -> Unit) {
    SyncedText(v?.toString() ?: "", { it.toIntOrNull() }, { t, set -> InputBox(t, prev?.toString() ?: "0", KeyboardType.Number, set) }) { s ->
        onValue(s.filter { it.isDigit() }.toIntOrNull())
    }
}

@Composable
private fun ClockField(sec: Int?, prev: Int?, onValue: (Int?) -> Unit) {
    SyncedText(sec?.let { Fmt.clock(it) } ?: "", { parseClock(it) }, { t, set -> InputBox(t, prev?.let { Fmt.clock(it) } ?: "0:00", KeyboardType.Text, set) }) { s ->
        onValue(parseClock(s))
    }
}

@Composable
private fun NotesField(notes: String, onNotes: (String) -> Unit) {
    var text by remember { mutableStateOf(notes) }
    LaunchedEffect(notes) { if (notes != text) text = notes }
    BasicTextField(
        value = text, onValueChange = { text = it; onNotes(it) },
        textStyle = TextStyle(color = C.Text, fontSize = 14.sp), cursorBrush = SolidColor(C.Accent),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        decorationBox = { inner -> Box { if (text.isEmpty()) Text("Add notes here...", color = C.Text3, fontSize = 14.sp); inner() } }
    )
}

@Composable
private fun RepRangeRow(min: Int?, max: Int?, onChange: (Int?, Int?) -> Unit) {
    Row(Modifier.padding(horizontal = 16.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Rep range", color = C.Text2, fontSize = 14.sp)
        Spacer(Modifier.width(8.dp))
        IntField(min, null) { onChange(it, max) }
        Text("–", color = C.Text2)
        IntField(max, null) { onChange(min, it) }
    }
}

@Composable
fun PlateCalculatorDialog(initialKg: Double?, settings: Settings, onDismiss: () -> Unit) {
    val u = settings.weightUnit
    var text by remember { mutableStateOf(initialKg?.let { Fmt.weight(it, u) } ?: "") }
    val total = text.replace(',', '.').toDoubleOrNull()?.let { Units.fromDisplay(it, u) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = C.Surface, title = { Text("Plate Calculator") },
        text = {
            Column {
                OutlinedTextField(text, { text = it }, label = { Text("Total weight (${u.label})") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                Spacer(Modifier.height(12.dp))
                Text("Bar: ${Fmt.weightU(settings.barWeightKg, u)}", color = C.Text2)
                if (total != null) {
                    val (plates, left) = platesPerSide(total, settings.barWeightKg, settings.availablePlatesKg)
                    Spacer(Modifier.height(8.dp))
                    Text("Per side", fontWeight = FontWeight.SemiBold)
                    if (plates.isEmpty()) Text("Just the bar", color = C.Text2)
                    PlateVisual(plates)
                    plates.groupingBy { it }.eachCount().forEach { (p, n) -> Text("$n × ${Fmt.weightU(p, u)}") }
                    if (left > 0.01) Text("Can't load ${Fmt.weightU(left, u)} per side with your plates", color = C.Warmup, fontSize = 13.sp)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done", color = C.Accent) } }
    )
}

@Composable
fun PlateVisual(plates: List<Double>) {
    Row(Modifier.padding(vertical = 8.dp).height(70.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(30.dp).height(8.dp).background(C.Text3))
        plates.forEach { p ->
            val h = (24 + p * 1.8).coerceAtMost(70.0).dp
            val color = when { p >= 25 -> C.Red; p >= 20 -> C.Blue; p >= 15 -> C.Gold; p >= 10 -> C.Green; else -> C.Text2 }
            Box(Modifier.padding(horizontal = 1.dp).width(10.dp).height(h).clip(RoundedCornerShape(2.dp)).background(color))
        }
        Box(Modifier.width(16.dp).height(8.dp).background(C.Text3))
    }
}
