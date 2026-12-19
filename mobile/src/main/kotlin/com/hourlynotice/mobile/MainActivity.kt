package com.hourlynotice.mobile

import android.app.TimePickerDialog
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.PI
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.hourlynotice.shared.AlertTimes
import com.hourlynotice.shared.Schedule
import com.hourlynotice.shared.ScheduleProfile
import com.hourlynotice.shared.defaultProfiles
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val preferences by lazy { getSharedPreferences("schedule", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            OisinTheme {
                ScheduleScreen(
                    initial = loadSchedule(),
                    onSave = ::saveAndSync,
                    focusEndAt = preferences.getLong("focus_end_at", 0L),
                    onFocusChanged = ::setFocusSession,
                )
            }
        }
    }

    private fun loadSchedule() = Schedule.decode(preferences.getString("value", null)).let { schedule ->
        val oldProfiles = schedule.profiles.associateBy { it.name }
        val hasPreviousFourProfileSetup = listOf(
            "Workday", "Workday evening", "Weekend day", "Weekend evening",
        ).all(oldProfiles::containsKey)
        if (schedule.profiles.isEmpty()) {
            schedule.copy(profiles = defaultProfiles())
        } else if (hasPreviousFourProfileSetup) {
            val weekdayDayInterval = oldProfiles.getValue("Workday").intervalMinutes
            val weekdayEveningInterval = oldProfiles.getValue("Workday evening").intervalMinutes
            val weekendDayInterval = oldProfiles.getValue("Weekend day").intervalMinutes
            val weekendEveningInterval = oldProfiles.getValue("Weekend evening").intervalMinutes
            schedule.copy(profiles = defaultProfiles().map { profile ->
                profile.copy(
                    intervalMinutes = when (profile.name) {
                        "Weekday evening" -> weekdayEveningInterval
                        "Weekday night", "Weekend night" -> 60
                        "Weekend evening" -> weekendEveningInterval
                        else -> if (profile.name.startsWith("Weekday")) weekdayDayInterval else weekendDayInterval
                    },
                )
            })
        } else if (schedule.profiles.any { it.name.startsWith("Weekday ") } &&
            schedule.profiles.none { it.name == "Weekday night" }
        ) {
            val weekdayNight = defaultProfiles().first { it.name == "Weekday night" }
            schedule.copy(profiles = schedule.profiles + weekdayNight)
        } else schedule
    }

    private fun saveAndSync(schedule: Schedule) {
        preferences.edit().putString("value", schedule.encode()).apply()
        val request = PutDataMapRequest.create("/hourly_notice/schedule").apply {
            dataMap.putString("value", schedule.encode())
        }.asPutDataRequest().setUrgent()
        Wearable.getDataClient(this).putDataItem(request)
    }

    private fun setFocusSession(endAt: Long) {
        preferences.edit().putLong("focus_end_at", endAt).apply()
        val request = PutDataMapRequest.create("/hourly_notice/focus").apply {
            dataMap.putLong("end_at", endAt)
        }.asPutDataRequest().setUrgent()
        Wearable.getDataClient(this).putDataItem(request)
    }

}


@androidx.compose.runtime.Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun ScheduleScreen(
    initial: Schedule,
    onSave: (Schedule) -> Unit,
    focusEndAt: Long,
    onFocusChanged: (Long) -> Unit,
) {
    var schedule by remember { mutableStateOf(initial) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val valid = schedule.isValid()
    var focusEnd by remember { mutableStateOf(focusEndAt) }
    var clockNow by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showCustomFocusDialog by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableStateOf(0) }
    var expandedProfile by remember { mutableStateOf(0) }
    LaunchedEffect(focusEnd) {
        while (focusEnd > System.currentTimeMillis()) {
            clockNow = System.currentTimeMillis()
            delay(1000)
        }
        clockNow = System.currentTimeMillis()
    }
    val nextNudge = if (valid && schedule.active) {
        val now = ZonedDateTime.now(ZoneId.systemDefault())
        val reference = if (focusEnd > clockNow) {
            ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(focusEnd), now.zone)
        } else now
        AlertTimes.nextAlert(reference, schedule)
            ?.format(DateTimeFormatter.ofPattern("HH:mm"))
    } else null

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp, vertical = 12.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                androidx.compose.foundation.Image(
                    painter = painterResource(com.hourlynotice.mobile.R.drawable.ic_launcher),
                    contentDescription = "Oisin icon",
                    modifier = Modifier.size(56.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text("Oisin", style = MaterialTheme.typography.headlineSmall)
                }
            }
            TabRow(selectedTabIndex = selectedTab) {
                listOf("Overview", "Profiles").forEachIndexed { index, label ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = { Text(label) },
                    )
                }
            }
            if (selectedTab == 0) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(if (schedule.active) "Active" else "Paused", style = MaterialTheme.typography.titleMedium)
                        if (nextNudge != null) {
                            Text("Next nudge", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Text(nextNudge, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
                        } else if (schedule.active) {
                            Text("No nudges scheduled", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    Switch(
                        modifier = Modifier.semantics {
                            contentDescription = "Scheduled alerts"
                            stateDescription = if (schedule.active) "Enabled" else "Muted"
                        },
                        checked = schedule.active,
                        onCheckedChange = { schedule = schedule.copy(active = it) },
                    )
                }
            }

            Card {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Focus", style = MaterialTheme.typography.titleMedium)
                    if (focusEnd > clockNow) {
                        Text(formatRemaining(focusEnd - clockNow), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                        Text("Paused until ${java.time.Instant.ofEpochMilli(focusEnd).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))}")
                        Button(modifier = Modifier.fillMaxWidth(), onClick = {
                            focusEnd = 0L
                            onFocusChanged(0L)
                        }) { Text("End focus") }
                    } else {
                        Text("Pause normal nudges for:")
                        listOf(10, 25, 45, 60).chunked(2).forEach { durations ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                durations.forEach { minutes ->
                                    FilledTonalButton(modifier = Modifier.weight(1f), onClick = {
                                        focusEnd = System.currentTimeMillis() + minutes * 60_000L
                                        onFocusChanged(focusEnd)
                                    }) { Text("$minutes min", maxLines = 1) }
                                }
                            }
                        }
                        Button(modifier = Modifier.fillMaxWidth(), onClick = {
                            showCustomFocusDialog = true
                        }) {
                            Text("Custom")
                        }
                    }
                }
            }
            } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Profiles", style = MaterialTheme.typography.titleLarge)
                }
                listOf("Weekday", "Weekend").forEach { section ->
                    val profiles = schedule.profiles.withIndex().filter { (_, profile) ->
                        profile.name.startsWith("$section ")
                    }
                    if (profiles.isNotEmpty()) {
                        Text(section, style = MaterialTheme.typography.titleMedium)
                        profiles.forEach { (index, profile) ->
                            val expanded = expandedProfile == index
                            Card(
                                onClick = { expandedProfile = if (expanded) -1 else index },
                                colors = CardDefaults.cardColors(
                                    containerColor = if (expanded) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface,
                                ),
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(profile.name.removePrefix("$section ").replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleMedium)
                                            val durationSummary = if (profile.intervalMinutes == 0) "Off" else "${profile.intervalMinutes}m"
                                            Text("%02d:%02d–%02d:%02d · %s".format(
                                                profile.startMinutes / 60, profile.startMinutes % 60,
                                                profile.endMinutes / 60, profile.endMinutes % 60,
                                                durationSummary,
                                            ), color = MaterialTheme.colorScheme.primary)
                                        }
                                        Text(if (expanded) "Hide" else "Edit", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                    }
                                    if (expanded) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            TimeButton("Starts", profile.startMinutes, Modifier.weight(1f)) { selected ->
                                                val updated = profile.copy(startMinutes = selected)
                                                schedule = schedule.copy(profiles = schedule.profiles.toMutableList().also { it[index] = updated })
                                            }
                                            TimeButton("Ends", profile.endMinutes, Modifier.weight(1f)) { selected ->
                                                val updated = profile.copy(endMinutes = selected)
                                                schedule = schedule.copy(profiles = schedule.profiles.toMutableList().also { it[index] = updated })
                                            }
                                        }
                                        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface)
                                        Text("Duration", style = MaterialTheme.typography.labelLarge)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            listOf(0, 15, 30, 60).forEach { interval ->
                                                Button(
                                                    modifier = Modifier.weight(1f),
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = if (profile.intervalMinutes == interval) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
                                                        contentColor = if (profile.intervalMinutes == interval) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
                                                    ),
                                                    onClick = {
                                                        val updated = profile.copy(intervalMinutes = interval)
                                                        schedule = schedule.copy(profiles = schedule.profiles.toMutableList().also { it[index] = updated })
                                                    },
                                                ) { Text(if (interval == 0) "Off" else "${interval}m", maxLines = 1, softWrap = false) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (!valid) Text("Select a day and valid times.", color = MaterialTheme.colorScheme.error)
            Button(
                modifier = Modifier.fillMaxWidth(),
                enabled = valid,
                onClick = {
                    onSave(schedule)
                    val next = AlertTimes.nextAlert(ZonedDateTime.now(ZoneId.systemDefault()), schedule)
                    val message = "Saved - next nudge at ${next?.format(DateTimeFormatter.ofPattern("HH:mm")) ?: "--:--"}"
                    scope.launch { snackbarHostState.showSnackbar(message) }
                },
            ) { Text("Save") }
            }
        }
    }
    if (showCustomFocusDialog) {
        CustomFocusDurationDialog(
            onDismiss = { showCustomFocusDialog = false },
            onStart = { duration ->
                focusEnd = System.currentTimeMillis() + duration * 60_000L
                onFocusChanged(focusEnd)
                showCustomFocusDialog = false
            },
        )
    }
}

@androidx.compose.runtime.Composable
private fun CustomFocusDurationDialog(onDismiss: () -> Unit, onStart: (Int) -> Unit) {
    var minutes by remember { mutableStateOf(0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom focus") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Drag to choose 1–60 min.")
                MinuteDial(minutes = minutes, onMinutesChanged = { minutes = it }, dialSize = 240.dp)
            }
        },
        confirmButton = { TextButton(enabled = minutes > 0, onClick = { onStart(minutes) }) { Text("Start") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@androidx.compose.runtime.Composable
private fun MinuteDial(minutes: Int, onMinutesChanged: (Int) -> Unit, dialSize: androidx.compose.ui.unit.Dp) {
    val primary = MaterialTheme.colorScheme.primary
    val labelColor = MaterialTheme.colorScheme.onSurface
    Canvas(
        modifier = Modifier.size(dialSize).semantics {
                contentDescription = "Focus duration dial, $minutes minutes"
                progressBarRangeInfo = ProgressBarRangeInfo(minutes.toFloat(), 0f..60f, steps = 59)
                setProgress { value ->
                    onMinutesChanged(value.roundToInt().coerceIn(0, 60))
                    true
                }
            }.pointerInput(Unit) {
            detectDragGestures(
                onDragStart = { onMinutesChanged(angleToMinute(it, size.width.toFloat(), size.height.toFloat())) },
                onDrag = { change, _ ->
                    onMinutesChanged(angleToMinute(change.position, size.width.toFloat(), size.height.toFloat()))
                },
            )
        },
    ) {
        val center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension * 0.38f
        drawCircle(primary.copy(alpha = 0.12f), radius = radius * 1.18f, center = center)
        drawCircle(primary, radius = radius * 1.18f, center = center, style = Stroke(width = 3.dp.toPx()))
        for (tick in 0..60 step 5) {
            val angle = (tick / 60f * 2f * PI - PI / 2f).toFloat()
            val outer = androidx.compose.ui.geometry.Offset(center.x + cos(angle) * radius, center.y + sin(angle) * radius)
            val innerRadius = if (tick % 15 == 0) radius * 0.86f else radius * 0.91f
            val inner = androidx.compose.ui.geometry.Offset(center.x + cos(angle) * innerRadius, center.y + sin(angle) * innerRadius)
            drawLine(primary, inner, outer, strokeWidth = if (tick % 15 == 0) 4.dp.toPx() else 2.dp.toPx())
        }
        val handAngle = (minutes / 60f * 2f * PI - PI / 2f).toFloat()
        val handEnd = androidx.compose.ui.geometry.Offset(center.x + cos(handAngle) * radius * 0.78f, center.y + sin(handAngle) * radius * 0.78f)
        drawLine(primary, center, handEnd, strokeWidth = 6.dp.toPx())
        drawCircle(primary, radius = 7.dp.toPx(), center = center)
        val paint = android.graphics.Paint().apply {
            color = labelColor.value.toInt()
            textAlign = android.graphics.Paint.Align.CENTER
            textSize = 16.dp.toPx()
            isAntiAlias = true
        }
        for ((label, angleDegrees) in listOf("0 / 60" to -90f, "15" to 0f, "30" to 90f, "45" to 180f)) {
            val angle = Math.toRadians(angleDegrees.toDouble()).toFloat()
            val x = center.x + cos(angle) * radius * 1.34f
            val y = center.y + sin(angle) * radius * 1.34f - (paint.ascent() + paint.descent()) / 2f
            drawContext.canvas.nativeCanvas.drawText(label, x, y, paint)
        }
    }
}

private fun angleToMinute(position: androidx.compose.ui.geometry.Offset, width: Float, height: Float): Int {
    val dx = position.x - width / 2f
    val dy = position.y - height / 2f
    var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())) + 90.0
    if (angle < 0) angle += 360.0
    val minute = (angle / 360.0 * 60.0).roundToInt().coerceIn(0, 60)
    return if (minute == 0) 60 else minute
}

private fun formatRemaining(millis: Long): String {
    val seconds = (millis.coerceAtLeast(0L) + 999L) / 1000L
    return if (seconds >= 3600) "%02d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60)
    else "%02d:%02d".format(seconds / 60, seconds % 60)
}

@androidx.compose.runtime.Composable
private fun TimeButton(label: String, minutes: Int, modifier: Modifier = Modifier, onSelected: (Int) -> Unit) {
    val hour = minutes / 60
    val minute = minutes % 60
    val context = androidx.compose.ui.platform.LocalContext.current
    Button(modifier = modifier, onClick = {
        TimePickerDialog(context, com.hourlynotice.mobile.R.style.Theme_HourlyNotice_TimePicker, { _, selectedHour, selectedMinute ->
            onSelected(selectedHour * 60 + selectedMinute)
        }, hour, minute, true).show()
}) { Text("$label  %02d:%02d".format(hour, minute)) }
}
