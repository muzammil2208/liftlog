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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import com.liftlog.app.data.Repository
import com.liftlog.app.integrations.HeartRateMonitor
import com.liftlog.app.service.WorkoutService
import com.liftlog.app.ui.LocalNav
import com.liftlog.app.ui.Navigator
import com.liftlog.app.ui.Screen
import com.liftlog.app.ui.screens.*
import com.liftlog.app.ui.theme.C
import com.liftlog.app.ui.theme.LiftLogTheme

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
      androidx.compose.runtime.key(System.identityHashCode(s)) {
      CompositionLocalProvider(com.liftlog.app.ui.LocalScreenStore provides nav.storeFor(s)) {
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
        }
      }
      }
    }
}
