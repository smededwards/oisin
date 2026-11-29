package com.hourlynotice.wear

import android.Manifest
import android.annotation.SuppressLint
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import com.hourlynotice.shared.Schedule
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
        var clockNow by remember { mutableLongStateOf(System.currentTimeMillis()) }
        LaunchedEffect(focusEndAt) {
            while (focusEndAt > System.currentTimeMillis()) {
                clockNow = System.currentTimeMillis()
                delay(1000)
            }
            clockNow = System.currentTimeMillis()
        }
        Scaffold(containerColor = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.fillMaxSize().padding(it).verticalScroll(rememberScrollState()).padding(horizontal = 30.dp, vertical = 8.dp).padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            if (focusScreen) {
                Text("Focus session", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                if (focusEndAt > clockNow) {
                    Text("Time remaining", style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                    Text(formatRemaining(focusEndAt - clockNow), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
                    Text("Normal nudges paused", textAlign = TextAlign.Center)
                    Button(modifier = Modifier.fillMaxWidth().height(40.dp), onClick = onEndFocus) { Text("End focus") }
                } else {
                    Text("Pause nudges for:", textAlign = TextAlign.Center)
                    listOf(10, 25, 45, 60).chunked(2).forEach { durations ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            durations.forEach { minutes ->
                                Button(modifier = Modifier.weight(1f).height(40.dp), onClick = { onStartFocus(minutes) }) {
                                    Text("$minutes", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }
                Button(modifier = Modifier.fillMaxWidth().height(36.dp), onClick = onCloseFocus) { Text("Back", textAlign = TextAlign.Center) }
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
                    Text("%02d:%02d–%02d:%02d".format(schedule.startMinutes / 60, schedule.startMinutes % 60, schedule.endMinutes / 60, schedule.endMinutes % 60))
                    Text("Every ${schedule.intervalMinutes} minutes")
                    if (focusEndAt > clockNow) {
                        Text("Focus · ${formatRemaining(focusEndAt - clockNow)}", color = MaterialTheme.colorScheme.primary)
                        Text("Normal nudges paused", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            Button(modifier = Modifier.fillMaxWidth().height(40.dp), onClick = onOpenFocus) { Text(if (focusEndAt > clockNow) "Focus · ${formatRemaining(focusEndAt - clockNow)}" else "Focus") }
            Button(modifier = Modifier.fillMaxWidth().height(40.dp), onClick = onTogglePause) { Text(if (schedule.paused) "Resume" else "Pause") }
            }
        }
    }
}

private fun formatRemaining(millis: Long): String {
    val seconds = (millis.coerceAtLeast(0L) + 999L) / 1000L
    return "%02d:%02d".format(seconds / 60, seconds % 60)
}
