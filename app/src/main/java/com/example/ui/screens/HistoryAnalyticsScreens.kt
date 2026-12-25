package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.JournalEntry
import com.example.data.JournalOutcome
import com.example.data.SignalDirection
import com.example.data.SignalRecord
import com.example.data.SignalStatus
import com.example.data.TraderEmotion
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.formatTimeframe
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.EquityCurveChart
import com.example.ui.components.GlassPanel
import com.example.ui.components.MetricCell
import com.example.ui.components.QuickNavTile
import com.example.ui.components.RiskDisclaimerBanner
import com.example.ui.components.SectionHeader
import com.example.ui.components.SignalBadge
import com.example.ui.components.SubScreenTopBar
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.NavySurface
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SignalCall
import com.example.ui.theme.SignalPut
import com.example.ui.theme.SignalWait
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber

@Composable
fun SignalHistoryScreen(
    signalsState: UiState<List<SignalRecord>>,
    onMarkOutcome: (String, SignalStatus) -> Unit,
    onDeleteSignal: (String) -> Unit,
    onOpenAnalytics: () -> Unit,
    onOpenJournal: () -> Unit,
) {
    var filter by remember { mutableStateOf("ALL") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Signal History", style = MaterialTheme.typography.headlineLarge, color = TextPrimary)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickNavTile("Analytics", "Win rate & breakdown", Icons.Filled.Analytics, ElectricCyan, onOpenAnalytics, Modifier.weight(1f))
                    QuickNavTile("Journal", "Discipline log", Icons.Filled.MenuBook, SignalCall, onOpenJournal, Modifier.weight(1f))
                }
            }
        }

        item {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("ALL", "CALL", "PUT", "WAIT", "WON", "LOST").forEach { tag ->
                    FilterChip(selected = filter == tag, onClick = { filter = tag }, label = { Text(tag) })
                }
            }
        }

        when (signalsState) {
            UiState.Loading -> item { CircularProgressIndicator(color = ElectricCyan) }
            is UiState.Error -> item { Text(signalsState.message, color = SignalPut) }
            is UiState.Success -> {
                val all = signalsState.data
                val wins = all.count { it.statusEnum() == SignalStatus.WON }
                val losses = all.count { it.statusEnum() == SignalStatus.LOST }
                val winRate = if (wins + losses > 0) (wins.toDouble() / (wins + losses)) * 100.0 else 0.0

                item {
                    GlassPanel {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            MetricCell("Total", "${all.size}", TextPrimary, Modifier.weight(1f))
                            MetricCell("CALL", "${all.count { it.directionEnum() == SignalDirection.CALL }}", SignalCall, Modifier.weight(1f))
                            MetricCell("PUT", "${all.count { it.directionEnum() == SignalDirection.PUT }}", SignalPut, Modifier.weight(1f))
                            MetricCell("Win Rate", if (wins + losses > 0) "${String.format("%.1f%%", winRate)}" else "—", ElectricCyan, Modifier.weight(1f))
                        }
                    }
                }

                val filtered = all.filter { sig ->
                    when (filter) {
                        "CALL", "PUT", "WAIT" -> sig.direction == filter
                        "WON", "LOST" -> sig.status == filter
                        else -> true
                    }
                }

                if (filtered.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.History,
                            title = "No Logged Signals Yet",
                            subtitle = "Save a signal from the Dashboard or Signal Center to verify outcomes and compute real performance.",
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { sig ->
                        val status = sig.statusEnum()
                        GlassPanel(contentPadding = 12) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${sig.asset}  •  ${formatTimeframe(sig.timeframeSeconds)}", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                    Text("${sig.platform} • ${sig.strategyName}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                }
                                SignalBadge(sig.directionEnum(), compact = true)
                                IconButton(onClick = { onDeleteSignal(sig.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = TextSecondary, modifier = Modifier.size(18.dp))
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Status: ${status.name}  •  Source: ${sig.dataSourceType}",
                                style = MaterialTheme.typography.labelSmall,
                                color = when (status) {
                                    SignalStatus.WON -> SignalCall
                                    SignalStatus.LOST -> SignalPut
                                    else -> ElectricCyan
                                },
                            )
                            if (sig.notes.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Surface(
                                    color = ObsidianBg.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        when (status) {
                                            SignalStatus.WON -> SignalCall.copy(alpha = 0.45f)
                                            SignalStatus.LOST -> SignalPut.copy(alpha = 0.45f)
                                            else -> GlassBorder.copy(alpha = 0.5f)
                                        },
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = sig.notes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextPrimary,
                                        modifier = Modifier.padding(10.dp),
                                    )
                                }
                            }
                            if (status !in listOf(SignalStatus.WON, SignalStatus.LOST)) {
                                Spacer(Modifier.height(8.dp))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { onMarkOutcome(sig.id, SignalStatus.WON) }, modifier = Modifier.weight(1f).height(48.dp), border = BorderStroke(1.dp, SignalCall)) {
                                        Text("Mark WIN", color = SignalCall)
                                    }
                                    OutlinedButton(onClick = { onMarkOutcome(sig.id, SignalStatus.LOST) }, modifier = Modifier.weight(1f).height(48.dp), border = BorderStroke(1.dp, SignalPut)) {
                                        Text("Mark LOSS", color = SignalPut)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            UiState.Idle -> {}
        }
    }
}

@Composable
fun PerformanceAnalyticsScreen(
    signalsState: UiState<List<SignalRecord>>,
    journalState: UiState<List<JournalEntry>>,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val signals = (signalsState as? UiState.Success)?.data ?: emptyList()
    val entries = (journalState as? UiState.Success)?.data ?: emptyList()
    val settled = signals.filter { it.statusEnum() in listOf(SignalStatus.WON, SignalStatus.LOST) }
    val wins = settled.count { it.statusEnum() == SignalStatus.WON }
    val winRate = if (settled.isNotEmpty()) wins * 100.0 / settled.size else 0.0

    val equityPoints = remember(entries) {
        val acc = mutableListOf(0.0)
        var running = 0.0
        entries.reversed().forEach { e ->
            running += e.pnlAmount
            acc.add(running)
        }
        acc
    }

    val byStrategy = settled.groupBy { it.strategyName }
    val byAsset = settled.groupBy { it.asset }
    val byTf = settled.groupBy { formatTimeframe(it.timeframeSeconds) }

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar("Performance Analytics", "Derived strictly from verified outcomes", onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                GlassPanel {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MetricCell("Verified", "${settled.size}", TextPrimary, Modifier.weight(1f))
                        MetricCell("Won", "$wins", SignalCall, Modifier.weight(1f))
                        MetricCell("Lost", "${settled.size - wins}", SignalPut, Modifier.weight(1f))
                        MetricCell("Win Rate", if (settled.isNotEmpty()) "${String.format("%.1f%%", winRate)}" else "—", ElectricCyan, Modifier.weight(1f))
                    }
                }
            }
            item {
                GlassPanel {
                    Text("Journal PnL Curve", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    Spacer(Modifier.height(8.dp))
                    if (equityPoints.size >= 2) {
                        EquityCurveChart(points = equityPoints)
                    } else {
                        Text("Add at least 1 trade to your journal to render your realized PnL curve.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }
            }
            item { BreakdownCard("Strategy Performance", byStrategy) }
            item { BreakdownCard("Asset Performance", byAsset) }
            item { BreakdownCard("Timeframe Performance", byTf) }
            item { RiskDisclaimerBanner("Only user-verified signal outcomes appear in these statistics.") }
        }
    }
}

@Composable
private fun BreakdownCard(title: String, groups: Map<String, List<SignalRecord>>) {
    GlassPanel {
        Text(title, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
        Spacer(Modifier.height(8.dp))
        if (groups.isEmpty()) {
            Text("No verified records yet.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        } else {
            groups.entries.sortedByDescending { it.value.size }.forEach { (key, list) ->
                val w = list.count { it.statusEnum() == SignalStatus.WON }
                val rate = (w * 100.0) / list.size
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(key, style = MaterialTheme.typography.bodyMedium, color = TextPrimary, modifier = Modifier.weight(1f))
                    Text("$w/${list.size} (${String.format("%.0f%%", rate)})", style = MaterialTheme.typography.labelMedium, color = if (rate >= 55) SignalCall else WarningAmber)
                }
            }
        }
    }
}

@Composable
fun RiskManagementScreen(
    profile: UserProfile,
    signalsState: UiState<List<SignalRecord>>,
    onSaveLimits: (Double, Int, Int, Int) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    var dailyRisk by remember(profile.dailyRiskLimitPct) { mutableDoubleStateOf(profile.dailyRiskLimitPct) }
    var maxLosses by remember(profile.maxConsecutiveLosses) { mutableIntStateOf(profile.maxConsecutiveLosses) }
    var cooldownMin by remember(profile.cooldownMinutes) { mutableIntStateOf(profile.cooldownMinutes) }
    var sessionLimit by remember(profile.sessionLimitTrades) { mutableIntStateOf(profile.sessionLimitTrades) }

    val signals = (signalsState as? UiState.Success)?.data ?: emptyList()
    var consecutiveLosses = 0
    for (sig in signals) {
        if (sig.statusEnum() == SignalStatus.LOST) consecutiveLosses++
        else if (sig.statusEnum() == SignalStatus.WON) break
    }
    val stopAlert = consecutiveLosses >= maxLosses || signals.size >= sessionLimit

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar("Risk Management", "Discipline guardrails & overtrading alerts", onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (stopAlert) {
                item {
                    Surface(
                        color = SignalPut.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, SignalPut),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Warning, contentDescription = null, tint = SignalPut)
                            Column {
                                Text("STOP-TRADING ALERT ACTIVE", style = MaterialTheme.typography.titleMedium, color = SignalPut)
                                Text("Consecutive losses: $consecutiveLosses/$maxLosses • Recommended cooldown: $cooldownMin min.", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                            }
                        }
                    }
                }
            }
            item {
                GlassPanel {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MetricCell("Loss Streak", "$consecutiveLosses / $maxLosses", if (consecutiveLosses >= maxLosses) SignalPut else SignalCall, Modifier.weight(1f))
                        MetricCell("Session Log", "${signals.size} / $sessionLimit", ElectricCyan, Modifier.weight(1f))
                        MetricCell("Mode", "Signal Only", SignalCall, Modifier.weight(1f))
                    }
                }
            }
            item {
                GlassPanel {
                    Text("Daily Risk Limit: ${String.format("%.1f%%", dailyRisk)}", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Slider(value = dailyRisk.toFloat(), onValueChange = { dailyRisk = it.toDouble() }, valueRange = 0.5f..15f, colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan))
                    Spacer(Modifier.height(10.dp))
                    Text("Max Consecutive Losses: $maxLosses", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Slider(value = maxLosses.toFloat(), onValueChange = { maxLosses = it.toInt() }, valueRange = 1f..10f, steps = 8, colors = SliderDefaults.colors(thumbColor = WarningAmber, activeTrackColor = WarningAmber))
                    Spacer(Modifier.height(10.dp))
                    Text("Cooldown After Streak: $cooldownMin minutes", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Slider(value = cooldownMin.toFloat(), onValueChange = { cooldownMin = it.toInt() }, valueRange = 5f..120f, colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan))
                    Spacer(Modifier.height(10.dp))
                    Text("Session Trade Limit: $sessionLimit trades", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Slider(value = sessionLimit.toFloat(), onValueChange = { sessionLimit = it.toInt() }, valueRange = 2f..40f, colors = SliderDefaults.colors(thumbColor = SignalCall, activeTrackColor = SignalCall))
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { onSaveLimits(dailyRisk, maxLosses, cooldownMin, sessionLimit) },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_risk_limits_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianBg),
                    ) {
                        Text("Save Risk Guardrails", fontWeight = FontWeight.Bold)
                    }
                }
            }
            item { RiskDisclaimerBanner("Automatic real-money trade execution is permanently disabled.") }
        }
    }
}

@Composable
fun TradingJournalScreen(
    journalState: UiState<List<JournalEntry>>,
    defaultPlatform: String,
    defaultAsset: String,
    defaultStrategy: String,
    onAddEntry: (JournalEntry) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    var showAddDialog by remember { mutableStateOf(false) }

    if (showAddDialog) {
        var asset by remember { mutableStateOf(defaultAsset) }
        var pnlText by remember { mutableStateOf("10.0") }
        var stakePctText by remember { mutableStateOf("1.5") }
        var notes by remember { mutableStateOf("") }
        var direction by remember { mutableStateOf(SignalDirection.CALL) }
        var outcome by remember { mutableStateOf(JournalOutcome.WIN) }
        var emotion by remember { mutableStateOf(TraderEmotion.DISCIPLINED) }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = NavySurface,
            title = { Text("New Journal Entry", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = asset, onValueChange = { asset = it.take(30) }, label = { Text("Asset") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(SignalDirection.CALL, SignalDirection.PUT).forEach { d ->
                            FilterChip(selected = direction == d, onClick = { direction = d }, label = { Text(d.name) })
                        }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        JournalOutcome.entries.forEach { o ->
                            FilterChip(selected = outcome == o, onClick = { outcome = o }, label = { Text(o.name) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = stakePctText, onValueChange = { stakePctText = it }, label = { Text("Risk %") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(value = pnlText, onValueChange = { pnlText = it }, label = { Text("PnL ($)") }, modifier = Modifier.weight(1f), singleLine = true)
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TraderEmotion.entries.forEach { e ->
                            FilterChip(selected = emotion == e, onClick = { emotion = e }, label = { Text(e.name) })
                        }
                    }
                    OutlinedTextField(value = notes, onValueChange = { notes = it.take(1000) }, label = { Text("Execution Notes") })
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val pnl = pnlText.toDoubleOrNull() ?: 0.0
                        val stake = stakePctText.toDoubleOrNull() ?: 1.0
                        onAddEntry(
                            JournalEntry(
                                asset = asset.ifBlank { defaultAsset },
                                platform = defaultPlatform,
                                direction = direction.name,
                                outcome = outcome.name,
                                strategyName = defaultStrategy,
                                timeframeSeconds = 60,
                                stakeRiskPct = stake.coerceIn(0.0, 100.0),
                                pnlAmount = if (outcome == JournalOutcome.LOSS && pnl > 0) -pnl else pnl,
                                emotion = emotion.name,
                                notes = notes,
                            )
                        )
                        showAddDialog = false
                    }
                ) { Text("Save", color = ElectricCyan, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel", color = TextSecondary) } },
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar(
            title = "Trading Journal",
            subtitle = "Emotion & execution discipline review",
            onBack = onBack,
            trailing = {
                IconButton(onClick = { showAddDialog = true }, modifier = Modifier.testTag("add_journal_button")) {
                    Icon(Icons.Filled.Add, contentDescription = "Add entry", tint = ElectricCyan)
                }
            },
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (journalState) {
                UiState.Loading -> item { CircularProgressIndicator(color = ElectricCyan) }
                is UiState.Error -> item { Text(journalState.message, color = SignalPut) }
                is UiState.Success -> {
                    if (journalState.data.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Filled.MenuBook,
                                title = "Journal is Empty",
                                subtitle = "Tap + to record trade setups, emotions, and lessons learned.",
                            )
                        }
                    } else {
                        items(journalState.data, key = { it.id }) { entry ->
                            GlassPanel(contentPadding = 12) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("${entry.asset} • ${entry.outcome}", style = MaterialTheme.typography.titleMedium, color = if (entry.pnlAmount >= 0) SignalCall else SignalPut)
                                        Text("${entry.platform} • ${entry.emotion} • Risk ${entry.stakeRiskPct}%", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    }
                                    Text(
                                        text = "${if (entry.pnlAmount >= 0) "+" else ""}${String.format("%.2f", entry.pnlAmount)}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (entry.pnlAmount >= 0) SignalCall else SignalPut,
                                    )
                                    IconButton(onClick = { onDeleteEntry(entry.id) }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Delete entry", tint = TextSecondary, modifier = Modifier.size(18.dp))
                                    }
                                }
                                if (entry.notes.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(entry.notes, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                                }
                            }
                        }
                    }
                }
                UiState.Idle -> {}
            }
        }
    }
}
