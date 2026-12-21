package com.liftlog.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.animation.*
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.IntOffset
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import com.liftlog.app.data.Repository
import com.liftlog.app.integrations.HealthInbox
import com.liftlog.app.integrations.HeartRateMonitor
import com.liftlog.app.service.WorkoutService
import com.liftlog.app.ui.LocalNav
import com.liftlog.app.ui.Navigator
import com.liftlog.app.ui.Screen
import com.liftlog.app.ui.screens.*
import com.liftlog.app.ui.theme.C
import com.liftlog.app.ui.theme.LiftLogTheme
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    companion object {
        const val ACTION_OPEN = "com.liftlog.OPEN"
        const val ACTION_START_EMPTY = "com.liftlog.START_EMPTY"
        const val ACTION_START_ROUTINE = "com.liftlog.START_ROUTINE"
        const val ACTION_OPEN_WORKOUT = "com.liftlog.OPEN_WORKOUT"
        const val ACTION_OPEN_DETAIL = "com.liftlog.OPEN_DETAIL"
        const val EXTRA_ID = "id"
    }

    private val nav = Navigator()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        Repository.init(this)
        if (Repository.data.active != null) {
            WorkoutService.start(this)
            HeartRateMonitor.connect(this)
        }
        if (savedInstanceState == null) handle(intent)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        setContent {
            LiftLogTheme {
                CompositionLocalProvider(LocalNav provides nav) { Root() }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onResume() {
        super.onResume()
        // Pick up walks, runs and so on that other apps saved to Health Connect meanwhile.
        lifecycleScope.launch(Dispatchers.IO) { HealthInbox.refresh(applicationContext) }
    }

    override fun onStop() {
        super.onStop()
        Thread { Repository.saveNow() }.start()
    }

    private fun handle(i: Intent?) {
        val id = i?.getStringExtra(EXTRA_ID)
        when (i?.action) {
            ACTION_START_EMPTY -> {
                if (Repository.data.active == null) Repository.startEmptyWorkout()
                nav.popToRoot(); nav.push(Screen.ActiveWorkout)
            }
            ACTION_START_ROUTINE -> {
                if (Repository.data.active == null && id != null) Repository.startRoutine(id)
                nav.popToRoot(); if (Repository.data.active != null) nav.push(Screen.ActiveWorkout)
            }
            ACTION_OPEN_WORKOUT -> if (Repository.data.active != null && nav.current != Screen.ActiveWorkout) { nav.popToRoot(); nav.push(Screen.ActiveWorkout) }
            ACTION_OPEN_DETAIL -> if (id != null) { nav.popToRoot(); nav.push(Screen.WorkoutDetail(id)) }
            ACTION_OPEN -> {
                nav.popToRoot()
                when (id) {
                    "calendar" -> nav.push(Screen.Calendar)
                    "stats" -> nav.push(Screen.Statistics)
                    "measures" -> nav.push(Screen.Measurements)
                    "workout" -> nav.tab = 1
                }
            }
        }
    }
}

@Composable
fun Root() {
    val nav = LocalNav.current
    BackHandler(enabled = nav.stack.size > 1) { nav.pop() }
    val s = nav.current
    Box(Modifier.fillMaxSize().background(C.Bg).imePadding()) {
      AnimatedContent(
          targetState = s,
          contentKey = { System.identityHashCode(it) },
          transitionSpec = { pageTransition(nav.forward) },
          label = "page",
      ) { page -> ScreenHost(page) }
    }
}

/** Opening a page slides it in from the right over the old one; closing slides it back out. */
private fun pageTransition(forward: Boolean): ContentTransform {
    val slide = tween<IntOffset>(340, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))
    val (enter, exit) = if (forward) {
        (slideInHorizontally(slide) { it / 3 } + fadeIn(tween(220, delayMillis = 40))) to
            (slideOutHorizontally(slide) { -it / 8 } + fadeOut(tween(260)))
    } else {
        (slideInHorizontally(slide) { -it / 8 } + fadeIn(tween(260))) to
            (slideOutHorizontally(slide) { it / 3 } + fadeOut(tween(200)))
    }
    return ContentTransform(enter, exit, targetContentZIndex = if (forward) 1f else -1f, sizeTransform = SizeTransform(clip = false))
}

@Composable
private fun ScreenHost(s: Screen) {
    val nav = LocalNav.current
    // Keep the page's own store while it slides out, even after it left the back stack.
    val store = remember(s) { nav.storeFor(s) }
    Box(Modifier.fillMaxSize().background(C.Bg)) {
      CompositionLocalProvider(com.liftlog.app.ui.LocalScreenStore provides store, com.liftlog.app.ui.LocalScreen provides s) {
        when (s) {
            Screen.Tabs -> MainTabs()
            Screen.ActiveWorkout -> ActiveWorkoutScreen()
            Screen.FinishWorkout -> FinishWorkoutScreen()
            is Screen.ExercisePicker -> ExercisePickerScreen(s)
            is Screen.CreateExercise -> CreateExerciseScreen(s)
            is Screen.RoutineEditor -> RoutineEditorScreen(s)
            is Screen.WorkoutDetail -> WorkoutDetailScreen(s)
            is Screen.WorkoutEdit -> WorkoutEditScreen(s.id)
            is Screen.ExerciseDetail -> ExerciseDetailScreen(s.id)
            Screen.ExerciseLibrary -> ExerciseLibraryScreen()
            Screen.Statistics -> StatisticsScreen()
            Screen.MuscleSets -> MuscleSetsScreen()
            Screen.MuscleDistribution -> MuscleDistributionScreen()
            Screen.MuscleBody -> MuscleBodyScreen()
            Screen.MainExercises -> MainExercisesScreen()
            Screen.MonthlyReport -> MonthlyReportScreen()
            Screen.Calendar -> CalendarScreen()
            Screen.Measurements -> MeasurementsScreen()
            Screen.Coach -> CoachScreen()
            Screen.Settings -> SettingsScreen()
            Screen.Tools -> ToolsScreen()
            Screen.EditProfile -> EditProfileScreen()
            Screen.History -> HistoryScreen()
            Screen.HealthImport -> HealthImportScreen()
        }
      }
    }
}
