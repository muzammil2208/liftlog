package com.liftlog.app.integrations

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContract
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Mass
import androidx.health.connect.client.units.Percentage
import com.liftlog.app.data.*
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/** Writes workouts (and heart rate) to Health Connect and reads body measurements from it. See [HealthInbox] for importing workouts. */
object HealthSync {
    const val AVAILABLE = HealthConnectClient.SDK_AVAILABLE
    private const val PROVIDER = "com.google.android.apps.healthdata"

    val permissions: Set<String> = setOf(
        HealthPermission.getWritePermission(ExerciseSessionRecord::class),
        HealthPermission.getReadPermission(ExerciseSessionRecord::class),
        HealthPermission.getWritePermission(HeartRateRecord::class),
        HealthPermission.getReadPermission(WeightRecord::class),
        HealthPermission.getWritePermission(WeightRecord::class),
        HealthPermission.getReadPermission(BodyFatRecord::class),
        HealthPermission.getWritePermission(BodyFatRecord::class),
    ) + HealthInbox.detailPermissions

    fun status(ctx: Context): Int = HealthConnectClient.getSdkStatus(ctx, PROVIDER)

    fun permissionContract(): ActivityResultContract<Set<String>, Set<String>> = PermissionController.createRequestPermissionResultContract()

    fun openInstall(ctx: Context) {
        val uri = Uri.parse("market://details?id=$PROVIDER&url=healthconnect%3A%2F%2Fonboarding")
        ctx.startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage("com.android.vending").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun client(ctx: Context) = HealthConnectClient.getOrCreate(ctx)

    private suspend fun granted(ctx: Context): Set<String> = client(ctx).permissionController.getGrantedPermissions()

    private fun offset(ms: Long): ZoneOffset = ZoneId.systemDefault().rules.getOffset(Instant.ofEpochMilli(ms))

    private fun sessionRecord(w: Workout, lk: Lookup): ExerciseSessionRecord {
        val start = Instant.ofEpochMilli(w.startMs)
        val end = Instant.ofEpochMilli(w.endMs ?: (w.startMs + 60_000))
        val summary = w.exercises.joinToString("\n") { we -> "${we.sets.size} × ${lk[we.exerciseId].name}" }
        val cardioOnly = w.isCardio(lk)
        return ExerciseSessionRecord(
            startTime = start, startZoneOffset = offset(w.startMs),
            endTime = end, endZoneOffset = offset(w.endMs ?: w.startMs),
            metadata = Metadata.manualEntry(clientRecordId = "workout-" + w.id),
            exerciseType = if (cardioOnly) ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT else ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING,
            title = w.name,
            notes = listOf(w.notes, summary).filter { it.isNotBlank() }.joinToString("\n\n"),
        )
    }

    /** Writes one workout, plus heart-rate samples recorded during it, if any. */
    suspend fun writeWorkout(ctx: Context, w: Workout, hr: List<Pair<Long, Int>> = emptyList()) {
        val g = granted(ctx)
        val records = mutableListOf<androidx.health.connect.client.records.Record>()
        if (HealthPermission.getWritePermission(ExerciseSessionRecord::class) in g) records += sessionRecord(w, Repository.data.lookup())
        if (hr.size >= 2 && HealthPermission.getWritePermission(HeartRateRecord::class) in g) {
            records += HeartRateRecord(
                startTime = Instant.ofEpochMilli(hr.first().first), startZoneOffset = offset(hr.first().first),
                endTime = Instant.ofEpochMilli(hr.last().first + 1000), endZoneOffset = offset(hr.last().first),
                samples = hr.map { (t, bpm) -> HeartRateRecord.Sample(Instant.ofEpochMilli(t), bpm.toLong().coerceIn(1, 300)) },
                metadata = Metadata.manualEntry(clientRecordId = "hr-" + w.id),
            )
        }
        if (records.isNotEmpty()) client(ctx).insertRecords(records)
    }

    suspend fun writeAll(ctx: Context, d: AppData): Int {
        val lk = d.lookup()
        if (HealthPermission.getWritePermission(ExerciseSessionRecord::class) !in granted(ctx)) error("No permission")
        val own = d.workouts.filter { it.endMs != null && it.externalId == null }
        own.chunked(100).forEach { chunk -> client(ctx).insertRecords(chunk.map { sessionRecord(it, lk) }) }
        return own.size
    }

    suspend fun deleteWorkout(ctx: Context, id: String) {
        runCatching {
            client(ctx).deleteRecords(ExerciseSessionRecord::class, emptyList(), listOf("workout-$id"))
            client(ctx).deleteRecords(HeartRateRecord::class, emptyList(), listOf("hr-$id"))
        }
    }

    suspend fun writeMeasurement(ctx: Context, m: Measurement) {
        val g = granted(ctx)
        val t = Instant.ofEpochMilli(m.dateMs)
        val recs = mutableListOf<androidx.health.connect.client.records.Record>()
        m.values[MeasureField.BODY_WEIGHT]?.let {
            if (HealthPermission.getWritePermission(WeightRecord::class) in g)
                recs += WeightRecord(t, offset(m.dateMs), Mass.kilograms(it), Metadata.manualEntry(clientRecordId = "weight-" + m.id))
        }
        m.values[MeasureField.BODY_FAT]?.let {
            if (HealthPermission.getWritePermission(BodyFatRecord::class) in g)
                recs += BodyFatRecord(t, offset(m.dateMs), Percentage(it), Metadata.manualEntry(clientRecordId = "bodyfat-" + m.id))
        }
        if (recs.isNotEmpty()) client(ctx).insertRecords(recs)
    }

    /** Reads the last year of weight and body-fat entries written by other apps and merges them by day. */
    suspend fun importBody(ctx: Context): Int {
        val c = client(ctx)
        val g = granted(ctx)
        val since = TimeRangeFilter.after(Instant.now().minusSeconds(365L * 86_400))
        val own = ctx.packageName
        val byDay = HashMap<Long, MutableMap<MeasureField, Double>>()
        if (HealthPermission.getReadPermission(WeightRecord::class) in g) {
            c.readRecords(ReadRecordsRequest(WeightRecord::class, since)).records
                .filter { it.metadata.dataOrigin.packageName != own }
                .forEach { r -> byDay.getOrPut(Cal.startOfDay(r.time.toEpochMilli())) { HashMap() }[MeasureField.BODY_WEIGHT] = r.weight.inKilograms }
        }
        if (HealthPermission.getReadPermission(BodyFatRecord::class) in g) {
            c.readRecords(ReadRecordsRequest(BodyFatRecord::class, since)).records
                .filter { it.metadata.dataOrigin.packageName != own }
                .forEach { r -> byDay.getOrPut(Cal.startOfDay(r.time.toEpochMilli())) { HashMap() }[MeasureField.BODY_FAT] = r.percentage.value }
        }
        var n = 0
        val existing = Repository.data.measurements
        for ((day, vals) in byDay) {
            val same = existing.firstOrNull { Cal.startOfDay(it.dateMs) == day }
            if (same != null && vals.all { (f, v) -> same.values[f] == v }) continue
            Repository.saveMeasurement((same ?: Measurement(dateMs = day + 8 * 3_600_000L)).let { it.copy(values = it.values + vals) })
            n++
        }
        return n
    }
}
