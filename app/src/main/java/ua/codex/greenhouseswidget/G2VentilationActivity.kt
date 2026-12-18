package ua.codex.greenhouseswidget

import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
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
import java.util.Locale
import java.util.concurrent.Executors

class G2VentilationActivity : ComponentActivity() {
    companion object {
        const val EXTRA_HEATING = "heating"
    }

    private enum class Mode { OFF, ON, AUTO }
    private data class Durations(val work: Int = 5, val pause: Int = 10)

    private val screenColor = Color.parseColor("#0D0F0E")
    private val surface = Color.parseColor("#151816")
    private val field = Color.parseColor("#202420")
    private val text = Color.parseColor("#ECE9E3")
    private val secondary = Color.parseColor("#B4B0A7")
    private val accent = Color.parseColor("#E6AA70")
    private val selectedColor = Color.parseColor("#473022")
    private val handler = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()

    private lateinit var stateText: TextView
    private lateinit var modeText: TextView
    private lateinit var phaseText: TextView
    private lateinit var messageText: TextView
    private lateinit var onButton: TextView
    private lateinit var offButton: TextView
    private lateinit var autoButton: TextView
    private lateinit var workButton: TextView
    private lateinit var pauseButton: TextView

    private var reading: G2PairedDeviceAccess.Reading? = null
    private var draft = Durations()
    private var edited = false
    private var active = false
    private var fetching = false
    private var working = false
    private var checked = false
    private var nextRefresh = 0L
    private var message: String? = null
    private val heating by lazy { intent.getBooleanExtra(EXTRA_HEATING, false) }
    private val device get() = if (heating) "heating" else "ventilation"
    private val outputName get() = if (heating) "підігріву" else "вентиляції"

    private val tick = object : Runnable {
        override fun run() {
            if (!active) return
            render()
            if (SystemClock.elapsedRealtime() >= nextRefresh) refresh()
            handler.postDelayed(this, 1_000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            draft = Durations(savedInstanceState.getInt("work", 5), savedInstanceState.getInt("pause", 10))
            edited = savedInstanceState.getBoolean("edited")
        }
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
        nextRefresh = 0
        tick.run()
    }

    override fun onPause() {
        active = false
        handler.removeCallbacks(tick)
        super.onPause()
    }

    override fun onDestroy() {
        io.shutdownNow()
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("work", draft.work)
        outState.putInt("pause", draft.pause)
        outState.putBoolean("edited", edited)
        super.onSaveInstanceState(outState)
    }

    private fun buildScreen(): View {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val screen = column().apply { setBackgroundColor(screenColor) }
        ViewCompat.setOnApplyWindowInsetsListener(screen) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        screen.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(6), dp(16), dp(6))
            addView(button("‹") { finish() }.apply { contentDescription = "Назад до G2" },
                LinearLayout.LayoutParams(dp(50), dp(48)))
            val title = if (heating) "Підігрів холодильника" else "Вентиляція G2"
            addView(label(title, 23f, text, bold = true),
                LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(12) })
        })
        val body = column().apply { setPadding(dp(16), dp(8), dp(16), dp(20)) }
        screen.addView(ScrollView(this).apply { addView(body) }, LinearLayout.LayoutParams(-1, 0, 1f))

        body.addView(panel().apply {
            stateText = label("", 23f, text, bold = true)
            modeText = label("", 14f, accent)
            phaseText = label("", 14f, secondary)
            messageText = label("", 13f, secondary)
            addView(stateText)
            addView(modeText, spaced(6))
            addView(phaseText, spaced(6))
            addView(messageText, spaced(6))
        })
        body.addView(panel().apply {
            addView(label("Авто", 16f, text, bold = true))
            workButton = button("") {
                chooseMinutes("Робота, хв", draft.work) { edit(draft.copy(work = it)) }
            }
            pauseButton = button("") {
                chooseMinutes("Пауза, хв", draft.pause) { edit(draft.copy(pause = it)) }
            }
            addView(row(setting("Робота", workButton), setting("Пауза", pauseButton)), spaced(10))
            autoButton = button("Запустити авто") { requestMode(Mode.AUTO) }
            addView(autoButton, spaced(10))
        }, spaced(10))
        body.addView(panel().apply {
            addView(label("Ручний режим", 16f, text, bold = true))
            onButton = button("Увімкнути") { requestMode(Mode.ON) }
            offButton = button("Вимкнути") { requestMode(Mode.OFF) }
            addView(row(onButton, offButton), spaced(10))
        }, spaced(10))
        return screen
    }

    private fun refresh() {
        if (!active || fetching || working) return
        fetching = true
        nextRefresh = SystemClock.elapsedRealtime() + 5_000L
        io.execute {
            val result = runCatching {
                G2PairedDeviceAccess.status(applicationContext, device)
            }.getOrNull()
            handler.post {
                if (isDestroyed) return@post
                fetching = false
                checked = true
                reading = result
                acceptDurations()
                if (active) render()
            }
        }
    }

    private fun requestMode(mode: Mode) {
        val current = reading ?: return
        if (!canSend(current) || working) return
        val submitted = draft
        if (!heating || mode == Mode.OFF) {
            send(mode, submitted)
            return
        }

        val automatic = mode == Mode.AUTO
        AlertDialog.Builder(this)
            .setTitle(if (automatic) "Запустити авто для підігріву?" else "Увімкнути ТЕН?")
            .setMessage(
                if (automatic) "ТЕН увімкнеться одразу. Робота — ${submitted.work} хв, пауза — ${submitted.pause} хв."
                else "ТЕН працюватиме, поки ви його не вимкнете."
            )
            .setNegativeButton("Скасувати", null)
            .setPositiveButton("Підтвердити") { _, _ -> send(mode, submitted) }
            .show()
    }

    private fun send(mode: Mode, submitted: Durations) {
        val current = reading ?: return
        if (!canSend(current) || working) return
        val params = JSONObject().put("mode", mode.ordinal)
            .put("work_minutes", submitted.work).put("pause_minutes", submitted.pause)
        working = true
        message = "Очікуємо підтвердження ESP32"
        render()
        io.execute {
            val result = runCatching {
                G2PairedDeviceAccess.send(
                    applicationContext, device, current.network, "${device}_mode", params,
                )
            }.getOrNull()
            handler.post {
                if (isDestroyed) return@post
                working = false
                if (result?.optString("status") == "done" && mode == Mode.AUTO && draft == submitted) edited = false
                reading = result?.optJSONObject("device_state")
                    ?.let { G2PairedDeviceAccess.Reading(it, current.network) } ?: reading
                acceptDurations()
                message = if (result?.optString("status") == "done") null else
                    result?.optString("detail")?.takeIf { it.isNotBlank() } ?: "Немає підтвердження ESP32"
                nextRefresh = 0
                if (active) render()
            }
        }
    }

    private fun acceptDurations() {
        if (edited) return
        val data = reading?.data ?: return
        val work = data.optInt("work_minutes")
        val pause = data.optInt("pause_minutes")
        if (work in 1..1440 && pause in 1..1440) draft = Durations(work, pause)
    }

    private fun canSend(status: G2PairedDeviceAccess.Reading): Boolean =
        status.online && status.data.optBoolean("ready") && !status.data.optBoolean("read_only")

    private fun render() {
        val current = reading
        val data = current?.data
        val online = current?.online == true
        val isOn = data?.optBoolean("relay") == true
        val mode = if (online) Mode.entries.getOrNull(data?.optInt("mode", -1) ?: -1) else null
        stateText.text = when {
            !online -> "Стан $outputName невідомий"
            isOn -> "Вихід $outputName увімкнено"
            else -> "Вихід $outputName вимкнено"
        }
        modeText.text = when (mode) {
            Mode.AUTO -> "Авто"
            Mode.OFF, Mode.ON -> "Ручний режим"
            else -> ""
        }
        val age = (System.currentTimeMillis() - (data?.optLong("updated_ms") ?: 0L)).coerceAtLeast(0)
        val remaining = ((data?.optLong("remaining_ms") ?: 0L) - age).coerceAtLeast(0)
        phaseText.text = if (mode == Mode.AUTO) {
            val seconds = (remaining + 999) / 1_000
            val countdown = String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)
            "${if (isOn) "Робота" else "Пауза"} · $countdown"
        } else ""
        messageText.text = message ?: when {
            !checked -> "Зчитуємо стан $outputName…"
            !online -> "Контролер $outputName недоступний"
            data?.optBoolean("ready") != true -> "ESP32 ще не готова до керування"
            current?.network != null -> "Локально"
            else -> "Firebase"
        }
        workButton.text = "${draft.work} хв"
        pauseButton.text = "${draft.pause} хв"
        workButton.contentDescription = "Робота ${draft.work} хв"
        pauseButton.contentDescription = "Пауза ${draft.pause} хв"
        val enabled = current?.let(::canSend) == true && !working
        style(onButton, mode == Mode.ON, enabled)
        style(offButton, mode == Mode.OFF, enabled)
        style(autoButton, mode == Mode.AUTO, enabled)
    }

    private fun edit(next: Durations) {
        draft = next
        edited = true
        render()
    }

    private fun chooseMinutes(title: String, value: Int, accept: (Int) -> Unit) {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            contentDescription = title
            setText(value.toString())
            selectAll()
        }
        val dialog = AlertDialog.Builder(this).setTitle(title).setView(input)
            .setNegativeButton("Скасувати", null).setPositiveButton("Готово", null).show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val entered = input.text.toString().toIntOrNull()
            if (entered == null || entered !in 1..1440) {
                input.error = "Введіть від 1 до 1440 хвилин"
            } else {
                accept(entered)
                dialog.dismiss()
            }
        }
    }

    private fun panel() = column().apply {
        setPadding(dp(14), dp(14), dp(14), dp(14))
        background = rounded(surface)
    }

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun row(vararg views: View) = LinearLayout(this).apply {
        views.forEachIndexed { index, view ->
            addView(view, LinearLayout.LayoutParams(0, -2, 1f).apply {
                if (index > 0) marginStart = dp(8)
            })
        }
    }

    private fun setting(title: String, edit: TextView) = column().apply {
        addView(label(title, 13f, secondary))
        addView(edit, spaced(5))
    }

    private fun label(value: String, size: Float, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    private fun button(title: String, click: () -> Unit) = label(title, 14f, text, bold = true).apply {
        minHeight = dp(48)
        gravity = Gravity.CENTER
        setPadding(dp(8), dp(6), dp(8), dp(6))
        setOnClickListener { click() }
        isFocusable = true
        style(this, false, true)
    }

    private fun style(view: TextView, selected: Boolean, enabled: Boolean) {
        if (view.background == null || view.isSelected != selected) {
            view.background = rounded(if (selected) selectedColor else field)
            view.setTextColor(if (selected) accent else text)
        }
        view.isSelected = selected
        view.isEnabled = enabled
        view.alpha = if (enabled) 1f else .45f
    }

    private fun rounded(color: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(14).toFloat()
    }

    private fun spaced(top: Int) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(top) }
    private fun dp(value: Int) = (value * resources.displayMetrics.density + .5f).toInt()
}
