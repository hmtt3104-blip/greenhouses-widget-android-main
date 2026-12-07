package ua.codex.greenhouseswidget

import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId

internal data class TuyaCyclePhase(val kind: Kind, val nextChange: LocalDateTime) {
    enum class Kind { WAITING, WORKING, PAUSED }
}

internal val tuyaScheduleZone: ZoneId = ZoneId.of("Europe/Kiev")

internal fun TuyaCycle.phaseAt(now: LocalDateTime): TuyaCyclePhase? {
    if (!enabled || days !in 1..127 || startMinute !in 0..1439 || endMinute !in 0..1439 ||
        onMinutes !in 1..1440 || offMinutes !in 1..1440) return null
    val windowMinutes = (endMinute - startMinute + 1440) % 1440
    if (windowMinutes < 2) return null

    val starts = (-1L..7L).mapNotNull { offset ->
        val day = now.toLocalDate().plusDays(offset)
        val bit = 1 shl (day.dayOfWeek.value % 7)
        if (days and bit == 0) null else day.atStartOfDay().plusMinutes(startMinute.toLong())
    }
    val start = starts.lastOrNull { !it.isAfter(now) }
    val end = start?.plusMinutes(windowMinutes.toLong())
    if (start == null || end == null || !now.isBefore(end)) {
        return starts.firstOrNull { it.isAfter(now) }
            ?.let { TuyaCyclePhase(TuyaCyclePhase.Kind.WAITING, it) }
    }

    val elapsed = Duration.between(start, now).toMinutes()
    val period = onMinutes + offMinutes
    val minuteInPeriod = elapsed % period
    val working = minuteInPeriod < onMinutes
    val nextMinute = if (working) onMinutes else period
    val nextChange = start.plusMinutes(elapsed + nextMinute - minuteInPeriod)
    val phase = if (working) TuyaCyclePhase.Kind.WORKING else TuyaCyclePhase.Kind.PAUSED
    return TuyaCyclePhase(phase, minOf(nextChange, end))
}

