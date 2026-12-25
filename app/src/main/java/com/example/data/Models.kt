package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class SignalDirection { CALL, PUT, WAIT }
enum class SignalStatus { PENDING, ACTIVE, EXPIRED, WON, LOST, SKIPPED }
enum class MarketType { REGULAR, OTC, UNKNOWN }
enum class StrategyCategory { TREND, REVERSAL, BREAKOUT, CONFLUENCE, CUSTOM, VOICE }
enum class DataSourceType { AI_SCREEN_VISION, TECHNICAL_ANALYSIS, PAPER_SIMULATION, USER_INPUT }
enum class JournalOutcome { WIN, LOSS, BREAKEVEN, SKIPPED, OPEN }
enum class TraderEmotion { DISCIPLINED, CALM, FOMO, REVENGE, HESITANT, CONFIDENT }

enum class VoiceLanguage(val code: String, val label: String, val nativeLabel: String) {
    ENGLISH("en-US", "English", "English"),
    HINDI("hi-IN", "Hindi", "हिन्दी"),
    GUJARATI("gu-IN", "Gujarati", "ગુજરાતી");

    companion object {
        fun fromCode(raw: String): VoiceLanguage =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) } ?: ENGLISH
    }
}

enum class VoiceGender(val label: String) {
    AUTO("Device Default"),
    FEMALE("Female (if available)"),
    MALE("Male (if available)");

    companion object {
        fun fromRaw(raw: String): VoiceGender =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: AUTO
    }
}

sealed interface UiState<out T> {
    data object Idle : UiState<Nothing>
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Trader",
    val dailyRiskLimitPct: Double = 3.0,
    val maxConsecutiveLosses: Int = 3,
    val cooldownMinutes: Int = 30,
    val sessionLimitTrades: Int = 12,
    val voiceLanguage: String = VoiceLanguage.ENGLISH.code,
    val voiceAlertsEnabled: Boolean = true,
    val voiceGender: String = VoiceGender.AUTO.name,
    val alertVolume: Double = 0.85,
    val selectedPlatform: String = "Pocket Option",
    val selectedTimeframeSeconds: Int = 60,
    val activeStrategyId: String? = "ema_9_21",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class TradingStrategy(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val description: String = "",
    val category: String = StrategyCategory.TREND.name,
    val indicators: List<String> = emptyList(),
    val callConditions: List<String> = emptyList(),
    val putConditions: List<String> = emptyList(),
    val confirmationRules: List<String> = emptyList(),
    val invalidConditions: List<String> = emptyList(),
    val timeframeSeconds: Int = 60,
    val expirySeconds: Int = 60,
    val entryTimingLabel: String = "Next candle open after close confirmation",
    val entryWindowSecondsBeforeClose: Int = 5,
    val riskFilter: String = "Skip flat low-volatility ranges",
    val enabled: Boolean = true,
    val builtIn: Boolean = false,
    val totalBacktestTrades: Int = 0,
    val backtestWinRate: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun categoryEnum(): StrategyCategory =
        StrategyCategory.entries.firstOrNull { it.name == category } ?: StrategyCategory.CUSTOM
}

@Keep
@IgnoreExtraProperties
data class SignalRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val platform: String = "Manual / Unknown",
    val asset: String = "EUR/USD",
    val marketType: String = MarketType.UNKNOWN.name,
    val timeframeSeconds: Int = 60,
    val expirySeconds: Int = 60,
    val direction: String = SignalDirection.WAIT.name,
    val strategyId: String = "",
    val strategyName: String = "",
    val confidenceScore: Double = 0.0,
    val confidenceSource: String = "No historical validation yet",
    val entryWindowLabel: String = "Wait for confirmation",
    val reasons: List<String> = emptyList(),
    val candlePattern: String = "None",
    val status: String = SignalStatus.PENDING.name,
    val dataSourceType: String = DataSourceType.TECHNICAL_ANALYSIS.name,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun directionEnum(): SignalDirection =
        SignalDirection.entries.firstOrNull { it.name == direction } ?: SignalDirection.WAIT

    fun statusEnum(): SignalStatus =
        SignalStatus.entries.firstOrNull { it.name == status } ?: SignalStatus.PENDING

    fun marketTypeEnum(): MarketType =
        MarketType.entries.firstOrNull { it.name == marketType } ?: MarketType.UNKNOWN

    fun sourceEnum(): DataSourceType =
        DataSourceType.entries.firstOrNull { it.name == dataSourceType } ?: DataSourceType.TECHNICAL_ANALYSIS
}

@Keep
@IgnoreExtraProperties
data class JournalEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val asset: String = "EUR/USD",
    val platform: String = "Pocket Option",
    val direction: String = SignalDirection.CALL.name,
    val outcome: String = JournalOutcome.OPEN.name,
    val strategyName: String = "",
    val timeframeSeconds: Int = 60,
    val stakeRiskPct: Double = 1.0,
    val pnlAmount: Double = 0.0,
    val emotion: String = TraderEmotion.DISCIPLINED.name,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun directionEnum(): SignalDirection =
        SignalDirection.entries.firstOrNull { it.name == direction } ?: SignalDirection.CALL

    fun outcomeEnum(): JournalOutcome =
        JournalOutcome.entries.firstOrNull { it.name == outcome } ?: JournalOutcome.OPEN

    fun emotionEnum(): TraderEmotion =
        TraderEmotion.entries.firstOrNull { it.name == emotion } ?: TraderEmotion.DISCIPLINED
}

data class CandleBar(
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val timestampMs: Long,
) {
    val isBullish: Boolean get() = close >= open
    val bodySize: Double get() = kotlin.math.abs(close - open)
    val totalRange: Double get() = (high - low).coerceAtLeast(1e-6)
    val upperWick: Double get() = high - maxOf(open, close)
    val lowerWick: Double get() = minOf(open, close) - low
}

data class PatternMatch(
    val name: String,
    val bias: SignalDirection,
    val strength: String,
    val description: String,
)

data class IndicatorSnapshot(
    val ema5: Double,
    val ema9: Double,
    val ema20: Double,
    val ema21: Double,
    val rsi14: Double,
    val macdLine: Double,
    val macdSignal: Double,
    val macdHistogram: Double,
    val bbUpper: Double,
    val bbMiddle: Double,
    val bbLower: Double,
    val supportLevel: Double,
    val resistanceLevel: Double,
    val atrPercent: Double,
    val trendLabel: String,
    val momentumLabel: String,
    val volatilityLabel: String,
    val patterns: List<PatternMatch>,
)

data class BacktestResult(
    val totalSignals: Int,
    val wins: Int,
    val losses: Int,
    val skippedWait: Int,
    val winRatePct: Double,
    val maxDrawdownStreak: Int,
    val disclaimer: String = "Simulated on sample candle series for strategy validation only; past results do not predict live broker outcomes.",
)

data class SupportedPlatformInfo(
    val id: String,
    val name: String,
    val supportsOtc: Boolean,
    val visualSignatures: List<String>,
    val typicalTimeframes: List<String>,
    val statusNote: String,
)

data class ChartRegionRect(
    val leftPct: Float = 0.06f,
    val topPct: Float = 0.16f,
    val rightPct: Float = 0.92f,
    val bottomPct: Float = 0.78f,
)

data class AiChartVisionResult(
    val detectedPlatform: String,
    val platformConfidence: String,
    val assetPair: String,
    val marketType: String,
    val timeframeSeconds: Int,
    val candleRemainingSeconds: Int = 0,
    val expiryVisibleLabel: String,
    val zoomLevelLabel: String,
    val visibleIndicators: List<String>,
    val detectedPatterns: List<String>,
    val suggestedDirection: SignalDirection,
    val confidenceNote: String,
    val reasons: List<String>,
    val limitationsDisclaimer: String,
    val selectedAutoStrategy: String = "",
    val previousCandleSummary: String = "",
    val currentCandleSummary: String = "",
    val nextCandleBias: String = "",
)

data class TradeOutcomeReview(
    val outcome: SignalStatus,
    val candleColor: String,
    val candleStrength: String,
    val failureReason: String,
    val prevCandleSummary: String,
    val nextCandleSummary: String,
    val strategyNote: String,
)

data class ActiveTradeLock(
    val firestoreSignalId: String?,
    val direction: SignalDirection,
    val asset: String,
    val platform: String,
    val timeframeSeconds: Int,
    val expirySeconds: Int,
    val entryTimestampMs: Long,
    val expiryTimestampMs: Long,
    val strategyUsed: String,
    val entryPattern: String,
    val prevCandleSummary: String,
)

enum class TradePhase(val label: String) {
    IDLE("Idle"),
    SCANNING("Scanning"),
    LOCKED("Trade Active"),
    VERIFYING("Verifying"),
}

data class CapturedSignalMini(
    val asset: String,
    val direction: SignalDirection,
    val timeframeLabel: String,
    val timeLabel: String,
    val platform: String,
    val outcomeStatus: String = "",
    val outcomeReason: String = "",
    val strategyTag: String = "",
)

data class VoiceStrategyDraft(
    val name: String,
    val description: String,
    val indicators: List<String>,
    val callConditions: List<String>,
    val putConditions: List<String>,
    val confirmationRules: List<String>,
    val invalidConditions: List<String>,
    val timeframeSeconds: Int,
    val expirySeconds: Int,
    val entryTimingLabel: String,
    val interpretedSummary: String,
)

enum class CaptureStatus(val label: String) {
    IDLE("Standby"),
    CAPTURING("Live"),
    PAUSED("Paused"),
    ANALYZING("Reading..."),
    PERMISSION_REQUIRED("No Access"),
}

data class ScannerRuntimeSnapshot(
    val captureStatus: CaptureStatus = CaptureStatus.IDLE,
    val tradePhase: TradePhase = TradePhase.IDLE,
    val overlayRunning: Boolean = false,
    val chartSwitching: Boolean = false,
    val detectedPlatform: String = "—",
    val platformConfidence: String = "",
    val chartDetected: Boolean = false,
    val currentAsset: String = "—",
    val marketType: MarketType = MarketType.UNKNOWN,
    val timeframeSeconds: Int = 0,
    val expirySeconds: Int = 0,
    val lockedRemainingSeconds: Int = 0,
    val activeTradeDirection: SignalDirection = SignalDirection.WAIT,
    val activeTradeStrategy: String = "",
    val prevCandleLabel: String = "",
    val nextCandleBiasLabel: String = "",
    val lastOutcomeLabel: String = "",
    val lastOutcomeReason: String = "",
    val candleCloseTimeLabel: String = "--:--:--",
    val candleExpiryTimeLabel: String = "--:--:--",
    val currentSignal: SignalDirection = SignalDirection.WAIT,
    val confidenceScore: Double = 0.0,
    val candleRemainingSeconds: Int = 0,
    val lastFrameTimestampMs: Long = 0L,
    val lastScanTimestampMs: Long = 0L,
    val framesCapturedCount: Int = 0,
    val aiScansCompletedCount: Int = 0,
    val signalsCapturedCount: Int = 0,
    val lastCaptureHealthy: Boolean = false,
    val scanStatusNote: String = "Bot Off",
    val recentSignals: List<CapturedSignalMini> = emptyList(),
    val voiceAlertsEnabled: Boolean = true,
)

fun formatTimeframe(seconds: Int): String = when {
    seconds < 60 -> "${seconds}s"
    seconds == 60 -> "1m"
    seconds % 3600 == 0 -> "${seconds / 3600}h"
    else -> "${seconds / 60}m"
}

fun formatTimeframeLong(seconds: Int): String = when {
    seconds < 60 -> "$seconds Seconds"
    seconds == 60 -> "1 Minute"
    seconds == 3600 -> "1 Hour"
    seconds % 3600 == 0 -> "${seconds / 3600} Hours"
    else -> "${seconds / 60} Minutes"
}

fun formatCountdown(seconds: Int): String {
    val safe = seconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return String.format("%02d:%02d", mins, secs)
}
