package com.hourlynotice.wear

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class FocusSessionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val endAt = WatchStorage.focusEndAt(context)
        if (endAt == 0L) return
        if (System.currentTimeMillis() < endAt) {
            WatchScheduler.reschedule(context)
            return
        }
        WatchStorage.setFocusEndAt(context, 0L)
        AlertReceiver.showTestNotification(context, "focus_complete")
        WatchScheduler.reschedule(context)
    }
}
