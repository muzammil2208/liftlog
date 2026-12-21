package com.liftlog.app.data

import java.util.Calendar
import kotlin.math.max
import kotlin.math.roundToInt

/* ---------------- units & formatting ---------------- */

object Units {
    const val LB_PER_KG = 2.2046226218
    const val MI_PER_KM = 0.621371

    fun toDisplay(kg: Double, u: WeightUnit) = if (u == WeightUnit.LBS) kg * LB_PER_KG else kg
    fun fromDisplay(v: Double, u: WeightUnit) = if (u == WeightUnit.LBS) v / LB_PER_KG else v
    fun distToDisplay(km: Double, u: DistanceUnit) = if (u == DistanceUnit.MI) km * MI_PER_KM else km
    fun distFromDisplay(v: Double, u: DistanceUnit) = if (u == DistanceUnit.MI) v / MI_PER_KM else v
}

object Fmt {
    fun num(v: Double, maxDecimals: Int = 2): String {
        val r = Math.round(v * 100.0) / 100.0
        if (r == r.toLong().toDouble()) return r.toLong().toString()
        val s = "%.${maxDecimals}f".format(java.util.Locale.US, r)
        return s.trimEnd('0').trimEnd('.')
    }

    fun weight(kg: Double, u: WeightUnit) = num(Units.toDisplay(kg, u), 1)
    fun weightU(kg: Double, u: WeightUnit) = "${weight(kg, u)} ${u.label}"

    fun bigWeight(kg: Double, u: WeightUnit): String {
        val v = Units.toDisplay(kg, u)
        return "%,d %s".format(v.roundToInt(), u.label)
    }

    fun dist(km: Double, u: DistanceUnit) = num(Units.distToDisplay(km, u), 2)

    fun duration(ms: Long): String {
        val totalMin = (ms / 60000).toInt()
        val h = totalMin / 60
        val m = totalMin % 60
        return when {
            h > 0 && m > 0 -> "${h}h ${m}min"
            h > 0 -> "${h}h"
            else -> "${m}min"
        }
    }

    fun clock(sec: Int): String {
        val s = max(0, sec)
        val h = s / 3600
        val m = (s % 3600) / 60
        val ss = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, ss) else "%d:%02d".format(m, ss)
    }

    fun rest(sec: Int): String = when {
        sec <= 0 -> "Off"
        sec < 60 -> "${sec}s"
        sec % 60 == 0 -> "${sec / 60}min"
        else -> "${sec / 60}min ${sec % 60}s"
    }

    private val dateFull = java.text.SimpleDateFormat("EEEE, MMM d, yyyy", java.util.Locale.getDefault())
    private val dateShort = java.text.SimpleDateFormat("MMM d", java.util.Locale.getDefault())
    private val dateMed = java.text.SimpleDateFormat("MMM d, yyyy", java.util.Locale.getDefault())
    private val time = java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault())
    private val month = java.text.SimpleDateFormat("MMMM yyyy", java.util.Locale.getDefault())

    fun dateFull(ms: Long): String = dateFull.format(ms)
    fun dateShort(ms: Long): String = dateShort.format(ms)
    fun dateMed(ms: Long): String = dateMed.format(ms)
    fun time(ms: Long): String = time.format(ms)
    fun month(ms: Long): String = month.format(ms)

    fun relative(ms: Long): String {
        val diff = System.currentTimeMillis() - ms
        val days = diff / 86_400_000L
        return when {
            diff < 3_600_000L -> "${max(1, diff / 60000)} min ago"
            diff < 86_400_000L -> "${diff / 3_600_000L}h ago"
            days == 1L -> "Yesterday"
            days < 7 -> "$days days ago"
            days < 365 -> dateShort(ms)
            else -> dateMed(ms)
        }
    }
}

/* ---------------- calculations ---------------- */

val Workout.durationMs: Long get() = ((endMs ?: System.currentTimeMillis()) - startMs).coerceAtLeast(0)

fun setVolumeKg(s: WorkoutSet, type: ExerciseType): Double = when (type) {
    ExerciseType.WEIGHT_REPS, ExerciseType.WEIGHTED_BODYWEIGHT -> (s.weightKg ?: 0.0) * (s.reps ?: 0)
    else -> 0.0
}

fun oneRepMax(weightKg: Double, reps: Int): Double = when {
    reps <= 0 || weightKg <= 0 -> 0.0
    reps == 1 -> weightKg
    else -> weightKg * (1 + reps / 30.0)
}

class Lookup(private val custom: Map<String, Exercise>) {
    operator fun get(id: String): Exercise =
        ExerciseLibrary.byId[id] ?: custom[id]
        ?: Exercise(id, id.replace('_', ' ').replaceFirstChar { it.uppercase() }, Equipment.OTHER, Muscle.OTHER)

    fun type(id: String) = get(id).type
}

private object LookupCache {
    private var key: List<Exercise>? = null
    private var value: Lookup? = null
    @Synchronized fun get(custom: List<Exercise>): Lookup {
        if (key !== custom || value == null) { value = Lookup(custom.associateBy { it.id }); key = custom }
        return value!!
    }
}

/** Exercise lookup; rebuilt only when the custom exercises change. */
fun AppData.lookup(): Lookup = LookupCache.get(customExercises)

/**
 * PRs per saved workout, worked out at most once for each version of the data.
 * Scrolling a list of workout cards used to redo this for every card that came into view.
 */
private object PrCache {
    private var workouts: List<Workout>? = null
    private var custom: List<Exercise>? = null
    private val byId = HashMap<String, List<PrHit>>()
    @Synchronized fun get(d: AppData, w: Workout): List<PrHit> {
        if (workouts !== d.workouts || custom !== d.customExercises) { byId.clear(); workouts = d.workouts; custom = d.customExercises }
        return byId.getOrPut(w.id) { workoutPrs(w, d.workouts, d.lookup()) }
    }
}

/** Cached PRs of a saved workout (falls back to a fresh count for one that isn't saved yet). */
fun AppData.prsOf(w: Workout): List<PrHit> =
    if (workouts.any { it === w }) PrCache.get(this, w) else workoutPrs(w, workouts, lookup())

fun Workout.completedSets(): List<Pair<WorkoutExercise, WorkoutSet>> =
    exercises.flatMap { we -> we.sets.filter { it.completed }.map { we to it } }

fun Workout.volumeKg(lk: Lookup): Double =
    exercises.sumOf { we -> val t = lk.type(we.exerciseId); we.sets.filter { it.completed }.sumOf { setVolumeKg(it, t) } }

fun Workout.totalReps(): Int = completedSets().sumOf { it.second.reps ?: 0 }

fun Workout.setCount(): Int = completedSets().size

/* ---------------- personal records ---------------- */

enum class PrKind(val label: String) {
    HEAVIEST("Heaviest weight"), ONE_RM("Best 1RM"), SET_VOLUME("Best set volume"),
    REPS("Most reps"), DURATION("Longest duration"), DISTANCE("Longest distance")
}

data class ExerciseRecords(
    val heaviestKg: Double = 0.0,
    val best1rm: Double = 0.0,
    val bestSetVolume: Double = 0.0,
    val mostReps: Int = 0,
    val longestSec: Int = 0,
    val longestKm: Double = 0.0,
    /** reps -> best weight lifted for exactly that many reps */
    val bestByReps: Map<Int, Double> = emptyMap(),
)

fun recordsFrom(sets: Sequence<WorkoutSet>, type: ExerciseType): ExerciseRecords {
    var r = ExerciseRecords()
    val byReps = HashMap<Int, Double>()
    for (s in sets) {
        if (!s.completed || s.type == SetType.WARMUP) continue
        val w = s.weightKg ?: 0.0
        val reps = s.reps ?: 0
        r = r.copy(
            heaviestKg = if (type.hasWeight && type != ExerciseType.ASSISTED_BODYWEIGHT && reps > 0 || type == ExerciseType.WEIGHT_DISTANCE) max(r.heaviestKg, w) else r.heaviestKg,
            best1rm = if (type == ExerciseType.WEIGHT_REPS || type == ExerciseType.WEIGHTED_BODYWEIGHT) max(r.best1rm, oneRepMax(w, reps)) else r.best1rm,
            bestSetVolume = max(r.bestSetVolume, setVolumeKg(s, type)),
            mostReps = if (type.hasReps) max(r.mostReps, reps) else r.mostReps,
            longestSec = max(r.longestSec, s.durationSec ?: 0),
            longestKm = max(r.longestKm, s.distanceKm ?: 0.0),
        )
        if (type.hasWeight && type.hasReps && reps in 1..20 && w > 0) {
            byReps[reps] = max(byReps[reps] ?: 0.0, w)
        }
    }
    return r.copy(bestByReps = byReps)
}

fun exerciseRecords(exerciseId: String, workouts: List<Workout>, type: ExerciseType, beforeMs: Long = Long.MAX_VALUE) =
    recordsFrom(
        workouts.asSequence().filter { it.startMs < beforeMs }
            .flatMap { w -> w.exercises.asSequence().filter { it.exerciseId == exerciseId }.flatMap { it.sets.asSequence() } },
        type
    )

data class PrHit(val exerciseId: String, val setId: String, val kind: PrKind, val value: Double)

/** PRs a single set would set against existing records. */
fun prsForSet(s: WorkoutSet, type: ExerciseType, rec: ExerciseRecords): List<PrKind> {
    if (!s.completed || s.type == SetType.WARMUP) return emptyList()
    val out = mutableListOf<PrKind>()
    val w = s.weightKg ?: 0.0
    val reps = s.reps ?: 0
    val hasHistory = rec != ExerciseRecords()
    if (!hasHistory) return emptyList()
    when (type) {
        ExerciseType.WEIGHT_REPS, ExerciseType.WEIGHTED_BODYWEIGHT -> {
            if (reps > 0 && w > rec.heaviestKg && rec.heaviestKg > 0) out += PrKind.HEAVIEST
            if (oneRepMax(w, reps) > rec.best1rm && rec.best1rm > 0) out += PrKind.ONE_RM
            if (setVolumeKg(s, type) > rec.bestSetVolume && rec.bestSetVolume > 0) out += PrKind.SET_VOLUME
        }
        ExerciseType.REPS_ONLY, ExerciseType.ASSISTED_BODYWEIGHT -> if (reps > rec.mostReps && rec.mostReps > 0) out += PrKind.REPS
        ExerciseType.DURATION -> if ((s.durationSec ?: 0) > rec.longestSec && rec.longestSec > 0) out += PrKind.DURATION
        ExerciseType.DISTANCE_DURATION -> if ((s.distanceKm ?: 0.0) > rec.longestKm && rec.longestKm > 0) out += PrKind.DISTANCE
        ExerciseType.WEIGHT_DISTANCE -> if (w > rec.heaviestKg && rec.heaviestKg > 0) out += PrKind.HEAVIEST
    }
    return out
}

/** All PRs set in [w], compared with every workout before it. Each kind counted once per exercise (best set). */
fun workoutPrs(w: Workout, all: List<Workout>, lk: Lookup): List<PrHit> {
    val hits = mutableListOf<PrHit>()
    val prior = all.filter { it.id != w.id && it.startMs < w.startMs }
    for (we in w.exercises) {
        val type = lk.type(we.exerciseId)
        var rec = exerciseRecords(we.exerciseId, prior, type)
        val bestPerKind = HashMap<PrKind, PrHit>()
        for (s in we.sets) {
            val kinds = prsForSet(s, type, rec)
            for (k in kinds) {
                val value = when (k) {
                    PrKind.HEAVIEST -> s.weightKg ?: 0.0
                    PrKind.ONE_RM -> oneRepMax(s.weightKg ?: 0.0, s.reps ?: 0)
                    PrKind.SET_VOLUME -> setVolumeKg(s, type)
                    PrKind.REPS -> (s.reps ?: 0).toDouble()
                    PrKind.DURATION -> (s.durationSec ?: 0).toDouble()
                    PrKind.DISTANCE -> s.distanceKm ?: 0.0
                }
                bestPerKind[k] = PrHit(we.exerciseId, s.id, k, value)
            }
            rec = recordsFrom(sequenceOf(s), type).let { n ->
                rec.copy(
                    heaviestKg = max(rec.heaviestKg, n.heaviestKg), best1rm = max(rec.best1rm, n.best1rm),
                    bestSetVolume = max(rec.bestSetVolume, n.bestSetVolume), mostReps = max(rec.mostReps, n.mostReps),
                    longestSec = max(rec.longestSec, n.longestSec), longestKm = max(rec.longestKm, n.longestKm),
                )
            }
        }
        hits += bestPerKind.values
    }
    return hits
}

/* ---------------- previous values ---------------- */

fun previousSets(exerciseId: String, workouts: List<Workout>, routineId: String?, mode: PreviousMode, excludeId: String? = null): List<WorkoutSet> {
    val sorted = workouts.asSequence().filter { it.id != excludeId }.sortedByDescending { it.startMs }
    val candidates = if (mode == PreviousMode.SAME_ROUTINE && routineId != null) sorted.filter { it.routineId == routineId } else sorted
    for (w in candidates) {
        val we = w.exercises.firstOrNull { it.exerciseId == exerciseId } ?: continue
        val done = we.sets.filter { it.completed }
        if (done.isNotEmpty()) return done
    }
    return emptyList()
}

/* ---------------- time buckets ---------------- */

object Cal {
    fun startOfDay(ms: Long): Long = Calendar.getInstance().apply {
        timeInMillis = ms; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun startOfWeek(ms: Long, firstDay: Int): Long = Calendar.getInstance().apply {
        this.firstDayOfWeek = firstDay
        timeInMillis = startOfDay(ms)
        while (get(Calendar.DAY_OF_WEEK) != firstDay) add(Calendar.DAY_OF_MONTH, -1)
    }.timeInMillis

    fun startOfMonth(ms: Long): Long = Calendar.getInstance().apply {
        timeInMillis = startOfDay(ms); set(Calendar.DAY_OF_MONTH, 1)
    }.timeInMillis

    fun addDays(ms: Long, d: Int): Long = Calendar.getInstance().apply { timeInMillis = ms; add(Calendar.DAY_OF_MONTH, d) }.timeInMillis
    fun addMonths(ms: Long, m: Int): Long = Calendar.getInstance().apply { timeInMillis = ms; add(Calendar.MONTH, m) }.timeInMillis
    fun addWeeks(ms: Long, w: Int) = addDays(ms, 7 * w)

    fun dayOfWeekLetters(firstDay: Int): List<String> {
        val all = listOf("S", "M", "T", "W", "T", "F", "S") // Calendar.SUNDAY = 1
        return (0 until 7).map { all[(firstDay - 1 + it) % 7] }
    }
}

enum class Metric(val label: String) { DURATION("Duration"), VOLUME("Volume"), REPS("Reps"), SETS("Sets"), WORKOUTS("Workouts") }

fun metricValue(w: Workout, m: Metric, lk: Lookup): Double = when (m) {
    Metric.DURATION -> w.durationMs / 60000.0
    Metric.VOLUME -> w.volumeKg(lk)
    Metric.REPS -> w.totalReps().toDouble()
    Metric.SETS -> w.setCount().toDouble()
    Metric.WORKOUTS -> 1.0
}

data class Bucket(val startMs: Long, val value: Double)

fun weeklyBuckets(workouts: List<Workout>, weeks: Int, metric: Metric, lk: Lookup, firstDay: Int, now: Long = System.currentTimeMillis()): List<Bucket> {
    val thisWeek = Cal.startOfWeek(now, firstDay)
    val starts = (weeks - 1 downTo 0).map { Cal.addWeeks(thisWeek, -it) }
    val sums = DoubleArray(weeks)
    for (w in workouts) {
        val ws = Cal.startOfWeek(w.startMs, firstDay)
        val idx = starts.indexOf(ws)
        if (idx >= 0) sums[idx] += metricValue(w, metric, lk)
    }
    return starts.mapIndexed { i, s -> Bucket(s, sums[i]) }
}

fun monthlyBuckets(workouts: List<Workout>, months: Int, metric: Metric, lk: Lookup, now: Long = System.currentTimeMillis()): List<Bucket> {
    val thisMonth = Cal.startOfMonth(now)
    val starts = (months - 1 downTo 0).map { Cal.addMonths(thisMonth, -it) }
    val sums = DoubleArray(months)
    for (w in workouts) {
        val idx = starts.indexOf(Cal.startOfMonth(w.startMs))
        if (idx >= 0) sums[idx] += metricValue(w, metric, lk)
    }
    return starts.mapIndexed { i, s -> Bucket(s, sums[i]) }
}

/** Consecutive weeks (ending this week, or last week if none yet this week) with at least one workout. */
fun weekStreak(workouts: List<Workout>, firstDay: Int, now: Long = System.currentTimeMillis()): Int {
    val weeks = workouts.map { Cal.startOfWeek(it.startMs, firstDay) }.toHashSet()
    var cur = Cal.startOfWeek(now, firstDay)
    if (cur !in weeks) cur = Cal.addWeeks(cur, -1)
    var n = 0
    while (cur in weeks) { n++; cur = Cal.addWeeks(cur, -1) }
    return n
}

fun dayStreak(workouts: List<Workout>, now: Long = System.currentTimeMillis()): Int {
    val days = workouts.map { Cal.startOfDay(it.startMs) }.toHashSet()
    var cur = Cal.startOfDay(now)
    if (cur !in days) cur = Cal.addDays(cur, -1)
    var n = 0
    while (cur in days) { n++; cur = Cal.addDays(cur, -1) }
    return n
}

/* ---------------- muscles ---------------- */

/** Weighted set counts per muscle: primary = 1, secondary = 0.5. Warm-ups excluded. */
fun muscleSets(workouts: List<Workout>, lk: Lookup, includeSecondary: Boolean = true): Map<Muscle, Double> {
    val m = HashMap<Muscle, Double>()
    for (w in workouts) for (we in w.exercises) {
        val ex = lk[we.exerciseId]
        val n = we.sets.count { it.completed && it.type != SetType.WARMUP }
        if (n == 0) continue
        m[ex.primary] = (m[ex.primary] ?: 0.0) + n
        if (includeSecondary) for (s in ex.secondary) m[s] = (m[s] ?: 0.0) + n * 0.5
    }
    return m
}

fun groupSets(workouts: List<Workout>, lk: Lookup): Map<MuscleGroup, Double> {
    val out = MuscleGroup.entries.associateWith { 0.0 }.toMutableMap()
    for ((muscle, v) in muscleSets(workouts, lk)) {
        val g = MuscleGroup.of(muscle) ?: continue
        out[g] = out.getValue(g) + v
    }
    return out
}

fun inRange(workouts: List<Workout>, fromMs: Long, toMs: Long = Long.MAX_VALUE) = workouts.filter { it.startMs in fromMs until toMs }

/* ---------------- effort & calories ---------------- */

/** Effort out of 10: the rating given when finishing, else the average RPE of the working sets. */
fun Workout.effortScore(): Int? = effort ?: completedSets().mapNotNull { it.second.rpe }.takeIf { it.isNotEmpty() }?.average()?.let { Math.round(it).toInt() }

/** Latest logged body weight, or a typical adult weight when none is logged. */
fun AppData.bodyWeightKg(): Double = measurements.firstOrNull { MeasureField.BODY_WEIGHT in it.values }?.values?.get(MeasureField.BODY_WEIGHT) ?: 75.0

/**
 * Calories measured by the recording app, or a rough estimate: MET x body weight x hours. Strength work uses MET 4.5 (scaled a little by
 * effort when rated); cardio exercises use their own METs, weighted by the time spent on them.
 */
fun Workout.estimatedKcal(d: AppData): Int {
    kcal?.let { return it }
    val lk = d.lookup()
    val hours = durationMs / 3_600_000.0
    if (hours <= 0) return 0
    val cardio = exercises.filter { lk[it.exerciseId].primary == Muscle.CARDIO }
    val cardioSec = cardio.sumOf { we -> we.sets.sumOf { it.durationSec ?: 0 } }
    fun met(name: String) = when {
        "run" in name || "treadmill" in name -> 9.0
        "cycl" in name || "bike" in name -> 7.5
        "row" in name -> 7.0
        "swim" in name -> 8.0
        "jump rope" in name || "hiit" in name || "burpee" in name -> 10.0
        "walk" in name -> 3.5
        else -> 6.0
    }
    val cardioMet = if (cardio.isEmpty()) 0.0 else cardio.map { met(lk[it.exerciseId].name.lowercase()) }.average()
    val cardioHours = minOf(cardioSec / 3600.0, hours)
    val strengthMet = 4.5 * (effortScore()?.let { 0.8 + it / 25.0 } ?: 1.0)
    val strengthHours = if (exercises.all { lk[it.exerciseId].primary == Muscle.CARDIO }) 0.0 else hours - cardioHours
    val onlyCardioHours = if (strengthHours == 0.0) hours else cardioHours
    return ((strengthMet * strengthHours + cardioMet * onlyCardioHours) * d.bodyWeightKg()).toInt()
}

fun Workout.isCardio(lk: Lookup): Boolean = exercises.isNotEmpty() && exercises.all { lk[it.exerciseId].primary == Muscle.CARDIO }

fun Workout.distanceKm(): Double = exercises.sumOf { we -> we.sets.sumOf { it.distanceKm ?: 0.0 } }

/** Minutes per km or mile, like "9:42 /km". */
fun Fmt.pace(ms: Long, km: Double, u: DistanceUnit): String = clock((ms / 1000 / Units.distToDisplay(km, u)).toInt()) + " /" + u.label

fun Fmt.durationSec(ms: Long): String {
    val s = (ms / 1000).toInt()
    val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return when { h > 0 -> "${h}h ${m}m"; m > 0 -> "${m}m ${sec}s"; else -> "${sec}s" }
}
