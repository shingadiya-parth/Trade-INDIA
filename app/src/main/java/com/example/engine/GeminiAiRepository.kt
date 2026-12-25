package com.example.engine

import android.graphics.Bitmap
import android.util.Log
import com.example.data.AiChartVisionResult
import com.example.data.IndicatorSnapshot
import com.example.data.SignalDirection
import com.example.data.SignalRecord
import com.example.data.VoiceStrategyDraft
import com.example.data.formatTimeframeLong
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiAiRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded",
)

class GeminiAiRepository {

    private val chartVisionSchema = Schema.obj(
        properties = mapOf(
            "detectedPlatform" to Schema.string(description = "Visible platform name (e.g. Pocket Option, Quotex, Deriv, Olymp Trade, Binomo) or 'Unknown'."),
            "platformConfidence" to Schema.string(description = "HIGH, MEDIUM, or LOW visual evidence rating."),
            "assetPair" to Schema.string(description = "Exact visible asset/pair name including OTC if shown (e.g. EUR/USD OTC), or 'Unknown'."),
            "marketType" to Schema.string(description = "REGULAR, OTC, or UNKNOWN."),
            "timeframeSeconds" to Schema.integer(description = "Detected candle interval in seconds (5, 15, 30, 60, 300, 900, 1800, 3600), or 0 if not visible."),
            "candleRemainingSeconds" to Schema.integer(description = "Seconds left in the current candle if a countdown timer is visible on screen, else 0."),
            "expiryVisibleLabel" to Schema.string(description = "Visible expiry time/duration (e.g. '1m', '14:35:00') or 'Not visible'."),
            "zoomLevelLabel" to Schema.string(description = "Estimate of chart zoom: Zoomed In, Standard, or Wide View."),
            "visibleIndicators" to Schema.array(Schema.string(), description = "Indicators actually visible in the chart screenshot."),
            "detectedPatterns" to Schema.array(Schema.string(), description = "Visible candlestick patterns."),
            "suggestedDirection" to Schema.enumeration(listOf("CALL", "PUT", "WAIT"), description = "Return WAIT if evidence is mixed or unclear."),
            "confidenceNote" to Schema.string(description = "Honest statement explaining visual confidence and missing data. Never invent win percentages."),
            "reasons" to Schema.array(Schema.string(), description = "Concise visual/technical observations."),
            "limitationsDisclaimer" to Schema.string(description = "Short disclaimer about screenshot-only analysis."),
        ),
    )

    private val voiceStrategySchema = Schema.obj(
        properties = mapOf(
            "name" to Schema.string(description = "Concise strategy name."),
            "description" to Schema.string(description = "Short summary of strategy logic."),
            "indicators" to Schema.array(Schema.string(), description = "Selected indicator names."),
            "callConditions" to Schema.array(Schema.string(), description = "CALL entry clauses."),
            "putConditions" to Schema.array(Schema.string(), description = "PUT entry clauses."),
            "confirmationRules" to Schema.array(Schema.string(), description = "Additional confirmation checks."),
            "invalidConditions" to Schema.array(Schema.string(), description = "Conditions that invalidate a signal."),
            "timeframeSeconds" to Schema.integer(description = "Timeframe in seconds (e.g., 60 for 1m, 300 for 5m)."),
            "expirySeconds" to Schema.integer(description = "Expiry duration in seconds."),
            "entryTimingLabel" to Schema.string(description = "Configurable entry window label."),
            "interpretedSummary" to Schema.string(description = "Clear plain-language confirmation summary for the user."),
        ),
    )

    private fun visionModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = chartVisionSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            },
            systemInstruction = content {
                text(
                    "You are an institutional technical chart-vision assistant for binary options traders. " +
                        "Never pretend to see hidden broker data or exact prices when unreadable. " +
                        "Never promise guaranteed wins or invent historical win percentages. " +
                        "Prefer WAIT whenever visual evidence is uncertain, blurry, or contradictory."
                )
            },
        )

    private fun strategyModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = voiceStrategySchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            },
            systemInstruction = content {
                text(
                    "You convert natural-language trading rules spoken in English, Hindi, or Gujarati " +
                        "into structured quantitative binary strategy rules in clear English. " +
                        "Always include both CALL and PUT symmetry when possible, confirmation rules, and invalidation filters."
                )
            },
        )

    private fun textModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            },
            systemInstruction = content {
                text(
                    "You are Trade Intelligence AI's quantitative risk-first analyst. " +
                        "Provide crisp, disciplined explanations. Never guarantee wins or encourage overtrading."
                )
            },
        )

    private val primaryVisionModel by lazy { visionModel("gemini-4-hydrogen", ThinkingLevel.LOW) }
    private val fallbackVisionModel by lazy { visionModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL) }

    private val primaryStrategyModel by lazy { strategyModel("gemini-4-hydrogen", ThinkingLevel.LOW) }
    private val fallbackStrategyModel by lazy { strategyModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL) }

    private val primaryExplainModel by lazy { textModel("gemini-4-hydrogen", ThinkingLevel.LOW) }
    private val fallbackExplainModel by lazy { textModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL) }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun analyzeChartImage(
        bitmap: Bitmap,
        platformHint: String,
        assetHint: String,
        timeframeSeconds: Int,
        activeStrategyName: String,
        fastMode: Boolean = false,
    ): Result<AiChartVisionResult> {
        return try {
            val scaled = scaleBitmapIfNeeded(bitmap, maxDim = if (fastMode) 768 else 1280)
            val prompt = content {
                image(scaled)
                text(
                    if (fastMode) {
                        "Read this live trading chart quickly and accurately. Detect ONLY what is actually visible right now (do NOT guess prior charts): " +
                            "trading platform name, EXACT asset/pair name including OTC if shown, marketType (REGULAR/OTC/UNKNOWN), " +
                            "candle interval in seconds, countdown seconds left if shown, expiry time, and CALL/PUT/WAIT for strategy=$activeStrategyName."
                    } else {
                        "Analyze this trading chart screenshot. " +
                            "Hint (verify visually, ignore if different): Platform=$platformHint, " +
                            "Asset=$assetHint, Timeframe=${formatTimeframeLong(timeframeSeconds)}, " +
                            "Strategy=$activeStrategyName. " +
                            "Identify visible platform chrome, asset pair, OTC label if shown, timeframe, visible indicators, " +
                            "candlestick patterns, and CALL/PUT/WAIT recommendation."
                    }
                )
            }
            val rawJson = if (fastMode) {
                runWithFastFallback(fallbackVisionModel, primaryVisionModel) { model ->
                    val sb = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        sb.append(chunk.text.orEmpty())
                    }
                    sb.toString()
                }
            } else {
                runWithFallback(primaryVisionModel, fallbackVisionModel) { model ->
                    val sb = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        sb.append(chunk.text.orEmpty())
                    }
                    sb.toString()
                }
            }
            val obj = JSONObject(rawJson)
            val dirRaw = obj.optString("suggestedDirection", "WAIT").uppercase()
            val direction = SignalDirection.entries.firstOrNull { it.name == dirRaw } ?: SignalDirection.WAIT
            val indicatorsArr = obj.optJSONArray("visibleIndicators")
            val patternsArr = obj.optJSONArray("detectedPatterns")
            val reasonsArr = obj.optJSONArray("reasons")

            Result.success(
                AiChartVisionResult(
                    detectedPlatform = obj.optString("detectedPlatform", "Unknown"),
                    platformConfidence = obj.optString("platformConfidence", "LOW"),
                    assetPair = obj.optString("assetPair", "Unknown"),
                    marketType = obj.optString("marketType", "UNKNOWN"),
                    timeframeSeconds = obj.optInt("timeframeSeconds", 0),
                    candleRemainingSeconds = obj.optInt("candleRemainingSeconds", 0).coerceAtLeast(0),
                    expiryVisibleLabel = obj.optString("expiryVisibleLabel", "Not visible"),
                    zoomLevelLabel = obj.optString("zoomLevelLabel", "Standard"),
                    visibleIndicators = (0 until (indicatorsArr?.length() ?: 0)).map { indicatorsArr!!.getString(it) },
                    detectedPatterns = (0 until (patternsArr?.length() ?: 0)).map { patternsArr!!.getString(it) },
                    suggestedDirection = direction,
                    confidenceNote = obj.optString("confidenceNote", "Visual screenshot analysis only."),
                    reasons = (0 until (reasonsArr?.length() ?: 0)).map { reasonsArr!!.getString(it) },
                    limitationsDisclaimer = obj.optString(
                        "limitationsDisclaimer",
                        "Screenshots alone cannot confirm hidden broker ticks or exact live execution prices."
                    ),
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Chart vision analysis failed", e)
            Result.failure(e)
        }
    }

    private suspend fun <T> runWithFastFallback(
        fastPrimary: GenerativeModel,
        secondary: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(12_000L) { block(fastPrimary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Fast vision timed out; retrying on secondary", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Fast vision hit transient error; retrying on secondary", e)
        }
        return withTimeout(22_000L) { block(secondary) }
    }

    suspend fun parseVoiceStrategy(spokenText: String, languageLabel: String): Result<VoiceStrategyDraft> {
        return try {
            val prompt = "User spoke in $languageLabel: \"$spokenText\". " +
                "Convert this into a structured binary trading strategy JSON for confirmation before saving."
            val rawJson = runWithFallback(primaryStrategyModel, fallbackStrategyModel) { model ->
                val sb = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    sb.append(chunk.text.orEmpty())
                }
                sb.toString()
            }
            val obj = JSONObject(rawJson)
            fun strList(key: String): List<String> {
                val arr = obj.optJSONArray(key) ?: return emptyList()
                return (0 until arr.length()).map { arr.getString(it) }
            }
            Result.success(
                VoiceStrategyDraft(
                    name = obj.optString("name", "Voice Custom Strategy").take(80),
                    description = obj.optString("description", "").take(400),
                    indicators = strList("indicators").take(10),
                    callConditions = strList("callConditions").take(12),
                    putConditions = strList("putConditions").take(12),
                    confirmationRules = strList("confirmationRules").take(10),
                    invalidConditions = strList("invalidConditions").take(10),
                    timeframeSeconds = obj.optInt("timeframeSeconds", 60).coerceIn(5, 3600),
                    expirySeconds = obj.optInt("expirySeconds", 60).coerceIn(5, 7200),
                    entryTimingLabel = obj.optString("entryTimingLabel", "Next candle close confirmation").take(80),
                    interpretedSummary = obj.optString("interpretedSummary", ""),
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Voice strategy parsing failed", e)
            Result.failure(e)
        }
    }

    fun explainSignalStream(signal: SignalRecord, indicators: IndicatorSnapshot?): Flow<String> = flow {
        val prompt = buildString {
            append("Explain this binary trading signal concisely (under 110 words) in institutional bullet style:\n")
            append("Asset: ${signal.asset} | Platform: ${signal.platform} | TF: ${formatTimeframeLong(signal.timeframeSeconds)}\n")
            append("Direction: ${signal.direction} | Strategy: ${signal.strategyName}\n")
            append("Reasons: ${signal.reasons.joinToString("; ")}\n")
            if (indicators != null) {
                append("EMA9=${String.format("%.5f", indicators.ema9)}, EMA21=${String.format("%.5f", indicators.ema21)}, ")
                append("RSI14=${String.format("%.1f", indicators.rsi14)}, Trend=${indicators.trendLabel}, Volatility=${indicators.volatilityLabel}\n")
            }
            append("Include one concise risk-management note. Do not promise profit.")
        }
        val sb = StringBuilder()
        runWithFallback(primaryExplainModel, fallbackExplainModel) { model ->
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                    emit(sb.toString())
                }
            }
        }
    }

    private fun scaleBitmapIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDim && h <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
        return Bitmap.createScaledBitmap(bitmap, (w * ratio).toInt().coerceAtLeast(1), (h * ratio).toInt().coerceAtLeast(1), true)
    }
}
