package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.R
import com.example.data.UserProfile
import com.example.data.VoiceGender
import com.example.data.VoiceLanguage
import com.example.scanner.VoiceManager
import com.example.ui.components.GlassPanel
import com.example.ui.components.QuickNavTile
import com.example.ui.components.RiskDisclaimerBanner
import com.example.ui.components.StatusDotPill
import com.example.ui.components.SubScreenTopBar
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.SignalCall
import com.example.ui.theme.SignalPut
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber

@Composable
fun ProfileHubScreen(
    displayName: String,
    email: String?,
    profile: UserProfile,
    onOpenVoiceSettings: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenRisk: () -> Unit,
    onOpenSubscription: () -> Unit,
    onOpenHelp: () -> Unit,
    onSignOut: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            GlassPanel(borderColor = ElectricCyan.copy(alpha = 0.5f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    AsyncImage(
                        model = R.drawable.img_profile_avatar_1798184476452,
                        contentDescription = "Trader Avatar",
                        modifier = Modifier.size(62.dp).clip(CircleShape),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(displayName, style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                        if (!email.isNullOrBlank()) {
                            Text(email, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        Spacer(Modifier.height(4.dp))
                        StatusDotPill("SIGNAL-ONLY TERMINAL", SignalCall)
                    }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickNavTile("Voice Alerts", VoiceLanguage.fromCode(profile.voiceLanguage).label, Icons.Filled.NotificationsActive, ElectricCyan, onOpenVoiceSettings, Modifier.weight(1f))
                    QuickNavTile("Permissions", "Capture & Overlay", Icons.Filled.Security, WarningAmber, onOpenPermissions, Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickNavTile("Risk Guard", "${profile.dailyRiskLimitPct}% / day", Icons.Filled.Shield, SignalCall, onOpenRisk, Modifier.weight(1f))
                    QuickNavTile("App Settings", "Battery & privacy", Icons.Filled.Settings, ElectricCyan, onOpenAppSettings, Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickNavTile("Plans", "Terminal tiers", Icons.Filled.WorkspacePremium, WarningAmber, onOpenSubscription, Modifier.weight(1f))
                    QuickNavTile("Help & Safety", "Docs & voice guide", Icons.AutoMirrored.Filled.HelpOutline, TextSecondary, onOpenHelp, Modifier.weight(1f))
                }
            }
        }
        item {
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("sign_out_button"),
                border = BorderStroke(1.dp, SignalPut.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = SignalPut, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Sign Out", color = SignalPut, fontWeight = FontWeight.SemiBold)
            }
        }
        item { RiskDisclaimerBanner() }
    }
}

@Composable
fun NotificationSettingsScreen(
    profile: UserProfile,
    voiceManager: VoiceManager,
    onSave: (VoiceLanguage, Boolean, VoiceGender, Double) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    var enabled by remember(profile.voiceAlertsEnabled) { mutableStateOf(profile.voiceAlertsEnabled) }
    var language by remember(profile.voiceLanguage) { mutableStateOf(VoiceLanguage.fromCode(profile.voiceLanguage)) }
    var gender by remember(profile.voiceGender) { mutableStateOf(VoiceGender.fromRaw(profile.voiceGender)) }
    var volume by remember(profile.alertVolume) { mutableDoubleStateOf(profile.alertVolume) }

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar("Voice & Alert Settings", "Multilingual Text-to-Speech cues", onBack)
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                GlassPanel {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("Enable Voice Alerts", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text("Speaks signal setups, timeframe & warnings", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        Switch(checked = enabled, onCheckedChange = { enabled = it }, colors = SwitchDefaults.colors(checkedTrackColor = ElectricCyan, checkedThumbColor = ObsidianBg))
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("Alert Language", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VoiceLanguage.entries.forEach { l ->
                            FilterChip(selected = language == l, onClick = { language = l }, label = { Text(l.label) })
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("Voice Profile (device dependent)", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VoiceGender.entries.forEach { g ->
                            FilterChip(selected = gender == g, onClick = { gender = g }, label = { Text(g.name) })
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("Volume: ${(volume * 100).toInt()}%", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Slider(value = volume.toFloat(), onValueChange = { volume = it.toDouble() }, valueRange = 0f..1f, colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan))
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = {
                                voiceManager.configure(language, gender, volume.toFloat(), true)
                                val sample = when (language) {
                                    VoiceLanguage.ENGLISH -> "Potential CALL setup detected on EUR USD one minute chart. Wait for confirmation."
                                    VoiceLanguage.HINDI -> "यूरो यूएसडी एक मिनट चार्ट पर संभावित कॉल सेटअप। पुष्टि की प्रतीक्षा करें।"
                                    VoiceLanguage.GUJARATI -> "યુરો યુએસડી એક મિનિટ ચાર્ટ પર સંભવિત કોલ સેટઅપ. ખાતરીની રાહ જુઓ."
                                }
                                voiceManager.speakAlert(sample, force = true)
                            },
                            modifier = Modifier.weight(1f).height(48.dp),
                        ) {
                            Icon(Icons.Filled.VolumeUp, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Test Alert", color = ElectricCyan)
                        }
                        Button(
                            onClick = {
                                voiceManager.configure(language, gender, volume.toFloat(), enabled)
                                onSave(language, enabled, gender, volume)
                            },
                            modifier = Modifier.weight(1f).height(48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianBg),
                        ) { Text("Save", fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }
}

@Composable
fun ScreenCapturePermissionsScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var micGranted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) }
    var notifGranted by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else true
        )
    }
    var overlayGranted by remember { mutableStateOf(Settings.canDrawOverlays(context)) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                overlayGranted = Settings.canDrawOverlays(context)
                micGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                } else true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { micGranted = it }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notifGranted = it }

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar("Permissions & Privacy", "Least-privilege explicit user grants", onBack)
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                PermissionCard(
                    title = "Display Over Other Apps",
                    desc = "Required solely for the draggable Floating Scanner mini-window.",
                    granted = overlayGranted,
                    onRequest = {
                        context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
                    },
                )
            }
            item {
                PermissionCard(
                    title = "Microphone (Voice Commands)",
                    desc = "Used only while actively tapping Speak in Voice Strategy Builder.",
                    granted = micGranted,
                    onRequest = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                )
            }
            item {
                PermissionCard(
                    title = "Notifications",
                    desc = "Displays persistent scanning indicator with instant Stop control.",
                    granted = notifGranted,
                    onRequest = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                )
            }
            item {
                GlassPanel {
                    Text("Screen Capture (MediaProjection)", style = MaterialTheme.typography.titleMedium, color = ElectricCyan)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Android prompts per session when you tap Start inside Live Scanner. No background recording or hidden uploads ever occur.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionCard(title: String, desc: String, granted: Boolean, onRequest: () -> Unit) {
    GlassPanel(borderColor = if (granted) SignalCall.copy(alpha = 0.5f) else WarningAmber.copy(alpha = 0.5f)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text(desc, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
            if (granted) {
                Icon(Icons.Filled.CheckCircle, contentDescription = "Granted", tint = SignalCall)
            } else {
                OutlinedButton(onClick = onRequest, modifier = Modifier.height(48.dp)) {
                    Text("Grant", color = WarningAmber)
                }
            }
        }
    }
}

@Composable
fun AppSettingsScreen(
    batterySaver: Boolean,
    scanIntervalMs: Int,
    localOnlyPrivacy: Boolean,
    onSave: (Boolean, Int, Boolean) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    var saver by remember(batterySaver) { mutableStateOf(batterySaver) }
    var interval by remember(scanIntervalMs) { mutableIntStateOf(scanIntervalMs) }
    var localOnly by remember(localOnlyPrivacy) { mutableStateOf(localOnlyPrivacy) }

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar("App Settings", "Performance, battery & privacy controls", onBack)
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                GlassPanel {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Battery Saver Capture", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text("Throttles frame analysis to lower CPU & heat", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        Switch(checked = saver, onCheckedChange = { saver = it })
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("Scan Interval: ${interval / 1000.0}s per frame", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Slider(value = interval.toFloat(), onValueChange = { interval = it.toInt() }, valueRange = 1000f..8000f, colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan))
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Local-Only Default Privacy", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text("Never uploads full-screen captures automatically", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        Switch(checked = localOnly, onCheckedChange = { localOnly = it })
                    }
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = { onSave(saver, interval, localOnly) },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianBg),
                    ) {
                        Icon(Icons.Filled.BatterySaver, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save Preferences", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun SubscriptionScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar("Terminal Plans", "Transparent feature tiers", onBack)
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                GlassPanel(borderColor = ElectricCyan) {
                    StatusDotPill("CURRENT ACCESS", SignalCall)
                    Spacer(Modifier.height(8.dp))
                    Text("Core Terminal", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                    Text("Included • Full local scanner, 14 built-in strategies, manual builder, journal, risk guardrails, and Gemini AI analysis.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }
            item {
                GlassPanel(borderColor = GlassBorder) {
                    Text("Institutional Roadmap", style = MaterialTheme.typography.titleLarge, color = WarningAmber)
                    Spacer(Modifier.height(6.dp))
                    Text("Future optional integrations include verified exchange WebSocket data feeds, multi-chart desktop companion sync, and historical tick-level backtest archives.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }
            item { RiskDisclaimerBanner("No paid checkout is active in this build. Trade Intelligence AI never sells guaranteed trading profits.") }
        }
    }
}

@Composable
fun HelpSupportScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenTopBar("Help & Safety", "Voice commands & security commitments", onBack)
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                GlassPanel {
                    Text("Voice Command Cheat Sheet", style = MaterialTheme.typography.titleLarge, color = ElectricCyan)
                    Spacer(Modifier.height(6.dp))
                    listOf(
                        "Start scanner / Stop scanner",
                        "Scan current chart",
                        "Use one-minute strategy / Change expiry to one minute",
                        "Activate EMA strategy",
                        "Create my strategy",
                        "Explain this signal / Show analysis",
                    ).forEach { cmd -> Text("• $cmd", style = MaterialTheme.typography.bodySmall, color = TextPrimary, modifier = Modifier.padding(vertical = 2.dp)) }
                }
            }
            item {
                GlassPanel {
                    Text("Security & Privacy Promise", style = MaterialTheme.typography.titleLarge, color = SignalCall)
                    Spacer(Modifier.height(6.dp))
                    listOf(
                        "Explicit MediaProjection consent is required every capture session.",
                        "Persistent foreground notification includes an instant Stop control.",
                        "Never requests or stores broker passwords or API trading keys.",
                        "Data is strictly isolated to your authenticated Google UID in Firestore.",
                    ).forEach { item -> Text("• $item", style = MaterialTheme.typography.bodySmall, color = TextSecondary, modifier = Modifier.padding(vertical = 2.dp)) }
                }
            }
            item {
                RiskDisclaimerBanner("Trading binary options carries high risk of rapid capital loss. Always verify market data independently and never risk funds you cannot afford to lose.")
            }
        }
    }
}
