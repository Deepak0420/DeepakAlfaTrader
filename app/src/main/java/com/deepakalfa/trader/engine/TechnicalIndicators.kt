package com.deepakalfa.trader.engine

import com.deepakalfa.trader.model.Candle
import com.deepakalfa.trader.model.IndicatorSnapshot
import kotlin.math.sqrt

object TechnicalIndicators {

    fun calculateEmaSeries(values: List<Double>, period: Int): List<Double> {
        if (values.isEmpty() || period <= 0) return emptyList()
        val k = 2.0 / (period + 1.0)
        val result = MutableList(values.size) { 0.0 }
        var ema = values[0]
        result[0] = ema
        for (i in 1 until values.size) {
            ema = (values[i] - ema) * k + ema
            result[i] = ema
        }
        return result
    }

    fun calculateSmma(values: List<Double>, period: Int): Double {
        if (values.size < period || period <= 0) return values.lastOrNull() ?: 0.0
        var smma = values.take(period).average()
        for (i in period until values.size) {
            smma = (smma * (period - 1) + values[i]) / period
        }
        return smma
    }

    fun calculateRsi(closes: List<Double>, period: Int = 14): Double {
        if (closes.size <= period) return 50.0
        var gainSum = 0.0
        var lossSum = 0.0
        for (i in 1..period) {
            val diff = closes[i] - closes[i - 1]
            if (diff >= 0) gainSum += diff else lossSum -= diff
        }
        var avgGain = gainSum / period
        var avgLoss = lossSum / period

        for (i in (period + 1) until closes.size) {
            val diff = closes[i] - closes[i - 1]
            val gain = if (diff > 0) diff else 0.0
            val loss = if (diff < 0) -diff else 0.0
            avgGain = (avgGain * (period - 1) + gain) / period
            avgLoss = (avgLoss * (period - 1) + loss) / period
        }

        if (avgLoss == 0.0) return 100.0
        val rs = avgGain / avgLoss
        return 100.0 - (100.0 / (1.0 + rs))
    }

    fun calculateMacd(
        closes: List<Double>,
        fast: Int = 12,
        slow: Int = 26,
        signalPeriod: Int = 9
    ): Triple<Double, Double, Double> {
        if (closes.size < slow) return Triple(0.0, 0.0, 0.0)
        val emaFast = calculateEmaSeries(closes, fast)
        val emaSlow = calculateEmaSeries(closes, slow)
        val macdSeries = emaFast.indices.map { emaFast[it] - emaSlow[it] }
        val signalSeries = calculateEmaSeries(macdSeries, signalPeriod)
        val macd = macdSeries.last()
        val signal = signalSeries.last()
        return Triple(macd, signal, macd - signal)
    }

    fun calculateBollingerBands(
        closes: List<Double>,
        period: Int = 20,
        stdDevMult: Double = 2.0
    ): Triple<Double, Double, Double> {
        if (closes.size < period) {
            val last = closes.lastOrNull() ?: 0.0
            return Triple(last, last, last)
        }
        val window = closes.takeLast(period)
        val mean = window.average()
        val variance = window.map { (it - mean) * (it - mean) }.average()
        val std = sqrt(variance)
        return Triple(mean + stdDevMult * std, mean, mean - stdDevMult * std)
    }

    fun computeSnapshot(candles: List<Candle>): IndicatorSnapshot {
        if (candles.isEmpty()) return IndicatorSnapshot()
        val closes = candles.map { it.close }
        val medians = candles.map { (it.high + it.low) / 2.0 }

        val rsi14 = calculateRsi(closes, 14)
        val ema9 = calculateEmaSeries(closes, 9).lastOrNull() ?: closes.last()
        val ema21 = calculateEmaSeries(closes, 21).lastOrNull() ?: closes.last()
        val ema50 = calculateEmaSeries(closes, 50).lastOrNull() ?: closes.last()
        val (macdLine, macdSignal, macdHist) = calculateMacd(closes)
        val (bbUpper, bbMid, bbLower) = calculateBollingerBands(closes)

        val jaw = calculateSmma(medians, 13)
        val teeth = calculateSmma(medians, 8)
        val lips = calculateSmma(medians, 5)

        return IndicatorSnapshot(
            rsi14 = rsi14,
            ema9 = ema9,
            ema21 = ema21,
            ema50 = ema50,
            macdLine = macdLine,
            macdSignal = macdSignal,
            macdHistogram = macdHist,
            bbUpper = bbUpper,
            bbMiddle = bbMid,
            bbLower = bbLower,
            alligatorJaw = jaw,
            alligatorTeeth = teeth,
            alligatorLips = lips
        )
    }
}
