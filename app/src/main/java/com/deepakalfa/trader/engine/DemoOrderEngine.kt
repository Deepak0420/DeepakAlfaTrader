package com.deepakalfa.trader.engine

import android.content.Context
import com.deepakalfa.trader.model.DemoTrade
import com.deepakalfa.trader.model.RiskGuardrails
import com.deepakalfa.trader.model.SignalAction
import com.deepakalfa.trader.model.Timeframe
import com.deepakalfa.trader.model.TradeStatus

class DemoOrderEngine(context: Context) {

    private val prefs = context.getSharedPreferences("deepak_alfa_demo_v1", Context.MODE_PRIVATE)
    val guardrails = RiskGuardrails(
        maxTradesPer24h = 10,
        maxDailyRiskInr = 1000.0,
        minConfidenceWarning = 70
    )

    var balanceInr: Double = prefs.getFloat("balance", 10000f).toDouble()
        private set

    private var nextTradeId: Int = prefs.getInt("next_id", 1)
    private val _trades = mutableListOf<DemoTrade>()
    val trades: List<DemoTrade> get() = _trades.toList()

    val openTrades: List<DemoTrade>
        get() = _trades.filter { it.status == TradeStatus.OPEN }

    val closedTrades: List<DemoTrade>
        get() = _trades.filter { it.status != TradeStatus.OPEN }

    fun tradesInLast24Hours(nowMs: Long = System.currentTimeMillis()): Int {
        val cutoff = nowMs - 24L * 60L * 60L * 1000L
        return _trades.count { it.openedAtMs >= cutoff }
    }

    fun capitalUsedInLast24Hours(nowMs: Long = System.currentTimeMillis()): Double {
        val cutoff = nowMs - 24L * 60L * 60L * 1000L
        return _trades.filter { it.openedAtMs >= cutoff }.sumOf { it.stakeInr }
    }

    fun winRatePercent(): Double {
        val closed = closedTrades
        if (closed.isEmpty()) return 0.0
        val wins = closed.count { it.status == TradeStatus.WON }
        return (wins * 100.0) / closed.size
    }

    fun placeDemoOrder(
        symbol: String,
        side: SignalAction,
        stakeInr: Double,
        currentPrice: Double,
        timeframe: Timeframe
    ): Result<DemoTrade> {
        if (side == SignalAction.WAIT) {
            return Result.failure(IllegalArgumentException("Select BUY or SELL to open a demo trade."))
        }
        if (currentPrice <= 0.0) {
            return Result.failure(IllegalStateException("Waiting for live price before entering trade."))
        }
        if (stakeInr <= 0.0 || stakeInr > balanceInr) {
            return Result.failure(IllegalArgumentException("Insufficient demo wallet balance."))
        }

        val now = System.currentTimeMillis()
        val recentCount = tradesInLast24Hours(now)
        if (recentCount >= guardrails.maxTradesPer24h) {
            return Result.failure(
                IllegalStateException("Risk Guardrail: Max ${guardrails.maxTradesPer24h} trades / 24h reached.")
            )
        }

        val usedCapital = capitalUsedInLast24Hours(now)
        if (usedCapital + stakeInr > guardrails.maxDailyRiskInr) {
            val remaining = (guardrails.maxDailyRiskInr - usedCapital).coerceAtLeast(0.0)
            return Result.failure(
                IllegalStateException("Risk Guardrail: Daily ₹${guardrails.maxDailyRiskInr.toInt()} limit (₹${"%.0f".format(remaining)} left).")
            )
        }

        balanceInr -= stakeInr
        val trade = DemoTrade(
            id = nextTradeId++,
            symbol = symbol,
            side = side,
            stakeInr = stakeInr,
            payoutRate = 0.82,
            entryPrice = currentPrice,
            timeframe = timeframe,
            openedAtMs = now,
            expiresAtMs = now + (timeframe.expirySeconds * 1000L),
            status = TradeStatus.OPEN
        )
        _trades.add(0, trade)
        persistState()
        return Result.success(trade)
    }

    /**
     * Checks all OPEN demo trades against the live market price and settles expired trades.
     * Returns newly settled trades.
     */
    fun settleExpiredTrades(symbol: String, livePrice: Double, nowMs: Long = System.currentTimeMillis()): List<DemoTrade> {
        if (livePrice <= 0.0) return emptyList()
        val settled = mutableListOf<DemoTrade>()

        for (i in _trades.indices) {
            val t = _trades[i]
            if (t.status == TradeStatus.OPEN && t.symbol == symbol && nowMs >= t.expiresAtMs) {
                val (newStatus, pnl, credit) = when {
                    livePrice == t.entryPrice -> Triple(TradeStatus.DRAW, 0.0, t.stakeInr)
                    t.side == SignalAction.BUY && livePrice > t.entryPrice -> {
                        val profit = t.stakeInr * t.payoutRate
                        Triple(TradeStatus.WON, profit, t.stakeInr + profit)
                    }
                    t.side == SignalAction.SELL && livePrice < t.entryPrice -> {
                        val profit = t.stakeInr * t.payoutRate
                        Triple(TradeStatus.WON, profit, t.stakeInr + profit)
                    }
                    else -> Triple(TradeStatus.LOST, -t.stakeInr, 0.0)
                }

                balanceInr += credit
                val updated = t.copy(
                    exitPrice = livePrice,
                    status = newStatus,
                    pnlInr = pnl
                )
                _trades[i] = updated
                settled.add(updated)
            }
        }

        if (settled.isNotEmpty()) {
            persistState()
        }
        return settled
    }

    fun resetDemoAccount() {
        balanceInr = 10000.0
        _trades.clear()
        nextTradeId = 1
        persistState()
    }

    private fun persistState() {
        prefs.edit()
            .putFloat("balance", balanceInr.toFloat())
            .putInt("next_id", nextTradeId)
            .apply()
    }
}
