package com.hourlynotice.shared

import java.time.LocalDateTime

data class Schedule(
    val active: Boolean = true,
    val startMinutes: Int = 9 * 60,
    val endMinutes: Int = 17 * 60,
    val daysMask: Int = 0b0011111,
    val intervalMinutes: Int = 60,
    val paused: Boolean = false,
    val profiles: List<ScheduleProfile> = emptyList(),
) {
    fun isValid(): Boolean =
        startMinutes in 0..1439 && endMinutes in 1..1440 && startMinutes < endMinutes && daysMask != 0 && intervalMinutes in setOf(15, 30, 60) && effectiveProfiles().all { it.isValid() }

    fun effectiveProfiles(): List<ScheduleProfile> = profiles.ifEmpty {
        listOf(ScheduleProfile("Schedule", startMinutes, endMinutes, daysMask, intervalMinutes))
    }

    fun profileAt(now: LocalDateTime): ScheduleProfile? {
        if (!active || paused) return null
        val day = 1 shl (now.dayOfWeek.value - 1)
        val minute = now.hour * 60 + now.minute
        val matching = effectiveProfiles().filter {
            it.daysMask and day != 0 && minute in it.startMinutes..it.endMinutes
        }
        return matching.firstOrNull { it.intervalMinutes > 0 } ?: matching.firstOrNull()
    }

    fun isActiveAt(now: LocalDateTime): Boolean {
        return profileAt(now)?.intervalMinutes?.let { it > 0 } == true
    }

    fun encode(): String = listOf(
        active,
        startMinutes,
        endMinutes,
        daysMask,
        intervalMinutes,
        paused,
        profiles.takeIf { it.isNotEmpty() }?.joinToString(";") { it.encode() },
    ).filterNotNull().joinToString("|")

    companion object {
        fun decode(value: String?): Schedule {
            if (value == null) return Schedule(profiles = defaultProfiles())
            return runCatching {
                val parts = value.split('|')
                require(parts.size == 6 || parts.size == 7)
                Schedule(
                    active = parts[0].toBooleanStrict(),
                    startMinutes = parts[1].toInt(),
                    endMinutes = parts[2].toInt(),
                    daysMask = parts[3].toInt(),
                    intervalMinutes = parts[4].let {
                        when (it) {
                            "true" -> 30
                            "false" -> 60
                            else -> it.toInt()
                        }
                    },
                    paused = parts[5].toBooleanStrict(),
                    profiles = if (parts.size == 7) parts[6].split(';').map { ScheduleProfile.decode(it) } else emptyList(),
                ).also { require(it.isValid()) }
            }.getOrDefault(Schedule())
        }
    }
}

data class ScheduleProfile(
    val name: String,
    val startMinutes: Int,
    val endMinutes: Int,
    val daysMask: Int,
    val intervalMinutes: Int,
) {
    fun isValid(): Boolean =
        startMinutes in 0..1439 && endMinutes in 1..1440 && startMinutes < endMinutes && daysMask != 0 && intervalMinutes in setOf(0, 15, 30, 60)

    fun encode(): String = listOf(name, startMinutes, endMinutes, daysMask, intervalMinutes).joinToString(",")

    companion object {
        fun decode(value: String): ScheduleProfile {
            val parts = value.split(',')
            require(parts.size == 5)
            return ScheduleProfile(parts[0], parts[1].toInt(), parts[2].toInt(), parts[3].toInt(), parts[4].toInt())
        }
    }
}

fun defaultProfiles() = listOf(
    ScheduleProfile("Weekday morning", 9 * 60, 12 * 60, 0b0011111, 30),
    ScheduleProfile("Weekday afternoon", 12 * 60, 17 * 60, 0b0011111, 30),
    ScheduleProfile("Weekday evening", 17 * 60, 22 * 60, 0b0011111, 60),
    ScheduleProfile("Weekday night", 22 * 60, 23 * 60 + 59, 0b0011111, 60),
    ScheduleProfile("Weekend morning", 8 * 60, 12 * 60, 0b1100000, 30),
    ScheduleProfile("Weekend afternoon", 12 * 60, 18 * 60, 0b1100000, 30),
    ScheduleProfile("Weekend evening", 18 * 60, 22 * 60, 0b1100000, 60),
    ScheduleProfile("Weekend night", 22 * 60, 23 * 60 + 59, 0b1100000, 60),
)
