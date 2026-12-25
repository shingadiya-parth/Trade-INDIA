package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.CandleBar
import com.example.data.ChartRegionRect
import com.example.data.IndicatorSnapshot
import com.example.data.ScannerRuntimeSnapshot
import com.example.data.SignalDirection
import com.example.data.SignalRecord
import com.example.data.SignalStatus
import com.example.data.SupportedPlatformsCatalog
import com.example.data.UiState
import com.example.data.formatCountdown
import com.example.data.formatTimeframe
import com.example.scanner.FloatingScannerService
import com.example.ui.components.GlassPanel
import com.example.ui.components.InstitutionalCandlestickChart
import com.example.ui.components.MetricCell
import com.example.ui.components.RiskDisclaimerBanner
import com.example.ui.components.SectionHeader
import com.example.ui.components.SignalBadge
import com.example.ui.components.StatusDotPill
import com.example.ui.components.SubScreenTopBar
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SignalCall
import com.example.ui.theme.SignalPut
import com.example.ui.theme.SignalWait
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber

@Composable
fun FloatingScannerScreen(
    scanner: ScannerRuntimeSnapshot,
    countdownSeconds: Int,
    onBack: () -> Unit,
    onToast: (String) -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasOverlay by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlay = Settings.canDrawOverlays(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar("Floating Popup", null, onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                GlassPanel(borderColor = if (hasOverlay) SignalCall.copy(alpha = 0.6f) else WarningAmber.copy(alpha = 0.6f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Overlay", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                            Text(
                                if (hasOverlay) "Ready" else "Enable 'Display over other apps'",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                        StatusDotPill(
                            label = if (hasOverlay) "READY" else "NEEDED",
                            activeColor = if (hasOverlay) SignalCall else WarningAmber,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    if (!hasOverlay) {
                        Button(
                            onClick = {
                                val intent = Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}"),
                                )
                                context.startActivity(intent)
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = WarningAmber, contentColor = ObsidianBg),
                        ) {
                            Text("Allow Overlay", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    if (FloatingScannerService.start(context)) {
                                        onToast("Floating popup active")
                                    } else {
                                        onToast("Overlay permission required")
                                    }
                                },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("launch_overlay_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianBg),
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Launch", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    FloatingScannerService.stop(context)
                                    onToast("Popup stopped")
                                },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("stop_overlay_button"),
                                border = BorderStroke(1.dp, SignalPut.copy(alpha = 0.6f)),
                            ) {
                                Icon(Icons.Filled.Stop, contentDescription = null, tint = SignalPut, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Stop", color = SignalPut)
                            }
                        }
                    }
                }
            }

            // Live popup preview mirroring FloatingScannerService
            item {
                val isBotOff = scanner.captureStatus == com.example.data.CaptureStatus.IDLE ||
                    scanner.captureStatus == com.example.data.CaptureStatus.PERMISSION_REQUIRED
                val bubbleColor = when {
                    scanner.chartSwitching -> WarningAmber
                    isBotOff || scanner.currentSignal == SignalDirection.WAIT -> ElectricCyan
                    scanner.currentSignal == SignalDirection.CALL -> SignalCall
                    else -> SignalPut
                }
                GlassPanel {
                    Text("Live Preview", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(bubbleColor),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("AI", style = MaterialTheme.typography.titleMedium, color = ObsidianBg, fontWeight = FontWeight.Bold)
                        }
                        Surface(
                            color = ObsidianBg,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(
                                        when {
                                            scanner.chartSwitching -> "● SWITCHING..."
                                            isBotOff -> "● BOT OFF"
                                            else -> "● ${scanner.captureStatus.label.uppercase()}"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (scanner.chartSwitching) WarningAmber else if (isBotOff) SignalWait else SignalCall,
                                    )
                                    Text("F:${scanner.framesCapturedCount}  AI:${scanner.aiScansCompletedCount}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column {
                                        Text(
                                            if (isBotOff) "—" else scanner.currentAsset,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(
                                            if (isBotOff) "Start bot to detect" else "${scanner.detectedPlatform}${if (scanner.chartDetected) " ✓" else ""}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ElectricCyan,
                                        )
                                    }
                                    SignalBadge(if (isBotOff) SignalDirection.WAIT else scanner.currentSignal, compact = true)
                                }
                                Text(
                                    if (isBotOff) "AI Auto-Pilot ready" else scanner.activeTradeStrategy.ifBlank { "Scanning candles..." },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                )
                                if (!isBotOff && scanner.tradePhase == com.example.data.TradePhase.LOCKED) {
                                    Surface(
                                        color = (if (scanner.activeTradeDirection == SignalDirection.CALL) SignalCall else SignalPut).copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            "LOCKED ${scanner.activeTradeDirection.name} • WAIT ${formatCountdown(scanner.lockedRemainingSeconds)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (scanner.activeTradeDirection == SignalDirection.CALL) SignalCall else SignalPut,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                                Surface(
                                    color = CyanContainer.copy(alpha = 0.35f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            if (isBotOff || scanner.timeframeSeconds <= 0) {
                                                "TF — • --:--"
                                            } else {
                                                "TF ${formatTimeframe(scanner.timeframeSeconds)} • ${formatCountdown(countdownSeconds)}"
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = ElectricCyan,
                                        )
                                        Text(
                                            if (isBotOff) "Stop --:--:-- • Exp --:--:--" else "Stop ${scanner.candleCloseTimeLabel} • Exp ${scanner.candleExpiryTimeLabel}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = WarningAmber,
                                        )
                                    }
                                }
                                if (scanner.lastOutcomeLabel.isNotBlank()) {
                                    val isWin = scanner.lastOutcomeLabel == "WIN"
                                    val c = if (isWin) SignalCall else if (scanner.lastOutcomeLabel == "LOSS") SignalPut else WarningAmber
                                    Surface(
                                        color = c.copy(alpha = 0.15f),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            "${scanner.lastOutcomeLabel}  ${scanner.lastOutcomeReason.take(48)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = c,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                                Text("LAST 2 (${scanner.signalsCapturedCount})", style = MaterialTheme.typography.labelSmall, color = TextSecondary, fontWeight = FontWeight.Bold)
                                if (scanner.recentSignals.isEmpty()) {
                                    Text("Waiting for chart read...", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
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
                                        val tag = when (mini.outcomeStatus) {
                                            "WON", "WIN" -> " [W]"
                                            "LOST", "LOSS" -> " [L]"
                                            else -> ""
                                        }
                                        Text(
                                            "$arrow ${mini.direction.name}  ${mini.asset} (${mini.timeframeLabel})$tag",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = rowColor,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                RiskDisclaimerBanner()
            }
        }
    }
}

@Composable
fun PlatformDetectionScreen(
    selectedPlatform: String,
    onSelectPlatform: (String) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar("Platforms", null, onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(SupportedPlatformsCatalog.platforms) { platform ->
                val isSelected = platform.name == selectedPlatform
                GlassPanel(
                    borderColor = if (isSelected) ElectricCyan else GlassBorder,
                    contentPadding = 12,
                    onClick = { onSelectPlatform(platform.name) },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(platform.name, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                            Text(
                                "${if (platform.supportsOtc) "OTC" else "Regular"} • ${platform.typicalTimeframes.joinToString(", ")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan,
                            )
                        }
                        if (isSelected) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = "Selected", tint = SignalCall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ChartRecognitionScreen(
    candles: List<CandleBar>,
    indicators: IndicatorSnapshot,
    region: ChartRegionRect,
    onSaveRegion: (ChartRegionRect) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    var left by remember(region) { mutableFloatStateOf(region.leftPct) }
    var top by remember(region) { mutableFloatStateOf(region.topPct) }
    var right by remember(region) { mutableFloatStateOf(region.rightPct) }
    var bottom by remember(region) { mutableFloatStateOf(region.bottomPct) }
    val previewRect = ChartRegionRect(left, top, right, bottom)
    val lastBar = candles.lastOrNull()

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar("Chart Region", null, onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                GlassPanel(contentPadding = 12) {
                    Text("Active Chart Crop Reticle", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Spacer(Modifier.height(8.dp))
                    InstitutionalCandlestickChart(candles = candles, height = 190.dp, cropOverlay = previewRect)
                    Spacer(Modifier.height(10.dp))
                    CropSlider("Left Edge", left) { left = it.coerceAtMost(right - 0.2f) }
                    CropSlider("Right Edge", right) { right = it.coerceAtLeast(left + 0.2f) }
                    CropSlider("Top Edge", top) { top = it.coerceAtMost(bottom - 0.2f) }
                    CropSlider("Bottom Edge", bottom) { bottom = it.coerceAtLeast(top + 0.2f) }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { onSaveRegion(previewRect) },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianBg),
                    ) {
                        Text("Save Chart Region", fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (lastBar != null) {
                item {
                    GlassPanel {
                        Text("Latest Candle Anatomy (Preview Bar)", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            MetricCell("Open", String.format("%.5f", lastBar.open), TextPrimary, Modifier.weight(1f))
                            MetricCell("Close", String.format("%.5f", lastBar.close), if (lastBar.isBullish) SignalCall else SignalPut, Modifier.weight(1f))
                            MetricCell("High", String.format("%.5f", lastBar.high), TextPrimary, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            MetricCell("Low", String.format("%.5f", lastBar.low), TextPrimary, Modifier.weight(1f))
                            MetricCell("Body Ratio", "${((lastBar.bodySize / lastBar.totalRange) * 100).toInt()}%", ElectricCyan, Modifier.weight(1f))
                            MetricCell("Wick U/L", "${((lastBar.upperWick / lastBar.totalRange) * 100).toInt()}/${((lastBar.lowerWick / lastBar.totalRange) * 100).toInt()}%", TextSecondary, Modifier.weight(1f))
                        }
                    }
                }
            }

            item { SectionHeader("Detected Candlestick Patterns") }
            items(indicators.patterns) { p ->
                val color = when (p.bias) {
                    SignalDirection.CALL -> SignalCall
                    SignalDirection.PUT -> SignalPut
                    SignalDirection.WAIT -> SignalWait
                }
                GlassPanel(borderColor = color.copy(alpha = 0.5f), contentPadding = 12) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(p.name, style = MaterialTheme.typography.titleMedium, color = color)
                        Text(p.strength.uppercase(), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(p.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }
        }
    }
}

@Composable
private fun CropSlider(label: String, value: Float, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text("$label ${(value * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = TextSecondary, modifier = Modifier.width(105.dp))
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = 0f..1f,
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan),
        )
    }
}

@Composable
fun AiAnalysisScreen(
    signal: SignalRecord,
    indicators: IndicatorSnapshot,
    candles: List<CandleBar>,
    explainState: UiState<String>,
    onExplainSignal: () -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar("AI Live Analysis", "${signal.asset} • ${formatTimeframe(signal.timeframeSeconds)}", onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                GlassPanel(contentPadding = 12) {
                    InstitutionalCandlestickChart(candles = candles, height = 180.dp)
                }
            }
            item {
                GlassPanel {
                    SectionHeader("Technical Indicators")
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MetricCell("EMA 5", String.format("%.4f", indicators.ema5), TextPrimary, Modifier.weight(1f))
                        MetricCell("EMA 9", String.format("%.4f", indicators.ema9), ElectricCyan, Modifier.weight(1f))
                        MetricCell("EMA 21", String.format("%.4f", indicators.ema21), WarningAmber, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MetricCell("RSI 14", String.format("%.1f", indicators.rsi14), if (indicators.rsi14 > 70) SignalPut else if (indicators.rsi14 < 30) SignalCall else TextPrimary, Modifier.weight(1f))
                        MetricCell("MACD Hist", String.format("%.5f", indicators.macdHistogram), if (indicators.macdHistogram >= 0) SignalCall else SignalPut, Modifier.weight(1f))
                        MetricCell("ATR %", String.format("%.3f%%", indicators.atrPercent), ElectricCyan, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MetricCell("Support", String.format("%.4f", indicators.supportLevel), SignalCall, Modifier.weight(1f))
                        MetricCell("Resistance", String.format("%.4f", indicators.resistanceLevel), SignalPut, Modifier.weight(1f))
                        MetricCell("Volatility", indicators.volatilityLabel, WarningAmber, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Market Trend: ${indicators.trendLabel}  •  Momentum: ${indicators.momentumLabel}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }
            item {
                GlassPanel(borderColor = ElectricCyan.copy(alpha = 0.55f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Gemini AI Signal Explanation", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                        SignalBadge(signal.directionEnum(), compact = true)
                    }
                    Spacer(Modifier.height(10.dp))
                    when (explainState) {
                        UiState.Idle -> Button(
                            onClick = onExplainSignal,
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("explain_signal_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianBg),
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Generate AI Explanation", fontWeight = FontWeight.Bold)
                        }
                        UiState.Loading -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(Modifier.size(20.dp), ElectricCyan, strokeWidth = 2.dp)
                            Text("Streaming Gemini analysis...", color = ElectricCyan, style = MaterialTheme.typography.bodyMedium)
                        }
                        is UiState.Error -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(explainState.message, color = SignalPut, style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(onClick = onExplainSignal) { Text("Retry", color = ElectricCyan) }
                        }
                        is UiState.Success -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(explainState.data, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                            OutlinedButton(onClick = onExplainSignal) { Text("Regenerate", color = ElectricCyan) }
                        }
                    }
                }
            }
            item {
                RiskDisclaimerBanner()
            }
        }
    }
}

@Composable
fun SignalCenterScreen(
    currentSignal: SignalRecord,
    historyState: UiState<List<SignalRecord>>,
    onSaveCurrent: () -> Unit,
    onMarkOutcome: (String, SignalStatus) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar("Signal Center", null, onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                GlassPanel(borderColor = ElectricCyan.copy(alpha = 0.65f)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("${currentSignal.asset} • ${formatTimeframe(currentSignal.timeframeSeconds)}", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                            Text("${currentSignal.platform} • ${currentSignal.strategyName}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                        SignalBadge(currentSignal.directionEnum())
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(currentSignal.entryWindowLabel, style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = onSaveCurrent,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianBg),
                    ) {
                        Text("Save Signal", fontWeight = FontWeight.Bold)
                    }
                }
            }
            item { SectionHeader("Verify Outcomes") }
            when (historyState) {
                is UiState.Success -> {
                    val pending = historyState.data.filter { it.statusEnum() !in listOf(SignalStatus.WON, SignalStatus.LOST) }
                    if (pending.isEmpty()) {
                        item {
                            Text("No pending signals", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    } else {
                        items(pending, key = { it.id }) { sig ->
                            GlassPanel(contentPadding = 12) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column {
                                        Text("${sig.asset} (${formatTimeframe(sig.timeframeSeconds)})", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                        Text("${sig.platform} • ${sig.strategyName}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    }
                                    SignalBadge(sig.directionEnum(), compact = true)
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { onMarkOutcome(sig.id, SignalStatus.WON) },
                                        modifier = Modifier.weight(1f).height(48.dp),
                                        border = BorderStroke(1.dp, SignalCall),
                                    ) { Text("WON", color = SignalCall) }
                                    OutlinedButton(
                                        onClick = { onMarkOutcome(sig.id, SignalStatus.LOST) },
                                        modifier = Modifier.weight(1f).height(48.dp),
                                        border = BorderStroke(1.dp, SignalPut),
                                    ) { Text("LOST", color = SignalPut) }
                                    OutlinedButton(
                                        onClick = { onMarkOutcome(sig.id, SignalStatus.SKIPPED) },
                                        modifier = Modifier.weight(1f).height(48.dp),
                                        border = BorderStroke(1.dp, GlassBorder),
                                    ) { Text("SKIP", color = TextSecondary) }
                                }
                            }
                        }
                    }
                }
                is UiState.Error -> item { Text(historyState.message, color = SignalPut) }
                else -> item { CircularProgressIndicator(color = ElectricCyan) }
            }
            item { RiskDisclaimerBanner() }
        }
    }
}
