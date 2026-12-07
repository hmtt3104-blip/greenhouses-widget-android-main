package ua.codex.greenhouseswidget

import android.app.AlertDialog
import android.content.Context
import android.text.InputType
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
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

    fun cycle(context: Context, existing: TuyaCycle?, submit: (Map<String, Any?>) -> Unit) {
        val content = form(context)
        val on = field(content, "Увімкнено, хв", (existing?.onMinutes ?: 15).toString())
        val off = field(content, "Вимкнено, хв", (existing?.offMinutes ?: 15).toString())
        val start = field(content, "Початок, гг:хх", clock(existing?.startMinute ?: 480), false)
        val end = field(content, "Кінець, гг:хх", clock(existing?.endMinute ?: 1080), false)
        var mask = existing?.days ?: 127
        val repeat = Button(context).apply { text = dayLabels(mask) }
        content.addView(TextView(context).apply { text = "Дні повторення" })
        content.addView(repeat)
        repeat.setOnClickListener {
            val selected = BooleanArray(days.size) { mask and (1 shl it) != 0 }
            AlertDialog.Builder(context)
                .setTitle("Дні повторення")
                .setMultiChoiceItems(days, selected) { _, index, checked -> selected[index] = checked }
                .setNeutralButton("Один раз") { _, _ -> mask = 0; repeat.text = dayLabels(mask) }
                .setNegativeButton("Скасувати", null)
                .setPositiveButton("Готово") { _, _ ->
                    mask = selected.indices.sumOf { if (selected[it]) 1 shl it else 0 }
                    repeat.text = dayLabels(mask)
                }.show()
        }
        open(context, "Цикл розетки", content, "Активувати розклад") {
            val onMins = on.text.toString().trim().toIntOrNull()
            val offMins = off.text.toString().trim().toIntOrNull()
            val startMins = parseClock(start.text.toString())
            val endMins = parseClock(end.text.toString())
            when {
                onMins == null || onMins !in 1..1440 -> on.error = "Від 1 до 1440 хвилин"
                offMins == null || offMins !in 1..1440 -> off.error = "Від 1 до 1440 хвилин"
                startMins == null -> start.error = "Вкажіть час у форматі гг:хх"
                endMins == null -> end.error = "Вкажіть час у форматі гг:хх"
                (endMins - startMins + 1440) % 1440 < 2 -> end.error = "Проміжок від 2 хвилин"
                mask == 0 && endMins < startMins -> end.error = "Виберіть дні для циклу через північ"
                else -> {
                    submit(mapOf("on_minutes" to onMins, "off_minutes" to offMins,
                        "start_minute" to startMins, "end_minute" to endMins, "days" to mask))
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

