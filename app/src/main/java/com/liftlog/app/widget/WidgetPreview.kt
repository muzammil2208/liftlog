package com.liftlog.app.widget

import android.content.Context
import android.os.Build
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import com.liftlog.app.data.*
import kotlin.math.roundToInt
import kotlin.reflect.KClass

/**
 * Made-up training history used only for the widget picker's previews, so a widget
 * shows realistic content before it is placed (and never shows the user's own data).
 */
object PreviewData {
    private const val DAY = 86_400_000L

    private fun s(kg: Double, reps: Int) = WorkoutSet(weightKg = kg, reps = reps, completed = true)
    private fun ex(name: String, vararg sets: WorkoutSet) =
        WorkoutExercise(exerciseId = ExerciseLibrary.slug(name), sets = sets.toList())

    private val push = Routine(
        id = "preview_push", name = "Push Day", folderId = "preview_ppl", exercises = listOf(
            ex("Bench Press (Barbell)", s(80.0, 8), s(80.0, 8), s(80.0, 7)),
            ex("Overhead Press (Barbell)", s(47.5, 8), s(47.5, 7), s(45.0, 8)),
            ex("Incline Bench Press (Dumbbell)", s(28.0, 10), s(28.0, 9), s(26.0, 10)),
            ex("Lateral Raise (Dumbbell)", s(10.0, 14), s(10.0, 12), s(10.0, 12)),
        )
    )
    private val pull = Routine(
        id = "preview_pull", name = "Pull Day", folderId = "preview_ppl", exercises = listOf(
            ex("Deadlift (Barbell)", s(140.0, 5), s(140.0, 5), s(130.0, 6)),
            ex("Pull Up", s(0.0, 10), s(0.0, 9), s(0.0, 8)),
            ex("Bent Over Row (Barbell)", s(70.0, 10), s(70.0, 9), s(70.0, 8)),
            ex("Bicep Curl (Dumbbell)", s(14.0, 12), s(14.0, 10), s(12.0, 12)),
        )
    )
    private val legs = Routine(
        id = "preview_legs", name = "Leg Day", folderId = "preview_ppl", exercises = listOf(
            ex("Squat (Barbell)", s(110.0, 6), s(110.0, 6), s(100.0, 8)),
            ex("Romanian Deadlift (Barbell)", s(90.0, 10), s(90.0, 9), s(90.0, 8)),
            ex("Leg Press (Machine)", s(180.0, 12), s(180.0, 12), s(180.0, 10)),
        )
    )
    private val routines = listOf(push, pull, legs)

    private fun round25(v: Double) = (v / 2.5).roundToInt() * 2.5

    /** About four sessions a week for nine weeks, slowly getting stronger. */
    fun build(restRunning: Boolean = false): AppData {
        val now = System.currentTimeMillis()
        val today = Cal.startOfDay(now)
        val workouts = (0 until 36).map { i ->
            val daysAgo = i * 7 / 4 + 1
            val r = routines[(35 - i) % routines.size]
            val start = today - daysAgo * DAY + (17 * 60 + (i % 3) * 25) * 60_000L
            val factor = 1.0 - i * 0.004
            Workout(
                id = "preview_w$i", name = r.name, routineId = r.id,
                startMs = start, endMs = start + (52 + (i * 7) % 18) * 60_000L,
                exercises = r.exercises.map { we ->
                    we.copy(id = "preview_w${i}_${we.exerciseId}", sets = we.sets.mapIndexed { k, st ->
                        st.copy(id = "preview_w${i}_${we.exerciseId}_$k", weightKg = st.weightKg?.let { if (it > 0) round25(it * factor) else it })
                    })
                }
            )
        }.sortedByDescending { it.startMs }
        val active = if (!restRunning) null else ActiveWorkout(
            workout = Workout(id = "preview_active", name = push.name, routineId = push.id, startMs = now - 24 * 60_000L, exercises = push.exercises),
            restEndMs = now + 84_000L, restTotalSec = 90,
        )
        return AppData(
            workouts = workouts,
            routines = routines,
            folders = listOf(RoutineFolder(id = "preview_ppl", name = "Push Pull Legs")),
            profile = Profile(name = "Alex", weeklyGoal = 4),
            active = active,
        )
    }
}

/**
 * Publishes generated previews for every widget to the launcher's widget picker
 * (Android 15+). The system rate-limits this, so it runs once per app version and
 * retries on a later launch if it was refused.
 */
object WidgetPreviews {
    private const val VERSION = 2
    private val receivers: List<KClass<out GlanceAppWidgetReceiver>> = listOf(
        StreakWidgetReceiver::class, RestWidgetReceiver::class, CalendarStatsWidgetReceiver::class,
        WeeklyStatsWidgetReceiver::class, DayRoutineWidgetReceiver::class, LastRoutinesWidgetReceiver::class,
        LastWorkoutsWidgetReceiver::class, CalendarWidgetReceiver::class, QuickAccessWidgetReceiver::class,
        ChartWidgetReceiver::class,
    )

    suspend fun publishIfNeeded(ctx: Context) {
        if (Build.VERSION.SDK_INT < 35) return
        val prefs = ctx.getSharedPreferences("widget_previews", Context.MODE_PRIVATE)
        val versionCode = ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode
        val stamp = "$versionCode.$VERSION"
        val done = prefs.getStringSet("done", emptySet())!!.filter { it.startsWith("$stamp:") }.toMutableSet()
        val manager = GlanceAppWidgetManager(ctx)
        for (r in receivers) {
            val key = "$stamp:${r.simpleName}"
            if (key in done) continue
            val result = runCatching { manager.setWidgetPreviews(r) }.getOrNull()
            if (result == GlanceAppWidgetManager.SET_WIDGET_PREVIEWS_RESULT_SUCCESS) done += key
            else break  // rate-limited (or failed): try the rest on a later launch
        }
        prefs.edit().putStringSet("done", done).apply()
    }
}
