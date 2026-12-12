package ua.codex.greenhouseswidget

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

private const val MINUTES_PER_DAY = 24 * 60

internal data class G2LightingSchedule(
    val onMinute: Int,
    val offMinute: Int,
    val reductionMinutes: Int,
    val minimumMinutes: Int,
    val shiftStart: LocalDate,
) {
    val baseMinutes: Int get() = Math.floorMod(offMinute - onMinute, MINUTES_PER_DAY)

    fun validationMessage(): String? = when {
        onMinute !in 0 until MINUTES_PER_DAY || offMinute !in 0 until MINUTES_PER_DAY ->
            "Вкажіть час у межах доби."
        baseMinutes == 0 -> "Час увімкнення й вимкнення має відрізнятися."
        reductionMinutes !in 0 until MINUTES_PER_DAY -> "Задайте зсув від 0 до 1439 хв."
        minimumMinutes !in 1..baseMinutes ->
            "Мінімум світла має бути від 1 хв до тривалості вихідного інтервалу."
        else -> null
    }

    fun interval(date: LocalDate): G2LightingInterval {
        val days = (date.toEpochDay() - shiftStart.toEpochDay()).coerceAtLeast(0)
        val duration = (baseMinutes - days * reductionMinutes).coerceAtLeast(minimumMinutes.toLong())
        val start = date.atTime(LocalTime.of(onMinute / 60, onMinute % 60))
        return G2LightingInterval(start, start.plusMinutes(duration), duration.toInt())
    }
}

internal data class G2LightingInterval(val start: LocalDateTime, val end: LocalDateTime, val lightMinutes: Int)
