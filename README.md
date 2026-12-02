# DeepakAlfaTrader™ Android (v1.0.0-demo)

Complete Android Studio Kotlin project with real-time market feed, native + Python strategy engine, live-settled demo paper trading, draggable floating AI HUD, and GitHub Actions APK auto-build.

## What Is Completed in This Package
1. **Live Market Feed (`LiveMarketFeed.kt`)**
   - Real-time `1m` and `5m` candles via **Binance Public REST + WebSocket** (`BTCUSDT`, `ETHUSDT`, `SOLUSDT`).
   - Automatic offline market simulator fallback if network is unavailable.
   - Custom Android Canvas candlestick chart (`MiniCandleChartView.kt`) with `EMA 9` and `EMA 21` overlays.
2. **Python Strategies -> Native Kotlin + Bridge Integration**
   - Full native Kotlin port (`TechnicalIndicators.kt`, `StrategyEngine.kt`): **RSI(14), EMA(9/21/50), MACD(12,26,9), Bollinger Bands(20,2), Williams Alligator(13,8,5)** with confluence scoring (`BUY / SELL / WAIT` + confidence %).
   - Matching Python module + zero-dependency HTTP bridge (`python_strategies/bridge_server.py`) so you can run custom Python strategies from PC/Termux and stream signals to the Android app.
3. **Live-Settled Demo Order Execution (`DemoOrderEngine.kt`)**
   - Opens demo `BUY`/`SELL` trades at the real live market price.
   - Tracks `1m` / `5m` expiry countdowns and automatically settles win/loss against the live price at expiry (`82%` payout simulation).
   - Built-in 24-hour risk guardrails: max **10 trades / 24h** and **₹1,000 daily capital cap**.
4. **Live Draggable Floating AI HUD (`FloatingAssistantService.kt`)**
   - Android 14/15 (`targetSdk 35`) foreground-service compliant overlay.
   - Drag anywhere on screen, tap to collapse/expand, updates live with real-time signal badge, price, RSI, and EMA trend.
5. **Automated APK Build (`.github/workflows/build-apk.yml`)**
   - Push this folder to a GitHub repository -> open the **Actions** tab -> download `DeepakAlfaTrader-debug-apk` (`app-debug.apk`) directly on your phone!
   - Or open in Android Studio (JDK 17, Android SDK 35) -> `Build > Build APK(s)`.

## Note on Official Binomo Login & Remote Order Execution
Binomo does not provide an official public third-party API for direct login or automated order placement. To keep your account safe from bans and credential leaks, unofficial private API scraping is **not** included. Instead, use the **Floating AI HUD** over your official Binomo app/web demo account, and practice inside the app's live-settled Demo Engine.
