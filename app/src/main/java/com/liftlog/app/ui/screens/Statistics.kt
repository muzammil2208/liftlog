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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liftlog.app.data.*
import com.liftlog.app.ui.LocalNav
import com.liftlog.app.ui.Screen
import com.liftlog.app.ui.components.*
import com.liftlog.app.ui.theme.C
import kotlin.math.roundToInt

private fun normalize(m: Map<Muscle, Double>): Map<Muscle, Float> {
    val max = m.values.maxOrNull() ?: return emptyMap()
    return m.mapValues { (it.value / max).toFloat() }
}

@Composable
fun StatisticsScreen() {
    val nav = LocalNav.current
    val d by Repository.state.collectAsState()
    val lk = d.lookup()
    val st = d.settings
    val since = Cal.addDays(Cal.startOfDay(System.currentTimeMillis()), -6)
    val last7 = d.workouts.filter { it.startMs >= since }
    Scaffold(containerColor = C.Bg, topBar = { TopBar("Statistics", onBack = { nav.pop() }) }) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text("Last 7 days body graph", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            val days = last7.map { Cal.startOfDay(it.startMs) }.toSet()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                (0..6).forEach { i ->
                    val day = Cal.addDays(since, i)
                    val c = java.util.Calendar.getInstance().apply { timeInMillis = day }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(listOf("S", "M", "T", "W", "T", "F", "S")[c.get(java.util.Calendar.DAY_OF_WEEK) - 1], color = C.Text2, fontSize = 12.sp)
                        Box(Modifier.padding(top = 4.dp).size(32.dp).clip(CircleShape).background(if (day in days) C.Accent else C.Surface2), contentAlignment = Alignment.Center) {
                            Text(c.get(java.util.Calendar.DAY_OF_MONTH).toString(), fontSize = 13.sp, color = if (day in days) Color.White else C.Text)
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Panel { BodyHeatmap(normalize(muscleSets(last7, lk))) }
            Row(Modifier.padding(top = 10.dp)) {
                StatCol("Workouts", last7.size.toString(), Modifier.weight(1f))
                StatCol("Duration", Fmt.duration(last7.sumOf { it.durationMs }), Modifier.weight(1f))
                StatCol("Volume", Fmt.bigWeight(last7.sumOf { it.volumeKg(lk) }, st.weightUnit), Modifier.weight(1.2f))
            }
            SectionTitle("Advanced statistics")
            Panel(padding = 0.dp) {
                StatLink("Set count per muscle group", "Number of sets logged for each muscle group.") { nav.push(Screen.MuscleSets) }
                HorizontalDivider(color = C.Surface2)
                StatLink("Muscle distribution (Chart)", "Compare your current and previous muscle distributions.") { nav.push(Screen.MuscleDistribution) }
                HorizontalDivider(color = C.Surface2)
                StatLink("Muscle distribution (Body)", "Weekly heat map of muscles worked.") { nav.push(Screen.MuscleBody) }
                HorizontalDivider(color = C.Surface2)
                StatLink("Main exercises", "List of exercises you do most often.") { nav.push(Screen.MainExercises) }
                HorizontalDivider(color = C.Surface2)
                StatLink("Monthly report", "Recap of your monthly workouts and statistics.") { nav.push(Screen.MonthlyReport) }
            }
            Spacer(Modifier.height(30.dp))
        }
    }
}

@Composable
private fun StatLink(title: String, sub: String, onClick: () -> Unit) {
    SettingRow(title, sub, onClick = onClick, trailing = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = C.Text2) })
}

private fun rangeStart(r: Range) = r.days?.let { System.currentTimeMillis() - it * 86_400_000L } ?: 0L

@Composable
fun MuscleSetsScreen() {
    val nav = LocalNav.current
    val d by Repository.state.collectAsState()
    val lk = d.lookup()
    var range by remember { mutableStateOf(Range.M1) }
    var grouped by remember { mutableStateOf(true) }
    val ws = d.workouts.filter { it.startMs >= rangeStart(range) }
    val rows: List<Pair<String, Double>> = if (grouped) groupSets(ws, lk).map { it.key.label to it.value }
    else muscleSets(ws, lk).filterKeys { it != Muscle.OTHER && it != Muscle.CARDIO }.map { it.key.label to it.value }
    val sorted = rows.sortedByDescending { it.second }
    val max = sorted.maxOfOrNull { it.second }?.takeIf { it > 0 } ?: 1.0
    Scaffold(containerColor = C.Bg, topBar = { TopBar("Set count per muscle group", onBack = { nav.pop() }) }) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Segmented(Range.entries, range, { it.label }) { range = it }
            Spacer(Modifier.height(10.dp))
            Segmented(listOf(true, false), grouped, { if (it) "Muscle groups" else "Individual muscles" }) { grouped = it }
            Spacer(Modifier.height(16.dp))
            Text("Primary muscle = 1 set, secondary = ½ set. Warm-ups not counted.", color = C.Text2, fontSize = 12.sp)
            Spacer(Modifier.height(10.dp))
            sorted.forEach { (label, v) ->
                Column(Modifier.padding(vertical = 6.dp)) {
                    Row { Text(label, Modifier.weight(1f)); Text(Fmt.num(v, 1) + " sets", fontWeight = FontWeight.SemiBold) }
                    Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(C.Surface2)) {
                        Box(Modifier.fillMaxWidth((v / max).toFloat()).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(C.Accent))
                    }
                }
            }
            if (ws.isEmpty()) EmptyState(Icons.Default.BarChart, "No workouts", "No workouts in this period.")
        }
    }
}

@Composable
fun MuscleDistributionScreen() {
    val nav = LocalNav.current
    val d by Repository.state.collectAsState()
    val lk = d.lookup()
    var range by remember { mutableStateOf(Range.M1) }
    val days = (range.days ?: 365).toLong()
    val now = System.currentTimeMillis()
    val cur = d.workouts.filter { it.startMs >= now - days * 86_400_000L }
    val prev = d.workouts.filter { it.startMs in (now - 2 * days * 86_400_000L) until (now - days * 86_400_000L) }
    val groups = MuscleGroup.entries
    val c = groupSets(cur, lk); val p = groupSets(prev, lk)
    Scaffold(containerColor = C.Bg, topBar = { TopBar("Muscle distribution", onBack = { nav.pop() }) }) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Segmented(Range.entries.filter { it != Range.ALL }, range, { it.label }) { range = it }
            Spacer(Modifier.height(10.dp))
            RadarChart(groups.map { it.label }, groups.map { c.getValue(it) }, groups.map { p.getValue(it) })
            Row(horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(C.Accent)); Text(" Current period   ", fontSize = 13.sp)
                Box(Modifier.size(10.dp).clip(CircleShape).background(C.Text3)); Text(" Previous period", fontSize = 13.sp)
            }
            Spacer(Modifier.height(16.dp))
            Panel {
                Row { Text("Group", Modifier.weight(1f), color = C.Text2, fontSize = 12.sp); Text("Current", Modifier.width(70.dp), color = C.Text2, fontSize = 12.sp); Text("Previous", Modifier.width(70.dp), color = C.Text2, fontSize = 12.sp) }
                groups.forEach { g ->
                    val cv = c.getValue(g); val pv = p.getValue(g)
                    Row(Modifier.padding(vertical = 6.dp)) {
                        Text(g.label, Modifier.weight(1f))
                        Text(Fmt.num(cv, 1), Modifier.width(70.dp), fontWeight = FontWeight.SemiBold,
                            color = if (cv > pv) C.Green else if (cv < pv) C.Red else C.Text)
                        Text(Fmt.num(pv, 1), Modifier.width(70.dp), color = C.Text2)
                    }
                }
            }
        }
    }
}

@Composable
fun MuscleBodyScreen() {
    val nav = LocalNav.current
    val d by Repository.state.collectAsState()
    val lk = d.lookup()
    val st = d.settings
    var weekOffset by remember { mutableIntStateOf(0) }
    val start = Cal.addWeeks(Cal.startOfWeek(System.currentTimeMillis(), st.firstDayOfWeek), -weekOffset)
    val ws = inRange(d.workouts, start, Cal.addWeeks(start, 1))
    val ms = muscleSets(ws, lk)
    Scaffold(containerColor = C.Bg, topBar = { TopBar("Muscle distribution (Body)", onBack = { nav.pop() }) }) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton({ weekOffset++ }) { Icon(Icons.Default.ChevronLeft, "Previous week") }
                Text("${Fmt.dateShort(start)} – ${Fmt.dateShort(Cal.addDays(start, 6))}", Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center, fontWeight = FontWeight.SemiBold)
                IconButton({ if (weekOffset > 0) weekOffset-- }, enabled = weekOffset > 0) { Icon(Icons.Default.ChevronRight, "Next week") }
            }
            Text("${ws.size} workout${if (ws.size == 1) "" else "s"}", color = C.Text2, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            BodyHeatmap(normalize(ms))
            Spacer(Modifier.height(16.dp))
            ms.entries.sortedByDescending { it.value }.forEach { (m, v) ->
                Row(Modifier.padding(vertical = 4.dp)) { Box(Modifier.padding(top = 5.dp).size(10.dp).clip(CircleShape).background(muscleColor(m))); Spacer(Modifier.width(8.dp)); Text(m.label, Modifier.weight(1f)); Text(Fmt.num(v, 1) + " sets", color = C.Text2) }
            }
        }
    }
}

@Composable
fun MainExercisesScreen() {
    val nav = LocalNav.current
    val d by Repository.state.collectAsState()
    val lk = d.lookup()
    var range by remember { mutableStateOf(Range.M3) }
    val ws = d.workouts.filter { it.startMs >= rangeStart(range) }
    val counts = ws.flatMap { w -> w.exercises.map { it.exerciseId }.distinct() }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
    Scaffold(containerColor = C.Bg, topBar = { TopBar("Main exercises", onBack = { nav.pop() }) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp)) {
            item { Segmented(Range.entries, range, { it.label }) { range = it }; Spacer(Modifier.height(12.dp)) }
            if (counts.isEmpty()) item { EmptyState(Icons.Default.FitnessCenter, "No exercises", "Nothing logged in this period.") }
            items(counts, key = { it.key }) { (id, n) ->
                val ex = lk[id]
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(C.Surface).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    ExerciseAvatar(ex, 40.dp); Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) { Text(ex.name, fontWeight = FontWeight.Medium); Text(ex.primary.label, color = C.Text2, fontSize = 13.sp) }
                    Text("$n×", fontWeight = FontWeight.Bold, color = C.Accent)
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
fun MonthlyReportScreen() {
    val nav = LocalNav.current
    val d by Repository.state.collectAsState()
    val lk = d.lookup()
    val st = d.settings
    var offset by remember { mutableIntStateOf(0) }
    val month = Cal.addMonths(Cal.startOfMonth(System.currentTimeMillis()), -offset)
    val next = Cal.addMonths(month, 1)
    val prevM = Cal.addMonths(month, -1)
    val ws = inRange(d.workouts, month, next)
    val pws = inRange(d.workouts, prevM, month)
    val prs = remember(ws, d.workouts) { ws.sumOf { workoutPrs(it, d.workouts, lk).size } }
    fun delta(a: Double, b: Double): String? = if (b <= 0) null else ((a - b) / b * 100).roundToInt().let { if (it >= 0) "+$it%" else "$it%" }
    Scaffold(containerColor = C.Bg, topBar = { TopBar("Monthly report", onBack = { nav.pop() }) }) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton({ offset++ }) { Icon(Icons.Default.ChevronLeft, "Previous month") }
                Text(Fmt.month(month), Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.titleLarge)
                IconButton({ if (offset > 0) offset-- }, enabled = offset > 0) { Icon(Icons.Default.ChevronRight, "Next month") }
            }
            Spacer(Modifier.height(10.dp))
            val stats = listOf(
                Triple("Workouts", ws.size.toString(), delta(ws.size.toDouble(), pws.size.toDouble())),
                Triple("Duration", Fmt.duration(ws.sumOf { it.durationMs }), delta(ws.sumOf { it.durationMs }.toDouble(), pws.sumOf { it.durationMs }.toDouble())),
                Triple("Volume", Fmt.bigWeight(ws.sumOf { it.volumeKg(lk) }, st.weightUnit), delta(ws.sumOf { it.volumeKg(lk) }, pws.sumOf { it.volumeKg(lk) })),
                Triple("Sets", ws.sumOf { it.setCount() }.toString(), delta(ws.sumOf { it.setCount() }.toDouble(), pws.sumOf { it.setCount() }.toDouble())),
                Triple("Reps", ws.sumOf { it.totalReps() }.toString(), delta(ws.sumOf { it.totalReps() }.toDouble(), pws.sumOf { it.totalReps() }.toDouble())),
                Triple("Records", prs.toString(), null),
            )
            stats.chunked(2).forEach { row ->
                Row(Modifier.padding(vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { (k, v, dl) ->
                        Panel(Modifier.weight(1f)) {
                            Text(k, color = C.Text2, fontSize = 13.sp)
                            Text(v, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            if (dl != null) Text("$dl vs last month", color = if (dl.startsWith("+")) C.Green else C.Red, fontSize = 12.sp)
                        }
                    }
                }
            }
            SectionTitle("Days trained")
            MonthGrid(month, ws.map { Cal.startOfDay(it.startMs) }.toSet(), st.firstDayOfWeek) {}
            SectionTitle("Top exercises")
            val top = ws.flatMap { w -> w.exercises.map { it.exerciseId } }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(5)
            if (top.isEmpty()) Text("No exercises logged", color = C.Text2)
            top.forEach { (id, n) -> Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) { ExerciseAvatar(lk[id], 32.dp); Spacer(Modifier.width(10.dp)); Text(lk[id].name, Modifier.weight(1f)); Text("$n×", color = C.Text2) } }
            SectionTitle("Muscle groups")
            val gs = groupSets(ws, lk); val gmax = gs.values.maxOrNull()?.takeIf { it > 0 } ?: 1.0
            gs.entries.sortedByDescending { it.value }.forEach { (g, v) ->
                Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(g.label, Modifier.width(90.dp))
                    Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(C.Surface2)) {
                        Box(Modifier.fillMaxWidth((v / gmax).toFloat()).fillMaxHeight().background(C.Accent))
                    }
                    Text(" ${Fmt.num(v, 1)}", Modifier.width(50.dp), color = C.Text2)
                }
            }
            Spacer(Modifier.height(30.dp))
        }
    }
}

/** Month calendar grid; highlighted days are in [marked]. */
@Composable
fun MonthGrid(month: Long, marked: Set<Long>, firstDay: Int, selected: Long? = null, onDay: (Long) -> Unit) {
    val letters = Cal.dayOfWeekLetters(firstDay)
    val gridStart = Cal.startOfWeek(month, firstDay)
    val next = Cal.addMonths(month, 1)
    val today = Cal.startOfDay(System.currentTimeMillis())
    Column {
        Row { letters.forEach { Text(it, Modifier.weight(1f), color = C.Text2, fontSize = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center) } }
        var day = gridStart
        while (day < next) {
            Row(Modifier.padding(vertical = 3.dp)) {
                repeat(7) {
                    val dd = day
                    val inMonth = dd in month until next
                    val mark = dd in marked
                    Box(Modifier.weight(1f).aspectRatio(1f).padding(2.dp), contentAlignment = Alignment.Center) {
                        if (inMonth) Box(
                            Modifier.fillMaxSize().clip(CircleShape)
                                .background(if (mark) C.Accent else if (dd == selected) C.Surface3 else Color.Transparent)
                                .then(if (dd == today && !mark) Modifier.background(C.Surface2, CircleShape) else Modifier)
                                .clickable { onDay(dd) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(java.util.Calendar.getInstance().apply { timeInMillis = dd }.get(java.util.Calendar.DAY_OF_MONTH).toString(),
                                color = if (mark) Color.White else C.Text, fontSize = 14.sp, fontWeight = if (mark) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                    day = Cal.addDays(day, 1)
                }
            }
        }
    }
}
