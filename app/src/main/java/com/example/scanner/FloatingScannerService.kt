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
    private var signalBadgeText: TextView? = null
    private var timeframeClockText: TextView? = null
    private var expiryStopText: TextView? = null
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
            y = dp(120)
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        // Draggable compact bubble
        val bubble = TextView(this).apply {
            text = "AI"
            setTextColor(Color.parseColor("#060B18"))
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#00E5FF"))
                setStroke(dp(2), Color.parseColor("#060B18"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(46), dp(46))
        }
        bubbleView = bubble

        // Expanded compact telemetry popup (zero fluff — pure live chart metrics)
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.VISIBLE
            setPadding(dp(11), dp(9), dp(11), dp(9))
            background = roundedBg("#EE091224", "#294675", radiusDp = 14)
            layoutParams = LinearLayout.LayoutParams(dp(236), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(6)
            }
        }

        // Row 1: Live status + frame/AI/signal counters
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        statusBadgeText = TextView(this).apply {
            text = "● STANDBY"
            setTextColor(Color.parseColor("#00E5FF"))
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        countersText = TextView(this).apply {
            text = "AI:0 • SIG:0"
            setTextColor(Color.parseColor("#9FB0CC"))
            textSize = 10f
            typeface = Typeface.MONOSPACE
        }
        topRow.addView(statusBadgeText)
        topRow.addView(countersText)

        // Row 2: Detected Asset Name + Platform + Signal Badge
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
            setTextColor(Color.parseColor("#F1F5FA"))
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
        }
        platformTagText = TextView(this).apply {
            text = "Start bot to read chart"
            setTextColor(Color.parseColor("#00E5FF"))
            textSize = 10f
            maxLines = 1
        }
        assetCol.addView(assetNameText)
        assetCol.addView(platformTagText)

        signalBadgeText = TextView(this).apply {
            text = "WAIT"
            setTextColor(Color.parseColor("#8C9BB5"))
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(4), dp(10), dp(4))
            background = roundedBg("#1A2438", "#8C9BB5", radiusDp = 8)
        }
        assetRow.addView(assetCol)
        assetRow.addView(signalBadgeText)

        // Row 3: Timeframe + Countdown + Exact Stop / Expire Clock
        val timingBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(5), dp(8), dp(5))
            background = roundedBg("#101D36", "#1D2F52", radiusDp = 8)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(6) }
        }
        timeframeClockText = TextView(this).apply {
            text = "TF —  •  --:--"
            setTextColor(Color.parseColor("#00E5FF"))
            textSize = 11f
            typeface = Typeface.MONOSPACE
        }
        expiryStopText = TextView(this).apply {
            text = "Stop --:--:--  •  Exp --:--:--"
            setTextColor(Color.parseColor("#FFB74D"))
            textSize = 10f
            typeface = Typeface.MONOSPACE
        }
        timingBox.addView(timeframeClockText)
        timingBox.addView(expiryStopText)

        // Row 4: Past Captured Signals
        recentHeaderText = TextView(this).apply {
            text = "CAPTURED SIGNALS (0)"
            setTextColor(Color.parseColor("#6B7F9E"))
            textSize = 9f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(7), 0, dp(3))
        }
        recentListContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        // Row 5: Action buttons
        val controlsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, 0)
        }
        fun actionChip(label: String, bgColor: String, strokeColor: String, marginEnd: Int = 4, onClick: () -> Unit): TextView = TextView(this).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(7), dp(6), dp(7))
            background = roundedBg(bgColor, strokeColor, radiusDp = 8)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                this.marginEnd = dp(marginEnd)
            }
            setOnClickListener { onClick() }
        }

        controlsRow.addView(actionChip("SCAN", "#006978", "#00E5FF") {
            ScannerStateBus.emitCommand(ScannerCommand.ScanNowRequested)
        })
        val toggleBtn = actionChip("PAUSE", "#263238", "#607D8B") {
            val act = if (isPausedState) ScreenScanService.ACTION_RESUME else ScreenScanService.ACTION_PAUSE
            ScreenScanService.sendAction(this, act)
        }
        pauseResumeButton = toggleBtn
        controlsRow.addView(toggleBtn)
        controlsRow.addView(actionChip("STOP", "#5C1222", "#FF3B5C", marginEnd = 0) {
            ScreenScanService.sendAction(this, ScreenScanService.ACTION_STOP)
            stopSelf()
        })

        panel.addView(topRow)
        panel.addView(assetRow)
        panel.addView(timingBox)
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
                val statusColor = when {
                    snap.chartSwitching -> "#FFB74D"
                    isReading -> "#00E5FF"
                    isLive && snap.lastCaptureHealthy -> "#00E676"
                    isLive -> "#FFB74D"
                    snap.captureStatus == CaptureStatus.PAUSED -> "#FFB74D"
                    else -> "#8C9BB5"
                }
                val shortState = when {
                    snap.chartSwitching -> "● SWITCHING..."
                    isReading -> "● READING AI"
                    isLive -> "● LIVE"
                    snap.captureStatus == CaptureStatus.PAUSED -> "● PAUSED"
                    else -> "● BOT OFF"
                }
                statusBadgeText?.text = shortState
                statusBadgeText?.setTextColor(Color.parseColor(statusColor))
                isPausedState = snap.captureStatus == CaptureStatus.PAUSED
                pauseResumeButton?.text = if (isPausedState) "RESUME" else "PAUSE"
                pauseResumeButton?.background = roundedBg(
                    if (isPausedState) "#1B3B2B" else "#263238",
                    if (isPausedState) "#00E676" else "#607D8B",
                    radiusDp = 8,
                )
                countersText?.text = "F:${snap.framesCapturedCount}  AI:${snap.aiScansCompletedCount}"

                assetNameText?.text = if (isBotOff) "—" else snap.currentAsset
                val confTag = if (snap.platformConfidence.isNotBlank() && !isBotOff) " • ${snap.platformConfidence}" else ""
                platformTagText?.text = when {
                    isBotOff -> "Start bot to detect"
                    snap.chartSwitching -> "Reading new chart..."
                    else -> "${snap.detectedPlatform}${if (snap.chartDetected) " ✓" else ""}$confTag"
                }

                val (sigColor, sigBg) = when {
                    isBotOff -> "#8C9BB5" to "#1A2438"
                    snap.currentSignal == SignalDirection.CALL -> "#00E676" to "#072D1F"
                    snap.currentSignal == SignalDirection.PUT -> "#FF3B5C" to "#330F1A"
                    else -> "#8C9BB5" to "#1A2438"
                }
                signalBadgeText?.text = when {
                    isBotOff -> "OFF"
                    snap.currentSignal == SignalDirection.CALL -> "▲ CALL"
                    snap.currentSignal == SignalDirection.PUT -> "▼ PUT"
                    else -> "WAIT"
                }
                signalBadgeText?.setTextColor(Color.parseColor(sigColor))
                signalBadgeText?.background = roundedBg(sigBg, sigColor, radiusDp = 8)

                // Bubble tint reflects live signal instantly when collapsed
                bubbleView?.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(
                        Color.parseColor(
                            when {
                                snap.chartSwitching -> "#FFB74D"
                                isBotOff || snap.currentSignal == SignalDirection.WAIT -> "#00E5FF"
                                else -> sigColor
                            }
                        )
                    )
                    setStroke(dp(2), Color.parseColor("#060B18"))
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

                recentHeaderText?.text = "CAPTURED (${snap.signalsCapturedCount})"
                val container = recentListContainer ?: return@collectLatest
                container.removeAllViews()
                if (snap.recentSignals.isEmpty()) {
                    container.addView(TextView(this@FloatingScannerService).apply {
                        text = if (isLive) "Waiting for chart read..." else "No signals captured yet"
                        setTextColor(Color.parseColor("#6B7F9E"))
                        textSize = 10f
                    })
                } else {
                    snap.recentSignals.take(4).forEach { mini ->
                        val rowColor = when (mini.direction) {
                            SignalDirection.CALL -> "#00E676"
                            SignalDirection.PUT -> "#FF3B5C"
                            SignalDirection.WAIT -> "#8C9BB5"
                        }
                        val arrow = when (mini.direction) {
                            SignalDirection.CALL -> "▲"
                            SignalDirection.PUT -> "▼"
                            SignalDirection.WAIT -> "•"
                        }
                        container.addView(TextView(this@FloatingScannerService).apply {
                            text = "$arrow ${mini.direction.name}  ${mini.asset} (${mini.timeframeLabel})  ${mini.timeLabel}"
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
