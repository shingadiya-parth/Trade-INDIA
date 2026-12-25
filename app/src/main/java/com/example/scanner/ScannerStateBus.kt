package com.example.scanner

import android.graphics.Bitmap
import com.example.data.CaptureStatus
import com.example.data.CapturedSignalMini
import com.example.data.MarketType
import com.example.data.ScannerRuntimeSnapshot
import com.example.data.SignalDirection
import com.example.data.formatTimeframe
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CapturedFrameEvent(
    val bitmap: Bitmap,
    val timestampMs: Long,
    val significantChange: Boolean,
    val changeScore: Float,
)

object ScannerStateBus {
    private val _snapshot = MutableStateFlow(ScannerRuntimeSnapshot())
    val snapshot: StateFlow<ScannerRuntimeSnapshot> = _snapshot.asStateFlow()

    private val _latestFrame = MutableStateFlow<Bitmap?>(null)
    val latestFrame: StateFlow<Bitmap?> = _latestFrame.asStateFlow()

    private val _frameEvents = MutableSharedFlow<CapturedFrameEvent>(extraBufferCapacity = 2)
    val frameEvents: SharedFlow<CapturedFrameEvent> = _frameEvents.asSharedFlow()

    private val _commands = MutableSharedFlow<ScannerCommand>(extraBufferCapacity = 8)
    val commands: SharedFlow<ScannerCommand> = _commands.asSharedFlow()

    private val clockFmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    @Volatile
    private var captureActive = false

    fun formatClock(epochMs: Long): String = synchronized(clockFmt) {
        clockFmt.format(Date(epochMs))
    }

    fun isBotActive(): Boolean {
        val status = _snapshot.value.captureStatus
        return captureActive || status == CaptureStatus.CAPTURING || status == CaptureStatus.ANALYZING || status == CaptureStatus.PAUSED
    }

    fun updateStatus(status: CaptureStatus, note: String? = null) {
        when (status) {
            CaptureStatus.CAPTURING -> captureActive = true
            CaptureStatus.IDLE, CaptureStatus.PAUSED, CaptureStatus.PERMISSION_REQUIRED -> captureActive = false
            CaptureStatus.ANALYZING -> {}
        }
        _snapshot.update {
            it.copy(
                captureStatus = status,
                chartSwitching = if (status == CaptureStatus.CAPTURING || status == CaptureStatus.IDLE || status == CaptureStatus.PAUSED) false else it.chartSwitching,
                scanStatusNote = note ?: status.label,
            )
        }
    }

    fun resetToIdle(note: String = "Bot Off") {
        captureActive = false
        _latestFrame.value = null
        _snapshot.update { curr ->
            curr.copy(
                captureStatus = CaptureStatus.IDLE,
                chartSwitching = false,
                detectedPlatform = "—",
                platformConfidence = "",
                chartDetected = false,
                currentAsset = "—",
                marketType = MarketType.UNKNOWN,
                timeframeSeconds = 0,
                expirySeconds = 0,
                candleCloseTimeLabel = "--:--:--",
                candleExpiryTimeLabel = "--:--:--",
                currentSignal = SignalDirection.WAIT,
                confidenceScore = 0.0,
                candleRemainingSeconds = 0,
                lastCaptureHealthy = false,
                scanStatusNote = note,
            )
        }
    }

    fun markChartSwitching() {
        _snapshot.update { curr ->
            if (curr.captureStatus == CaptureStatus.IDLE || curr.captureStatus == CaptureStatus.PAUSED) curr
            else curr.copy(chartSwitching = true, scanStatusNote = "Switching chart...")
        }
    }

    fun finishAnalysis() {
        _snapshot.update { curr ->
            if (curr.captureStatus != CaptureStatus.ANALYZING) return@update curr
            val next = if (captureActive) CaptureStatus.CAPTURING else CaptureStatus.IDLE
            curr.copy(captureStatus = next, chartSwitching = false)
        }
    }

    fun seedRecentSignals(items: List<CapturedSignalMini>, totalCaptured: Int) {
        if (items.isEmpty()) return
        _snapshot.update { curr ->
            if (curr.recentSignals.isNotEmpty()) curr
            else curr.copy(
                recentSignals = items.take(5),
                signalsCapturedCount = maxOf(curr.signalsCapturedCount, totalCaptured),
            )
        }
    }

    fun updateOverlayRunning(running: Boolean) {
        _snapshot.update { it.copy(overlayRunning = running) }
    }

    fun updateMarketState(
        platform: String? = null,
        asset: String? = null,
        marketType: MarketType? = null,
        timeframeSeconds: Int? = null,
        expirySeconds: Int? = null,
        chartDetected: Boolean? = null,
        signal: SignalDirection? = null,
        confidenceScore: Double? = null,
        countdownSeconds: Int? = null,
        candleCloseTimeLabel: String? = null,
        candleExpiryTimeLabel: String? = null,
        voiceAlertsEnabled: Boolean? = null,
    ) {
        _snapshot.update { curr ->
            curr.copy(
                detectedPlatform = platform ?: curr.detectedPlatform,
                currentAsset = asset ?: curr.currentAsset,
                marketType = marketType ?: curr.marketType,
                timeframeSeconds = timeframeSeconds ?: curr.timeframeSeconds,
                expirySeconds = expirySeconds ?: curr.expirySeconds,
                chartDetected = chartDetected ?: curr.chartDetected,
                currentSignal = signal ?: curr.currentSignal,
                confidenceScore = confidenceScore ?: curr.confidenceScore,
                candleRemainingSeconds = countdownSeconds ?: curr.candleRemainingSeconds,
                candleCloseTimeLabel = candleCloseTimeLabel ?: curr.candleCloseTimeLabel,
                candleExpiryTimeLabel = candleExpiryTimeLabel ?: curr.candleExpiryTimeLabel,
                voiceAlertsEnabled = voiceAlertsEnabled ?: curr.voiceAlertsEnabled,
            )
        }
    }

    fun recordVisionResult(
        platform: String,
        platformConfidence: String,
        asset: String,
        marketType: MarketType,
        timeframeSeconds: Int,
        signal: SignalDirection,
        closeTimeLabel: String,
        expiryTimeLabel: String,
        note: String,
    ) {
        val nowMs = System.currentTimeMillis()
        _snapshot.update { curr ->
            val tf = if (timeframeSeconds > 0) timeframeSeconds else curr.timeframeSeconds.coerceAtLeast(60)
            val cleanAsset = if (asset.isNotBlank() && !asset.equals("Unknown", true)) asset else curr.currentAsset
            val cleanPlatform = if (platform.isNotBlank() && !platform.equals("Unknown", true)) platform else curr.detectedPlatform
            val entry = CapturedSignalMini(
                asset = if (cleanAsset == "—") "Chart" else cleanAsset,
                direction = signal,
                timeframeLabel = formatTimeframe(tf),
                timeLabel = formatClock(nowMs),
                platform = cleanPlatform,
            )
            val nextRecent = (listOf(entry) + curr.recentSignals).take(5)
            val incSignal = if (signal == SignalDirection.CALL || signal == SignalDirection.PUT) 1 else 0
            curr.copy(
                chartSwitching = false,
                detectedPlatform = cleanPlatform,
                platformConfidence = platformConfidence,
                chartDetected = (asset.isNotBlank() && !asset.equals("Unknown", true)) || (platform.isNotBlank() && !platform.equals("Unknown", true)),
                currentAsset = cleanAsset,
                marketType = marketType,
                timeframeSeconds = tf,
                currentSignal = signal,
                candleCloseTimeLabel = closeTimeLabel,
                candleExpiryTimeLabel = expiryTimeLabel,
                lastScanTimestampMs = nowMs,
                aiScansCompletedCount = curr.aiScansCompletedCount + 1,
                signalsCapturedCount = curr.signalsCapturedCount + incSignal,
                lastCaptureHealthy = true,
                scanStatusNote = note,
                recentSignals = nextRecent,
            )
        }
    }

    fun recordScanError(errorMessage: String) {
        _snapshot.update {
            it.copy(
                chartSwitching = false,
                lastCaptureHealthy = false,
                scanStatusNote = errorMessage.take(36),
            )
        }
    }

    fun publishFrame(bitmap: Bitmap, significantChange: Boolean = false, changeScore: Float = 0f) {
        val nowMs = System.currentTimeMillis()
        _latestFrame.value = bitmap
        _snapshot.update {
            it.copy(
                lastFrameTimestampMs = nowMs,
                framesCapturedCount = it.framesCapturedCount + 1,
                chartSwitching = if (significantChange) true else it.chartSwitching,
            )
        }
        _frameEvents.tryEmit(CapturedFrameEvent(bitmap, nowMs, significantChange, changeScore))
    }

    fun clearFrame() {
        _latestFrame.value = null
    }

    fun emitCommand(command: ScannerCommand) {
        _commands.tryEmit(command)
    }
}

sealed interface ScannerCommand {
    data object StartRequested : ScannerCommand
    data object PauseRequested : ScannerCommand
    data object ResumeRequested : ScannerCommand
    data object StopRequested : ScannerCommand
    data object ScanNowRequested : ScannerCommand
    data object ToggleVoiceRequested : ScannerCommand
}
