# Binomo Integration Gate & Safety Policy

## Current Status
- **Live Market Feed:** Implemented via official public Binance REST + WebSocket (`BTCUSDT`, `ETHUSDT`, `SOLUSDT` on `1m` / `5m` timeframes) with automatic offline simulator fallback.
- **Strategy Engine:** Implemented natively in Kotlin (`RSI 14`, `EMA 9/21/50`, `MACD 12/26/9`, `Bollinger Bands 20/2`, `Alligator 13/8/5`) + optional Python Strategy Bridge (`python_strategies/bridge_server.py`).
- **Demo Order Execution:** Implemented via `DemoOrderEngine.kt` with real-time live price entry, `1m`/`5m` expiry countdown, live price settlement, payout calculation (`82%`), and 24-hour risk guardrails (`10 trades / ₹1,000 limit`).
- **Official Binomo Direct Login / Remote Order API:** **Intentionally NOT hardcoded.**

## Why Direct Binomo Login/Execution Remains Gated
1. Binomo does not publish an official public REST/WebSocket API for third-party Android apps.
2. Reverse-engineering private endpoints, scraping cookies, or automating unofficial login violates platform terms and can result in account suspension.
3. `BrokerConnector.kt` provides a clean `BrokerAdapter` interface so if an official broker API is verified in the future, it can be plugged in safely without rewriting the app.

## Recommended Safe Workflow Today
1. Launch **Floating AI HUD Overlay** from DeepakAlfaTrader.
2. Open the **official Binomo app or web Demo account** manually using the built-in launcher button.
3. View live confluence signals (RSI, EMA, MACD, Confidence %) directly over the chart in real time.
