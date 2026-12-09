package com.example.stepcounter.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.stepcounter.MainActivity
import com.example.stepcounter.data.StepRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale

/**
 * Foreground service that listens to the hardware step counter (TYPE_STEP_COUNTER), which keeps
 * counting at very low power even while the app is closed, and writes results to the database.
 */
class StepService : Service(), SensorEventListener {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var repo: StepRepository
    private lateinit var sensorManager: SensorManager
    private var lastSavedAt = 0L

    override fun onCreate() {
        super.onCreate()
        repo = StepRepository.get(this)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        createChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startAsForeground(buildOngoing(0))

        val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        if (sensor == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        // maxReportLatency lets the hardware batch events to save battery (30 s).
        sensorManager.registerListener(
            this, sensor, SensorManager.SENSOR_DELAY_NORMAL, 30_000_000
        )
        scope.launch { updateNotification(repo.todaySteps()) }
        return START_STICKY
    }

    private fun startAsForeground(notification: Notification) {
        ServiceCompat.startForeground(
            this, ONGOING_ID, notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH
        )
    }

    override fun onSensorChanged(event: SensorEvent) {
        val total = event.values.firstOrNull() ?: return
        scope.launch {
            val today = repo.onSensorReading(total)
            val now = System.currentTimeMillis()
            // Throttle notification refreshes to once every 5 s.
            if (now - lastSavedAt > 5_000) {
                lastSavedAt = now
                updateNotification(today)
            }
            maybeNotifyGoal(today)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private suspend fun updateNotification(steps: Int) {
        val nm = getSystemService(NotificationManager::class.java)
        val goal = repo.settings.current().dailyGoal
        nm.notify(ONGOING_ID, buildOngoing(steps, goal))
    }

    private suspend fun maybeNotifyGoal(steps: Int) {
        val s = repo.settings.current()
        if (!s.goalNotification || steps < s.dailyGoal) return
        val today = LocalDate.now().toString()
        if (repo.settings.goalNotifiedDate() == today) return
        repo.settings.markGoalNotified(today)

        val n = NotificationCompat.Builder(this, CHANNEL_GOAL)
            .setSmallIcon(android.R.drawable.star_on)
            .setContentTitle("Goal reached! 🎉")
            .setContentText(
                String.format(Locale.getDefault(), "You hit %,d steps today. Great work!", steps)
            )
            .setContentIntent(openAppIntent())
            .setAutoCancel(true)
            .build()
        getSystemService(NotificationManager::class.java).notify(GOAL_ID, n)
    }

    private fun buildOngoing(steps: Int, goal: Int = 0): Notification {
        val text = if (goal > 0) {
            String.format(Locale.getDefault(), "%,d / %,d steps", steps, goal)
        } else {
            String.format(Locale.getDefault(), "%,d steps today", steps)
        }
        val builder = NotificationCompat.Builder(this, CHANNEL_ONGOING)
            .setSmallIcon(android.R.drawable.ic_menu_directions)
            .setContentTitle("Step counter")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openAppIntent())
        if (goal > 0) builder.setProgress(goal, steps.coerceAtMost(goal), false)
        return builder.build()
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    override fun onDestroy() {
        sensorManager.unregisterListener(this)
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ONGOING = "steps_ongoing"
        const val CHANNEL_GOAL = "steps_goal"
        private const val ONGOING_ID = 1
        private const val GOAL_ID = 2

        fun createChannels(context: Context) {
            if (Build.VERSION.SDK_INT < 26) return
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ONGOING, "Step tracking", NotificationManager.IMPORTANCE_LOW
                ).apply { description = "Shows your step count while tracking" }
            )
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_GOAL, "Goal alerts", NotificationManager.IMPORTANCE_DEFAULT
                ).apply { description = "Tells you when you reach your daily goal" }
            )
        }

        fun start(context: Context) {
            // A health-type foreground service requires the activity-recognition permission.
            val granted = ContextCompat.checkSelfPermission(
                context, Manifest.permission.ACTIVITY_RECOGNITION
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
            ContextCompat.startForegroundService(context, Intent(context, StepService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, StepService::class.java))
        }
    }
}
