package com.liftlog.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import com.liftlog.app.MainActivity
import com.liftlog.app.R
import com.liftlog.app.data.Fmt
import com.liftlog.app.data.Repository
import com.liftlog.app.data.setCount
import com.liftlog.app.integrations.HeartRateMonitor
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** Keeps the workout alive in the background: ongoing notification with timers, and the rest-over alert. */
class WorkoutService : Service() {

    companion object {
        const val CH_WORKOUT = "workout_live"
        const val CH_REST = "rest_done"
        private const val ID = 42
        private const val ID_REST = 43
        const val ACTION_SUB = "com.liftlog.REST_SUB"
        const val ACTION_ADD = "com.liftlog.REST_ADD"
        const val ACTION_SKIP = "com.liftlog.REST_SKIP"

        fun start(ctx: Context) {
            runCatching { ctx.startForegroundService(Intent(ctx, WorkoutService::class.java)) }
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, WorkoutService::class.java))
            ctx.getSystemService(NotificationManager::class.java).cancel(ID)
        }

        fun createChannels(ctx: Context) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.deleteNotificationChannel("workout")
            nm.createNotificationChannel(NotificationChannel(CH_WORKOUT, "Workout in progress", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Shows your workout timer and rest timer"; setShowBadge(false); setSound(null, null); enableVibration(false)
            })
            nm.createNotificationChannel(NotificationChannel(CH_REST, "Rest timer finished", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Alerts you when your rest is over"; setSound(null, null); enableVibration(false)
            })
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var restJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannels(this)
        val n = build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(ID, n)

        scope.launch {
            combine(Repository.state, HeartRateMonitor.state) { d, hr ->
                val a = d.active
                if (a == null) null else listOf(a.workout.name, a.restEndMs, a.restTotalSec, a.workout.setCount(), hr.bpm)
            }.distinctUntilChanged().collect { key ->
                if (key == null) { stopSelf(); return@collect }
                getSystemService(NotificationManager::class.java).notify(ID, build())
                scheduleRestAlert()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_SUB -> Repository.adjustRest(-15)
            ACTION_ADD -> Repository.adjustRest(15)
            ACTION_SKIP -> Repository.skipRest()
        }
        if (Repository.data.active == null) stopSelf()
        return START_STICKY
    }

    private fun scheduleRestAlert() {
        val end = Repository.data.active?.restEndMs
        restJob?.cancel()
        if (end == null) return
        restJob = scope.launch {
            delay((end - System.currentTimeMillis()).coerceAtLeast(0))
            if (Repository.data.active?.restEndMs == end) {
                alert()
                Repository.skipRest()
            }
        }
    }

    private fun alert() {
        val st = Repository.data.settings
        if (st.restSound) runCatching {
            val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 90)
            tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 500)
            scope.launch { delay(900); tg.release() }
        }
        if (st.restVibrate) runCatching {
            val v = if (Build.VERSION.SDK_INT >= 31) getSystemService(VibratorManager::class.java).defaultVibrator else @Suppress("DEPRECATION") getSystemService(Vibrator::class.java)
            v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 350, 150, 350), -1))
        }
        val n = NotificationCompat.Builder(this, CH_REST)
            .setSmallIcon(R.drawable.ic_stat_lift)
            .setContentTitle("Rest over")
            .setContentText("Time for your next set 💪")
            .setAutoCancel(true)
            .setTimeoutAfter(8000)
            .setContentIntent(openIntent())
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        runCatching { getSystemService(NotificationManager::class.java).notify(ID_REST, n) }
    }

    private fun openIntent(): PendingIntent = PendingIntent.getActivity(
        this, 1, Intent(this, MainActivity::class.java).setAction(MainActivity.ACTION_OPEN_WORKOUT).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun action(act: String, code: Int) = PendingIntent.getService(
        this, code, Intent(this, WorkoutService::class.java).setAction(act), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun build(): Notification {
        val a = Repository.data.active
        val b = NotificationCompat.Builder(this, CH_WORKOUT)
            .setSmallIcon(R.drawable.ic_stat_lift)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .addExtras(android.os.Bundle().apply { putBoolean("android.requestPromotedOngoing", true) })
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setContentIntent(openIntent())
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setColor(0xFFE8303A.toInt())
        if (a == null) return b.setContentTitle("LiftLog").build()
        val bpm = HeartRateMonitor.state.value.bpm
        val hr = bpm?.let { " · ♥ $it" } ?: ""
        val rest = a.restEndMs?.takeIf { it > System.currentTimeMillis() }
        if (rest != null) {
            b.setContentTitle("Resting · ${a.workout.name}")
                .setContentText("${a.workout.setCount()} sets done$hr · rest ${Fmt.rest(a.restTotalSec)}")
                .setWhen(rest).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
                .addAction(0, "-15s", action(ACTION_SUB, 11))
                .addAction(0, "+15s", action(ACTION_ADD, 12))
                .addAction(0, "Skip", action(ACTION_SKIP, 13))
        } else {
            b.setContentTitle(a.workout.name)
                .setContentText("${a.workout.setCount()} sets done$hr")
                .setWhen(a.workout.startMs).setShowWhen(true).setUsesChronometer(true)
        }
        return b.build()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
