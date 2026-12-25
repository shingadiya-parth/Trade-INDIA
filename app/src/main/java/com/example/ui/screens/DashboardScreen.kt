package com.example.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.CandlestickChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.BuiltInStrategies
import com.example.data.CandleBar
import com.example.data.CaptureStatus
import com.example.data.IndicatorSnapshot
import com.example.data.ScannerRuntimeSnapshot
import com.example.data.SignalDirection
import com.example.data.SignalRecord
import com.example.data.TradePhase
import com.example.data.TradingStrategy
import com.example.data.formatCountdown
import com.example.data.formatTimeframe
import com.example.ui.components.GlassPanel
import com.example.ui.components.InstitutionalCandlestickChart
import com.example.ui.components.MetricCell
import com.example.ui.components.QuickNavTile
import com.example.ui.components.RiskDisclaimerBanner
import com.example.ui.components.SectionHeader
import com.example.ui.components.SignalBadge
import com.example.ui.components.StatusDotPill
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricIndigo
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.MonoMetricLarge
import com.example.ui.theme.NavySurfaceHigh
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SignalCall
import com.example.ui.theme.SignalCallContainer
import com.example.ui.theme.SignalPut
import com.example.ui.theme.SignalPutContainer
import com.example.ui.theme.SignalWait
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer

@Composable
fun DashboardScreen(
    scanner: ScannerRuntimeSnapshot,
    selectedPlatform: String,
    selectedAsset: String,
    selectedTimeframeSeconds: Int,
    countdownSeconds: Int,
    activeStrategy: TradingStrategy,
    currentSignal: SignalRecord,
    indicators: IndicatorSnapshot,
    candles: List<CandleBar>,
    onRefreshAnalysis: () -> Unit,
    onSaveSignal: () -> Unit,
    onOpenScanner: () -> Unit,
    onOpenFloating: () -> Unit,
    onOpenAnalysis: () -> Unit,
    onOpenSignalCenter: () -> Unit,
    onOpenVoice: () -> Unit,
    onOpenRisk: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPlatforms: () -> Unit,
) {
    val botActive = scanner.captureStatus != CaptureStatus.IDLE &&
        scanner.captureStatus != CaptureStatus.PERMISSION_REQUIRED
    val isLocked = botActive && scanner.tradePhase == TradePhase.LOCKED
    val isVerifying = botActive && scanner.tradePhase == TradePhase.VERIFYING
    val isAutoPilot = activeStrategy.id == BuiltInStrategies.AUTO_AI_ID
    val signalDir = if (botActive) scanner.currentSignal else SignalDirection.WAIT
    val accent = when {
        !botActive -> ElectricCyan
        scanner.chartSwitching -> WarningAmber
        isVerifying -> ElectricIndigo
        signalDir == SignalDirection.CALL -> SignalCall
        signalDir == SignalDirection.PUT -> SignalPut
        else -> ElectricCyan
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // TOP BAR
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .border(BorderStroke(1.5.dp, ElectricCyan.copy(alpha = 0.6f)), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        AsyncImage(
                            model = R.drawable.launcher_symbol_1798184474961,
                            contentDescription = "Logo",
                            modifier = Modifier.size(38.dp).clip(CircleShape),
                        )
                    }
                    Column {
                        Text(
                            text = "Trade Intelligence",
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextPrimary,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = if (isAutoPilot) "AI AUTO-PILOT" else activeStrategy.name.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isAutoPilot) SignalCall else ElectricCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                StatusDotPill(
                    label = when {
                        scanner.chartSwitching -> "SWITCHING"
                        isVerifying -> "VERIFYING"
                        isLocked -> "LOCKED"
                        scanner.captureStatus == CaptureStatus.CAPTURING -> "LIVE"
                        scanner.captureStatus == CaptureStatus.ANALYZING -> "READING"
                        scanner.captureStatus == CaptureStatus.PAUSED -> "PAUSED"
                        else -> "BOT OFF"
                    },
                    activeColor = when {
                        scanner.chartSwitching -> WarningAmber
                        isVerifying -> ElectricIndigo
                        isLocked -> accent
                        scanner.captureStatus == CaptureStatus.CAPTURING -> SignalCall
                        scanner.captureStatus == CaptureStatus.ANALYZING -> ElectricCyan
                        scanner.captureStatus == CaptureStatus.PAUSED -> WarningAmber
                        else -> TextSecondary
                    },
                )
                IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("dashboard_settings_button")) {
                    Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = TextSecondary)
                }
            }
        }

        // HERO ORB (No pre-started timer before bot is started!)
        item {
            ScannerHeroOrb(
                botActive = botActive,
                chartSwitching = scanner.chartSwitching,
                isLocked = isLocked,
                isVerifying = isVerifying,
                lockedSeconds = scanner.lockedRemainingSeconds,
                captureStatus = scanner.captureStatus,
                direction = signalDir,
                countdownSeconds = countdownSeconds,
                asset = if (botActive) scanner.currentAsset else "—",
                timeframeLabel = if (botActive && scanner.timeframeSeconds > 0) formatTimeframe(scanner.timeframeSeconds) else "—",
                closeTimeLabel = if (botActive) scanner.candleCloseTimeLabel else "--:--:--",
                expiryTimeLabel = if (botActive) scanner.candleExpiryTimeLabel else "--:--:--",
                onTapScan = { if (botActive) onRefreshAnalysis() else onOpenScanner() },
                onTapLive = onOpenScanner,
            )
        }

        // ACTIVE TRADE LOCK BANNER (shown only while a trade is running or being verified)
        if (isLocked || isVerifying) {
            item {
                val lockBg = if (isVerifying) NavySurfaceHigh else if (scanner.activeTradeDirection == SignalDirection.CALL) SignalCallContainer else SignalPutContainer
                val lockColor = if (isVerifying) ElectricIndigo else if (scanner.activeTradeDirection == SignalDirection.CALL) SignalCall else SignalPut
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = lockBg,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.2.dp, lockColor.copy(alpha = 0.7f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = if (isVerifying) Icons.Filled.AutoAwesome else Icons.Filled.Lock,
                            contentDescription = null,
                            tint = lockColor,
                            modifier = Modifier.size(18.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isVerifying) "Auditing Completed Candle..." else "Active ${scanner.activeTradeDirection.name} Trade Locked",
                                style = MaterialTheme.typography.titleSmall,
                                color = lockColor,
                            )
                            Text(
                                text = if (isVerifying) "Checking GREEN/RED result & reason" else "Waiting ${formatCountdown(scanner.lockedRemainingSeconds)} before next signal",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                            )
                        }
                        if (isLocked) {
                            Text(
                                text = formatCountdown(scanner.lockedRemainingSeconds),
                                style = MaterialTheme.typography.titleMedium,
                                color = lockColor,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }

        // LAST OUTCOME FEEDBACK CARD (if a trade was recently verified WIN/LOSS)
        if (scanner.lastOutcomeLabel.isNotBlank()) {
            item {
                val isWin = scanner.lastOutcomeLabel == "WIN"
                val isLoss = scanner.lastOutcomeLabel == "LOSS"
                val outColor = when {
                    isWin -> SignalCall
                    isLoss -> SignalPut
                    else -> WarningAmber
                }
                val outBg = when {
                    isWin -> SignalCallContainer
                    isLoss -> SignalPutContainer
                    else -> WarningAmberContainer
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = outBg.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, outColor.copy(alpha = 0.55f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            color = outColor.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                text = if (isWin) "WIN ✓" else if (isLoss) "LOSS ✗" else scanner.lastOutcomeLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = outColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                        Text(
                            text = scanner.lastOutcomeReason.ifBlank { "Candle outcome saved to history." },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // TELEMETRY STRIP (Clean dashes before bot starts)
        item {
            GlassPanel(contentPadding = 14) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    MetricCell(
                        "Platform",
                        if (botActive) scanner.detectedPlatform else "—",
                        if (botActive) ElectricCyan else TextSecondary,
                        Modifier.weight(1.25f).clickable { onOpenPlatforms() },
                    )
                    MetricCell(
                        "Asset",
                        if (botActive) scanner.currentAsset else "—",
                        if (botActive) TextPrimary else TextSecondary,
                        Modifier.weight(1.05f),
                    )
                    MetricCell(
                        "TF",
                        if (botActive && scanner.timeframeSeconds > 0) formatTimeframe(scanner.timeframeSeconds) else "—",
                        if (botActive) TextPrimary else TextSecondary,
                        Modifier.weight(0.55f),
                    )
                    MetricCell(
                        "Timer",
                        if (botActive && countdownSeconds > 0) formatCountdown(countdownSeconds) else "--:--",
                        if (botActive) accent else TextSecondary,
                        Modifier.weight(0.75f),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    MetricCell("Stop", if (botActive) scanner.candleCloseTimeLabel else "--:--:--", if (botActive) WarningAmber else TextSecondary, Modifier.weight(1f))
                    MetricCell("Expiry", if (botActive) scanner.candleExpiryTimeLabel else "--:--:--", if (botActive) ElectricCyan else TextSecondary, Modifier.weight(1f))
                    MetricCell("AI", "${scanner.aiScansCompletedCount}", if (scanner.aiScansCompletedCount > 0) SignalCall else TextSecondary, Modifier.weight(0.55f))
                    MetricCell("Signals", "${scanner.signalsCapturedCount}", SignalCall, Modifier.weight(0.65f))
                }
            }
        }

        // SIGNAL CARD
        item {
            GlassPanel(
                borderColor = accent.copy(alpha = if (botActive) 0.72f else 0.35f),
                contentPadding = 16,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (botActive) {
                                val tfTxt = if (scanner.timeframeSeconds > 0) formatTimeframe(scanner.timeframeSeconds) else "—"
                                "${scanner.currentAsset} • $tfTxt"
                            } else {
                                "Bot Standby"
                            },
                            style = MaterialTheme.typography.headlineMedium,
                            color = if (botActive) TextPrimary else TextSecondary,
                        )
                        Text(
                            text = when {
                                !botActive -> "Tap Start Bot to share screen & launch popup"
                                scanner.chartSwitching -> "Switching chart..."
                                scanner.activeTradeStrategy.isNotBlank() -> scanner.activeTradeStrategy
                                scanner.chartDetected -> "${scanner.detectedPlatform} ✓"
                                else -> scanner.scanStatusNote
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                scanner.chartSwitching -> WarningAmber
                                botActive -> ElectricCyan
                                else -> TextSecondary
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    SignalBadge(direction = signalDir)
                }
                if (botActive && (scanner.prevCandleLabel.isNotBlank() || scanner.nextCandleBiasLabel.isNotBlank())) {
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        color = ObsidianBg.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, GlassBorder.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            if (scanner.prevCandleLabel.isNotBlank()) {
                                Text("Prev: ${scanner.prevCandleLabel}", style = MaterialTheme.typography.labelSmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (scanner.nextCandleBiasLabel.isNotBlank()) {
                                Text("Next: ${scanner.nextCandleBiasLabel}", style = MaterialTheme.typography.labelSmall, color = ElectricCyan, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { if (botActive) onSaveSignal() else onOpenScanner() },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("save_signal_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = if (botActive) accent else ElectricCyan, contentColor = ObsidianBg),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(if (botActive) Icons.Filled.BookmarkAdd else Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (botActive) "Log Trade" else "Start Bot", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onOpenSignalCenter,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("signal_details_button"),
                        border = BorderStroke(1.dp, GlassBorder),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("Signal Hub", color = TextPrimary)
                    }
                }
            }
        }

        // LAST 2 SIGNALS (Matches popup cleanly)
        item {
            GlassPanel(contentPadding = 14) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Last 2 Signals", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    StatusDotPill(
                        label = "${scanner.signalsCapturedCount} TOTAL",
                        activeColor = ElectricCyan,
                    )
                }
                Spacer(Modifier.height(8.dp))
                if (scanner.recentSignals.isEmpty()) {
                    Text("No signals yet", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                } else {
                    scanner.recentSignals.take(2).forEach { mini ->
                        val rowColor = when (mini.direction) {
                            SignalDirection.CALL -> SignalCall
                            SignalDirection.PUT -> SignalPut
                            SignalDirection.WAIT -> SignalWait
                        }
                        val arrow = when (mini.direction) {
                            SignalDirection.CALL -> "▲"
                            SignalDirection.PUT -> "▼"
                            SignalDirection.WAIT -> "•"
                        }
                        val outColor = when (mini.outcomeStatus) {
                            "WON", "WIN" -> SignalCall
                            "LOST", "LOSS" -> SignalPut
                            else -> TextSecondary
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = "$arrow ${mini.direction.name}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = rowColor,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "${mini.asset} (${mini.timeframeLabel})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (mini.outcomeStatus.isNotBlank()) {
                                Surface(
                                    color = outColor.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(6.dp),
                                ) {
                                    Text(
                                        text = when (mini.outcomeStatus) {
                                            "WON", "WIN" -> "WIN"
                                            "LOST", "LOSS" -> "LOSS"
                                            else -> mini.outcomeStatus
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = outColor,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            } else {
                                Text(mini.timeLabel, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            }
                        }
                    }
                }
            }
        }

        // CANDLESTICK PREVIEW
        item {
            GlassPanel(contentPadding = 12) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Chart Preview", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text("EMA 9/21", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                    }
                    IconButton(onClick = onRefreshAnalysis, modifier = Modifier.testTag("refresh_chart_button")) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh", tint = ElectricCyan)
                    }
                }
                InstitutionalCandlestickChart(candles = candles, height = 160.dp)
            }
        }

        // MODULES GRID
        item {
            SectionHeader(title = "Modules")
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickNavTile("Floating", "Live popup", Icons.Filled.PictureInPictureAlt, ElectricCyan, onOpenFloating, Modifier.weight(1f))
                    QuickNavTile("AI Insights", "Gemini", Icons.Filled.AutoAwesome, ElectricIndigo, onOpenAnalysis, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickNavTile("Voice", "EN • HI • GU", Icons.Filled.Mic, SignalCall, onOpenVoice, Modifier.weight(1f))
                    QuickNavTile("Risk Guard", "Limits", Icons.Filled.Shield, WarningAmber, onOpenRisk, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickNavTile("Platforms", "6 brokers", Icons.Outlined.CandlestickChart, ElectricBlue, onOpenPlatforms, Modifier.weight(1f))
                    QuickNavTile("Live Scan", "Capture", Icons.Filled.Analytics, SignalCall, onOpenScanner, Modifier.weight(1f))
                }
            }
        }

        item {
            RiskDisclaimerBanner()
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ScannerHeroOrb(
    botActive: Boolean,
    chartSwitching: Boolean,
    isLocked: Boolean,
    isVerifying: Boolean,
    lockedSeconds: Int,
    captureStatus: CaptureStatus,
    direction: SignalDirection,
    countdownSeconds: Int,
    asset: String,
    timeframeLabel: String,
    closeTimeLabel: String,
    expiryTimeLabel: String,
    onTapScan: () -> Unit,
    onTapLive: () -> Unit,
) {
    val transition = rememberInfiniteTransition(label = "radar")
    val ringScale by transition.animateFloat(
        initialValue = 0.65f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(2000, easing = LinearEasing), RepeatMode.Restart),
        label = "ringScale",
    )
    val accent = when {
        !botActive -> ElectricCyan
        chartSwitching -> WarningAmber
        isVerifying -> ElectricIndigo
        direction == SignalDirection.CALL -> SignalCall
        direction == SignalDirection.PUT -> SignalPut
        else -> ElectricCyan
    }

    GlassPanel(
        modifier = Modifier.fillMaxWidth(),
        borderColor = accent.copy(alpha = if (botActive) 0.65f else 0.35f),
        contentPadding = 16,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(118.dp)
                    .clickable(onClick = onTapScan)
                    .testTag("scanner_orb_button"),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val maxR = size.minDimension / 2f
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(accent.copy(alpha = if (botActive) 0.32f else 0.14f), Color.Transparent),
                            center = c,
                            radius = maxR,
                        ),
                        radius = maxR,
                        center = c,
                    )
                    if (botActive) {
                        drawCircle(
                            color = accent.copy(alpha = (1.05f - ringScale).coerceIn(0f, 0.78f)),
                            radius = maxR * ringScale,
                            center = c,
                            style = Stroke(width = 3f),
                        )
                        val secondRing = ((ringScale + 0.35f) % 0.35f) / 0.35f * 0.35f + 0.65f
                        drawCircle(
                            color = accent.copy(alpha = 0.25f),
                            radius = maxR * secondRing,
                            center = c,
                            style = Stroke(width = 1.5f),
                        )
                    }
                    drawCircle(
                        color = accent.copy(alpha = if (botActive) 0.7f else 0.38f),
                        radius = maxR * 0.68f,
                        center = c,
                        style = Stroke(width = 2.4f),
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = when {
                            !botActive -> "OFF"
                            isLocked -> formatCountdown(lockedSeconds)
                            countdownSeconds > 0 -> formatCountdown(countdownSeconds)
                            else -> "LIVE"
                        },
                        style = MonoMetricLarge.copy(fontSize = 21.sp),
                        color = if (botActive) TextPrimary else TextSecondary,
                    )
                    Text(
                        text = when {
                            !botActive -> "TAP START"
                            chartSwitching -> "SWITCH"
                            isVerifying -> "AUDIT"
                            isLocked -> "LOCKED"
                            else -> direction.name
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    when {
                        !botActive -> "BOT STANDBY"
                        chartSwitching -> "SWITCHING CHART..."
                        isVerifying -> "VERIFYING OUTCOME"
                        isLocked -> "ONE-TRADE LOCK ON"
                        else -> captureStatus.label.uppercase()
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                )
                Text(
                    text = if (botActive) "$asset • $timeframeLabel" else "— • —",
                    style = MaterialTheme.typography.headlineMedium,
                    color = if (botActive) TextPrimary else TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (botActive) "Stop $closeTimeLabel • Exp $expiryTimeLabel" else "Stop --:--:-- • Exp --:--:--",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (botActive) WarningAmber else TextSecondary,
                )
                Spacer(Modifier.height(2.dp))
                Surface(
                    color = if (botActive) NavySurfaceHigh else CyanContainer,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                    modifier = Modifier.clickable(onClick = onTapLive).testTag("open_live_scanner_chip"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Filled.Radar, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                        Text(if (botActive) "Open Scanner" else "Start Capture", style = MaterialTheme.typography.labelMedium, color = accent)
                    }
                }
            }
        }
    }
}
