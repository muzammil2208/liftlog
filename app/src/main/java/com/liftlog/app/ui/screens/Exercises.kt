package com.liftlog.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liftlog.app.data.*
import com.liftlog.app.ui.LocalNav
import com.liftlog.app.ui.Screen
import com.liftlog.app.ui.retain
import com.liftlog.app.ui.components.*
import com.liftlog.app.ui.theme.C

@Composable
private fun <T> FilterDropdown(label: String, options: List<T>, selected: T?, name: (T) -> String, onSelect: (T?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.clip(RoundedCornerShape(50)).background(if (selected != null) C.Accent else C.Surface2).clickable { open = true }
                .padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            Text(selected?.let(name) ?: label, color = if (selected != null) Color.White else C.Text, fontSize = 14.sp)
            Icon(Icons.Default.ArrowDropDown, null, tint = if (selected != null) Color.White else C.Text2)
        }
        DropdownMenu(open, { open = false }, containerColor = C.Surface2, modifier = Modifier.heightIn(max = 420.dp)) {
            MenuItem("All") { open = false; onSelect(null) }
            options.forEach { o -> MenuItem(name(o), color = if (o == selected) C.Accent else C.Text) { open = false; onSelect(o) } }
        }
    }
}

@Composable
private fun ExerciseList(
    d: AppData,
    selected: Set<String>,
    onTap: (Exercise) -> Unit,
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit = {},
) {
    var query by remember { mutableStateOf("") }
    var eq by remember { mutableStateOf<Equipment?>(null) }
    var muscle by remember { mutableStateOf<Muscle?>(null) }
    val all = remember(d.customExercises) { (d.customExercises + ExerciseLibrary.all).sortedBy { it.name.lowercase() } }
    val recentIds = remember(d.workouts) { d.workouts.take(20).flatMap { w -> w.exercises.map { it.exerciseId } }.distinct().take(12) }
    val lk = d.lookup()
    val filtered = all.filter { e ->
        (query.isBlank() || query.lowercase().split(' ').all { it in e.name.lowercase() }) &&
            (eq == null || e.equipment == eq) && (muscle == null || e.primary == muscle || muscle in e.secondary)
    }
    val showRecent = query.isBlank() && eq == null && muscle == null && recentIds.isNotEmpty()
    Column(modifier) {
        header()
        OutlinedTextField(
            query, { query = it }, placeholder = { Text("Search exercise") }, singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = { if (query.isNotEmpty()) IconButton({ query = "" }) { Icon(Icons.Default.Close, "Clear") } },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), shape = RoundedCornerShape(12.dp)
        )
        Row(Modifier.padding(16.dp, 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterDropdown("All Equipment", Equipment.entries, eq, { it.label }) { eq = it }
            FilterDropdown("All Muscles", Muscle.entries, muscle, { it.label }) { muscle = it }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 100.dp)) {
            if (showRecent) {
                item { Text("Recent Exercises", color = C.Text2, fontSize = 13.sp, modifier = Modifier.padding(16.dp, 8.dp)) }
                items(recentIds.map { lk[it] }, key = { "r_" + it.id }) { e -> ExerciseRow(e, e.id in selected) { onTap(e) } }
                item { Text("All Exercises", color = C.Text2, fontSize = 13.sp, modifier = Modifier.padding(16.dp, 8.dp)) }
            }
            items(filtered, key = { it.id }) { e -> ExerciseRow(e, e.id in selected) { onTap(e) } }
            if (filtered.isEmpty()) item { EmptyState(Icons.Default.SearchOff, "No exercises found", "Try another search, or create a custom exercise.") }
        }
    }
}

@Composable
private fun ExerciseRow(e: Exercise, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(if (selected) C.AccentDim else Color.Transparent).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ExerciseAvatar(e)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(e.name, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(e.primary.label + if (e.custom) " · Custom" else "", color = C.Text2, fontSize = 13.sp)
        }
        if (selected) Icon(Icons.Default.CheckCircle, null, tint = C.Accent)
    }
}

@Composable
fun ExercisePickerScreen(s: Screen.ExercisePicker) {
    val nav = LocalNav.current
    val d by Repository.state.collectAsState()
    val selected = retain("selected") { mutableStateListOf<String>() }
    Scaffold(
        containerColor = C.Bg,
        topBar = {
            TopBar(s.title, onBack = { nav.pop() }) {
                TextButton(onClick = { nav.push(Screen.CreateExercise { id -> if (s.multi) selected.add(id) else { nav.pop(); s.onPick(listOf(id)) } }) }) {
                    Text("Create", color = C.Accent)
                }
            }
        },
        floatingActionButtonPosition = FabPosition.Center,
        floatingActionButton = {
            if (s.multi && selected.isNotEmpty()) PrimaryButton("Add ${selected.size} exercise${if (selected.size > 1) "s" else ""}", Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                val ids = selected.toList(); nav.pop(); s.onPick(ids)
            }
        }
    ) { pad ->
        ExerciseList(d, selected.toSet(), { e ->
            if (s.multi) { if (e.id in selected) selected.remove(e.id) else selected.add(e.id) } else { nav.pop(); s.onPick(listOf(e.id)) }
        }, Modifier.padding(pad))
    }
}

@Composable
fun ExerciseLibraryScreen() {
    val nav = LocalNav.current
    val d by Repository.state.collectAsState()
    Scaffold(containerColor = C.Bg, topBar = {
        TopBar("Exercises", onBack = { nav.pop() }) {
            TextButton(onClick = { nav.push(Screen.CreateExercise { nav.push(Screen.ExerciseDetail(it)) }) }) { Text("Create", color = C.Accent) }
        }
    }) { pad -> ExerciseList(d, emptySet(), { nav.push(Screen.ExerciseDetail(it.id)) }, Modifier.padding(pad)) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateExerciseScreen(s: Screen.CreateExercise) {
    val nav = LocalNav.current
    var name by remember { mutableStateOf("") }
    var eq by remember { mutableStateOf(Equipment.NONE) }
    var primary by remember { mutableStateOf<Muscle?>(null) }
    val secondary = remember { mutableStateListOf<Muscle>() }
    var type by remember { mutableStateOf(ExerciseType.WEIGHT_REPS) }
    Scaffold(containerColor = C.Bg, topBar = {
        TopBar("Create Exercise", onBack = { nav.pop() }) {
            TextButton(enabled = name.isNotBlank() && primary != null, onClick = {
                val e = Exercise("custom_" + ExerciseLibrary.slug(name) + "_" + newId().take(6), name.trim(), eq, primary!!, secondary.toList(), type, custom = true)
                Repository.addCustomExercise(e); nav.pop(); s.onCreated(e.id)
            }) { Text("Save", color = if (name.isNotBlank() && primary != null) C.Accent else C.Text3) }
        }
    }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("Exercise name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Text("Equipment", color = C.Text2)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Equipment.entries.forEach { o -> Chip(o.label, o == eq) { eq = o } }
            }
            Text("Primary muscle", color = C.Text2)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Muscle.entries.forEach { o -> Chip(o.label, o == primary) { primary = o; secondary.remove(o) } }
            }
            Text("Other muscles (optional)", color = C.Text2)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Muscle.entries.filter { it != primary }.forEach { o -> Chip(o.label, o in secondary) { if (o in secondary) secondary.remove(o) else secondary.add(o) } }
            }
            Text("Exercise type", color = C.Text2)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExerciseType.entries.forEach { o -> Chip(o.label, o == type) { type = o } }
            }
        }
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(50)).background(if (selected) C.Accent else C.Surface2).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp)) {
        Text(text, color = if (selected) Color.White else C.Text, fontSize = 14.sp)
    }
}

private enum class ExMetric(val label: String) {
    HEAVIEST("Heaviest Weight"), ONE_RM("One Rep Max"), BEST_SET_VOL("Best Set Volume"), VOLUME("Workout Volume"),
    TOTAL_REPS("Total Reps"), MOST_REPS("Most Reps"), BEST_TIME("Best Time"), TOTAL_TIME("Total Time"), BEST_DIST("Best Distance"), TOTAL_DIST("Total Distance")
}

private fun metricsFor(t: ExerciseType) = when (t) {
    ExerciseType.WEIGHT_REPS, ExerciseType.WEIGHTED_BODYWEIGHT -> listOf(ExMetric.HEAVIEST, ExMetric.ONE_RM, ExMetric.BEST_SET_VOL, ExMetric.VOLUME, ExMetric.TOTAL_REPS)
    ExerciseType.REPS_ONLY, ExerciseType.ASSISTED_BODYWEIGHT -> listOf(ExMetric.MOST_REPS, ExMetric.TOTAL_REPS)
    ExerciseType.DURATION -> listOf(ExMetric.BEST_TIME, ExMetric.TOTAL_TIME)
    ExerciseType.DISTANCE_DURATION -> listOf(ExMetric.BEST_DIST, ExMetric.TOTAL_DIST, ExMetric.TOTAL_TIME)
    ExerciseType.WEIGHT_DISTANCE -> listOf(ExMetric.HEAVIEST, ExMetric.BEST_DIST, ExMetric.TOTAL_DIST)
}

enum class Range(val label: String, val days: Int?) { M1("1M", 30), M3("3M", 91), Y1("1Y", 365), ALL("All", null) }

@Composable
fun ExerciseDetailScreen(id: String) {
    val nav = LocalNav.current
    val d by Repository.state.collectAsState()
    val lk = d.lookup()
    val ex = lk[id]
    val st = d.settings
    var tab by retain("tab") { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val history = remember(d.workouts, id) {
        d.workouts.mapNotNull { w -> w.exercises.filter { it.exerciseId == id }.takeIf { it.isNotEmpty() }?.let { w to it } }
    }
    Scaffold(containerColor = C.Bg, topBar = {
        TopBar(ex.name, onBack = { nav.pop() }) {
            if (ex.custom) Box {
                IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                DropdownMenu(menu, { menu = false }, containerColor = C.Surface2) {
                    MenuItem("Delete exercise", Icons.Default.Delete, C.Red) { menu = false; confirmDelete = true }
                }
            }
        }
    }) { pad ->
        Column(Modifier.padding(pad)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                listOf("Summary", "History", "Records", "Notes").forEachIndexed { i, t ->
                    Column(Modifier.weight(1f).clickable { tab = i }.padding(top = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(t, maxLines = 1, fontSize = 15.sp, fontWeight = if (tab == i) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (tab == i) C.Accent else C.Text2)
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.fillMaxWidth(0.7f).height(3.dp).clip(RoundedCornerShape(2.dp)).background(if (tab == i) C.Accent else Color.Transparent))
                    }
                }
            }
            HorizontalDivider(color = C.Surface2)
            when (tab) {
                0 -> ExerciseSummary(ex, history, d)
                1 -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (history.isEmpty()) item { EmptyState(Icons.Default.History, "No history yet", "Log this exercise in a workout to see it here.") }
                    items(history, key = { it.first.id }) { (w, wes) ->
                        Panel(onClick = { nav.push(Screen.WorkoutDetail(w.id)) }) {
                            Text(w.name, fontWeight = FontWeight.SemiBold)
                            Text(Fmt.dateFull(w.startMs), color = C.Text2, fontSize = 13.sp)
                            Spacer(Modifier.height(8.dp))
                            wes.forEach { we ->
                                var n = 0
                                we.sets.forEach { s ->
                                    if (s.type != SetType.WARMUP) n++
                                    Row(Modifier.padding(vertical = 2.dp)) {
                                        Text(if (s.type == SetType.NORMAL) "$n" else s.type.short, color = C.Text2, modifier = Modifier.width(28.dp))
                                        Text(describeSet(s, ex.type, st))
                                        if (ex.type == ExerciseType.WEIGHT_REPS && (s.reps ?: 0) > 0)
                                            Text("  ·  1RM ${Fmt.weight(oneRepMax(s.weightKg ?: 0.0, s.reps ?: 0), st.weightUnit)}", color = C.Text3)
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> ExerciseRecordsTab(ex, d)
                else -> ExerciseNotesTab(ex, d)
            }
        }
    }
    if (confirmDelete) ConfirmDialog("Delete exercise?", "It will be removed from the library. Past workouts keep their sets.", "Delete", true, { confirmDelete = false }) {
        Repository.deleteCustomExercise(id); nav.pop()
    }
}

@Composable
private fun ExerciseSummary(ex: Exercise, history: List<Pair<Workout, List<WorkoutExercise>>>, d: AppData) {
    val st = d.settings
    val metrics = metricsFor(ex.type)
    var metric by remember { mutableStateOf(metrics.first()) }
    var range by remember { mutableStateOf(Range.M3) }
    val since = range.days?.let { System.currentTimeMillis() - it * 86_400_000L } ?: 0L
    val points = history.filter { it.first.startMs >= since }.sortedBy { it.first.startMs }.mapNotNull { (w, wes) ->
        val sets = wes.flatMap { it.sets }.filter { it.completed && it.type != SetType.WARMUP }
        if (sets.isEmpty()) return@mapNotNull null
        val v = when (metric) {
            ExMetric.HEAVIEST -> sets.maxOf { it.weightKg ?: 0.0 }
            ExMetric.ONE_RM -> sets.maxOf { oneRepMax(it.weightKg ?: 0.0, it.reps ?: 0) }
            ExMetric.BEST_SET_VOL -> sets.maxOf { setVolumeKg(it, ex.type) }
            ExMetric.VOLUME -> sets.sumOf { setVolumeKg(it, ex.type) }
            ExMetric.TOTAL_REPS -> sets.sumOf { it.reps ?: 0 }.toDouble()
            ExMetric.MOST_REPS -> sets.maxOf { it.reps ?: 0 }.toDouble()
            ExMetric.BEST_TIME -> sets.maxOf { it.durationSec ?: 0 }.toDouble()
            ExMetric.TOTAL_TIME -> sets.sumOf { it.durationSec ?: 0 }.toDouble()
            ExMetric.BEST_DIST -> sets.maxOf { it.distanceKm ?: 0.0 }
            ExMetric.TOTAL_DIST -> sets.sumOf { it.distanceKm ?: 0.0 }
        }
        w.startMs to v
    }
    val fmt: (Double) -> String = { v ->
        when (metric) {
            ExMetric.HEAVIEST, ExMetric.ONE_RM, ExMetric.BEST_SET_VOL, ExMetric.VOLUME -> Fmt.weightU(v, st.weightUnit)
            ExMetric.TOTAL_REPS, ExMetric.MOST_REPS -> "${v.toInt()} reps"
            ExMetric.BEST_TIME, ExMetric.TOTAL_TIME -> Fmt.clock(v.toInt())
            ExMetric.BEST_DIST, ExMetric.TOTAL_DIST -> Fmt.dist(v, st.distanceUnit) + " " + st.distanceUnit.label
        }
    }
    val rec = remember(d.workouts, ex.id) { exerciseRecords(ex.id, d.workouts, ex.type) }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ExerciseAvatar(ex, 56.dp)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(ex.name, style = MaterialTheme.typography.titleMedium)
                Text("Equipment: ${ex.equipment.label}", color = C.Text2, fontSize = 13.sp)
                Text("Primary: ${ex.primary.label}", color = C.Text2, fontSize = 13.sp)
                if (ex.secondary.isNotEmpty()) Text("Secondary: ${ex.secondary.joinToString { it.label }}", color = C.Text2, fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(16.dp))
        Panel {
            Text("Muscles worked", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            BodyHeatmap(buildMap { ex.secondary.forEach { put(it, 0.45f) }; put(ex.primary, 1f) }, figureWidth = 130)
            MuscleLegend(listOf(ex.primary), ex.secondary)
        }
        Spacer(Modifier.height(18.dp))
        Segmented(Range.entries, range, { it.label }) { range = it }
        Spacer(Modifier.height(14.dp))
        if (points.isEmpty()) EmptyState(Icons.Default.ShowChart, "No data", "No sets logged in this period.")
        else LineChart(points, valueText = fmt, dateText = { Fmt.dateMed(it) })
        Spacer(Modifier.height(12.dp))
        Segmented(metrics, metric, { it.label }) { metric = it }
        SectionTitle("Personal Records")
        Panel {
            val rows = buildList {
                if (rec.heaviestKg > 0) add("Heaviest Weight" to Fmt.weightU(rec.heaviestKg, st.weightUnit))
                if (rec.best1rm > 0) add("Best 1RM (estimated)" to Fmt.weightU(rec.best1rm, st.weightUnit))
                if (rec.bestSetVolume > 0) add("Best Set Volume" to Fmt.weightU(rec.bestSetVolume, st.weightUnit))
                if (rec.mostReps > 0) add("Most Reps" to "${rec.mostReps}")
                if (rec.longestSec > 0) add("Longest Duration" to Fmt.clock(rec.longestSec))
                if (rec.longestKm > 0) add("Longest Distance" to Fmt.dist(rec.longestKm, st.distanceUnit) + " " + st.distanceUnit.label)
            }
            if (rows.isEmpty()) Text("No records yet", color = C.Text2)
            rows.forEach { (k, v) ->
                Row(Modifier.padding(vertical = 6.dp)) {
                    Icon(Icons.Default.EmojiEvents, null, tint = C.Gold, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp)); Text(k, Modifier.weight(1f)); Text(v, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun ExerciseRecordsTab(ex: Exercise, d: AppData) {
    val st = d.settings
    val rec = remember(d.workouts, ex.id) { exerciseRecords(ex.id, d.workouts, ex.type) }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
        if (ex.type.hasWeight && ex.type.hasReps) {
            Text("Set Records", style = MaterialTheme.typography.titleMedium)
            Text("Heaviest weight you've lifted for each rep count", color = C.Text2, fontSize = 13.sp)
            Spacer(Modifier.height(10.dp))
            Panel(padding = 0.dp) {
                Row(Modifier.padding(16.dp, 10.dp)) {
                    Text("REPS", Modifier.weight(1f), color = C.Text2, fontSize = 12.sp)
                    Text("BEST WEIGHT", Modifier.weight(1.4f), color = C.Text2, fontSize = 12.sp)
                    Text("EST. 1RM", Modifier.weight(1.2f), color = C.Text2, fontSize = 12.sp)
                }
                if (rec.bestByReps.isEmpty()) Text("No sets yet", color = C.Text2, modifier = Modifier.padding(16.dp))
                rec.bestByReps.toSortedMap().forEach { (r, w) ->
                    HorizontalDivider(color = C.Surface2)
                    Row(Modifier.padding(16.dp, 10.dp)) {
                        Text("$r", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        Text(Fmt.weightU(w, st.weightUnit), Modifier.weight(1.4f))
                        Text(Fmt.weightU(oneRepMax(w, r), st.weightUnit), Modifier.weight(1.2f), color = C.Text2)
                    }
                }
            }
            if (rec.best1rm > 0) {
                SectionTitle("Rep Max Estimates")
                Panel {
                    listOf(1, 2, 3, 4, 5, 6, 8, 10, 12, 15).forEach { r ->
                        val w = if (r == 1) rec.best1rm else rec.best1rm / (1 + r / 30.0)
                        Row(Modifier.padding(vertical = 4.dp)) {
                            Text("$r RM", Modifier.weight(1f), color = C.Text2); Text(Fmt.weightU(w, st.weightUnit), fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        } else {
            EmptyState(Icons.Default.EmojiEvents, "Records", "Rep-by-rep records are kept for weighted exercises. See Summary for this exercise's bests.")
        }
    }
}

@Composable
private fun ExerciseNotesTab(ex: Exercise, d: AppData) {
    var text by remember(ex.id) { mutableStateOf(d.exerciseNotes[ex.id] ?: "") }
    Column(Modifier.padding(16.dp)) {
        Text("Your notes", style = MaterialTheme.typography.titleMedium)
        Text("Setup, cues, seat settings — anything you want to remember for this exercise.", color = C.Text2, fontSize = 13.sp)
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(text, { text = it; Repository.setExerciseNotes(ex.id, it) }, minLines = 6, modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("e.g. Seat on 4, grip just outside shoulders") })
    }
}
