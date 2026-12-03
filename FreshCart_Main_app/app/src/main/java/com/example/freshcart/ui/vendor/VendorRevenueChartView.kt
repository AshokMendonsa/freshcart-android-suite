package com.example.freshcart.ui.vendor

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View

/**
 * High-performance, lightweight revenue bar chart drawn on Canvas.
 * Supports Dark & Light themes, zero-value baseline pillars, and gradient styling.
 */
class VendorRevenueChartView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val selectedBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#10B981")
        style = Paint.Style.FILL
    }
    private val baselinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#334155")
        strokeWidth = 2f
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1E293B")
        strokeWidth = 1.5f
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#94A3B8")
        textSize = 28f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
    }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F8FAFC")
        textSize = 26f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }
    private val todayLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#34D399")
        textSize = 28f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }

    private val gradientColors = intArrayOf(
        Color.parseColor("#34D399"),
        Color.parseColor("#059669")
    )
    private val zeroGradientColors = intArrayOf(
        Color.parseColor("#1E293B"),
        Color.parseColor("#334155")
    )

    var values: List<Float> = emptyList()
        set(value) {
            field = value
            invalidate()
        }

    var labels: List<String> = emptyList()
        set(value) {
            field = value
            invalidate()
        }

    var todayIndex: Int = 6

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val activeValues = if (values.isNotEmpty()) values else listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f)
        val activeLabels = if (labels.isNotEmpty()) labels else listOf("M", "T", "W", "T", "F", "S", "Today")

        val count = activeValues.size
        val paddingLeft = 16f
        val paddingRight = 16f
        val paddingTop = 44f
        val paddingBottom = 48f

        val chartWidth = width - paddingLeft - paddingRight
        val chartHeight = height - paddingTop - paddingBottom

        val maxVal = activeValues.maxOrNull()?.takeIf { it > 0 } ?: 100f
        val barWidth = (chartWidth / count) * 0.52f
        val barSpacing = chartWidth / count

        // Grid lines
        for (i in 1..3) {
            val y = paddingTop + chartHeight * (1 - i / 4f)
            canvas.drawLine(paddingLeft, y, width - paddingRight, y, gridPaint)
        }

        // Baseline
        canvas.drawLine(paddingLeft, paddingTop + chartHeight, width - paddingRight, paddingTop + chartHeight, baselinePaint)

        // Bars
        for (i in 0 until count) {
            val valAmount = activeValues[i]
            val isNonZero = valAmount > 0
            val barHeight = if (isNonZero) {
                ((valAmount / maxVal) * chartHeight).coerceAtLeast(18f)
            } else {
                8f // Subtle pill placeholder for 0 revenue
            }

            val left = paddingLeft + i * barSpacing + (barSpacing - barWidth) / 2f
            val top = paddingTop + chartHeight - barHeight
            val right = left + barWidth
            val bottom = paddingTop + chartHeight

            val rect = RectF(left, top, right, bottom)
            val radius = 8f

            if (i == todayIndex) {
                // Today's bar - vibrant green gradient
                selectedBarPaint.shader = LinearGradient(
                    left, top, left, bottom,
                    gradientColors[0], gradientColors[1], Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(rect, radius, radius, selectedBarPaint)

                // Value label above bar
                val valueText = "₹${valAmount.toInt()}"
                canvas.drawText(valueText, left + barWidth / 2, top - 8f, valuePaint)
            } else {
                if (isNonZero) {
                    barPaint.shader = LinearGradient(
                        left, top, left, bottom,
                        Color.parseColor("#6EE7B7"), Color.parseColor("#10B981"), Shader.TileMode.CLAMP
                    )
                    // Display value on non-zero past days too
                    val valueText = "₹${valAmount.toInt()}"
                    canvas.drawText(valueText, left + barWidth / 2, top - 8f, valuePaint)
                } else {
                    barPaint.shader = LinearGradient(
                        left, top, left, bottom,
                        zeroGradientColors[0], zeroGradientColors[1], Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRoundRect(rect, radius, radius, barPaint)
            }

            // Day label below bar
            val label = if (i < activeLabels.size) activeLabels[i] else ""
            val labelPaintToUse = if (i == todayIndex) todayLabelPaint else labelPaint
            canvas.drawText(label, left + barWidth / 2, paddingTop + chartHeight + 34f, labelPaintToUse)
        }
    }
}
