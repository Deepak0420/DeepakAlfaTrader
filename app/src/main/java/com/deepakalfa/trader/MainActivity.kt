package com.deepakalfa.trader

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.deepakalfa.trader.broker.LocalDemoBrokerAdapter
import com.deepakalfa.trader.data.LiveMarketFeed
import com.deepakalfa.trader.data.SignalBus
import com.deepakalfa.trader.engine.DemoOrderEngine
import com.deepakalfa.trader.model.MarketUiState
import com.deepakalfa.trader.model.SignalAction
import com.deepakalfa.trader.model.Timeframe
import com.deepakalfa.trader.model.TradeStatus
import com.deepakalfa.trader.ui.MiniCandleChartView
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private val bgColor = Color.rgb(7, 17, 31)
    private val panelColor = Color.rgb(15, 30, 48)
    private val borderColor = Color.rgb(29, 53, 82)
    private val cyan = Color.rgb(0, 217, 197)
    private val green = Color.rgb(22, 199, 132)
    private val red = Color.rgb(234, 57, 67)
    private val amber = Color.rgb(245, 183, 0)
    private val muted = Color.rgb(159, 179, 200)

    private lateinit var liveFeed: LiveMarketFeed
    private lateinit var orderEngine: DemoOrderEngine
    private val brokerAdapter = LocalDemoBrokerAdapter()

    private var selectedSymbol = "BTCUSDT"
    private var selectedTimeframe = Timeframe.M1
    private var selectedStakeInr = 100.0
    private var offlineSimMode = false

    // Dynamic UI references
    private lateinit var feedStatusTv: TextView
    private lateinit var livePriceTv: TextView
    private lateinit var balanceTv: TextView
    private lateinit var guardrailTv: TextView
    private lateinit var signalBadgeTv: TextView
    private lateinit var signalSummaryTv: TextView
    private lateinit var indicatorMetricsTv: TextView
    private lateinit var reasonsTv: TextView
    private lateinit var openTradesTv: TextView
    private lateinit var historyTv: TextView
    private lateinit var chartView: MiniCandleChartView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        orderEngine = DemoOrderEngine(this)
        liveFeed = LiveMarketFeed(lifecycleScope)

        buildDashboardUi()
        observeMarketStream()
        startExpirySettlementLoop()

        liveFeed.start(selectedSymbol, selectedTimeframe, offlineSimMode)
    }

    override fun onDestroy() {
        liveFeed.stop()
        super.onDestroy()
    }

    private fun buildDashboardUi() {
        val scroll = ScrollView(this).apply { setBackgroundColor(bgColor) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 36, 28, 42)
        }
        scroll.addView(root)

        // Header
        root.addView(label("DeepakAlfaTrader™", 24f, cyan, true))
        root.addView(label("LIVE AI SIGNAL ENGINE  •  DEMO EXECUTION MODE", 11f, muted, true))
        root.addView(spacer(16))

        // 1. Live Connection & Broker Gate Card
        val connCard = card()
        connCard.addView(label("MARKET FEED & BROKER STATUS", 12f, cyan, true))
        feedStatusTv = label("Connecting to Binance Live WebSocket...", 14f, Color.WHITE, true)
        connCard.addView(feedStatusTv)
        connCard.addView(label(brokerAdapter.connectionStatusLabel(), 11f, muted, false))

        val modeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 10, 0, 0)
        }
        val liveBtn = actionButton("LIVE BINANCE", cyan, bgColor) {
            offlineSimMode = false
            liveFeed.start(selectedSymbol, selectedTimeframe, false)
        }
        val simBtn = actionButton("OFFLINE SIM", borderColor, Color.WHITE) {
            offlineSimMode = true
            liveFeed.start(selectedSymbol, selectedTimeframe, true)
        }
        modeRow.addView(liveBtn, rowWeightParams(8))
        modeRow.addView(simBtn, rowWeightParams(0))
        connCard.addView(modeRow)
        root.addView(connCard)
        root.addView(spacer(12))

        // 2. Symbol & Timeframe Selector Card
        val selectorCard = card()
        selectorCard.addView(label("ASSET & TIMEFRAME", 12f, cyan, true))
        val symRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("BTCUSDT", "ETHUSDT", "SOLUSDT").forEachIndexed { idx, sym ->
            val btn = actionButton(sym.replace("USDT", ""), borderColor, Color.WHITE) {
                selectedSymbol = sym
                liveFeed.start(selectedSymbol, selectedTimeframe, offlineSimMode)
                Toast.makeText(this, "Switched to $sym", Toast.LENGTH_SHORT).show()
            }
            symRow.addView(btn, rowWeightParams(if (idx < 2) 8 else 0))
        }
        selectorCard.addView(symRow)
        selectorCard.addView(spacer(8))

        val tfRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(Timeframe.M1, Timeframe.M5).forEachIndexed { idx, tf ->
            val btn = actionButton(tf.label, borderColor, cyan) {
                selectedTimeframe = tf
                liveFeed.start(selectedSymbol, selectedTimeframe, offlineSimMode)
                Toast.makeText(this, "${tf.label} timeframe active", Toast.LENGTH_SHORT).show()
            }
            tfRow.addView(btn, rowWeightParams(if (idx == 0) 8 else 0))
        }
        selectorCard.addView(tfRow)
        root.addView(selectorCard)
        root.addView(spacer(12))

        // 3. Live Price & Candlestick Chart Card
        val chartCard = card()
        chartCard.addView(label("LIVE CANDLESTICK CHART (EMA 9 / 21)", 12f, cyan, true))
        livePriceTv = label("$0.00", 24f, Color.WHITE, true)
        chartCard.addView(livePriceTv)
        chartView = MiniCandleChartView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                340
            )
        }
        chartCard.addView(chartView)
        root.addView(chartCard)
        root.addView(spacer(12))

        // 4. AI Confluence Signal Card
        val signalCard = card()
        signalCard.addView(label("AI STRATEGY CONFLUENCE (RSI • EMA • MACD • BB • ALLIGATOR)", 11f, cyan, true))
        signalBadgeTv = label("WAIT · 0% CONFIDENCE", 20f, amber, true)
        signalSummaryTv = label("Waiting for live candle confirmation...", 13f, Color.WHITE, false)
        indicatorMetricsTv = label("RSI: -- | EMA9: -- | EMA21: -- | MACD: --", 11f, cyan, false)
        reasonsTv = label("• Analyzing multi-indicator confluence", 12f, muted, false)
        signalCard.addView(signalBadgeTv)
        signalCard.addView(signalSummaryTv)
        signalCard.addView(indicatorMetricsTv)
        signalCard.addView(reasonsTv)
        root.addView(signalCard)
        root.addView(spacer(12))

        // 5. Demo Wallet + Risk Guardrails + Paper Execution Card
        val tradeCard = card()
        tradeCard.addView(label("DEMO WALLET & LIVE-SETTLED PAPER EXECUTION", 12f, cyan, true))
        balanceTv = label("₹ 10,000.00", 26f, Color.WHITE, true)
        guardrailTv = label("Daily Guardrail: 0/10 trades · ₹0/₹1000 used · Win Rate: 0%", 11f, amber, false)
        tradeCard.addView(balanceTv)
        tradeCard.addView(guardrailTv)
        tradeCard.addView(spacer(8))

        val stakeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(100.0, 200.0, 500.0).forEachIndexed { idx, amt ->
            val btn = actionButton("₹${amt.toInt()}", borderColor, Color.WHITE) {
                selectedStakeInr = amt
                Toast.makeText(this, "Trade stake set to ₹${amt.toInt()}", Toast.LENGTH_SHORT).show()
            }
            stakeRow.addView(btn, rowWeightParams(if (idx < 2) 8 else 0))
        }
        tradeCard.addView(stakeRow)
        tradeCard.addView(spacer(10))

        val execRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val buyBtn = actionButton("DEMO BUY (UP)", green, bgColor) { executeDemoTrade(SignalAction.BUY) }
        val sellBtn = actionButton("DEMO SELL (DOWN)", red, Color.WHITE) { executeDemoTrade(SignalAction.SELL) }
        execRow.addView(buyBtn, rowWeightParams(10))
        execRow.addView(sellBtn, rowWeightParams(0))
        tradeCard.addView(execRow)
        tradeCard.addView(spacer(8))

        openTradesTv = label("Open Demo Trades: None", 12f, cyan, false)
        historyTv = label("Recent Settled Trades: None yet", 11f, muted, false)
        tradeCard.addView(openTradesTv)
        tradeCard.addView(historyTv)

        val resetBtn = actionButton("RESET DEMO WALLET (₹10,000)", borderColor, muted) {
            orderEngine.resetDemoAccount()
            refreshTradePanels()
            Toast.makeText(this, "Demo wallet reset to ₹10,000", Toast.LENGTH_SHORT).show()
        }
        tradeCard.addView(spacer(6))
        tradeCard.addView(resetBtn)
        root.addView(tradeCard)
        root.addView(spacer(12))

        // 6. Python Strategy Bridge (Optional External Python Integration)
        val pyCard = card()
        pyCard.addView(label("OPTIONAL PYTHON STRATEGY BRIDGE", 12f, cyan, true))
        pyCard.addView(label("Native Kotlin strategies are already active. Optionally connect python_strategies/bridge_server.py:", 11f, muted, false))
        val urlInput = EditText(this).apply {
            hint = "http://192.168.1.10:8765"
            setHintTextColor(muted)
            setTextColor(Color.WHITE)
            textSize = 13f
            setPadding(18, 14, 18, 14)
            background = GradientDrawable().apply {
                setColor(bgColor)
                cornerRadius = 14f
                setStroke(2, borderColor)
            }
        }
        pyCard.addView(urlInput)
        pyCard.addView(spacer(8))
        val bridgeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val connectPyBtn = actionButton("CONNECT PYTHON", cyan, bgColor) {
            val url = urlInput.text.toString().trim()
            if (url.startsWith("http://") || url.startsWith("https://")) {
                liveFeed.configurePythonBridge(url)
                Toast.makeText(this, "Python Bridge configured: $url", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Enter valid http://IP:8765 URL", Toast.LENGTH_SHORT).show()
            }
        }
        val nativeBtn = actionButton("USE NATIVE KOTLIN", borderColor, Color.WHITE) {
            liveFeed.configurePythonBridge(null)
            Toast.makeText(this, "Switched to Native Kotlin Strategy Engine", Toast.LENGTH_SHORT).show()
        }
        bridgeRow.addView(connectPyBtn, rowWeightParams(8))
        bridgeRow.addView(nativeBtn, rowWeightParams(0))
        pyCard.addView(bridgeRow)
        root.addView(pyCard)
        root.addView(spacer(12))

        // 7. Floating AI HUD & Official Binomo Web Launcher
        val hudBtn = actionButton("LAUNCH FLOATING AI HUD OVERLAY", cyan, bgColor) {
            launchFloatingHud()
        }
        root.addView(hudBtn)
        root.addView(spacer(8))

        val webBtn = actionButton("OPEN OFFICIAL BINOMO WEB (DEMO)", borderColor, Color.WHITE) {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://binomo.com"))
            startActivity(intent)
        }
        root.addView(webBtn)
        root.addView(spacer(10))
        root.addView(
            label(
                "Safety Notice: Paper demo simulation only. No credentials stored and no unofficial broker API calls are made.",
                11f,
                amber,
                false
            )
        )

        setContentView(scroll)
        refreshTradePanels()
    }

    private fun observeMarketStream() {
        lifecycleScope.launch {
            SignalBus.state.collectLatest { state ->
                renderMarketState(state)
            }
        }
    }

    private fun startExpirySettlementLoop() {
        lifecycleScope.launch {
            while (isActive) {
                delay(1000)
                val current = SignalBus.state.value
                val settled = orderEngine.settleExpiredTrades(current.symbol, current.livePrice)
                settled.forEach { t ->
                    val msg = when (t.status) {
                        TradeStatus.WON -> "Trade #${t.id} WON (+₹${"%.0f".format(t.pnlInr)})"
                        TradeStatus.LOST -> "Trade #${t.id} LOST (-₹${"%.0f".format(t.stakeInr)})"
                        else -> "Trade #${t.id} DRAW (₹0)"
                    }
                    Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                }
                refreshTradePanels()
            }
        }
    }

    private fun renderMarketState(state: MarketUiState) {
        val dot = if (state.isConnected) "●" else "○"
        feedStatusTv.text = "$dot ${state.connectionMessage} [${state.feedSource.label}]"
        feedStatusTv.setTextColor(if (state.isConnected) green else amber)

        val sign = if (state.priceChangePct >= 0) "+" else ""
        livePriceTv.text = "${state.symbol}: $${"%.2f".format(state.livePrice)}  ($sign${"%.2f".format(state.priceChangePct)}%)"
        livePriceTv.setTextColor(if (state.priceChangePct >= 0) green else red)

        chartView.setCandles(state.candles)

        val sig = state.signal
        val sigColor = when (sig.action) {
            SignalAction.BUY -> green
            SignalAction.SELL -> red
            SignalAction.WAIT -> amber
        }
        signalBadgeTv.text = "${sig.action.name}  •  ${sig.confidence}% CONFIDENCE"
        signalBadgeTv.setTextColor(sigColor)
        signalSummaryTv.text = "${sig.summary} (${sig.sourceEngine})"

        val ind = sig.indicators
        indicatorMetricsTv.text =
            "RSI(14): ${"%.1f".format(ind.rsi14)} | EMA9: ${"%.1f".format(ind.ema9)} | EMA21: ${"%.1f".format(ind.ema21)} | MACD: ${"%.2f".format(ind.macdHistogram)}"
        reasonsTv.text = sig.reasons.joinToString("\\n") { "• $it" }
    }

    private fun executeDemoTrade(side: SignalAction) {
        val state = SignalBus.state.value
        val result = orderEngine.placeDemoOrder(
            symbol = state.symbol,
            side = side,
            stakeInr = selectedStakeInr,
            currentPrice = state.livePrice,
            timeframe = state.timeframe
        )
        result.onSuccess { trade ->
            val warn = if (state.signal.action != side || state.signal.confidence < orderEngine.guardrails.minConfidenceWarning) {
                " (Heads-up: low AI alignment)"
            } else ""
            Toast.makeText(
                this,
                "${trade.side.name} #${trade.id} opened @ $${"%.2f".format(trade.entryPrice)} (${trade.timeframe.apiInterval})$warn",
                Toast.LENGTH_SHORT
            ).show()
            refreshTradePanels()
        }.onFailure { err ->
            Toast.makeText(this, err.message ?: "Unable to place demo trade", Toast.LENGTH_LONG).show()
        }
    }

    private fun refreshTradePanels() {
        balanceTv.text = "₹ ${"%.2f".format(orderEngine.balanceInr)}"
        val usedTrades = orderEngine.tradesInLast24Hours()
        val usedCap = orderEngine.capitalUsedInLast24Hours()
        val wr = orderEngine.winRatePercent()
        guardrailTv.text =
            "24h Guardrail: $usedTrades/${orderEngine.guardrails.maxTradesPer24h} trades · ₹${usedCap.toInt()}/₹${orderEngine.guardrails.maxDailyRiskInr.toInt()} · Win Rate: ${"%.0f".format(wr)}%"

        val now = System.currentTimeMillis()
        val opens = orderEngine.openTrades
        openTradesTv.text = if (opens.isEmpty()) {
            "Open Demo Trades: None (Stake: ₹${selectedStakeInr.toInt()})"
        } else {
            "Open Demo Trades:\\n" + opens.joinToString("\\n") { t ->
                val remSec = ((t.expiresAtMs - now) / 1000L).coerceAtLeast(0L)
                "• #${t.id} ${t.symbol} ${t.side.name} ₹${t.stakeInr.toInt()} @ $${"%.2f".format(t.entryPrice)} (${remSec}s left)"
            }
        }

        val recent = orderEngine.closedTrades.take(5)
        historyTv.text = if (recent.isEmpty()) {
            "Recent Settled Trades: None yet"
        } else {
            "Recent Settled Trades:\\n" + recent.joinToString("\\n") { t ->
                val pnlSign = if (t.pnlInr >= 0) "+" else ""
                "• #${t.id} ${t.symbol} ${t.side.name} -> ${t.status.name} ($pnlSign₹${"%.0f".format(t.pnlInr)})"
            }
        }
    }

    private fun launchFloatingHud() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Please grant 'Display over other apps' permission", Toast.LENGTH_LONG).show()
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
            return
        }
        val svcIntent = Intent(this, FloatingAssistantService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(svcIntent)
        } else {
            startService(svcIntent)
        }
        Toast.makeText(this, "Floating AI HUD started", Toast.LENGTH_SHORT).show()
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(24, 22, 24, 22)
        background = GradientDrawable().apply {
            setColor(panelColor)
            cornerRadius = 22f
            setStroke(2, borderColor)
        }
    }

    private fun label(textValue: String, sizeSp: Float, color: Int, bold: Boolean): TextView =
        TextView(this).apply {
            text = textValue
            textSize = sizeSp
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setPadding(0, 4, 0, 4)
        }

    private fun actionButton(
        caption: String,
        bg: Int,
        fg: Int,
        onClick: () -> Unit
    ): Button = Button(this).apply {
        text = caption
        textSize = 12f
        isAllCaps = true
        setTextColor(fg)
        setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.CENTER
        setPadding(16, 18, 16, 18)
        background = GradientDrawable().apply {
            setColor(bg)
            cornerRadius = 16f
        }
        setOnClickListener { onClick() }
    }

    private fun rowWeightParams(endMargin: Int): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = endMargin
        }

    private fun spacer(heightPx: Int): View = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(1, heightPx)
    }
}
