package com.hourlynotice.shared

data class VibrationPattern(
    val id: String,
    val label: String,
    val timings: LongArray,
)

object VibrationPatterns {
    val test = listOf(
        150, 250, 350,
    ).map { pulse ->
        VibrationPattern("pulse_$pulse", "$pulse / 300 / $pulse ms", longArrayOf(0, pulse.toLong(), 300, pulse.toLong()))
    }

    val all = listOf(
        VibrationPattern("focus_complete", "Focus session complete", longArrayOf(0, 600, 300, 600)),
        VibrationPattern("single_short", "Single short", longArrayOf(0, 350)),
        VibrationPattern("single_long", "Single long", longArrayOf(0, 1400)),
        VibrationPattern("double_short", "Double short", longArrayOf(0, 150, 300, 150)),
        VibrationPattern("triple_short", "Triple short", longArrayOf(0, 250, 300, 250)),
        VibrationPattern(
            "hourly_notice_five_pulse",
            "Hourly: three pulses",
            longArrayOf(0, 350, 300, 350),
        ),
        VibrationPattern("short_long", "Short then long", longArrayOf(0, 300, 900, 1400)),
        VibrationPattern("long_short", "Long then short", longArrayOf(0, 1400, 900, 300)),
        VibrationPattern("double_long", "Double long", longArrayOf(0, 900, 900, 900)),
        VibrationPattern("escalating", "Escalating three", longArrayOf(0, 250, 700, 600, 700, 1000)),
    )

    fun byId(id: String?): VibrationPattern = (all + test).firstOrNull { it.id == id } ?: all[1]
}
