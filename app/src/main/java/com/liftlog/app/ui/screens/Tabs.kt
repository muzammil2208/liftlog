package com.liftlog.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liftlog.app.data.*
import com.liftlog.app.ui.LocalNav
import com.liftlog.app.ui.Screen
import com.liftlog.app.ui.retain
import com.liftlog.app.ui.components.*
import com.liftlog.app.ui.theme.C

@Composable
fun MainTabs() {
    val nav = LocalNav.current
    val d by Repository.state.collectAsState()
    var confirmDiscard by remember { mutableStateOf(false) }
    Scaffold(
        containerColor = C.Bg,
        bottomBar = {
            Column {
                d.active?.let { a -> ActiveWorkoutBanner(a, { nav.push(Screen.ActiveWorkout) }, { confirmDiscard = true }) }
                HorizontalDivider(color = C.Border)
                NavigationBar(containerColor = C.Bg) {
                    listOf(Triple("Home", Icons.Filled.Home, Icons.Filled.Home), Triple("Workout", Icons.Filled.FitnessCenter, Icons.Filled.FitnessCenter),
                        Triple("Profile", Icons.Filled.Person, Icons.Filled.Person)).forEachIndexed { i, (label, off, on) ->
                        NavigationBarItem(
                            selected = nav.tab == i, onClick = { nav.tab = i },
                            icon = { Icon(if (nav.tab == i) on else off, label) },
                            label = { Text(label, fontWeight = if (nav.tab == i) FontWeight.Bold else FontWeight.Medium) },
                            colors = NavigationBarItemDefaults.colors(selectedIconColor = C.Accent, selectedTextColor = C.Text, indicatorColor = C.Select,
                                unselectedIconColor = C.Text2, unselectedTextColor = C.Text2)
                        )
                    }
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad)) {
            androidx.compose.animation.Crossfade(nav.tab, animationSpec = androidx.compose.animation.core.tween(180), label = "tab") { t ->
                when (t) { 0 -> HomeTab(); 1 -> WorkoutTab(); else -> ProfileTab() }
            }
        }
    }
    if (confirmDiscard) ConfirmDialog("Discard workout?", "Everything you logged in this workout will be lost.", "Discard", true, { confirmDiscard = false }) {
        Repository.discardWorkout()
    }
}

@Composable
fun HomeTab() {
    val nav = LocalNav.current
    val d by Repository.state.collectAsState()
    val lk = d.lookup()
    val st = d.settings
    val start = rememberStarter()
    val weekStart = Cal.startOfWeek(System.currentTimeMillis(), st.firstDayOfWeek)
    val thisWeek = d.workouts.filter { it.startMs >= weekStart }
    val found = rememberFoundSessions(d)
    var metric by retain("homeMetric") { mutableStateOf(Metric.DURATION) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Home", style = MaterialTheme.typography.headlineMedium)
                    Text("Hi ${d.profile.name}, ready to train?", color = C.Text2)
                }
                CircleIconButton(Icons.Outlined.CalendarMonth, "Calendar") { nav.push(Screen.Calendar) }
                Spacer(Modifier.width(10.dp))
                CircleIconButton(Icons.Outlined.Settings, "Settings") { nav.push(Screen.Settings) }
            }
        }
        item { WeekStrip(d.workouts, st.firstDayOfWeek) }
        // Older sessions stay in the list; Home only asks about fresh ones.
        if (found.isNotEmpty() && found.first().endMs > System.currentTimeMillis() - 3 * 86_400_000L) item(key = "found") { FoundWorkoutCard(found) }
        item {
            Panel(padding = 18.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("This week", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    val streak = weekStreak(d.workouts, st.firstDayOfWeek)
                    Pill("🔥 $streak week${if (streak == 1) "" else "s"}")
                }
                Spacer(Modifier.height(14.dp))
                val goal = d.profile.weeklyGoal.coerceAtLeast(1)
                LinearProgressIndicator(progress = { (thisWeek.size.toFloat() / goal).coerceAtMost(1f) }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                    color = C.Accent, trackColor = C.Surface3, drawStopIndicator = {})
                Text("${thisWeek.size} of $goal workouts", color = C.Text2, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
                Spacer(Modifier.height(14.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile("Duration", Fmt.duration(thisWeek.sumOf { it.durationMs }))
                    StatTile("Volume", Fmt.bigWeight(thisWeek.sumOf { it.volumeKg(lk) }, st.weightUnit))
                    StatTile("Sets", thisWeek.sumOf { it.setCount() }.toString())
                }
            }
        }
        item {
            val next = Repository.upNextRoutine(d)
            if (d.active == null) Panel(padding = 18.dp) {
                if (next != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(52.dp).clip(CircleShape).background(C.AccentDim), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.FitnessCenter, null, tint = C.Accent, modifier = Modifier.size(26.dp))
                        }
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text("Up next", color = C.Text2, fontSize = 14.sp)
                            Text(next.name, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(next.exercises.joinToString(", ") { lk[it.exerciseId].name }, color = C.Text2, fontSize = 14.sp, maxLines = 2)
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PrimaryButton("Start ${next.name}", Modifier.weight(1f)) { start(next.id) }
                        SecondaryButton("Empty", Modifier.width(100.dp)) { start(null) }
                    }
                } else {
                    Text("Quick start", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    PrimaryButton("Start Empty Workout", Modifier.fillMaxWidth(), icon = Icons.Default.Add) { start(null) }
                }
            }
        }
        item {
            Panel {
                Text("Last 12 weeks", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                WeeklyMetricChart(d, 12, metric)
                Spacer(Modifier.height(10.dp))
                Segmented(listOf(Metric.DURATION, Metric.VOLUME, Metric.REPS, Metric.WORKOUTS), metric, { it.label }) { metric = it }
            }
        }
        item { SectionTitle("Recent workouts") { if (d.workouts.size > 5) TextButton({ nav.push(Screen.History) }) { Text("See all", color = C.Accent) } } }
        if (d.workouts.isEmpty()) item { EmptyState(Icons.Default.FitnessCenter, "No workouts yet", "Start a workout and it'll show up here.") }
        items(d.workouts.take(5), key = { it.id }) { w -> WorkoutCard(w, d) { nav.push(Screen.WorkoutDetail(w.id)) } }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
fun WeekStrip(workouts: List<Workout>, firstDay: Int) {
    val start = Cal.startOfWeek(System.currentTimeMillis(), firstDay)
    val today = Cal.startOfDay(System.currentTimeMillis())
    val days = workouts.map { Cal.startOfDay(it.startMs) }.toSet()
    val letters = Cal.dayOfWeekLetters(firstDay)
    Row(Modifier.fillMaxWidth()) {
        (0 until 7).forEach { i ->
            val day = Cal.addDays(start, i)
            val trained = day in days
            val isToday = day == today
            Column(
                Modifier.weight(1f).padding(horizontal = 3.dp).clip(RoundedCornerShape(50))
                    .background(if (isToday) C.Select else C.Surface)
                    .border(1.dp, if (isToday) C.Accent.copy(alpha = 0.5f) else C.Border, RoundedCornerShape(50))
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(letters[i], color = if (isToday) C.Accent else C.Text2, fontSize = 13.sp)
                Spacer(Modifier.height(2.dp))
                Text(java.util.Calendar.getInstance().apply { timeInMillis = day }.get(java.util.Calendar.DAY_OF_MONTH).toString(),
                    color = if (isToday) C.Accent else C.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Box(Modifier.size(30.dp).clip(CircleShape).background(if (trained) C.Accent.copy(alpha = 0.22f) else C.Surface2), contentAlignment = Alignment.Center) {
                    if (trained) Icon(Icons.Default.FitnessCenter, null, tint = C.Accent, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
fun WeeklyMetricChart(d: AppData, weeks: Int, metric: Metric) {
    val lk = d.lookup()
    val st = d.settings
    val buckets = remember(d.workouts, weeks, metric, st.firstDayOfWeek) { weeklyBuckets(d.workouts, weeks, metric, lk, st.firstDayOfWeek) }
    BarChart(
        values = buckets.map { it.value }, labels = buckets.map { Fmt.dateShort(it.startMs) },
        valueText = { metricText(it, metric, st) }, captionFor = { "Week of " + Fmt.dateShort(buckets[it].startMs) }
    )
}

fun metricText(v: Double, m: Metric, st: Settings) = when (m) {
    Metric.DURATION -> Fmt.duration((v * 60000).toLong())
    Metric.VOLUME -> Fmt.bigWeight(v, st.weightUnit)
    Metric.REPS -> "${v.toInt()} reps"
    Metric.SETS -> "${v.toInt()} sets"
    Metric.WORKOUTS -> "${v.toInt()} workouts"
}

@Composable
fun ProfileTab() {
    val nav = LocalNav.current
    val d by Repository.state.collectAsState()
    val st = d.settings
    var metric by retain("profileMetric") { mutableStateOf(Metric.DURATION) }
    var weeks by retain("profileWeeks") { mutableIntStateOf(13) }
    var rangeMenu by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(d.profile.name, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                CircleIconButton(Icons.Outlined.Edit, "Edit profile") { nav.push(Screen.EditProfile) }
                Spacer(Modifier.width(10.dp))
                CircleIconButton(Icons.Outlined.Settings, "Settings") { nav.push(Screen.Settings) }
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                Box(Modifier.size(76.dp).clip(CircleShape).background(C.AccentDim), contentAlignment = Alignment.Center) {
                    Text(d.profile.name.take(1).uppercase(), color = C.Accent, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(20.dp))
                StatCol("Workouts", d.workouts.size.toString(), Modifier.weight(1f))
                StatCol("Week streak", weekStreak(d.workouts, st.firstDayOfWeek).toString(), Modifier.weight(1f))
                StatCol("PRs", remember(d.workouts) { d.workouts.sumOf { d.prsOf(it).size } }.toString(), Modifier.weight(0.7f))
            }
            if (d.profile.bio.isNotBlank()) Text(d.profile.bio, modifier = Modifier.padding(top = 12.dp))
        }
        item {
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(metric.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Box {
                        TextButton({ rangeMenu = true }) {
                            Text(when (weeks) { 13 -> "Last 3 months"; 26 -> "Last 6 months"; else -> "Last year" }, color = C.Accent)
                            Icon(Icons.Default.ArrowDropDown, null, tint = C.Accent)
                        }
                        DropdownMenu(rangeMenu, { rangeMenu = false }, containerColor = C.Surface2) {
                            listOf(13 to "Last 3 months", 26 to "Last 6 months", 52 to "Last year").forEach { (w, l) -> MenuItem(l) { weeks = w; rangeMenu = false } }
                        }
                    }
                }
                WeeklyMetricChart(d, weeks, metric)
                Spacer(Modifier.height(10.dp))
                Segmented(listOf(Metric.DURATION, Metric.VOLUME, Metric.REPS), metric, { it.label }) { metric = it }
            }
        }
        item {
            Text("Dashboard", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp, bottom = 4.dp))
            val tiles = listOf(
                Triple("Statistics", Icons.Default.QueryStats, Screen.Statistics), Triple("Exercises", Icons.Default.FitnessCenter, Screen.ExerciseLibrary),
                Triple("Measures", Icons.Default.Straighten, Screen.Measurements), Triple("Calendar", Icons.Default.CalendarMonth, Screen.Calendar),
                Triple("History", Icons.Default.History, Screen.History), Triple("Tools", Icons.Default.Calculate, Screen.Tools),
            )
            tiles.chunked(2).forEach { row ->
                Row(Modifier.padding(vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { (label, icon, screen) -> DashTile(label, icon, Modifier.weight(1f)) { nav.push(screen) } }
                }
            }
        }
        item { SectionTitle("Workouts") }
        if (d.workouts.isEmpty()) item { EmptyState(Icons.Default.FitnessCenter, "No workouts yet", "Your logged workouts will appear here.") }
        items(d.workouts.take(10), key = { it.id }) { w -> WorkoutCard(w, d) { nav.push(Screen.WorkoutDetail(w.id)) } }
        if (d.workouts.size > 10) item { SecondaryButton("See all workouts", Modifier.fillMaxWidth()) { nav.push(Screen.History) } }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
private fun DashTile(label: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.clip(RoundedCornerShape(20.dp)).background(C.Surface).border(1.dp, C.Border, RoundedCornerShape(20.dp)).clickable(onClick = onClick).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = C.Text); Spacer(Modifier.width(10.dp)); Text(label, fontSize = 16.sp)
    }
}
