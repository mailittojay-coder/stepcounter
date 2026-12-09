package com.example.stepcounter.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

private enum class Tab(val label: String, val icon: ImageVector) {
    Today("Today", Icons.Filled.DirectionsWalk),
    History("History", Icons.Filled.History),
    Settings("Settings", Icons.Filled.Settings)
}

private fun Int.fmt(): String = NumberFormat.getIntegerInstance().format(this)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StepApp(vm: StepViewModel, hasPermission: Boolean, onRequestPermission: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(Tab.Today) }
    Scaffold(
        topBar = { TopAppBar(title = { Text("Steps") }) },
        bottomBar = {
            NavigationBar {
                Tab.values().forEach {
                    NavigationBarItem(
                        selected = tab == it,
                        onClick = { tab = it },
                        icon = { Icon(it.icon, contentDescription = it.label) },
                        label = { Text(it.label) }
                    )
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (!hasPermission) PermissionBanner(onRequestPermission)
            when (tab) {
                Tab.Today -> TodayScreen(vm)
                Tab.History -> HistoryScreen(vm)
                Tab.Settings -> SettingsScreen(vm)
            }
        }
    }
}

@Composable
private fun PermissionBanner(onRequest: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().padding(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                "Physical activity permission needed",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Text(
                "Steps can't be counted until you allow it.",
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Spacer(Modifier.height(8.dp))
            Button(onClick = onRequest) { Text("Grant permission") }
        }
    }
}

// ---------------------------------------------------------------- Today

@Composable
private fun TodayScreen(vm: StepViewModel) {
    val steps by vm.todaySteps.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val hourly by vm.hourly.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()

    val distance = settings.distanceKm(steps)
    val distanceText = if (settings.useMetric) {
        String.format(Locale.getDefault(), "%.2f km", distance)
    } else {
        String.format(Locale.getDefault(), "%.2f mi", distance * 0.621371f)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM")),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        ProgressRing(steps, settings.dailyGoal)

        val remaining = (settings.dailyGoal - steps).coerceAtLeast(0)
        Text(
            if (remaining == 0) "Goal reached — keep going!" else "${remaining.fmt()} steps to go",
            style = MaterialTheme.typography.titleMedium
        )

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard(Icons.Filled.Place, distanceText, "Distance", Modifier.weight(1f))
            StatCard(
                Icons.Filled.LocalFireDepartment,
                "${settings.calories(steps).roundToInt()} kcal", "Calories", Modifier.weight(1f)
            )
            StatCard(
                Icons.Filled.Timer, "${settings.activeMinutes(steps)} min", "Active", Modifier.weight(1f)
            )
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Today by hour", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(12.dp))
                BarChart(
                    values = hourly,
                    labels = (0 until 24).map { if (it % 6 == 0) "%02d".format(it) else "" }
                )
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Row(
                Modifier.padding(16.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MiniStat("${stats.currentStreak}", "Day streak")
                MiniStat(stats.weekAverage.fmt(), "7-day avg")
                MiniStat(stats.bestDaySteps.fmt(), "Best day")
            }
        }
    }
}

@Composable
private fun StatCard(icon: ImageVector, value: String, label: String, modifier: Modifier = Modifier) {
    Card(modifier) {
        Column(
            Modifier.padding(12.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Text(
                label, style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MiniStat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// -------------------------------------------------------------- History

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HistoryScreen(vm: StepViewModel) {
    val week by vm.week.collectAsStateWithLifecycle()
    val month by vm.month.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var showMonth by rememberSaveable { mutableStateOf(false) }

    val data = if (showMonth) month else week
    val labels = data.map {
        val d = LocalDate.parse(it.date)
        if (showMonth) {
            if (d.dayOfMonth % 5 == 0) d.dayOfMonth.toString() else ""
        } else {
            d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(3)
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !showMonth, onClick = { showMonth = false }, label = { Text("7 days") })
                FilterChip(selected = showMonth, onClick = { showMonth = true }, label = { Text("30 days") })
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        if (showMonth) "Last 30 days" else "Last 7 days",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        "Dashed line = daily goal (${settings.dailyGoal.fmt()})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    BarChart(data.map { it.steps }, labels, goal = settings.dailyGoal, height = 180.dp)
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Records & streaks", style = MaterialTheme.typography.titleMedium)
                    RecordRow("Current streak", "${stats.currentStreak} days")
                    RecordRow("Best streak", "${stats.bestStreak} days")
                    RecordRow(
                        "Best day",
                        "${stats.bestDaySteps.fmt()}" + (stats.bestDayDate?.let { " ($it)" } ?: "")
                    )
                    RecordRow("7-day average", stats.weekAverage.fmt())
                    RecordRow("30-day average", stats.monthAverage.fmt())
                    RecordRow("Days goal met", "${stats.daysGoalMet}")
                    RecordRow("Lifetime steps", stats.lifetimeSteps.let { NumberFormat.getIntegerInstance().format(it) })
                }
            }
        }
        item { Text("Daily log", style = MaterialTheme.typography.titleMedium) }
        items(month.reversed()) { day ->
            val d = LocalDate.parse(day.date)
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(d.format(DateTimeFormatter.ofPattern("EEE, d MMM")))
                        Text(day.steps.fmt(), style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { if (day.goal > 0) (day.steps.toFloat() / day.goal).coerceIn(0f, 1f) else 0f },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun RecordRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

// ------------------------------------------------------------- Settings

@Composable
private fun SettingsScreen(vm: StepViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Tracking", style = MaterialTheme.typography.titleMedium)
        SwitchRow("Count steps in background", s.trackingEnabled) { vm.setTracking(it) }
        SwitchRow("Notify when goal is reached", s.goalNotification) { vm.setGoalNotification(it) }

        Spacer(Modifier.height(8.dp))
        Text("Goal & profile", style = MaterialTheme.typography.titleMedium)
        ValueRow("Daily goal", "${s.dailyGoal.fmt()} steps") { dialog = "goal" }
        ValueRow("Height", "${s.heightCm.roundToInt()} cm") { dialog = "height" }
        ValueRow("Weight", "${s.weightKg.roundToInt()} kg") { dialog = "weight" }
        Text(
            "Height and weight are used only to estimate distance and calories.",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(8.dp))
        Text("Units", style = MaterialTheme.typography.titleMedium)
        SwitchRow("Use metric (km)", s.useMetric) { vm.setMetric(it) }
    }

    when (dialog) {
        "goal" -> NumberDialog("Daily goal (steps)", s.dailyGoal.toString(), { dialog = null }) {
            it.toIntOrNull()?.takeIf { v -> v in 500..100_000 }?.let(vm::setGoal)
        }
        "height" -> NumberDialog("Height (cm)", s.heightCm.roundToInt().toString(), { dialog = null }) {
            it.toFloatOrNull()?.takeIf { v -> v in 80f..250f }?.let(vm::setHeight)
        }
        "weight" -> NumberDialog("Weight (kg)", s.weightKg.roundToInt().toString(), { dialog = null }) {
            it.toFloatOrNull()?.takeIf { v -> v in 20f..300f }?.let(vm::setWeight)
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun ValueRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label)
        TextButton(onClick = onClick) { Text(value) }
    }
}

@Composable
private fun NumberDialog(
    title: String,
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.filter { c -> c.isDigit() || c == '.' } },
                singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = KeyboardType.Number
                )
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text); onDismiss() }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
