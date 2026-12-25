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
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.CandleBar
import com.example.data.CaptureStatus
import com.example.data.IndicatorSnapshot
import com.example.data.ScannerRuntimeSnapshot
import com.example.data.SignalDirection
import com.example.data.SignalRecord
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
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.MonoMetricLarge
import com.example.ui.theme.NavySurfaceHigh
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SignalCall
import com.example.ui.theme.SignalPut
import com.example.ui.theme.SignalWait
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber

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
    val signalDir = currentSignal.directionEnum()
    val accent = when (signalDir) {
        SignalDirection.CALL -> SignalCall
        SignalDirection.PUT -> SignalPut
        SignalDirection.WAIT -> ElectricCyan
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // TOP BAR: Logo | AI status | Settings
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
                    AsyncImage(
                        model = R.drawable.launcher_symbol_1798184474961,
                        contentDescription = "Logo",
                        modifier = Modifier.size(36.dp).clip(CircleShape),
                    )
                    Column {
                        Text(
                            text = "TRADE INTELLIGENCE",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary,
                        )
                        Text(
                            text = "AI Terminal",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                        )
                    }
                }
                StatusDotPill(
                    label = when (scanner.captureStatus) {
                        CaptureStatus.CAPTURING -> "LIVE"
                        CaptureStatus.ANALYZING -> "READING"
                        CaptureStatus.PAUSED -> "PAUSED"
                        else -> "READY"
                    },
                    activeColor = when (scanner.captureStatus) {
                        CaptureStatus.CAPTURING -> SignalCall
                        CaptureStatus.ANALYZING -> ElectricCyan
                        CaptureStatus.PAUSED -> WarningAmber
                        else -> ElectricCyan
                    },
                )
                IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("dashboard_settings_button")) {
                    Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = TextSecondary)
                }
            }
        }

        // CENTER: Large Floating AI Scanner Orb
        item {
            ScannerHeroOrb(
                captureStatus = scanner.captureStatus,
                direction = signalDir,
                countdownSeconds = countdownSeconds,
                asset = selectedAsset,
                timeframeLabel = formatTimeframe(selectedTimeframeSeconds),
                closeTimeLabel = scanner.candleCloseTimeLabel,
                expiryTimeLabel = scanner.candleExpiryTimeLabel,
                onTapScan = onRefreshAnalysis,
                onTapLive = onOpenScanner,
            )
        }

        // LIVE TELEMETRY: Chart, TF, Stop/Expiry, Frame/AI/Signal counts
        item {
            GlassPanel(contentPadding = 14) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    MetricCell("Platform", selectedPlatform, ElectricCyan, Modifier.weight(1.25f).clickable { onOpenPlatforms() })
                    MetricCell("Asset", selectedAsset, TextPrimary, Modifier.weight(1.05f))
                    MetricCell("TF", formatTimeframe(selectedTimeframeSeconds), TextPrimary, Modifier.weight(0.55f))
                    MetricCell("Timer", formatCountdown(countdownSeconds), accent, Modifier.weight(0.75f))
                }
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    MetricCell("Stop", scanner.candleCloseTimeLabel, WarningAmber, Modifier.weight(1f))
                    MetricCell("Expiry", scanner.candleExpiryTimeLabel, ElectricCyan, Modifier.weight(1f))
                    MetricCell("Frames", "${scanner.framesCapturedCount}", TextPrimary, Modifier.weight(0.7f))
                    MetricCell("AI", "${scanner.aiScansCompletedCount}", if (scanner.aiScansCompletedCount > 0) SignalCall else TextSecondary, Modifier.weight(0.55f))
                    MetricCell("Signals", "${scanner.signalsCapturedCount}", SignalCall, Modifier.weight(0.7f))
                }
            }
        }

        // SIGNAL CARD: CALL / PUT / WAIT
        item {
            GlassPanel(
                borderColor = accent.copy(alpha = 0.7f),
                contentPadding = 16,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "$selectedAsset  •  ${formatTimeframe(selectedTimeframeSeconds)}",
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextPrimary,
                        )
                        Text(
                            text = if (scanner.chartDetected) "$selectedPlatform ✓" else scanner.scanStatusNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (scanner.chartDetected) SignalCall else TextSecondary,
                        )
                    }
                    SignalBadge(direction = signalDir)
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    MetricCell("Strategy", activeStrategy.name, ElectricCyan, Modifier.weight(1.4f))
                    MetricCell(
                        "Score",
                        if (currentSignal.confidenceScore > 0.0) "${currentSignal.confidenceScore.toInt()}%" else "—",
                        accent,
                        Modifier.weight(0.55f),
                    )
                    MetricCell("Pattern", currentSignal.candlePattern, TextPrimary, Modifier.weight(1f))
                }
                Spacer(Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onSaveSignal,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("save_signal_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = ObsidianBg),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Filled.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Log", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onOpenSignalCenter,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("signal_details_button"),
                        border = BorderStroke(1.dp, GlassBorder),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("Signals", color = TextPrimary)
                    }
                }
            }
        }

        // RECENT CAPTURED SIGNALS (mirrors floating popup)
        item {
            GlassPanel(contentPadding = 12) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("CAPTURED (${scanner.signalsCapturedCount})", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    StatusDotPill(
                        label = if (scanner.captureStatus == CaptureStatus.CAPTURING && scanner.lastCaptureHealthy) "OK" else scanner.captureStatus.label.uppercase(),
                        activeColor = if (scanner.lastCaptureHealthy) SignalCall else WarningAmber,
                    )
                }
                Spacer(Modifier.height(8.dp))
                if (scanner.recentSignals.isEmpty()) {
                    Text("No signals yet", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                } else {
                    scanner.recentSignals.take(4).forEach { mini ->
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
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "$arrow ${mini.direction.name}  ${mini.asset} (${mini.timeframeLabel})",
                                style = MaterialTheme.typography.bodySmall,
                                color = rowColor,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = mini.timeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                            )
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
                        Text("Chart", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text("EMA 9/21", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                    }
                    IconButton(onClick = onRefreshAnalysis, modifier = Modifier.testTag("refresh_chart_button")) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh", tint = ElectricCyan)
                    }
                }
                InstitutionalCandlestickChart(candles = candles, height = 160.dp)
            }
        }

        // QUICK MODULES GRID (all icons preserved)
        item {
            SectionHeader(title = "Modules")
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickNavTile("Floating", "Live popup", Icons.Filled.PictureInPictureAlt, ElectricCyan, onOpenFloating, Modifier.weight(1f))
                    QuickNavTile("AI Analysis", "Gemini", Icons.Filled.AutoAwesome, ElectricBlue, onOpenAnalysis, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickNavTile("Voice", "EN • HI • GU", Icons.Filled.Mic, SignalCall, onOpenVoice, Modifier.weight(1f))
                    QuickNavTile("Risk Guard", "Limits", Icons.Filled.Shield, WarningAmber, onOpenRisk, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickNavTile("Platforms", "6 brokers", Icons.Outlined.CandlestickChart, ElectricCyan, onOpenPlatforms, Modifier.weight(1f))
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
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Restart),
        label = "ringScale",
    )
    val accent = when (direction) {
        SignalDirection.CALL -> SignalCall
        SignalDirection.PUT -> SignalPut
        SignalDirection.WAIT -> ElectricCyan
    }

    GlassPanel(
        modifier = Modifier.fillMaxWidth(),
        borderColor = accent.copy(alpha = 0.45f),
        fillColor = Color(0xCC0A1328),
        contentPadding = 16,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(116.dp)
                    .clickable(onClick = onTapScan)
                    .testTag("scanner_orb_button"),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val maxR = size.minDimension / 2f
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(accent.copy(alpha = 0.25f), Color.Transparent),
                            center = c,
                            radius = maxR,
                        ),
                        radius = maxR,
                        center = c,
                    )
                    drawCircle(
                        color = accent.copy(alpha = (1.05f - ringScale).coerceIn(0f, 0.7f)),
                        radius = maxR * ringScale,
                        center = c,
                        style = Stroke(width = 2.5f),
                    )
                    drawCircle(
                        color = accent.copy(alpha = 0.55f),
                        radius = maxR * 0.68f,
                        center = c,
                        style = Stroke(width = 2f),
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = formatCountdown(countdownSeconds),
                        style = MonoMetricLarge.copy(fontSize = androidx.compose.ui.unit.TextUnit(22f, androidx.compose.ui.unit.TextUnitType.Sp)),
                        color = TextPrimary,
                    )
                    Text(
                        text = direction.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(captureStatus.label.uppercase(), style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                Text(
                    text = "$asset • $timeframeLabel",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary,
                )
                Text(
                    text = "Stop $closeTimeLabel • Exp $expiryTimeLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = WarningAmber,
                )
                Spacer(Modifier.height(2.dp))
                Surface(
                    color = NavySurfaceHigh,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f)),
                    modifier = Modifier.clickable(onClick = onTapLive).testTag("open_live_scanner_chip"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Filled.Radar, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(16.dp))
                        Text("Capture", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                    }
                }
            }
        }
    }
}
