package com.deepakalfa.trader.data

import com.deepakalfa.trader.engine.StrategyEngine
import com.deepakalfa.trader.engine.TechnicalIndicators
import com.deepakalfa.trader.model.Candle
import com.deepakalfa.trader.model.FeedSource
import com.deepakalfa.trader.model.MarketUiState
import com.deepakalfa.trader.model.Timeframe
import kotlinx.coroutines.*
import okhttp3.*
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

class LiveMarketFeed(
    private val scope: CoroutineScope
) {
    private val client = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS)
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val pythonBridge = PythonBridgeClient()

    private var webSocket: WebSocket? = null
    private var simJob: Job? = null
    private var bridgeJob: Job? = null

    private var currentSymbol = "BTCUSDT"
    private var currentTimeframe = Timeframe.M1
    private var useOfflineSim = false
    private var pythonBridgeUrl: String? = null

    private val candles = mutableListOf<Candle>()

    fun configurePythonBridge(url: String?) {
        pythonBridgeUrl = url?.trim()?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
        emitState(connected = SignalBus.state.value.isConnected, message = SignalBus.state.value.connectionMessage)
    }

    fun start(symbol: String, timeframe: Timeframe, offlineSimulation: Boolean = false) {
        stop()
        currentSymbol = symbol.uppercase()
        currentTimeframe = timeframe
        useOfflineSim = offlineSimulation
        candles.clear()

        SignalBus.update(
            MarketUiState(
                symbol = currentSymbol,
                timeframe = currentTimeframe,
                feedSource = if (offlineSimulation) FeedSource.SIMULATED_FALLBACK else FeedSource.BINANCE_LIVE,
                isConnected = false,
                connectionMessage = if (offlineSimulation) "Starting local market simulator..." else "Loading $currentSymbol ${timeframe.apiInterval} candles..."
            )
        )

        if (offlineSimulation) {
            startOfflineSimulation()
        } else {
            scope.launch(Dispatchers.IO) {
                val loaded = fetchInitialKlines(currentSymbol, currentTimeframe.apiInterval)
                if (loaded) {
                    emitState(connected = true, message = "Live: Binance ${currentSymbol} (${currentTimeframe.apiInterval})")
                    connectWebSocket(currentSymbol, currentTimeframe.apiInterval)
                } else {
                    emitState(
                        connected = false,
                        message = "Binance unreachable · Switching to Offline Sim Feed"
                    )
                    useOfflineSim = true
                    startOfflineSimulation()
                }
            }
        }
    }

    fun stop() {
        webSocket?.close(1000, "Switching stream")
        webSocket = null
        simJob?.cancel()
        simJob = null
        bridgeJob?.cancel()
        bridgeJob = null
    }

    private fun fetchInitialKlines(symbol: String, interval: String): Boolean {
        return try {
            val url = "https://api.binance.com/api/v3/klines?symbol=$symbol&interval=$interval&limit=80"
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return false
                val body = resp.body?.string() ?: return false
                val arr = JSONArray(body)
                synchronized(candles) {
                    candles.clear()
                    for (i in 0 until arr.length()) {
                        val item = arr.getJSONArray(i)
                        candles.add(
                            Candle(
                                openTimeMs = item.getLong(0),
                                open = item.getString(1).toDouble(),
                                high = item.getString(2).toDouble(),
                                low = item.getString(3).toDouble(),
                                close = item.getString(4).toDouble(),
                                volume = item.getString(5).toDouble(),
                                isClosed = true
                            )
                        )
                    }
                }
                candles.isNotEmpty()
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun connectWebSocket(symbol: String, interval: String) {
        val stream = "${symbol.lowercase()}@kline_$interval"
        val req = Request.Builder()
            .url("wss://stream.binance.com:9443/ws/$stream")
            .build()

        webSocket = client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(ws: WebSocket, response: Response) {
                emitState(connected = true, message = "Live WS Connected · $symbol ($interval)")
            }

            override fun onMessage(ws: WebSocket, text: String) {
                try {
                    val json = JSONObject(text)
                    val k = json.optJSONObject("k") ?: return
                    val candle = Candle(
                        openTimeMs = k.getLong("t"),
                        open = k.getString("o").toDouble(),
                        high = k.getString("h").toDouble(),
                        low = k.getString("l").toDouble(),
                        close = k.getString("c").toDouble(),
                        volume = k.getString("v").toDouble(),
                        isClosed = k.getBoolean("x")
                    )
                    synchronized(candles) {
                        if (candles.isNotEmpty() && candles.last().openTimeMs == candle.openTimeMs) {
                            candles[candles.lastIndex] = candle
                        } else {
                            candles.add(candle)
                            if (candles.size > 120) candles.removeAt(0)
                        }
                    }
                    emitState(connected = true, message = "Live WS · $symbol ($interval)")
                } catch (_: Exception) {
                }
            }

            override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                emitState(connected = false, message = "WS disconnected: ${t.message ?: "retrying..."}")
                scope.launch(Dispatchers.IO) {
                    delay(4000)
                    if (!useOfflineSim && webSocket == ws) {
                        connectWebSocket(currentSymbol, currentTimeframe.apiInterval)
                    }
                }
            }
        })
    }

    private fun startOfflineSimulation() {
        simJob?.cancel()
        simJob = scope.launch(Dispatchers.Default) {
            var price = when (currentSymbol) {
                "ETHUSDT" -> 3250.0
                "SOLUSDT" -> 185.0
                else -> 89500.0
            }
            val now = System.currentTimeMillis()
            val stepMs = currentTimeframe.expirySeconds * 1000L

            synchronized(candles) {
                candles.clear()
                for (i in 60 downTo 1) {
                    val delta = (Random.nextDouble() - 0.495) * (price * 0.0022)
                    val open = price
                    val close = (open + delta).coerceAtLeast(1.0)
                    val high = max(open, close) + Random.nextDouble() * (price * 0.0008)
                    val low = min(open, close) - Random.nextDouble() * (price * 0.0008)
                    candles.add(
                        Candle(
                            openTimeMs = now - i * stepMs,
                            open = open,
                            high = high,
                            low = low,
                            close = close,
                            volume = Random.nextDouble(12.0, 95.0),
                            isClosed = true
                        )
                    )
                    price = close
                }
            }

            emitState(connected = true, message = "Offline Simulator Active · $currentSymbol (${currentTimeframe.apiInterval})")

            var tickCount = 0
            while (isActive) {
                delay(1500)
                tickCount++
                val drift = (Random.nextDouble() - 0.492) * (price * 0.0014)
                val newPrice = (price + drift).coerceAtLeast(1.0)
                synchronized(candles) {
                    val last = candles.last()
                    if (tickCount % 8 == 0) {
                        candles.add(
                            Candle(
                                openTimeMs = System.currentTimeMillis(),
                                open = last.close,
                                high = max(last.close, newPrice),
                                low = min(last.close, newPrice),
                                close = newPrice,
                                volume = Random.nextDouble(10.0, 60.0),
                                isClosed = false
                            )
                        )
                        if (candles.size > 120) candles.removeAt(0)
                    } else {
                        candles[candles.lastIndex] = last.copy(
                            high = max(last.high, newPrice),
                            low = min(last.low, newPrice),
                            close = newPrice
                        )
                    }
                }
                price = newPrice
                emitState(connected = true, message = "Offline Simulator · $currentSymbol (${currentTimeframe.apiInterval})")
            }
        }
    }

    private fun emitState(connected: Boolean, message: String) {
        val snapshotCandles = synchronized(candles) { candles.toList() }
        val livePrice = snapshotCandles.lastOrNull()?.close ?: 0.0
        val firstPrice = snapshotCandles.firstOrNull()?.open ?: livePrice
        val pctChange = if (firstPrice > 0.0) ((livePrice - firstPrice) / firstPrice) * 100.0 else 0.0

        val localSignal = StrategyEngine.analyze(snapshotCandles)
        val activeSource = when {
            !pythonBridgeUrl.isNullOrBlank() -> FeedSource.PYTHON_BRIDGE
            useOfflineSim -> FeedSource.SIMULATED_FALLBACK
            else -> FeedSource.BINANCE_LIVE
        }

        SignalBus.update(
            MarketUiState(
                symbol = currentSymbol,
                timeframe = currentTimeframe,
                feedSource = activeSource,
                isConnected = connected,
                connectionMessage = message,
                livePrice = livePrice,
                priceChangePct = pctChange,
                candles = snapshotCandles,
                signal = localSignal
            )
        )

        val bridgeUrl = pythonBridgeUrl
        if (!bridgeUrl.isNullOrBlank() && snapshotCandles.size >= 25 && (bridgeJob == null || bridgeJob?.isActive == false)) {
            bridgeJob = scope.launch(Dispatchers.IO) {
                val snap = TechnicalIndicators.computeSnapshot(snapshotCandles)
                val remote = pythonBridge.evaluateOnPythonBridge(
                    baseUrl = bridgeUrl,
                    symbol = currentSymbol,
                    timeframe = currentTimeframe.apiInterval,
                    candles = snapshotCandles,
                    fallbackIndicators = snap
                )
                remote.onSuccess { pySignal ->
                    val curr = SignalBus.state.value
                    SignalBus.update(curr.copy(signal = pySignal, feedSource = FeedSource.PYTHON_BRIDGE))
                }
                delay(3000)
            }
        }
    }
}
