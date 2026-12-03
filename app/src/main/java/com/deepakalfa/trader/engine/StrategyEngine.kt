package com.deepakalfa.trader.engine

import com.deepakalfa.trader.model.Candle
import com.deepakalfa.trader.model.SignalAction
import com.deepakalfa.trader.model.SignalResult
import kotlin.math.abs
import kotlin.math.min

object StrategyEngine {

    fun analyze(candles: List<Candle>): SignalResult {
        if (candles.size < 25) {
            return SignalResult(
                action = SignalAction.WAIT,
                confidence = 0,
                summary = "Collecting candles (${candles.size}/25)...",
                reasons = listOf("Minimum 25 candles needed for reliable multi-indicator confirmation")
            )
        }

        val snap = TechnicalIndicators.computeSnapshot(candles)
        val lastPrice = candles.last().close
        val prevPrice = candles[candles.size - 2].close

        var bullScore = 0
        var bearScore = 0
        val bullReasons = mutableListOf<String>()
        val bearReasons = mutableListOf<String>()

        // 1. RSI (Weight: 25)
        when {
            snap.rsi14 <= 32.0 -> {
                bullScore += 25
                bullReasons.add("RSI(14) oversold at ${"%.1f".format(snap.rsi14)}")
            }
            snap.rsi14 >= 68.0 -> {
                bearScore += 25
                bearReasons.add("RSI(14) overbought at ${"%.1f".format(snap.rsi14)}")
            }
            snap.rsi14 in 52.0..65.0 -> {
                bullScore += 10
                bullReasons.add("RSI bullish momentum (${"%.1f".format(snap.rsi14)})")
            }
            snap.rsi14 in 35.0..48.0 -> {
                bearScore += 10
                bearReasons.add("RSI bearish momentum (${"%.1f".format(snap.rsi14)})")
            }
        }

        // 2. EMA 9 / 21 / 50 Alignment (Weight: 25)
        if (snap.ema9 > snap.ema21) {
            bullScore += 15
            bullReasons.add("EMA 9 above EMA 21 (uptrend)")
            if (lastPrice > snap.ema50) {
                bullScore += 10
                bullReasons.add("Price trading above EMA 50")
            }
        } else if (snap.ema9 < snap.ema21) {
            bearScore += 15
            bearReasons.add("EMA 9 below EMA 21 (downtrend)")
            if (lastPrice < snap.ema50) {
                bearScore += 10
                bearReasons.add("Price trading below EMA 50")
            }
        }

        // 3. MACD Histogram & Crossover (Weight: 20)
        if (snap.macdLine > snap.macdSignal && snap.macdHistogram > 0.0) {
            bullScore += 20
            bullReasons.add("MACD bullish histogram (+)")
        } else if (snap.macdLine < snap.macdSignal && snap.macdHistogram < 0.0) {
            bearScore += 20
            bearReasons.add("MACD bearish histogram (-)")
        }

        // 4. Bollinger Bands Mean Reversion / Breakout (Weight: 15)
        val bandRange = (snap.bbUpper - snap.bbLower).coerceAtLeast(1e-9)
        val bbPosition = (lastPrice - snap.bbLower) / bandRange
        if (bbPosition <= 0.15 && lastPrice >= prevPrice) {
            bullScore += 15
            bullReasons.add("Lower Bollinger Band bounce zone")
        } else if (bbPosition >= 0.85 && lastPrice <= prevPrice) {
            bearScore += 15
            bearReasons.add("Upper Bollinger Band rejection zone")
        }

        // 5. Williams Alligator Trend Alignment (Weight: 15)
        if (snap.alligatorLips > snap.alligatorTeeth && snap.alligatorTeeth > snap.alligatorJaw) {
            bullScore += 15
            bullReasons.add("Alligator mouth open UP")
        } else if (snap.alligatorLips < snap.alligatorTeeth && snap.alligatorTeeth < snap.alligatorJaw) {
            bearScore += 15
            bearReasons.add("Alligator mouth open DOWN")
        }

        val netDiff = abs(bullScore - bearScore)
        val dominantScore = maxOf(bullScore, bearScore)
        val confidence = min(98, ((dominantScore * 0.65) + (netDiff * 0.55)).toInt())

        val (action, summary, reasons) = when {
            bullScore > bearScore && confidence >= 65 -> Triple(
                SignalAction.BUY,
                "HIGH-PROBABILITY BUY SETUP",
                bullReasons
            )
            bearScore > bullScore && confidence >= 65 -> Triple(
                SignalAction.SELL,
                "HIGH-PROBABILITY SELL SETUP",
                bearReasons
            )
            else -> Triple(
                SignalAction.WAIT,
                "NO CLEAR CONFLUENCE · WAIT",
                listOf("Mixed signals (Bull $bullScore vs Bear $bearScore). Avoid low-probability entries.")
            )
        }

        return SignalResult(
            action = action,
            confidence = confidence,
            summary = summary,
            reasons = reasons,
            indicators = snap,
            sourceEngine = "Native Kotlin Confluence Engine",
            timestampMs = System.currentTimeMillis()
        )
    }
}
