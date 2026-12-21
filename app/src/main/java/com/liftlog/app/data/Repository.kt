package com.liftlog.app.data

import android.content.Context
import com.liftlog.app.integrations.HealthSync
import com.liftlog.app.integrations.HeartRateMonitor
import com.liftlog.app.service.WorkoutService
import com.liftlog.app.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Calendar

object Repository {
    val json = Json { ignoreUnknownKeys = true; encodeDefaults = false; prettyPrint = false }

    private val _state = MutableStateFlow(AppData())
    val state: StateFlow<AppData> = _state.asStateFlow()
    val data: AppData get() = _state.value

    private lateinit var appContext: Context
    private lateinit var file: File
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var saveJob: Job? = null
    @Volatile private var loaded = false

    @Synchronized
    fun init(context: Context) {
        if (loaded) return
        appContext = context.applicationContext
        file = File(appContext.filesDir, "liftlog.json")
        _state.value = try {
            if (file.exists()) json.decodeFromString(AppData.serializer(), file.readText()) else AppData()
        } catch (e: Exception) {
            File(appContext.filesDir, "liftlog.corrupt.${System.currentTimeMillis()}.json").also { file.copyTo(it, true) }
            AppData()
        }
        loaded = true
    }

    fun update(fn: (AppData) -> AppData) {
        val old = _state.value
        _state.update(fn)
        val new = _state.value
        if (old === new) return
        scheduleSave()
        WidgetUpdater.onDataChanged(appContext, old, new)
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = scope.launch { delay(300); saveNow() }
    }

    @Synchronized
    fun saveNow() {
        if (!loaded) return
        val tmp = File(file.parentFile, "liftlog.json.tmp")
        tmp.writeText(json.encodeToString(AppData.serializer(), _state.value))
        if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
    }

    fun exportJson(): String = json.encodeToString(AppData.serializer(), _state.value.copy(active = null))

    fun importJson(text: String) {
        val d = json.decodeFromString(AppData.serializer(), text)
        update { d.copy(active = it.active) }
    }

    /* ------------------------------------------------------------------ */
    /* Active workout                                                      */
    /* ------------------------------------------------------------------ */

    private fun defaultName(ms: Long): String = when (Calendar.getInstance().apply { timeInMillis = ms }.get(Calendar.HOUR_OF_DAY)) {
        in 5..11 -> "Morning Workout"
        in 12..16 -> "Afternoon Workout"
        in 17..21 -> "Evening Workout"
        else -> "Night Workout"
    }

    fun startEmptyWorkout() = startWorkout(Workout(name = defaultName(System.currentTimeMillis()), startMs = System.currentTimeMillis()))

    fun startRoutine(routineId: String) {
        val d = data
        val r = d.routines.firstOrNull { it.id == routineId } ?: return
        val exercises = r.exercises.map { we ->
            val fresh = we.copy(id = newId(), sets = we.sets.map { it.copy(id = newId(), completed = false) })
            if (r.autoProgression) progressed(fresh, r.id, d) else fresh
        }
        startWorkout(Workout(name = r.name, startMs = System.currentTimeMillis(), exercises = exercises, routineId = r.id, notes = ""))
    }

    fun repeatWorkout(workoutId: String) {
        val w = data.workouts.firstOrNull { it.id == workoutId } ?: return
        startWorkout(
            Workout(
                name = w.name, startMs = System.currentTimeMillis(), routineId = w.routineId,
                exercises = w.exercises.map { we -> we.copy(id = newId(), sets = we.sets.map { it.copy(id = newId(), completed = false) }) }
            )
        )
    }

    private fun startWorkout(w: Workout) {
        if (data.active != null) return
        update { it.copy(active = ActiveWorkout(w)) }
        WorkoutService.start(appContext)
        HeartRateMonitor.connect(appContext)
        HeartRateMonitor.startSession()
    }

    /** Double progression: hit the top of the rep range on every working set last time -> add weight. */
    private fun progressed(we: WorkoutExercise, routineId: String, d: AppData): WorkoutExercise {
        val min = we.repMin ?: return we
        val max = we.repMax ?: return we
        val ex = d.lookup()[we.exerciseId]
        if (!ex.type.hasReps) return we
        val prev = previousSets(we.exerciseId, d.workouts, routineId, PreviousMode.SAME_ROUTINE)
            .ifEmpty { previousSets(we.exerciseId, d.workouts, null, PreviousMode.ANY) }
            .filter { it.type != SetType.WARMUP }
        if (prev.isEmpty()) return we
        val lastWeight = prev.maxOf { it.weightKg ?: 0.0 }
        val allTop = prev.all { (it.reps ?: 0) >= max }
        val inc = when (ex.equipment) {
            Equipment.DUMBBELL -> 2.0
            Equipment.MACHINE -> 5.0
            Equipment.BARBELL, Equipment.SMITH, Equipment.CABLE, Equipment.PLATE, Equipment.KETTLEBELL -> 2.5
            else -> 0.0
        }
        val canAddWeight = ex.type.hasWeight && ex.type != ExerciseType.ASSISTED_BODYWEIGHT && inc > 0
        val newWeight = if (allTop && canAddWeight) lastWeight + inc else lastWeight
        val newReps = if (allTop && canAddWeight) min else (prev.minOf { it.reps ?: min } + 1).coerceIn(min, max)
        return we.copy(sets = we.sets.map { s ->
            if (s.type == SetType.WARMUP) s
            else s.copy(weightKg = if (ex.type.hasWeight && newWeight > 0) newWeight else s.weightKg, reps = newReps)
        })
    }

    fun updateActiveWorkout(fn: (Workout) -> Workout) = update { d ->
        val a = d.active ?: return@update d
        d.copy(active = a.copy(workout = fn(a.workout)))
    }

    fun updateActive(fn: (ActiveWorkout) -> ActiveWorkout) = update { d -> d.active?.let { d.copy(active = fn(it)) } ?: d }

    private fun Workout.mapEx(weId: String, fn: (WorkoutExercise) -> WorkoutExercise) =
        copy(exercises = exercises.map { if (it.id == weId) fn(it) else it })

    private fun WorkoutExercise.mapSet(setId: String, fn: (WorkoutSet) -> WorkoutSet) =
        copy(sets = sets.map { if (it.id == setId) fn(it) else it })

    fun updateSet(weId: String, setId: String, fn: (WorkoutSet) -> WorkoutSet) =
        updateActiveWorkout { w -> w.mapEx(weId) { it.mapSet(setId, fn) } }

    /**
     * Toggles completion. When completing, empty fields are filled from the previous workout
     * (the grey placeholder values), the rest timer starts, and any new PRs are returned.
     */
    fun toggleSetComplete(weId: String, setId: String): List<PrKind> {
        val d = data
        val a = d.active ?: return emptyList()
        val we = a.workout.exercises.firstOrNull { it.id == weId } ?: return emptyList()
        val idx = we.sets.indexOfFirst { it.id == setId }
        if (idx < 0) return emptyList()
        val set = we.sets[idx]
        val lk = d.lookup()
        val type = lk.type(we.exerciseId)
        if (set.completed) {
            updateSet(weId, setId) { it.copy(completed = false) }
            return emptyList()
        }
        val prev = previousSets(we.exerciseId, d.workouts, a.workout.routineId, d.settings.previousMode).getOrNull(idx)
        var filled = set.copy(
            completed = true,
            weightKg = set.weightKg ?: if (type.hasWeight) prev?.weightKg else null,
            reps = set.reps ?: if (type.hasReps) prev?.reps else null,
            durationSec = set.durationSec ?: if (type.hasDuration) prev?.durationSec else null,
            distanceKm = set.distanceKm ?: if (type.hasDistance) prev?.distanceKm else null,
        )
        if (type.hasReps && filled.reps == null) filled = filled.copy(reps = 0)
        if (type == ExerciseType.WEIGHT_REPS && filled.weightKg == null) filled = filled.copy(weightKg = 0.0)
        // PR check against history + earlier sets in this workout
        val records = recordsFrom(
            d.workouts.asSequence().flatMap { w -> w.exercises.asSequence().filter { it.exerciseId == we.exerciseId }.flatMap { it.sets.asSequence() } } +
                a.workout.exercises.asSequence().filter { it.exerciseId == we.exerciseId }.flatMap { it.sets.asSequence() }.filter { it.completed && it.id != setId },
            type
        )
        val prs = prsForSet(filled, type, records)
        update { dd ->
            val act = dd.active ?: return@update dd
            val w = act.workout.mapEx(weId) { it.mapSet(setId) { filled } }
            // rest timer: in a superset only rest after the last exercise of the group
            val group = we.supersetGroup
            val lastInGroup = group == null || w.exercises.lastOrNull { it.supersetGroup == group }?.id == weId
            val rest = we.restSec ?: dd.settings.defaultRestSec
            if (rest > 0 && lastInGroup && filled.type != SetType.WARMUP || rest > 0 && lastInGroup && filled.type == SetType.WARMUP) {
                dd.copy(active = act.copy(workout = w, restEndMs = System.currentTimeMillis() + rest * 1000L, restTotalSec = rest))
            } else dd.copy(active = act.copy(workout = w))
        }
        return if (d.settings.livePrNotification) prs else emptyList()
    }

    fun addSet(weId: String) = updateActiveWorkout { w -> w.mapEx(weId) { it.withAddedSet() } }

    fun removeSet(weId: String, setId: String) = updateActiveWorkout { w -> w.mapEx(weId) { we -> we.copy(sets = we.sets.filterNot { it.id == setId }) } }

    fun setSetType(weId: String, setId: String, t: SetType) = updateSet(weId, setId) { it.copy(type = t) }

    fun addExercisesToActive(ids: List<String>) = updateActiveWorkout { w ->
        w.copy(exercises = w.exercises + ids.map { newExerciseEntry(it) })
    }

    fun newExerciseEntry(exId: String): WorkoutExercise {
        val d = data
        val prevCount = previousSets(exId, d.workouts, null, PreviousMode.ANY).size
        val n = if (prevCount > 0) prevCount else 1
        return WorkoutExercise(exerciseId = exId, sets = List(n) { WorkoutSet() })
    }

    fun startRest(sec: Int) = updateActive { it.copy(restEndMs = System.currentTimeMillis() + sec * 1000L, restTotalSec = sec) }

    fun adjustRest(deltaSec: Int) = updateActive { a ->
        val end = a.restEndMs ?: return@updateActive a
        val newEnd = end + deltaSec * 1000L
        if (newEnd <= System.currentTimeMillis()) a.copy(restEndMs = null)
        else a.copy(restEndMs = newEnd, restTotalSec = (a.restTotalSec + deltaSec).coerceAtLeast(1))
    }

    fun skipRest() = updateActive { it.copy(restEndMs = null) }

    fun startStopwatch(weId: String, setId: String) = updateActive { it.copy(stopwatchSetId = setId, stopwatchStartMs = System.currentTimeMillis()) }

    fun stopStopwatch(weId: String) {
        val a = data.active ?: return
        val setId = a.stopwatchSetId ?: return
        val start = a.stopwatchStartMs ?: return
        val sec = ((System.currentTimeMillis() - start) / 1000).toInt()
        update { d ->
            val act = d.active ?: return@update d
            d.copy(active = act.copy(stopwatchSetId = null, stopwatchStartMs = null,
                workout = act.workout.mapEx(weId) { it.mapSet(setId) { s -> s.copy(durationSec = (s.durationSec ?: 0) + sec) } }))
        }
    }

    fun discardWorkout() {
        HeartRateMonitor.endSession()
        update { it.copy(active = null) }
        WorkoutService.stop(appContext)
    }

    /** Saves the active workout. Returns the saved workout id, or null if nothing was logged. */
    fun finishWorkout(name: String, notes: String, updateRoutine: Boolean, effort: Int? = null): String? {
        val a = data.active ?: return null
        val cleaned = a.workout.exercises
            .map { we -> we.copy(sets = we.sets.filter { it.completed }) }
            .filter { it.sets.isNotEmpty() }
        if (cleaned.isEmpty()) return null
        val hr = HeartRateMonitor.endSession()
        val w = a.workout.copy(
            name = name.ifBlank { a.workout.name }, notes = notes, endMs = System.currentTimeMillis(), exercises = cleaned, effort = effort,
            avgHr = hr.takeIf { it.isNotEmpty() }?.map { it.second }?.average()?.toInt(), maxHr = hr.maxOfOrNull { it.second },
        )
        update { d ->
            var routines = d.routines
            if (updateRoutine && w.routineId != null) {
                routines = routines.map { r ->
                    if (r.id != w.routineId) r else r.copy(exercises = a.workout.exercises.map { we ->
                        val old = r.exercises.firstOrNull { it.exerciseId == we.exerciseId }
                        we.copy(id = newId(), repMin = old?.repMin ?: we.repMin, repMax = old?.repMax ?: we.repMax,
                            sets = we.sets.map { it.copy(id = newId(), completed = false) })
                    })
                }
            }
            d.copy(active = null, workouts = (d.workouts + w).sortedByDescending { it.startMs }, routines = routines)
        }
        WorkoutService.stop(appContext)
        saveNow()
        if (data.settings.healthConnectSync) scope.launch { runCatching { HealthSync.writeWorkout(appContext, w, hr) } }
        return w.id
    }

    /* ------------------------------------------------------------------ */
    /* Saved workouts                                                      */
    /* ------------------------------------------------------------------ */

    fun saveWorkout(w: Workout) {
        update { d -> d.copy(workouts = (d.workouts.filterNot { it.id == w.id } + w).sortedByDescending { it.startMs }) }
        // Imported sessions already live in Health Connect; writing them back would duplicate them.
        if (data.settings.healthConnectSync && w.externalId == null) scope.launch { runCatching { HealthSync.writeWorkout(appContext, w) } }
    }

    fun deleteWorkout(id: String) {
        val w = data.workouts.firstOrNull { it.id == id } ?: return
        update { d ->
            d.copy(
                workouts = d.workouts.filterNot { it.id == id },
                skippedSessions = if (w.externalId != null) d.skippedSessions + SkippedSession(w.startMs, w.endMs ?: w.startMs) else d.skippedSessions,
            )
        }
        if (data.settings.healthConnectSync && w.externalId == null) scope.launch { HealthSync.deleteWorkout(appContext, id) }
    }

    /** Adds sessions imported from Health Connect; returns the ids that were new. */
    fun addImported(list: List<Workout>): List<String> {
        update { d ->
            val known = d.workouts.mapNotNull { it.externalId }.toHashSet()
            val fresh = list.filter { it.externalId !in known }
            if (fresh.isEmpty()) d else d.copy(workouts = (d.workouts + fresh).sortedByDescending { it.startMs })
        }
        val ids = data.workouts.mapTo(HashSet()) { it.id }
        return list.map { it.id }.filter { it in ids }
    }

    fun fillImported(id: String, fn: (Workout) -> Workout) = update { d -> d.copy(workouts = d.workouts.map { if (it.id == id) fn(it) else it }) }

    fun skipSessions(list: List<SkippedSession>) = update { d ->
        // Only the last month is ever offered, so older entries can go.
        val cutoff = System.currentTimeMillis() - 60 * 86_400_000L
        d.copy(skippedSessions = d.skippedSessions.filter { it.endMs > cutoff } + list)
    }

    fun saveWorkoutAsRoutine(id: String): String? {
        val w = data.workouts.firstOrNull { it.id == id } ?: return null
        val r = Routine(name = w.name, exercises = w.exercises.map { we -> we.copy(id = newId(), sets = we.sets.map { it.copy(id = newId(), completed = false) }) })
        update { it.copy(routines = it.routines + r) }
        return r.id
    }

    /* ------------------------------------------------------------------ */
    /* Routines & folders                                                  */
    /* ------------------------------------------------------------------ */

    fun saveRoutine(r: Routine) = update { d ->
        val exists = d.routines.any { it.id == r.id }
        d.copy(routines = if (exists) d.routines.map { if (it.id == r.id) r else it } else d.routines + r)
    }

    fun deleteRoutine(id: String) = update { d -> d.copy(routines = d.routines.filterNot { it.id == id }) }

    fun duplicateRoutine(id: String) = update { d ->
        val r = d.routines.firstOrNull { it.id == id } ?: return@update d
        d.copy(routines = d.routines + r.copy(id = newId(), name = r.name + " (copy)", createdMs = System.currentTimeMillis()))
    }

    fun moveRoutine(id: String, folderId: String?) = update { d -> d.copy(routines = d.routines.map { if (it.id == id) it.copy(folderId = folderId) else it }) }

    fun reorderRoutine(id: String, delta: Int) = update { d ->
        val list = d.routines.toMutableList()
        val i = list.indexOfFirst { it.id == id }
        val r = list[i]
        // swap with the neighbour in the same folder
        val sameFolder = list.indices.filter { list[it].folderId == r.folderId }
        val pos = sameFolder.indexOf(i)
        val target = sameFolder.getOrNull(pos + delta) ?: return@update d
        list[i] = list[target]; list[target] = r
        d.copy(routines = list)
    }

    fun addFolder(name: String) = update { it.copy(folders = it.folders + RoutineFolder(name = name)) }
    fun renameFolder(id: String, name: String) = update { d -> d.copy(folders = d.folders.map { if (it.id == id) it.copy(name = name) else it }) }
    fun toggleFolder(id: String) = update { d -> d.copy(folders = d.folders.map { if (it.id == id) it.copy(collapsed = !it.collapsed) else it }) }
    fun deleteFolder(id: String, deleteRoutines: Boolean) = update { d ->
        d.copy(
            folders = d.folders.filterNot { it.id == id },
            routines = if (deleteRoutines) d.routines.filterNot { it.folderId == id } else d.routines.map { if (it.folderId == id) it.copy(folderId = null) else it },
            program = d.program?.takeIf { it.folderId != id },
        )
    }

    /** The routine you'd most likely do next: the one after the last routine you performed in the same folder. */
    fun upNextRoutine(d: AppData = data): Routine? {
        if (d.routines.isEmpty()) return null
        val last = d.workouts.firstOrNull { w -> w.routineId != null && d.routines.any { it.id == w.routineId } }
            ?: return d.routines.firstOrNull { it.folderId == d.program?.folderId && d.program != null } ?: d.routines.first()
        val lastR = d.routines.first { it.id == last.routineId }
        val group = d.routines.filter { it.folderId == lastR.folderId }
        val i = group.indexOf(lastR)
        return group[(i + 1) % group.size]
    }

    /* ------------------------------------------------------------------ */
    /* Exercises, measurements, settings, program                          */
    /* ------------------------------------------------------------------ */

    fun addCustomExercise(e: Exercise) = update { it.copy(customExercises = it.customExercises + e) }
    fun deleteCustomExercise(id: String) = update { d -> d.copy(customExercises = d.customExercises.filterNot { it.id == id }) }
    fun setExerciseNotes(id: String, notes: String) = update { d -> d.copy(exerciseNotes = d.exerciseNotes + (id to notes)) }

    fun saveMeasurement(m: Measurement) = update { d ->
        d.copy(measurements = (d.measurements.filterNot { it.id == m.id } + m).sortedByDescending { it.dateMs })
    }
    fun deleteMeasurement(id: String) = update { d -> d.copy(measurements = d.measurements.filterNot { it.id == id }) }

    fun updateSettings(fn: (Settings) -> Settings) = update { it.copy(settings = fn(it.settings)) }
    fun updateProfile(fn: (Profile) -> Profile) = update { it.copy(profile = fn(it.profile)) }

    fun installProgram(p: Program, folder: RoutineFolder, routines: List<Routine>) = update { d ->
        // replace an existing coach program
        val old = d.program
        val keptRoutines = if (old != null) d.routines.filterNot { it.id in old.routineIds } else d.routines
        val keptFolders = if (old != null) d.folders.filterNot { it.id == old.folderId } else d.folders
        d.copy(program = p, folders = listOf(folder) + keptFolders, routines = routines + keptRoutines)
    }

    fun removeProgram() = update { d ->
        val p = d.program ?: return@update d
        d.copy(program = null, routines = d.routines.filterNot { it.id in p.routineIds }, folders = d.folders.filterNot { it.id == p.folderId })
    }

    fun mergeImported(workouts: List<Workout>, custom: List<Exercise>) = update { d ->
        val existingKeys = d.workouts.map { it.startMs to it.name }.toHashSet()
        val fresh = workouts.filter { (it.startMs to it.name) !in existingKeys }
        val newCustom = custom.filter { c -> d.customExercises.none { it.id == c.id } && ExerciseLibrary.byId[c.id] == null }
        d.copy(workouts = (d.workouts + fresh).sortedByDescending { it.startMs }, customExercises = d.customExercises + newCustom)
    }

    fun deleteAll() = update { AppData() }
}

fun WorkoutExercise.withAddedSet(): WorkoutExercise {
    val last = sets.lastOrNull()
    val s = WorkoutSet(type = if (last?.type == SetType.WARMUP) SetType.NORMAL else SetType.NORMAL,
        weightKg = last?.weightKg, reps = last?.reps, durationSec = last?.durationSec, distanceKm = last?.distanceKm)
    return copy(sets = sets + s)
}

/** Builds warm-up sets ahead of the working sets from a working weight. */
fun warmupSets(workingKg: Double, s: Settings): List<WorkoutSet> =
    s.warmupPercents.zip(s.warmupReps).map { (pct, reps) ->
        val raw = workingKg * pct / 100.0
        val rounded = (Math.round(raw / 2.5) * 2.5).coerceAtLeast(if (workingKg >= s.barWeightKg) s.barWeightKg else 0.0)
        WorkoutSet(type = SetType.WARMUP, weightKg = rounded, reps = reps)
    }

/** Plates per side for a barbell weight. Returns plate list and leftover that couldn't be loaded. */
fun platesPerSide(totalKg: Double, barKg: Double, plates: List<Double>): Pair<List<Double>, Double> {
    var perSide = (totalKg - barKg) / 2.0
    if (perSide <= 0) return emptyList<Double>() to 0.0
    val out = mutableListOf<Double>()
    for (p in plates.sortedDescending()) {
        while (perSide + 1e-9 >= p) { out += p; perSide -= p }
    }
    return out to perSide
}
