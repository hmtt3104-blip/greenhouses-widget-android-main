package ua.codex.greenhouseswidget

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.Executors

class G2LightingPreviewActivity : ComponentActivity() {
    private val backgroundColor = Color.parseColor("#0D0F0E")
    private val surface = Color.parseColor("#151816")
    private val field = Color.parseColor("#202420")
    private val primary = Color.parseColor("#ECE9E3")
    private val secondary = Color.parseColor("#B4B0A7")
    private val accent = Color.parseColor("#E6AA70")
    private val accentSurface = Color.parseColor("#473022")
    private val errorColor = Color.parseColor("#F2A495")

    private lateinit var draft: G2LightingSchedule
    private lateinit var layout: LinearLayout
    private lateinit var connectionText: TextView
    private lateinit var stateText: TextView
    private lateinit var selectorText: TextView
    private lateinit var modeText: TextView
    private lateinit var nextText: TextView
    private lateinit var onAction: TextView
    private lateinit var offAction: TextView
    private lateinit var autoAction: TextView
    private lateinit var onTime: TextView
    private lateinit var offTime: TextView
    private lateinit var shiftValue: TextView
    private lateinit var minTime: TextView
    private lateinit var shiftDate: TextView
    private lateinit var previewRows: LinearLayout
    private lateinit var formMessage: TextView
    private lateinit var save: TextView
    private var previewDate: LocalDate? = null
    private val handler = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private val refreshStatus = Runnable { refresh() }
    private var status: G2LightingStatus? = null
    private var active = false
    private var fetching = false
    private var working = false
    private var draftEdited = false
    private var feedback: String? = null

    private fun now() = LocalDateTime.now(lightingZone)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val default = G2LightingSchedule(360, 1320, 30, 720, now().toLocalDate())
        draftEdited = savedInstanceState?.getBoolean("edited") == true
        draft = if (savedInstanceState == null) default else G2LightingSchedule(
            savedInstanceState.getInt("on_minute", default.onMinute),
            savedInstanceState.getInt("off_minute", default.offMinute),
            savedInstanceState.getInt("shift", default.reductionMinutes),
            savedInstanceState.getInt("min", default.minimumMinutes),
            LocalDate.ofEpochDay(savedInstanceState.getLong("date", default.shiftStart.toEpochDay())),
        )
        val screen = buildScreen()
        setContentView(screen)
        WindowCompat.getInsetsController(window, screen).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
    }

    override fun onResume() {
        super.onResume()
        active = true
        renderSchedule()
        renderStatus()
        refresh()
    }

    override fun onPause() {
        active = false
        handler.removeCallbacks(refreshStatus)
        super.onPause()
    }

    override fun onDestroy() {
        io.shutdownNow()
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("on_minute", draft.onMinute)
        outState.putInt("off_minute", draft.offMinute)
        outState.putInt("shift", draft.reductionMinutes)
        outState.putInt("min", draft.minimumMinutes)
        outState.putLong("date", draft.shiftStart.toEpochDay())
        outState.putBoolean("edited", draftEdited)
        super.onSaveInstanceState(outState)
    }

    private fun buildScreen(): View {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val screen = column().apply { setBackgroundColor(backgroundColor) }
        ViewCompat.setOnApplyWindowInsetsListener(screen) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        layout = column().apply { setPadding(dp(16), dp(4), dp(16), dp(20)) }
        val scroll = ScrollView(this).apply { addView(layout) }
        screen.addView(header(), LinearLayout.LayoutParams(-1, -2))
        screen.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        layout.addView(statusCard())
        layout.addView(scheduleCard())
        layout.addView(panel("Сьогодні й завтра").apply {
            previewRows = column()
            addView(previewRows)
        })
        return screen
    }

    private fun header(): View = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(12), dp(6), dp(16), dp(6))
        addView(action("‹") { finish() }.apply {
            contentDescription = "Назад до G2"
            textSize = 25f
        }, LinearLayout.LayoutParams(dp(48), dp(48)))
        addView(label("Освітлення G2", 23f, primary, bold = true),
            LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(12) })
    }

    private fun statusCard(): View = panel("Контролер освітлення").apply {
        connectionText = label("", 13f, secondary)
        addView(connectionText, topMargin(6))
        stateText = label("", 25f, primary, bold = true)
        addView(stateText, topMargin(10))
        selectorText = label("", 14f, secondary)
        addView(selectorText, topMargin(4))
        modeText = label("", 13f, accent, bold = true)
        addView(modeText, topMargin(4))
        nextText = label("", 14f, secondary)
        addView(nextText, topMargin(4))
        onAction = action("Увімкнути") { chooseManual(true) }
        offAction = action("Вимкнути") { chooseManual(false) }
        autoAction = action("Авто") { setMode(0, false) }
        addView(row(onAction, offAction, autoAction), topMargin(12))
    }

    private fun scheduleCard(): View = panel("Добовий розклад").apply {
        onTime = action("") {
            chooseTime("Час увімкнення", draft.onMinute) { edit(draft.copy(onMinute = it)) }
        }
        offTime = action("") {
            chooseTime("Час вимкнення", draft.offMinute) { edit(draft.copy(offMinute = it)) }
        }
        minTime = action("") {
            chooseTime("Мінімум світла (год:хв)", draft.minimumMinutes) {
                edit(draft.copy(minimumMinutes = it))
            }
        }
        shiftValue = action("") { chooseReduction() }
        shiftDate = action("") { chooseDate() }
        addView(row(setting("Увімкнення", onTime), setting("Вимкнення", offTime)), topMargin(12))
        addView(row(setting("Щодня менше на", shiftValue), setting("Мінімум світла", minTime)), topMargin(10))
        addView(setting("Початок зсуву", shiftDate), topMargin(10))
        formMessage = label("", 13f, secondary)
        addView(formMessage, topMargin(8))
        save = action("Зберегти розклад") {
            send("lighting_schedule", JSONObject()
                .put("on_minute", draft.onMinute).put("off_minute", draft.offMinute)
                .put("reduction", draft.reductionMinutes).put("minimum", draft.minimumMinutes)
                .put("shift_day", draft.shiftStart.toEpochDay()))
        }
        styleAction(save, selected = true)
        addView(save, topMargin(8))
    }

    private fun chooseManual(on: Boolean) {
        val title = if (on) "Увімкнути освітлення" else "Вимкнути освітлення"
        AlertDialog.Builder(this).setTitle(title)
            .setItems(arrayOf("До наступної події розкладу", "Постійно")) { _, option ->
                if (option == 0) setMode(1, on)
                else AlertDialog.Builder(this).setTitle("$title постійно?")
                    .setMessage("Збережений режим діятиме до наступної ручної команди або переходу в авто.")
                    .setNegativeButton("Скасувати", null)
                    .setPositiveButton("Підтвердити") { _, _ -> setMode(2, on) }
                    .show()
            }
            .setNegativeButton("Скасувати", null).show()
    }

    private fun setMode(mode: Int, on: Boolean) =
        send("lighting_mode", JSONObject().put("mode", mode).put("on", if (on) 1 else 0))

    private fun send(action: String, params: JSONObject) {
        val current = status ?: return
        if (!current.commandAvailable || working) return
        val submitted = draft
        working = true
        feedback = "Очікуємо підтвердження ESP32"
        renderStatus()
        io.execute {
            val result = runCatching { G2LightingAccess.send(applicationContext, current, action, params) }.getOrNull()
            handler.post {
                if (isDestroyed) return@post
                working = false
                val saved = result?.optString("status") == "done"
                if (saved && action == "lighting_schedule" && draft == submitted) draftEdited = false
                feedback = result?.optString("detail")?.takeIf { it.isNotBlank() }
                    ?: "Підтвердження від ESP32 ще немає"
                result?.optJSONObject("device_state")?.let { applyStatus(G2LightingStatus(it, current.network)) }
                renderStatus()
                refresh()
            }
        }
    }

    private fun refresh() {
        if (!active || working || fetching) return
        handler.removeCallbacks(refreshStatus)
        fetching = true
        io.execute {
            val updated = runCatching { G2LightingAccess.status(applicationContext) }.getOrNull()
            handler.post {
                if (isDestroyed) return@post
                fetching = false
                if (!active) return@post
                applyStatus(updated)
                renderStatus()
                handler.postDelayed(refreshStatus, 5_000)
            }
        }
    }

    private fun applyStatus(updated: G2LightingStatus?) {
        status = updated
        val saved = updated?.schedule
        if (!draftEdited && saved != null && saved != draft) {
            draft = saved
            renderSchedule()
        }
    }

    private fun edit(next: G2LightingSchedule) {
        draft = next
        draftEdited = true
        feedback = null
        renderSchedule()
        renderStatus()
    }

    private fun renderStatus() {
        if (previewDate != now().toLocalDate()) renderSchedule()
        val current = status
        val online = current?.online == true
        connectionText.text = when {
            online -> current?.route.orEmpty()
            LocalPairing.load(this) == null -> "Сполучіть телефон із Raspberry у вкладці «Ще»"
            else -> "ESP32 недоступна"
        }
        stateText.text = when {
            !online -> "Стан виходу невідомий"
            (current?.relay ?: 0) in 1..2 -> "Увімкнено реле ${current?.relay}"
            else -> "Обидва реле вимкнені"
        }
        selectorText.text = if (!online) "" else when (current?.selector) {
            1 -> "Вибрано лінію 1"
            2 -> "Вибрано лінію 2"
            3 -> "Одночасний вибір двох ліній · виходи заблоковано"
            else -> "Лінію живлення не вибрано"
        }
        modeText.text = if (!online) "" else when (current?.mode) {
            0 -> "Авто"
            1 -> "Ручний до розкладу · ${if (current.manualOn) "увімкнено" else "вимкнено"}"
            2 -> "Ручний постійно · ${if (current.manualOn) "увімкнено" else "вимкнено"}"
            else -> ""
        }
        nextText.text = when {
            feedback != null -> feedback
            !online -> ""
            !current.clockReady -> "Очікує синхронізації часу з Raspberry"
            current.next != null -> {
                val next = current.next?.atZone(lightingZone)?.format(DateTimeFormatter.ofPattern("dd.MM HH:mm"))
                val event = if (current.mode == 1) "Повернення в авто" else if (current.requestedOn) "Вимкнення" else "Увімкнення"
                "$event $next"
            }
            else -> ""
        }
        val enabled = current?.commandAvailable == true && !working
        styleAction(onAction, online && (current?.mode ?: -1) in 1..2 && current?.manualOn == true)
        styleAction(offAction, online && (current?.mode ?: -1) in 1..2 && current?.manualOn == false)
        styleAction(autoAction, online && current?.mode == 0)
        for (action in listOf(onAction, offAction, autoAction, save)) {
            action.isEnabled = enabled && (action !== save || draft.validationMessage() == null)
            action.alpha = if (action.isEnabled) 1f else .45f
        }
    }

    private fun renderSchedule() {
        val today = now().toLocalDate()
        previewDate = today
        onTime.text = clock(draft.onMinute)
        offTime.text = clock(draft.offMinute)
        shiftValue.text = "${draft.reductionMinutes} хв"
        minTime.text = duration(draft.minimumMinutes)
        shiftDate.text = draft.shiftStart.format(DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.ROOT))
        onTime.contentDescription = "Час увімкнення ${onTime.text}"
        offTime.contentDescription = "Час вимкнення ${offTime.text}"
        shiftValue.contentDescription = "Щоденний зсув ${shiftValue.text}"
        minTime.contentDescription = "Мінімум світла ${minTime.text}"
        shiftDate.contentDescription = "Початок зсуву ${shiftDate.text}"

        val message = draft.validationMessage()
        formMessage.text = message
        formMessage.setTextColor(errorColor)
        formMessage.visibility = if (message == null) View.GONE else View.VISIBLE
        save.isEnabled = message == null && status?.commandAvailable == true && !working
        save.alpha = if (save.isEnabled) 1f else .45f

        previewRows.removeAllViews()
        if (message != null) {
            previewRows.addView(label("Уточніть параметри розкладу.", 14f, secondary), topMargin(8))
            return
        }
        addDayPreview("Сьогодні", draft.interval(today))
        addDayPreview("Завтра", draft.interval(today.plusDays(1)))
    }

    private fun addDayPreview(title: String, interval: G2LightingInterval) {
        val start = interval.start.hour * 60 + interval.start.minute
        val end = interval.end.hour * 60 + interval.end.minute
        val endDay = if (interval.end.toLocalDate() > interval.start.toLocalDate()) " (+1 доба)" else ""
        previewRows.addView(column().apply {
            background = shape(field, 12)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            addView(label("$title  ${clock(start)}–${clock(end)}$endDay", 14f, primary, bold = true))
            val light = interval.lightMinutes
            val dark = 1440 - light
            addView(label("Світло ${duration(light)}  ·  Пауза ${duration(dark)}", 13f, secondary), topMargin(4))
            addView(LinearLayout(this@G2LightingPreviewActivity).apply {
                background = shape(surface, 4)
                clipToOutline = true
                addView(View(context).apply { setBackgroundColor(accent) },
                    LinearLayout.LayoutParams(0, -1, light.toFloat()))
                addView(View(context), LinearLayout.LayoutParams(0, -1, dark.toFloat()))
            }, LinearLayout.LayoutParams(-1, dp(5)).apply { topMargin = dp(8) })
        }, topMargin(8))
    }

    private fun chooseTime(title: String, minutes: Int, accept: (Int) -> Unit) {
        TimePickerDialog(this, { _, hour, minute -> accept(hour * 60 + minute) },
            minutes / 60, minutes % 60, true).apply {
            setTitle(title)
            show()
        }
    }

    private fun chooseDate() {
        val date = draft.shiftStart
        DatePickerDialog(this, { _, year, month, day ->
            edit(draft.copy(shiftStart = LocalDate.of(year, month + 1, day)))
        }, date.year, date.monthValue - 1, date.dayOfMonth).show()
    }

    private fun chooseReduction() {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "Хвилини"
            contentDescription = "Хвилини щоденного зсуву"
            setText(draft.reductionMinutes.toString())
            selectAll()
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Щоденний зсув")
            .setMessage("На скільки хвилин щодня скорочувати світло. 0 — сталий графік.")
            .setView(column().apply {
                setPadding(dp(24), 0, dp(24), 0)
                addView(input)
            })
            .setNegativeButton("Скасувати", null)
            .setPositiveButton("Готово", null)
            .show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val minutes = input.text.toString().toIntOrNull()
            if (minutes == null || minutes !in 0..1439) {
                input.error = "Введіть число від 0 до 1439"
            } else {
                edit(draft.copy(reductionMinutes = minutes))
                dialog.dismiss()
            }
        }
    }

    private fun panel(title: String): LinearLayout = column().apply {
        background = shape(surface, 18)
        setPadding(dp(14), dp(13), dp(14), dp(14))
        layoutParams = topMargin(10)
        addView(label(title, 16f, primary, bold = true))
    }

    private fun setting(title: String, value: TextView): View = column().apply {
        addView(label(title, 13f, secondary))
        addView(value, topMargin(5))
    }

    private fun row(vararg views: View): LinearLayout = LinearLayout(this).apply {
        views.forEachIndexed { i, view ->
            addView(view, LinearLayout.LayoutParams(0, -2, 1f).apply {
                if (i > 0) marginStart = dp(8)
            })
        }
    }

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun label(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(Typeface.DEFAULT_BOLD)
    }

    private fun action(value: String, onClick: () -> Unit) = label(value, 14f, primary, bold = true).apply {
        gravity = Gravity.CENTER
        minHeight = dp(48)
        setPadding(dp(6), dp(6), dp(6), dp(6))
        setOnClickListener { onClick() }
        isFocusable = true
        styleAction(this, selected = false)
    }

    private fun styleAction(view: TextView, selected: Boolean) {
        view.background = shape(if (selected) accentSurface else field, 12)
        view.setTextColor(if (selected) accent else primary)
        view.isSelected = selected
    }

    private fun shape(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun topMargin(value: Int) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(value) }
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + .5f).toInt()

    private fun clock(minutes: Int) = String.format(Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60)

    private fun duration(minutes: Int): String = when {
        minutes < 60 -> "$minutes хв"
        minutes % 60 == 0 -> "${minutes / 60} год"
        else -> "${minutes / 60} год ${minutes % 60} хв"
    }
}
