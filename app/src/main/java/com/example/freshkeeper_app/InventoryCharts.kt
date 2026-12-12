package com.example.freshkeeper_app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import kotlin.math.max
import kotlin.math.min

class InventoryStatusDonutView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var vigentes = 0
    private var proximos = 0
    private var vencidos = 0

    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.BUTT
    }

    private val centerNumberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_primary)
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private val centerLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_secondary)
        textAlign = Paint.Align.CENTER
    }

    private val rectF = RectF()

    fun setData(vigentes: Int, proximos: Int, vencidos: Int) {
        this.vigentes = max(0, vigentes)
        this.proximos = max(0, proximos)
        this.vencidos = max(0, vencidos)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val size = min(width - paddingLeft - paddingRight, height - paddingTop - paddingBottom).toFloat()
        if (size <= 0f) return

        val stroke = size * 0.16f
        arcPaint.strokeWidth = stroke

        val cx = width / 2f
        val cy = height / 2f
        val radius = (size - stroke) / 2f
        rectF.set(cx - radius, cy - radius, cx + radius, cy + radius)

        val sumEstado = vigentes + proximos + vencidos
        if (sumEstado == 0) {
            arcPaint.color = ContextCompat.getColor(context, R.color.divider_soft)
            canvas.drawArc(rectF, 0f, 360f, false, arcPaint)
        } else {
            val segments = listOf(
                vigentes to Color.parseColor("#1A936F"),
                proximos to Color.parseColor("#E67E22"),
                vencidos to Color.parseColor("#D32F2F")
            ).filter { it.first > 0 }

            val gap = if (segments.size > 1) 3f else 0f
            val totalGap = gap * segments.size
            val usableSweep = 360f - totalGap
            var startAngle = -90f

            for ((count, color) in segments) {
                val sweep = (count.toFloat() / sumEstado.toFloat()) * usableSweep
                arcPaint.color = color
                canvas.drawArc(rectF, startAngle, sweep, false, arcPaint)
                startAngle += sweep + gap
            }
        }

        centerNumberPaint.textSize = size * 0.22f
        centerLabelPaint.textSize = size * 0.105f

        val numberBaseline = cy - (centerNumberPaint.descent() + centerNumberPaint.ascent()) / 2f - size * 0.05f
        canvas.drawText(sumEstado.toString(), cx, numberBaseline, centerNumberPaint)

        val labelText = if (sumEstado == 1) "producto" else "productos"
        canvas.drawText(labelText, cx, numberBaseline + size * 0.15f, centerLabelPaint)
    }
}

class CategoryBarChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var stats: List<CategoryStat> = emptyList()
    private val density = resources.displayMetrics.density
    private val scaledDensity = resources.displayMetrics.scaledDensity

    private val palette = listOf(
        Color.parseColor("#1A936F"),
        Color.parseColor("#114B5F"),
        Color.parseColor("#E67E22"),
        Color.parseColor("#2E8B57"),
        Color.parseColor("#4A7C59"),
        Color.parseColor("#3B82F6"),
        Color.parseColor("#8D6E63"),
        Color.parseColor("#D32F2F")
    )

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.divider_soft)
        style = Paint.Style.FILL
    }

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_primary)
        textSize = 13f * scaledDensity
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private val countPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_secondary)
        textSize = 13f * scaledDensity
        textAlign = Paint.Align.RIGHT
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }

    private val emptyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_hint)
        textSize = 14f * scaledDensity
        textAlign = Paint.Align.CENTER
    }

    private val barRect = RectF()
    private val trackRect = RectF()

    fun setData(categories: List<CategoryStat>) {
        this.stats = categories
        requestLayout()
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desiredWidth = suggestedMinimumWidth + paddingLeft + paddingRight
        val measuredWidth = resolveSize(desiredWidth, widthMeasureSpec)

        val rowHeightPx = (44f * density).toInt()
        val desiredHeight = if (stats.isEmpty()) {
            (72f * density).toInt() + paddingTop + paddingBottom
        } else {
            stats.size * rowHeightPx + paddingTop + paddingBottom
        }
        val measuredHeight = resolveSize(desiredHeight, heightMeasureSpec)
        setMeasuredDimension(measuredWidth, measuredHeight)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val contentLeft = paddingLeft.toFloat()
        val contentRight = (width - paddingRight).toFloat()
        val contentWidth = contentRight - contentLeft
        if (contentWidth <= 0f) return

        if (stats.isEmpty()) {
            val cy = height / 2f - (emptyPaint.descent() + emptyPaint.ascent()) / 2f
            canvas.drawText("Aún no hay productos por categoría", width / 2f, cy, emptyPaint)
            return
        }

        val maxCount = max(1, stats.maxOf { it.count })
        val rowHeight = 44f * density
        val barHeight = 10f * density
        val cornerRadius = 5f * density
        val labelYOffset = 15f * density
        val barTopOffset = 22f * density

        stats.forEachIndexed { index, item ->
            val topY = paddingTop + index * rowHeight
            val countText = item.count.toString()
            val reservedCountWidth = countPaint.measureText(countText) + 12f * density
            val availableLabelWidth = max(40f, contentWidth - reservedCountWidth)

            val ellipsized = TextUtils.ellipsize(
                item.category,
                labelPaint,
                availableLabelWidth,
                TextUtils.TruncateAt.END
            ).toString()

            canvas.drawText(ellipsized, contentLeft, topY + labelYOffset, labelPaint)
            canvas.drawText(countText, contentRight, topY + labelYOffset, countPaint)

            val barTop = topY + barTopOffset
            val barBottom = barTop + barHeight
            trackRect.set(contentLeft, barTop, contentRight, barBottom)
            canvas.drawRoundRect(trackRect, cornerRadius, cornerRadius, trackPaint)

            val ratio = item.count.toFloat() / maxCount.toFloat()
            val fillWidth = max(barHeight, contentWidth * ratio)
            barRect.set(contentLeft, barTop, min(contentRight, contentLeft + fillWidth), barBottom)
            barPaint.color = palette[index % palette.size]
            canvas.drawRoundRect(barRect, cornerRadius, cornerRadius, barPaint)
        }
    }
}
