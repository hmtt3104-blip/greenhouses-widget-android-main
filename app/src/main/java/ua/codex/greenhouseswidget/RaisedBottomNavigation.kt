package ua.codex.greenhouseswidget

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

internal class RaisedBottomNavBackground(context: Context) : View(context) {
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#151816")
        style = Paint.Style.FILL
        setShadowLayer(dp(8f), 0f, dp(3f), Color.argb(115, 0, 0, 0))
    }
    private val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#343A34")
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
    }
    private val path = Path()
    private var selectedIndex = 0
    private var animatedCenter = 0f
    private var animator: ValueAnimator? = null

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    fun select(index: Int, animate: Boolean) {
        val safeIndex = index.coerceIn(0, 3)
        val target = itemCenter(safeIndex)
        selectedIndex = safeIndex
        if (!isLaidOut || width == 0 || !animate) {
            animatedCenter = target
            animator?.cancel()
            invalidate()
            return
        }
        if (animatedCenter == 0f) animatedCenter = itemCenter(selectedIndex)
        animator?.cancel()
        animator = ValueAnimator.ofFloat(animatedCenter, target).apply {
            duration = 210L
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener {
                animatedCenter = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (animatedCenter == 0f || oldw != w) animatedCenter = itemCenter(selectedIndex)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return

        val left = dp(3f)
        val right = width - dp(3f)
        val bodyTop = dp(22f)
        val bottom = height - dp(4f)
        val radius = dp(25f)
        val bumpHalf = dp(35f)
        val bumpTop = dp(3f)
        val center = animatedCenter.takeIf { it > 0f } ?: itemCenter(selectedIndex)
        val bumpStart = center - bumpHalf
        val bumpEnd = center + bumpHalf
        val topLeftRadius = minOf(radius, (bumpStart - left).coerceAtLeast(0f))
        val topRightRadius = minOf(radius, (right - bumpEnd).coerceAtLeast(0f))

        path.reset()
        path.moveTo(left + topLeftRadius, bodyTop)
        path.lineTo(bumpStart, bodyTop)
        path.cubicTo(
            center - dp(26f), bodyTop,
            center - dp(29f), bumpTop,
            center, bumpTop,
        )
        path.cubicTo(
            center + dp(29f), bumpTop,
            center + dp(26f), bodyTop,
            bumpEnd, bodyTop,
        )
        path.lineTo(right - topRightRadius, bodyTop)
        path.quadTo(right, bodyTop, right, bodyTop + topRightRadius)
        path.lineTo(right, bottom - radius)
        path.quadTo(right, bottom, right - radius, bottom)
        path.lineTo(left + radius, bottom)
        path.quadTo(left, bottom, left, bottom - radius)
        path.lineTo(left, bodyTop + topLeftRadius)
        path.quadTo(left, bodyTop, left + topLeftRadius, bodyTop)
        path.close()

        canvas.drawPath(path, fillPaint)
        canvas.drawPath(path, edgePaint)
    }

    private fun itemCenter(index: Int): Float {
        if (width <= 0) return 0f
        val itemInset = dp(18f)
        val itemWidth = width - itemInset * 2f
        return itemInset + itemWidth * ((index * 2f + 1f) / 8f)
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density
}

internal class RaisedBottomNavItem(
    context: Context,
    label: String,
    iconRes: Int,
) : LinearLayout(context) {
    private val primary = Color.parseColor("#C87532")
    private val lightGray = Color.parseColor("#AAA8A2")
    private val selectedSurface = Color.parseColor("#252A26")
    private val icon = ImageView(context)
    private val caption = TextView(context)
    private val iconHolder = FrameLayout(context)

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        isClickable = true
        isFocusable = true
        setPadding(dp(3), 0, dp(3), dp(4))

        icon.setImageResource(iconRes)
        icon.scaleType = ImageView.ScaleType.CENTER_INSIDE
        iconHolder.addView(
            icon,
            FrameLayout.LayoutParams(dp(27), dp(27), Gravity.CENTER),
        )
        addView(iconHolder, LayoutParams(dp(52), dp(52)))

        caption.text = label
        caption.gravity = Gravity.CENTER
        caption.textSize = 13f
        caption.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.NORMAL)
        addView(caption, LayoutParams(LayoutParams.MATCH_PARENT, dp(23)))

        setSelectedState(false, animate = false)
    }

    fun setSelectedState(selected: Boolean, animate: Boolean) {
        val targetTranslation = if (selected) 0f else dp(15).toFloat()
        if (animate) {
            iconHolder.animate()
                .translationY(targetTranslation)
                .setDuration(190L)
                .setInterpolator(DecelerateInterpolator(1.7f))
                .start()
        } else {
            iconHolder.translationY = targetTranslation
        }

        iconHolder.background = if (selected) {
            GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(selectedSurface)
                setStroke(dp(1), Color.parseColor("#82512F"))
            }
        } else {
            null
        }
        iconHolder.elevation = if (selected) dp(8).toFloat() else 0f
        icon.drawable?.mutate()?.setTint(if (selected) primary else lightGray)
        caption.setTextColor(if (selected) primary else lightGray)
        caption.setTypeface(
            android.graphics.Typeface.DEFAULT,
            if (selected) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL,
        )
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density + 0.5f).toInt()
}
