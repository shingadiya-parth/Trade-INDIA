package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.projection.MediaProjectionManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AiChartVisionResult
import com.example.data.CaptureStatus
import com.example.data.MarketType
import com.example.data.ScannerRuntimeSnapshot
import com.example.data.SupportedPlatformsCatalog
import com.example.data.TradePhase
import com.example.data.UiState
import com.example.data.formatCountdown
import com.example.data.formatTimeframe
import com.example.scanner.ScreenScanService
import com.example.ui.components.GlassPanel
import com.example.ui.components.MetricCell
import com.example.ui.components.QuickNavTile
import com.example.ui.components.RiskDisclaimerBanner
import com.example.ui.components.SectionHeader
import com.example.ui.components.SignalBadge
import com.example.ui.components.StatusDotPill
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SignalCall
import com.example.ui.theme.SignalPut
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber

@Composable
fun LiveScannerScreen(
    scanner: ScannerRuntimeSnapshot,
    selectedPlatform: String,
    selectedAsset: String,
    selectedMarketType: MarketType,
    selectedTimeframeSeconds: Int,
    capturedFrame: Bitmap?,
    selectedChartBitmap: Bitmap?,
    visionState: UiState<AiChartVisionResult>,
    onSelectAsset: (String) -> Unit,
    onSelectMarketType: (MarketType) -> Unit,
    onSelectTimeframe: (Int) -> Unit,
    onAnalyzeBitmap: (Bitmap) -> Unit,
    onOpenFloating: () -> Unit,
    onOpenPlatforms: () -> Unit,
    onOpenChartRecognition: () -> Unit,
    onOpenAiAnalysis: () -> Unit,
    onToast: (String) -> Unit,
) {
    val context = LocalContext.current

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            ScreenScanService.start(context, result.resultCode, result.data!!)
            onToast("Authorized screen capture started (local processing).")
        } else {
            onToast("Screen capture permission cancelled.")
        }
    }

    // Zero-permission Android Photo Picker for analyzing chart screenshots with Gemini Vision
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val bmp = decodeSampledBitmap(context, uri)
            if (bmp != null) {
                onAnalyzeBitmap(bmp)
            } else {
                onToast("Could not decode selected chart image.")
            }
        }
    }

    val previewBitmap = selectedChartBitmap ?: capturedFrame

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Live Scanner", style = MaterialTheme.typography.headlineLarge, color = TextPrimary)
                    Text(
                        when {
                            scanner.captureStatus == CaptureStatus.IDLE -> "Share screen → Open broker → Popup starts"
                            scanner.chartSwitching -> "Switching chart..."
                            scanner.tradePhase == TradePhase.LOCKED -> "Locked ${scanner.activeTradeDirection.name} • ${formatCountdown(scanner.lockedRemainingSeconds)}"
                            scanner.tradePhase == TradePhase.VERIFYING -> "Auditing completed candle..."
                            else -> "${scanner.detectedPlatform} • ${scanner.currentAsset}"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = when {
                            scanner.chartSwitching -> WarningAmber
                            scanner.tradePhase == TradePhase.LOCKED -> SignalCall
                            else -> ElectricCyan
                        },
                    )
                }
                StatusDotPill(
                    label = when {
                        scanner.chartSwitching -> "SWITCHING"
                        scanner.tradePhase == TradePhase.LOCKED -> "LOCKED"
                        scanner.tradePhase == TradePhase.VERIFYING -> "AUDIT"
                        scanner.captureStatus == CaptureStatus.IDLE -> "BOT OFF"
                        else -> scanner.captureStatus.label.uppercase()
                    },
                    activeColor = when {
                        scanner.chartSwitching -> WarningAmber
                        scanner.captureStatus == CaptureStatus.CAPTURING -> SignalCall
                        scanner.captureStatus == CaptureStatus.PAUSED -> WarningAmber
                        scanner.captureStatus == CaptureStatus.IDLE -> TextSecondary
                        else -> ElectricCyan
                    },
                )
            }
        }

        // Live Heartbeat Telemetry Strip
        item {
            GlassPanel(borderColor = ElectricCyan.copy(alpha = 0.45f), contentPadding = 12) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    MetricCell("Frames", "${scanner.framesCapturedCount}", TextPrimary, Modifier.weight(0.8f))
                    MetricCell("AI Reads", "${scanner.aiScansCompletedCount}", ElectricCyan, Modifier.weight(0.8f))
                    MetricCell("Captured", "${scanner.signalsCapturedCount}", SignalCall, Modifier.weight(0.8f))
                    MetricCell("Stop", scanner.candleCloseTimeLabel, WarningAmber, Modifier.weight(1f))
                    MetricCell("Expiry", scanner.candleExpiryTimeLabel, ElectricCyan, Modifier.weight(1f))
                }
            }
        }

        // Capture controls
        item {
            GlassPanel(borderColor = ElectricCyan.copy(alpha = 0.5f), contentPadding = 14) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                            mediaProjectionLauncher.launch(mgr.createScreenCaptureIntent())
                        },
                        modifier = Modifier.weight(1.2f).height(48.dp).testTag("start_capture_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = SignalCall, contentColor = ObsidianBg),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Start", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            val action = if (scanner.captureStatus == CaptureStatus.PAUSED) {
                                ScreenScanService.ACTION_RESUME
                            } else {
                                ScreenScanService.ACTION_PAUSE
                            }
                            ScreenScanService.sendAction(context, action)
                        },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("pause_capture_button"),
                        border = BorderStroke(1.dp, GlassBorder),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Filled.Pause, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (scanner.captureStatus == CaptureStatus.PAUSED) "Resume" else "Pause", color = TextPrimary)
                    }
                    OutlinedButton(
                        onClick = {
                            ScreenScanService.sendAction(context, ScreenScanService.ACTION_STOP)
                            onToast("Stopped")
                        },
                        modifier = Modifier.weight(0.9f).height(48.dp).testTag("stop_capture_button"),
                        border = BorderStroke(1.dp, SignalPut.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = null, tint = SignalPut, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Stop", color = SignalPut)
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pick_chart_image_button"),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Scan Screenshot", color = ElectricCyan, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Captured / Selected Chart Preview + Gemini Vision Result
        item {
            GlassPanel(contentPadding = 12) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("AI Chart Read", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    if (capturedFrame != null) {
                        Text(
                            text = "Scan Now",
                            style = MaterialTheme.typography.labelMedium,
                            color = ElectricCyan,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(CyanContainer)
                                .clickable { onAnalyzeBitmap(capturedFrame) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (previewBitmap != null) {
                    Image(
                        bitmap = previewBitmap.asImageBitmap(),
                        contentDescription = "Captured chart preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ObsidianBg),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(100.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ObsidianBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("No frame yet", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }
                Spacer(Modifier.height(10.dp))
                when (visionState) {
                    UiState.Idle -> Text(scanner.scanStatusNote, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    UiState.Loading -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = ElectricCyan, strokeWidth = 2.dp)
                        Text("Reading chart...", style = MaterialTheme.typography.bodyMedium, color = ElectricCyan)
                    }
                    is UiState.Error -> Surface(
                        color = SignalPut.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(visionState.message, style = MaterialTheme.typography.bodySmall, color = SignalPut, modifier = Modifier.padding(10.dp))
                    }
                    is UiState.Success -> {
                        val v = visionState.data
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("${v.detectedPlatform} • ${v.assetPair}", style = MaterialTheme.typography.titleMedium, color = ElectricCyan)
                                SignalBadge(v.suggestedDirection, compact = true)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                MetricCell("Market", v.marketType, TextPrimary, Modifier.weight(1f))
                                MetricCell("TF", if (v.timeframeSeconds > 0) formatTimeframe(v.timeframeSeconds) else "?", ElectricCyan, Modifier.weight(0.7f))
                                MetricCell("Stop", scanner.candleCloseTimeLabel, WarningAmber, Modifier.weight(1f))
                                MetricCell("Expiry", v.expiryVisibleLabel, ElectricCyan, Modifier.weight(1f))
                            }
                            if (v.detectedPatterns.isNotEmpty()) {
                                Text(v.detectedPatterns.joinToString(" • "), style = MaterialTheme.typography.labelSmall, color = SignalCall)
                            }
                        }
                    }
                }
            }
        }

        // Manual override selectors
        item {
            GlassPanel(contentPadding = 12) {
                SectionHeader("Override", "Platforms", onOpenPlatforms)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SupportedPlatformsCatalog.commonAssets.forEach { pair ->
                        FilterChip(
                            selected = pair == selectedAsset,
                            onClick = { onSelectAsset(pair) },
                            label = { Text(pair) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanContainer,
                                selectedLabelColor = ElectricCyan,
                            ),
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MarketType.entries.forEach { mt ->
                        FilterChip(
                            selected = mt == selectedMarketType,
                            onClick = { onSelectMarketType(mt) },
                            label = { Text(mt.name) },
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SupportedPlatformsCatalog.supportedTimeframesSeconds.forEach { tf ->
                        FilterChip(
                            selected = tf == selectedTimeframeSeconds,
                            onClick = { onSelectTimeframe(tf) },
                            label = { Text(formatTimeframe(tf)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanContainer,
                                selectedLabelColor = ElectricCyan,
                            ),
                        )
                    }
                }
            }
        }

        // Scanner Sub-module Navigation (all icons kept)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickNavTile("Floating", "Live popup", Icons.Filled.PictureInPictureAlt, ElectricCyan, onOpenFloating, Modifier.weight(1f))
                    QuickNavTile("Region", "Crop box", Icons.Filled.CropFree, SignalCall, onOpenChartRecognition, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickNavTile("Platforms", "Brokers", Icons.Filled.Devices, WarningAmber, onOpenPlatforms, Modifier.weight(1f))
                    QuickNavTile("AI Notes", "Indicators", Icons.Filled.AutoAwesome, ElectricCyan, onOpenAiAnalysis, Modifier.weight(1f))
                }
            }
        }

        item {
            RiskDisclaimerBanner("Local capture • Auto Gemini read")
            Spacer(Modifier.height(8.dp))
        }
    }
}

private fun decodeSampledBitmap(context: Context, uri: Uri): Bitmap? = try {
    context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream)
    }
} catch (_: Exception) {
    null
}
