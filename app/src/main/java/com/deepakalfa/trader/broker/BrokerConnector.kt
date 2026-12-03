package com.deepakalfa.trader.broker

import com.deepakalfa.trader.model.SignalAction
import com.deepakalfa.trader.model.Timeframe

/**
 * Broker integration contract.
 * Per BINOMO_INTEGRATION_PLAN.md:
 * - No unofficial reverse-engineered login, cookie scraping, or private endpoints.
 * - Real broker execution is gated behind verified official API documentation.
 */
interface BrokerAdapter {
    val name: String
    val isOfficialApiVerified: Boolean
    fun connectionStatusLabel(): String
    fun canPlaceRemoteOrder(): Boolean
}

class LocalDemoBrokerAdapter : BrokerAdapter {
    override val name: String = "Local Demo Paper Simulator"
    override val isOfficialApiVerified: Boolean = false

    override fun connectionStatusLabel(): String =
        "Demo Paper Mode · Live Market Feed Settlement (Official Binomo API unverified)"

    override fun canPlaceRemoteOrder(): Boolean = false
}

/**
 * Placeholder for future official Binomo API if/when Binomo publishes
 * a documented, permitted third-party API for demo/live accounts.
 */
class OfficialBinomoApiGate(
    private val apiKey: String? = null
) : BrokerAdapter {
    override val name: String = "Binomo Official API Gate"
    override val isOfficialApiVerified: Boolean = false

    override fun connectionStatusLabel(): String {
        return if (apiKey.isNullOrBlank()) {
            "Binomo Official API not available · Use Floating HUD + Official Binomo App/Web"
        } else {
            "API key ignored until official Binomo endpoint specification is verified"
        }
    }

    override fun canPlaceRemoteOrder(): Boolean = false

    @Suppress("UNUSED_PARAMETER")
    fun requestDemoOrder(symbol: String, side: SignalAction, amount: Double, timeframe: Timeframe): Result<String> {
        return Result.failure(
            UnsupportedOperationException(
                "Official Binomo demo order API is not published. Trade settled in Local Demo Engine instead."
            )
        )
    }
}
