package ua.codex.greenhouseswidget

import android.content.Context
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal class G2LightingPreviewState(context: Context) {
    private val prefs = context.getSharedPreferences("g2_lighting_preview", Context.MODE_PRIVATE)

    fun schedule(today: LocalDate): G2LightingSchedule {
        val shiftStart = prefs.getString("shift_start", null)?.let {
            runCatching { LocalDate.parse(it) }.getOrNull()
        } ?: today
        return G2LightingSchedule(
            prefs.getInt("on_minute", 360),
            prefs.getInt("off_minute", 1320),
            prefs.getInt("reduction_minutes", 30),
            prefs.getInt("minimum_minutes", 720),
            shiftStart,
        ).takeIf { it.validationMessage() == null } ?: G2LightingSchedule(360, 1320, 30, 720, today)
    }

    fun saveSchedule(schedule: G2LightingSchedule, now: LocalDateTime) {
        val mode = activeOverride(now)
        prefs.edit()
            .putInt("on_minute", schedule.onMinute)
            .putInt("off_minute", schedule.offMinute)
            .putInt("reduction_minutes", schedule.reductionMinutes)
            .putInt("minimum_minutes", schedule.minimumMinutes)
            .putString("shift_start", schedule.shiftStart.toString())
            .putString("override_until", mode?.let { schedule.phase(now).nextChange.toString() })
            .apply()
    }

    fun setManual(on: Boolean?, now: LocalDateTime) {
        val edit = prefs.edit()
        if (on == null) {
            edit.remove("override_on").remove("override_until")
        } else {
            edit.putBoolean("override_on", on)
                .putString("override_until", schedule(now.toLocalDate()).phase(now).nextChange.toString())
        }
        edit.apply()
    }

    fun status(now: LocalDateTime): G2LightingPreviewStatus {
        val phase = schedule(now.toLocalDate()).phase(now)
        val manual = activeOverride(now)
        return G2LightingPreviewStatus(
            on = manual?.first ?: phase.on,
            manual = manual != null,
            next = manual?.second ?: phase.nextChange,
            nextOn = !phase.on,
        )
    }

    private fun activeOverride(now: LocalDateTime): Pair<Boolean, LocalDateTime>? {
        val raw = prefs.getString("override_until", null) ?: return null
        val expires = runCatching { LocalDateTime.parse(raw) }.getOrNull() ?: return null
        return if (now < expires) prefs.getBoolean("override_on", false) to expires else null
    }

    companion object {
        private val greenhouseZone = ZoneId.of("Europe/Kiev")
        fun now(): LocalDateTime = LocalDateTime.now(greenhouseZone)
    }
}

internal data class G2LightingPreviewStatus(
    val on: Boolean,
    val manual: Boolean,
    val next: LocalDateTime,
    val nextOn: Boolean,
) {
    val stateLabel: String get() = if (on) "Світло ввімкнено" else "Світло вимкнено"
    val modeLabel: String get() = if (manual) "Ручний режим" else "Авто"

    fun nextLabel(today: LocalDate): String {
        val time = next.format(DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT))
        val day = when (next.toLocalDate()) {
            today -> "сьогодні"
            today.plusDays(1) -> "завтра"
            else -> next.format(DateTimeFormatter.ofPattern("dd.MM", Locale.ROOT))
        }
        val action = when {
            manual -> "Повернення в авто"
            nextOn -> "Увімкнення"
            else -> "Вимкнення"
        }
        return "$action $day о $time"
    }
}
