package com.liftlog.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.CreateNewFolder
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

/** Starts a routine, or asks what to do if a workout is already running. */
@Composable
fun rememberStarter(): (routineId: String?) -> Unit {
    val nav = LocalNav.current
    var pending by remember { mutableStateOf<String?>(null) }
    var ask by remember { mutableStateOf(false) }
    val start: (String?) -> Unit = { id ->
        if (id == null) Repository.startEmptyWorkout() else Repository.startRoutine(id)
        nav.push(Screen.ActiveWorkout)
    }
    if (ask) AlertDialog(
        onDismissRequest = { ask = false }, containerColor = C.Surface,
        title = { Text("Workout in progress") },
        text = { Text("You already have a workout running. Resume it, or discard it and start a new one?", color = C.Text2) },
        confirmButton = { TextButton({ ask = false; nav.push(Screen.ActiveWorkout) }) { Text("Resume", color = C.Accent) } },
        dismissButton = { TextButton({ ask = false; Repository.discardWorkout(); start(pending) }) { Text("Discard & start new", color = C.Red) } }
    )
    return { id -> if (Repository.data.active != null) { pending = id; ask = true } else start(id) }
}

@Composable
fun WorkoutTab() {
    val nav = LocalNav.current
    val d by Repository.state.collectAsState()
    val start = rememberStarter()
    var newFolder by remember { mutableStateOf(false) }
    var renameFolder by remember { mutableStateOf<RoutineFolder?>(null) }
    var deleteFolder by remember { mutableStateOf<RoutineFolder?>(null) }
    var myCollapsed by remember { mutableStateOf(false) }
    val lk = d.lookup()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Workout", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(bottom = 8.dp))
            PrimaryButton(if (d.active != null) "Resume workout" else "Start empty workout", Modifier.fillMaxWidth().height(56.dp),
                icon = if (d.active != null) Icons.Default.PlayArrow else Icons.Default.Add) {
                if (d.active != null) nav.push(Screen.ActiveWorkout) else start(null)
            }
        }
        item {
            SectionTitle("Routines") { CircleIconButton(Icons.Outlined.CreateNewFolder, "New folder") { newFolder = true } }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton("New routine", Modifier.weight(1f)) { nav.push(Screen.RoutineEditor(null)) }
                SecondaryButton("Coach", Modifier.weight(1f), icon = Icons.Default.AutoAwesome) { nav.push(Screen.Coach) }
            }
        }
        d.program?.let { p ->
            item {
                val next = Repository.upNextRoutine(d.copy(routines = d.routines.filter { it.id in p.routineIds }))
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AutoAwesome, null, tint = C.Accent); Spacer(Modifier.width(8.dp))
                        Text("Your program", color = C.Accent, fontWeight = FontWeight.SemiBold)
                    }
                    Text(p.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp))
                    Text("${p.daysPerWeek} days/week · ${p.level.label} · ${p.equipment.label}", color = C.Text2, fontSize = 13.sp)
                    if (next != null) {
                        Spacer(Modifier.height(10.dp))
                        Text("Up next: ${next.name}", fontWeight = FontWeight.Medium)
                        Spacer(Modifier.height(8.dp))
                        PrimaryButton("Start ${next.name}", Modifier.fillMaxWidth()) { start(next.id) }
                    }
                }
            }
        }
        d.folders.forEach { f ->
            val rs = d.routines.filter { it.folderId == f.id }
            item(key = "f_" + f.id) {
                FolderHeader(f.name, rs.size, f.collapsed, { Repository.toggleFolder(f.id) }, { renameFolder = f }, { deleteFolder = f })
            }
            if (!f.collapsed) items(rs, key = { it.id }) { r -> RoutineCard(r, d, lk, start) }
        }
        val mine = d.routines.filter { r -> r.folderId == null || d.folders.none { it.id == r.folderId } }
        item(key = "mine") { FolderHeader("My Routines", mine.size, myCollapsed, { myCollapsed = !myCollapsed }, null, null) }
        if (!myCollapsed) {
            if (mine.isEmpty()) item { Text("Create a routine to save workouts you do often.", color = C.Text2, modifier = Modifier.padding(8.dp)) }
            items(mine, key = { it.id }) { r -> RoutineCard(r, d, lk, start) }
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
    if (newFolder) TextInputDialog("New folder", placeholder = "Folder name", confirm = "Create", onDismiss = { newFolder = false }) { Repository.addFolder(it) }
    renameFolder?.let { f -> TextInputDialog("Rename folder", f.name, onDismiss = { renameFolder = null }) { Repository.renameFolder(f.id, it) } }
    deleteFolder?.let { f ->
        AlertDialog(
            onDismissRequest = { deleteFolder = null }, containerColor = C.Surface, title = { Text("Delete \"${f.name}\"?") },
            text = { Text("Keep the routines (they move to My Routines) or delete them too?", color = C.Text2) },
            confirmButton = { TextButton({ Repository.deleteFolder(f.id, true); deleteFolder = null }) { Text("Delete all", color = C.Red) } },
            dismissButton = { TextButton({ Repository.deleteFolder(f.id, false); deleteFolder = null }) { Text("Keep routines", color = C.Accent) } }
        )
    }
}

@Composable
private fun FolderHeader(name: String, count: Int, collapsed: Boolean, onToggle: () -> Unit, onRename: (() -> Unit)?, onDelete: (() -> Unit)?) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = onToggle).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (collapsed) Icons.Default.ArrowRight else Icons.Default.ArrowDropDown, null, tint = C.Text2)
        Text("$name ($count)", color = C.Text2, fontSize = 16.sp, modifier = Modifier.weight(1f))
        if (onRename != null) Box {
            IconButton({ menu = true }) { Icon(Icons.Default.MoreHoriz, "Folder options", tint = C.Text2) }
            DropdownMenu(menu, { menu = false }, containerColor = C.Surface2) {
                MenuItem("Rename folder", Icons.Default.Edit) { menu = false; onRename() }
                MenuItem("Delete folder", Icons.Default.Delete, C.Red) { menu = false; onDelete?.invoke() }
            }
        }
    }
}

@Composable
private fun RoutineCard(r: Routine, d: AppData, lk: Lookup, start: (String?) -> Unit) {
    val nav = LocalNav.current
    var menu by remember { mutableStateOf(false) }
    var moveMenu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    Panel(padding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(52.dp).clip(CircleShape).background(C.AccentDim), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.FitnessCenter, null, tint = C.Accent, modifier = Modifier.size(26.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f).clickable { nav.push(Screen.RoutineEditor(r.id)) }) {
                Text(r.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${r.exercises.size} exercises · ${r.exercises.sumOf { it.sets.size }} sets", color = C.Text2, fontSize = 14.sp)
            }
            Box {
                CircleIconButton(Icons.Default.MoreVert, "Routine options") { menu = true }
                DropdownMenu(menu, { menu = false }, containerColor = C.Surface2) {
                    MenuItem("Edit routine", Icons.Default.Edit) { menu = false; nav.push(Screen.RoutineEditor(r.id)) }
                    MenuItem("Duplicate", Icons.Default.ContentCopy) { menu = false; Repository.duplicateRoutine(r.id) }
                    MenuItem("Move to folder", Icons.AutoMirrored.Filled.DriveFileMove) { menu = false; moveMenu = true }
                    MenuItem("Move up", Icons.Default.ArrowUpward) { menu = false; Repository.reorderRoutine(r.id, -1) }
                    MenuItem("Move down", Icons.Default.ArrowDownward) { menu = false; Repository.reorderRoutine(r.id, 1) }
                    MenuItem("Delete routine", Icons.Default.Delete, C.Red) { menu = false; confirmDelete = true }
                }
                DropdownMenu(moveMenu, { moveMenu = false }, containerColor = C.Surface2) {
                    MenuItem("My Routines") { moveMenu = false; Repository.moveRoutine(r.id, null) }
                    d.folders.forEach { f -> MenuItem(f.name) { moveMenu = false; Repository.moveRoutine(r.id, f.id) } }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(r.exercises.joinToString(", ") { lk[it.exerciseId].name }.ifEmpty { "No exercises" },
            color = C.Text2, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (r.autoProgression) Pill("Auto-progression", modifier = Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(14.dp))
        PrimaryButton("Start routine", Modifier.fillMaxWidth()) { start(r.id) }
    }
    if (confirmDelete) ConfirmDialog("Delete routine?", "\"${r.name}\" will be deleted. Workouts you logged with it are kept.", "Delete", true, { confirmDelete = false }) {
        Repository.deleteRoutine(r.id)
    }
}

@Composable
fun RoutineEditorScreen(s: Screen.RoutineEditor) {
    val nav = LocalNav.current
    val d by Repository.state.collectAsState()
    val existing = retain("existing") { s.routineId?.let { id -> Repository.data.routines.firstOrNull { it.id == id } } }
    var r by retain("r") {
        mutableStateOf(existing ?: Routine(name = "", folderId = s.folderId, exercises = s.presetExercises.map { Repository.newExerciseEntry(it) }))
    }
    var plateFor by remember { mutableStateOf<Double?>(null) }
    var showPlates by remember { mutableStateOf(false) }
    var folderMenu by remember { mutableStateOf(false) }
    val lk = d.lookup()
    val st = d.settings
    fun edit(f: (List<WorkoutExercise>) -> List<WorkoutExercise>) { r = r.copy(exercises = f(r.exercises)) }
    Scaffold(containerColor = C.Bg, topBar = {
        TopBar(if (existing == null) "Create Routine" else "Edit Routine", onBack = { nav.pop() }) {
            TextButton(enabled = r.name.isNotBlank(), onClick = { Repository.saveRoutine(r.copy(name = r.name.trim())); nav.pop() }) {
                Text("Save", color = if (r.name.isNotBlank()) C.Accent else C.Text3, fontWeight = FontWeight.SemiBold)
            }
        }
    }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp)) {
            item {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    OutlinedTextField(r.name, { r = r.copy(name = it) }, label = { Text("Routine title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(r.notes, { r = r.copy(notes = it) }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Auto-progression")
                            Text("Adds weight next time when you hit the top of every set's rep range", color = C.Text2, fontSize = 13.sp)
                        }
                        Switch(r.autoProgression, { r = r.copy(autoProgression = it) }, colors = SwitchDefaults.colors(checkedTrackColor = C.Accent))
                    }
                    Box {
                        SettingRow("Folder", value = d.folders.firstOrNull { it.id == r.folderId }?.name ?: "My Routines", onClick = { folderMenu = true })
                        DropdownMenu(folderMenu, { folderMenu = false }, containerColor = C.Surface2) {
                            MenuItem("My Routines") { folderMenu = false; r = r.copy(folderId = null) }
                            d.folders.forEach { f -> MenuItem(f.name) { folderMenu = false; r = r.copy(folderId = f.id) } }
                        }
                    }
                }
                HorizontalDivider(color = C.Surface2)
            }
            if (r.exercises.isEmpty()) item { EmptyState(Icons.Default.FitnessCenter, "No exercises yet", "Add exercises to build your routine.") }
            items(r.exercises, key = { it.id }) { we ->
                val ex = lk[we.exerciseId]
                val prev = remember(we.exerciseId) { previousSets(we.exerciseId, d.workouts, r.id, st.previousMode) }
                ExerciseCard(
                    we, ex, EditorMode.TEMPLATE, st, prev,
                    isFirst = r.exercises.first().id == we.id, isLast = r.exercises.last().id == we.id,
                    cb = ExerciseCallbacks(
                        onSet = { sid, f -> edit { ExOps.updateSet(it, we.id, sid, f) } },
                        onAddSet = { edit { ExOps.addSet(it, we.id) } },
                        onRemoveSet = { sid -> edit { ExOps.removeSet(it, we.id, sid) } },
                        onNotes = { n -> edit { l -> ExOps.mapEx(l, we.id) { it.copy(notes = n) } } },
                        onRest = { sec -> edit { l -> ExOps.mapEx(l, we.id) { it.copy(restSec = sec) } } },
                        onRepRange = { mn, mx -> edit { l -> ExOps.mapEx(l, we.id) { it.copy(repMin = mn, repMax = mx) } } },
                        onMenu = { m ->
                            when (m) {
                                ExMenu.OPEN -> nav.push(Screen.ExerciseDetail(we.exerciseId))
                                ExMenu.MOVE_UP -> edit { ExOps.move(it, we.id, -1) }
                                ExMenu.MOVE_DOWN -> edit { ExOps.move(it, we.id, 1) }
                                ExMenu.REPLACE -> nav.push(Screen.ExercisePicker("Replace Exercise", false) { ids -> ids.firstOrNull()?.let { id -> edit { ExOps.replace(it, we.id, id) } } })
                                ExMenu.SUPERSET_NEXT -> edit { ExOps.supersetNext(it, we.id) }
                                ExMenu.REMOVE_SUPERSET -> edit { ExOps.removeSuperset(it, we.id) }
                                ExMenu.WARMUP -> edit { ExOps.addWarmups(it, we.id, st, prev) }
                                ExMenu.PLATES -> { plateFor = we.sets.mapNotNull { it.weightKg }.maxOrNull(); showPlates = true }
                                ExMenu.REMOVE -> edit { ExOps.remove(it, we.id) }
                            }
                        }
                    )
                )
            }
            item {
                PrimaryButton("Add Exercise", Modifier.fillMaxWidth().padding(16.dp), icon = Icons.Default.Add) {
                    nav.push(Screen.ExercisePicker { ids -> edit { it + ids.map { id -> Repository.newExerciseEntry(id) } } })
                }
            }
        }
    }
    if (showPlates) PlateCalculatorDialog(plateFor, st) { showPlates = false }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CoachScreen() {
    val nav = LocalNav.current
    val d by Repository.state.collectAsState()
    var goal by remember { mutableStateOf(Goal.HYPERTROPHY) }
    var level by remember { mutableStateOf(Level.INTERMEDIATE) }
    var days by remember { mutableIntStateOf(4) }
    var eq by remember { mutableStateOf(EquipmentAccess.FULL_GYM) }
    var confirmRemove by remember { mutableStateOf(false) }
    val lk = d.lookup()
    val preview = remember(goal, level, days, eq) { ProgramGenerator.generate(goal, level, days, eq) }
    Scaffold(containerColor = C.Bg, topBar = { TopBar("Coach", onBack = { nav.pop() }) }) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text("Get a program built for you", style = MaterialTheme.typography.titleLarge)
            Text("Pick your goal, level, schedule and equipment. Each routine has rep ranges and auto-progression, so the weights climb as you get stronger.",
                color = C.Text2, modifier = Modifier.padding(top = 4.dp))
            d.program?.let { p ->
                Spacer(Modifier.height(14.dp))
                Panel {
                    Text("Current program", color = C.Accent, fontWeight = FontWeight.SemiBold)
                    Text(p.name, style = MaterialTheme.typography.titleMedium)
                    Text("Since ${Fmt.dateMed(p.createdMs)}", color = C.Text2, fontSize = 13.sp)
                    TextButton({ confirmRemove = true }) { Text("Remove program", color = C.Red) }
                }
            }
            SectionTitle("Goal")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Goal.entries.forEach { Chip(it.label, it == goal) { goal = it } } }
            SectionTitle("Experience")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Level.entries.forEach { Chip(it.label, it == level) { level = it } } }
            SectionTitle("Days per week")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { (2..6).forEach { n -> Chip("$n", n == days) { days = n } } }
            SectionTitle("Equipment")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { EquipmentAccess.entries.forEach { Chip(it.label, it == eq) { eq = it } } }
            SectionTitle("Preview · ${preview.first.name}")
            preview.third.forEach { r ->
                Panel(Modifier.padding(bottom = 10.dp)) {
                    Text(r.name, fontWeight = FontWeight.SemiBold)
                    r.exercises.forEach { we ->
                        Text("${we.sets.size} × ${we.repMin}-${we.repMax}  ${lk[we.exerciseId].name}", color = C.Text2, fontSize = 14.sp, modifier = Modifier.padding(top = 3.dp))
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            PrimaryButton(if (d.program != null) "Replace my program" else "Start this program", Modifier.fillMaxWidth(), icon = Icons.Default.AutoAwesome) {
                val (p, f, rs) = preview
                Repository.installProgram(p, f, rs)
                nav.pop()
            }
            Spacer(Modifier.height(30.dp))
        }
    }
    if (confirmRemove) ConfirmDialog("Remove program?", "Its folder and routines will be deleted. Logged workouts are kept.", "Remove", true, { confirmRemove = false }) {
        Repository.removeProgram()
    }
}
