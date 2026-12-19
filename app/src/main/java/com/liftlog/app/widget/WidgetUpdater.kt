package com.liftlog.app.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.lifecycleScope
import com.liftlog.app.data.AppData
import com.liftlog.app.data.Metric
import com.liftlog.app.data.Repository
import com.liftlog.app.ui.theme.C
import com.liftlog.app.ui.theme.LiftLogTheme
import kotlinx.coroutines.*

object WidgetUpdater {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    private fun all(): List<GlanceAppWidget> = listOf(
        StreakWidget(), RestWidget(), CalendarStatsWidget(), WeeklyStatsWidget(), DayRoutineWidget(),
        LastRoutinesWidget(), LastWorkoutsWidget(), CalendarWidget(), QuickAccessWidget(), ChartWidget()
    )

    fun onDataChanged(ctx: Context, old: AppData, new: AppData) {
        val restChanged = old.active?.restEndMs != new.active?.restEndMs || (old.active == null) != (new.active == null)
        if (restChanged) scope.launch {
            runCatching { RestWidget().updateAll(ctx); QuickAccessWidget().updateAll(ctx); DayRoutineWidget().updateAll(ctx) }
        }
        job?.cancel()
        job = scope.launch {
            delay(1500)
            updateNow(ctx)
        }
    }

    suspend fun updateNow(ctx: Context) {
        all().forEach { runCatching { it.updateAll(ctx) } }
    }
}

/** Base for widget configuration screens: reads the app widget id and saves a choice into the widget's state. */
abstract class WidgetConfigActivity : ComponentActivity() {
    protected var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Repository.init(this)
        widgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        setContent { LiftLogTheme { Box(Modifier.fillMaxSize().background(C.Bg).statusBarsPadding()) { Screen() } } }
    }

    @Composable abstract fun Screen()

    protected fun save(widget: GlanceAppWidget, key: androidx.datastore.preferences.core.Preferences.Key<String>, value: String?) {
        lifecycleScope.launch {
            val gid = GlanceAppWidgetManager(this@WidgetConfigActivity).getGlanceIdBy(widgetId)
            updateAppWidgetState(this@WidgetConfigActivity, gid) { prefs -> if (value == null) prefs.remove(key) else prefs[key] = value }
            widget.update(this@WidgetConfigActivity, gid)
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
            finish()
        }
    }

    @Composable
    protected fun Option(title: String, sub: String? = null, onClick: () -> Unit) {
        Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp)) {
            Text(title, fontSize = 17.sp, color = C.Text)
            if (sub != null) Text(sub, fontSize = 13.sp, color = C.Text2)
        }
    }
}

class DayRoutineConfigActivity : WidgetConfigActivity() {
    @Composable override fun Screen() {
        val d = Repository.data
        LazyColumn {
            item { Text("Choose a routine", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = C.Text, modifier = Modifier.padding(20.dp)) }
            item { Option("Up next (automatic)", "Shows the routine after the last one you did") { save(DayRoutineWidget(), KEY_ROUTINE, null) } }
            items(d.routines) { r -> Option(r.name, "${r.exercises.size} exercises") { save(DayRoutineWidget(), KEY_ROUTINE, r.id) } }
        }
    }
}

class ChartConfigActivity : WidgetConfigActivity() {
    @Composable override fun Screen() {
        LazyColumn {
            item { Text("Chart shows…", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = C.Text, modifier = Modifier.padding(20.dp)) }
            items(listOf(Metric.VOLUME, Metric.DURATION, Metric.REPS, Metric.SETS, Metric.WORKOUTS)) { m ->
                Option(m.label, "Weekly total, last 8 weeks") { save(ChartWidget(), KEY_METRIC, m.name) }
            }
        }
    }
}
