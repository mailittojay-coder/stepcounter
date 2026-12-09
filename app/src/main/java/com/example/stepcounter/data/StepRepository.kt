package com.example.stepcounter.data

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class StepRepository private constructor(context: Context) {
    private val dao = AppDatabase.get(context).stepDao()
    val settings = SettingsRepository(context)

    /** Serialises sensor updates so overlapping batches can't double count. */
    private val sensorLock = Mutex()

    fun observeDay(date: LocalDate): Flow<DailySteps?> = dao.observeDay(date.toString())
    fun observeHours(date: LocalDate): Flow<List<HourlySteps>> = dao.observeHours(date.toString())
    fun observeRange(from: LocalDate, to: LocalDate): Flow<List<DailySteps>> =
        dao.observeRange(from.toString(), to.toString())
    fun observeAll(): Flow<List<DailySteps>> = dao.observeAll()

    /**
     * Called by the service with the raw cumulative counter value from the hardware sensor
     * (steps since last boot). Converts it into per-day and per-hour deltas.
     *
     * - First ever reading: nothing to compare with, so counting starts from here.
     * - Reading lower than the last one: the phone rebooted and the counter restarted at zero,
     *   so the whole new value is new steps.
     *
     * @return today's total steps after this update.
     */
    suspend fun onSensorReading(
        sensorTotal: Float,
        now: LocalDateTime = LocalDateTime.now()
    ): Int = sensorLock.withLock {
        val today = now.toLocalDate().toString()
        val last = settings.lastSensorValue()

        val delta = when {
            last < 0f -> 0
            sensorTotal < last -> sensorTotal.toInt()
            else -> (sensorTotal - last).toInt()
        }

        val existing = dao.getDay(today)
        val newTotal = (existing?.steps ?: 0) + delta
        val goal = existing?.goal ?: settings.current().dailyGoal
        dao.upsertDay(DailySteps(today, newTotal, goal))

        if (delta > 0) {
            val hourKey = now.format(HOUR_FORMAT)
            val hourExisting = dao.getHour(hourKey)
            dao.upsertHour(
                HourlySteps(hourKey, today, now.hour, (hourExisting?.steps ?: 0) + delta)
            )
        }

        settings.saveLastSensorValue(sensorTotal)
        newTotal
    }

    suspend fun todaySteps(): Int = dao.getDay(LocalDate.now().toString())?.steps ?: 0

    /** Keep today's stored goal in sync when the user edits it. */
    suspend fun syncGoalForToday(goal: Int) {
        val today = LocalDate.now().toString()
        val d = dao.getDay(today) ?: DailySteps(today, 0, goal)
        dao.upsertDay(d.copy(goal = goal))
    }

    companion object {
        private val HOUR_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH")

        @Volatile private var instance: StepRepository? = null

        fun get(context: Context): StepRepository =
            instance ?: synchronized(this) {
                instance ?: StepRepository(context.applicationContext).also { instance = it }
            }
    }
}
