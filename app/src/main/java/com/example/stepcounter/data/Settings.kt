package com.example.stepcounter.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

data class UserSettings(
    val dailyGoal: Int = 8000,
    val heightCm: Float = 170f,
    val weightKg: Float = 70f,
    val useMetric: Boolean = true,
    val trackingEnabled: Boolean = true,
    val goalNotification: Boolean = true
) {
    /** Stride length estimate in metres (≈ 41.5% of height). */
    val strideMeters: Float get() = heightCm * 0.415f / 100f

    fun distanceKm(steps: Int): Float = steps * strideMeters / 1000f

    /** Rough walking estimate: ~0.57 kcal per kg per km. */
    fun calories(steps: Int): Float = distanceKm(steps) * weightKg * 0.57f

    /** Active minutes assuming ~100 steps/min cadence. */
    fun activeMinutes(steps: Int): Int = steps / 100
}

class SettingsRepository(private val context: Context) {
    private object Keys {
        val GOAL = intPreferencesKey("goal")
        val HEIGHT = floatPreferencesKey("height")
        val WEIGHT = floatPreferencesKey("weight")
        val METRIC = booleanPreferencesKey("metric")
        val TRACKING = booleanPreferencesKey("tracking")
        val GOAL_NOTIF = booleanPreferencesKey("goal_notif")
        val LAST_SENSOR = floatPreferencesKey("last_sensor")
        val GOAL_NOTIFIED_DATE = stringPreferencesKey("goal_notified_date")
    }

    val settings: Flow<UserSettings> = context.dataStore.data.map { it.toSettings() }

    suspend fun current(): UserSettings = settings.first()

    suspend fun update(transform: (UserSettings) -> UserSettings) {
        context.dataStore.edit { prefs ->
            val s = transform(prefs.toSettings())
            prefs[Keys.GOAL] = s.dailyGoal
            prefs[Keys.HEIGHT] = s.heightCm
            prefs[Keys.WEIGHT] = s.weightKg
            prefs[Keys.METRIC] = s.useMetric
            prefs[Keys.TRACKING] = s.trackingEnabled
            prefs[Keys.GOAL_NOTIF] = s.goalNotification
        }
    }

    private fun Preferences.toSettings() = UserSettings(
        dailyGoal = this[Keys.GOAL] ?: 8000,
        heightCm = this[Keys.HEIGHT] ?: 170f,
        weightKg = this[Keys.WEIGHT] ?: 70f,
        useMetric = this[Keys.METRIC] ?: true,
        trackingEnabled = this[Keys.TRACKING] ?: true,
        goalNotification = this[Keys.GOAL_NOTIF] ?: true
    )

    /**
     * The hardware counter reports total steps since boot. We remember the last value we saw so
     * each new reading can be turned into a delta (and reboots, where the counter resets, can be
     * detected). Returns -1 if nothing has been recorded yet.
     */
    suspend fun lastSensorValue(): Float =
        context.dataStore.data.first()[Keys.LAST_SENSOR] ?: -1f

    suspend fun saveLastSensorValue(value: Float) {
        context.dataStore.edit { it[Keys.LAST_SENSOR] = value }
    }

    suspend fun goalNotifiedDate(): String? = context.dataStore.data.first()[Keys.GOAL_NOTIFIED_DATE]

    suspend fun markGoalNotified(date: String) {
        context.dataStore.edit { it[Keys.GOAL_NOTIFIED_DATE] = date }
    }
}
