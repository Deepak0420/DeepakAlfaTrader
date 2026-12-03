package com.deepakalfa.trader

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.pm.ServiceInfo
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.deepakalfa.trader.data.SignalBus
import com.deepakalfa.trader.model.MarketUiState
import com.deepakalfa.trader.model.SignalAction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs

class FloatingAssistantService : Service() {

    private var windowManager: WindowManager? = null
    private var rootView: LinearLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var isExpanded = true
    private lateinit var badgeView: TextView
    private lateinit var detailsBox: LinearLayout
    private lateinit var headerText: TextView
    private lateinit var signalText: TextView
    private lateinit var metricsText: TextView
    private lateinit var reasonText: TextView

    override fun onCreate() {
        super.onCreate()
        startOverlayForegroundNotification()
        setupFloatingHud()
        observeSignals()
    }

    private fun startOverlayForegroundNotification() {
        val channelId = "deepak_alfa_hud_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "DeepakAlfaTrader AI Overlay",
                NotificationManager.IMPORTANCE_LOW
            )
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
            val notification = Notification.Builder(this, channelId)
                .setContentTitle("DeepakAlfaTrader AI Active")
                .setContentText("Live market signals running in floating HUD")
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(101, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(101, notification)
            }
        }
    }

    private fun setupFloatingHud() {
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 16, 22, 16)
            background = GradientDrawable().apply {
                setColor(Color.argb(238, 11, 24, 42))
                cornerRadius = 28f
                setStroke(3, Color.rgb(0, 217, 197))
            }
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        badgeView = TextView(this).apply {
            text = "AI · WAIT"
            textSize = 13f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.rgb(7, 17, 31))
            setPadding(16, 8, 16, 8)
            background = GradientDrawable().apply {
                setColor(Color.rgb(0, 217, 197))
                cornerRadius = 18f
            }
        }

        val closeBtn = TextView(this).apply {
            text = "  ✕"
            textSize = 15f
            setTextColor(Color.rgb(234, 57, 67))
            setTypeface(typeface, Typeface.BOLD)
            setPadding(12, 4, 4, 4)
            setOnClickListener { stopSelf() }
        }

        topRow.addView(badgeView)
        topRow.addView(closeBtn)
        container.addView(topRow)

        detailsBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 10, 0, 0)
        }

        headerText = TextView(this).apply {
            text = "BTCUSDT · 1m"
            textSize = 12f
            setTextColor(Color.rgb(159, 179, 200))
        }
        signalText = TextView(this).apply {
            text = "WAIT (0%)"
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
        }
        metricsText = TextView(this).apply {
            text = "RSI: -- | EMA9/21: --"
            textSize = 11f
            setTextColor(Color.rgb(0, 217, 197))
        }
        reasonText = TextView(this).apply {
            text = "Tap badge to collapse · Drag to move"
            textSize = 10f
            setTextColor(Color.LTGRAY)
            maxLines = 2
        }

        detailsBox.addView(headerText)
        detailsBox.addView(signalText)
        detailsBox.addView(metricsText)
        detailsBox.addView(reasonText)
        container.addView(detailsBox)

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 40
            y = 220
        }

        // Enable smooth drag + tap toggle
        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 8 || abs(dy) > 8) moved = true
                    params.x = initialX + dx
                    params.y = initialY + dy
                    windowManager?.updateViewLayout(container, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        isExpanded = !isExpanded
                        detailsBox.visibility = if (isExpanded) View.VISIBLE else View.GONE
                    }
                    true
                }
                else -> false
            }
        }

        windowManager?.addView(container, params)
        rootView = container
        layoutParams = params
    }

    private fun observeSignals() {
        serviceScope.launch {
            SignalBus.state.collectLatest { state ->
                renderState(state)
            }
        }
    }

    private fun renderState(state: MarketUiState) {
        val sig = state.signal
        val accentColor = when (sig.action) {
            SignalAction.BUY -> Color.rgb(22, 199, 132)
            SignalAction.SELL -> Color.rgb(234, 57, 67)
            SignalAction.WAIT -> Color.rgb(245, 183, 0)
        }

        badgeView.text = "AI · ${sig.action.name} ${sig.confidence}%"
        (badgeView.background as? GradientDrawable)?.setColor(accentColor)

        val priceStr = if (state.livePrice > 0) "$${"%.2f".format(state.livePrice)}" else "--"
        headerText.text = "${state.symbol} (${state.timeframe.apiInterval}) · $priceStr"
        signalText.text = "${sig.action.name}  •  ${sig.confidence}% Conf"
        signalText.setTextColor(accentColor)

        val ind = sig.indicators
        val trend = if (ind.ema9 >= ind.ema21) "UP" else "DOWN"
        metricsText.text = "RSI ${"%.1f".format(ind.rsi14)} | EMA $trend | MACD ${"%.2f".format(ind.macdHistogram)}"
        reasonText.text = sig.reasons.firstOrNull() ?: sig.summary
    }

    override fun onDestroy() {
        serviceScope.cancel()
        rootView?.let { windowManager?.removeView(it) }
        rootView = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
