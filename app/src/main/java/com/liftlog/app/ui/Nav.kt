package com.liftlog.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

sealed interface Screen {
    data object Tabs : Screen
    data object ActiveWorkout : Screen
    data object FinishWorkout : Screen
    class ExercisePicker(val title: String = "Add Exercise", val multi: Boolean = true, val onPick: (List<String>) -> Unit) : Screen
    class CreateExercise(val onCreated: (String) -> Unit) : Screen
    data class RoutineEditor(val routineId: String?, val folderId: String? = null, val presetExercises: List<String> = emptyList()) : Screen
    data class WorkoutDetail(val id: String, val justFinished: Boolean = false) : Screen
    data class WorkoutEdit(val id: String) : Screen
    data class ExerciseDetail(val id: String) : Screen
    data object ExerciseLibrary : Screen
    data object Statistics : Screen
    data object MuscleSets : Screen
    data object MuscleDistribution : Screen
    data object MuscleBody : Screen
    data object MainExercises : Screen
    data object MonthlyReport : Screen
    data object Calendar : Screen
    data object Measurements : Screen
    data object Coach : Screen
    data object Settings : Screen
    data object Tools : Screen
    data object EditProfile : Screen
    data object History : Screen
    data object HealthImport : Screen
}

class Navigator {
    val stack = mutableStateListOf<Screen>(Screen.Tabs)
    var tab by mutableIntStateOf(0)
    /** Per-screen state that survives while the screen is covered by another one. */
    private val stores = java.util.IdentityHashMap<Screen, MutableMap<String, Any?>>()

    val current: Screen get() = stack.last()
    /** Direction of the last move, so page transitions slide the right way. */
    var forward = true
        private set

    fun storeFor(s: Screen): MutableMap<String, Any?> = stores.getOrPut(s) { HashMap() }

    private fun removeTop() { stores.remove(stack.removeAt(stack.lastIndex)) }

    fun push(s: Screen) { forward = true; stack.add(s) }
    fun pop() { if (stack.size > 1) { forward = false; removeTop() } }
    fun replace(s: Screen) { forward = true; if (stack.size > 1) { removeTop(); stack.add(s) } else stack.add(s) }
    fun popToRoot() { if (stack.size > 1) forward = false; while (stack.size > 1) removeTop() }
    fun popWhile(pred: (Screen) -> Boolean) { while (stack.size > 1 && pred(stack.last())) { forward = false; removeTop() } }
    /** Closes [me] only if it is still the page on top (a page sliding away must not close another one). */
    fun popSelf(me: Screen?) { if (me == null || current === me) pop() }
}

val LocalNav = staticCompositionLocalOf<Navigator> { error("No navigator") }
/** The page a composable belongs to. */
val LocalScreen = staticCompositionLocalOf<Screen?> { null }
val LocalScreenStore = staticCompositionLocalOf<MutableMap<String, Any?>> { HashMap() }

/** Like remember, but the value lives as long as the screen is on the back stack. */
@androidx.compose.runtime.Composable
@Suppress("UNCHECKED_CAST")
fun <T> retain(key: String, init: () -> T): T = LocalScreenStore.current.getOrPut(key) { init() } as T
