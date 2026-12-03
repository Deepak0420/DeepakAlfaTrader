package com.deepakalfa.trader.model

data class Candle(
    val openTimeMs: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double,
    val isClosed: Boolean = true
)

enum class Timeframe(val apiInterval: String, val label: String, val expirySeconds: Int) {
    M1("1m", "1 MINUTE", 60),
    M5("5m", "5 MINUTES", 300)
}

enum class SignalAction {
    BUY, SELL, WAIT
}

enum class FeedSource(val label: String) {
    BINANCE_LIVE("Binance Live WS"),
    SIMULATED_FALLBACK("Offline Sim Feed"),
    PYTHON_BRIDGE("Python Strategy Bridge")
}

data class IndicatorSnapshot(
    val rsi14: Double = 50.0,
    val ema9: Double = 0.0,
    val ema21: Double = 0.0,
    val ema50: Double = 0.0,
    val macdLine: Double = 0.0,
    val macdSignal: Double = 0.0,
    val macdHistogram: Double = 0.0,
    val bbUpper: Double = 0.0,
    val bbMiddle: Double = 0.0,
    val bbLower: Double = 0.0,
    val alligatorJaw: Double = 0.0,
    val alligatorTeeth: Double = 0.0,
    val alligatorLips: Double = 0.0
)

data class SignalResult(
    val action: SignalAction = SignalAction.WAIT,
    val confidence: Int = 0,
    val summary: String = "Waiting for live candles...",
    val reasons: List<String> = emptyList(),
    val indicators: IndicatorSnapshot = IndicatorSnapshot(),
    val sourceEngine: String = "Native Kotlin AI Engine",
    val timestampMs: Long = System.currentTimeMillis()
)

enum class TradeStatus {
    OPEN, WON, LOST, DRAW
}

data class DemoTrade(
    val id: Int,
    val symbol: String,
    val side: SignalAction,
    val stakeInr: Double,
    val payoutRate: Double = 0.82,
    val entryPrice: Double,
    val exitPrice: Double? = null,
    val timeframe: Timeframe,
    val openedAtMs: Long,
    val expiresAtMs: Long,
    val status: TradeStatus = TradeStatus.OPEN,
    val pnlInr: Double = 0.0
)

data class RiskGuardrails(
    val maxTradesPer24h: Int = 10,
    val maxDailyRiskInr: Double = 1000.0,
    val minConfidenceWarning: Int = 70
)

data class MarketUiState(
    val symbol: String = "BTCUSDT",
    val timeframe: Timeframe = Timeframe.M1,
    val feedSource: FeedSource = FeedSource.BINANCE_LIVE,
    val isConnected: Boolean = false,
    val connectionMessage: String = "Connecting to live market feed...",
    val livePrice: Double = 0.0,
    val priceChangePct: Double = 0.0,
    val candles: List<Candle> = emptyList(),
    val signal: SignalResult = SignalResult()
)
