package ua.codex.greenhouseswidget

import android.app.DatePickerDialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors
import kotlin.math.roundToInt

class ClimateHistoryActivity : ComponentActivity() {
    companion object {
        const val EXTRA_G1 = "history_g1"
    }

    private val kyivZone = ZoneId.of("Europe/Kyiv")
    private val g2 by lazy { !intent.getBooleanExtra(EXTRA_G1, false) }
    private val greenhouse get() = if (g2) "G2" else "G1"
    private val surface = Color.parseColor("#151816")
    private val textColor = Color.parseColor("#ECE9E3")
    private val muted = Color.parseColor("#AAA8A2")
    private val accent = Color.parseColor("#C87532")
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val poll = Runnable { loadHistory() }

    private var active = false
    private var revision = 0
    private var usingLocal = false
    private var range = G1HistoryRange.Day
    private var selectedDate: LocalDate? = null
    private var cloud: FirebaseG1HistoryRepository.Subscription? = null
    private var cloudRevision = 0
    private val rangeButtons = mutableMapOf<G1HistoryRange, TextView>()
    private lateinit var status: TextView
    private lateinit var temperature: G1HistoryChartView
    private lateinit var humidity: G1HistoryChartView
    private lateinit var temperatureEmpty: TextView
    private lateinit var humidityEmpty: TextView
    private lateinit var historyStep: TextView
    private lateinit var dateButton: TextView
    private lateinit var archiveButton: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        range = G1HistoryRange.entries.getOrElse(savedInstanceState?.getInt("range") ?: 0) {
            G1HistoryRange.Day
        }
        selectedDate = savedInstanceState?.getString("date")?.let { LocalDate.parse(it) }
        val screen = buildScreen()
        setContentView(screen)
        WindowCompat.getInsetsController(window, screen).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
    }

    override fun onStart() {
        super.onStart()
        active = true
        loadHistory()
    }

    override fun onStop() {
        active = false
        revision++
        usingLocal = false
        main.removeCallbacks(poll)
        stopCloud()
        super.onStop()
    }

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("range", range.ordinal)
        outState.putString("date", selectedDate?.toString())
        super.onSaveInstanceState(outState)
    }

    private fun buildScreen(): View {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(16))
        }
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0D0F0E"))
            isFillViewport = true
            addView(content)
        }
        ViewCompat.setOnApplyWindowInsetsListener(scroll) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        content.addView(label("‹  $greenhouse", 16f).apply {
            gravity = Gravity.CENTER_VERTICAL
            minHeight = dp(48)
            contentDescription = "Назад до $greenhouse"
            setOnClickListener { finish() }
        })
        content.addView(label("Графіки $greenhouse", 25f, bold = true))
        status = label("Завантаження історії…", 13f).apply {
            setTextColor(muted)
            setPadding(0, dp(6), 0, dp(12))
        }
        content.addView(status)

        val shortPeriods = arrayOf(G1HistoryRange.TenMinutes, G1HistoryRange.ThirtyMinutes, G1HistoryRange.Hour)
        dateButton = periodButton("За дату", ::chooseDate)
        content.addView(periodRow(*shortPeriods, G1HistoryRange.SixHours))
        content.addView(periodRow(G1HistoryRange.Day).apply {
            addView(dateButton)
            archiveButton = periodButton("Архів ▾", ::openArchive)
            addView(archiveButton)
        })
        content.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(14), 0, dp(4))
            addView(label(if (g2) "●  Розсадник" else "●  Зона 1", 13f).apply {
                setTextColor(Color.parseColor("#E38A42"))
            }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(label(if (g2) "●  Холодильник" else "●  Зона 2", 13f).apply {
                setTextColor(Color.parseColor("#55D6FF"))
            }, LinearLayout.LayoutParams(0, -2, 1f))
        })

        temperature = G1HistoryChartView(this).apply { configureClimateHistory(g2, showHumidity = false) }
        humidity = G1HistoryChartView(this).apply { configureClimateHistory(g2, showHumidity = true) }
        temperatureEmpty = label("За цей період немає даних", 12f)
        humidityEmpty = label("За цей період немає даних", 12f)
        content.addView(chartCard("Температура", temperature, temperatureEmpty))
        content.addView(chartCard("Вологість", humidity, humidityEmpty))
        historyStep = label("", 12f).apply {
            setTextColor(muted)
            setPadding(0, dp(12), 0, 0)
        }
        content.addView(historyStep)
        paintRangeButtons()
        return scroll
    }

    private fun periodRow(vararg periods: G1HistoryRange) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        setPadding(0, 0, 0, dp(5))
        for (period in periods) {
            val button = periodButton(period.label) { selectRange(period) }
            rangeButtons[period] = button
            addView(button)
        }
    }

    private fun periodButton(caption: String, click: () -> Unit) = label(caption, 13f, bold = true).apply {
        gravity = Gravity.CENTER
        layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(5) }
        setOnClickListener { click() }
    }

    private fun chartCard(title: String, chart: G1HistoryChartView, empty: TextView) =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(surface)
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) }
            setPadding(dp(10), dp(10), dp(10), dp(10))
            addView(label(title, 17f, bold = true).apply { setPadding(0, 0, 0, dp(8)) })
            addView(chart, LinearLayout.LayoutParams(-1, dp(230)))
            addView(empty.apply {
                setTextColor(muted)
                setPadding(0, dp(6), 0, 0)
                visibility = View.GONE
            })
        }

    private fun selectRange(period: G1HistoryRange) {
        if (range == period && selectedDate == null) return
        range = period
        selectedDate = null
        reloadPeriod()
    }

    private fun openArchive() {
        showClimateArchive(archiveButton, range.takeIf { selectedDate == null }, ::selectRange)
    }

    private fun chooseDate() {
        val today = LocalDate.now(kyivZone)
        val initial = selectedDate ?: today
        DatePickerDialog(this, { _, year, month, day ->
            selectedDate = LocalDate.of(year, month + 1, day)
            range = G1HistoryRange.Day
            reloadPeriod()
        }, initial.year, initial.monthValue - 1, initial.dayOfMonth).apply {
            datePicker.minDate = today.minusDays(730).atStartOfDay(kyivZone).toInstant().toEpochMilli()
            datePicker.maxDate = System.currentTimeMillis()
        }.show()
    }

    private fun selectedWindow() = selectedDate?.let { date ->
        HistoryWindow(
            date.atStartOfDay(kyivZone).toInstant().toEpochMilli(),
            date.plusDays(1).atStartOfDay(kyivZone).toInstant().toEpochMilli(),
        )
    }

    private fun reloadPeriod() {
        revision++
        usingLocal = false
        stopCloud()
        paintRangeButtons()
        temperature.setHistory(emptyList(), range, selectedWindow())
        humidity.setHistory(emptyList(), range, selectedWindow())
        temperatureEmpty.visibility = View.GONE
        humidityEmpty.visibility = View.GONE
        status.text = "Завантаження історії…"
        loadHistory()
    }

    private fun paintRangeButtons() {
        rangeButtons.forEach { (period, button) ->
            button.isSelected = selectedDate == null && range == period
            button.background = rounded(if (button.isSelected) accent else surface)
        }
        dateButton.isSelected = selectedDate != null
        dateButton.background = rounded(if (dateButton.isSelected) accent else surface)
        dateButton.text = selectedDate?.let { "%02d.%02d.%d".format(it.dayOfMonth, it.monthValue, it.year) }
            ?: "За дату"
        archiveButton.isSelected = selectedDate == null && range in climateArchiveRanges
        archiveButton.background = rounded(if (archiveButton.isSelected) accent else surface)
        val step = if (selectedDate == null) range.chartStepLabel else "5 хв"
        historyStep.text = "Крок $step · київський час"
    }

    private fun loadHistory() {
        if (!active) return
        main.removeCallbacks(poll)
        val ticket = revision
        val requestedRange = range
        val window = selectedWindow()
        val shortRange = requestedRange.usesMinuteSamples
        worker.execute {
            val points = runCatching {
                LocalClimateApi.wifiNetwork(this)?.let {
                    LocalClimateApi.history(this, it, requestedRange, g2 = g2, window = window)
                }
            }.getOrNull()
            main.post {
                if (!active || revision != ticket) return@post
                if (points != null) {
                    usingLocal = true
                    stopCloud()
                    render(points, "Локально · Raspberry")
                } else {
                    usingLocal = false
                    if (shortRange) stopCloud()
                    observeCloud(ticket, requestedRange, window)
                }
                val pollInterval = when {
                    shortRange -> 30_000L
                    requestedRange.usesHourlySamples || window != null -> 300_000L
                    else -> 45_000L
                }
                main.postDelayed(poll, pollInterval)
            }
        }
    }

    private fun observeCloud(ticket: Int, requestedRange: G1HistoryRange, window: HistoryWindow?) {
        if (cloud != null) return
        val subscriptionRevision = ++cloudRevision
        cloud = FirebaseG1HistoryRepository.observe(
            context = this,
            range = requestedRange,
            onPoints = { points ->
                if (active && revision == ticket && cloudRevision == subscriptionRevision && !usingLocal) {
                    render(points, "Firebase")
                }
            },
            onError = {
                if (active && revision == ticket && cloudRevision == subscriptionRevision && !usingLocal) {
                    stopCloud()
                    status.text = "Не вдалося завантажити історію з Firebase"
                }
            },
            g2 = g2,
            window = window,
        )
        if (cloud == null) status.text = "Історія недоступна"
    }

    private fun stopCloud() {
        cloudRevision++
        cloud?.close()
        cloud = null
    }

    private fun render(points: List<G1HistoryPoint>, source: String) {
        val dateWindow = selectedWindow()
        val now = System.currentTimeMillis()
        val window = dateWindow ?: HistoryWindow(now - range.durationMs, now)
        val summarize = dateWindow == null && range.chartStepMinutes > 1
        val stepMs = if (summarize) range.chartStepMinutes * 60_000L else range.sampleIntervalMs
        val chartPoints = if (summarize) summarizeClimateHistory(points, window, stepMs) else points
        val label = if (range in climateArchiveRanges) "${range.label} · $source" else source
        val lastTime = points.lastOrNull()?.let {
            SimpleDateFormat("dd.MM HH:mm", Locale("uk", "UA")).apply {
                timeZone = TimeZone.getTimeZone("Europe/Kyiv")
            }.format(Date(it.timestampMs))
        }
        status.text = if (chartPoints.isEmpty()) "$label · За цей період немає даних"
        else "$label · Точок: ${chartPoints.size} · Остання: $lastTime"
        temperature.setHistory(chartPoints, range, window, stepMs)
        humidity.setHistory(chartPoints, range, window, stepMs)
        val hasTemperature = chartPoints.any { it.zone1TemperatureC != null || it.zone2TemperatureC != null }
        val hasHumidity = chartPoints.any { it.zone1HumidityPct != null || it.zone2HumidityPct != null }
        temperatureEmpty.visibility = if (hasTemperature) View.GONE else View.VISIBLE
        humidityEmpty.visibility = if (hasHumidity) View.GONE else View.VISIBLE
    }

    private fun label(value: String, size: Float, bold: Boolean = false) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(textColor)
        if (bold) setTypeface(Typeface.DEFAULT_BOLD)
    }

    private fun rounded(color: Int) = GradientDrawable().apply {
        cornerRadius = dp(14).toFloat()
        setColor(color)
        setStroke(dp(1), Color.parseColor("#343B36"))
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()
}

internal fun showClimateArchive(
    anchor: View,
    selected: G1HistoryRange?,
    onSelect: (G1HistoryRange) -> Unit,
) {
    PopupMenu(anchor.context, anchor).apply {
        for (period in climateArchiveRanges) {
            menu.add(0, period.ordinal, 0, period.label).apply {
                isCheckable = true
                isChecked = selected == period
            }
        }
        setOnMenuItemClickListener { item ->
            onSelect(G1HistoryRange.entries[item.itemId])
            true
        }
        show()
    }
}
