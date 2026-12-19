package com.liftlog.app.data

import java.text.SimpleDateFormat
import java.util.Locale

/**
 * CSV export in a common workout-log layout, and import of CSV exports from other
 * trackers (columns are matched by header name, so Hevy and Strong-style exports work).
 */
object CsvIO {
    private val HEADER = listOf(
        "title", "start_time", "end_time", "description", "exercise_title", "superset_id", "exercise_notes",
        "set_index", "set_type", "weight_kg", "reps", "distance_km", "duration_seconds", "rpe"
    )
    private val outFmt = SimpleDateFormat("d MMM yyyy, HH:mm", Locale.US)

    private fun esc(s: String): String =
        if (s.any { it == ',' || it == '"' || it == '\n' }) "\"" + s.replace("\"", "\"\"") + "\"" else s

    fun export(d: AppData): String {
        val lk = d.lookup()
        val sb = StringBuilder(HEADER.joinToString(",")).append('\n')
        for (w in d.workouts.sortedBy { it.startMs }) for (we in w.exercises) {
            we.sets.forEachIndexed { i, s ->
                val row = listOf(
                    w.name, outFmt.format(w.startMs), outFmt.format(w.endMs ?: w.startMs), w.notes,
                    lk[we.exerciseId].name, we.supersetGroup?.toString() ?: "", we.notes, i.toString(),
                    when (s.type) { SetType.NORMAL -> "normal"; SetType.WARMUP -> "warmup"; SetType.DROP -> "dropset"; SetType.FAILURE -> "failure" },
                    s.weightKg?.let { Fmt.num(it, 3) } ?: "", s.reps?.toString() ?: "",
                    s.distanceKm?.let { Fmt.num(it, 3) } ?: "", s.durationSec?.toString() ?: "", s.rpe?.let { Fmt.num(it, 1) } ?: ""
                )
                sb.append(row.joinToString(",") { esc(it) }).append('\n')
            }
        }
        return sb.toString()
    }

    fun parseCsv(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        val t = text.removePrefix("\uFEFF")
        while (i < t.length) {
            val c = t[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < t.length && t[i + 1] == '"') { cell.append('"'); i++ } else inQuotes = false
                } else cell.append(c)
            } else when (c) {
                '"' -> inQuotes = true
                ',', ';' -> if (c == ',' || !t.contains(',')) { row.add(cell.toString()); cell.clear() } else cell.append(c)
                '\r' -> {}
                '\n' -> { row.add(cell.toString()); cell.clear(); rows.add(row); row = mutableListOf() }
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) { row.add(cell.toString()); rows.add(row) }
        return rows.filter { r -> r.any { it.isNotBlank() } }
    }

    private val dateFormats = listOf(
        "d MMM yyyy, HH:mm", "d MMM yyyy, H:mm", "yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd'T'HH:mm:ss", "yyyy-MM-dd HH:mm",
        "MMM d, yyyy, h:mm a", "dd/MM/yyyy HH:mm", "MM/dd/yyyy HH:mm", "yyyy-MM-dd"
    ).map { SimpleDateFormat(it, Locale.US).apply { isLenient = false } }

    private fun parseDate(s: String, tz: java.util.TimeZone? = null): Long? {
        val v = s.trim()
        if (v.isEmpty()) return null
        for (f in dateFormats) try {
            f.timeZone = tz ?: java.util.TimeZone.getDefault()
            return f.parse(v)?.time
        } catch (_: Exception) {}
        return null
    }

    private fun norm(s: String) = s.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()

    /** Other apps' names for exercises in the library (normalised name -> library id). */
    private val aliases: Map<String, String> = mapOf(
        "back extension hyperextension" to "back_extension", "hyperextension" to "back_extension",
        "bulgarian split squat dumbbells" to "bulgarian_split_squat", "bulgarian split squat dumbbell" to "bulgarian_split_squat",
        "chest dips" to "chest_dip", "dips" to "chest_dip", "full squat barbell" to "squat_barbell", "back squat barbell" to "squat_barbell",
        "leg raise parallel bars" to "hanging_leg_raise", "captain s chair leg raise" to "hanging_leg_raise",
        "one arm preacher curl dumbbell" to "preacher_curl_dumbbell", "pull ups" to "pull_up", "pullups" to "pull_up", "chin ups" to "chin_up",
        "rear delt fly cable" to "rear_delt_reverse_fly_cable", "reverse flyes machine" to "rear_delt_reverse_fly_machine",
        "reverse fly machine" to "rear_delt_reverse_fly_machine", "rear delt fly machine" to "rear_delt_reverse_fly_machine",
        "seated rows cable" to "seated_cable_row_v_grip", "seated row cable" to "seated_cable_row_v_grip", "cable row" to "seated_cable_row_v_grip",
        "seated shoulder press dumbbell" to "seated_overhead_press_dumbbell", "shoulder press dumbbell" to "overhead_press_dumbbell",
        "seated shoulder press machine" to "shoulder_press_machine", "shoulder press leverage" to "shoulder_press_machine",
        "shoulder press machine" to "shoulder_press_machine", "single arm lateral raise cable" to "lateral_raise_cable",
        "triceps extension cable" to "overhead_triceps_extension_cable", "triceps extension dumbbell" to "overhead_triceps_extension_dumbbell",
        "triceps pressdown" to "triceps_pushdown", "triceps pushdown" to "triceps_pushdown", "triceps pushdown rope" to "triceps_rope_pushdown",
        "lying leg curls machine" to "lying_leg_curl_machine", "seated leg curls machine" to "seated_leg_curl_machine",
        "preacher curls machine" to "preacher_curl_machine", "standing calf raises machine" to "standing_calf_raise_machine",
        "deadlift barbell" to "deadlift_barbell", "push ups" to "push_up", "pushups" to "push_up", "sit ups" to "sit_up",
    )

    /** "Lying Leg Curls - Machine" -> "lying leg curl (machine)" style candidates. */
    private fun candidates(name: String): List<String> {
        val base = name.trim()
        val dashed = Regex("^(.*?)\\s+-\\s+(.+)$").find(base)?.let { m -> "${m.groupValues[1]} (${m.groupValues[2]})" } ?: base
        val plurals = setOf("dumbbells", "squats", "lunges", "extensions", "pulldowns", "pushdowns", "thrusts", "shrugs", "deadlifts", "dips", "rows", "raises", "curls", "ups")
        fun singular(s: String) = Regex("[A-Za-z]+").replace(s) { m ->
            val w = m.value
            val lw = w.lowercase()
            when {
                lw == "flyes" || lw == "flies" -> "Fly"
                lw == "presses" -> w.dropLast(2)
                lw in plurals || lw.endsWith("ups") -> w.dropLast(1)
                else -> w
            }
        }
        return listOf(base, dashed, singular(dashed), singular(base)).distinct()
    }

    private fun guessMuscle(name: String): Muscle {
        val n = name.lowercase()
        return when {
            listOf("squat", "leg press", "leg extension", "lunge").any { it in n } -> Muscle.QUADS
            listOf("leg curl", "romanian", "rdl", "hamstring").any { it in n } -> Muscle.HAMSTRINGS
            listOf("hip thrust", "glute").any { it in n } -> Muscle.GLUTES
            "calf" in n -> Muscle.CALVES
            listOf("bench", "chest", "fly", "push up", "dip").any { it in n } -> Muscle.CHEST
            listOf("pulldown", "pull up", "chin up", "lat ").any { it in n } -> Muscle.LATS
            "row" in n -> Muscle.UPPER_BACK
            listOf("deadlift", "back extension", "hyperextension").any { it in n } -> Muscle.LOWER_BACK
            "shrug" in n -> Muscle.TRAPS
            listOf("shoulder", "lateral", "overhead press", "delt", "raise").any { it in n } -> Muscle.SHOULDERS
            listOf("tricep", "pushdown", "skull").any { it in n } -> Muscle.TRICEPS
            "curl" in n -> Muscle.BICEPS
            listOf("crunch", "plank", "ab ", "leg raise", "sit up").any { it in n } -> Muscle.ABS
            listOf("run", "walk", "cycl", "bike", "row machine", "treadmill", "elliptical", "swim", "cardio").any { it in n } -> Muscle.CARDIO
            else -> Muscle.OTHER
        }
    }

    private fun guessEquipment(name: String): Equipment {
        val n = name.lowercase()
        return when {
            "smith" in n -> Equipment.SMITH
            "barbell" in n || "ez bar" in n -> Equipment.BARBELL
            "dumbbell" in n -> Equipment.DUMBBELL
            "cable" in n -> Equipment.CABLE
            "machine" in n -> Equipment.MACHINE
            "kettlebell" in n -> Equipment.KETTLEBELL
            "band" in n -> Equipment.BAND
            "plate" in n -> Equipment.PLATE
            "bodyweight" in n -> Equipment.BODYWEIGHT
            else -> Equipment.OTHER
        }
    }

    data class ImportResult(val workouts: List<Workout>, val newExercises: List<Exercise>, val sets: Int)

    fun import(text: String, d: AppData): ImportResult {
        val rows = parseCsv(text)
        require(rows.size >= 2) { "The file has no rows" }
        val header = rows.first().map { it.trim().lowercase() }
        fun col(vararg names: String) = names.firstNotNullOfOrNull { n -> header.indexOf(n).takeIf { it >= 0 } }
        val cTitle = col("title", "workout name", "workout_name", "name")
        val cStart = col("start_time", "date", "start time") ?: error("No start_time / date column")
        val cEnd = col("end_time", "end time")
        val cDuration = col("duration", "workout duration", "duration (min)")
        val cDesc = col("description", "workout notes")
        val cEx = col("exercise_title", "exercise name", "exercise_name", "exercise") ?: error("No exercise column")
        val cSuperset = col("superset_id", "superset")
        val cExNotes = col("exercise_notes", "exercise notes", "notes")
        val cSetType = col("set_type", "set type")
        val cWeightUnit = col("weight unit", "weight_unit")
        val cDistUnit = col("distance unit", "distance_unit")
        val cCompleted = col("completed")
        val cTz = col("user timezone", "timezone", "time zone")
        val supersetIds = HashMap<String, Int>()
        val cKg = col("weight_kg", "weight (kg)")
        val cLbs = col("weight_lbs", "weight (lbs)")
        val cWeight = col("weight")
        val cReps = col("reps")
        val cKm = col("distance_km", "distance (km)")
        val cMi = col("distance_miles", "distance (mi)")
        val cDist = col("distance")
        val cSec = col("duration_seconds", "seconds")
        val cRpe = col("rpe")

        val byName = (ExerciseLibrary.all + d.customExercises).associateBy { norm(it.name) }
        val created = LinkedHashMap<String, Exercise>()

        data class Row(val key: String, val title: String, val start: Long, val end: Long?, val desc: String, val ex: String,
                       val superset: Int?, val exNotes: String, val set: WorkoutSet)

        fun g(r: List<String>, c: Int?) = c?.let { r.getOrNull(it)?.trim() } ?: ""
        fun dbl(s: String) = s.replace(',', '.').toDoubleOrNull()

        val parsed = rows.drop(1).mapNotNull { r ->
            if (g(r, cCompleted).lowercase() in setOf("no", "false", "0")) return@mapNotNull null
            val tz = g(r, cTz).takeIf { it.isNotBlank() }?.let { java.util.TimeZone.getTimeZone(it) }
            val start = parseDate(g(r, cStart), tz) ?: return@mapNotNull null
            val exName = g(r, cEx).ifBlank { return@mapNotNull null }
            val wUnit = g(r, cWeightUnit).lowercase()
            val dUnit = g(r, cDistUnit).lowercase()
            val genericKg = dbl(g(r, cWeight))?.let { if (wUnit.startsWith("lb")) it / Units.LB_PER_KG else it }
            val genericKm = dbl(g(r, cDist))?.let {
                when { dUnit.startsWith("mi") -> it / Units.MI_PER_KM; dUnit == "m" || dUnit.startsWith("meter") -> it / 1000.0; else -> it }
            }
            val kg = dbl(g(r, cKg)) ?: dbl(g(r, cLbs))?.let { it / Units.LB_PER_KG } ?: genericKg
            val km = dbl(g(r, cKm)) ?: dbl(g(r, cMi))?.let { it / Units.MI_PER_KM } ?: genericKm
            val st = g(r, cSetType).lowercase()
            val type = when {
                st.startsWith("warm") || st == "w" -> SetType.WARMUP
                st.startsWith("drop") || st == "d" -> SetType.DROP
                st.startsWith("fail") || st == "f" -> SetType.FAILURE
                else -> SetType.NORMAL
            }
            val endFromDuration = g(r, cDuration).let { dur ->
                dur.toDoubleOrNull()?.let { mins -> return@let if (mins > 0) start + (mins * 60_000).toLong() else null }
                val m = Regex("(?:(\\d+)h)?\\s*(?:(\\d+)m)?").find(dur)
                val h = m?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                val mi = m?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
                if (h + mi > 0) start + (h * 60 + mi) * 60_000L else null
            }
            Row(
                key = g(r, cStart) + "|" + g(r, cTitle), title = g(r, cTitle).ifBlank { "Workout" }, start = start,
                end = parseDate(g(r, cEnd), tz) ?: endFromDuration, desc = g(r, cDesc), ex = exName,
                superset = g(r, cSuperset).takeIf { it.isNotBlank() }?.let { k -> k.toIntOrNull() ?: supersetIds.getOrPut(k) { supersetIds.size } },
                exNotes = g(r, cExNotes),
                set = WorkoutSet(
                    type = type, weightKg = kg?.takeIf { it > 0 }, reps = g(r, cReps).toDoubleOrNull()?.toInt(),
                    durationSec = g(r, cSec).toDoubleOrNull()?.toInt()?.takeIf { it > 0 }, distanceKm = km?.takeIf { it > 0 },
                    rpe = dbl(g(r, cRpe)), completed = true
                )
            )
        }

        fun exerciseFor(name: String, sample: List<WorkoutSet>): String {
            for (c in candidates(name)) {
                byName[norm(c)]?.let { return it.id }
                aliases[norm(c)]?.let { id -> ExerciseLibrary.byId[id]?.let { return it.id } }
            }
            created[name.lowercase()]?.let { return it.id }
            val hasW = sample.any { (it.weightKg ?: 0.0) > 0 }
            val hasR = sample.any { (it.reps ?: 0) > 0 }
            val hasT = sample.any { (it.durationSec ?: 0) > 0 }
            val hasD = sample.any { (it.distanceKm ?: 0.0) > 0 }
            val type = when {
                hasD && hasW -> ExerciseType.WEIGHT_DISTANCE
                hasD -> ExerciseType.DISTANCE_DURATION
                hasT && !hasR -> ExerciseType.DURATION
                hasW -> ExerciseType.WEIGHT_REPS
                else -> ExerciseType.REPS_ONLY
            }
            val e = Exercise("custom_" + ExerciseLibrary.slug(name), name, guessEquipment(name), guessMuscle(name), type = type, custom = true)
            created[name.lowercase()] = e
            return e.id
        }

        val workouts = parsed.groupBy { it.key }.values.map { rs ->
            val first = rs.first()
            // keep exercise order; consecutive rows of the same exercise belong to one entry
            val entries = mutableListOf<WorkoutExercise>()
            var cur: MutableList<Row>? = null
            fun flush() {
                val c = cur ?: return
                val id = exerciseFor(c.first().ex, c.map { it.set })
                entries += WorkoutExercise(exerciseId = id, sets = c.map { it.set }, notes = c.first().exNotes, supersetGroup = c.first().superset)
            }
            for (r in rs) {
                if (cur == null || cur!!.first().ex != r.ex) { flush(); cur = mutableListOf() }
                cur!!.add(r)
            }
            flush()
            Workout(name = first.title, startMs = first.start, endMs = first.end ?: (first.start + 60 * 60_000L),
                exercises = entries, notes = first.desc)
        }
        return ImportResult(workouts, created.values.toList(), parsed.size)
    }
}
