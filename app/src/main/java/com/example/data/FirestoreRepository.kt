package com.example.data

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestoreRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google before accessing cloud data.")

    private fun unwrapAndLog(error: Throwable, operation: OperationType, path: String, uid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operation, path)
        }
    }

    // --- Profile ---

    fun observeProfile(uid: String): Flow<UserProfile?> = flow {
        require(uid.isNotBlank())
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap -> snap.toObject(UserProfile::class.java, ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    unwrapAndLog(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    suspend fun ensureProfile(displayName: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val safeName = displayName.trim().ifBlank { "Trader" }.take(80)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "dailyRiskLimitPct" to 3.0,
                    "maxConsecutiveLosses" to 3,
                    "cooldownMinutes" to 30,
                    "sessionLimitTrades" to 12,
                    "voiceLanguage" to VoiceLanguage.ENGLISH.code,
                    "voiceAlertsEnabled" to true,
                    "voiceGender" to VoiceGender.AUTO.name,
                    "alertVolume" to 0.85,
                    "selectedPlatform" to "Pocket Option",
                    "selectedTimeframeSeconds" to 60,
                    "activeStrategyId" to BuiltInStrategies.AUTO_AI_ID,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfileFields(fields: Map<String, Any?>): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            path = docRef.path
            val sanitized = fields.filterKeys { it != "userId" && it != "createdAt" && it != "id" }
                .filterValues { it != null }
                .toMutableMap()
            sanitized["updatedAt"] = FieldValue.serverTimestamp()
            docRef.update(sanitized).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Strategies ---

    fun observeStrategies(uid: String): Flow<List<TradingStrategy>> = flow {
        require(uid.isNotBlank())
        val path = "users/$uid/strategies"
        emitAll(
            db.collection("users").document(uid).collection("strategies")
                .snapshots()
                .map { snap -> snap.toObjects(TradingStrategy::class.java, ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun saveStrategy(strategy: TradingStrategy): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/strategies"
        return try {
            val uid = requireUserId()
            val col = db.collection("users").document(uid).collection("strategies")
            val isNew = strategy.id.isBlank()
            val safeId = if (isNew) col.document().id else strategy.id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            val docRef = col.document(safeId)
            path = docRef.path

            val safeName = strategy.name.trim().ifBlank { "Custom Strategy" }.take(80)
            val safeDesc = strategy.description.trim().take(400)
            val safeEntry = strategy.entryTimingLabel.trim().ifBlank { "Next candle close" }.take(80)
            val safeRisk = strategy.riskFilter.trim().take(160)

            val existingSnap = docRef.get().await()
            if (!existingSnap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "name" to safeName,
                    "description" to safeDesc,
                    "category" to strategy.category,
                    "indicators" to strategy.indicators.take(10),
                    "callConditions" to strategy.callConditions.take(12),
                    "putConditions" to strategy.putConditions.take(12),
                    "confirmationRules" to strategy.confirmationRules.take(10),
                    "invalidConditions" to strategy.invalidConditions.take(10),
                    "timeframeSeconds" to strategy.timeframeSeconds.coerceIn(5, 3600),
                    "expirySeconds" to strategy.expirySeconds.coerceIn(5, 7200),
                    "entryTimingLabel" to safeEntry,
                    "entryWindowSecondsBeforeClose" to strategy.entryWindowSecondsBeforeClose.coerceIn(0, 300),
                    "riskFilter" to safeRisk,
                    "enabled" to strategy.enabled,
                    "builtIn" to strategy.builtIn,
                    "totalBacktestTrades" to strategy.totalBacktestTrades.coerceIn(0, 1_000_000),
                    "backtestWinRate" to strategy.backtestWinRate.coerceIn(0.0, 100.0),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
            } else {
                val updates = mapOf(
                    "name" to safeName,
                    "description" to safeDesc,
                    "category" to strategy.category,
                    "indicators" to strategy.indicators.take(10),
                    "callConditions" to strategy.callConditions.take(12),
                    "putConditions" to strategy.putConditions.take(12),
                    "confirmationRules" to strategy.confirmationRules.take(10),
                    "invalidConditions" to strategy.invalidConditions.take(10),
                    "timeframeSeconds" to strategy.timeframeSeconds.coerceIn(5, 3600),
                    "expirySeconds" to strategy.expirySeconds.coerceIn(5, 7200),
                    "entryTimingLabel" to safeEntry,
                    "entryWindowSecondsBeforeClose" to strategy.entryWindowSecondsBeforeClose.coerceIn(0, 300),
                    "riskFilter" to safeRisk,
                    "enabled" to strategy.enabled,
                    "totalBacktestTrades" to strategy.totalBacktestTrades.coerceIn(0, 1_000_000),
                    "backtestWinRate" to strategy.backtestWinRate.coerceIn(0.0, 100.0),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.update(updates).await()
            }
            Result.success(safeId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleStrategy(strategyId: String, enabled: Boolean): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/strategies/$strategyId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("strategies").document(strategyId)
            path = docRef.path
            docRef.update(mapOf("enabled" to enabled, "updatedAt" to FieldValue.serverTimestamp())).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteStrategy(strategyId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/strategies/$strategyId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("strategies").document(strategyId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Signals ---

    fun observeSignals(uid: String): Flow<List<SignalRecord>> = flow {
        require(uid.isNotBlank())
        val path = "users/$uid/signals"
        emitAll(
            db.collection("users").document(uid).collection("signals")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snap -> snap.toObjects(SignalRecord::class.java, ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun recordSignal(signal: SignalRecord): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/signals"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("signals").document()
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "platform" to signal.platform.trim().ifBlank { "Manual" }.take(60),
                "asset" to signal.asset.trim().ifBlank { "EUR/USD" }.take(30),
                "marketType" to signal.marketType,
                "timeframeSeconds" to signal.timeframeSeconds.coerceIn(5, 3600),
                "expirySeconds" to signal.expirySeconds.coerceIn(5, 7200),
                "direction" to signal.direction,
                "strategyId" to signal.strategyId.take(128),
                "strategyName" to signal.strategyName.trim().ifBlank { "Confluence" }.take(80),
                "confidenceScore" to signal.confidenceScore.coerceIn(0.0, 100.0),
                "confidenceSource" to signal.confidenceSource.trim().ifBlank { "Model analysis" }.take(120),
                "entryWindowLabel" to signal.entryWindowLabel.trim().ifBlank { "After close" }.take(80),
                "reasons" to signal.reasons.take(10),
                "candlePattern" to signal.candlePattern.take(80),
                "status" to signal.status,
                "dataSourceType" to signal.dataSourceType,
                "notes" to signal.notes.take(500),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateSignalOutcome(signalId: String, status: SignalStatus, notes: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/signals/$signalId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("signals").document(signalId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "status" to status.name,
                    "notes" to notes.take(500),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSignal(signalId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/signals/$signalId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("signals").document(signalId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Journal ---

    fun observeJournal(uid: String): Flow<List<JournalEntry>> = flow {
        require(uid.isNotBlank())
        val path = "users/$uid/journal"
        emitAll(
            db.collection("users").document(uid).collection("journal")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snap -> snap.toObjects(JournalEntry::class.java, ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun addJournalEntry(entry: JournalEntry): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/journal"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("journal").document()
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "asset" to entry.asset.trim().ifBlank { "EUR/USD" }.take(30),
                "platform" to entry.platform.trim().ifBlank { "Pocket Option" }.take(60),
                "direction" to entry.direction,
                "outcome" to entry.outcome,
                "strategyName" to entry.strategyName.trim().ifBlank { "Discretionary" }.take(80),
                "timeframeSeconds" to entry.timeframeSeconds.coerceIn(5, 3600),
                "stakeRiskPct" to entry.stakeRiskPct.coerceIn(0.0, 100.0),
                "pnlAmount" to entry.pnlAmount.coerceIn(-1_000_000.0, 1_000_000.0),
                "emotion" to entry.emotion,
                "notes" to entry.notes.trim().take(1000),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteJournalEntry(entryId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/journal/$entryId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("journal").document(entryId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
