package com.example.ui

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.userFriendlyFirestoreMessage
import com.example.data.ActiveTradeLock
import com.example.data.AiChartVisionResult
import com.example.data.BacktestResult
import com.example.data.BuiltInStrategies
import com.example.data.CandleBar
import com.example.data.CaptureStatus
import com.example.data.CapturedSignalMini
import com.example.data.ChartRegionRect
import com.example.data.DataSourceType
import com.example.data.FirestoreRepository
import com.example.data.IndicatorSnapshot
import com.example.data.JournalEntry
import com.example.data.MarketType
import com.example.data.PreferencesRepository
import com.example.data.ScannerRuntimeSnapshot
import com.example.data.SignalDirection
import com.example.data.SignalRecord
import com.example.data.SignalStatus
import com.example.data.StrategyCategory
import com.example.data.TradePhase
import com.example.data.TradingStrategy
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.VoiceGender
import com.example.data.VoiceLanguage
import com.example.data.VoiceStrategyDraft
import com.example.data.formatTimeframe
import com.example.engine.GeminiAiRepository
import com.example.engine.TechnicalAnalysisEngine
import com.example.scanner.ScannerCommand
import com.example.scanner.ScannerStateBus
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class TerminalViewModel(
    private val userId: String,
    private val displayName: String,
    private val firestoreRepo: FirestoreRepository,
    private val prefsRepo: PreferencesRepository,
    private val aiRepo: GeminiAiRepository = GeminiAiRepository(),
) : ViewModel() {

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

    val scannerSnapshot: StateFlow<ScannerRuntimeSnapshot> = ScannerStateBus.snapshot
    val latestCapturedFrame: StateFlow<Bitmap?> = ScannerStateBus.latestFrame

    val chartRegion: StateFlow<ChartRegionRect> = prefsRepo.chartRegion
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ChartRegionRect())

    val batterySaverScan: StateFlow<Boolean> = prefsRepo.batterySaverScan
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val scanIntervalMs: StateFlow<Int> = prefsRepo.scanIntervalMs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 2000)

    val localOnlyPrivacy: StateFlow<Boolean> = prefsRepo.localOnlyPrivacy
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val profileState: StateFlow<UiState<UserProfile>> = firestoreRepo.observeProfile(userId)
        .map<UserProfile?, UiState<UserProfile>> { profile ->
            UiState.Success(profile ?: UserProfile(userId = userId, displayName = displayName))
        }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(UiState.Error(userFriendlyFirestoreMessage(error, "Unable to load profile.")))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState.Loading)

    private val cloudStrategiesFlow = firestoreRepo.observeStrategies(userId)
        .map<List<TradingStrategy>, List<TradingStrategy>> { it }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(emptyList())
        }

    val strategiesState: StateFlow<List<TradingStrategy>> = cloudStrategiesFlow
        .map { cloud ->
            val defaults = BuiltInStrategies.defaults(userId)
            val byId = LinkedHashMap<String, TradingStrategy>()
            defaults.forEach { byId[it.id] = it }
            cloud.forEach { byId[it.id] = it }
            byId.values.toList()
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BuiltInStrategies.defaults(userId))

    val signalsState: StateFlow<UiState<List<SignalRecord>>> = firestoreRepo.observeSignals(userId)
        .map<List<SignalRecord>, UiState<List<SignalRecord>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(UiState.Error(userFriendlyFirestoreMessage(error, "Unable to load signal history.")))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState.Loading)

    val journalState: StateFlow<UiState<List<JournalEntry>>> = firestoreRepo.observeJournal(userId)
        .map<List<JournalEntry>, UiState<List<JournalEntry>>> { UiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(UiState.Error(userFriendlyFirestoreMessage(error, "Unable to load trading journal.")))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState.Loading)

    // Active market workspace state
    private val _selectedPlatform = MutableStateFlow("Pocket Option")
    val selectedPlatform: StateFlow<String> = _selectedPlatform.asStateFlow()

    private val _selectedAsset = MutableStateFlow("EUR/USD")
    val selectedAsset: StateFlow<String> = _selectedAsset.asStateFlow()

    private val _selectedMarketType = MutableStateFlow(MarketType.REGULAR)
    val selectedMarketType: StateFlow<MarketType> = _selectedMarketType.asStateFlow()

    private val _selectedTimeframeSeconds = MutableStateFlow(60)
    val selectedTimeframeSeconds: StateFlow<Int> = _selectedTimeframeSeconds.asStateFlow()

    private val _activeStrategyId = MutableStateFlow(BuiltInStrategies.AUTO_AI_ID)
    val activeStrategyId: StateFlow<String> = _activeStrategyId.asStateFlow()

    private val _candles = MutableStateFlow(TechnicalAnalysisEngine.generateSampleSeries("EUR/USD", 60))
    val candles: StateFlow<List<CandleBar>> = _candles.asStateFlow()

    private val _indicators = MutableStateFlow(TechnicalAnalysisEngine.analyze(_candles.value))
    val indicators: StateFlow<IndicatorSnapshot> = _indicators.asStateFlow()

    private val _currentSignal = MutableStateFlow(
        TechnicalAnalysisEngine.evaluateStrategy(
            _candles.value,
            BuiltInStrategies.defaults(userId).first(),
            "Pocket Option",
            "EUR/USD",
            MarketType.REGULAR,
        )
    )
    val currentSignal: StateFlow<SignalRecord> = _currentSignal.asStateFlow()

    private val _candleRemainingSeconds = MutableStateFlow(0)
    val candleRemainingSeconds: StateFlow<Int> = _candleRemainingSeconds.asStateFlow()

    // AI Vision, Voice Strategy & Explanation states
    private val _visionState = MutableStateFlow<UiState<AiChartVisionResult>>(UiState.Idle)
    val visionState: StateFlow<UiState<AiChartVisionResult>> = _visionState.asStateFlow()

    private val _selectedChartBitmap = MutableStateFlow<Bitmap?>(null)
    val selectedChartBitmap: StateFlow<Bitmap?> = _selectedChartBitmap.asStateFlow()

    private val _voiceDraftState = MutableStateFlow<UiState<VoiceStrategyDraft>>(UiState.Idle)
    val voiceDraftState: StateFlow<UiState<VoiceStrategyDraft>> = _voiceDraftState.asStateFlow()

    private val _explainState = MutableStateFlow<UiState<String>>(UiState.Idle)
    val explainState: StateFlow<UiState<String>> = _explainState.asStateFlow()

    private val _backtestResult = MutableStateFlow<Pair<String, BacktestResult>?>(null)
    val backtestResult: StateFlow<Pair<String, BacktestResult>?> = _backtestResult.asStateFlow()

    val activeStrategy: StateFlow<TradingStrategy> = combine(strategiesState, activeStrategyId) { list, id ->
        list.firstOrNull { it.id == id } ?: list.first()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BuiltInStrategies.defaults(userId).first())

    private var profileSeeded = false
    private var lastAutoAiScanMs = 0L
    private var aiScanInFlight = false
    private var scanGeneration = 0L
    private var activeAiScanJob: Job? = null
    private var switchDebounceJob: Job? = null
    private var activeVerifyJob: Job? = null
    private var activeTradeLock: ActiveTradeLock? = null
    private val recentLessons = mutableListOf<String>()
    private var lastAutoSavedKey = ""
    private var lastAutoSavedAtMs = 0L

    init {
        viewModelScope.launch {
            firestoreRepo.ensureProfile(displayName)
                .onSuccess { profileSeeded = true }
                .onFailure { _toastMessage.tryEmit("Profile sync pending: ${it.localizedMessage ?: "offline"}") }
        }

        // Seed past captured count / last 2 mini-signals + recent loss/win lessons from Firestore
        viewModelScope.launch {
            signalsState.collect { st ->
                if (st is UiState.Success && st.data.isNotEmpty()) {
                    if (ScannerStateBus.snapshot.value.recentSignals.isEmpty()) {
                        val minis = st.data.take(2).map { sig ->
                            CapturedSignalMini(
                                asset = sig.asset,
                                direction = sig.directionEnum(),
                                timeframeLabel = formatTimeframe(sig.timeframeSeconds),
                                timeLabel = sig.createdAt?.toDate()?.let { ScannerStateBus.formatClock(it.time) } ?: "--:--:--",
                                platform = sig.platform,
                                outcomeStatus = if (sig.statusEnum() in listOf(SignalStatus.WON, SignalStatus.LOST)) sig.status else "",
                                outcomeReason = sig.notes.take(65),
                                strategyTag = sig.strategyName.take(24),
                            )
                        }
                        val totalCaptured = st.data.count {
                            it.directionEnum() == SignalDirection.CALL || it.directionEnum() == SignalDirection.PUT
                        }
                        ScannerStateBus.seedRecentSignals(minis, totalCaptured)
                    }
                    // Refresh compact self-learning memory from recent settled trades
                    val loadedLessons = st.data
                        .filter { it.statusEnum() in listOf(SignalStatus.WON, SignalStatus.LOST) && it.notes.isNotBlank() }
                        .take(4)
                        .map { "${it.asset} ${it.direction} ${it.status}: ${it.notes.take(75)}" }
                    if (loadedLessons.isNotEmpty()) {
                        recentLessons.clear()
                        recentLessons.addAll(loadedLessons)
                    }
                }
            }
        }

        // UTC-aligned countdown + stop/expiry clocks + trade-lock expiry auto-verification
        viewModelScope.launch {
            while (true) {
                val snap = ScannerStateBus.snapshot.value
                val botRunning = snap.captureStatus == CaptureStatus.CAPTURING ||
                    snap.captureStatus == CaptureStatus.ANALYZING ||
                    snap.captureStatus == CaptureStatus.PAUSED
                if (botRunning) {
                    val tf = (if (snap.timeframeSeconds > 0) snap.timeframeSeconds else _selectedTimeframeSeconds.value).coerceAtLeast(5)
                    val exp = if (activeStrategy.value.id == BuiltInStrategies.AUTO_AI_ID) tf else activeStrategy.value.expirySeconds.coerceAtLeast(tf)
                    val nowMs = System.currentTimeMillis()
                    val nowSec = nowMs / 1000L
                    val remaining = (tf - (nowSec % tf)).toInt().coerceIn(1, tf)
                    val candleCloseMs = nowMs + remaining * 1000L
                    val expiryMs = candleCloseMs + exp * 1000L
                    _candleRemainingSeconds.value = remaining
                    ScannerStateBus.updateMarketState(
                        timeframeSeconds = tf,
                        expirySeconds = exp,
                        countdownSeconds = remaining,
                        candleCloseTimeLabel = ScannerStateBus.formatClock(candleCloseMs),
                        candleExpiryTimeLabel = ScannerStateBus.formatClock(expiryMs),
                    )
                    // Monitor active trade lock until expiry completes, then verify outcome automatically
                    val lock = activeTradeLock
                    if (lock != null && activeVerifyJob == null) {
                        val lockRem = ((lock.expiryTimestampMs - nowMs) / 1000L).toInt()
                        if (lockRem > 0) {
                            ScannerStateBus.setTradeLockState(
                                phase = TradePhase.LOCKED,
                                direction = lock.direction,
                                remainingSeconds = lockRem,
                                strategyUsed = lock.strategyUsed,
                                note = "Locked ${lock.direction.name} • ${lockRem}s",
                            )
                        } else {
                            // Signal candle/expiry finished — audit actual GREEN/RED outcome from live chart!
                            verifyCompletedTrade(lock)
                        }
                    } else if (lock == null && snap.tradePhase == TradePhase.IDLE) {
                        ScannerStateBus.setTradeLockState(TradePhase.SCANNING)
                    }
                } else {
                    _candleRemainingSeconds.value = 0
                }
                delay(1000L)
            }
        }

        // Fast visual chart-switch detection + low-latency auto AI vision loop
        viewModelScope.launch {
            ScannerStateBus.frameEvents.collect { event ->
                val status = ScannerStateBus.snapshot.value.captureStatus
                if (status == CaptureStatus.PAUSED || status == CaptureStatus.IDLE || status == CaptureStatus.PERMISSION_REQUIRED) {
                    return@collect
                }
                val now = System.currentTimeMillis()
                if (event.significantChange) {
                    ScannerStateBus.markChartSwitching()
                    scanGeneration++
                    activeAiScanJob?.cancel()
                    aiScanInFlight = false
                    switchDebounceJob?.cancel()
                    switchDebounceJob = viewModelScope.launch {
                        delay(350L)
                        lastAutoAiScanMs = System.currentTimeMillis()
                        analyzeChartBitmap(event.bitmap, fastAuto = true)
                    }
                } else {
                    val minGap = scanIntervalMs.value.coerceIn(2500, 5000).toLong()
                    if (!aiScanInFlight && activeVerifyJob == null && (now - lastAutoAiScanMs >= minGap)) {
                        lastAutoAiScanMs = now
                        analyzeChartBitmap(event.bitmap, fastAuto = true)
                    }
                }
            }
        }

        // Listen to commands emitted from FloatingScannerService / ScreenScanService
        viewModelScope.launch {
            ScannerStateBus.commands.collect { cmd ->
                when (cmd) {
                    ScannerCommand.ScanNowRequested -> {
                        val latest = ScannerStateBus.latestFrame.value
                        if (latest != null) {
                            scanGeneration++
                            activeAiScanJob?.cancel()
                            aiScanInFlight = false
                            lastAutoAiScanMs = System.currentTimeMillis()
                            analyzeChartBitmap(latest, fastAuto = true)
                        } else {
                            ScannerStateBus.updateStatus(CaptureStatus.IDLE, "Start capture first")
                        }
                    }
                    ScannerCommand.StopRequested -> {
                        scanGeneration++
                        activeAiScanJob?.cancel()
                        switchDebounceJob?.cancel()
                        activeVerifyJob?.cancel()
                        activeVerifyJob = null
                        activeTradeLock = null
                        aiScanInFlight = false
                        _candleRemainingSeconds.value = 0
                        ScannerStateBus.resetToIdle()
                    }
                    ScannerCommand.PauseRequested -> {
                        scanGeneration++
                        activeAiScanJob?.cancel()
                        switchDebounceJob?.cancel()
                        aiScanInFlight = false
                        ScannerStateBus.updateStatus(CaptureStatus.PAUSED)
                    }
                    ScannerCommand.ResumeRequested -> ScannerStateBus.updateStatus(CaptureStatus.CAPTURING)
                    else -> {}
                }
            }
        }
    }

    fun selectPlatform(platform: String) {
        _selectedPlatform.value = platform
        refreshAnalysis()
        viewModelScope.launch {
            if (profileSeeded) {
                firestoreRepo.updateProfileFields(mapOf("selectedPlatform" to platform))
            }
        }
    }

    fun selectAsset(asset: String, marketType: MarketType = _selectedMarketType.value) {
        _selectedAsset.value = asset
        _selectedMarketType.value = marketType
        reloadSeries()
    }

    fun selectMarketType(marketType: MarketType) {
        _selectedMarketType.value = marketType
        refreshAnalysis()
    }

    fun selectTimeframe(seconds: Int) {
        _selectedTimeframeSeconds.value = seconds.coerceIn(5, 3600)
        reloadSeries()
        viewModelScope.launch {
            if (profileSeeded) {
                firestoreRepo.updateProfileFields(mapOf("selectedTimeframeSeconds" to seconds))
            }
        }
    }

    fun selectStrategy(strategyId: String) {
        _activeStrategyId.value = strategyId
        refreshAnalysis()
        viewModelScope.launch {
            if (profileSeeded) {
                firestoreRepo.updateProfileFields(mapOf("activeStrategyId" to strategyId))
            }
        }
        _toastMessage.tryEmit("Active strategy updated.")
    }

    private fun reloadSeries() {
        val series = TechnicalAnalysisEngine.generateSampleSeries(_selectedAsset.value, _selectedTimeframeSeconds.value)
        _candles.value = series
        _indicators.value = TechnicalAnalysisEngine.analyze(series)
        refreshAnalysis()
    }

    fun refreshAnalysis() {
        val strat = activeStrategy.value.copy(timeframeSeconds = _selectedTimeframeSeconds.value)
        val snap = TechnicalAnalysisEngine.analyze(_candles.value)
        _indicators.value = snap
        _currentSignal.value = TechnicalAnalysisEngine.evaluateStrategy(
            candles = _candles.value,
            strategy = strat,
            platform = _selectedPlatform.value,
            asset = _selectedAsset.value,
            marketType = _selectedMarketType.value,
        )
    }

    private fun verifyCompletedTrade(lock: ActiveTradeLock) {
        ScannerStateBus.setTradeLockState(
            phase = TradePhase.VERIFYING,
            direction = lock.direction,
            remainingSeconds = 0,
            strategyUsed = lock.strategyUsed,
            note = "Checking ${lock.direction.name} result...",
        )
        val bitmap = ScannerStateBus.latestFrame.value ?: _selectedChartBitmap.value
        activeVerifyJob = viewModelScope.launch {
            try {
                if (bitmap != null) {
                    val result = aiRepo.verifyTradeOutcome(
                        bitmap = bitmap,
                        expectedDirection = lock.direction,
                        asset = lock.asset,
                        timeframeSeconds = lock.timeframeSeconds,
                        strategyUsed = lock.strategyUsed,
                        entryPattern = lock.entryPattern,
                        prevCandleSummary = lock.prevCandleSummary,
                    )
                    result.onSuccess { review ->
                        val label = when (review.outcome) {
                            SignalStatus.WON -> "WIN"
                            SignalStatus.LOST -> "LOSS"
                            else -> "DRAW"
                        }
                        val reason = review.failureReason.ifBlank { review.candleStrength.ifBlank { review.candleColor } }
                        val richNotes = buildString {
                            append("AUTO ").append(label)
                            append(" | Candle: ").append(review.candleColor)
                            if (review.candleStrength.isNotBlank()) append(" (").append(review.candleStrength).append(")")
                            if (reason.isNotBlank()) append(" | Why: ").append(reason)
                            if (review.prevCandleSummary.isNotBlank()) append(" | Prev: ").append(review.prevCandleSummary)
                            if (review.nextCandleSummary.isNotBlank()) append(" | Next: ").append(review.nextCandleSummary)
                            if (review.strategyNote.isNotBlank()) append(" | Strategy: ").append(review.strategyNote)
                        }.take(495)
                        lock.firestoreSignalId?.let { docId ->
                            firestoreRepo.updateSignalOutcome(docId, review.outcome, richNotes)
                        }
                        recentLessons.add(0, "${lock.asset} ${lock.direction.name} $label: $reason")
                        if (recentLessons.size > 5) recentLessons.removeAt(recentLessons.lastIndex)
                        ScannerStateBus.recordOutcomeFeedback(label, reason, review.nextCandleSummary)
                    }.onFailure {
                        ScannerStateBus.recordOutcomeFeedback("EXPIRED", "Could not verify candle visually")
                    }
                } else {
                    ScannerStateBus.recordOutcomeFeedback("EXPIRED", "No post-expiry frame captured")
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                activeTradeLock = null
                activeVerifyJob = null
            }
        }
    }

    fun analyzeChartBitmap(bitmap: Bitmap, fastAuto: Boolean = false) {
        if (aiScanInFlight && !fastAuto) return
        if (fastAuto) {
            activeAiScanJob?.cancel()
        }
        val myGeneration = ++scanGeneration
        aiScanInFlight = true
        _selectedChartBitmap.value = bitmap
        _visionState.value = UiState.Loading
        val isLocked = activeTradeLock != null
        val isAutoMode = activeStrategy.value.id == BuiltInStrategies.AUTO_AI_ID
        ScannerStateBus.updateStatus(
            CaptureStatus.ANALYZING,
            when {
                isLocked -> "Tracking active trade..."
                fastAuto -> "Fast reading chart..."
                else -> "Reading chart..."
            },
        )
        activeAiScanJob = viewModelScope.launch {
            try {
                val snap = ScannerStateBus.snapshot.value
                val result = aiRepo.analyzeChartImage(
                    bitmap = bitmap,
                    platformHint = if (snap.chartDetected) snap.detectedPlatform else "",
                    assetHint = if (snap.chartDetected) snap.currentAsset else "",
                    timeframeSeconds = if (snap.timeframeSeconds > 0) snap.timeframeSeconds else _selectedTimeframeSeconds.value,
                    activeStrategyName = activeStrategy.value.name,
                    fastMode = fastAuto,
                    autoStrategyMode = isAutoMode,
                    recentLessons = recentLessons.toList(),
                )
                if (myGeneration != scanGeneration) return@launch
                ScannerStateBus.finishAnalysis()
                result.onSuccess { vision ->
                    _visionState.value = UiState.Success(vision)
                    val detectedPlatform = if (vision.detectedPlatform.isNotBlank() && !vision.detectedPlatform.equals("Unknown", true)) {
                        vision.detectedPlatform
                    } else if (snap.chartDetected) snap.detectedPlatform else "Unknown"
                    val detectedAsset = if (vision.assetPair.isNotBlank() && !vision.assetPair.equals("Unknown", true)) {
                        vision.assetPair
                    } else if (snap.chartDetected) snap.currentAsset else "Unknown"
                    val detectedTf = if (vision.timeframeSeconds in listOf(5, 15, 30, 60, 300, 900, 1800, 3600)) {
                        vision.timeframeSeconds
                    } else if (snap.timeframeSeconds > 0) snap.timeframeSeconds else _selectedTimeframeSeconds.value
                    val detectedMarket = when (vision.marketType.uppercase()) {
                        "OTC" -> MarketType.OTC
                        "REGULAR" -> MarketType.REGULAR
                        else -> _selectedMarketType.value
                    }

                    if (!detectedPlatform.equals("Unknown", true)) _selectedPlatform.value = detectedPlatform
                    if (!detectedAsset.equals("Unknown", true)) _selectedAsset.value = detectedAsset
                    _selectedMarketType.value = detectedMarket
                    _selectedTimeframeSeconds.value = detectedTf

                    val nowMs = System.currentTimeMillis()
                    val remaining = if (vision.candleRemainingSeconds in 1..detectedTf) {
                        vision.candleRemainingSeconds
                    } else {
                        (detectedTf - ((nowMs / 1000L) % detectedTf)).toInt().coerceIn(1, detectedTf)
                    }
                    _candleRemainingSeconds.value = remaining
                    val closeMs = nowMs + remaining * 1000L
                    val effectiveExp = if (isAutoMode) detectedTf else activeStrategy.value.expirySeconds.coerceAtLeast(detectedTf)
                    val expiryMs = closeMs + effectiveExp * 1000L
                    val closeLabel = ScannerStateBus.formatClock(closeMs)
                    val expiryLabel = if (vision.expiryVisibleLabel.contains(":")) vision.expiryVisibleLabel else ScannerStateBus.formatClock(expiryMs)
                    val strategyTag = if (isAutoMode && vision.selectedAutoStrategy.isNotBlank()) {
                        "Auto: ${vision.selectedAutoStrategy}"
                    } else {
                        activeStrategy.value.name
                    }

                    // Enforce ONE SIGNAL AT A TIME: if a trade is already active, keep updating chart info but DO NOT issue a new signal!
                    val currentlyLocked = activeTradeLock != null
                    val effectiveDirection = if (currentlyLocked) activeTradeLock!!.direction else vision.suggestedDirection
                    val patternName = vision.detectedPatterns.firstOrNull() ?: vision.currentCandleSummary.ifBlank { "Live Candle" }

                    val signalRecord = SignalRecord(
                        userId = userId,
                        platform = detectedPlatform,
                        asset = detectedAsset,
                        marketType = detectedMarket.name,
                        timeframeSeconds = detectedTf,
                        expirySeconds = effectiveExp,
                        direction = effectiveDirection.name,
                        strategyId = activeStrategy.value.id,
                        strategyName = strategyTag.take(80),
                        confidenceScore = 0.0,
                        confidenceSource = vision.confidenceNote.take(120),
                        entryWindowLabel = "Stop $closeLabel",
                        reasons = (vision.reasons + listOfNotNull(
                            vision.previousCandleSummary.takeIf { it.isNotBlank() }?.let { "Prev: $it" },
                            vision.nextCandleBias.takeIf { it.isNotBlank() }?.let { "Next: $it" },
                        )).take(8),
                        candlePattern = patternName.take(80),
                        status = if (effectiveDirection == SignalDirection.WAIT) SignalStatus.SKIPPED.name else SignalStatus.ACTIVE.name,
                        dataSourceType = DataSourceType.AI_SCREEN_VISION.name,
                        notes = buildString {
                            append("Auto-read ").append(ScannerStateBus.formatClock(nowMs))
                            if (vision.previousCandleSummary.isNotBlank()) append(" | Prev: ").append(vision.previousCandleSummary)
                            if (vision.currentCandleSummary.isNotBlank()) append(" | Cur: ").append(vision.currentCandleSummary)
                            if (vision.nextCandleBias.isNotBlank()) append(" | Next: ").append(vision.nextCandleBias)
                        }.take(495),
                    )
                    if (!currentlyLocked) {
                        _currentSignal.value = signalRecord
                    }
                    ScannerStateBus.recordVisionResult(
                        platform = detectedPlatform,
                        platformConfidence = vision.platformConfidence,
                        asset = detectedAsset,
                        marketType = detectedMarket,
                        timeframeSeconds = detectedTf,
                        signal = effectiveDirection,
                        closeTimeLabel = closeLabel,
                        expiryTimeLabel = expiryLabel,
                        note = if (currentlyLocked) "Locked • Monitoring" else "AI Read OK",
                        strategyTag = strategyTag,
                        prevCandleLabel = vision.previousCandleSummary,
                        nextCandleBiasLabel = vision.nextCandleBias,
                        addToRecent = !currentlyLocked,
                    )

                    // Only lock & record a NEW trade when no previous trade is running
                    if (!currentlyLocked && (vision.suggestedDirection == SignalDirection.CALL || vision.suggestedDirection == SignalDirection.PUT)) {
                        val saveKey = "${detectedAsset}|${vision.suggestedDirection.name}|${detectedTf}"
                        val dedupeWindowMs = (detectedTf.coerceAtLeast(30) * 1000L)
                        var createdDocId: String? = null
                        if (saveKey != lastAutoSavedKey || (nowMs - lastAutoSavedAtMs) >= dedupeWindowMs) {
                            lastAutoSavedKey = saveKey
                            lastAutoSavedAtMs = nowMs
                            createdDocId = firestoreRepo.recordSignal(signalRecord).getOrNull()
                        }
                        // Lock until this signal's candle completes so we can verify WIN/LOSS before issuing another!
                        activeTradeLock = ActiveTradeLock(
                            firestoreSignalId = createdDocId,
                            direction = vision.suggestedDirection,
                            asset = detectedAsset,
                            platform = detectedPlatform,
                            timeframeSeconds = detectedTf,
                            expirySeconds = effectiveExp,
                            entryTimestampMs = nowMs,
                            expiryTimestampMs = nowMs + ((remaining + 2).coerceAtLeast(10) * 1000L),
                            strategyUsed = strategyTag,
                            entryPattern = patternName,
                            prevCandleSummary = vision.previousCandleSummary,
                        )
                        ScannerStateBus.setTradeLockState(
                            phase = TradePhase.LOCKED,
                            direction = vision.suggestedDirection,
                            remainingSeconds = remaining + 2,
                            strategyUsed = strategyTag,
                            note = "Locked ${vision.suggestedDirection.name} • wait expiry",
                        )
                    }
                }.onFailure { err ->
                    val msg = err.localizedMessage ?: "AI read failed"
                    _visionState.value = UiState.Error(msg)
                    ScannerStateBus.recordScanError(msg)
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                if (myGeneration == scanGeneration) {
                    aiScanInFlight = false
                }
            }
        }
    }

    fun explainCurrentSignal() {
        _explainState.value = UiState.Loading
        viewModelScope.launch {
            try {
                aiRepo.explainSignalStream(_currentSignal.value, _indicators.value)
                    .collect { partial ->
                        _explainState.value = UiState.Success(partial)
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _explainState.value = UiState.Error(e.localizedMessage ?: "Unable to generate AI explanation.")
            }
        }
    }

    fun parseVoiceStrategy(spokenText: String, language: VoiceLanguage) {
        if (spokenText.isBlank()) {
            _toastMessage.tryEmit("Please speak or enter your strategy rules first.")
            return
        }
        _voiceDraftState.value = UiState.Loading
        viewModelScope.launch {
            val result = aiRepo.parseVoiceStrategy(spokenText, language.label)
            result.onSuccess { draft ->
                _voiceDraftState.value = UiState.Success(draft)
            }.onFailure { err ->
                _voiceDraftState.value = UiState.Error(err.localizedMessage ?: "Failed to interpret strategy.")
            }
        }
    }

    fun clearVoiceDraft() {
        _voiceDraftState.value = UiState.Idle
    }

    fun saveStrategy(strategy: TradingStrategy, activateAfterSave: Boolean = false) {
        viewModelScope.launch {
            firestoreRepo.saveStrategy(strategy.copy(userId = userId))
                .onSuccess { id ->
                    if (activateAfterSave) {
                        _activeStrategyId.value = id
                    }
                    _toastMessage.tryEmit("Strategy '${strategy.name}' saved.")
                }
                .onFailure { err ->
                    _toastMessage.tryEmit(userFriendlyFirestoreMessage(err, "Failed to save strategy."))
                }
        }
    }

    fun saveVoiceDraft(draft: VoiceStrategyDraft) {
        val strat = TradingStrategy(
            userId = userId,
            name = draft.name,
            description = draft.description,
            category = StrategyCategory.VOICE.name,
            indicators = draft.indicators,
            callConditions = draft.callConditions,
            putConditions = draft.putConditions,
            confirmationRules = draft.confirmationRules,
            invalidConditions = draft.invalidConditions,
            timeframeSeconds = draft.timeframeSeconds,
            expirySeconds = draft.expirySeconds,
            entryTimingLabel = draft.entryTimingLabel,
            entryWindowSecondsBeforeClose = 5,
            riskFilter = "Voice-confirmed rule filter",
            enabled = true,
            builtIn = false,
        )
        saveStrategy(strat, activateAfterSave = true)
        _voiceDraftState.value = UiState.Idle
    }

    fun toggleStrategyEnabled(strategy: TradingStrategy) {
        viewModelScope.launch {
            val updated = strategy.copy(userId = userId, enabled = !strategy.enabled)
            firestoreRepo.saveStrategy(updated)
                .onFailure { err ->
                    _toastMessage.tryEmit(userFriendlyFirestoreMessage(err, "Unable to update strategy."))
                }
        }
    }

    fun deleteStrategy(strategyId: String) {
        viewModelScope.launch {
            firestoreRepo.deleteStrategy(strategyId)
                .onSuccess { _toastMessage.tryEmit("Custom strategy deleted.") }
                .onFailure { err -> _toastMessage.tryEmit(userFriendlyFirestoreMessage(err, "Unable to delete strategy.")) }
        }
    }

    fun runBacktest(strategy: TradingStrategy) {
        val series = TechnicalAnalysisEngine.generateSampleSeries(_selectedAsset.value, strategy.timeframeSeconds, count = 120)
        val result = TechnicalAnalysisEngine.runBacktest(series, strategy)
        _backtestResult.value = strategy.name to result
        // Persist backtest stats to cloud copy so confidence scores remain grounded in real runs
        viewModelScope.launch {
            firestoreRepo.saveStrategy(
                strategy.copy(
                    userId = userId,
                    totalBacktestTrades = result.totalSignals,
                    backtestWinRate = result.winRatePct,
                )
            )
        }
    }

    fun clearBacktestResult() {
        _backtestResult.value = null
    }

    fun saveCurrentSignalToHistory() {
        val sig = _currentSignal.value.copy(userId = userId)
        viewModelScope.launch {
            firestoreRepo.recordSignal(sig)
                .onSuccess { _toastMessage.tryEmit("Signal logged to history.") }
                .onFailure { err -> _toastMessage.tryEmit(userFriendlyFirestoreMessage(err, "Failed to log signal.")) }
        }
    }

    fun markSignalOutcome(signalId: String, status: SignalStatus, notes: String = "Verified by user") {
        viewModelScope.launch {
            firestoreRepo.updateSignalOutcome(signalId, status, notes)
                .onSuccess { _toastMessage.tryEmit("Signal marked ${status.name}.") }
                .onFailure { err -> _toastMessage.tryEmit(userFriendlyFirestoreMessage(err, "Failed to update signal.")) }
        }
    }

    fun deleteSignal(signalId: String) {
        viewModelScope.launch {
            firestoreRepo.deleteSignal(signalId)
                .onFailure { err -> _toastMessage.tryEmit(userFriendlyFirestoreMessage(err, "Failed to delete signal.")) }
        }
    }

    fun addJournalEntry(entry: JournalEntry) {
        viewModelScope.launch {
            firestoreRepo.addJournalEntry(entry.copy(userId = userId))
                .onSuccess { _toastMessage.tryEmit("Journal entry saved.") }
                .onFailure { err -> _toastMessage.tryEmit(userFriendlyFirestoreMessage(err, "Failed to save journal entry.")) }
        }
    }

    fun deleteJournalEntry(entryId: String) {
        viewModelScope.launch {
            firestoreRepo.deleteJournalEntry(entryId)
                .onSuccess { _toastMessage.tryEmit("Journal entry removed.") }
                .onFailure { err -> _toastMessage.tryEmit(userFriendlyFirestoreMessage(err, "Failed to remove entry.")) }
        }
    }

    fun updateRiskSettings(
        dailyRiskLimitPct: Double,
        maxConsecutiveLosses: Int,
        cooldownMinutes: Int,
        sessionLimitTrades: Int,
    ) {
        viewModelScope.launch {
            firestoreRepo.updateProfileFields(
                mapOf(
                    "dailyRiskLimitPct" to dailyRiskLimitPct.coerceIn(0.1, 100.0),
                    "maxConsecutiveLosses" to maxConsecutiveLosses.coerceIn(1, 50),
                    "cooldownMinutes" to cooldownMinutes.coerceIn(0, 1440),
                    "sessionLimitTrades" to sessionLimitTrades.coerceIn(1, 500),
                )
            ).onSuccess { _toastMessage.tryEmit("Risk limits saved.") }
                .onFailure { err -> _toastMessage.tryEmit(userFriendlyFirestoreMessage(err, "Failed to save risk settings.")) }
        }
    }

    fun updateVoiceSettings(
        language: VoiceLanguage,
        enabled: Boolean,
        gender: VoiceGender,
        volume: Double,
    ) {
        ScannerStateBus.updateMarketState(voiceAlertsEnabled = enabled)
        viewModelScope.launch {
            prefsRepo.setVoiceLanguage(language.code)
            firestoreRepo.updateProfileFields(
                mapOf(
                    "voiceLanguage" to language.code,
                    "voiceAlertsEnabled" to enabled,
                    "voiceGender" to gender.name,
                    "alertVolume" to volume.coerceIn(0.0, 1.0),
                )
            ).onSuccess { _toastMessage.tryEmit("Voice settings updated.") }
                .onFailure { err -> _toastMessage.tryEmit(userFriendlyFirestoreMessage(err, "Failed to update voice settings.")) }
        }
    }

    fun saveChartRegion(rect: ChartRegionRect) {
        viewModelScope.launch {
            prefsRepo.saveChartRegion(rect)
            _toastMessage.tryEmit("Chart scan region calibrated.")
        }
    }

    fun updateAppSettings(batterySaver: Boolean, intervalMs: Int, localOnly: Boolean) {
        viewModelScope.launch {
            prefsRepo.setBatterySaverScan(batterySaver)
            prefsRepo.setScanIntervalMs(intervalMs)
            prefsRepo.setLocalOnlyPrivacy(localOnly)
            _toastMessage.tryEmit("Terminal settings saved.")
        }
    }

    fun emitToast(message: String) {
        _toastMessage.tryEmit(message)
    }
}
