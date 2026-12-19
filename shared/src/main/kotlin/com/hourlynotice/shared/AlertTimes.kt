package com.hourlynotice.shared

import java.time.ZonedDateTime

object AlertTimes {
    fun nextAlert(now: ZonedDateTime, schedule: Schedule): ZonedDateTime? {
        for (dayOffset in 0..7) {
            val date = now.toLocalDate().plusDays(dayOffset.toLong())
            val candidates = schedule.effectiveProfiles().mapNotNull { profile ->
                if (profile.intervalMinutes == 0) return@mapNotNull null
                val dayBit = 1 shl (date.dayOfWeek.value - 1)
                if (profile.daysMask and dayBit == 0) return@mapNotNull null
                (0 until 1440 step profile.intervalMinutes)
                    .filter { it in profile.startMinutes..profile.endMinutes }
                    .map { date.atStartOfDay(now.zone).plusMinutes(it.toLong()) }
                    .firstOrNull { it.isAfter(now) }
            }
            candidates.minOrNull()?.let { return it }
        }
        return null
    }
}
