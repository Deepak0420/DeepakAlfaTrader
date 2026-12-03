package com.deepakalfa.trader.data

import com.deepakalfa.trader.model.Candle
import com.deepakalfa.trader.model.IndicatorSnapshot
import com.deepakalfa.trader.model.SignalAction
import com.deepakalfa.trader.model.SignalResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class PythonBridgeClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .build()

    suspend fun evaluateOnPythonBridge(
        baseUrl: String,
        symbol: String,
        timeframe: String,
        candles: List<Candle>,
        fallbackIndicators: IndicatorSnapshot
    ): Result<SignalResult> = withContext(Dispatchers.IO) {
        try {
            val cleanUrl = baseUrl.trim().trimEnd('/')
            val payload = JSONObject().apply {
                put("symbol", symbol)
                put("timeframe", timeframe)
                val arr = JSONArray()
                candles.takeLast(80).forEach { c ->
                    arr.put(JSONObject().apply {
                        put("openTimeMs", c.openTimeMs)
                        put("open", c.open)
                        put("high", c.high)
                        put("low", c.low)
                        put("close", c.close)
                        put("volume", c.volume)
                    })
                }
                put("candles", arr)
            }

            val body = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
            val req = Request.Builder()
                .url("$cleanUrl/analyze")
                .post(body)
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("HTTP ${resp.code}"))
                }
                val text = resp.body?.string().orEmpty()
                val json = JSONObject(text)
                val action = when (json.optString("action", "WAIT").uppercase()) {
                    "BUY" -> SignalAction.BUY
                    "SELL" -> SignalAction.SELL
                    else -> SignalAction.WAIT
                }
                val reasonsArr = json.optJSONArray("reasons")
                val reasons = mutableListOf<String>()
                if (reasonsArr != null) {
                    for (i in 0 until reasonsArr.length()) {
                        reasons.add(reasonsArr.optString(i))
                    }
                }
                Result.success(
                    SignalResult(
                        action = action,
                        confidence = json.optInt("confidence", 0),
                        summary = json.optString("summary", "Python Strategy Signal"),
                        reasons = reasons,
                        indicators = fallbackIndicators,
                        sourceEngine = "Python Bridge ($cleanUrl)",
                        timestampMs = System.currentTimeMillis()
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
