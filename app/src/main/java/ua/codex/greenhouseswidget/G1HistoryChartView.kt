package ua.codex.greenhouseswidget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

class G1HistoryChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#111511")
        style = Paint.Style.FILL
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#343B36")
        style = Paint.Style.STROKE
        strokeWidth = density
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#29302B")
        style = Paint.Style.STROKE
        strokeWidth = density
    }
    private val axisTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#AAA8A2")
        textSize = 10f * resources.displayMetrics.scaledDensity
    }
    private val zone1Paint = linePaint("#E38A42")
    private val zone2Paint = linePaint("#55D6FF")
    private val zone1DotPaint = dotPaint("#E38A42")
    private val zone2DotPaint = dotPaint("#55D6FF")
    private val crosshairPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#788279")
        style = Paint.Style.STROKE
        strokeWidth = density
        alpha = 190
    }
    private val tooltipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0C1015")
        style = Paint.Style.FILL
    }
    private val tooltipBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#4A554D")
        style = Paint.Style.STROKE
        strokeWidth = density
    }
    private val tooltipTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#ECE9E3")
        textSize = 12f * resources.displayMetrics.scaledDensity
        typeface = android.graphics.Typeface.DEFAULT_BOLD
    }
    private val tooltipZone1Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E38A42")
        textSize = 12f * resources.displayMetrics.scaledDensity
    }
    private val tooltipZone2Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#55D6FF")
        textSize = 12f * resources.displayMetrics.scaledDensity
    }
    private val kyivTime = TimeZone.getTimeZone("Europe/Kyiv")
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    private var points: List<G1HistoryPoint> = emptyList()
    private var drawingPoints: List<G1HistoryPoint> = emptyList()
    private var range = G1HistoryRange.Day
    private var chartStepMs = range.sampleIntervalMs
    private var climateHistory = false
    private var g2 = false
    private var humidity = false
    private val firstLabel get() = if (g2) "Розсадник" else "Зона 1"
    private val secondLabel get() = if (g2) "Холодильник" else "Зона 2"
    private var rangeEndMs = System.currentTimeMillis()
    private var rangeStartMs = rangeEndMs - range.durationMs
    private var selectedTimestampMs: Long? = null
    private var touchStartX = 0f
    private var touchStartY = 0f

    init {
        minimumHeight = (220f * density).toInt()
        contentDescription = "Графік температури G1"
    }

    fun configureClimateHistory(isG2: Boolean, showHumidity: Boolean) {
        climateHistory = true
        g2 = isG2
        humidity = showHumidity
        val greenhouse = if (g2) "G2" else "G1"
        contentDescription = if (humidity) "Графік вологості $greenhouse" else "Графік температури $greenhouse"
    }

    private fun firstValue(point: G1HistoryPoint) =
        if (humidity) point.zone1HumidityPct else point.zone1TemperatureC

    private fun secondValue(point: G1HistoryPoint) =
        if (humidity) point.zone2HumidityPct else point.zone2TemperatureC

    fun setHistory(
        newPoints: List<G1HistoryPoint>,
        newRange: G1HistoryRange,
        window: HistoryWindow? = null,
        stepMs: Long = newRange.sampleIntervalMs,
    ) {
        val previousSelection = selectedTimestampMs
        points = newPoints.sortedBy(G1HistoryPoint::timestampMs)
        drawingPoints = if (climateHistory) points else downsample(points, 900)
        range = newRange
        chartStepMs = stepMs
        rangeEndMs = window?.endMs ?: System.currentTimeMillis()
        rangeStartMs = window?.startMs ?: (rangeEndMs - range.durationMs)
        selectedTimestampMs = previousSelection?.let { selected ->
            if (climateHistory || stepMs != newRange.sampleIntervalMs) {
                points.minByOrNull { kotlin.math.abs(it.timestampMs - selected) }?.timestampMs
                    ?.takeIf { kotlin.math.abs(it - selected) <= stepMs / 2 }
            } else {
                selected.takeIf { points.any { point -> point.timestampMs == selected } }
            }
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val outer = RectF(0f, 0f, width.toFloat(), height.toFloat())
        canvas.drawRoundRect(outer, dp(18f), dp(18f), backgroundPaint)
        canvas.drawRoundRect(
            RectF(dp(0.5f), dp(0.5f), width - dp(0.5f), height - dp(0.5f)),
            dp(18f),
            dp(18f),
            borderPaint,
        )

        val plot = RectF(dp(42f), dp(16f), width - dp(12f), height - dp(30f))
        if (plot.width() <= 0f || plot.height() <= 0f) return

        val values = buildList {
            points.forEach { point ->
                firstValue(point)?.let(::add)
                secondValue(point)?.let(::add)
            }
        }
        val rawMin = values.minOrNull()
        val rawMax = values.maxOrNull()
        val yMin = when {
            rawMin == null -> 0.0
            humidity -> floor(rawMin - 1.0).coerceIn(0.0, 96.0)
            else -> floor(rawMin - 1.0)
        }
        val yMax = when {
            rawMax == null -> if (humidity) 100.0 else 30.0
            humidity -> max(yMin + 4.0, ceil(rawMax + 1.0)).coerceAtMost(100.0)
            else -> max(yMin + 4.0, ceil(rawMax + 1.0))
        }
        val startMs = rangeStartMs

        drawGrid(canvas, plot, yMin, yMax, startMs, rangeEndMs)
        drawSeries(canvas, plot, yMin, yMax, startMs, rangeEndMs, zone1Paint, zone1DotPaint, ::firstValue)
        drawSeries(canvas, plot, yMin, yMax, startMs, rangeEndMs, zone2Paint, zone2DotPaint, ::secondValue)
        selectedPoint()?.let { point ->
            drawSelection(canvas, plot, point, yMin, yMax, startMs, rangeEndMs)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (points.isEmpty()) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchStartX = event.x
                touchStartY = event.y
                parent?.requestDisallowInterceptTouchEvent(true)
                selectNearestPoint(event.x)
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val horizontal = kotlin.math.abs(event.x - touchStartX)
                val vertical = kotlin.math.abs(event.y - touchStartY)
                if (vertical > touchSlop && vertical > horizontal) {
                    parent?.requestDisallowInterceptTouchEvent(false)
                } else {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    selectNearestPoint(event.x)
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                selectNearestPoint(event.x)
                parent?.requestDisallowInterceptTouchEvent(false)
                performClick()
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun drawGrid(
        canvas: Canvas,
        plot: RectF,
        yMin: Double,
        yMax: Double,
        startMs: Long,
        endMs: Long,
    ) {
        val horizontalLines = 4
        for (index in 0..horizontalLines) {
            val fraction = index.toFloat() / horizontalLines
            val y = plot.bottom - fraction * plot.height()
            canvas.drawLine(plot.left, y, plot.right, y, gridPaint)
            val value = yMin + fraction * (yMax - yMin)
            val label = "${value.toInt()}${if (humidity) "%" else "°"}"
            canvas.drawText(label, dp(7f), y + dp(4f), axisTextPaint)
        }

        val formatter = SimpleDateFormat(
            when {
                range.durationMs >= G1HistoryRange.Year.durationMs -> "dd.MM.yy"
                range.durationMs <= G1HistoryRange.Day.durationMs -> "HH:mm"
                else -> "dd.MM"
            },
            Locale("uk", "UA"),
        ).apply { timeZone = kyivTime }
        val verticalLines = 3
        for (index in 0..verticalLines) {
            val fraction = index.toFloat() / verticalLines
            val x = plot.left + fraction * plot.width()
            canvas.drawLine(x, plot.top, x, plot.bottom, gridPaint)
            val timestamp = startMs + ((endMs - startMs) * fraction).toLong()
            val label = formatter.format(Date(timestamp))
            val textWidth = axisTextPaint.measureText(label)
            val labelX = (x - textWidth / 2f).coerceIn(plot.left, plot.right - textWidth)
            canvas.drawText(label, labelX, height - dp(9f), axisTextPaint)
        }
    }

    private fun drawSeries(
        canvas: Canvas,
        plot: RectF,
        yMin: Double,
        yMax: Double,
        startMs: Long,
        endMs: Long,
        linePaint: Paint,
        dotPaint: Paint,
        value: (G1HistoryPoint) -> Double?,
    ) {
        val path = Path()
        var validCount = 0
        var lastX = 0f
        var lastY = 0f
        var lastTimestamp = 0L
        drawingPoints.forEach { point ->
            val temperature = value(point) ?: return@forEach
            if (point.timestampMs !in startMs..endMs) return@forEach
            val xFraction = (point.timestampMs - startMs).toDouble() / (endMs - startMs).toDouble()
            val yFraction = ((temperature - yMin) / (yMax - yMin)).coerceIn(0.0, 1.0)
            val x = plot.left + xFraction.toFloat() * plot.width()
            val y = plot.bottom - yFraction.toFloat() * plot.height()
            val hasGap = (climateHistory || chartStepMs != range.sampleIntervalMs) &&
                point.timestampMs - lastTimestamp > chartStepMs
            if (validCount == 0 || hasGap) {
                path.moveTo(x, y)
                if (climateHistory || hasGap) canvas.drawCircle(x, y, dp(2f), dotPaint)
            } else {
                path.lineTo(x, y)
            }
            lastTimestamp = point.timestampMs
            validCount += 1
            lastX = x
            lastY = y
        }
        if (validCount > 1) canvas.drawPath(path, linePaint)
        if (validCount > 0) {
            canvas.drawCircle(lastX, lastY, dp(4.5f), dotPaint)
            canvas.drawCircle(lastX, lastY, dp(2f), backgroundPaint)
        }
    }

    private fun selectNearestPoint(touchX: Float) {
        if (points.isEmpty() || width <= 0) return
        val plotLeft = dp(42f)
        val plotRight = width - dp(12f)
        val fraction = ((touchX - plotLeft) / (plotRight - plotLeft)).coerceIn(0f, 1f)
        val targetTimestamp = rangeStartMs + ((rangeEndMs - rangeStartMs) * fraction).toLong()
        val index = points.binarySearchBy(targetTimestamp) { it.timestampMs }
        val insertion = if (index >= 0) index else -index - 1
        val nearest = when {
            insertion <= 0 -> points.first()
            insertion >= points.size -> points.last()
            else -> {
                val before = points[insertion - 1]
                val after = points[insertion]
                if (targetTimestamp - before.timestampMs <= after.timestampMs - targetTimestamp) {
                    before
                } else {
                    after
                }
            }
        }
        selectedTimestampMs = nearest.timestampMs
        contentDescription = selectionDescription(nearest)
        invalidate()
    }

    private fun selectedPoint(): G1HistoryPoint? {
        val timestamp = selectedTimestampMs ?: return null
        return points.firstOrNull { it.timestampMs == timestamp }
    }

    private fun drawSelection(
        canvas: Canvas,
        plot: RectF,
        point: G1HistoryPoint,
        yMin: Double,
        yMax: Double,
        startMs: Long,
        endMs: Long,
    ) {
        if (point.timestampMs !in startMs..endMs) return
        val xFraction = (point.timestampMs - startMs).toDouble() / (endMs - startMs).toDouble()
        val x = plot.left + xFraction.toFloat() * plot.width()
        canvas.drawLine(x, plot.top, x, plot.bottom, crosshairPaint)
        drawSelectionDot(canvas, plot, x, firstValue(point), yMin, yMax, zone1DotPaint)
        drawSelectionDot(canvas, plot, x, secondValue(point), yMin, yMax, zone2DotPaint)

        val tooltipWidth = min(dp(220f), plot.width() - dp(8f))
        val firstRange = if (humidity) point.zone1HumidityRange else point.zone1TemperatureRange
        val secondRange = if (humidity) point.zone2HumidityRange else point.zone2TemperatureRange
        val showExtremes = firstRange != null || secondRange != null
        val tooltipHeight = dp(if (showExtremes) 118f else 82f)
        val proposedLeft = x + dp(10f)
        val left = if (proposedLeft + tooltipWidth <= plot.right) {
            proposedLeft
        } else {
            (x - tooltipWidth - dp(10f)).coerceAtLeast(plot.left)
        }
        val top = plot.top + dp(8f)
        val rect = RectF(left, top, left + tooltipWidth, top + tooltipHeight)
        canvas.drawRoundRect(rect, dp(10f), dp(10f), tooltipPaint)
        canvas.drawRoundRect(rect, dp(10f), dp(10f), tooltipBorderPaint)

        val datePattern = if (range.durationMs >= G1HistoryRange.Year.durationMs) "dd.MM.yy, HH:mm" else "dd.MM, HH:mm"
        val date = SimpleDateFormat(datePattern, Locale("uk", "UA")).apply {
            timeZone = kyivTime
        }.format(Date(point.timestampMs))
        val textLeft = rect.left + dp(12f)
        canvas.drawText(date, textLeft, rect.top + dp(21f), tooltipTitlePaint)
        val firstReading = tooltipReading(firstValue(point), point.zone1HumidityPct)
        val secondReading = tooltipReading(secondValue(point), point.zone2HumidityPct)
        canvas.drawText(
            "$firstLabel: $firstReading",
            textLeft,
            rect.top + dp(45f),
            tooltipZone1Paint,
        )
        canvas.drawText(
            "$secondLabel: $secondReading",
            textLeft,
            rect.top + dp(if (showExtremes) 81f else 68f),
            tooltipZone2Paint,
        )
        if (showExtremes) {
            canvas.drawText(extremes(firstRange), textLeft, rect.top + dp(62f), tooltipZone1Paint)
            canvas.drawText(extremes(secondRange), textLeft, rect.top + dp(100f), tooltipZone2Paint)
        }
    }

    private fun drawSelectionDot(
        canvas: Canvas,
        plot: RectF,
        x: Float,
        temperature: Double?,
        yMin: Double,
        yMax: Double,
        paint: Paint,
    ) {
        temperature ?: return
        val yFraction = ((temperature - yMin) / (yMax - yMin)).coerceIn(0.0, 1.0)
        val y = plot.bottom - yFraction.toFloat() * plot.height()
        canvas.drawCircle(x, y, dp(6f), paint)
        canvas.drawCircle(x, y, dp(2.5f), tooltipPaint)
    }

    private fun selectionDescription(point: G1HistoryPoint): String {
        val date = SimpleDateFormat("dd.MM, HH:mm", Locale("uk", "UA")).apply {
            timeZone = kyivTime
        }.format(Date(point.timestampMs))
        return "$date. $firstLabel ${tooltipReading(firstValue(point), point.zone1HumidityPct)}. " +
            "$secondLabel ${tooltipReading(secondValue(point), point.zone2HumidityPct)}."
    }

    private fun tooltipReading(value: Double?, humidityPct: Double?): String = when {
        humidity -> formatHumidity(value)
        climateHistory -> formatTemperature(value)
        else -> "${formatTemperature(value)}  •  ${formatHumidity(humidityPct)}"
    }

    private fun extremes(bounds: ClosedFloatingPointRange<Double>?): String {
        bounds ?: return "—"
        val format = if (humidity) ::formatHumidity else ::formatTemperature
        return "Мін / макс ${format(bounds.start)} / ${format(bounds.endInclusive)}"
    }

    private fun formatTemperature(value: Double?): String =
        value?.let { String.format(Locale.US, "%.1f°C", it) } ?: "—"

    private fun formatHumidity(value: Double?): String =
        value?.let { String.format(Locale.US, "%.1f%%", it) } ?: "—"

    private fun linePaint(colorHex: String) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor(colorHex)
        style = Paint.Style.STROKE
        strokeWidth = dp(2.2f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private fun dotPaint(colorHex: String) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor(colorHex)
        style = Paint.Style.FILL
    }

    private fun downsample(source: List<G1HistoryPoint>, maxPoints: Int): List<G1HistoryPoint> {
        if (source.size <= maxPoints) return source
        val step = source.size.toDouble() / maxPoints.toDouble()
        return buildList(maxPoints + 1) {
            var cursor = 0.0
            while (cursor < source.size) {
                add(source[min(cursor.toInt(), source.lastIndex)])
                cursor += step
            }
            if (lastOrNull() !== source.last()) add(source.last())
        }
    }

    private fun dp(value: Float): Float = value * density
}
