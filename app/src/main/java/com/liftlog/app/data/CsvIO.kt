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

    private fun parseDate(s: String): Long? {
        val v = s.trim()
        if (v.isEmpty()) return null
        for (f in dateFormats) try { return f.parse(v)?.time } catch (_: Exception) {}
        return null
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
        val cDuration = col("duration", "workout duration")
        val cDesc = col("description", "workout notes")
        val cEx = col("exercise_title", "exercise name", "exercise_name", "exercise") ?: error("No exercise column")
        val cSuperset = col("superset_id")
        val cExNotes = col("exercise_notes", "notes")
        val cSetType = col("set_type", "set order")
        val cKg = col("weight_kg", "weight (kg)")
        val cLbs = col("weight_lbs", "weight (lbs)")
        val cWeight = col("weight")
        val cReps = col("reps")
        val cKm = col("distance_km", "distance (km)")
        val cMi = col("distance_miles", "distance (mi)")
        val cDist = col("distance")
        val cSec = col("duration_seconds", "seconds")
        val cRpe = col("rpe")

        val byName = (ExerciseLibrary.all + d.customExercises).associateBy { it.name.lowercase().trim() }
        val created = LinkedHashMap<String, Exercise>()

        data class Row(val key: String, val title: String, val start: Long, val end: Long?, val desc: String, val ex: String,
                       val superset: Int?, val exNotes: String, val set: WorkoutSet)

        fun g(r: List<String>, c: Int?) = c?.let { r.getOrNull(it)?.trim() } ?: ""
        fun dbl(s: String) = s.replace(',', '.').toDoubleOrNull()

        val parsed = rows.drop(1).mapNotNull { r ->
            val start = parseDate(g(r, cStart)) ?: return@mapNotNull null
            val exName = g(r, cEx).ifBlank { return@mapNotNull null }
            val kg = dbl(g(r, cKg)) ?: dbl(g(r, cLbs))?.let { it / Units.LB_PER_KG } ?: dbl(g(r, cWeight))
            val km = dbl(g(r, cKm)) ?: dbl(g(r, cMi))?.let { it / Units.MI_PER_KM } ?: dbl(g(r, cDist))
            val st = g(r, cSetType).lowercase()
            val type = when {
                st.startsWith("warm") || st == "w" -> SetType.WARMUP
                st.startsWith("drop") || st == "d" -> SetType.DROP
                st.startsWith("fail") || st == "f" -> SetType.FAILURE
                else -> SetType.NORMAL
            }
            val endFromDuration = g(r, cDuration).let { dur ->
                val m = Regex("(?:(\\d+)h)?\\s*(?:(\\d+)m)?").find(dur)
                val h = m?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                val mi = m?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
                if (h + mi > 0) start + (h * 60 + mi) * 60_000L else null
            }
            Row(
                key = g(r, cStart) + "|" + g(r, cTitle), title = g(r, cTitle).ifBlank { "Workout" }, start = start,
                end = parseDate(g(r, cEnd)) ?: endFromDuration, desc = g(r, cDesc), ex = exName,
                superset = g(r, cSuperset).toIntOrNull(), exNotes = g(r, cExNotes),
                set = WorkoutSet(
                    type = type, weightKg = kg?.takeIf { it > 0 }, reps = g(r, cReps).toDoubleOrNull()?.toInt(),
                    durationSec = g(r, cSec).toDoubleOrNull()?.toInt()?.takeIf { it > 0 }, distanceKm = km?.takeIf { it > 0 },
                    rpe = dbl(g(r, cRpe)), completed = true
                )
            )
        }

        fun exerciseFor(name: String, sample: List<WorkoutSet>): String {
            byName[name.lowercase().trim()]?.let { return it.id }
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
            val e = Exercise("custom_" + ExerciseLibrary.slug(name), name, guessEquipment(name), Muscle.OTHER, type = type, custom = true)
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
