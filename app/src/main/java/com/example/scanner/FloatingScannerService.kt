package com.example.scanner

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.example.data.CaptureStatus
import com.example.data.SignalDirection
import com.example.data.TradePhase
import com.example.data.formatCountdown
import com.example.data.formatTimeframe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs

class FloatingScannerService : Service() {

    private var windowManager: WindowManager? = null
    private var rootView: View? = null
    private var expandedPanel: LinearLayout? = null
    private var bubbleView: TextView? = null
    private var statusBadgeText: TextView? = null
    private var countersText: TextView? = null
    private var assetNameText: TextView? = null
    private var platformTagText: TextView? = null
    private var strategyChipText: TextView? = null
    private var signalBadgeText: TextView? = null
    private var tradeLockBanner: TextView? = null
    private var timeframeClockText: TextView? = null
    private var expiryStopText: TextView? = null
    private var candleContextText: TextView? = null
    private var outcomeBanner: TextView? = null
    private var recentHeaderText: TextView? = null
    private var recentListContainer: LinearLayout? = null
    private var pauseResumeButton: TextView? = null
    private var isExpanded = true
    private var isPausedState = false
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            ScannerStateBus.updateOverlayRunning(false)
            stopSelf()
            return
        }
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        buildOverlayView()
        observeState()
        ScannerStateBus.updateOverlayRunning(true)
    }

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics
    ).toInt()

    private fun roundedBg(fillHex: String, strokeHex: String, radiusDp: Int = 10, strokeDp: Int = 1): GradientDrawable =
        GradientDrawable().apply {
            cornerRadius = dp(radiusDp).toFloat()
            setColor(Color.parseColor(fillHex))
            setStroke(dp(strokeDp), Color.parseColor(strokeHex))
        }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildOverlayView() {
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
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(12)
            y = dp(110)
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        // Draggable compact luminous orb
        val bubble = TextView(this).apply {
            text = "AI"
            setTextColor(Color.parseColor("#040812"))
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#18E8FF"))
                setStroke(dp(2), Color.parseColor("#040812"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(46), dp(46))
        }
        bubbleView = bubble

        // Expanded compact glassmorphic panel
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.VISIBLE
            setPadding(dp(11), dp(9), dp(11), dp(9))
            background = roundedBg("#F2070F22", "#2D4F85", radiusDp = 16)
            layoutParams = LinearLayout.LayoutParams(dp(248), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(6)
            }
        }

        // Row 1: Status pill + compact AI counter
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        statusBadgeText = TextView(this).apply {
            text = "● BOT OFF"
            setTextColor(Color.parseColor("#93A5C4"))
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        countersText = TextView(this).apply {
            text = "AI:0 • SIG:0"
            setTextColor(Color.parseColor("#A6B7D4"))
            textSize = 9.5f
            typeface = Typeface.MONOSPACE
        }
        topRow.addView(statusBadgeText)
        topRow.addView(countersText)

        // Row 2: Asset / Platform / Signal Badge
        val assetRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, dp(2))
        }
        val assetCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        assetNameText = TextView(this).apply {
            text = "—"
            setTextColor(Color.parseColor("#F5F8FF"))
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
        }
        platformTagText = TextView(this).apply {
            text = "Start bot to detect"
            setTextColor(Color.parseColor("#18E8FF"))
            textSize = 10f
            maxLines = 1
        }
        strategyChipText = TextView(this).apply {
            text = "AI Auto-Pilot"
            setTextColor(Color.parseColor("#A6B7D4"))
            textSize = 9.5f
            maxLines = 1
        }
        assetCol.addView(assetNameText)
        assetCol.addView(platformTagText)
        assetCol.addView(strategyChipText)

        signalBadgeText = TextView(this).apply {
            text = "OFF"
            setTextColor(Color.parseColor("#93A5C4"))
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(5), dp(10), dp(5))
            background = roundedBg("#172238", "#93A5C4", radiusDp = 9)
        }
        assetRow.addView(assetCol)
        assetRow.addView(signalBadgeText)

        // Active Trade Lock / Verification Banner (only visible when locked or verifying)
        tradeLockBanner = TextView(this).apply {
            visibility = View.GONE
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(5), dp(8), dp(5))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(5) }
        }

        // Timing & Candle Box
        val timingBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(5), dp(8), dp(5))
            background = roundedBg("#0F1B35", "#223A66", radiusDp = 9)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(5) }
        }
        timeframeClockText = TextView(this).apply {
            text = "TF —  •  --:--"
            setTextColor(Color.parseColor("#18E8FF"))
            textSize = 11f
            typeface = Typeface.MONOSPACE
        }
        expiryStopText = TextView(this).apply {
            text = "Stop --:--:--  •  Exp --:--:--"
            setTextColor(Color.parseColor("#FFBE55"))
            textSize = 9.5f
            typeface = Typeface.MONOSPACE
        }
        candleContextText = TextView(this).apply {
            visibility = View.GONE
            setTextColor(Color.parseColor("#A6B7D4"))
            textSize = 9.5f
            maxLines = 1
            setPadding(0, dp(2), 0, 0)
        }
        timingBox.addView(timeframeClockText)
        timingBox.addView(expiryStopText)
        timingBox.addView(candleContextText)

        // Last Verified Outcome Banner (WIN / LOSS + concise reason)
        outcomeBanner = TextView(this).apply {
            visibility = View.GONE
            textSize = 9.5f
            maxLines = 2
            setPadding(dp(8), dp(4), dp(8), dp(4))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(5) }
        }

        // Last 2 Signals ONLY
        recentHeaderText = TextView(this).apply {
            text = "LAST 2 SIGNALS"
            setTextColor(Color.parseColor("#6F84A8"))
            textSize = 9f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(6), 0, dp(2))
        }
        recentListContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        // Controls Row: SCAN | PAUSE/RESUME | STOP (synced to app + service)
        val controlsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(7), 0, 0)
        }
        fun actionChip(label: String, bgColor: String, strokeColor: String, marginEnd: Int = 4, onClick: () -> Unit): TextView = TextView(this).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(7), dp(6), dp(7))
            background = roundedBg(bgColor, strokeColor, radiusDp = 9)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                this.marginEnd = dp(marginEnd)
            }
            setOnClickListener { onClick() }
        }

        controlsRow.addView(actionChip("SCAN", "#074252", "#18E8FF") {
            ScannerStateBus.emitCommand(ScannerCommand.ScanNowRequested)
        })
        val toggleBtn = actionChip("PAUSE", "#1C2942", "#6F84A8") {
            val act = if (isPausedState) ScreenScanService.ACTION_RESUME else ScreenScanService.ACTION_PAUSE
            ScreenScanService.sendAction(this, act)
        }
        pauseResumeButton = toggleBtn
        controlsRow.addView(toggleBtn)
        controlsRow.addView(actionChip("STOP", "#541122", "#FF3E66", marginEnd = 0) {
            ScannerStateBus.emitCommand(ScannerCommand.StopRequested)
            ScreenScanService.sendAction(this, ScreenScanService.ACTION_STOP)
            stopSelf()
        })

        panel.addView(topRow)
        panel.addView(assetRow)
        panel.addView(tradeLockBanner)
        panel.addView(timingBox)
        panel.addView(outcomeBanner)
        panel.addView(recentHeaderText)
        panel.addView(recentListContainer)
        panel.addView(controlsRow)
        expandedPanel = panel

        var initX = 0
        var initY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        bubble.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = params.x
                    initY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) moved = true
                    params.x = initX + dx
                    params.y = initY + dy
                    try {
                        windowManager?.updateViewLayout(container, params)
                    } catch (_: Exception) {
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        isExpanded = !isExpanded
                        panel.visibility = if (isExpanded) View.VISIBLE else View.GONE
                    }
                    true
                }
                else -> false
            }
        }

        container.addView(bubble)
        container.addView(panel)
        rootView = container
        windowManager?.addView(container, params)
    }

    private fun observeState() {
        serviceScope.launch {
            ScannerStateBus.snapshot.collectLatest { snap ->
                val isLive = snap.captureStatus == CaptureStatus.CAPTURING
                val isReading = snap.captureStatus == CaptureStatus.ANALYZING
                val isBotOff = snap.captureStatus == CaptureStatus.IDLE || snap.captureStatus == CaptureStatus.PERMISSION_REQUIRED
                val isLocked = !isBotOff && snap.tradePhase == TradePhase.LOCKED
                val isVerifying = !isBotOff && snap.tradePhase == TradePhase.VERIFYING

                val statusColor = when {
                    snap.chartSwitching -> "#FFBE55"
                    isVerifying -> "#6B7CFF"
                    isLocked -> if (snap.activeTradeDirection == SignalDirection.CALL) "#00E88F" else "#FF3E66"
                    isReading -> "#18E8FF"
                    isLive && snap.lastCaptureHealthy -> "#00E88F"
                    isLive -> "#FFBE55"
                    snap.captureStatus == CaptureStatus.PAUSED -> "#FFBE55"
                    else -> "#93A5C4"
                }
                val shortState = when {
                    snap.chartSwitching -> "● SWITCHING..."
                    isVerifying -> "● VERIFYING..."
                    isLocked -> "● LOCKED"
                    isReading -> "● READING AI"
                    isLive -> "● LIVE"
                    snap.captureStatus == CaptureStatus.PAUSED -> "● PAUSED"
                    else -> "● BOT OFF"
                }
                statusBadgeText?.text = shortState
                statusBadgeText?.setTextColor(Color.parseColor(statusColor))
                expandedPanel?.background = roundedBg(
                    "#F2070F22",
                    if (isLocked || snap.chartSwitching) statusColor else "#2D4F85",
                    radiusDp = 16,
                )

                isPausedState = snap.captureStatus == CaptureStatus.PAUSED
                pauseResumeButton?.text = if (isPausedState) "RESUME" else "PAUSE"
                pauseResumeButton?.background = roundedBg(
                    if (isPausedState) "#0A3828" else "#1C2942",
                    if (isPausedState) "#00E88F" else "#6F84A8",
                    radiusDp = 9,
                )
                countersText?.text = "AI:${snap.aiScansCompletedCount} • SIG:${snap.signalsCapturedCount}"

                assetNameText?.text = if (isBotOff) "—" else snap.currentAsset
                val confTag = if (snap.platformConfidence.isNotBlank() && !isBotOff) " • ${snap.platformConfidence}" else ""
                platformTagText?.text = when {
                    isBotOff -> "Start bot to detect"
                    snap.chartSwitching -> "Reading new chart..."
                    else -> "${snap.detectedPlatform}${if (snap.chartDetected) " ✓" else ""}$confTag"
                }
                strategyChipText?.text = when {
                    isBotOff -> "AI Auto-Pilot ready"
                    snap.activeTradeStrategy.isNotBlank() -> snap.activeTradeStrategy
                    else -> "Scanning candles..."
                }

                val (sigColor, sigBg) = when {
                    isBotOff -> "#93A5C4" to "#172238"
                    snap.currentSignal == SignalDirection.CALL -> "#00E88F" to "#062E22"
                    snap.currentSignal == SignalDirection.PUT -> "#FF3E66" to "#380E1E"
                    else -> "#93A5C4" to "#172238"
                }
                signalBadgeText?.text = when {
                    isBotOff -> "OFF"
                    snap.currentSignal == SignalDirection.CALL -> "▲ CALL"
                    snap.currentSignal == SignalDirection.PUT -> "▼ PUT"
                    else -> "WAIT"
                }
                signalBadgeText?.setTextColor(Color.parseColor(sigColor))
                signalBadgeText?.background = roundedBg(sigBg, sigColor, radiusDp = 9)

                // Active Trade Lock / Verification Banner
                tradeLockBanner?.let { banner ->
                    when {
                        isLocked -> {
                            val dirArrow = if (snap.activeTradeDirection == SignalDirection.CALL) "▲" else "▼"
                            val lockHex = if (snap.activeTradeDirection == SignalDirection.CALL) "#00E88F" else "#FF3E66"
                            val lockBg = if (snap.activeTradeDirection == SignalDirection.CALL) "#062E22" else "#380E1E"
                            banner.visibility = View.VISIBLE
                            banner.text = "LOCKED $dirArrow ${snap.activeTradeDirection.name} • WAIT ${formatCountdown(snap.lockedRemainingSeconds)}"
                            banner.setTextColor(Color.parseColor(lockHex))
                            banner.background = roundedBg(lockBg, lockHex, radiusDp = 8)
                        }
                        isVerifying -> {
                            banner.visibility = View.VISIBLE
                            banner.text = "VERIFYING CANDLE RESULT..."
                            banner.setTextColor(Color.parseColor("#18E8FF"))
                            banner.background = roundedBg("#0F234A", "#6B7CFF", radiusDp = 8)
                        }
                        else -> banner.visibility = View.GONE
                    }
                }

                // Collapsed bubble color
                bubbleView?.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(
                        Color.parseColor(
                            when {
                                snap.chartSwitching -> "#FFBE55"
                                isVerifying -> "#6B7CFF"
                                isBotOff || snap.currentSignal == SignalDirection.WAIT -> "#18E8FF"
                                else -> sigColor
                            }
                        )
                    )
                    setStroke(dp(2), Color.parseColor("#040812"))
                }

                timeframeClockText?.text = if (isBotOff || snap.timeframeSeconds <= 0) {
                    "TF —  •  --:--"
                } else {
                    "TF ${formatTimeframe(snap.timeframeSeconds)}  •  ${formatCountdown(snap.candleRemainingSeconds)}"
                }
                expiryStopText?.text = if (isBotOff) {
                    "Stop --:--:--  •  Exp --:--:--"
                } else {
                    "Stop ${snap.candleCloseTimeLabel}  •  Exp ${snap.candleExpiryTimeLabel}"
                }

                candleContextText?.let { ctx ->
                    val prev = snap.prevCandleLabel.take(20)
                    val next = snap.nextCandleBiasLabel.take(20)
                    if (!isBotOff && (prev.isNotBlank() || next.isNotBlank())) {
                        ctx.visibility = View.VISIBLE
                        ctx.text = listOfNotNull(
                            prev.takeIf { it.isNotBlank() }?.let { "Prev: $it" },
                            next.takeIf { it.isNotBlank() }?.let { "Next: $it" },
                        ).joinToString(" • ")
                    } else {
                        ctx.visibility = View.GONE
                    }
                }

                // Last outcome banner
                outcomeBanner?.let { out ->
                    if (snap.lastOutcomeLabel.isNotBlank()) {
                        val isWin = snap.lastOutcomeLabel == "WIN"
                        val isLoss = snap.lastOutcomeLabel == "LOSS"
                        val hex = when {
                            isWin -> "#00E88F"
                            isLoss -> "#FF3E66"
                            else -> "#FFBE55"
                        }
                        val bg = when {
                            isWin -> "#062E22"
                            isLoss -> "#380E1E"
                            else -> "#362408"
                        }
                        val mark = when {
                            isWin -> "WIN ✓"
                            isLoss -> "LOSS ✗"
                            else -> snap.lastOutcomeLabel
                        }
                        out.visibility = View.VISIBLE
                        out.text = "$mark  ${snap.lastOutcomeReason.take(56)}"
                        out.setTextColor(Color.parseColor(hex))
                        out.background = roundedBg(bg, hex, radiusDp = 8)
                    } else {
                        out.visibility = View.GONE
                    }
                }

                // LAST 2 SIGNALS ONLY
                recentHeaderText?.text = "LAST 2 (${snap.signalsCapturedCount})"
                val container = recentListContainer ?: return@collectLatest
                container.removeAllViews()
                if (snap.recentSignals.isEmpty()) {
                    container.addView(TextView(this@FloatingScannerService).apply {
                        text = if (isLive) "Scanning for setup..." else "No signals yet"
                        setTextColor(Color.parseColor("#6F84A8"))
                        textSize = 9.5f
                    })
                } else {
                    snap.recentSignals.take(2).forEach { mini ->
                        val rowColor = when (mini.direction) {
                            SignalDirection.CALL -> "#00E88F"
                            SignalDirection.PUT -> "#FF3E66"
                            SignalDirection.WAIT -> "#93A5C4"
                        }
                        val arrow = when (mini.direction) {
                            SignalDirection.CALL -> "▲"
                            SignalDirection.PUT -> "▼"
                            SignalDirection.WAIT -> "•"
                        }
                        val outcomeTag = when (mini.outcomeStatus) {
                            "WON", "WIN" -> " [W]"
                            "LOST", "LOSS" -> " [L]"
                            else -> ""
                        }
                        container.addView(TextView(this@FloatingScannerService).apply {
                            text = "$arrow ${mini.direction.name} ${mini.asset} (${mini.timeframeLabel})$outcomeTag"
                            setTextColor(Color.parseColor(rowColor))
                            textSize = 10f
                            typeface = Typeface.MONOSPACE
                            maxLines = 1
                            setPadding(0, dp(1), 0, dp(1))
                        })
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        rootView?.let { view ->
            try { windowManager?.removeView(view) } catch (_: Exception) {}
        }
        rootView = null
        ScannerStateBus.updateOverlayRunning(false)
        super.onDestroy()
    }

    companion object {
        fun start(context: Context): Boolean {
            if (!Settings.canDrawOverlays(context)) return false
            context.startService(Intent(context, FloatingScannerService::class.java))
            return true
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingScannerService::class.java))
        }
    }
}
