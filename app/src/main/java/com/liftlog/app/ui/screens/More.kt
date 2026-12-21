package com.liftlog.app.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liftlog.app.data.*
import com.liftlog.app.integrations.HealthInbox
import com.liftlog.app.integrations.HealthSync
import com.liftlog.app.integrations.HeartRateMonitor
import com.liftlog.app.ui.LocalNav
import com.liftlog.app.ui.Screen
import com.liftlog.app.ui.components.*
import com.liftlog.app.ui.theme.C
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val WIDGETS = listOf(
    Triple("Streak", "Weekly streak and this week's progress", com.liftlog.app.widget.StreakWidgetReceiver::class.java),
    Triple("Rest Timer", "Live rest countdown with -15 / +15 / skip", com.liftlog.app.widget.RestWidgetReceiver::class.java),
    Triple("Calendar & Stats", "This month's training days and totals", com.liftlog.app.widget.CalendarStatsWidgetReceiver::class.java),
    Triple("Weekly Stats", "This week's workouts, time, volume and sets", com.liftlog.app.widget.WeeklyStatsWidgetReceiver::class.java),
    Triple("Routine", "Start your next (or a chosen) routine", com.liftlog.app.widget.DayRoutineWidgetReceiver::class.java),
    Triple("Routines", "All your routines with start buttons", com.liftlog.app.widget.LastRoutinesWidgetReceiver::class.java),
    Triple("Recent Workouts", "Your latest workouts", com.liftlog.app.widget.LastWorkoutsWidgetReceiver::class.java),
    Triple("Calendar", "Month view of the days you trained", com.liftlog.app.widget.CalendarWidgetReceiver::class.java),
    Triple("Quick Start", "Start or resume a workout in one tap", com.liftlog.app.widget.QuickAccessWidgetReceiver::class.java),
    Triple("Progress Chart", "Weekly volume, time or reps", com.liftlog.app.widget.ChartWidgetReceiver::class.java),
)

/* ------------------------------ Calendar ------------------------------ */

@Composable
fun CalendarScreen() {
    val nav = LocalNav.current
    val d by Repository.state.collectAsState()
    val st = d.settings
    val lk = d.lookup()
    var offset by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf<Long?>(null) }
    val month = Cal.addMonths(Cal.startOfMonth(System.currentTimeMillis()), -offset)
    val ws = inRange(d.workouts, month, Cal.addMonths(month, 1))
    val dayWorkouts = selected?.let { s -> d.workouts.filter { Cal.startOfDay(it.startMs) == s } } ?: emptyList()
    Scaffold(containerColor = C.Bg, topBar = { TopBar("Calendar", onBack = { nav.pop() }) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Row {
                    StatCol("Week streak", "🔥 " + weekStreak(d.workouts, st.firstDayOfWeek), Modifier.weight(1f))
                    StatCol("Day streak", dayStreak(d.workouts).toString(), Modifier.weight(1f))
                    StatCol("This month", ws.size.toString(), Modifier.weight(1f))
                }
            }
            item {
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton({ offset++; selected = null }) { Icon(Icons.Default.ChevronLeft, "Previous month") }
                        Text(Fmt.month(month), Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
                        IconButton({ if (offset > 0) { offset--; selected = null } }, enabled = offset > 0) { Icon(Icons.Default.ChevronRight, "Next month") }
                    }
                    MonthGrid(month, d.workouts.map { Cal.startOfDay(it.startMs) }.toSet(), st.firstDayOfWeek, selected) { selected = it }
                    Text("${ws.size} workouts · ${Fmt.duration(ws.sumOf { it.durationMs })} · ${Fmt.bigWeight(ws.sumOf { it.volumeKg(lk) }, st.weightUnit)}",
                        color = C.Text2, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                }
            }
            if (selected != null) {
                item { Text(Fmt.dateFull(selected!!), style = MaterialTheme.typography.titleMedium) }
                if (dayWorkouts.isEmpty()) item { Text("Rest day", color = C.Text2) }
                items(dayWorkouts, key = { it.id }) { w -> WorkoutCard(w, d) { nav.push(Screen.WorkoutDetail(w.id)) } }
            }
        }
    }
}

/* ---------------------------- Measurements ---------------------------- */

@Composable
fun MeasurementsScreen() {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val d by Repository.state.collectAsState()
    val st = d.settings
    var logging by remember { mutableStateOf(false) }
    var field by remember { mutableStateOf(MeasureField.BODY_WEIGHT) }
    val scope = rememberCoroutineScope()
    fun shown(f: MeasureField, v: Double) = if (f == MeasureField.BODY_WEIGHT || f == MeasureField.LEAN_MASS) Fmt.weightU(v, st.weightUnit) else "${Fmt.num(v, 1)} ${f.unit}"
    val points = d.measurements.mapNotNull { m -> m.values[field]?.let { m.dateMs to it } }.sortedBy { it.first }
    Scaffold(containerColor = C.Bg, topBar = {
        TopBar("Measurements", onBack = { nav.pop() }) {
            if (st.healthConnectSync) IconButton({
                scope.launch {
                    val n = withContext(Dispatchers.IO) { runCatching { HealthSync.importBody(ctx) }.getOrElse { -1 } }
                    Toast.makeText(ctx, if (n >= 0) "Imported $n entries from Health Connect" else "Health Connect import failed", Toast.LENGTH_SHORT).show()
                }
            }) { Icon(Icons.Default.Sync, "Import from Health Connect") }
        }
    }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { PrimaryButton("Log measurements", Modifier.fillMaxWidth(), icon = Icons.Default.Add) { logging = true } }
            item {
                Panel {
                    Text(field.label, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    if (points.isEmpty()) Text("No ${field.label.lowercase()} entries yet", color = C.Text2)
                    else LineChart(points, valueText = { shown(field, it) }, dateText = { Fmt.dateMed(it) })
                }
            }
            item {
                val latest = MeasureField.entries.associateWith { f -> d.measurements.firstOrNull { f in it.values }?.values?.get(f) }
                Panel(padding = 0.dp) {
                    MeasureField.entries.forEach { f ->
                        Row(Modifier.fillMaxWidth().clickable { field = f }.background(if (f == field) C.AccentDim else androidx.compose.ui.graphics.Color.Transparent)
                            .padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Text(f.label, Modifier.weight(1f))
                            Text(latest[f]?.let { shown(f, it) } ?: "–", color = C.Text2)
                        }
                    }
                }
            }
            if (d.measurements.isNotEmpty()) item { SectionTitle("History") }
            items(d.measurements, key = { it.id }) { m ->
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(Fmt.dateMed(m.dateMs), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        IconButton({ Repository.deleteMeasurement(m.id) }) { Icon(Icons.Default.Delete, "Delete", tint = C.Text2) }
                    }
                    m.values.forEach { (f, v) -> Text("${f.label}: ${shown(f, v)}", color = C.Text2, fontSize = 14.sp) }
                }
            }
        }
    }
    if (logging) LogMeasurementDialog(st, { logging = false }) { m ->
        Repository.saveMeasurement(m)
        if (st.healthConnectSync) scope.launch(Dispatchers.IO) { runCatching { HealthSync.writeMeasurement(ctx, m) } }
    }
}

@Composable
private fun LogMeasurementDialog(st: Settings, onDismiss: () -> Unit, onSave: (Measurement) -> Unit) {
    val values = remember { mutableStateMapOf<MeasureField, String>() }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = C.Surface, title = { Text("Log measurements") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Today, ${Fmt.dateMed(System.currentTimeMillis())}. Fill in any you measured.", color = C.Text2, fontSize = 13.sp)
                MeasureField.entries.forEach { f ->
                    val unit = if (f == MeasureField.BODY_WEIGHT || f == MeasureField.LEAN_MASS) st.weightUnit.label else f.unit
                    OutlinedTextField(values[f] ?: "", { values[f] = it }, label = { Text("${f.label} ($unit)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                }
            }
        },
        confirmButton = {
            TextButton({
                val parsed = values.mapNotNull { (f, s) ->
                    s.replace(',', '.').toDoubleOrNull()?.let { v -> f to if (f == MeasureField.BODY_WEIGHT || f == MeasureField.LEAN_MASS) Units.fromDisplay(v, st.weightUnit) else v }
                }.toMap()
                if (parsed.isNotEmpty()) onSave(Measurement(dateMs = System.currentTimeMillis(), values = parsed))
                onDismiss()
            }) { Text("Save", color = C.Accent) }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel", color = C.Text2) } }
    )
}

/* -------------------------------- Tools ------------------------------- */

@Composable
fun ToolsScreen() {
    val nav = LocalNav.current
    val d by Repository.state.collectAsState()
    val st = d.settings
    val u = st.weightUnit
    var plateText by remember { mutableStateOf("100") }
    var wuText by remember { mutableStateOf("100") }
    var rmW by remember { mutableStateOf("100") }
    var rmR by remember { mutableStateOf("5") }
    Scaffold(containerColor = C.Bg, topBar = { TopBar("Tools", onBack = { nav.pop() }) }) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Panel {
                Text("Plate calculator", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(plateText, { plateText = it }, label = { Text("Total (${u.label})") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                plateText.toDoubleOrNull()?.let { v ->
                    val (plates, left) = platesPerSide(Units.fromDisplay(v, u), st.barWeightKg, st.availablePlatesKg)
                    PlateVisual(plates)
                    Text("Per side: " + if (plates.isEmpty()) "just the bar" else plates.joinToString(" + ") { Fmt.weight(it, u) }, color = C.Text2)
                    if (left > 0.01) Text("${Fmt.weightU(left, u)} per side can't be loaded", color = C.Warmup, fontSize = 13.sp)
                }
            }
            Panel {
                Text("Warm-up calculator", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(wuText, { wuText = it }, label = { Text("Working weight (${u.label})") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                wuText.toDoubleOrNull()?.let { v ->
                    warmupSets(Units.fromDisplay(v, u), st).forEachIndexed { i, s ->
                        Text("Set ${i + 1}: ${Fmt.weightU(s.weightKg ?: 0.0, u)} × ${s.reps}", modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
            Panel {
                Text("One-rep max calculator", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(rmW, { rmW = it }, label = { Text("Weight") }, singleLine = true, modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(rmR, { rmR = it }, label = { Text("Reps") }, singleLine = true, modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                }
                val w = rmW.toDoubleOrNull(); val r = rmR.toIntOrNull()
                if (w != null && r != null && r > 0) {
                    val orm = oneRepMax(w, r)
                    Text("Estimated 1RM: ${Fmt.num(orm, 1)} ${u.label}", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                    listOf(100, 95, 90, 85, 80, 75, 70, 65, 60).forEach { p ->
                        Row(Modifier.padding(top = 3.dp)) { Text("$p%", Modifier.width(60.dp), color = C.Text2); Text("${Fmt.num(orm * p / 100, 1)} ${u.label}") }
                    }
                }
            }
        }
    }
}

/* ----------------------------- Edit profile ---------------------------- */

@Composable
fun EditProfileScreen() {
    val nav = LocalNav.current
    val p = remember { Repository.data.profile }
    var name by remember { mutableStateOf(p.name) }
    var bio by remember { mutableStateOf(p.bio) }
    var goal by remember { mutableIntStateOf(p.weeklyGoal) }
    Scaffold(containerColor = C.Bg, topBar = {
        TopBar("Edit Profile", onBack = { nav.pop() }) {
            TextButton({ Repository.updateProfile { it.copy(name = name.ifBlank { "Athlete" }, bio = bio, weeklyGoal = goal) }; nav.pop() }) { Text("Save", color = C.Accent) }
        }
    }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(bio, { bio = it }, label = { Text("Bio") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            Text("Weekly workout goal", color = C.Text2)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { (1..7).forEach { n -> Chip("$n", n == goal) { goal = n } } }
        }
    }
}

/* ------------------------------- Settings ------------------------------ */

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen() {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val d by Repository.state.collectAsState()
    val st = d.settings
    val scope = rememberCoroutineScope()
    var restDialog by remember { mutableStateOf(false) }
    var confirmWipe by remember { mutableStateOf(false) }
    var warmupDialog by remember { mutableStateOf(false) }
    var barDialog by remember { mutableStateOf(false) }
    var hrDialog by remember { mutableStateOf(false) }
    var hcStatus by remember { mutableStateOf(HealthSync.status(ctx)) }
    fun set(f: (Settings) -> Settings) = Repository.updateSettings(f)
    fun toast(s: String) = Toast.makeText(ctx, s, Toast.LENGTH_LONG).show()

    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        runCatching { ctx.contentResolver.openOutputStream(uri)!!.use { it.write(CsvIO.export(Repository.data).toByteArray()) } }
            .onSuccess { toast("Exported ${Repository.data.workouts.size} workouts") }.onFailure { toast("Export failed: ${it.message}") }
    }
    val exportJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        runCatching { ctx.contentResolver.openOutputStream(uri)!!.use { it.write(Repository.exportJson().toByteArray()) } }
            .onSuccess { toast("Backup saved") }.onFailure { toast("Backup failed: ${it.message}") }
    }
    val importJson = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        runCatching { Repository.importJson(ctx.contentResolver.openInputStream(uri)!!.bufferedReader().readText()) }
            .onSuccess { toast("Backup restored") }.onFailure { toast("That file isn't a LiftLog backup") }
    }
    val importCsv = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        runCatching {
            val res = CsvIO.import(ctx.contentResolver.openInputStream(uri)!!.bufferedReader().readText(), Repository.data)
            val before = Repository.data.workouts.size
            Repository.mergeImported(res.workouts, res.newExercises)
            Repository.data.workouts.size - before to res.newExercises.size
        }.onSuccess { (n, ex) -> toast("Imported $n workouts" + if (ex > 0) " and $ex new exercises" else "") }
            .onFailure { toast("Import failed: ${it.message}") }
    }
    val hcPermissions = rememberLauncherForActivityResult(HealthSync.permissionContract()) { granted ->
        if (granted.containsAll(HealthSync.permissions)) { set { it.copy(healthConnectSync = true) }; toast("Health Connect connected") }
        else if (granted.isNotEmpty()) { set { it.copy(healthConnectSync = true) }; toast("Connected with some permissions") }
        else toast("Health Connect permissions not granted")
        scope.launch(Dispatchers.IO) { HealthInbox.refresh(ctx.applicationContext) }
    }
    val btPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res.values.all { it }) hrDialog = true else toast("Bluetooth permission is needed to find heart-rate sensors")
    }

    Scaffold(containerColor = C.Bg, topBar = { TopBar("Settings", onBack = { nav.pop() }) }) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState())) {
            Group("Account")
            SettingRow("Profile", "Name, bio and weekly goal", icon = Icons.Default.Person, onClick = { nav.push(Screen.EditProfile) })

            Group("Units")
            SettingRow("Weight", icon = Icons.Default.FitnessCenter, trailing = { Segmented(WeightUnit.entries, st.weightUnit, { it.label }) { u -> set { it.copy(weightUnit = u) } } })
            SettingRow("Distance", icon = Icons.Default.Straighten, trailing = { Segmented(DistanceUnit.entries, st.distanceUnit, { it.label }) { u -> set { it.copy(distanceUnit = u) } } })

            Group("Workouts")
            SettingRow("Default rest timer", value = Fmt.rest(st.defaultRestSec), icon = Icons.Default.Timer, onClick = { restDialog = true })
            SettingRow("First day of the week", icon = Icons.Default.CalendarMonth, trailing = {
                Segmented(listOf(java.util.Calendar.SATURDAY, java.util.Calendar.SUNDAY, java.util.Calendar.MONDAY), st.firstDayOfWeek,
                    { when (it) { java.util.Calendar.SATURDAY -> "Sat"; java.util.Calendar.SUNDAY -> "Sun"; else -> "Mon" } }) { v -> set { it.copy(firstDayOfWeek = v) } }
            })
            SettingRow("Previous workout values", "Where the PREVIOUS column comes from", icon = Icons.Default.History, trailing = {
                Segmented(PreviousMode.entries, st.previousMode, { if (it == PreviousMode.ANY) "Any" else "Routine" }) { v -> set { it.copy(previousMode = v) } }
            })
            Toggle("Keep awake during workout", "Screen won't sleep while you log", st.keepAwake) { v -> set { it.copy(keepAwake = v) } }
            Toggle("RPE tracking", "Log rated perceived exertion for each set", st.rpeTracking) { v -> set { it.copy(rpeTracking = v) } }
            Toggle("Inline timer", "Stopwatch for duration exercises", st.inlineTimer) { v -> set { it.copy(inlineTimer = v) } }
            Toggle("Live personal record notification", "Celebrate PRs the moment you tick a set", st.livePrNotification) { v -> set { it.copy(livePrNotification = v) } }
            Toggle("Smart superset scrolling", "Jump to the next exercise in a superset after each set", st.smartSupersetScroll) { v -> set { it.copy(smartSupersetScroll = v) } }
            Toggle("Rest timer sound", null, st.restSound) { v -> set { it.copy(restSound = v) } }
            Toggle("Rest timer vibration", null, st.restVibrate) { v -> set { it.copy(restVibrate = v) } }

            Group("Calculators")
            Toggle("Plate calculator", "Show the plate calculator on barbell exercises", st.plateCalculator) { v -> set { it.copy(plateCalculator = v) } }
            SettingRow("Bar weight & plates", "${Fmt.weightU(st.barWeightKg, st.weightUnit)} bar · ${st.availablePlatesKg.size} plate sizes", icon = Icons.Default.Calculate, onClick = { barDialog = true })
            SettingRow("Warm-up sets", st.warmupPercents.zip(st.warmupReps).joinToString(" · ") { (p, r) -> "$p%×$r" }, icon = Icons.Default.Whatshot, onClick = { warmupDialog = true })

            Group("Integrations")
            val hcText = when {
                hcStatus != HealthSync.AVAILABLE -> "Health Connect isn't installed or needs an update"
                st.healthConnectSync -> "Connected · shares your workouts and finds ones from other apps"
                else -> "Sync workouts and body measurements"
            }
            SettingRow("Health Connect", hcText, icon = Icons.Default.MonitorHeart, onClick = {
                hcStatus = HealthSync.status(ctx)
                if (hcStatus != HealthSync.AVAILABLE) HealthSync.openInstall(ctx)
                else if (!st.healthConnectSync) hcPermissions.launch(HealthSync.permissions)
            }, trailing = if (st.healthConnectSync) ({ Switch(true, { set { it.copy(healthConnectSync = false) } }, colors = SwitchDefaults.colors(checkedTrackColor = C.Accent)) }) else null)
            if (st.healthConnectSync) {
                val found = rememberFoundSessions(d)
                SettingRow("Workouts from other apps", if (found.isEmpty()) "Google Fit, your watch and other apps" else "${found.size} found · import or skip",
                    icon = Icons.Default.DirectionsWalk, onClick = { nav.push(Screen.HealthImport) })
                SettingRow("Sync all workouts now", "Write every logged workout to Health Connect", icon = Icons.Default.CloudUpload, onClick = {
                    scope.launch {
                        val n = withContext(Dispatchers.IO) { runCatching { HealthSync.writeAll(ctx, Repository.data) }.getOrElse { -1 } }
                        toast(if (n >= 0) "Synced $n workouts" else "Sync failed. Check Health Connect permissions.")
                    }
                })
                SettingRow("Import body measurements", "Weight and body fat from Health Connect", icon = Icons.Default.CloudDownload, onClick = {
                    scope.launch {
                        val n = withContext(Dispatchers.IO) { runCatching { HealthSync.importBody(ctx) }.getOrElse { -1 } }
                        toast(if (n >= 0) "Imported $n entries" else "Import failed. Check Health Connect permissions.")
                    }
                })
                SettingRow("Manage permissions", null, icon = Icons.Default.Security, onClick = { hcPermissions.launch(HealthSync.permissions) })
            }
            val hr by HeartRateMonitor.state.collectAsState()
            SettingRow("Heart rate sensor",
                st.hrDeviceName?.let { n -> "$n · " + when { hr.bpm != null -> "${hr.bpm} bpm"; hr.connected -> "Connected"; else -> "Not connected" } } ?: "Pair a Bluetooth chest strap or watch broadcasting heart rate",
                icon = Icons.Default.Favorite, onClick = { btPermissions.launch(HeartRateMonitor.requiredPermissions()) },
                trailing = st.hrDeviceName?.let { { TextButton({ HeartRateMonitor.forget(ctx) }) { Text("Forget", color = C.Red) } } })

            Group("Home screen widgets")
            WIDGETS.forEach { (name, desc, cls) ->
                SettingRow(name, desc, icon = Icons.Default.Widgets, onClick = {
                    val mgr = android.appwidget.AppWidgetManager.getInstance(ctx)
                    if (mgr.isRequestPinAppWidgetSupported) mgr.requestPinAppWidget(android.content.ComponentName(ctx, cls), null, null)
                    else toast("Long-press your home screen, tap Widgets, then find LiftLog")
                }, trailing = { Icon(Icons.Default.Add, "Add widget", tint = C.Accent) })
            }

            Group("Data")
            SettingRow("Import workouts (CSV)", "From another tracker's CSV export (e.g. Hevy, Strong)", icon = Icons.Default.FileUpload, onClick = { importCsv.launch(arrayOf("text/*", "application/octet-stream", "*/*")) })
            SettingRow("Export workouts (CSV)", icon = Icons.Default.FileDownload, onClick = { exportCsv.launch("liftlog-workouts.csv") })
            SettingRow("Back up all data", "Routines, workouts, measurements and settings", icon = Icons.Default.Backup, onClick = { exportJson.launch("liftlog-backup.json") })
            SettingRow("Restore from backup", icon = Icons.Default.Restore, onClick = { importJson.launch(arrayOf("application/json", "*/*")) })
            SettingRow("Delete all data", icon = Icons.Default.DeleteForever, onClick = { confirmWipe = true })

            Group("About")
            SettingRow("LiftLog", "Version 1.0 · all features unlocked · data stays on this phone", icon = Icons.Default.Info)
            Spacer(Modifier.height(40.dp))
        }
    }
    if (restDialog) RestPickerDialog(st.defaultRestSec, { restDialog = false }) { v -> set { it.copy(defaultRestSec = v) } }
    if (confirmWipe) ConfirmDialog("Delete all data?", "Every workout, routine and measurement will be erased from this phone. Back up first if you might want it.", "Delete everything", true, { confirmWipe = false }) {
        Repository.deleteAll()
    }
    if (warmupDialog) {
        TextInputDialog("Warm-up sets", st.warmupPercents.zip(st.warmupReps).joinToString(", ") { (p, r) -> "${p}x$r" }, "e.g. 40x10, 60x5, 80x3", onDismiss = { warmupDialog = false }) { s ->
            val pairs = s.split(',').mapNotNull { part -> part.trim().split('x', 'X', '×').takeIf { it.size == 2 }?.let { (p, r) -> p.trim().toIntOrNull()?.let { pi -> r.trim().toIntOrNull()?.let { ri -> pi to ri } } } }
            if (pairs.isNotEmpty()) set { it.copy(warmupPercents = pairs.map { p -> p.first }, warmupReps = pairs.map { p -> p.second }) }
        }
    }
    if (barDialog) BarPlatesDialog(st, { barDialog = false }) { bar, plates -> set { it.copy(barWeightKg = bar, availablePlatesKg = plates) } }
    if (hrDialog) HeartRateDialog { hrDialog = false }
}

@Composable
private fun Group(title: String) {
    Text(title, color = C.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 16.dp, top = 22.dp, bottom = 4.dp))
}

@Composable
private fun Toggle(title: String, sub: String?, value: Boolean, onChange: (Boolean) -> Unit) {
    SettingRow(title, sub, onClick = { onChange(!value) }, trailing = { Switch(value, onChange, colors = SwitchDefaults.colors(checkedTrackColor = C.Accent)) })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BarPlatesDialog(st: Settings, onDismiss: () -> Unit, onSave: (Double, List<Double>) -> Unit) {
    val u = st.weightUnit
    var bar by remember { mutableStateOf(Fmt.weight(st.barWeightKg, u)) }
    val all = if (u == WeightUnit.KG) listOf(50.0, 25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 2.0, 1.25, 1.0, 0.5)
    else listOf(55.0, 45.0, 35.0, 25.0, 10.0, 5.0, 2.5, 1.25).map { Units.fromDisplay(it, u) }
    val chosen = remember { mutableStateListOf<Double>().apply { addAll(st.availablePlatesKg) } }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = C.Surface, title = { Text("Bar & plates") },
        text = {
            Column {
                OutlinedTextField(bar, { bar = it }, label = { Text("Bar weight (${u.label})") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                Text("Plates you have", color = C.Text2, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    all.forEach { p ->
                        val on = chosen.any { kotlin.math.abs(it - p) < 0.01 }
                        Chip(Fmt.weight(p, u), on) { if (on) chosen.removeAll { kotlin.math.abs(it - p) < 0.01 } else chosen.add(p) }
                    }
                }
            }
        },
        confirmButton = { TextButton({ bar.toDoubleOrNull()?.let { onSave(Units.fromDisplay(it, u), chosen.sortedDescending()) }; onDismiss() }) { Text("Save", color = C.Accent) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel", color = C.Text2) } }
    )
}

@Composable
private fun HeartRateDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val hr by HeartRateMonitor.state.collectAsState()
    DisposableEffect(Unit) { HeartRateMonitor.startScan(ctx); onDispose { HeartRateMonitor.stopScan() } }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = C.Surface, title = { Text("Heart rate sensors") },
        text = {
            Column {
                Text("Wear your strap or put your watch in heart-rate broadcast mode.", color = C.Text2, fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                if (hr.scanning) LinearProgressIndicator(Modifier.fillMaxWidth(), color = C.Accent, trackColor = C.Surface3)
                if (hr.found.isEmpty()) Text("Searching…", color = C.Text2, modifier = Modifier.padding(top = 10.dp))
                hr.found.forEach { dev ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { HeartRateMonitor.pair(ctx, dev.address, dev.name); onDismiss() }.padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Favorite, null, tint = C.Red); Spacer(Modifier.width(10.dp))
                        Column { Text(dev.name); Text(dev.address, color = C.Text3, fontSize = 12.sp) }
                    }
                }
                hr.error?.let { Text(it, color = C.Warmup, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Close", color = C.Text2) } }
    )
}
