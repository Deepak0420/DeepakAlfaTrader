package com.deepakalfa.trader.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import com.deepakalfa.trader.engine.TechnicalIndicators
import com.deepakalfa.trader.model.Candle

class MiniCandleChartView(context: Context) : View(context) {

    private var candles: List<Candle> = emptyList()

    private val bgPaint = Paint().apply { color = Color.rgb(10, 21, 36) }
    private val gridPaint = Paint().apply {
        color = Color.argb(50, 159, 179, 200)
        strokeWidth = 1.5f
    }
    private val bullPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(22, 199, 132)
        strokeWidth = 3f
    }
    private val bearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(234, 57, 67)
        strokeWidth = 3f
    }
    private val ema9Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(0, 217, 197)
        style = Paint.Style.STROKE
        strokeWidth = 3.5f
    }
    private val ema21Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(245, 183, 0)
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    private val priceLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(180, 0, 217, 197)
        strokeWidth = 2f
        pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(159, 179, 200)
        textSize = 26f
    }

    fun setCandles(data: List<Candle>) {
        candles = data.takeLast(40)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        if (candles.size < 2) {
            canvas.drawText("Waiting for live candles...", 28f, h / 2f, textPaint)
            return
        }

        val padTop = 26f
        val padBottom = 26f
        val padLeft = 16f
        val padRight = 16f
        val chartW = (w - padLeft - padRight).coerceAtLeast(1f)
        val chartH = (h - padTop - padBottom).coerceAtLeast(1f)

        val minLow = candles.minOf { it.low }
        val maxHigh = candles.maxOf { it.high }
        val range = (maxHigh - minLow).coerceAtLeast(1e-6)

        fun yFor(price: Double): Float {
            val ratio = ((price - minLow) / range).toFloat()
            return padTop + chartH * (1f - ratio)
        }

        // Horizontal grid lines
        for (i in 0..3) {
            val gy = padTop + (chartH / 3f) * i
            canvas.drawLine(padLeft, gy, w - padRight, gy, gridPaint)
        }

        val stepX = chartW / candles.size.toFloat()
        val bodyW = (stepX * 0.62f).coerceAtLeast(4f)

        // Draw candles
        candles.forEachIndexed { idx, c ->
            val cx = padLeft + idx * stepX + stepX / 2f
            val paint = if (c.close >= c.open) bullPaint else bearPaint
            val yHigh = yFor(c.high)
            val yLow = yFor(c.low)
            val yOpen = yFor(c.open)
            val yClose = yFor(c.close)

            canvas.drawLine(cx, yHigh, cx, yLow, paint)
            val top = minOf(yOpen, yClose)
            val bottom = maxOf(yOpen, yClose).coerceAtLeast(top + 2.5f)
            canvas.drawRect(cx - bodyW / 2f, top, cx + bodyW / 2f, bottom, paint)
        }

        // Draw EMA 9 and EMA 21
        val closes = candles.map { it.close }
        val ema9 = TechnicalIndicators.calculateEmaSeries(closes, 9)
        val ema21 = TechnicalIndicators.calculateEmaSeries(closes, 21)

        drawLineSeries(canvas, ema9, padLeft, stepX, ::yFor, ema9Paint)
        drawLineSeries(canvas, ema21, padLeft, stepX, ::yFor, ema21Paint)

        // Live price dashed line
        val lastPrice = candles.last().close
        val yLast = yFor(lastPrice)
        canvas.drawLine(padLeft, yLast, w - padRight, yLast, priceLinePaint)

        // Legend
        canvas.drawText("EMA9 (Cyan) · EMA21 (Amber)", padLeft + 8f, 22f, textPaint)
    }

    private fun drawLineSeries(
        canvas: Canvas,
        series: List<Double>,
        padLeft: Float,
        stepX: Float,
        yFor: (Double) -> Float,
        paint: Paint
    ) {
        if (series.size < 2) return
        val path = Path()
        series.forEachIndexed { idx, v ->
            val x = padLeft + idx * stepX + stepX / 2f
            val y = yFor(v)
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        canvas.drawPath(path, paint)
    }
}
