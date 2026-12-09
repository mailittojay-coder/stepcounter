package com.example.stepcounter.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.stepcounter.data.DailySteps
import com.example.stepcounter.data.StepRepository
import com.example.stepcounter.data.UserSettings
import com.example.stepcounter.service.StepService
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class Stats(
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    val bestDaySteps: Int = 0,
    val bestDayDate: String? = null,
    val weekAverage: Int = 0,
    val monthAverage: Int = 0,
    val lifetimeSteps: Long = 0,
    val daysGoalMet: Int = 0
)

@OptIn(ExperimentalCoroutinesApi::class)
class StepViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = StepRepository.get(app)

    /** Re-emits at midnight so "today" flows re-subscribe to the new date. */
    private val today = MutableStateFlow(LocalDate.now())

    init {
        viewModelScope.launch {
            while (true) {
                delay(30_000)
                val now = LocalDate.now()
                if (now != today.value) today.value = now
            }
        }
    }

    val settings: StateFlow<UserSettings> = repo.settings.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())

    val todaySteps: StateFlow<Int> = today
        .flatMapLatest { repo.observeDay(it) }
        .map { it?.steps ?: 0 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** 24 entries, index = hour of day. */
    val hourly: StateFlow<List<Int>> = today
        .flatMapLatest { repo.observeHours(it) }
        .map { rows ->
            val arr = IntArray(24)
            rows.forEach { arr[it.hour] = it.steps }
            arr.toList()
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), List(24) { 0 })

    /** Last 7 days ending today, oldest first, missing days filled with zero. */
    val week: StateFlow<List<DailySteps>> = today
        .flatMapLatest { t -> repo.observeRange(t.minusDays(6), t).map { fill(it, t, 7) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Last 30 days ending today, oldest first. */
    val month: StateFlow<List<DailySteps>> = today
        .flatMapLatest { t -> repo.observeRange(t.minusDays(29), t).map { fill(it, t, 30) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val stats: StateFlow<Stats> = combine(repo.observeAll(), today, settings) { all, t, s ->
        computeStats(all, t, s.dailyGoal)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Stats())

    private fun fill(rows: List<DailySteps>, end: LocalDate, days: Int): List<DailySteps> {
        val byDate = rows.associateBy { it.date }
        val goal = settings.value.dailyGoal
        return (days - 1 downTo 0).map { back ->
            val d = end.minusDays(back.toLong()).toString()
            byDate[d] ?: DailySteps(d, 0, goal)
        }
    }

    private fun computeStats(all: List<DailySteps>, t: LocalDate, currentGoal: Int): Stats {
        if (all.isEmpty()) return Stats()
        val byDate = all.associateBy { it.date }
        val best = all.maxByOrNull { it.steps }

        fun met(d: LocalDate): Boolean {
            val row = byDate[d.toString()] ?: return false
            return row.steps >= row.goal && row.steps > 0
        }

        // Current streak: walk back from today; today not yet met doesn't break the streak.
        var streak = 0
        var cursor = if (met(t)) t else t.minusDays(1)
        while (met(cursor)) {
            streak++
            cursor = cursor.minusDays(1)
        }

        // Best streak over all recorded days.
        var bestStreak = 0
        var run = 0
        var prev: LocalDate? = null
        for (row in all) {
            val d = LocalDate.parse(row.date)
            val ok = row.steps >= row.goal && row.steps > 0
            if (ok) {
                run = if (prev != null && prev.plusDays(1) == d) run + 1 else 1
                prev = d
                if (run > bestStreak) bestStreak = run
            } else {
                run = 0
                prev = null
            }
        }

        fun avg(days: Int): Int {
            val start = t.minusDays((days - 1).toLong())
            val sum = (0 until days).sumOf { byDate[start.plusDays(it.toLong()).toString()]?.steps ?: 0 }
            return sum / days
        }

        return Stats(
            currentStreak = streak,
            bestStreak = bestStreak,
            bestDaySteps = best?.steps ?: 0,
            bestDayDate = best?.date,
            weekAverage = avg(7),
            monthAverage = avg(30),
            lifetimeSteps = all.sumOf { it.steps.toLong() },
            daysGoalMet = all.count { it.steps >= it.goal && it.steps > 0 }
        )
    }

    fun setGoal(goal: Int) = viewModelScope.launch {
        repo.settings.update { it.copy(dailyGoal = goal) }
        repo.syncGoalForToday(goal)
    }

    fun setHeight(cm: Float) = viewModelScope.launch { repo.settings.update { it.copy(heightCm = cm) } }
    fun setWeight(kg: Float) = viewModelScope.launch { repo.settings.update { it.copy(weightKg = kg) } }
    fun setMetric(metric: Boolean) = viewModelScope.launch { repo.settings.update { it.copy(useMetric = metric) } }
    fun setGoalNotification(on: Boolean) =
        viewModelScope.launch { repo.settings.update { it.copy(goalNotification = on) } }

    fun setTracking(on: Boolean) {
        viewModelScope.launch {
            repo.settings.update { it.copy(trackingEnabled = on) }
            val ctx = getApplication<Application>()
            if (on) StepService.start(ctx) else StepService.stop(ctx)
        }
    }

    fun ensureServiceRunning() {
        viewModelScope.launch {
            if (repo.settings.current().trackingEnabled) StepService.start(getApplication())
        }
    }
}
