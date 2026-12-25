package com.example.engine

import com.example.data.BacktestResult
import com.example.data.CandleBar
import com.example.data.DataSourceType
import com.example.data.IndicatorSnapshot
import com.example.data.MarketType
import com.example.data.PatternMatch
import com.example.data.SignalDirection
import com.example.data.SignalRecord
import com.example.data.SignalStatus
import com.example.data.TradingStrategy
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.random.Random

object TechnicalAnalysisEngine {

    fun calculateEma(values: List<Double>, period: Int): List<Double> {
        if (values.isEmpty()) return emptyList()
        val k = 2.0 / (period + 1.0)
        val result = MutableList(values.size) { values.first() }
        var ema = values.first()
        for (i in values.indices) {
            ema = if (i == 0) values[0] else values[i] * k + ema * (1.0 - k)
            result[i] = ema
        }
        return result
    }

    fun calculateRsi(closes: List<Double>, period: Int = 14): Double {
        if (closes.size <= period) return 50.0
        var gains = 0.0
        var losses = 0.0
        for (i in 1..period) {
            val delta = closes[i] - closes[i - 1]
            if (delta >= 0) gains += delta else losses += -delta
        }
        var avgGain = gains / period
        var avgLoss = losses / period
        for (i in (period + 1) until closes.size) {
            val delta = closes[i] - closes[i - 1]
            val gain = if (delta > 0) delta else 0.0
            val loss = if (delta < 0) -delta else 0.0
            avgGain = ((avgGain * (period - 1)) + gain) / period
            avgLoss = ((avgLoss * (period - 1)) + loss) / period
        }
        if (avgLoss == 0.0) return 100.0
        val rs = avgGain / avgLoss
        return 100.0 - (100.0 / (1.0 + rs))
    }

    fun calculateMacd(closes: List<Double>): Triple<Double, Double, Double> {
        if (closes.size < 26) return Triple(0.0, 0.0, 0.0)
        val ema12 = calculateEma(closes, 12)
        val ema26 = calculateEma(closes, 26)
        val macdSeries = closes.indices.map { ema12[it] - ema26[it] }
        val signalSeries = calculateEma(macdSeries, 9)
        val m = macdSeries.last()
        val s = signalSeries.last()
        return Triple(m, s, m - s)
    }

    fun calculateBollinger(closes: List<Double>, period: Int = 20, stdMult: Double = 2.0): Triple<Double, Double, Double> {
        if (closes.isEmpty()) return Triple(0.0, 0.0, 0.0)
        val window = closes.takeLast(period.coerceAtMost(closes.size))
        val mean = window.average()
        val variance = window.map { (it - mean).pow(2) }.average()
        val std = sqrt(variance)
        return Triple(mean + stdMult * std, mean, mean - stdMult * std)
    }

    fun calculateAtrPercent(candles: List<CandleBar>, period: Int = 14): Double {
        if (candles.size < 2) return 0.0
        val trs = mutableListOf<Double>()
        for (i in 1 until candles.size) {
            val c = candles[i]
            val prevClose = candles[i - 1].close
            val tr = maxOf(c.high - c.low, abs(c.high - prevClose), abs(c.low - prevClose))
            trs.add(tr)
        }
        val avgTr = trs.takeLast(period.coerceAtMost(trs.size)).average()
        val lastClose = candles.last().close.coerceAtLeast(1e-6)
        return (avgTr / lastClose) * 100.0
    }

    fun detectCandlestickPatterns(candles: List<CandleBar>): List<PatternMatch> {
        if (candles.size < 3) return emptyList()
        val patterns = mutableListOf<PatternMatch>()
        val c = candles.last()
        val p1 = candles[candles.size - 2]
        val p2 = candles[candles.size - 3]
        val avgBody = candles.takeLast(10).map { it.bodySize }.average().coerceAtLeast(1e-6)

        val bodyRatio = c.bodySize / c.totalRange
        val upperRatio = c.upperWick / c.totalRange
        val lowerRatio = c.lowerWick / c.totalRange

        // Bullish / Bearish baseline
        if (c.isBullish && c.bodySize > avgBody * 1.45 && bodyRatio > 0.68) {
            patterns.add(PatternMatch("Strong Momentum Candle", SignalDirection.CALL, "High", "Wide bullish body closing near high."))
        } else if (!c.isBullish && c.bodySize > avgBody * 1.45 && bodyRatio > 0.68) {
            patterns.add(PatternMatch("Strong Momentum Candle", SignalDirection.PUT, "High", "Wide bearish body closing near low."))
        } else {
            patterns.add(
                PatternMatch(
                    if (c.isBullish) "Bullish Candle" else "Bearish Candle",
                    if (c.isBullish) SignalDirection.CALL else SignalDirection.PUT,
                    "Base",
                    "Standard directional candle structure.",
                )
            )
        }

        // Doji
        if (bodyRatio <= 0.12) {
            patterns.add(PatternMatch("Doji", SignalDirection.WAIT, "Caution", "Indecision bar with nearly equal open and close."))
        }

        // Hammer / Bullish Pin Bar
        if (lowerRatio >= 0.55 && upperRatio <= 0.18 && bodyRatio <= 0.35) {
            patterns.add(PatternMatch("Hammer / Pin Bar", SignalDirection.CALL, "High", "Long lower wick rejection signaling buyer defense."))
        }

        // Shooting Star / Bearish Pin Bar
        if (upperRatio >= 0.55 && lowerRatio <= 0.18 && bodyRatio <= 0.35) {
            patterns.add(PatternMatch("Shooting Star / Pin Bar", SignalDirection.PUT, "High", "Long upper wick rejection signaling seller defense."))
        }

        // Long Wick Rejection (either side)
        if (lowerRatio >= 0.45 && !patterns.any { it.name.contains("Hammer") }) {
            patterns.add(PatternMatch("Long Wick Rejection", SignalDirection.CALL, "Medium", "Notable lower shadow absorption."))
        } else if (upperRatio >= 0.45 && !patterns.any { it.name.contains("Shooting Star") }) {
            patterns.add(PatternMatch("Long Wick Rejection", SignalDirection.PUT, "Medium", "Notable upper shadow absorption."))
        }

        // Engulfing
        if (c.isBullish && !p1.isBullish && c.open <= p1.close && c.close >= p1.open && c.bodySize > p1.bodySize * 1.05) {
            patterns.add(PatternMatch("Bullish Engulfing", SignalDirection.CALL, "High", "Bullish body fully engulfs prior bearish candle."))
        }
        if (!c.isBullish && p1.isBullish && c.open >= p1.close && c.close <= p1.open && c.bodySize > p1.bodySize * 1.05) {
            patterns.add(PatternMatch("Bearish Engulfing", SignalDirection.PUT, "High", "Bearish body fully engulfs prior bullish candle."))
        }

        // Morning Star
        if (!p2.isBullish && p2.bodySize > avgBody * 0.7 && (p1.bodySize / p1.totalRange) < 0.35 && c.isBullish && c.close > (p2.open + p2.close) / 2.0) {
            patterns.add(PatternMatch("Morning Star", SignalDirection.CALL, "High", "3-candle bullish reversal cluster."))
        }

        // Evening Star
        if (p2.isBullish && p2.bodySize > avgBody * 0.7 && (p1.bodySize / p1.totalRange) < 0.35 && !c.isBullish && c.close < (p2.open + p2.close) / 2.0) {
            patterns.add(PatternMatch("Evening Star", SignalDirection.PUT, "High", "3-candle bearish reversal cluster."))
        }

        // Inside Bar / Outside Bar
        if (c.high < p1.high && c.low > p1.low) {
            patterns.add(PatternMatch("Inside Bar", SignalDirection.WAIT, "Compression", "Volatility contraction inside prior bar range."))
        } else if (c.high > p1.high && c.low < p1.low) {
            patterns.add(
                PatternMatch(
                    "Outside Bar",
                    if (c.isBullish) SignalDirection.CALL else SignalDirection.PUT,
                    "Medium",
                    "Volatility expansion engulfing prior high and low.",
                )
            )
        }

        return patterns
    }

    fun analyze(candles: List<CandleBar>): IndicatorSnapshot {
        val closes = candles.map { it.close }
        val ema5 = calculateEma(closes, 5).lastOrNull() ?: 0.0
        val ema9 = calculateEma(closes, 9).lastOrNull() ?: 0.0
        val ema20 = calculateEma(closes, 20).lastOrNull() ?: 0.0
        val ema21 = calculateEma(closes, 21).lastOrNull() ?: 0.0
        val rsi = calculateRsi(closes, 14)
        val (macd, signal, hist) = calculateMacd(closes)
        val (bbU, bbM, bbL) = calculateBollinger(closes, 20, 2.0)
        val recent = candles.takeLast(24)
        val support = recent.minOfOrNull { it.low } ?: 0.0
        val resistance = recent.maxOfOrNull { it.high } ?: 0.0
        val atrPct = calculateAtrPercent(candles, 14)
        val patterns = detectCandlestickPatterns(candles)

        val trend = when {
            ema5 > ema9 && ema9 > ema21 -> "Strong Bullish"
            ema9 > ema21 -> "Bullish"
            ema5 < ema9 && ema9 < ema21 -> "Strong Bearish"
            ema9 < ema21 -> "Bearish"
            else -> "Neutral / Range"
        }

        val momentum = when {
            rsi >= 65 && hist > 0 -> "Strong Upward"
            rsi >= 52 && hist >= 0 -> "Moderate Upward"
            rsi <= 35 && hist < 0 -> "Strong Downward"
            rsi <= 48 && hist <= 0 -> "Moderate Downward"
            else -> "Balanced / Mixed"
        }

        val volatility = when {
            atrPct >= 0.14 -> "High Volatility"
            atrPct >= 0.06 -> "Normal"
            else -> "Low (Filter Active)"
        }

        return IndicatorSnapshot(
            ema5 = ema5,
            ema9 = ema9,
            ema20 = ema20,
            ema21 = ema21,
            rsi14 = rsi,
            macdLine = macd,
            macdSignal = signal,
            macdHistogram = hist,
            bbUpper = bbU,
            bbMiddle = bbM,
            bbLower = bbL,
            supportLevel = support,
            resistanceLevel = resistance,
            atrPercent = atrPct,
            trendLabel = trend,
            momentumLabel = momentum,
            volatilityLabel = volatility,
            patterns = patterns,
        )
    }

    fun evaluateStrategy(
        candles: List<CandleBar>,
        strategy: TradingStrategy,
        platform: String,
        asset: String,
        marketType: MarketType,
    ): SignalRecord {
        if (candles.size < 26) {
            return SignalRecord(
                platform = platform,
                asset = asset,
                marketType = marketType.name,
                timeframeSeconds = strategy.timeframeSeconds,
                expirySeconds = strategy.expirySeconds,
                direction = SignalDirection.WAIT.name,
                strategyId = strategy.id,
                strategyName = strategy.name,
                confidenceScore = 0.0,
                confidenceSource = "Insufficient candle history (< 26 bars)",
                entryWindowLabel = strategy.entryTimingLabel,
                reasons = listOf("Need at least 26 closed candles for EMA/MACD/RSI stabilization."),
                candlePattern = "Pending",
                status = SignalStatus.PENDING.name,
                dataSourceType = DataSourceType.TECHNICAL_ANALYSIS.name,
            )
        }

        val snap = analyze(candles)
        val last = candles.last()
        val bullVotes = mutableListOf<String>()
        val bearVotes = mutableListOf<String>()
        val blockers = mutableListOf<String>()

        if (snap.atrPercent < 0.025) {
            blockers.add("Very low volatility range detected — chop risk elevated.")
        }
        if (snap.patterns.any { it.name == "Doji" }) {
            blockers.add("Current bar is a Doji indecision candle.")
        }

        if (snap.ema9 > snap.ema21 && last.close >= snap.ema9) {
            bullVotes.add("EMA 9 > EMA 21 with price holding above fast average")
        } else if (snap.ema9 < snap.ema21 && last.close <= snap.ema9) {
            bearVotes.add("EMA 9 < EMA 21 with price holding below fast average")
        }

        if (snap.rsi14 in 52.0..72.0) {
            bullVotes.add("RSI 14 at ${String.format("%.1f", snap.rsi14)} confirms bullish momentum")
        } else if (snap.rsi14 in 28.0..48.0) {
            bearVotes.add("RSI 14 at ${String.format("%.1f", snap.rsi14)} confirms bearish momentum")
        } else if (snap.rsi14 < 28.0) {
            bullVotes.add("RSI 14 oversold (${String.format("%.1f", snap.rsi14)}) — reversal watch")
        } else if (snap.rsi14 > 72.0) {
            bearVotes.add("RSI 14 overbought (${String.format("%.1f", snap.rsi14)}) — reversal watch")
        }

        if (snap.macdHistogram > 0) {
            bullVotes.add("MACD histogram positive")
        } else if (snap.macdHistogram < 0) {
            bearVotes.add("MACD histogram negative")
        }

        if (last.low <= snap.bbLower * 1.0004 && last.close > snap.bbLower) {
            bullVotes.add("Rejection off lower Bollinger Band")
        } else if (last.high >= snap.bbUpper * 0.9996 && last.close < snap.bbUpper) {
            bearVotes.add("Rejection off upper Bollinger Band")
        }

        val leadPattern = snap.patterns.firstOrNull { it.strength == "High" } ?: snap.patterns.firstOrNull()
        if (leadPattern != null) {
            if (leadPattern.bias == SignalDirection.CALL) {
                bullVotes.add("Candle structure: ${leadPattern.name}")
            } else if (leadPattern.bias == SignalDirection.PUT) {
                bearVotes.add("Candle structure: ${leadPattern.name}")
            }
        }

        val requiredVotes = when {
            strategy.id == "confluence_master" -> 4
            strategy.categoryEnum().name == "CONFLUENCE" -> 3
            else -> 3
        }

        val direction = when {
            blockers.isNotEmpty() && maxOf(bullVotes.size, bearVotes.size) < 4 -> SignalDirection.WAIT
            bullVotes.size >= requiredVotes && bullVotes.size >= bearVotes.size + 2 -> SignalDirection.CALL
            bearVotes.size >= requiredVotes && bearVotes.size >= bullVotes.size + 2 -> SignalDirection.PUT
            else -> SignalDirection.WAIT
        }

        val reasons = when (direction) {
            SignalDirection.CALL -> bullVotes
            SignalDirection.PUT -> bearVotes
            SignalDirection.WAIT -> (blockers + listOf("Bullish cues: ${bullVotes.size}, Bearish cues: ${bearVotes.size} (need >= $requiredVotes agreeing with 2+ margin)."))
        }

        // Honest confidence attribution: derived strictly from backtest win rate if validated, else factor agreement ratio labeled explicitly.
        val confidence: Double
        val sourceLabel: String
        if (strategy.totalBacktestTrades >= 15) {
            confidence = strategy.backtestWinRate.coerceIn(0.0, 100.0)
            sourceLabel = "Based on ${strategy.totalBacktestTrades} backtested bars (not a guarantee)"
        } else if (direction == SignalDirection.WAIT) {
            confidence = 0.0
            sourceLabel = "Insufficient confluence — WAIT recommended"
        } else {
            val agreeing = maxOf(bullVotes.size, bearVotes.size)
            confidence = ((agreeing.toDouble() / 5.0) * 100.0).coerceIn(0.0, 100.0)
            sourceLabel = "Confluence ratio ($agreeing/5 factors) — unvalidated live"
        }

        return SignalRecord(
            platform = platform,
            asset = asset,
            marketType = marketType.name,
            timeframeSeconds = strategy.timeframeSeconds,
            expirySeconds = strategy.expirySeconds,
            direction = direction.name,
            strategyId = strategy.id,
            strategyName = strategy.name,
            confidenceScore = confidence,
            confidenceSource = sourceLabel,
            entryWindowLabel = strategy.entryTimingLabel,
            reasons = reasons.take(6),
            candlePattern = leadPattern?.name ?: "None",
            status = if (direction == SignalDirection.WAIT) SignalStatus.SKIPPED.name else SignalStatus.ACTIVE.name,
            dataSourceType = DataSourceType.TECHNICAL_ANALYSIS.name,
            notes = "Signal-only analysis. Never places broker orders.",
        )
    }

    fun runBacktest(candles: List<CandleBar>, strategy: TradingStrategy): BacktestResult {
        if (candles.size < 40) {
            return BacktestResult(0, 0, 0, 0, 0.0, 0)
        }
        var wins = 0
        var losses = 0
        var skipped = 0
        var streak = 0
        var maxStreak = 0
        for (idx in 30 until (candles.size - 2)) {
            val slice = candles.subList(0, idx + 1)
            val sig = evaluateStrategy(slice, strategy, "Backtest", "PAIR", MarketType.REGULAR)
            val dir = sig.directionEnum()
            if (dir == SignalDirection.WAIT) {
                skipped++
                continue
            }
            val entry = candles[idx].close
            val exit = candles[idx + 1].close
            val won = (dir == SignalDirection.CALL && exit > entry) || (dir == SignalDirection.PUT && exit < entry)
            if (won) {
                wins++
                streak = 0
            } else {
                losses++
                streak++
                if (streak > maxStreak) maxStreak = streak
            }
        }
        val total = wins + losses
        val winRate = if (total > 0) (wins.toDouble() / total.toDouble()) * 100.0 else 0.0
        return BacktestResult(
            totalSignals = total,
            wins = wins,
            losses = losses,
            skippedWait = skipped,
            winRatePct = winRate,
            maxDrawdownStreak = maxStreak,
        )
    }

    /** Generates a deterministic sample candlestick series purely for visual preview and strategy backtesting. */
    fun generateSampleSeries(asset: String, timeframeSeconds: Int, count: Int = 90): List<CandleBar> {
        val seed = asset.hashCode() + timeframeSeconds * 31
        val rng = Random(seed)
        val basePrice = when {
            asset.contains("JPY") -> 154.20
            asset.contains("BTC") -> 94250.0
            asset.contains("XAU") -> 2642.50
            else -> 1.0845
        }
        val vol = basePrice * when {
            timeframeSeconds <= 15 -> 0.00035
            timeframeSeconds <= 60 -> 0.00065
            timeframeSeconds <= 300 -> 0.0012
            else -> 0.0022
        }
        val bars = mutableListOf<CandleBar>()
        var price = basePrice
        val now = System.currentTimeMillis()
        for (i in count downTo 1) {
            val drift = kotlin.math.sin((count - i) * 0.22) * vol * 0.55
            val delta = (rng.nextDouble() - 0.48) * vol * 2.0 + drift
            val open = price
            val close = (open + delta).coerceAtLeast(basePrice * 0.5)
            val wickUp = rng.nextDouble() * vol * 0.9
            val wickDown = rng.nextDouble() * vol * 0.9
            val high = maxOf(open, close) + wickUp
            val low = minOf(open, close) - wickDown
            bars.add(
                CandleBar(
                    open = open,
                    high = high,
                    low = low,
                    close = close,
                    timestampMs = now - i * timeframeSeconds * 1000L,
                )
            )
            price = close
        }
        return bars
    }
}
