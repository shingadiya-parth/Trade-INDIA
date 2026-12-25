package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.outlined.CandlestickChart
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.auth.attemptAutoSignIn
import com.example.auth.signOutUser
import com.example.core.configureAppCheck
import com.example.data.FirestoreRepository
import com.example.data.PreferencesRepository
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.VoiceGender
import com.example.data.VoiceLanguage
import com.example.scanner.VoiceManager
import com.example.ui.TerminalViewModel
import com.example.ui.components.TerminalBackdrop
import com.example.ui.navigation.AppRoutes
import com.example.ui.screens.AiAnalysisScreen
import com.example.ui.screens.AppSettingsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChartRecognitionScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FloatingScannerScreen
import com.example.ui.screens.HelpSupportScreen
import com.example.ui.screens.LiveScannerScreen
import com.example.ui.screens.ManualStrategyBuilderScreen
import com.example.ui.screens.NotificationSettingsScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.PerformanceAnalyticsScreen
import com.example.ui.screens.PlatformDetectionScreen
import com.example.ui.screens.ProfileHubScreen
import com.example.ui.screens.RiskManagementScreen
import com.example.ui.screens.ScreenCapturePermissionsScreen
import com.example.ui.screens.SignalCenterScreen
import com.example.ui.screens.SignalHistoryScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.StrategyLibraryScreen
import com.example.ui.screens.SubscriptionScreen
import com.example.ui.screens.TradingJournalScreen
import com.example.ui.screens.VoiceStrategyBuilderScreen
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TradeIntelligenceTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

private data class BottomTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)

private val bottomTabs = listOf(
    BottomTab(AppRoutes.HOME, "Home", Icons.Filled.Home, Icons.Outlined.Home),
    BottomTab(AppRoutes.SCANNER, "Scanner", Icons.Filled.Radar, Icons.Outlined.Radar),
    BottomTab(AppRoutes.STRATEGIES, "Strategies", Icons.Filled.CandlestickChart, Icons.Outlined.CandlestickChart),
    BottomTab(AppRoutes.HISTORY, "History", Icons.Filled.History, Icons.Outlined.History),
    BottomTab(AppRoutes.PROFILE, "Profile", Icons.Filled.Person, Icons.Outlined.Person),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent BEFORE Compose UI, ViewModels, or Firebase calls.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            TradeIntelligenceTheme {
                TerminalAppRoot()
            }
        }
    }
}

@Composable
private fun TerminalAppRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefsRepo = remember(context) { PreferencesRepository(context.applicationContext) }
    val onboardingDone by prefsRepo.onboardingCompleted.collectAsStateWithLifecycle(initialValue = false)
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var showSplash by remember { mutableStateOf(true) }
    var forceOnboarding by remember { mutableStateOf(false) }
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                onUnauthenticated = {},
                scope = scope,
            )
        }
    }

    when {
        showSplash -> SplashScreen(onFinished = { showSplash = false })
        forceOnboarding || (currentUser == null && !onboardingDone) -> OnboardingScreen(
            onComplete = {
                forceOnboarding = false
                scope.launch { prefsRepo.setOnboardingCompleted(true) }
            }
        )
        currentUser == null -> AuthScreen(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser },
            onBackToOnboarding = { forceOnboarding = true },
        )
        else -> {
            val user = currentUser!!
            key(user.uid) {
                AuthenticatedTerminalHost(
                    userId = user.uid,
                    displayName = user.displayName ?: "Quant Trader",
                    email = user.email,
                    prefsRepo = prefsRepo,
                    onSignOut = {
                        signOutUser(credentialManager, scope) {
                            currentUser = null
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedTerminalHost(
    userId: String,
    displayName: String,
    email: String?,
    prefsRepo: PreferencesRepository,
    onSignOut: () -> Unit,
) {
    val context = LocalContext.current
    val vm: TerminalViewModel = viewModel(
        key = userId,
        factory = viewModelFactory {
            initializer {
                TerminalViewModel(
                    userId = userId,
                    displayName = displayName,
                    firestoreRepo = FirestoreRepository(context.applicationContext),
                    prefsRepo = prefsRepo,
                )
            }
        },
    )

    val voiceManager = remember(context) { VoiceManager(context.applicationContext) }
    DisposableEffect(voiceManager) {
        onDispose { voiceManager.release() }
    }

    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(vm) {
        vm.toastMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val scanner by vm.scannerSnapshot.collectAsStateWithLifecycle()
    val capturedFrame by vm.latestCapturedFrame.collectAsStateWithLifecycle()
    val chartBitmap by vm.selectedChartBitmap.collectAsStateWithLifecycle()
    val platform by vm.selectedPlatform.collectAsStateWithLifecycle()
    val asset by vm.selectedAsset.collectAsStateWithLifecycle()
    val marketType by vm.selectedMarketType.collectAsStateWithLifecycle()
    val timeframeSec by vm.selectedTimeframeSeconds.collectAsStateWithLifecycle()
    val countdownSec by vm.candleRemainingSeconds.collectAsStateWithLifecycle()
    val candles by vm.candles.collectAsStateWithLifecycle()
    val indicators by vm.indicators.collectAsStateWithLifecycle()
    val currentSignal by vm.currentSignal.collectAsStateWithLifecycle()
    val strategies by vm.strategiesState.collectAsStateWithLifecycle()
    val activeStrategy by vm.activeStrategy.collectAsStateWithLifecycle()
    val profileState by vm.profileState.collectAsStateWithLifecycle()
    val signalsState by vm.signalsState.collectAsStateWithLifecycle()
    val journalState by vm.journalState.collectAsStateWithLifecycle()
    val visionState by vm.visionState.collectAsStateWithLifecycle()
    val voiceDraftState by vm.voiceDraftState.collectAsStateWithLifecycle()
    val explainState by vm.explainState.collectAsStateWithLifecycle()
    val backtestResult by vm.backtestResult.collectAsStateWithLifecycle()
    val chartRegion by vm.chartRegion.collectAsStateWithLifecycle()
    val batterySaver by vm.batterySaverScan.collectAsStateWithLifecycle()
    val scanIntervalMs by vm.scanIntervalMs.collectAsStateWithLifecycle()
    val localOnlyPrivacy by vm.localOnlyPrivacy.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data
        ?: UserProfile(userId = userId, displayName = displayName)

    LaunchedEffect(profile.voiceLanguage, profile.voiceGender, profile.alertVolume, profile.voiceAlertsEnabled) {
        voiceManager.configure(
            language = VoiceLanguage.fromCode(profile.voiceLanguage),
            gender = VoiceGender.fromRaw(profile.voiceGender),
            volume = profile.alertVolume.toFloat(),
            enabled = profile.voiceAlertsEnabled,
        )
    }

    var lastSpokenSignalCount by remember { mutableStateOf(scanner.signalsCapturedCount) }
    LaunchedEffect(scanner.signalsCapturedCount) {
        val currentCount = scanner.signalsCapturedCount
        if (currentCount > lastSpokenSignalCount) {
            lastSpokenSignalCount = currentCount
            val dir = scanner.currentSignal
            val botActive = scanner.captureStatus != com.example.data.CaptureStatus.IDLE &&
                scanner.captureStatus != com.example.data.CaptureStatus.PERMISSION_REQUIRED
            if (botActive && profile.voiceAlertsEnabled && (dir == com.example.data.SignalDirection.CALL || dir == com.example.data.SignalDirection.PUT)) {
                val lang = VoiceLanguage.fromCode(profile.voiceLanguage)
                val tf = com.example.data.formatTimeframe(scanner.timeframeSeconds)
                val msg = when (lang) {
                    VoiceLanguage.ENGLISH -> "${dir.name} signal on ${scanner.currentAsset}, $tf. Candle stops at ${scanner.candleCloseTimeLabel}."
                    VoiceLanguage.HINDI -> "${scanner.currentAsset} $tf चार्ट पर ${dir.name} सिग्नल। कैंडल ${scanner.candleCloseTimeLabel} पर बंद होगी।"
                    VoiceLanguage.GUJARATI -> "${scanner.currentAsset} $tf ચાર્ટ પર ${dir.name} સિગ્નલ. કેન્ડલ ${scanner.candleCloseTimeLabel} પર બંધ થશે."
                }
                voiceManager.speakAlert(msg)
            }
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination
    val topTabRoutes = remember { bottomTabs.map { it.route }.toSet() }
    val showBottomBar = currentDest?.route in topTabRoutes

    fun navigateTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    TerminalBackdrop {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianBg,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (showBottomBar) {
                    NavigationBar(
                        containerColor = NavyDeep,
                        tonalElevation = 0.dp,
                    ) {
                        bottomTabs.forEach { tab ->
                            val selected = currentDest?.hierarchy?.any { it.route == tab.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                },
                                modifier = Modifier.testTag("tab_${tab.route}"),
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = CyanContainer,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary,
                                ),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                NavHost(navController = navController, startDestination = AppRoutes.HOME) {
                    composable(AppRoutes.HOME) {
                        DashboardScreen(
                            scanner = scanner,
                            selectedPlatform = platform,
                            selectedAsset = asset,
                            selectedTimeframeSeconds = timeframeSec,
                            countdownSeconds = countdownSec,
                            activeStrategy = activeStrategy,
                            currentSignal = currentSignal,
                            indicators = indicators,
                            candles = candles,
                            onRefreshAnalysis = vm::refreshAnalysis,
                            onSaveSignal = vm::saveCurrentSignalToHistory,
                            onOpenScanner = { navigateTab(AppRoutes.SCANNER) },
                            onOpenFloating = { navController.navigate(AppRoutes.FLOATING_SCANNER) },
                            onOpenAnalysis = { navController.navigate(AppRoutes.AI_ANALYSIS) },
                            onOpenSignalCenter = { navController.navigate(AppRoutes.SIGNAL_CENTER) },
                            onOpenVoice = { navController.navigate(AppRoutes.VOICE_STRATEGY) },
                            onOpenRisk = { navController.navigate(AppRoutes.RISK_MANAGEMENT) },
                            onOpenSettings = { navController.navigate(AppRoutes.APP_SETTINGS) },
                            onOpenPlatforms = { navController.navigate(AppRoutes.PLATFORM_DETECTION) },
                        )
                    }
                    composable(AppRoutes.SCANNER) {
                        LiveScannerScreen(
                            scanner = scanner,
                            selectedPlatform = platform,
                            selectedAsset = asset,
                            selectedMarketType = marketType,
                            selectedTimeframeSeconds = timeframeSec,
                            capturedFrame = capturedFrame,
                            selectedChartBitmap = chartBitmap,
                            visionState = visionState,
                            onSelectAsset = { vm.selectAsset(it) },
                            onSelectMarketType = vm::selectMarketType,
                            onSelectTimeframe = vm::selectTimeframe,
                            onAnalyzeBitmap = { vm.analyzeChartBitmap(it) },
                            onOpenFloating = { navController.navigate(AppRoutes.FLOATING_SCANNER) },
                            onOpenPlatforms = { navController.navigate(AppRoutes.PLATFORM_DETECTION) },
                            onOpenChartRecognition = { navController.navigate(AppRoutes.CHART_RECOGNITION) },
                            onOpenAiAnalysis = { navController.navigate(AppRoutes.AI_ANALYSIS) },
                            onToast = vm::emitToast,
                        )
                    }
                    composable(AppRoutes.STRATEGIES) {
                        StrategyLibraryScreen(
                            strategies = strategies,
                            activeStrategyId = activeStrategy.id,
                            backtestResult = backtestResult,
                            onSelectStrategy = vm::selectStrategy,
                            onToggleEnabled = vm::toggleStrategyEnabled,
                            onRunBacktest = vm::runBacktest,
                            onDismissBacktest = vm::clearBacktestResult,
                            onDeleteStrategy = vm::deleteStrategy,
                            onOpenManualBuilder = { navController.navigate(AppRoutes.STRATEGY_BUILDER) },
                            onOpenVoiceBuilder = { navController.navigate(AppRoutes.VOICE_STRATEGY) },
                        )
                    }
                    composable(AppRoutes.HISTORY) {
                        SignalHistoryScreen(
                            signalsState = signalsState,
                            onMarkOutcome = vm::markSignalOutcome,
                            onDeleteSignal = vm::deleteSignal,
                            onOpenAnalytics = { navController.navigate(AppRoutes.ANALYTICS) },
                            onOpenJournal = { navController.navigate(AppRoutes.TRADING_JOURNAL) },
                        )
                    }
                    composable(AppRoutes.PROFILE) {
                        ProfileHubScreen(
                            displayName = profile.displayName.ifBlank { displayName },
                            email = email,
                            profile = profile,
                            onOpenVoiceSettings = { navController.navigate(AppRoutes.VOICE_SETTINGS) },
                            onOpenPermissions = { navController.navigate(AppRoutes.PERMISSIONS) },
                            onOpenAppSettings = { navController.navigate(AppRoutes.APP_SETTINGS) },
                            onOpenRisk = { navController.navigate(AppRoutes.RISK_MANAGEMENT) },
                            onOpenSubscription = { navController.navigate(AppRoutes.SUBSCRIPTION) },
                            onOpenHelp = { navController.navigate(AppRoutes.HELP_SUPPORT) },
                            onSignOut = onSignOut,
                        )
                    }
                    composable(AppRoutes.FLOATING_SCANNER) {
                        FloatingScannerScreen(
                            scanner = scanner,
                            countdownSeconds = countdownSec,
                            onBack = { navController.popBackStack() },
                            onToast = vm::emitToast,
                        )
                    }
                    composable(AppRoutes.PLATFORM_DETECTION) {
                        PlatformDetectionScreen(
                            selectedPlatform = platform,
                            onSelectPlatform = {
                                vm.selectPlatform(it)
                                navController.popBackStack()
                            },
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(AppRoutes.CHART_RECOGNITION) {
                        ChartRecognitionScreen(
                            candles = candles,
                            indicators = indicators,
                            region = chartRegion,
                            onSaveRegion = vm::saveChartRegion,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(AppRoutes.AI_ANALYSIS) {
                        AiAnalysisScreen(
                            signal = currentSignal,
                            indicators = indicators,
                            candles = candles,
                            explainState = explainState,
                            onExplainSignal = vm::explainCurrentSignal,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(AppRoutes.SIGNAL_CENTER) {
                        SignalCenterScreen(
                            currentSignal = currentSignal,
                            historyState = signalsState,
                            onSaveCurrent = vm::saveCurrentSignalToHistory,
                            onMarkOutcome = vm::markSignalOutcome,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(AppRoutes.STRATEGY_BUILDER) {
                        ManualStrategyBuilderScreen(
                            onSave = { vm.saveStrategy(it, activateAfterSave = true) },
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(AppRoutes.VOICE_STRATEGY) {
                        VoiceStrategyBuilderScreen(
                            voiceManager = voiceManager,
                            voiceDraftState = voiceDraftState,
                            onParsePrompt = vm::parseVoiceStrategy,
                            onConfirmSaveDraft = vm::saveVoiceDraft,
                            onClearDraft = vm::clearVoiceDraft,
                            onBack = { navController.popBackStack() },
                            onToast = vm::emitToast,
                        )
                    }
                    composable(AppRoutes.ANALYTICS) {
                        PerformanceAnalyticsScreen(
                            signalsState = signalsState,
                            journalState = journalState,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(AppRoutes.RISK_MANAGEMENT) {
                        RiskManagementScreen(
                            profile = profile,
                            signalsState = signalsState,
                            onSaveLimits = vm::updateRiskSettings,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(AppRoutes.TRADING_JOURNAL) {
                        TradingJournalScreen(
                            journalState = journalState,
                            defaultPlatform = platform,
                            defaultAsset = asset,
                            defaultStrategy = activeStrategy.name,
                            onAddEntry = vm::addJournalEntry,
                            onDeleteEntry = vm::deleteJournalEntry,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(AppRoutes.VOICE_SETTINGS) {
                        NotificationSettingsScreen(
                            profile = profile,
                            voiceManager = voiceManager,
                            onSave = vm::updateVoiceSettings,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(AppRoutes.PERMISSIONS) {
                        ScreenCapturePermissionsScreen(onBack = { navController.popBackStack() })
                    }
                    composable(AppRoutes.APP_SETTINGS) {
                        AppSettingsScreen(
                            batterySaver = batterySaver,
                            scanIntervalMs = scanIntervalMs,
                            localOnlyPrivacy = localOnlyPrivacy,
                            onSave = vm::updateAppSettings,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(AppRoutes.SUBSCRIPTION) {
                        SubscriptionScreen(onBack = { navController.popBackStack() })
                    }
                    composable(AppRoutes.HELP_SUPPORT) {
                        HelpSupportScreen(onBack = { navController.popBackStack() })
                    }
                }
            }
        }
    }
}
