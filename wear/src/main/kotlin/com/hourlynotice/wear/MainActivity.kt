package com.hourlynotice.wear

import android.Manifest
import android.annotation.SuppressLint
import android.app.TimePickerDialog
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.PI
import com.hourlynotice.shared.Schedule
import java.time.LocalDateTime
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private var schedule by mutableStateOf(Schedule())
    private var focusEndAt by mutableLongStateOf(0L)
    private var focusScreen by mutableStateOf(false)
    @SuppressLint("InvalidFragmentVersionForActivityResult")
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        refreshSchedule()
        if (Build.VERSION.SDK_INT >= 33) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        setContent { OisinTheme { WatchScreen(schedule, focusEndAt, focusScreen, ::togglePause, { focusScreen = true }, { focusScreen = false }, { startFocus(it); focusScreen = false }, ::endFocus) } }
    }

    override fun onResume() {
        super.onResume()
        refreshSchedule()
    }

    private fun refreshSchedule() {
        schedule = WatchStorage.load(this)
        focusEndAt = WatchStorage.focusEndAt(this)
        WatchScheduler.reschedule(this, schedule)
    }

    private fun togglePause() {
        schedule = schedule.copy(paused = !schedule.paused)
        WatchStorage.save(this, schedule)
        WatchScheduler.reschedule(this, schedule)
    }

    private fun startFocus(minutes: Int) {
        focusEndAt = System.currentTimeMillis() + minutes * 60_000L
        WatchStorage.setFocusEndAt(this, focusEndAt)
        WatchScheduler.reschedule(this, schedule)
    }

    private fun endFocus() {
        focusEndAt = 0L
        WatchStorage.setFocusEndAt(this, 0L)
        WatchScheduler.reschedule(this, schedule)
    }
}

@androidx.compose.runtime.Composable
private fun WatchScreen(
    schedule: Schedule,
    focusEndAt: Long,
    focusScreen: Boolean,
    onTogglePause: () -> Unit,
    onOpenFocus: () -> Unit,
    onCloseFocus: () -> Unit,
    onStartFocus: (Int) -> Unit,
    onEndFocus: () -> Unit,
) {
        var showCustomDuration by remember { mutableStateOf(false) }
        var clockNow by remember { mutableLongStateOf(System.currentTimeMillis()) }
        LaunchedEffect(focusEndAt) {
            while (focusEndAt > System.currentTimeMillis()) {
                clockNow = System.currentTimeMillis()
                delay(1000)
            }
            clockNow = System.currentTimeMillis()
        }
        Scaffold(containerColor = MaterialTheme.colorScheme.background) { insets ->
        BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(insets)) {
        val sidePadding = minOf(24.dp, maxWidth * 0.08f)
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = sidePadding, vertical = 8.dp).padding(bottom = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            if (focusScreen) {
                Text("Focus", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                if (focusEndAt > clockNow) {
                    Text(formatRemaining(focusEndAt - clockNow), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
                    Text("Nudges paused", textAlign = TextAlign.Center)
                    Button(modifier = Modifier.fillMaxWidth().height(48.dp), onClick = onEndFocus) { Text("End focus") }
                } else {
                    Text("Pause nudges", textAlign = TextAlign.Center)
                    listOf(10, 25, 45, 60).chunked(2).forEach { durations ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            durations.forEach { minutes ->
                                FilledTonalButton(
                                    modifier = Modifier.weight(1f).height(48.dp).semantics {
                                        contentDescription = "$minutes minute focus session"
                                    },
                                    onClick = { onStartFocus(minutes) },
                                ) {
                                    Text("$minutes", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                    Button(modifier = Modifier.fillMaxWidth().height(48.dp), onClick = { showCustomDuration = true }) {
                        Text("Custom")
                    }
                }
                Button(modifier = Modifier.fillMaxWidth().height(48.dp), onClick = onCloseFocus) { Text("Back", textAlign = TextAlign.Center) }
            } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Image(
                    painter = painterResource(com.hourlynotice.wear.R.drawable.ic_launcher),
                    contentDescription = "Oisin icon",
                    modifier = Modifier.size(32.dp),
                )
                Text("Oisin", style = MaterialTheme.typography.titleMedium)
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(9.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(if (schedule.paused || !schedule.active) "Paused" else "Active", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    val profile = schedule.profileAt(LocalDateTime.now())
                    Text(profile?.name ?: "Quiet hours")
                    if (profile != null) {
                        Text("%02d:%02d–%02d:%02d".format(profile.startMinutes / 60, profile.startMinutes % 60, profile.endMinutes / 60, profile.endMinutes % 60))
                        Text(if (profile.intervalMinutes == 0) "Nudges off" else "Every ${profile.intervalMinutes}m")
                    }
                    if (focusEndAt > clockNow) {
                        Text("Focus · ${formatRemaining(focusEndAt - clockNow)}", color = MaterialTheme.colorScheme.primary)
                        Text("Nudges paused", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            Button(modifier = Modifier.fillMaxWidth().height(48.dp), onClick = onOpenFocus) { Text(if (focusEndAt > clockNow) "Focus · ${formatRemaining(focusEndAt - clockNow)}" else "Focus") }
            FilledTonalButton(modifier = Modifier.fillMaxWidth().height(48.dp), onClick = onTogglePause) { Text(if (schedule.paused) "Resume" else "Pause") }
            }
        }
        }
        if (showCustomDuration) {
            CustomFocusDurationDialog(
                onDismiss = { showCustomDuration = false },
                onStart = { minutes ->
                    onStartFocus(minutes)
                    showCustomDuration = false
                },
            )
        }
    }
}

@androidx.compose.runtime.Composable
private fun CustomFocusDurationDialog(onDismiss: () -> Unit, onStart: (Int) -> Unit) {
    var minutes by remember { mutableStateOf(0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom focus") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Drag to choose 1–60 min", textAlign = TextAlign.Center)
                MinuteDial(minutes, { minutes = it }, 170.dp)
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
        val radius = size.minDimension * 0.34f
        drawCircle(primary.copy(alpha = 0.12f), radius = radius * 1.18f, center = center)
        drawCircle(primary, radius = radius * 1.18f, center = center, style = Stroke(width = 2.dp.toPx()))
        for (tick in 0..60 step 5) {
            val angle = (tick / 60f * 2f * PI - PI / 2f).toFloat()
            val outer = androidx.compose.ui.geometry.Offset(center.x + cos(angle) * radius, center.y + sin(angle) * radius)
            val innerRadius = if (tick % 15 == 0) radius * 0.84f else radius * 0.9f
            val inner = androidx.compose.ui.geometry.Offset(center.x + cos(angle) * innerRadius, center.y + sin(angle) * innerRadius)
            drawLine(primary, inner, outer, strokeWidth = if (tick % 15 == 0) 3.dp.toPx() else 1.5.dp.toPx())
        }
        val handAngle = (minutes / 60f * 2f * PI - PI / 2f).toFloat()
        val handEnd = androidx.compose.ui.geometry.Offset(center.x + cos(handAngle) * radius * 0.76f, center.y + sin(handAngle) * radius * 0.76f)
        drawLine(primary, center, handEnd, strokeWidth = 5.dp.toPx())
        drawCircle(primary, radius = 5.dp.toPx(), center = center)
        val paint = android.graphics.Paint().apply {
            color = labelColor.value.toInt()
            textAlign = android.graphics.Paint.Align.CENTER
            textSize = 12.dp.toPx()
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
