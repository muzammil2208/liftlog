package com.liftlog.app.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.SystemClock
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.*
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.*
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.liftlog.app.MainActivity
import com.liftlog.app.R
import com.liftlog.app.data.*
import java.util.Calendar

/* ------------------------------ shared ------------------------------ */

private val Bg = Color(0xFF17171A)
private val Bg2 = Color(0xFF232327)
private val Accent = Color(0xFFFF6A1F)
private val White = Color(0xFFF4F4F5)
private val Grey = Color(0xFF9C9CA3)

private fun txt(c: Color = White, size: TextUnit = 13.sp, bold: Boolean = false, align: TextAlign = TextAlign.Start) =
    TextStyle(color = ColorProvider(c), fontSize = size, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, textAlign = align)

val KEY_ROUTINE = stringPreferencesKey("routine_id")
val KEY_METRIC = stringPreferencesKey("metric")

fun appIntent(ctx: Context, action: String, extra: String? = null): Intent =
    Intent(ctx, MainActivity::class.java).setAction(action)
        .setData(Uri.parse("liftlog://w/$action/${extra ?: ""}"))
        .putExtra(MainActivity.EXTRA_ID, extra)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

private fun open(ctx: Context, action: String = MainActivity.ACTION_OPEN, extra: String? = null): Action = actionStartActivity(appIntent(ctx, action, extra))

@Composable
private fun WidgetBox(onClick: Action? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        GlanceModifier.fillMaxSize().cornerRadius(20.dp).background(Bg).padding(12.dp)
            .let { if (onClick != null) it.clickable(onClick) else it },
        content = content
    )
}

@Composable
private fun Header(title: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(ImageProvider(R.drawable.ic_stat_lift), null, GlanceModifier.size(14.dp), colorFilter = ColorFilter.tint(ColorProvider(Accent)))
        Spacer(GlanceModifier.width(5.dp))
        Text(title, style = txt(Grey, 12.sp))
    }
}

@Composable
private fun Btn(text: String, action: Action, modifier: GlanceModifier = GlanceModifier, filled: Boolean = true) {
    Box(
        modifier.cornerRadius(10.dp).background(if (filled) Accent else Bg2).padding(horizontal = 10.dp, vertical = 7.dp).clickable(action),
        contentAlignment = Alignment.Center
    ) { Text(text, style = txt(White, 13.sp, true, TextAlign.Center), maxLines = 1) }
}

@Composable
private fun chrono(baseWallMs: Long, countDown: Boolean, sizeSp: Float): RemoteViews {
    val ctx = LocalContext.current
    return RemoteViews(ctx.packageName, R.layout.widget_chronometer).apply {
        val base = SystemClock.elapsedRealtime() + (baseWallMs - System.currentTimeMillis())
        setChronometer(R.id.chrono, base, null, true)
        setChronometerCountDown(R.id.chrono, countDown)
        setTextViewTextSize(R.id.chrono, android.util.TypedValue.COMPLEX_UNIT_SP, sizeSp)
    }
}

/** Base class: every widget re-renders from the live repository state. */
abstract class LiftWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        Repository.init(context)
        provideContent {
            val d by Repository.state.collectAsState()
            Content(context, d)
        }
    }

    @Composable abstract fun Content(ctx: Context, d: AppData)
}

/* --------------------------- 1. Streak ---------------------------- */

class StreakWidget : LiftWidget() {
    @Composable override fun Content(ctx: Context, d: AppData) {
        val st = d.settings
        val streak = weekStreak(d.workouts, st.firstDayOfWeek)
        val thisWeek = d.workouts.count { it.startMs >= Cal.startOfWeek(System.currentTimeMillis(), st.firstDayOfWeek) }
        val small = LocalSize.current.height < 110.dp
        WidgetBox(open(ctx, MainActivity.ACTION_OPEN, "calendar")) {
            if (!small) Header("Streak")
            Spacer(GlanceModifier.defaultWeight())
            Text("🔥 $streak week${if (streak == 1) "" else "s"}", style = txt(White, if (small) 18.sp else 22.sp, true), maxLines = 1)
            Text("$thisWeek/${d.profile.weeklyGoal} this week", style = txt(Grey, 11.sp), maxLines = 1)
            Spacer(GlanceModifier.defaultWeight())
        }
    }
}

/* ------------------------- 2. Rest timer -------------------------- */

class RestWidget : LiftWidget() {
    @Composable override fun Content(ctx: Context, d: AppData) {
        val a = d.active
        val rest = a?.restEndMs?.takeIf { it > System.currentTimeMillis() }
        WidgetBox(open(ctx, if (a != null) MainActivity.ACTION_OPEN_WORKOUT else MainActivity.ACTION_OPEN)) {
            Header(if (rest != null) "Rest timer" else if (a != null) a.workout.name else "Rest timer")
            Spacer(GlanceModifier.defaultWeight())
            when {
                rest != null -> {
                    AndroidRemoteViews(chrono(rest, true, 30f), GlanceModifier.height(42.dp))
                    Spacer(GlanceModifier.height(6.dp))
                    Row(GlanceModifier.fillMaxWidth()) {
                        Btn("-15", actionRunCallback<RestAction>(actionParametersOf(RestAction.DELTA to -15)), GlanceModifier.defaultWeight(), false)
                        Spacer(GlanceModifier.width(6.dp))
                        Btn("+15", actionRunCallback<RestAction>(actionParametersOf(RestAction.DELTA to 15)), GlanceModifier.defaultWeight(), false)
                        Spacer(GlanceModifier.width(6.dp))
                        Btn("Skip", actionRunCallback<RestAction>(actionParametersOf(RestAction.DELTA to 0)), GlanceModifier.defaultWeight())
                    }
                }
                a != null -> {
                    Text("Workout time", style = txt(Grey, 12.sp))
                    AndroidRemoteViews(chrono(a.workout.startMs, false, 26f), GlanceModifier.height(38.dp))
                }
                else -> {
                    Text("No workout running", style = txt(White, 15.sp, true))
                    Spacer(GlanceModifier.height(6.dp))
                    Btn("Start workout", open(ctx, MainActivity.ACTION_START_EMPTY), GlanceModifier.fillMaxWidth())
                }
            }
        }
    }
}

class RestAction : ActionCallback {
    companion object { val DELTA = ActionParameters.Key<Int>("delta") }
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        Repository.init(context)
        val dlt = parameters[DELTA] ?: 0
        if (dlt == 0) Repository.skipRest() else Repository.adjustRest(dlt)
    }
}

/* ------------------------ 3. Calendar + stats --------------------- */

@Composable
private fun MiniMonth(d: AppData, modifier: GlanceModifier = GlanceModifier, cell: Int = 18) {
    val st = d.settings
    val month = Cal.startOfMonth(System.currentTimeMillis())
    val next = Cal.addMonths(month, 1)
    val days = d.workouts.map { Cal.startOfDay(it.startMs) }.toSet()
    val today = Cal.startOfDay(System.currentTimeMillis())
    Column(modifier) {
        Text(Fmt.month(month), style = txt(White, 12.sp, true))
        Row { Cal.dayOfWeekLetters(st.firstDayOfWeek).forEach { Text(it, GlanceModifier.width(cell.dp), style = txt(Grey, 9.sp, align = TextAlign.Center)) } }
        var day = Cal.startOfWeek(month, st.firstDayOfWeek)
        while (day < next) {
            Row {
                repeat(7) {
                    val dd = day
                    val inMonth = dd in month until next
                    val mark = dd in days
                    Box(
                        GlanceModifier.size(cell.dp).padding(1.dp).cornerRadius((cell / 2).dp)
                            .background(if (mark && inMonth) Accent else if (dd == today) Bg2 else Bg),
                        contentAlignment = Alignment.Center
                    ) {
                        if (inMonth) Text(Calendar.getInstance().apply { timeInMillis = dd }.get(Calendar.DAY_OF_MONTH).toString(),
                            style = txt(if (mark) White else Grey, 9.sp, mark, TextAlign.Center))
                    }
                    day = Cal.addDays(day, 1)
                }
            }
        }
    }
}

class CalendarStatsWidget : LiftWidget() {
    @Composable override fun Content(ctx: Context, d: AppData) {
        val lk = d.lookup()
        val ws = inRange(d.workouts, Cal.startOfMonth(System.currentTimeMillis()))
        WidgetBox(open(ctx, MainActivity.ACTION_OPEN, "calendar")) {
            Row(GlanceModifier.fillMaxSize()) {
                MiniMonth(d, cell = 17)
                Spacer(GlanceModifier.width(12.dp))
                Column(GlanceModifier.defaultWeight()) {
                    Header("This month")
                    Spacer(GlanceModifier.height(6.dp))
                    Row(GlanceModifier.fillMaxWidth()) {
                        Stat("Workouts", ws.size.toString(), GlanceModifier.defaultWeight())
                        Stat("Duration", Fmt.duration(ws.sumOf { it.durationMs }), GlanceModifier.defaultWeight())
                    }
                    Spacer(GlanceModifier.height(4.dp))
                    Row(GlanceModifier.fillMaxWidth()) {
                        Stat("Volume", Fmt.bigWeight(ws.sumOf { it.volumeKg(lk) }, d.settings.weightUnit), GlanceModifier.defaultWeight())
                        Stat("Streak", "🔥 ${weekStreak(d.workouts, d.settings.firstDayOfWeek)} wk", GlanceModifier.defaultWeight())
                    }
                }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: GlanceModifier = GlanceModifier) {
    Column(modifier.padding(bottom = 2.dp)) {
        Text(label, style = txt(Grey, 10.sp), maxLines = 1)
        Text(value, style = txt(White, 14.sp, true), maxLines = 1)
    }
}

/* ------------------------- 4. Weekly stats ------------------------- */

class WeeklyStatsWidget : LiftWidget() {
    @Composable override fun Content(ctx: Context, d: AppData) {
        val lk = d.lookup()
        val st = d.settings
        val start = Cal.startOfWeek(System.currentTimeMillis(), st.firstDayOfWeek)
        val ws = inRange(d.workouts, start)
        val trained = ws.map { Cal.startOfDay(it.startMs) }.toSet()
        WidgetBox(open(ctx, MainActivity.ACTION_OPEN, "stats")) {
            val wide = LocalSize.current.width >= 240.dp
            Header("This week")
            Spacer(GlanceModifier.height(4.dp))
            Row(GlanceModifier.fillMaxWidth()) {
                Cal.dayOfWeekLetters(st.firstDayOfWeek).forEachIndexed { i, l ->
                    val on = Cal.addDays(start, i) in trained
                    Box(GlanceModifier.defaultWeight().height(20.dp).padding(1.dp).cornerRadius(10.dp).background(if (on) Accent else Bg2), contentAlignment = Alignment.Center) {
                        Text(l, style = txt(if (on) White else Grey, 9.sp, on, TextAlign.Center))
                    }
                }
            }
            Spacer(GlanceModifier.defaultWeight())
            val stats = listOf("Workouts" to "${ws.size}/${d.profile.weeklyGoal}", "Time" to Fmt.duration(ws.sumOf { it.durationMs }),
                "Sets" to ws.sumOf { it.setCount() }.toString(), "Volume" to Fmt.bigWeight(ws.sumOf { it.volumeKg(lk) }, st.weightUnit))
            if (wide) Row(GlanceModifier.fillMaxWidth()) { stats.forEach { (k, v) -> Stat(k, v, GlanceModifier.defaultWeight()) } }
            else {
                Row(GlanceModifier.fillMaxWidth()) { stats.take(2).forEach { (k, v) -> Stat(k, v, GlanceModifier.defaultWeight()) } }
                Row(GlanceModifier.fillMaxWidth()) { stats.drop(2).forEach { (k, v) -> Stat(k, v, GlanceModifier.defaultWeight()) } }
            }
        }
    }
}

/* ------------------------- 5. Day routine -------------------------- */

class DayRoutineWidget : LiftWidget() {
    @Composable override fun Content(ctx: Context, d: AppData) {
        val prefs = currentState<Preferences>()
        val chosen = prefs[KEY_ROUTINE]?.let { id -> d.routines.firstOrNull { it.id == id } }
        val r = chosen ?: Repository.upNextRoutine(d)
        val lk = d.lookup()
        WidgetBox(if (r != null) open(ctx, MainActivity.ACTION_OPEN, "workout") else null) {
            Header(if (chosen != null) "Routine" else "Up next")
            Spacer(GlanceModifier.defaultWeight())
            if (r == null) {
                Text("No routines yet", style = txt(White, 15.sp, true))
                Text("Create one in the app", style = txt(Grey, 12.sp))
            } else {
                Text(r.name, style = txt(White, 17.sp, true), maxLines = 1)
                Text(r.exercises.joinToString(", ") { lk[it.exerciseId].name }.ifEmpty { "No exercises" }, style = txt(Grey, 12.sp), maxLines = 2)
                Spacer(GlanceModifier.height(6.dp))
                if (d.active == null) Btn("Start routine", open(ctx, MainActivity.ACTION_START_ROUTINE, r.id), GlanceModifier.fillMaxWidth())
                else Btn("Resume workout", open(ctx, MainActivity.ACTION_OPEN_WORKOUT), GlanceModifier.fillMaxWidth())
            }
        }
    }
}

/* ------------------------ 6. Last routines ------------------------- */

class LastRoutinesWidget : LiftWidget() {
    @Composable override fun Content(ctx: Context, d: AppData) {
        // most recently performed first, then never-performed ones
        val lastDone = d.workouts.mapNotNull { it.routineId }.distinct()
        val ordered = lastDone.mapNotNull { id -> d.routines.firstOrNull { it.id == id } } + d.routines.filter { it.id !in lastDone }
        val lastMs = d.workouts.filter { it.routineId != null }.groupBy { it.routineId }.mapValues { e -> e.value.maxOf { it.startMs } }
        WidgetBox {
            Header("Routines")
            Spacer(GlanceModifier.height(6.dp))
            if (ordered.isEmpty()) Text("No routines yet", style = txt(Grey, 13.sp))
            LazyColumn {
                items(ordered.take(8), itemId = { it.id.hashCode().toLong() }) { r ->
                    Row(GlanceModifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(GlanceModifier.defaultWeight().clickable(open(ctx, MainActivity.ACTION_OPEN, "workout"))) {
                            Text(r.name, style = txt(White, 14.sp, true), maxLines = 1)
                            Text(lastMs[r.id]?.let { "Last: " + Fmt.relative(it) } ?: "${r.exercises.size} exercises", style = txt(Grey, 11.sp), maxLines = 1)
                        }
                        Btn("Start", open(ctx, MainActivity.ACTION_START_ROUTINE, r.id))
                    }
                }
            }
        }
    }
}

/* ------------------------ 7. Last workouts ------------------------- */

class LastWorkoutsWidget : LiftWidget() {
    @Composable override fun Content(ctx: Context, d: AppData) {
        val lk = d.lookup()
        WidgetBox {
            Header("Recent workouts")
            Spacer(GlanceModifier.height(6.dp))
            if (d.workouts.isEmpty()) Text("No workouts yet", style = txt(Grey, 13.sp))
            LazyColumn {
                items(d.workouts.take(6), itemId = { it.id.hashCode().toLong() }) { w ->
                    Column(GlanceModifier.fillMaxWidth().padding(vertical = 4.dp).clickable(open(ctx, MainActivity.ACTION_OPEN_DETAIL, w.id))) {
                        Row(GlanceModifier.fillMaxWidth()) {
                            Text(w.name, GlanceModifier.defaultWeight(), style = txt(White, 14.sp, true), maxLines = 1)
                            Text(Fmt.relative(w.startMs), style = txt(Grey, 11.sp))
                        }
                        Text("${Fmt.duration(w.durationMs)} · ${Fmt.bigWeight(w.volumeKg(lk), d.settings.weightUnit)} · ${w.exercises.size} exercises", style = txt(Grey, 11.sp), maxLines = 1)
                    }
                }
            }
        }
    }
}

/* --------------------------- 8. Calendar --------------------------- */

class CalendarWidget : LiftWidget() {
    @Composable override fun Content(ctx: Context, d: AppData) {
        val size = LocalSize.current
        val cell = ((size.width.value - 24) / 7).toInt().coerceIn(14, 34)
        WidgetBox(open(ctx, MainActivity.ACTION_OPEN, "calendar")) { MiniMonth(d, cell = cell) }
    }
}

/* ------------------------- 9. Quick access ------------------------- */

class QuickAccessWidget : LiftWidget() {
    @Composable override fun Content(ctx: Context, d: AppData) {
        val next = Repository.upNextRoutine(d)
        WidgetBox {
            if (d.active != null) {
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(GlanceModifier.defaultWeight()) {
                        Text(d.active.workout.name, style = txt(White, 14.sp, true), maxLines = 1)
                        AndroidRemoteViews(chrono(d.active.workout.startMs, false, 18f), GlanceModifier.height(26.dp))
                    }
                    Btn("Resume", open(ctx, MainActivity.ACTION_OPEN_WORKOUT))
                }
            } else {
                val small = LocalSize.current.height < 100.dp
                if (!small) Header("Quick start")
                Spacer(GlanceModifier.defaultWeight())
                Row(GlanceModifier.fillMaxWidth()) {
                    Btn("Empty", open(ctx, MainActivity.ACTION_START_EMPTY), GlanceModifier.defaultWeight(), filled = next == null)
                    if (next != null) {
                        Spacer(GlanceModifier.width(6.dp))
                        Btn(next.name, open(ctx, MainActivity.ACTION_START_ROUTINE, next.id), GlanceModifier.defaultWeight())
                    }
                    Spacer(GlanceModifier.width(6.dp))
                    Btn("Measure", open(ctx, MainActivity.ACTION_OPEN, "measures"), GlanceModifier.defaultWeight(), filled = false)
                }
                Spacer(GlanceModifier.defaultWeight())
            }
        }
    }
}

/* ---------------------------- 10. Chart ---------------------------- */

class ChartWidget : LiftWidget() {
    @Composable override fun Content(ctx: Context, d: AppData) {
        val prefs = currentState<Preferences>()
        val metric = prefs[KEY_METRIC]?.let { runCatching { Metric.valueOf(it) }.getOrNull() } ?: Metric.VOLUME
        val size = LocalSize.current
        val buckets = weeklyBuckets(d.workouts, 8, metric, d.lookup(), d.settings.firstDayOfWeek)
        val label = when (metric) {
            Metric.DURATION -> Fmt.duration((buckets.last().value * 60000).toLong())
            Metric.VOLUME -> Fmt.bigWeight(buckets.last().value, d.settings.weightUnit)
            else -> buckets.last().value.toInt().toString()
        }
        WidgetBox(open(ctx, MainActivity.ACTION_OPEN, "stats")) {
            Header("Weekly ${metric.label.lowercase()}")
            Text(label, style = txt(White, 17.sp, true))
            Spacer(GlanceModifier.height(4.dp))
            val w = (size.width.value - 24).coerceAtLeast(60f)
            val h = (size.height.value - 70).coerceAtLeast(30f)
            Image(ImageProvider(barBitmap(ctx, buckets.map { it.value }, DpSize(w.dp, h.dp))), "${metric.label} chart", GlanceModifier.fillMaxWidth().defaultWeight())
        }
    }
}

private fun barBitmap(ctx: Context, values: List<Double>, size: DpSize): Bitmap {
    val dm = ctx.resources.displayMetrics.density
    val w = (size.width.value * dm).toInt().coerceIn(60, 900)
    val h = (size.height.value * dm).toInt().coerceIn(30, 500)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val max = values.maxOrNull()?.takeIf { it > 0 } ?: 1.0
    val slot = w / values.size.toFloat()
    val barW = slot * 0.6f
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    values.forEachIndexed { i, v ->
        p.color = if (i == values.lastIndex) Accent.toArgb() else Accent.copy(alpha = 0.45f).toArgb()
        val bh = (v / max * (h - 4)).toFloat().coerceAtLeast(if (v > 0) 4f else 2f)
        if (v <= 0) p.color = Bg2.toArgb()
        val x = i * slot + (slot - barW) / 2
        c.drawRoundRect(RectF(x, h - bh, x + barW, h.toFloat()), 6f * dm / 2, 6f * dm / 2, p)
    }
    return bmp
}

/* ---------------------------- receivers ---------------------------- */

class StreakWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = StreakWidget() }
class RestWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = RestWidget() }
class CalendarStatsWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = CalendarStatsWidget() }
class WeeklyStatsWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = WeeklyStatsWidget() }
class DayRoutineWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = DayRoutineWidget() }
class LastRoutinesWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = LastRoutinesWidget() }
class LastWorkoutsWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = LastWorkoutsWidget() }
class CalendarWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = CalendarWidget() }
class QuickAccessWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = QuickAccessWidget() }
class ChartWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = ChartWidget() }
