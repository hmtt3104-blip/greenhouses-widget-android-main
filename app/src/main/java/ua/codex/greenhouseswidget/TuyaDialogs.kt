package ua.codex.greenhouseswidget

import android.app.AlertDialog
import android.content.Context
import android.text.InputType
import android.widget.ArrayAdapter
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import java.util.Locale
import kotlin.math.roundToInt

internal object TuyaDialogs {
    private val days = arrayOf("Нд", "Пн", "Вт", "Ср", "Чт", "Пт", "Сб")

    fun clock(minutes: Int) = String.format(Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60)

    fun dayLabels(mask: Int): String = when (mask) {
        0 -> "Один раз"
        127 -> "Щодня"
        else -> days.filterIndexed { index, _ -> mask and (1 shl index) != 0 }.joinToString(" · ")
    }

    fun countdown(context: Context, relayOn: Boolean, submit: (Int) -> Unit) {
        val content = form(context)
        val duration = field(content, "Тривалість", "30")
        val units = Spinner(context).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, listOf("Секунди", "Хвилини", "Години"))
        }
        content.addView(units)
        open(context, if (relayOn) "Вимкнення через" else "Увімкнення через", content, "Запустити") {
            val factor = listOf(1, 60, 3600)[units.selectedItemPosition]
            val value = duration.text.toString().trim().toIntOrNull()
            if (value == null || value !in 1..(86400 / factor)) {
                duration.error = "Допустимо від 1 секунди до 24 годин"
                false
            } else {
                submit(value * factor)
                true
            }
        }
    }

    fun relayCycle(
        context: Context,
        existing: TuyaRelayCycle?,
        legacy: TuyaCycle?,
        submit: (Map<String, Any?>) -> Unit,
    ) {
        val content = form(context)
        content.addView(TextView(context).apply {
            text = if (legacy?.enabled == true) {
                "Запуск замінить старий розклад і відразу ввімкне розетку."
            } else "Розетка ввімкнеться одразу. Відлік почнеться після підтвердження."
        })
        val on = field(content, "Робота, хв", (existing?.onMinutes ?: legacy?.onMinutes ?: 5).toString())
        val off = field(content, "Пауза, хв", (existing?.offMinutes ?: legacy?.offMinutes ?: 10).toString())
        val quietHours = Switch(context).apply {
            text = "Щоденна перерва за годинами"
            isChecked = existing?.quietStart != null
        }
        content.addView(quietHours)
        val quiet = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (quietHours.isChecked) View.VISIBLE else View.GONE
        }
        val from = field(quiet, "Вимкнено з, гг:хх", clock(existing?.quietStart ?: 1080), false)
        val to = field(quiet, "Вимкнено до, гг:хх", clock(existing?.quietEnd ?: 1200), false)
        content.addView(quiet)
        quietHours.setOnCheckedChangeListener { _, checked ->
            quiet.visibility = if (checked) View.VISIBLE else View.GONE
        }
        open(context, "Цикл розетки", content, "Запустити цикл") {
            val onMins = on.text.toString().trim().toIntOrNull()
            val offMins = off.text.toString().trim().toIntOrNull()
            val startMins = if (quietHours.isChecked) parseClock(from.text.toString()) else null
            val endMins = if (quietHours.isChecked) parseClock(to.text.toString()) else null
            when {
                onMins == null || onMins !in 1..1440 -> on.error = "Від 1 до 1440 хвилин"
                offMins == null || offMins !in 1..1440 -> off.error = "Від 1 до 1440 хвилин"
                quietHours.isChecked && startMins == null -> from.error = "Вкажіть час у форматі гг:хх"
                quietHours.isChecked && endMins == null -> to.error = "Вкажіть час у форматі гг:хх"
                quietHours.isChecked && startMins == endMins -> to.error = "Час початку й кінця має відрізнятися"
                else -> {
                    submit(mapOf("on_minutes" to onMins, "off_minutes" to offMins,
                        "quiet_start" to startMins, "quiet_end" to endMins))
                    return@open true
                }
            }
            false
        }
    }

    private fun form(context: Context) = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        val padding = (24 * resources.displayMetrics.density).roundToInt()
        setPadding(padding, padding / 2, padding, 0)
    }

    private fun field(form: LinearLayout, label: String, value: String, numeric: Boolean = true): EditText {
        val field = EditText(form.context).apply {
            id = android.view.View.generateViewId()
            isSingleLine = true
            inputType = if (numeric) InputType.TYPE_CLASS_NUMBER else InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_TIME
            setText(value)
        }
        form.addView(TextView(form.context).apply { text = label; labelFor = field.id })
        form.addView(field)
        return field
    }

    private fun open(context: Context, title: String, content: LinearLayout, button: String, submit: () -> Boolean) {
        val dialog = AlertDialog.Builder(context).setTitle(title)
            .setView(ScrollView(context).apply { addView(content) })
            .setNegativeButton("Скасувати", null).setPositiveButton(button, null).create()
        dialog.setOnShowListener { dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { if (submit()) dialog.dismiss() } }
        dialog.show()
    }

    private fun parseClock(text: String): Int? {
        val pieces = text.trim().split(":")
        if (pieces.size != 2) return null
        val hours = pieces[0].toIntOrNull() ?: return null
        val minutes = pieces[1].toIntOrNull() ?: return null
        return if (hours in 0..23 && minutes in 0..59) hours * 60 + minutes else null
    }
}

