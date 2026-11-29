package com.hourlynotice.wear

import android.content.Context
import com.hourlynotice.shared.Schedule

internal object WatchStorage {
    private const val PREFS = "schedule"
    private const val VALUE = "value"
    private const val FOCUS_END_AT = "focus_end_at"

    fun load(context: Context): Schedule =
        Schedule.decode(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(VALUE, null))

    fun save(context: Context, schedule: Schedule) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(VALUE, schedule.encode()).apply()
    }

    fun focusEndAt(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(FOCUS_END_AT, 0L)

    fun setFocusEndAt(context: Context, endAt: Long) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(FOCUS_END_AT, endAt).apply()
    }
}
