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

private val Bg = Color(0xFF1A1C1F)  // Nothing OS icon/widget black
private val Bg2 = Color(0xFF2C2E33)
private val Light = Color(0xFFE8EBF0)
private val OnLight = Color(0xFF181B20)
private val Accent = Color(0xFFE8303A)
private val White = Color(0xFFE8EBF0)
private val Grey = Color(0xFFAFB9C6)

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

/** Short formats so numbers fit small widgets: "8h 48m", "41.1k kg". */
private fun wDur(ms: Long): String {
    val min = (ms / 60000).toInt()
    return if (min >= 60) "${min / 60}h ${min % 60}m" else "${min}m"
}

private fun wKg(kg: Double, u: WeightUnit): String {
    val v = Units.toDisplay(kg, u)
    val n = if (v >= 10_000) "%.1fk".format(v / 1000) else "%,d".format(v.toInt())
    return "$n ${u.label}"
}

@Composable
private fun WidgetBox(onClick: Action? = null, pad: androidx.compose.ui.unit.Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        GlanceModifier.fillMaxSize().cornerRadius(26.dp).background(Bg).padding(horizontal = 16.dp, vertical = pad)
            .let { if (onClick != null) it.clickable(onClick) else it },
        content = content
    )
}

@Composable
private fun Header(title: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(ImageProvider(R.drawable.ic_stat_lift), null, GlanceModifier.size(14.dp), colorFilter = ColorFilter.tint(ColorProvider(Accent)))
        Spacer(GlanceModifier.width(6.dp))
        Text(title, style = txt(Grey, 12.sp), maxLines = 1)
    }
}

@Composable
private fun Btn(text: String, action: Action, modifier: GlanceModifier = GlanceModifier, filled: Boolean = true) {
    Box(
        modifier.cornerRadius(50.dp).background(if (filled) Light else Bg2).padding(horizontal = 12.dp, vertical = 8.dp).clickable(action),
        contentAlignment = Alignment.Center
    ) { Text(text, style = txt(if (filled) OnLight else White, 13.sp, true, TextAlign.Center), maxLines = 1) }
}

/** A live ticking clock; in the picker preview, a still time (a ticking one would run on past zero). */
@Composable
private fun Clock(baseWallMs: Long, countDown: Boolean, sizeSp: Float, height: androidx.compose.ui.unit.Dp) {
    if (LocalWidgetPreview.current) {
        val sec = (kotlin.math.abs(baseWallMs - System.currentTimeMillis()) / 1000).toInt()
        val text = if (sec >= 3600) "%d:%02d:%02d".format(sec / 3600, sec / 60 % 60, sec % 60) else "%d:%02d".format(sec / 60, sec % 60)
        Box(GlanceModifier.height(height), contentAlignment = Alignment.CenterStart) { Text(text, style = txt(White, sizeSp.sp, true), maxLines = 1) }
    } else AndroidRemoteViews(chrono(baseWallMs, countDown, sizeSp), GlanceModifier.height(height))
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

/** True while rendering the widget picker's preview. */
val LocalWidgetPreview = androidx.compose.runtime.staticCompositionLocalOf { false }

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

    /** What the launcher's widget picker shows: the same layout, filled with sample data. */
    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val sample = previewData()
        provideContent {
            androidx.compose.runtime.CompositionLocalProvider(LocalWidgetPreview provides true) { Content(context, sample) }
        }
    }

    /** Default size in home-screen cells (matches targetCellWidth/Height in the widget's XML). */
    open val previewCells: Pair<Int, Int> = 2 to 2

    /** The picker draws previews at about 60-92 dp per cell depending on the launcher; offer each. */
    override val previewSizeMode: PreviewSizeMode
        get() = SizeMode.Responsive(listOf(60f, 66f, 73f, 82f, 92f).map { c ->
            DpSize((previewCells.first * c).dp, (previewCells.second * c).dp)
        }.toSet())

    open fun previewData(): AppData = PreviewData.build()

    @Composable abstract fun Content(ctx: Context, d: AppData)
}

/* --------------------------- 1. Streak ---------------------------- */

class StreakWidget : LiftWidget() {
    override val previewCells = 2 to 1
    @Composable override fun Content(ctx: Context, d: AppData) {
        val st = d.settings
        val streak = weekStreak(d.workouts, st.firstDayOfWeek)
        val thisWeek = d.workouts.count { it.startMs >= Cal.startOfWeek(System.currentTimeMillis(), st.firstDayOfWeek) }
        val small = LocalSize.current.height < 110.dp
        WidgetBox(open(ctx, MainActivity.ACTION_OPEN, "calendar"), pad = if (small) 10.dp else 16.dp) {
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
    override val previewCells = 3 to 2
    override fun previewData(): AppData = PreviewData.build(restRunning = true)

    @Composable override fun Content(ctx: Context, d: AppData) {
        val a = d.active
        val rest = a?.restEndMs?.takeIf { it > System.currentTimeMillis() }
        WidgetBox(open(ctx, if (a != null) MainActivity.ACTION_OPEN_WORKOUT else MainActivity.ACTION_OPEN)) {
            Header(if (rest != null) "Rest timer" else if (a != null) a.workout.name else "Rest timer")
            Spacer(GlanceModifier.defaultWeight())
            when {
                rest != null -> {
                    Clock(rest, true, 30f, 42.dp)
                    Spacer(GlanceModifier.height(10.dp))
                    Row(GlanceModifier.fillMaxWidth()) {
                        Btn("-15", actionRunCallback<RestAction>(actionParametersOf(RestAction.DELTA to -15)), GlanceModifier.defaultWeight(), false)
                        Spacer(GlanceModifier.width(8.dp))
                        Btn("+15", actionRunCallback<RestAction>(actionParametersOf(RestAction.DELTA to 15)), GlanceModifier.defaultWeight(), false)
                        Spacer(GlanceModifier.width(8.dp))
                        Btn("Skip", actionRunCallback<RestAction>(actionParametersOf(RestAction.DELTA to 0)), GlanceModifier.defaultWeight())
                    }
                }
                a != null -> {
                    Text("Workout time", style = txt(Grey, 12.sp))
                    Clock(a.workout.startMs, false, 26f, 38.dp)
                }
                else -> {
                    Text("No workout running", style = txt(White, 15.sp, true))
                    Spacer(GlanceModifier.height(10.dp))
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

/** Month grid drawn as an image so it always scales to fit the widget. */
private fun monthBitmap(ctx: Context, d: AppData, wDp: Float, hDp: Float): Bitmap {
    val dm = ctx.resources.displayMetrics.density
    val w = (wDp * dm).toInt().coerceIn(80, 900)
    val h = (hDp * dm).toInt().coerceIn(80, 900)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val st = d.settings
    val month = Cal.startOfMonth(System.currentTimeMillis())
    val next = Cal.addMonths(month, 1)
    val first = Cal.startOfWeek(month, st.firstDayOfWeek)
    var rows = 0
    run { var x = first; while (x < next) { rows++; x = Cal.addWeeks(x, 1) } }
    val trained = d.workouts.map { Cal.startOfDay(it.startMs) }.toSet()
    val today = Cal.startOfDay(System.currentTimeMillis())
    val cell = minOf(w / 7f, h / (rows + 0.8f))
    val gridW = cell * 7
    val left = (w - gridW) / 2
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    // weekday letters
    p.textSize = cell * 0.36f; p.color = Grey.toArgb(); p.isFakeBoldText = false
    Cal.dayOfWeekLetters(st.firstDayOfWeek).forEachIndexed { i, l -> c.drawText(l, left + cell * i + cell / 2, cell * 0.55f, p) }
    val top = cell * 0.8f
    var day = first
    var row = 0
    while (day < next) {
        for (col in 0 until 7) {
            val dd = Cal.addDays(day, col)
            if (dd in month until next) {
                val cx = left + cell * col + cell / 2
                val cy = top + cell * row + cell / 2
                val mark = dd in trained
                if (mark || dd == today) {
                    p.color = if (mark) Accent.toArgb() else Bg2.toArgb()
                    c.drawCircle(cx, cy, cell * 0.42f, p)
                }
                p.color = if (mark) White.toArgb() else Grey.toArgb()
                p.isFakeBoldText = mark
                p.textSize = cell * 0.4f
                c.drawText(Calendar.getInstance().apply { timeInMillis = dd }.get(Calendar.DAY_OF_MONTH).toString(), cx, cy + p.textSize * 0.36f, p)
            }
        }
        day = Cal.addWeeks(day, 1); row++
    }
    return bmp
}

@Composable
private fun MiniMonth(ctx: Context, d: AppData, modifier: GlanceModifier, wDp: Float, hDp: Float) {
    Column(modifier) {
        Text(Fmt.month(Cal.startOfMonth(System.currentTimeMillis())), style = txt(White, 13.sp, true), maxLines = 1)
        Spacer(GlanceModifier.height(6.dp))
        Image(ImageProvider(monthBitmap(ctx, d, wDp, hDp)), "Training days this month",
            GlanceModifier.fillMaxWidth().defaultWeight(), contentScale = androidx.glance.layout.ContentScale.Fit)
    }
}

class CalendarStatsWidget : LiftWidget() {
    override val previewCells = 4 to 2
    @Composable override fun Content(ctx: Context, d: AppData) {
        val lk = d.lookup()
        val ws = inRange(d.workouts, Cal.startOfMonth(System.currentTimeMillis()))
        val sz = LocalSize.current
        val calW = (sz.width.value - 32) * 0.44f
        WidgetBox(open(ctx, MainActivity.ACTION_OPEN, "calendar")) {
            Row(GlanceModifier.fillMaxSize()) {
                MiniMonth(ctx, d, GlanceModifier.width(calW.dp).fillMaxHeight(), calW, sz.height.value - 60)
                Spacer(GlanceModifier.width(14.dp))
                Column(GlanceModifier.defaultWeight()) {
                    Header("This month")
                    Spacer(GlanceModifier.height(10.dp))
                    StatRow(listOf("Workouts" to ws.size.toString(), "Time" to wDur(ws.sumOf { it.durationMs })), 14)
                    Spacer(GlanceModifier.height(10.dp))
                    StatRow(listOf("Volume" to wKg(ws.sumOf { it.volumeKg(lk) }, d.settings.weightUnit),
                        "Streak" to "${weekStreak(d.workouts, d.settings.firstDayOfWeek)} wk"), 14)
                }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: GlanceModifier = GlanceModifier, valueSize: Int = 15) {
    Column(modifier) {
        Text(label, style = txt(Grey, 11.sp), maxLines = 1)
        Text(value, style = txt(White, valueSize.sp, true), maxLines = 1)
    }
}

/** Stats side by side with a clear gap between them. */
@Composable
private fun StatRow(stats: List<Pair<String, String>>, valueSize: Int = 15) {
    Row(GlanceModifier.fillMaxWidth()) {
        stats.forEachIndexed { i, (k, v) ->
            Stat(k, v, GlanceModifier.defaultWeight().padding(start = if (i > 0) 8.dp else 0.dp), valueSize)
        }
    }
}

/* ------------------------- 4. Weekly stats ------------------------- */

class WeeklyStatsWidget : LiftWidget() {
    override val previewCells = 3 to 2
    @Composable override fun Content(ctx: Context, d: AppData) {
        val lk = d.lookup()
        val st = d.settings
        val start = Cal.startOfWeek(System.currentTimeMillis(), st.firstDayOfWeek)
        val ws = inRange(d.workouts, start)
        val trained = ws.map { Cal.startOfDay(it.startMs) }.toSet()
        WidgetBox(open(ctx, MainActivity.ACTION_OPEN, "stats"), pad = 12.dp) {
            Header("This week")
            Spacer(GlanceModifier.height(6.dp))
            Row(GlanceModifier.fillMaxWidth()) {
                Cal.dayOfWeekLetters(st.firstDayOfWeek).forEachIndexed { i, l ->
                    val on = Cal.addDays(start, i) in trained
                    Box(GlanceModifier.defaultWeight().padding(horizontal = 2.dp)) {
                        Box(GlanceModifier.fillMaxWidth().height(20.dp).cornerRadius(10.dp).background(if (on) Accent else Bg2), contentAlignment = Alignment.Center) {
                            Text(l, style = txt(if (on) White else Grey, 10.sp, on, TextAlign.Center))
                        }
                    }
                }
            }
            Spacer(GlanceModifier.defaultWeight())
            val stats = listOf("Workouts" to "${ws.size}/${d.profile.weeklyGoal}", "Time" to wDur(ws.sumOf { it.durationMs }),
                "Sets" to ws.sumOf { it.setCount() }.toString(), "Volume" to wKg(ws.sumOf { it.volumeKg(lk) }, st.weightUnit))
            StatRow(stats.take(2), 14)
            Spacer(GlanceModifier.height(4.dp))
            StatRow(stats.drop(2), 14)
        }
    }
}

/* ------------------------- 5. Day routine -------------------------- */

class DayRoutineWidget : LiftWidget() {
    override val previewCells = 3 to 2
    @Composable override fun Content(ctx: Context, d: AppData) {
        val prefs = LocalState.current as? Preferences  // none in picker previews
        val chosen = prefs?.get(KEY_ROUTINE)?.let { id -> d.routines.firstOrNull { it.id == id } }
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
                Spacer(GlanceModifier.height(2.dp))
                Text(r.exercises.joinToString(", ") { lk[it.exerciseId].name }.ifEmpty { "No exercises" }, style = txt(Grey, 12.sp), maxLines = 2)
                Spacer(GlanceModifier.height(10.dp))
                if (d.active == null) Btn("Start routine", open(ctx, MainActivity.ACTION_START_ROUTINE, r.id), GlanceModifier.fillMaxWidth())
                else Btn("Resume workout", open(ctx, MainActivity.ACTION_OPEN_WORKOUT), GlanceModifier.fillMaxWidth())
            }
        }
    }
}

/* ------------------------ 6. Last routines ------------------------- */

class LastRoutinesWidget : LiftWidget() {
    override val previewCells = 4 to 3
    @Composable override fun Content(ctx: Context, d: AppData) {
        // most recently performed first, then never-performed ones
        val lastDone = d.workouts.mapNotNull { it.routineId }.distinct()
        val ordered = lastDone.mapNotNull { id -> d.routines.firstOrNull { it.id == id } } + d.routines.filter { it.id !in lastDone }
        val lastMs = d.workouts.filter { it.routineId != null }.groupBy { it.routineId }.mapValues { e -> e.value.maxOf { it.startMs } }
        WidgetBox {
            Header("Routines")
            Spacer(GlanceModifier.height(8.dp))
            if (ordered.isEmpty()) Text("No routines yet", style = txt(Grey, 13.sp))
            val fitR = ((LocalSize.current.height.value - 50) / 52).toInt().coerceIn(1, 6)
            Column {
                ordered.take(fitR).forEach { r ->
                    Row(GlanceModifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(GlanceModifier.defaultWeight().padding(end = 10.dp).clickable(open(ctx, MainActivity.ACTION_OPEN, "workout"))) {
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
    override val previewCells = 4 to 2
    @Composable override fun Content(ctx: Context, d: AppData) {
        val lk = d.lookup()
        WidgetBox {
            Header("Recent workouts")
            Spacer(GlanceModifier.height(6.dp))
            if (d.workouts.isEmpty()) Text("No workouts yet", style = txt(Grey, 13.sp))
            val fitW = ((LocalSize.current.height.value - 50) / 46).toInt().coerceIn(1, 6)
            Column {
                d.workouts.take(fitW).forEach { w ->
                    Column(GlanceModifier.fillMaxWidth().padding(vertical = 3.dp).clickable(open(ctx, MainActivity.ACTION_OPEN_DETAIL, w.id))) {
                        Row(GlanceModifier.fillMaxWidth()) {
                            Text(w.name, GlanceModifier.defaultWeight().padding(end = 8.dp), style = txt(White, 14.sp, true), maxLines = 1)
                            Text(Fmt.relative(w.startMs), style = txt(Grey, 11.sp))
                        }
                        val vol = w.volumeKg(lk)
                        Text(listOfNotNull(wDur(w.durationMs), if (vol > 0) wKg(vol, d.settings.weightUnit) else null,
                            "${w.exercises.size} exercise${if (w.exercises.size == 1) "" else "s"}").joinToString(" · "), style = txt(Grey, 11.sp), maxLines = 1)
                    }
                }
            }
        }
    }
}

/* --------------------------- 8. Calendar --------------------------- */

class CalendarWidget : LiftWidget() {
    override val previewCells = 2 to 2
    @Composable override fun Content(ctx: Context, d: AppData) {
        val size = LocalSize.current
        WidgetBox(open(ctx, MainActivity.ACTION_OPEN, "calendar")) {
            MiniMonth(ctx, d, GlanceModifier.fillMaxSize(), size.width.value - 32, size.height.value - 60)
        }
    }
}

/* ------------------------- 9. Quick access ------------------------- */

class QuickAccessWidget : LiftWidget() {
    override val previewCells = 4 to 1
    @Composable override fun Content(ctx: Context, d: AppData) {
        val next = Repository.upNextRoutine(d)
        WidgetBox {
            if (d.active != null) {
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(GlanceModifier.defaultWeight().padding(end = 10.dp)) {
                        Text(d.active.workout.name, style = txt(White, 14.sp, true), maxLines = 1)
                        Clock(d.active.workout.startMs, false, 18f, 30.dp)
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
                        Spacer(GlanceModifier.width(8.dp))
                        Btn(next.name, open(ctx, MainActivity.ACTION_START_ROUTINE, next.id), GlanceModifier.defaultWeight())
                    }
                    Spacer(GlanceModifier.width(8.dp))
                    Btn("Measure", open(ctx, MainActivity.ACTION_OPEN, "measures"), GlanceModifier.defaultWeight(), filled = false)
                }
                Spacer(GlanceModifier.defaultWeight())
            }
        }
    }
}

/* ---------------------------- 10. Chart ---------------------------- */

class ChartWidget : LiftWidget() {
    override val previewCells = 2 to 2
    @Composable override fun Content(ctx: Context, d: AppData) {
        val prefs = LocalState.current as? Preferences  // none in picker previews
        val metric = prefs?.get(KEY_METRIC)?.let { runCatching { Metric.valueOf(it) }.getOrNull() } ?: Metric.VOLUME
        val size = LocalSize.current
        val buckets = weeklyBuckets(d.workouts, 8, metric, d.lookup(), d.settings.firstDayOfWeek)
        val label = when (metric) {
            Metric.DURATION -> wDur((buckets.last().value * 60000).toLong())
            Metric.VOLUME -> wKg(buckets.last().value, d.settings.weightUnit)
            else -> buckets.last().value.toInt().toString()
        }
        WidgetBox(open(ctx, MainActivity.ACTION_OPEN, "stats")) {
            Header("Weekly ${metric.label.lowercase()}")
            Spacer(GlanceModifier.height(4.dp))
            Text(label, style = txt(White, 17.sp, true))
            Spacer(GlanceModifier.height(10.dp))
            val w = (size.width.value - 32).coerceAtLeast(60f)
            val h = (size.height.value - 90).coerceAtLeast(30f)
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
