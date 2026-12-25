package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.BacktestResult
import com.example.data.StrategyCategory
import com.example.data.SupportedPlatformsCatalog
import com.example.data.TradingStrategy
import com.example.data.UiState
import com.example.data.VoiceLanguage
import com.example.data.VoiceStrategyDraft
import com.example.data.formatTimeframe
import com.example.scanner.VoiceManager
import com.example.ui.components.GlassPanel
import com.example.ui.components.MetricCell
import com.example.ui.components.RiskDisclaimerBanner
import com.example.ui.components.SectionHeader
import com.example.ui.components.SubScreenTopBar
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.NavySurface
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SignalCall
import com.example.ui.theme.SignalPut
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber

@Composable
fun StrategyLibraryScreen(
    strategies: List<TradingStrategy>,
    activeStrategyId: String,
    backtestResult: Pair<String, BacktestResult>?,
    onSelectStrategy: (String) -> Unit,
    onToggleEnabled: (TradingStrategy) -> Unit,
    onRunBacktest: (TradingStrategy) -> Unit,
    onDismissBacktest: () -> Unit,
    onDeleteStrategy: (String) -> Unit,
    onOpenManualBuilder: () -> Unit,
    onOpenVoiceBuilder: () -> Unit,
) {
    var categoryFilter by remember { mutableStateOf("ALL") }
    val filtered = remember(strategies, categoryFilter) {
        if (categoryFilter == "ALL") strategies
        else strategies.filter { it.category == categoryFilter }
    }

    if (backtestResult != null) {
        val (name, res) = backtestResult
        AlertDialog(
            onDismissRequest = onDismissBacktest,
            containerColor = NavySurface,
            title = { Text("Backtest: $name", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MetricCell("Signals", "${res.totalSignals}", TextPrimary, Modifier.weight(1f))
                        MetricCell("Win Rate", "${String.format("%.1f%%", res.winRatePct)}", if (res.winRatePct >= 54) SignalCall else WarningAmber, Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MetricCell("Wins", "${res.wins}", SignalCall, Modifier.weight(1f))
                        MetricCell("Losses", "${res.losses}", SignalPut, Modifier.weight(1f))
                        MetricCell("WAIT", "${res.skippedWait}", TextSecondary, Modifier.weight(1f))
                    }
                    Text("Max Loss Streak: ${res.maxDrawdownStreak}", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                    Text(res.disclaimer, style = MaterialTheme.typography.labelSmall, color = WarningAmber)
                }
            },
            confirmButton = {
                TextButton(onClick = onDismissBacktest) { Text("Close", color = ElectricCyan) }
            },
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Strategy Library", style = MaterialTheme.typography.headlineLarge, color = TextPrimary)
                Text("${strategies.size} strategies • Multi-confirmation filters", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onOpenManualBuilder,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("open_manual_builder_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianBg),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Custom Builder", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onOpenVoiceBuilder,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("open_voice_builder_button"),
                        border = BorderStroke(1.dp, SignalCall.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Filled.Mic, contentDescription = null, tint = SignalCall, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Voice AI", color = SignalCall, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("ALL", "TREND", "REVERSAL", "BREAKOUT", "CONFLUENCE", "CUSTOM", "VOICE").forEach { cat ->
                    FilterChip(
                        selected = categoryFilter == cat,
                        onClick = { categoryFilter = cat },
                        label = { Text(cat) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyanContainer,
                            selectedLabelColor = ElectricCyan,
                        ),
                    )
                }
            }
        }

        items(filtered, key = { it.id }) { strat ->
            val isActive = strat.id == activeStrategyId
            val isAutoMaster = strat.id == com.example.data.BuiltInStrategies.AUTO_AI_ID
            GlassPanel(
                borderColor = when {
                    isAutoMaster && isActive -> SignalCall
                    isAutoMaster -> ElectricCyan.copy(alpha = 0.75f)
                    isActive -> ElectricCyan
                    else -> GlassBorder
                },
                onClick = { onSelectStrategy(strat.id) },
            ) {
                if (isAutoMaster) {
                    Surface(
                        color = (if (isActive) SignalCall else ElectricCyan).copy(alpha = 0.16f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.padding(bottom = 8.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = if (isActive) SignalCall else ElectricCyan, modifier = Modifier.size(14.dp))
                            Text(
                                text = if (isActive) "RECOMMENDED • AUTO-PILOT ON" else "RECOMMENDED • ONE-TAP AUTO MODE",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isActive) SignalCall else ElectricCyan,
                            )
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(strat.name, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                            if (isActive) Icon(Icons.Filled.CheckCircle, contentDescription = "Active", tint = SignalCall, modifier = Modifier.size(18.dp))
                        }
                        Text(
                            if (isAutoMaster) "AUTO TF • AUTO STRATEGY • WIN/LOSS MEMORY"
                            else "${strat.category} • TF ${formatTimeframe(strat.timeframeSeconds)} • Expiry ${formatTimeframe(strat.expirySeconds)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isAutoMaster) SignalCall else ElectricCyan,
                        )
                    }
                    Switch(
                        checked = strat.enabled,
                        onCheckedChange = { onToggleEnabled(strat) },
                        colors = SwitchDefaults.colors(checkedTrackColor = if (isAutoMaster) SignalCall else ElectricCyan, checkedThumbColor = ObsidianBg),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(strat.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                if (strat.totalBacktestTrades > 0) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Backtest: ${String.format("%.1f%%", strat.backtestWinRate)} across ${strat.totalBacktestTrades} bars",
                        style = MaterialTheme.typography.labelSmall,
                        color = WarningAmber,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = { onRunBacktest(strat) },
                        modifier = Modifier.weight(1f).height(48.dp),
                        border = BorderStroke(1.dp, GlassBorder),
                    ) {
                        Icon(Icons.Filled.Science, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Backtest", color = TextPrimary)
                    }
                    if (!isActive) {
                        Button(
                            onClick = { onSelectStrategy(strat.id) },
                            modifier = Modifier.weight(1f).height(48.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isAutoMaster) SignalCall else CyanContainer,
                                contentColor = if (isAutoMaster) ObsidianBg else ElectricCyan,
                            ),
                        ) {
                            Text(if (isAutoMaster) "Enable Auto" else "Activate", fontWeight = FontWeight.Bold)
                        }
                    }
                    if (!strat.builtIn) {
                        IconButton(onClick = { onDeleteStrategy(strat.id) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete strategy", tint = SignalPut)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ManualStrategyBuilderScreen(
    onSave: (TradingStrategy) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var callClause by remember { mutableStateOf("EMA 9 > EMA 21 AND RSI > 50 AND bullish candle confirmation") }
    var putClause by remember { mutableStateOf("EMA 9 < EMA 21 AND RSI < 50 AND bearish candle confirmation") }
    var confirmation by remember { mutableStateOf("Avoid flat consolidation") }
    var invalidation by remember { mutableStateOf("Doji exhaustion or news spike") }
    var entryTiming by remember { mutableStateOf("Next candle open after close confirmation") }
    var riskFilter by remember { mutableStateOf("Max 1 signal per wave") }
    var timeframeSeconds by remember { mutableIntStateOf(60) }
    var expirySeconds by remember { mutableIntStateOf(60) }
    val selectedIndicators = remember { mutableStateListOf("EMA 9", "EMA 21", "RSI 14") }
    val allIndicators = listOf("EMA 5", "EMA 9", "EMA 20", "EMA 21", "RSI 14", "MACD", "Bollinger Bands", "S/R Zones", "Price Action", "Candlesticks")

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar("Manual Strategy Builder", "Visual IF/AND/THEN rule editor", onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                GlassPanel {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(80) },
                        label = { Text("Strategy Name") },
                        placeholder = { Text("e.g. Momentum Pullback Pro") },
                        modifier = Modifier.fillMaxWidth().testTag("strategy_name_input"),
                        singleLine = true,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it.take(400) },
                        label = { Text("Description") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            item {
                GlassPanel {
                    Text("Indicators", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        allIndicators.forEach { ind ->
                            val selected = ind in selectedIndicators
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    if (selected) selectedIndicators.remove(ind)
                                    else if (selectedIndicators.size < 10) selectedIndicators.add(ind)
                                },
                                label = { Text(ind) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyanContainer,
                                    selectedLabelColor = ElectricCyan,
                                ),
                            )
                        }
                    }
                }
            }

            item {
                GlassPanel(borderColor = SignalCall.copy(alpha = 0.5f)) {
                    Text("IF ... THEN CALL Candidate", style = MaterialTheme.typography.titleMedium, color = SignalCall)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(value = callClause, onValueChange = { callClause = it }, modifier = Modifier.fillMaxWidth(), label = { Text("CALL Condition Clauses (AND separated)") })
                }
            }
            item {
                GlassPanel(borderColor = SignalPut.copy(alpha = 0.5f)) {
                    Text("IF ... THEN PUT Candidate", style = MaterialTheme.typography.titleMedium, color = SignalPut)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(value = putClause, onValueChange = { putClause = it }, modifier = Modifier.fillMaxWidth(), label = { Text("PUT Condition Clauses (AND separated)") })
                }
            }

            item {
                GlassPanel {
                    Text("Timeframe & Expiry", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SupportedPlatformsCatalog.supportedTimeframesSeconds.forEach { tf ->
                            FilterChip(selected = timeframeSeconds == tf, onClick = { timeframeSeconds = tf }, label = { Text("TF ${formatTimeframe(tf)}") })
                        }
                    }
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(15, 30, 60, 120, 300, 900, 1800, 3600).forEach { exp ->
                            FilterChip(selected = expirySeconds == exp, onClick = { expirySeconds = exp }, label = { Text("Exp ${formatTimeframe(exp)}") })
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = entryTiming, onValueChange = { entryTiming = it.take(80) }, label = { Text("Configurable Entry Timing") }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = confirmation, onValueChange = { confirmation = it }, label = { Text("Confirmation Rule") }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = invalidation, onValueChange = { invalidation = it }, label = { Text("Invalidation Filter") }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = riskFilter, onValueChange = { riskFilter = it.take(160) }, label = { Text("Risk Filter") }, modifier = Modifier.fillMaxWidth())
                }
            }

            item {
                Button(
                    onClick = {
                        val strategy = TradingStrategy(
                            name = name.ifBlank { "Custom ${selectedIndicators.firstOrNull() ?: "Price"} Setup" },
                            description = description.ifBlank { "Custom user-defined confluence strategy." },
                            category = StrategyCategory.CUSTOM.name,
                            indicators = selectedIndicators.toList(),
                            callConditions = callClause.split("AND", "\n").map { it.trim() }.filter { it.isNotBlank() }.take(12),
                            putConditions = putClause.split("AND", "\n").map { it.trim() }.filter { it.isNotBlank() }.take(12),
                            confirmationRules = listOf(confirmation).filter { it.isNotBlank() },
                            invalidConditions = listOf(invalidation).filter { it.isNotBlank() },
                            timeframeSeconds = timeframeSeconds,
                            expirySeconds = expirySeconds,
                            entryTimingLabel = entryTiming.ifBlank { "After close confirmation" },
                            entryWindowSecondsBeforeClose = 5,
                            riskFilter = riskFilter,
                            enabled = true,
                            builtIn = false,
                        )
                        onSave(strategy)
                        onBack()
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_strategy_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianBg),
                ) {
                    Text("Save & Activate Strategy", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun VoiceStrategyBuilderScreen(
    voiceManager: VoiceManager,
    voiceDraftState: UiState<VoiceStrategyDraft>,
    onParsePrompt: (String, VoiceLanguage) -> Unit,
    onConfirmSaveDraft: (VoiceStrategyDraft) -> Unit,
    onClearDraft: () -> Unit,
    onBack: () -> Unit,
    onToast: (String) -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var selectedLanguage by remember { mutableStateOf(VoiceLanguage.ENGLISH) }
    var transcript by remember { mutableStateOf("") }
    var isListening by remember { mutableStateOf(false) }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            isListening = true
            voiceManager.startListening(
                language = selectedLanguage,
                onPartial = { transcript = it },
                onResult = {
                    transcript = it
                    isListening = false
                },
                onError = { err ->
                    isListening = false
                    onToast(err)
                },
            )
        } else {
            onToast("Microphone permission denied. Type your strategy rules below.")
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar("Voice Strategy Builder", "English • Hindi • Gujarati AI parser", onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                GlassPanel {
                    Text("Voice Language", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VoiceLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = selectedLanguage == lang,
                                onClick = { selectedLanguage = lang },
                                label = { Text("${lang.label} (${lang.nativeLabel})") },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CyanContainer, selectedLabelColor = ElectricCyan),
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = transcript,
                        onValueChange = { transcript = it },
                        label = { Text("Spoken / Typed Strategy Description") },
                        placeholder = { Text("e.g. When EMA 9 crosses above EMA 21 and RSI is above 55 on 1 minute chart, alert CALL with 1 minute expiry.") },
                        modifier = Modifier.fillMaxWidth().height(120.dp).testTag("voice_transcript_input"),
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                if (isListening) {
                                    voiceManager.stopListening()
                                    isListening = false
                                } else {
                                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        isListening = true
                                        voiceManager.startListening(
                                            language = selectedLanguage,
                                            onPartial = { transcript = it },
                                            onResult = { transcript = it; isListening = false },
                                            onError = { isListening = false; onToast(it) },
                                        )
                                    } else {
                                        micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("voice_mic_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isListening) SignalPut else SignalCall,
                                contentColor = ObsidianBg,
                            ),
                        ) {
                            Icon(if (isListening) Icons.Filled.MicOff else Icons.Filled.Mic, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (isListening) "Stop" else "Speak", fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = { onParsePrompt(transcript, selectedLanguage) },
                            modifier = Modifier.weight(1.2f).height(48.dp).testTag("parse_voice_strategy_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianBg),
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Interpret Rules", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            item {
                when (voiceDraftState) {
                    UiState.Idle -> GlassPanel {
                        Text("Example Commands", style = MaterialTheme.typography.titleMedium, color = ElectricCyan)
                        Spacer(Modifier.height(6.dp))
                        listOf(
                            "\"Use EMA 9 above EMA 21 with RSI over 52 on 1m chart.\"",
                            "\"अगर 1 मिनट चार्ट पर बुलिश एंगल्फिंग बने और RSI 50 से ऊपर हो तो CALL दो।\"",
                            "\"જો બોલિંગર બેન્ડ નીચે હેમર બને અને RSI 35 થી નીચે હોય તો CALL સિગ્નલ આપો.\"",
                        ).forEach { example ->
                            Text("• $example", style = MaterialTheme.typography.bodySmall, color = TextSecondary, modifier = Modifier.padding(vertical = 2.dp))
                        }
                    }
                    UiState.Loading -> GlassPanel {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(Modifier.size(22.dp), ElectricCyan, strokeWidth = 2.dp)
                            Text("Converting voice rules into structured strategy...", color = ElectricCyan)
                        }
                    }
                    is UiState.Error -> Surface(
                        color = SignalPut.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(voiceDraftState.message, color = SignalPut, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(14.dp))
                    }
                    is UiState.Success -> {
                        val d = voiceDraftState.data
                        GlassPanel(borderColor = SignalCall.copy(alpha = 0.7f)) {
                            Text("CONFIRM INTERPRETED RULES", style = MaterialTheme.typography.labelSmall, color = SignalCall)
                            Spacer(Modifier.height(4.dp))
                            Text(d.name, style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                            Text(d.interpretedSummary, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            Spacer(Modifier.height(8.dp))
                            Text("Indicators: ${d.indicators.joinToString(", ")}", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                            Text("TF: ${formatTimeframe(d.timeframeSeconds)} • Expiry: ${formatTimeframe(d.expirySeconds)} • ${d.entryTimingLabel}", style = MaterialTheme.typography.labelSmall, color = WarningAmber)
                            Spacer(Modifier.height(8.dp))
                            Text("CALL Conditions:", style = MaterialTheme.typography.labelMedium, color = SignalCall)
                            d.callConditions.forEach { Text("  • $it", style = MaterialTheme.typography.bodySmall, color = TextPrimary) }
                            Spacer(Modifier.height(6.dp))
                            Text("PUT Conditions:", style = MaterialTheme.typography.labelMedium, color = SignalPut)
                            d.putConditions.forEach { Text("  • $it", style = MaterialTheme.typography.bodySmall, color = TextPrimary) }
                            Spacer(Modifier.height(12.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(onClick = onClearDraft, modifier = Modifier.weight(1f).height(48.dp)) {
                                    Text("Discard", color = TextSecondary)
                                }
                                Button(
                                    onClick = { onConfirmSaveDraft(d); onBack() },
                                    modifier = Modifier.weight(1.3f).height(48.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = SignalCall, contentColor = ObsidianBg),
                                ) {
                                    Text("Confirm & Activate", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            item { RiskDisclaimerBanner("Always verify interpreted AI rules before activating a strategy.") }
        }
    }
}
