package ua.codex.greenhouseswidget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import java.util.Locale
import kotlin.math.min

internal enum class G1MetricIconKind {
    Thermometer,
    Droplet,
    Pause,
    Active,
    Error,
    Auto,
    Manual,
    Status,
}

internal class G1MetricIconView(
    context: Context,
    initialKind: G1MetricIconKind,
) : View(context) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    private var kind = initialKind
    private var iconColor = Color.parseColor("#55D6FF")

    fun showState(value: String?) {
        val normalized = value?.trim()?.lowercase(Locale.ROOT).orEmpty()
        kind = when {
            normalized.contains("error") || normalized.contains("alarm") ||
                normalized.contains("fault") || normalized.contains("авар") -> G1MetricIconKind.Error
            normalized.contains("pause") || normalized.contains("пауза") -> G1MetricIconKind.Pause
            normalized.contains("open") || normalized.contains("close") ||
                normalized.contains("run") || normalized.contains("робот") -> G1MetricIconKind.Active
            else -> G1MetricIconKind.Status
        }
        iconColor = if (kind == G1MetricIconKind.Error) {
            Color.parseColor("#FF6464")
        } else {
            Color.parseColor("#55D6FF")
        }
        invalidate()
    }

    fun showMode(value: String?) {
        val normalized = value?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val manual = normalized == "manual" || normalized == "ручний"
        kind = if (manual) G1MetricIconKind.Manual else G1MetricIconKind.Auto
        iconColor = Color.parseColor(if (manual) "#FF6464" else "#55D6FF")
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = min(width, height).toFloat()
        if (size <= 0f) return
        val left = (width - size) / 2f
        val top = (height - size) / 2f
        canvas.save()
        canvas.translate(left, top)
        paint.color = iconColor
        paint.strokeWidth = size * 0.09f
        path.reset()

        when (kind) {
            G1MetricIconKind.Thermometer -> drawThermometer(canvas, size)
            G1MetricIconKind.Droplet -> drawDroplet(canvas, size)
            G1MetricIconKind.Pause -> drawPause(canvas, size)
            G1MetricIconKind.Active -> drawActive(canvas, size)
            G1MetricIconKind.Error -> drawError(canvas, size)
            G1MetricIconKind.Auto -> drawAuto(canvas, size)
            G1MetricIconKind.Manual -> drawManual(canvas, size)
            G1MetricIconKind.Status -> drawStatus(canvas, size)
        }
        canvas.restore()
    }

    private fun drawThermometer(canvas: Canvas, size: Float) {
        val centerX = size * 0.5f
        val stem = RectF(size * 0.39f, size * 0.10f, size * 0.61f, size * 0.68f)
        canvas.drawRoundRect(stem, size * 0.11f, size * 0.11f, paint)
        canvas.drawCircle(centerX, size * 0.73f, size * 0.19f, paint)
        canvas.drawLine(centerX, size * 0.35f, centerX, size * 0.72f, paint)
    }

    private fun drawDroplet(canvas: Canvas, size: Float) {
        path.moveTo(size * 0.5f, size * 0.08f)
        path.cubicTo(size * 0.35f, size * 0.31f, size * 0.20f, size * 0.49f, size * 0.20f, size * 0.65f)
        path.cubicTo(size * 0.20f, size * 0.86f, size * 0.35f, size * 0.94f, size * 0.5f, size * 0.94f)
        path.cubicTo(size * 0.65f, size * 0.94f, size * 0.80f, size * 0.86f, size * 0.80f, size * 0.65f)
        path.cubicTo(size * 0.80f, size * 0.49f, size * 0.65f, size * 0.31f, size * 0.5f, size * 0.08f)
        canvas.drawPath(path, paint)
    }

    private fun drawPause(canvas: Canvas, size: Float) {
        canvas.drawCircle(size * 0.5f, size * 0.5f, size * 0.38f, paint)
        canvas.drawLine(size * 0.40f, size * 0.35f, size * 0.40f, size * 0.65f, paint)
        canvas.drawLine(size * 0.60f, size * 0.35f, size * 0.60f, size * 0.65f, paint)
    }

    private fun drawActive(canvas: Canvas, size: Float) {
        canvas.drawCircle(size * 0.5f, size * 0.5f, size * 0.38f, paint)
        path.moveTo(size * 0.42f, size * 0.32f)
        path.lineTo(size * 0.42f, size * 0.68f)
        path.lineTo(size * 0.70f, size * 0.50f)
        path.close()
        canvas.drawPath(path, paint)
    }

    private fun drawError(canvas: Canvas, size: Float) {
        canvas.drawCircle(size * 0.5f, size * 0.5f, size * 0.38f, paint)
        canvas.drawLine(size * 0.5f, size * 0.29f, size * 0.5f, size * 0.56f, paint)
        canvas.drawPoint(size * 0.5f, size * 0.70f, paint)
    }

    private fun drawAuto(canvas: Canvas, size: Float) {
        val arc = RectF(size * 0.17f, size * 0.17f, size * 0.83f, size * 0.83f)
        canvas.drawArc(arc, 205f, 215f, false, paint)
        canvas.drawArc(arc, 25f, 215f, false, paint)
        canvas.drawLine(size * 0.20f, size * 0.32f, size * 0.18f, size * 0.12f, paint)
        canvas.drawLine(size * 0.20f, size * 0.32f, size * 0.38f, size * 0.25f, paint)
        canvas.drawLine(size * 0.80f, size * 0.68f, size * 0.82f, size * 0.88f, paint)
        canvas.drawLine(size * 0.80f, size * 0.68f, size * 0.62f, size * 0.75f, paint)
    }

    private fun drawManual(canvas: Canvas, size: Float) {
        path.moveTo(size * 0.42f, size * 0.50f)
        path.lineTo(size * 0.42f, size * 0.23f)
        path.cubicTo(size * 0.42f, size * 0.13f, size * 0.56f, size * 0.13f, size * 0.56f, size * 0.23f)
        path.lineTo(size * 0.56f, size * 0.46f)
        path.lineTo(size * 0.63f, size * 0.35f)
        path.cubicTo(size * 0.68f, size * 0.28f, size * 0.78f, size * 0.34f, size * 0.74f, size * 0.43f)
        path.lineTo(size * 0.63f, size * 0.76f)
        path.cubicTo(size * 0.59f, size * 0.88f, size * 0.32f, size * 0.88f, size * 0.25f, size * 0.74f)
        path.lineTo(size * 0.17f, size * 0.58f)
        path.cubicTo(size * 0.12f, size * 0.48f, size * 0.25f, size * 0.41f, size * 0.32f, size * 0.50f)
        path.lineTo(size * 0.42f, size * 0.62f)
        canvas.drawPath(path, paint)
        canvas.drawCircle(size * 0.49f, size * 0.20f, size * 0.18f, paint)
    }

    private fun drawStatus(canvas: Canvas, size: Float) {
        canvas.drawCircle(size * 0.5f, size * 0.5f, size * 0.38f, paint)
        canvas.drawCircle(size * 0.5f, size * 0.5f, size * 0.10f, paint)
    }
}
