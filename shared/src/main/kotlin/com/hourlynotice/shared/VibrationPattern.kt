package com.hourlynotice.shared

data class VibrationPattern(
    val id: String,
    val label: String,
    val timings: LongArray,
)

object VibrationPatterns {
    val test = listOf(
        VibrationPattern("double_short", "Quarter hour: 100 / 300 / 100 ms", longArrayOf(0, 100, 300, 100)),
        VibrationPattern("triple_short", "Half hour: 200 / 300 / 200 ms", longArrayOf(0, 200, 300, 200)),
        VibrationPattern("hourly_notice_five_pulse", "Hour: 300 / 300 / 300 ms", longArrayOf(0, 300, 300, 300)),
    )

    val all = listOf(
        VibrationPattern("focus_complete", "Focus session complete", longArrayOf(0, 600, 300, 600)),
        VibrationPattern("single_short", "Single short", longArrayOf(0, 350)),
        VibrationPattern("single_long", "Single long", longArrayOf(0, 1400)),
        VibrationPattern("double_short", "Double short", longArrayOf(0, 100, 300, 100)),
        VibrationPattern("triple_short", "Triple short", longArrayOf(0, 200, 300, 200)),
        VibrationPattern(
            "hourly_notice_five_pulse",
            "Hourly: three pulses",
            longArrayOf(0, 300, 300, 300),
        ),
        VibrationPattern("short_long", "Short then long", longArrayOf(0, 300, 900, 1400)),
        VibrationPattern("long_short", "Long then short", longArrayOf(0, 1400, 900, 300)),
        VibrationPattern("double_long", "Double long", longArrayOf(0, 900, 900, 900)),
        VibrationPattern("escalating", "Escalating three", longArrayOf(0, 250, 700, 600, 700, 1000)),
    )

    fun byId(id: String?): VibrationPattern = all.firstOrNull { it.id == id } ?: all[1]
}
