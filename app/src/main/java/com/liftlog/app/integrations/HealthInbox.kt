package com.liftlog.app.integrations

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.metadata.DataOrigin
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.liftlog.app.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant

/** A session another app (Google Fit, a watch app...) saved to Health Connect. */
data class FoundSession(
    val id: String,
    val name: String,
    val exerciseId: String,
    val startMs: Long,
    val endMs: Long,
    val packageName: String,
    val source: String,
    /** Which copy to keep when several apps recorded the same session; higher wins. */
    val rank: Int,
)

/** Finds workouts recorded by other apps in Health Connect so they can be imported or skipped. */
object HealthInbox {
    private const val DAYS = 30L
    /** Shorter ones are accidental starts. */
    private const val MIN_SECONDS = 60L

    /** Optional extras that fill in distance, heart rate, calories and steps. */
    val detailPermissions: Set<String> = setOf(
        HealthPermission.getReadPermission(DistanceRecord::class),
        HealthPermission.getReadPermission(HeartRateRecord::class),
        HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class),
        HealthPermission.getReadPermission(StepsRecord::class),
    )

    private val _sessions = MutableStateFlow<List<FoundSession>>(emptyList())
    /** Everything other apps recorded lately, including sessions already imported or skipped. */
    val sessions: StateFlow<List<FoundSession>> = _sessions.asStateFlow()

    private val _canReadDetails = MutableStateFlow(true)
    val canReadDetails: StateFlow<Boolean> = _canReadDetails.asStateFlow()

    private val lock = Mutex()

    /** Re-reads Health Connect. Returns false if it could not be read. */
    suspend fun refresh(ctx: Context): Boolean = lock.withLock {
        if (!Repository.data.settings.healthConnectSync || HealthSync.status(ctx) != HealthSync.AVAILABLE) return@withLock false
        try {
            val client = HealthConnectClient.getOrCreate(ctx)
            val granted = client.permissionController.getGrantedPermissions()
            _canReadDetails.value = granted.containsAll(detailPermissions)
            if (HealthPermission.getReadPermission(ExerciseSessionRecord::class) !in granted) { _sessions.value = emptyList(); return@withLock false }
            val since = TimeRangeFilter.after(Instant.now().minusSeconds(DAYS * 86_400))
            _sessions.value = client.readRecords(ReadRecordsRequest(ExerciseSessionRecord::class, since)).records
                .filter { it.metadata.dataOrigin.packageName != ctx.packageName && it.endTime >= it.startTime.plusSeconds(MIN_SECONDS) }
                .map { toFound(ctx, it) }
            if (Repository.data.settings.healthAutoImport) importLocked(ctx, pending(Repository.data, _sessions.value))
            fillMissingDetails(client, granted)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Sessions still waiting for a decision, newest first. A session is left out when at least half of it
     * is already covered by a logged workout, a skipped session, or a better copy from another app.
     */
    fun pending(d: AppData, all: List<FoundSession>): List<FoundSession> {
        val taken = d.workouts.map { it.startMs to (it.endMs ?: it.startMs) }.toMutableList()
        d.active?.let { taken += it.workout.startMs to System.currentTimeMillis() }
        d.skippedSessions.forEach { taken += it.startMs to it.endMs }
        val out = mutableListOf<FoundSession>()
        for (s in all.sortedWith(compareByDescending<FoundSession> { it.rank }.thenByDescending { it.endMs - it.startMs })) {
            val covered = taken.sumOf { (a, b) -> (minOf(b, s.endMs) - maxOf(a, s.startMs)).coerceAtLeast(0) }
            if (covered * 2 >= s.endMs - s.startMs) continue
            out += s
            taken += s.startMs to s.endMs
        }
        return out.sortedByDescending { it.startMs }
    }

    /** Imports the sessions and returns the ids of the new workouts. */
    suspend fun import(ctx: Context, list: List<FoundSession>): List<String> = lock.withLock { importLocked(ctx, list) }

    private suspend fun importLocked(ctx: Context, list: List<FoundSession>): List<String> {
        if (list.isEmpty()) return emptyList()
        val client = HealthConnectClient.getOrCreate(ctx)
        val granted = client.permissionController.getGrantedPermissions()
        val new = list.map { s ->
            val sec = ((s.endMs - s.startMs) / 1000).toInt()
            Workout(
                name = s.name, startMs = s.startMs, endMs = s.endMs, externalId = s.id, source = s.source, sourcePackage = s.packageName,
                exercises = listOf(WorkoutExercise(exerciseId = s.exerciseId, sets = listOf(WorkoutSet(durationSec = sec, completed = true)))),
            ).let { it.with(details(client, granted, it)) }
        }
        return Repository.addImported(new)
    }

    private class Details(val km: Double?, val avgHr: Int?, val maxHr: Int?, val kcal: Int?, val steps: Int?) {
        val empty get() = km == null && avgHr == null && kcal == null && steps == null
    }

    private fun Workout.with(x: Details): Workout {
        if (x.empty) return this
        val takesDistance = ExerciseLibrary.byId[exercises.firstOrNull()?.exerciseId]?.type?.hasDistance == true
        return copy(
            avgHr = avgHr ?: x.avgHr, maxHr = maxHr ?: x.maxHr, kcal = kcal ?: x.kcal, steps = steps ?: x.steps,
            exercises = if (x.km == null || !takesDistance) exercises else exercises.mapIndexed { i, we ->
                if (i > 0) we else we.copy(sets = we.sets.mapIndexed { j, s -> if (j == 0 && s.distanceKm == null) s.copy(distanceKm = x.km) else s })
            },
        )
    }

    /** Totals over the session: the recording app's own numbers when it has any, otherwise every app's. */
    private suspend fun details(client: HealthConnectClient, granted: Set<String>, w: Workout): Details {
        val metrics = buildSet {
            if (HealthPermission.getReadPermission(DistanceRecord::class) in granted) add(DistanceRecord.DISTANCE_TOTAL)
            if (HealthPermission.getReadPermission(HeartRateRecord::class) in granted) { add(HeartRateRecord.BPM_AVG); add(HeartRateRecord.BPM_MAX) }
            if (HealthPermission.getReadPermission(StepsRecord::class) in granted) add(StepsRecord.COUNT_TOTAL)
        }
        val calories = HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class) in granted
        val range = TimeRangeFilter.between(Instant.ofEpochMilli(w.startMs), Instant.ofEpochMilli(w.endMs ?: w.startMs))
        val own = setOfNotNull(w.sourcePackage?.let { DataOrigin(it) })
        suspend fun read(m: Set<androidx.health.connect.client.aggregate.AggregateMetric<*>>, from: Set<DataOrigin>) =
            if (m.isEmpty()) null else try { client.aggregate(AggregateRequest(m, range, from)) }
            catch (e: CancellationException) { throw e } catch (e: Exception) { null }
        val a = read(metrics, own)
        val b = read(metrics, emptySet())
        // Without real records Health Connect makes calories up from the resting rate, so only trust the recording app's.
        val c = if (calories) read(setOf(TotalCaloriesBurnedRecord.ENERGY_TOTAL), own)?.takeIf { it.dataOrigins.isNotEmpty() } else null
        return Details(
            km = (a?.get(DistanceRecord.DISTANCE_TOTAL) ?: b?.get(DistanceRecord.DISTANCE_TOTAL))?.inKilometers?.takeIf { it > 0.005 },
            avgHr = (a?.get(HeartRateRecord.BPM_AVG) ?: b?.get(HeartRateRecord.BPM_AVG))?.toInt(),
            maxHr = (a?.get(HeartRateRecord.BPM_MAX) ?: b?.get(HeartRateRecord.BPM_MAX))?.toInt(),
            kcal = c?.get(TotalCaloriesBurnedRecord.ENERGY_TOTAL)?.inKilocalories?.toInt()?.takeIf { it > 0 },
            steps = (a?.get(StepsRecord.COUNT_TOTAL) ?: b?.get(StepsRecord.COUNT_TOTAL))?.toInt()?.takeIf { it > 0 },
        )
    }

    /** Imported before the extra permissions were given, or before the watch finished syncing: fill the gaps now. */
    private suspend fun fillMissingDetails(client: HealthConnectClient, granted: Set<String>) {
        if (detailPermissions.none { it in granted }) return
        val since = System.currentTimeMillis() - DAYS * 86_400_000L
        Repository.data.workouts
            .filter { it.externalId != null && it.startMs >= since && it.avgHr == null && it.kcal == null && it.steps == null }
            .forEach { w ->
                val x = details(client, granted, w)
                if (!x.empty) Repository.fillImported(w.id) { it.with(x) }
            }
    }

    private fun toFound(ctx: Context, r: ExerciseSessionRecord): FoundSession {
        val pkg = r.metadata.dataOrigin.packageName
        val (exId, label) = kind(r.exerciseType)
        val label2 = runCatching { ctx.packageManager.run { getApplicationLabel(getApplicationInfo(pkg, 0)).toString() } }.getOrDefault("Health Connect")
        val title = r.title?.trim().orEmpty()
        val method = when (r.metadata.recordingMethod) {
            Metadata.RECORDING_METHOD_ACTIVELY_RECORDED -> 4
            Metadata.RECORDING_METHOD_AUTOMATICALLY_RECORDED -> 0
            else -> 2
        }
        return FoundSession(
            id = r.metadata.id, name = title.ifEmpty { label }, exerciseId = exId,
            startMs = r.startTime.toEpochMilli(), endMs = r.endTime.toEpochMilli(),
            packageName = pkg, source = label2, rank = method + if (title.isEmpty()) 0 else 1,
        )
    }

    /** Health Connect activity type -> exercise in the library. */
    private fun kind(type: Int): Pair<String, String> {
        val name = when (type) {
            ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> "Walking"
            ExerciseSessionRecord.EXERCISE_TYPE_RUNNING -> "Running"
            ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> "Treadmill"
            ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> "Hiking"
            ExerciseSessionRecord.EXERCISE_TYPE_BIKING -> "Cycling"
            ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> "Stationary Bike"
            ExerciseSessionRecord.EXERCISE_TYPE_ROWING, ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE -> "Rowing Machine"
            ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL -> "Elliptical Trainer"
            ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING, ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING_MACHINE -> "Stair Machine"
            ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL, ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> "Swimming"
            ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING -> "HIIT"
            ExerciseSessionRecord.EXERCISE_TYPE_YOGA -> "Yoga"
            ExerciseSessionRecord.EXERCISE_TYPE_PILATES -> "Pilates"
            ExerciseSessionRecord.EXERCISE_TYPE_STRETCHING -> "Stretching"
            ExerciseSessionRecord.EXERCISE_TYPE_DANCING -> "Dancing"
            ExerciseSessionRecord.EXERCISE_TYPE_BOXING -> "Boxing"
            ExerciseSessionRecord.EXERCISE_TYPE_MARTIAL_ARTS -> "Martial Arts"
            ExerciseSessionRecord.EXERCISE_TYPE_ROCK_CLIMBING -> "Climbing"
            ExerciseSessionRecord.EXERCISE_TYPE_SKATING, ExerciseSessionRecord.EXERCISE_TYPE_ICE_SKATING -> "Skating"
            ExerciseSessionRecord.EXERCISE_TYPE_BADMINTON -> "Badminton"
            ExerciseSessionRecord.EXERCISE_TYPE_TENNIS -> "Tennis"
            ExerciseSessionRecord.EXERCISE_TYPE_TABLE_TENNIS -> "Table Tennis"
            ExerciseSessionRecord.EXERCISE_TYPE_SOCCER -> "Football"
            ExerciseSessionRecord.EXERCISE_TYPE_BASKETBALL -> "Basketball"
            ExerciseSessionRecord.EXERCISE_TYPE_VOLLEYBALL -> "Volleyball"
            ExerciseSessionRecord.EXERCISE_TYPE_CRICKET -> "Cricket"
            ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING, ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING -> "Strength Training"
            else -> "Other Activity"
        }
        return ExerciseLibrary.slug(name) to name
    }
}
