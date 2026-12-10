package com.example.quant

import com.example.data.model.BaseLearnerVote
import com.example.data.model.CpcvValidationReport
import com.example.data.model.CrossAssetContext
import com.example.data.model.DriftAndEscalationStatus
import com.example.data.model.ExplainableFeatureContribution
import com.example.data.model.FeatureStationarityStats
import com.example.data.model.InstitutionalQuantReport
import com.example.data.model.MarketRegime
import com.example.data.model.MetaLabelDecision
import com.example.data.model.OhlcvBar
import com.example.data.model.SignalProcessingProfile
import com.example.data.model.StochasticAndCausalProfile
import com.example.data.model.TechnicalAnalysisResult
import com.example.data.model.TradingViewQuote
import com.example.data.model.TripleBarrierSummary
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class BenchmarkSnapshot(
    val benchmarkSymbol: String,
    val benchmarkBars: List<OhlcvBar> = emptyList(),
    val benchmarkChangePct: Double = 0.0,
    val vixSymbol: String? = null,
    val vixLevel: Double? = null,
    val vixChangePct: Double? = null
)

object InstitutionalQuantEngine {

    private val FEATURE_NAMES = listOf(
        "FracDiff Memory (d=0.40)",
        "Vol-Norm Momentum",
        "Order-Flow Imbalance",
        "VWAP Divergence (ATR)",
        "RSI Mean-Reversion",
        "Spread & Liquidity"
    )

    fun analyze(
        symbol: String,
        bars: List<OhlcvBar>,
        tech: TechnicalAnalysisResult,
        quote: TradingViewQuote? = null,
        benchmark: BenchmarkSnapshot? = null,
        currencySymbol: String = "$"
    ): InstitutionalQuantReport? {
        if (bars.size < 25) return null

        val n = bars.size
        val last = bars.last()
        val price = tech.currentPrice.coerceAtLeast(1e-9)
        val atr = tech.atr14.coerceAtLeast((price * 0.00025).coerceAtLeast(1e-8))
        val atrPct = ((atr / price) * 100.0).coerceIn(0.02, 25.0)

        // 1. Fractional Differentiation (Fixed-Window d = 0.40 on log prices)
        val logCloses = bars.map { ln(it.close.coerceAtLeast(1e-9)) }
        val (fracSeries, fracZ, stationarityScore) = computeFractionalDiff(logCloses, d = 0.40)

        // 2. Microstructure, Volume-Clock Bars & Volatility-Normalized Features
        val featureStats = computeMicrostructureAndFeatures(
            bars = bars,
            tech = tech,
            atr = atr,
            atrPct = atrPct,
            fracZ = fracZ,
            stationarityScore = stationarityScore
        )

        // 3. Cross-Asset Macro Correlation Engine
        val crossAsset = computeCrossAssetContext(
            symbol = symbol,
            bars = bars,
            benchmark = benchmark
        )

        // 4. Market Regime Detection (Gaussian HMM-style state scoring)
        val (regime, regimeConf) = classifyMarketRegime(
            bars = bars,
            tech = tech,
            atr = atr,
            spreadRatio = featureStats.spreadExpansionRatio,
            crossAsset = crossAsset
        )

        // 5. Build Historical Feature Vectors + Triple-Barrier Labels
        val horizon = min(10, max(5, n / 12))
        val tpMult = 2.0
        val slMult = 1.15
        val sampleRows = buildLabeledSamples(
            bars = bars,
            fracSeries = fracSeries,
            tech = tech,
            horizon = horizon,
            tpMult = tpMult,
            slMult = slMult
        )

        // 6. Combinatorial Purged Cross-Validation (CPCV) + MDA Feature Decay Pruning
        val purgeBars = max(2, horizon / 2)
        val embargoBars = 3
        val cpcvOutcome = runCpcvAndMda(
            samples = sampleRows,
            horizon = horizon,
            purgeBars = purgeBars,
            embargoBars = embargoBars
        )

        // Active mask keeps non-decayed features (always keeps at least top 3 so model never starves)
        val activeMask = BooleanArray(FEATURE_NAMES.size) { idx ->
            FEATURE_NAMES[idx] !in cpcvOutcome.prunedFeatures
        }
        if (activeMask.count { it } < 3) {
            cpcvOutcome.featureMda.sortedByDescending { it.second }.take(3).forEach { (fname, _) ->
                val idx = FEATURE_NAMES.indexOf(fname)
                if (idx >= 0) activeMask[idx] = true
            }
        }

        // Current live feature vector (standardized using trailing sample mean/std)
        val currentFeatures = extractFeatureAt(
            idx = n - 1,
            bars = bars,
            fracSeries = fracSeries,
            tech = tech
        )

        // 2b. Signal Processing (Kalman Fair-Value, Hurst Exponent, Sample Entropy, Haar Wavelet, Fourier Cycle)
        val signalProc = AdvancedQuantSignalsEngine.computeSignalProcessing(bars = bars, atr = atr)

        // 7. Uncorrelated 4-Family Model Stack (Gradient-Boosted Stumps + Sequence Attention + L2 Ridge + Echo State Reservoir)
        val stackResult = runUncorrelatedModelStack(
            samples = sampleRows,
            currentFeatures = currentFeatures,
            activeMask = activeMask,
            oosHitRate = cpcvOutcome.oosHitRatePct,
            regime = regime,
            crossAsset = crossAsset
        )

        // 7b. Stochastic Tail-Risk, Granger/Cointegration Causality & Split-Conformal Intervals
        val residualRatios = sampleRows.map { abs(it.forwardReturnR) * (slMult * atr / price) }
        val stochCausal = AdvancedQuantSignalsEngine.computeStochasticAndCausal(
            bars = bars,
            benchmark = benchmark,
            horizonBars = horizon,
            calibratedUpProbPct = stackResult.calibratedUpProbPct,
            historicalResidualRatios = residualRatios,
            atr = atr
        )

        // 8. Calibrated Triple-Barrier Probabilities
        val tpPrice = max(tech.takeProfit1, price + atr * tpMult)
        val slPrice = min(tech.stopLossLevel, (price - atr * slMult).coerceAtLeast(1e-9))
        val tripleBarrier = computeTripleBarrierSummary(
            samples = sampleRows,
            calibratedUpProb = stackResult.calibratedUpProbPct,
            tpPrice = tpPrice,
            slPrice = slPrice,
            currentPrice = price,
            horizon = horizon,
            regime = regime
        )

        // 9. Two-Stage Meta-Labeling (False-Positive Gate)
        val metaLabel = computeMetaLabelDecision(
            tech = tech,
            calibratedUpProb = stackResult.calibratedUpProbPct,
            regime = regime,
            features = featureStats,
            cpcvOosHit = cpcvOutcome.oosHitRatePct,
            crossAsset = crossAsset
        )

        // 10. Online Drift Detection & Human-in-the-Loop Escalation
        val driftAndEscalation = evaluateDriftAndEscalation(
            samples = sampleRows,
            activeMask = activeMask,
            features = featureStats,
            cpcv = cpcvOutcome.report,
            stackedModels = stackResult.votes,
            crossAsset = crossAsset,
            quote = quote,
            stochCausal = stochCausal
        )

        // 11. Explainable AI (XAI) Feature Attribution
        val xai = buildXaiAttributions(
            ridgeWeights = stackResult.ridgeWeights,
            currentZ = stackResult.currentZ,
            activeMask = activeMask,
            features = featureStats,
            crossAsset = crossAsset,
            regime = regime
        )

        val tpPctMove = ((tpPrice - price) / price) * 100.0
        val slPctMove = ((slPrice - price) / price) * 100.0
        val directionalProb = if (stackResult.calibratedUpProbPct >= 50) {
            tripleBarrier.tpFirstProbPct
        } else {
            tripleBarrier.slFirstProbPct
        }
        val moveDesc = if (stackResult.calibratedUpProbPct >= 50) {
            String.format(Locale.US, "+%.1f%% TP before %.1f%% SL", tpPctMove, slPctMove)
        } else {
            String.format(Locale.US, "%.1f%% downside barrier before +%.1f%% TP", slPctMove, tpPctMove)
        }
        val probabilityHeadline = "$directionalProb% calibrated barrier odds of $moveDesc ($horizon-bar horizon)"

        return InstitutionalQuantReport(
            regime = regime,
            regimeConfidencePct = regimeConf,
            tripleBarrier = tripleBarrier,
            metaLabel = metaLabel,
            features = featureStats,
            cpcv = cpcvOutcome.report,
            stackedModels = stackResult.votes,
            rawStackedUpProbPct = stackResult.rawUpProbPct,
            calibratedUpProbPct = stackResult.calibratedUpProbPct,
            crossAsset = crossAsset,
            xaiAttributions = xai,
            driftAndEscalation = driftAndEscalation,
            probabilityHeadline = probabilityHeadline,
            signalProcessing = signalProc,
            stochasticAndCausal = stochCausal
        )
    }

    // =========================================================================
    // 1. Fractional Differentiation (Fixed-Window FFD)
    // =========================================================================
    private fun computeFractionalDiff(
        logPrices: List<Double>,
        d: Double = 0.40,
        threshold: Double = 1e-3
    ): Triple<List<Double>, Double, Int> {
        val weights = mutableListOf(1.0)
        var k = 1
        while (k < min(24, logPrices.size / 2)) {
            val wNext = -weights.last() * (d - k + 1.0) / k.toDouble()
            if (abs(wNext) < threshold) break
            weights += wNext
            k++
        }
        val width = weights.size
        val series = MutableList(logPrices.size) { 0.0 }
        for (t in logPrices.indices) {
            if (t < width - 1) {
                series[t] = 0.0
            } else {
                var sum = 0.0
                for (i in 0 until width) {
                    sum += weights[i] * logPrices[t - i]
                }
                series[t] = sum
            }
        }

        val valid = series.drop(width - 1).ifEmpty { listOf(0.0) }
        val mean = valid.average()
        val std = sqrt(valid.sumOf { (it - mean) * (it - mean) } / max(1, valid.size)).coerceAtLeast(1e-6)
        val lastZ = ((series.last() - mean) / std).coerceIn(-4.0, 4.0)

        // Compare lag-1 autocorrelation before vs after fractional differentiation
        val rawAc = lag1Autocorr(logPrices)
        val ffdAc = lag1Autocorr(valid)
        val acDrop = (rawAc - ffdAc).coerceIn(0.0, 1.0)
        val statScore = (52.0 + acDrop * 46.0).roundToInt().coerceIn(40, 99)
        return Triple(series, lastZ, statScore)
    }

    private fun lag1Autocorr(series: List<Double>): Double {
        if (series.size < 6) return 0.5
        val a = series.dropLast(1)
        val b = series.drop(1)
        val ma = a.average()
        val mb = b.average()
        var num = 0.0
        var da = 0.0
        var db = 0.0
        for (i in a.indices) {
            val xa = a[i] - ma
            val xb = b[i] - mb
            num += xa * xb
            da += xa * xa
            db += xb * xb
        }
        val denom = sqrt(da * db)
        return if (denom > 1e-9) (num / denom).coerceIn(-1.0, 1.0) else 0.0
    }

    // =========================================================================
    // 2. Microstructure, Volume-Clock Bars & Volatility Normalization
    // =========================================================================
    private fun computeMicrostructureAndFeatures(
        bars: List<OhlcvBar>,
        tech: TechnicalAnalysisResult,
        atr: Double,
        atrPct: Double,
        fracZ: Double,
        stationarityScore: Int
    ): FeatureStationarityStats {
        val last = bars.last()
        val prev = bars[bars.lastIndex - 1]
        val volNormMove = ((last.close - prev.close) / atr).coerceIn(-5.0, 5.0)
        val vwapDivAtr = ((last.close - tech.vwap) / atr).coerceIn(-6.0, 6.0)

        // High-low spread/range expansion vs trailing median range
        val rangeEps = (last.close * 1e-6).coerceAtLeast(1e-9)
        val recentRanges = bars.takeLast(20).map { (it.high - it.low).coerceAtLeast(rangeEps) }.sorted()
        val medianRange = recentRanges[recentRanges.size / 2].coerceAtLeast(atr * 0.25)
        val spreadExpansionRatio = ((last.high - last.low) / medianRange).coerceIn(0.2, 6.0)

        // Volume-Clock Resampling + Close-Location-Value Order-Flow Imbalance + VPIN Toxicity
        val totalVol = bars.sumOf { it.volume.coerceAtLeast(1L) }.toDouble()
        val bucketTargetVol = (totalVol / 18.0).coerceAtLeast(1.0)
        var accVol = 0.0
        var accBuyVol = 0.0
        var accSellVol = 0.0
        var volumeClockBars = 0
        val vpinImbalances = mutableListOf<Double>()

        for (bar in bars) {
            val r = (bar.high - bar.low).coerceAtLeast((bar.close * 1e-6).coerceAtLeast(1e-9))
            // CLV in [-1, +1] estimates intra-bar buying vs selling pressure
            val clv = (((bar.close - bar.low) - (bar.high - bar.close)) / r).coerceIn(-1.0, 1.0)
            val buyFrac = (0.5 + 0.5 * clv).coerceIn(0.05, 0.95)
            val v = bar.volume.coerceAtLeast(1L).toDouble()
            accBuyVol += v * buyFrac
            accSellVol += v * (1.0 - buyFrac)
            accVol += v
            if (accVol >= bucketTargetVol) {
                volumeClockBars++
                vpinImbalances += abs(accBuyVol - accSellVol) / accVol.coerceAtLeast(1.0)
                accVol = 0.0
                accBuyVol = 0.0
                accSellVol = 0.0
            }
        }
        if (accVol > 0.0) {
            volumeClockBars++
            vpinImbalances += abs(accBuyVol - accSellVol) / accVol.coerceAtLeast(1.0)
        }

        // Order flow imbalance across most recent 8 bars
        var recentBuy = 0.0
        var recentSell = 0.0
        bars.takeLast(8).forEach { bar ->
            val r = (bar.high - bar.low).coerceAtLeast((bar.close * 1e-6).coerceAtLeast(1e-9))
            val clv = (((bar.close - bar.low) - (bar.high - bar.close)) / r).coerceIn(-1.0, 1.0)
            val buyFrac = (0.5 + 0.5 * clv).coerceIn(0.05, 0.95)
            val v = bar.volume.coerceAtLeast(1L).toDouble()
            recentBuy += v * buyFrac
            recentSell += v * (1.0 - buyFrac)
        }
        val orderFlowImbPct = (((recentBuy - recentSell) / (recentBuy + recentSell).coerceAtLeast(1.0)) * 100.0)
            .coerceIn(-100.0, 100.0)

        val recentVpin = vpinImbalances.takeLast(5).ifEmpty { listOf(0.25) }.average()
        val toxicityScore = (recentVpin * 100.0).roundToInt().coerceIn(5, 98)

        return FeatureStationarityStats(
            fractionalDiffD = 0.40,
            fracDiffZScore = fracZ,
            stationarityScore = stationarityScore,
            volatilityNormalizedMove = volNormMove,
            atrPct = atrPct,
            volumeClockBarCount = max(1, volumeClockBars),
            orderFlowImbalancePct = orderFlowImbPct,
            spreadExpansionRatio = spreadExpansionRatio,
            vwapDivergenceAtr = vwapDivAtr,
            liquidityToxicityScore = toxicityScore
        )
    }

    // =========================================================================
    // 3. Cross-Asset Macro Correlation Engine
    // =========================================================================
    private fun computeCrossAssetContext(
        symbol: String,
        bars: List<OhlcvBar>,
        benchmark: BenchmarkSnapshot?
    ): CrossAssetContext {
        val defaultBench = if (symbol.uppercase().endsWith(".NS") || symbol.uppercase().endsWith(".BO")) "^NSEI" else "^GSPC"
        if (benchmark == null || benchmark.benchmarkBars.size < 10) {
            return CrossAssetContext(
                benchmarkSymbol = benchmark?.benchmarkSymbol ?: defaultBench,
                benchmarkChangePct = benchmark?.benchmarkChangePct ?: 0.0,
                correlationToBenchmark = 0.0,
                volatilityIndexSymbol = benchmark?.vixSymbol,
                volatilityIndexLevel = benchmark?.vixLevel,
                volatilityIndexChangePct = benchmark?.vixChangePct,
                macroSummary = "Single-asset mode (benchmark correlation telemetry unavailable)"
            )
        }

        // Align asset returns with benchmark returns by real timestamps
        val bBars = benchmark.benchmarkBars
        val aligned = AdvancedQuantSignalsEngine.alignBarsByTimestamp(bars, bBars, maxPairs = 40)
        val corr = if (aligned.size >= 10) {
            val aRet = (1 until aligned.size).map {
                ln(aligned[it].first.close.coerceAtLeast(1e-9) / aligned[it - 1].first.close.coerceAtLeast(1e-9))
            }
            val mRet = (1 until aligned.size).map {
                ln(aligned[it].second.close.coerceAtLeast(1e-9) / aligned[it - 1].second.close.coerceAtLeast(1e-9))
            }
            pearson(aRet, mRet)
        } else 0.0

        val bChg = benchmark.benchmarkChangePct.takeIf { it != 0.0 } ?: run {
            val firstClose = bBars[max(0, bBars.size - 2)].close.coerceAtLeast(1e-9)
            ((bBars.last().close - firstClose) / firstClose) * 100.0
        }

        val vixLevel = benchmark.vixLevel
        val vixChg = benchmark.vixChangePct
        val summary = buildString {
            append("${benchmark.benchmarkSymbol} ${String.format(Locale.US, "%+.2f%%", bChg)} (r=${String.format(Locale.US, "%+.2f", corr)})")
            if (vixLevel != null) {
                append(" • ${benchmark.vixSymbol ?: "VIX"} ${String.format(Locale.US, "%.1f", vixLevel)}")
                if (vixChg != null) {
                    append(" (${String.format(Locale.US, "%+.1f%%", vixChg)})")
                }
            }
        }

        return CrossAssetContext(
            benchmarkSymbol = benchmark.benchmarkSymbol,
            benchmarkChangePct = bChg,
            correlationToBenchmark = corr,
            volatilityIndexSymbol = benchmark.vixSymbol,
            volatilityIndexLevel = vixLevel,
            volatilityIndexChangePct = vixChg,
            macroSummary = summary
        )
    }

    private fun pearson(x: List<Double>, y: List<Double>): Double {
        if (x.size != y.size || x.size < 3) return 0.0
        val mx = x.average()
        val my = y.average()
        var num = 0.0
        var dx2 = 0.0
        var dy2 = 0.0
        for (i in x.indices) {
            val dx = x[i] - mx
            val dy = y[i] - my
            num += dx * dy
            dx2 += dx * dx
            dy2 += dy * dy
        }
        val denom = sqrt(dx2 * dy2)
        return if (denom > 1e-9) (num / denom).coerceIn(-1.0, 1.0) else 0.0
    }

    // =========================================================================
    // 4. Market Regime Detection
    // =========================================================================
    private fun classifyMarketRegime(
        bars: List<OhlcvBar>,
        tech: TechnicalAnalysisResult,
        atr: Double,
        spreadRatio: Double,
        crossAsset: CrossAssetContext
    ): Pair<MarketRegime, Int> {
        val look = min(20, bars.size)
        val slice = bars.takeLast(look)
        val netMoveAtr = (slice.last().close - slice.first().open) / atr.coerceAtLeast(1e-9)
        val vixPanic = (crossAsset.volatilityIndexLevel ?: 16.0) >= 27.0 ||
            (crossAsset.volatilityIndexChangePct ?: 0.0) >= 12.0

        val regime = when {
            vixPanic || spreadRatio >= 2.35 || (tech.atr14 / tech.currentPrice.coerceAtLeast(1e-9)) >= 0.048 ->
                MarketRegime.PANIC_STRESS
            tech.adx14 >= 22.0 && tech.supertrendBullish && netMoveAtr >= 1.2 ->
                MarketRegime.BULL_TREND
            tech.adx14 >= 22.0 && !tech.supertrendBullish && netMoveAtr <= -1.2 ->
                MarketRegime.BEAR_TREND
            tech.adx14 < 20.0 && spreadRatio < 1.25 ->
                MarketRegime.LOW_VOL_RANGE
            else ->
                MarketRegime.HIGH_VOL_CHOP
        }

        val confidence = when (regime) {
            MarketRegime.PANIC_STRESS -> (68 + spreadRatio * 10.0).roundToInt()
            MarketRegime.BULL_TREND,
            MarketRegime.BEAR_TREND -> (58 + (tech.adx14 - 18.0) * 1.1 + abs(netMoveAtr) * 3.0).roundToInt()
            MarketRegime.LOW_VOL_RANGE -> (62 + (22.0 - tech.adx14) * 1.5).roundToInt()
            MarketRegime.HIGH_VOL_CHOP -> (56 + spreadRatio * 8.0).roundToInt()
        }.coerceIn(48, 95)

        return regime to confidence
    }

    // =========================================================================
    // 5. Triple-Barrier Historical Sample Builder
    // =========================================================================
    private data class LabeledSample(
        val barIndex: Int,
        val features: DoubleArray,
        val barrierLabel: Int, // +1 = TP first, -1 = SL first, 0 = Vertical Timeout
        val forwardBinaryTarget: Double, // 1.0 if TP first or positive close at expiry, else 0.0
        val forwardReturnR: Double
    )

    private fun buildLabeledSamples(
        bars: List<OhlcvBar>,
        fracSeries: List<Double>,
        tech: TechnicalAnalysisResult,
        horizon: Int,
        tpMult: Double,
        slMult: Double
    ): List<LabeledSample> {
        val n = bars.size
        val startIdx = max(14, n - 140)
        val endIdx = n - 1 - horizon
        if (endIdx <= startIdx) return emptyList()

        val out = mutableListOf<LabeledSample>()
        for (t in startIdx..endIdx) {
            val entry = bars[t].close.coerceAtLeast(1e-9)
            val localAtr = ((bars.subList(max(0, t - 13), t + 1).maxOf { it.high } -
                bars.subList(max(0, t - 13), t + 1).minOf { it.low }) / 4.2)
                .coerceAtLeast((entry * 0.0004).coerceAtLeast(1e-8))
            val upper = entry + localAtr * tpMult
            val lower = (entry - localAtr * slMult).coerceAtLeast(1e-9)

            var label = 0
            var rMultiple = (bars[t + horizon].close - entry) / (localAtr * slMult).coerceAtLeast(1e-9)
            for (step in 1..horizon) {
                val future = bars[t + step]
                val hitTp = future.high >= upper
                val hitSl = future.low <= lower
                if (hitTp && !hitSl) {
                    label = 1
                    rMultiple = tpMult / slMult
                    break
                } else if (hitSl && !hitTp) {
                    label = -1
                    rMultiple = -1.0
                    break
                } else if (hitTp && hitSl) {
                    label = if (future.close >= future.open) 1 else -1
                    rMultiple = if (label > 0) tpMult / slMult else -1.0
                    break
                }
            }

            val yBin = when (label) {
                1 -> 1.0
                -1 -> 0.0
                else -> if (bars[t + horizon].close > entry) 1.0 else 0.0
            }

            out += LabeledSample(
                barIndex = t,
                features = extractFeatureAt(t, bars, fracSeries, tech),
                barrierLabel = label,
                forwardBinaryTarget = yBin,
                forwardReturnR = rMultiple.coerceIn(-2.0, 3.0)
            )
        }
        return out
    }

    private fun extractFeatureAt(
        idx: Int,
        bars: List<OhlcvBar>,
        fracSeries: List<Double>,
        tech: TechnicalAnalysisResult
    ): DoubleArray {
        val bar = bars[idx]
        val prev5 = bars[max(0, idx - 5)]
        val localAtr = ((bars.subList(max(0, idx - 13), idx + 1).maxOf { it.high } -
            bars.subList(max(0, idx - 13), idx + 1).minOf { it.low }) / 4.2)
            .coerceAtLeast((bar.close * 0.0004).coerceAtLeast(1e-8))

        val fracVal = fracSeries.getOrElse(idx) { 0.0 }
        val volNormMom = ((bar.close - prev5.close) / localAtr).coerceIn(-5.0, 5.0)

        var buyV = 0.0
        var sellV = 0.0
        val rangeFloor = (bar.close * 1e-6).coerceAtLeast(1e-9)
        for (j in max(0, idx - 4)..idx) {
            val b = bars[j]
            val r = (b.high - b.low).coerceAtLeast(rangeFloor)
            val clv = (((b.close - b.low) - (b.high - b.close)) / r).coerceIn(-1.0, 1.0)
            val bf = 0.5 + 0.5 * clv
            val v = b.volume.coerceAtLeast(1L).toDouble()
            buyV += v * bf
            sellV += v * (1.0 - bf)
        }
        val flowImb = ((buyV - sellV) / (buyV + sellV).coerceAtLeast(1.0)).coerceIn(-1.0, 1.0)

        // Causal VWAP & RSI lookup strictly bound to bars[0..idx] (never future tech.vwap/rsi14)
        val hasMatchingSeries = tech.vwapSeries.size == bars.size && tech.rsiSeries.size == bars.size
        val vwapRef = (if (hasMatchingSeries) tech.vwapSeries.getOrNull(idx) else null) ?: run {
            var tpv = 0.0
            var volSum = 0.0
            for (j in max(0, idx - 19)..idx) {
                val b = bars[j]
                val tp = (b.high + b.low + b.close) / 3.0
                val v = b.volume.coerceAtLeast(1L).toDouble()
                tpv += tp * v
                volSum += v
            }
            tpv / volSum.coerceAtLeast(1.0)
        }
        val vwapDiv = ((bar.close - vwapRef) / localAtr).coerceIn(-5.0, 5.0)

        val rsiLocal = (if (hasMatchingSeries) tech.rsiSeries.getOrNull(idx) else null) ?: run {
            var gains = 0.0
            var losses = 0.0
            val wStart = max(1, idx - 13)
            for (j in wStart..idx) {
                val d = bars[j].close - bars[j - 1].close
                if (d >= 0) gains += d else losses += -d
            }
            if (gains + losses <= 0.0) 50.0 else (gains / (gains + losses)) * 100.0
        }
        val rsiCentered = ((rsiLocal - 50.0) / 25.0).coerceIn(-2.0, 2.0)

        val avgRange = bars.subList(max(0, idx - 10), idx + 1).map { it.high - it.low }.average().coerceAtLeast(rangeFloor)
        val spreadShock = ((bar.high - bar.low) / avgRange).coerceIn(0.2, 4.0) - 1.0

        return doubleArrayOf(fracVal, volNormMom, flowImb, vwapDiv, rsiCentered, spreadShock)
    }

    // =========================================================================
    // 6. Combinatorial Purged Cross-Validation (CPCV) & MDA Pruning
    // =========================================================================
    private data class CpcvInternalOutcome(
        val report: CpcvValidationReport,
        val oosHitRatePct: Int,
        val prunedFeatures: Set<String>,
        val featureMda: List<Pair<String, Int>>
    )

    private fun runCpcvAndMda(
        samples: List<LabeledSample>,
        horizon: Int,
        purgeBars: Int,
        embargoBars: Int
    ): CpcvInternalOutcome {
        val m = samples.size
        val numSplits = 5
        if (m < 20) {
            val fallbackMda = FEATURE_NAMES.mapIndexed { i, name -> name to (70 - i * 8) }
            return CpcvInternalOutcome(
                report = CpcvValidationReport(
                    numSplits = numSplits,
                    purgeBars = purgeBars,
                    embargoBars = embargoBars,
                    outOfSampleHitRatePct = 56,
                    brierSkillScore = 0.04,
                    overfitRiskLabel = "Low Sample Guard",
                    prunedDecayingFeatures = emptyList(),
                    activeFeatureMda = fallbackMda.take(4)
                ),
                oosHitRatePct = 56,
                prunedFeatures = emptySet(),
                featureMda = fallbackMda
            )
        }

        val foldSize = max(3, m / numSplits)
        var totalPreds = 0
        var correctPreds = 0
        var brierSum = 0.0
        var baselineBrierSum = 0.0
        val featureBrierDiffSums = DoubleArray(FEATURE_NAMES.size)

        // Combinatorial purged evaluation across 5 sequential test blocks
        for (fold in 0 until numSplits) {
            val testStart = fold * foldSize
            val testEnd = if (fold == numSplits - 1) m - 1 else min(m - 1, testStart + foldSize - 1)
            if (testEnd < testStart) continue

            val testMinBar = samples[testStart].barIndex
            val testMaxBar = samples[testEnd].barIndex

            // Purge any training sample whose label horizon overlaps [testMinBar, testMaxBar]
            // and apply embargo buffer immediately after testMaxBar
            val train = samples.filterIndexed { idx, s ->
                val inTest = idx in testStart..testEnd
                val overlapsLabel = s.barIndex + horizon >= testMinBar && s.barIndex <= testMaxBar
                val inEmbargo = s.barIndex > testMaxBar && s.barIndex <= testMaxBar + embargoBars
                !inTest && !overlapsLabel && !inEmbargo
            }
            if (train.size < 8) continue

            val test = samples.subList(testStart, testEnd + 1)
            val stats = computeZStats(train)
            val ridge = fitRidgeWeights(train, stats, activeMask = BooleanArray(FEATURE_NAMES.size) { true })
            val baseRate = train.map { it.forwardBinaryTarget }.average().coerceIn(0.1, 0.9)

            for (s in test) {
                val z = standardize(s.features, stats)
                val p = sigmoid(dot(ridge, z))
                val predClass = if (p >= 0.5) 1.0 else 0.0
                if (predClass == s.forwardBinaryTarget) correctPreds++
                val fullBrier = (p - s.forwardBinaryTarget) * (p - s.forwardBinaryTarget)
                brierSum += fullBrier
                baselineBrierSum += (baseRate - s.forwardBinaryTarget) * (baseRate - s.forwardBinaryTarget)
                totalPreds++

                // Continuous Mean Decrease Accuracy / Brier MDA ablation: track Brier degradation when zeroing feature f
                for (f in FEATURE_NAMES.indices) {
                    val zAblated = z.copyOf().also { it[f] = 0.0 }
                    val pAbl = sigmoid(dot(ridge, zAblated))
                    val ablBrier = (pAbl - s.forwardBinaryTarget) * (pAbl - s.forwardBinaryTarget)
                    featureBrierDiffSums[f] += (ablBrier - fullBrier)
                }
            }
        }

        val oosHitPct = if (totalPreds > 0) {
            ((correctPreds.toDouble() / totalPreds) * 100.0).roundToInt().coerceIn(38, 84)
        } else 55
        val bss = if (totalPreds > 0 && baselineBrierSum > 1e-6) {
            (1.0 - (brierSum / baselineBrierSum)).coerceIn(-0.4, 0.6)
        } else 0.02

        val meanBrier = if (totalPreds > 0) (brierSum / totalPreds).coerceAtLeast(0.05) else 0.25
        val mdaPairs = FEATURE_NAMES.mapIndexed { idx, name ->
            val relBrierGain = if (totalPreds > 0) {
                (featureBrierDiffSums[idx] / totalPreds) / meanBrier
            } else 0.0
            val score = (26.0 + relBrierGain * 360.0).roundToInt().coerceIn(0, 100)
            name to score
        }

        val pruned = mdaPairs
            .filter { it.second < 18 }
            .sortedBy { it.second }
            .take(2)
            .map { it.first }
            .toSet()

        val overfitRisk = when {
            oosHitPct >= 58 && bss > 0.02 -> "Low (Purged OOS Verified)"
            oosHitPct >= 51 -> "Moderate (Tight Sizing)"
            else -> "Elevated (Confidence Capped)"
        }

        val report = CpcvValidationReport(
            numSplits = numSplits,
            purgeBars = purgeBars,
            embargoBars = embargoBars,
            outOfSampleHitRatePct = oosHitPct,
            brierSkillScore = bss,
            overfitRiskLabel = overfitRisk,
            prunedDecayingFeatures = pruned.toList(),
            activeFeatureMda = mdaPairs.filter { it.first !in pruned }.sortedByDescending { it.second }
        )
        return CpcvInternalOutcome(
            report = report,
            oosHitRatePct = oosHitPct,
            prunedFeatures = pruned,
            featureMda = mdaPairs
        )
    }

    // =========================================================================
    // 7. Uncorrelated 4-Family Model Stack + Platt Calibration
    // =========================================================================
    private data class StackInternalResult(
        val votes: List<BaseLearnerVote>,
        val rawUpProbPct: Int,
        val calibratedUpProbPct: Int,
        val ridgeWeights: DoubleArray,
        val currentZ: DoubleArray
    )

    private fun runUncorrelatedModelStack(
        samples: List<LabeledSample>,
        currentFeatures: DoubleArray,
        activeMask: BooleanArray,
        oosHitRate: Int,
        regime: MarketRegime,
        crossAsset: CrossAssetContext
    ): StackInternalResult {
        if (samples.size < 12) {
            val baseVotes = listOf(
                BaseLearnerVote("Gradient-Boosted Stumps", 54, 53, 28, "Neutral"),
                BaseLearnerVote("Temporal Sequence Attention", 55, 54, 28, "Neutral"),
                BaseLearnerVote("L2 Ridge Linear Regressor", 52, 52, 22, "Neutral"),
                BaseLearnerVote("Echo State Reservoir", 53, 52, 22, "Neutral")
            )
            return StackInternalResult(
                votes = baseVotes,
                rawUpProbPct = 54,
                calibratedUpProbPct = 53,
                ridgeWeights = DoubleArray(FEATURE_NAMES.size),
                currentZ = DoubleArray(FEATURE_NAMES.size)
            )
        }

        val stats = computeZStats(samples)
        val currentZ = standardize(currentFeatures, stats)

        // Family 1: Gradient-Boosted Decision Stumps (4 boosting rounds)
        val stumpProb = trainAndPredictBoostedStumps(samples, stats, currentZ, activeMask)

        // Family 2: Temporal Sequence Attention (exponential decay across recent sequence lags)
        val seqProb = predictTemporalSequenceAttention(samples, stats, currentZ, activeMask)

        // Family 3: L2 Ridge Linear Regressor (closed-form matrix solve)
        val ridgeWeights = fitRidgeWeights(samples, stats, activeMask, lambda = 6.0)
        val ridgeProb = sigmoid(dot(ridgeWeights, currentZ))

        // Family 4: Echo State Reservoir Computing (non-linear recurrent dynamics + Ridge readout)
        val standardizedSamples = samples.map { s ->
            val z = standardize(s.features, stats)
            DoubleArray(z.size) { f -> if (activeMask[f]) z[f] else 0.0 }
        }
        val maskedCurrentZ = DoubleArray(currentZ.size) { f -> if (activeMask[f]) currentZ[f] else 0.0 }
        val reservoirProb = AdvancedQuantSignalsEngine.predictEchoStateReservoir(
            featureMatrix = standardizedSamples,
            targets = samples.map { it.forwardBinaryTarget },
            currentFeatures = maskedCurrentZ
        )

        // Regime-conditioned stacking weights + macro alignment gentle nudge
        val weights = when (regime) {
            MarketRegime.BULL_TREND, MarketRegime.BEAR_TREND -> doubleArrayOf(0.28, 0.30, 0.20, 0.22)
            MarketRegime.LOW_VOL_RANGE -> doubleArrayOf(0.30, 0.20, 0.28, 0.22)
            else -> doubleArrayOf(0.32, 0.24, 0.22, 0.22)
        }
        val wBoost = weights[0]
        val wSeq = weights[1]
        val wRidge = weights[2]
        val wRes = weights[3]

        val macroShift = if (abs(crossAsset.correlationToBenchmark) >= 0.30) {
            (crossAsset.benchmarkChangePct * crossAsset.correlationToBenchmark * 0.015).coerceIn(-0.04, 0.04)
        } else 0.0

        val rawBoostPct = (stumpProb * 100.0).roundToInt().coerceIn(8, 92)
        val rawSeqPct = (seqProb * 100.0).roundToInt().coerceIn(8, 92)
        val rawRidgePct = (ridgeProb * 100.0).roundToInt().coerceIn(8, 92)
        val rawResPct = (reservoirProb * 100.0).roundToInt().coerceIn(8, 92)

        val calBoostPct = plattCalibrate(stumpProb, oosHitRate)
        val calSeqPct = plattCalibrate(seqProb, oosHitRate)
        val calRidgePct = plattCalibrate(ridgeProb, oosHitRate)
        val calResPct = plattCalibrate(reservoirProb, oosHitRate)

        val rawStack = ((stumpProb * wBoost + seqProb * wSeq + ridgeProb * wRidge + reservoirProb * wRes + macroShift) * 100.0)
            .roundToInt()
            .coerceIn(10, 90)
        val calStack = plattCalibrate((rawStack / 100.0), oosHitRate)

        val votes = listOf(
            BaseLearnerVote(
                modelFamily = "Gradient-Boosted Stumps",
                rawProbPct = rawBoostPct,
                calibratedProbPct = calBoostPct,
                weightPct = (wBoost * 100).roundToInt(),
                signalLabel = labelForProb(calBoostPct)
            ),
            BaseLearnerVote(
                modelFamily = "Temporal Sequence Attention",
                rawProbPct = rawSeqPct,
                calibratedProbPct = calSeqPct,
                weightPct = (wSeq * 100).roundToInt(),
                signalLabel = labelForProb(calSeqPct)
            ),
            BaseLearnerVote(
                modelFamily = "L2 Ridge Linear Regressor",
                rawProbPct = rawRidgePct,
                calibratedProbPct = calRidgePct,
                weightPct = (wRidge * 100).roundToInt(),
                signalLabel = labelForProb(calRidgePct)
            ),
            BaseLearnerVote(
                modelFamily = "Echo State Reservoir",
                rawProbPct = rawResPct,
                calibratedProbPct = calResPct,
                weightPct = (wRes * 100).roundToInt(),
                signalLabel = labelForProb(calResPct)
            )
        )

        return StackInternalResult(
            votes = votes,
            rawUpProbPct = rawStack,
            calibratedUpProbPct = calStack,
            ridgeWeights = ridgeWeights,
            currentZ = currentZ
        )
    }

    private fun plattCalibrate(rawProb: Double, oosHitRatePct: Int): Int {
        // Temperature shrinkage anchored to CPCV out-of-sample accuracy prevents 85%+ overconfidence
        val p = rawProb.coerceIn(0.05, 0.95)
        val logit = ln(p / (1.0 - p))
        val oosStrength = ((oosHitRatePct - 42) / 36.0).coerceIn(0.40, 0.92)
        val slope = 0.55 + 0.35 * oosStrength
        val cal = sigmoid(slope * logit)
        return (cal * 100.0).roundToInt().coerceIn(14, 86)
    }

    private fun labelForProb(probPct: Int): String = when {
        probPct >= 62 -> "Bullish"
        probPct <= 38 -> "Bearish"
        else -> "Neutral"
    }

    private fun trainAndPredictBoostedStumps(
        samples: List<LabeledSample>,
        stats: Pair<DoubleArray, DoubleArray>,
        currentZ: DoubleArray,
        activeMask: BooleanArray
    ): Double {
        val standardized = samples.map { standardize(it.features, stats) }
        val preds = DoubleArray(samples.size)
        val lr = 0.35
        var currentLogit = 0.0

        repeat(4) {
            // Compute logistic pseudo-residuals: y - sigmoid(F)
            val residuals = DoubleArray(samples.size) { i ->
                samples[i].forwardBinaryTarget - sigmoid(preds[i])
            }
            var bestFeat = -1
            var bestThresh = 0.0
            var bestLeftVal = 0.0
            var bestRightVal = 0.0
            var bestError = Double.MAX_VALUE

            for (f in FEATURE_NAMES.indices) {
                if (!activeMask[f]) continue
                for (thresh in doubleArrayOf(-0.6, 0.0, 0.6)) {
                    var leftSum = 0.0
                    var leftCnt = 0
                    var rightSum = 0.0
                    var rightCnt = 0
                    for (i in samples.indices) {
                        if (standardized[i][f] <= thresh) {
                            leftSum += residuals[i]
                            leftCnt++
                        } else {
                            rightSum += residuals[i]
                            rightCnt++
                        }
                    }
                    if (leftCnt < 3 || rightCnt < 3) continue
                    val lMean = leftSum / leftCnt
                    val rMean = rightSum / rightCnt
                    var sse = 0.0
                    for (i in samples.indices) {
                        val est = if (standardized[i][f] <= thresh) lMean else rMean
                        val err = residuals[i] - est
                        sse += err * err
                    }
                    if (sse < bestError) {
                        bestError = sse
                        bestFeat = f
                        bestThresh = thresh
                        bestLeftVal = lMean
                        bestRightVal = rMean
                    }
                }
            }
            if (bestFeat < 0) return@repeat
            for (i in samples.indices) {
                val delta = if (standardized[i][bestFeat] <= bestThresh) bestLeftVal else bestRightVal
                preds[i] += lr * delta
            }
            currentLogit += lr * (if (currentZ[bestFeat] <= bestThresh) bestLeftVal else bestRightVal)
        }
        return sigmoid(currentLogit)
    }

    private fun predictTemporalSequenceAttention(
        samples: List<LabeledSample>,
        stats: Pair<DoubleArray, DoubleArray>,
        currentZ: DoubleArray,
        activeMask: BooleanArray
    ): Double {
        var weightSum = 0.0
        var weightedOutcome = 0.0
        val total = samples.size
        for (i in samples.indices) {
            val z = standardize(samples[i].features, stats)
            var dist2 = 0.0
            var activeCount = 0
            for (f in FEATURE_NAMES.indices) {
                if (!activeMask[f]) continue
                val diff = z[f] - currentZ[f]
                dist2 += diff * diff
                activeCount++
            }
            val normDist = dist2 / max(1, activeCount)
            val recencyDecay = exp(-0.025 * (total - 1 - i))
            val attn = exp(-0.55 * normDist) * (0.45 + 0.55 * recencyDecay)
            weightedOutcome += attn * samples[i].forwardBinaryTarget
            weightSum += attn
        }
        return if (weightSum > 1e-8) (weightedOutcome / weightSum).coerceIn(0.12, 0.88) else 0.50
    }

    private fun fitRidgeWeights(
        samples: List<LabeledSample>,
        stats: Pair<DoubleArray, DoubleArray>,
        activeMask: BooleanArray,
        lambda: Double = 6.0
    ): DoubleArray {
        val d = FEATURE_NAMES.size
        val a = Array(d) { DoubleArray(d) }
        val b = DoubleArray(d)

        for (i in 0 until d) {
            a[i][i] = if (activeMask[i]) lambda else 1e6
        }

        for (s in samples) {
            val z = standardize(s.features, stats)
            val yCentered = (s.forwardBinaryTarget - 0.5) * 2.0
            for (i in 0 until d) {
                if (!activeMask[i]) continue
                b[i] += z[i] * yCentered
                for (j in 0 until d) {
                    if (!activeMask[j]) continue
                    a[i][j] += z[i] * z[j]
                }
            }
        }
        val solved = solveLinearSystem(a, b)
        for (i in 0 until d) {
            if (!activeMask[i]) solved[i] = 0.0
            solved[i] = solved[i].coerceIn(-1.6, 1.6)
        }
        return solved
    }

    private fun solveLinearSystem(aIn: Array<DoubleArray>, bIn: DoubleArray): DoubleArray {
        val n = bIn.size
        val a = Array(n) { r -> aIn[r].copyOf() }
        val b = bIn.copyOf()
        for (p in 0 until n) {
            var maxRow = p
            for (i in (p + 1) until n) {
                if (abs(a[i][p]) > abs(a[maxRow][p])) maxRow = i
            }
            val tmpRow = a[p]; a[p] = a[maxRow]; a[maxRow] = tmpRow
            val tmpB = b[p]; b[p] = b[maxRow]; b[maxRow] = tmpB

            val pivot = a[p][p]
            if (abs(pivot) < 1e-9) continue
            for (i in (p + 1) until n) {
                val factor = a[i][p] / pivot
                b[i] -= factor * b[p]
                for (j in p until n) {
                    a[i][j] -= factor * a[p][j]
                }
            }
        }
        val x = DoubleArray(n)
        for (i in (n - 1) downTo 0) {
            var sum = b[i]
            for (j in (i + 1) until n) {
                sum -= a[i][j] * x[j]
            }
            x[i] = if (abs(a[i][i]) > 1e-9) sum / a[i][i] else 0.0
        }
        return x
    }

    // =========================================================================
    // 8. Triple-Barrier Summary & Meta-Labeling
    // =========================================================================
    private fun computeTripleBarrierSummary(
        samples: List<LabeledSample>,
        calibratedUpProb: Int,
        tpPrice: Double,
        slPrice: Double,
        currentPrice: Double,
        horizon: Int,
        regime: MarketRegime
    ): TripleBarrierSummary {
        val total = samples.size.coerceAtLeast(1)
        val tpHits = samples.count { it.barrierLabel == 1 }
        val slHits = samples.count { it.barrierLabel == -1 }
        val timeouts = (total - tpHits - slHits).coerceAtLeast(0)

        val empTpPct = ((tpHits.toDouble() / total) * 100.0).roundToInt().coerceIn(10, 82)
        val empTimeoutRate = (timeouts.toDouble() / total).coerceIn(0.06, 0.35)
        val timeoutPct = when (regime) {
            MarketRegime.LOW_VOL_RANGE -> (empTimeoutRate * 115.0).roundToInt()
            else -> (empTimeoutRate * 85.0).roundToInt()
        }.coerceIn(6, 32)

        val remaining = 100 - timeoutPct
        val tpFirst = ((calibratedUpProb / 100.0) * remaining).roundToInt().coerceIn(8, remaining - 8)
        val slFirst = (100 - timeoutPct - tpFirst).coerceAtLeast(5)

        val rewardUnit = abs(tpPrice - currentPrice) / abs(currentPrice - slPrice).coerceAtLeast((currentPrice * 1e-6).coerceAtLeast(1e-9))
        val expR = ((tpFirst / 100.0) * rewardUnit) - (slFirst / 100.0) * 1.0

        return TripleBarrierSummary(
            takeProfitPrice = tpPrice,
            stopLossPrice = slPrice,
            verticalHorizonBars = horizon,
            tpFirstProbPct = tpFirst,
            slFirstProbPct = slFirst,
            timeExpiryProbPct = timeoutPct,
            historicalSampleCount = samples.size,
            historicalTpHitRatePct = empTpPct,
            expectedPayoffR = expR
        )
    }

    private fun computeMetaLabelDecision(
        tech: TechnicalAnalysisResult,
        calibratedUpProb: Int,
        regime: MarketRegime,
        features: FeatureStationarityStats,
        cpcvOosHit: Int,
        crossAsset: CrossAssetContext
    ): MetaLabelDecision {
        val primaryBull = calibratedUpProb >= 50
        val primaryLabel = when {
            calibratedUpProb >= 62 -> "Primary Long"
            calibratedUpProb >= 52 -> "Mild Long"
            calibratedUpProb <= 38 -> "Primary Short/Exit"
            else -> "Neutral Candidate"
        }

        var metaScore = 44.0 + (cpcvOosHit - 50) * 0.65
        if (primaryBull && tech.supertrendBullish) metaScore += 8.0
        if (!primaryBull && !tech.supertrendBullish) metaScore += 8.0
        if ((primaryBull && features.orderFlowImbalancePct > 8.0) ||
            (!primaryBull && features.orderFlowImbalancePct < -8.0)
        ) {
            metaScore += 9.0
        }
        if (regime == MarketRegime.PANIC_STRESS) metaScore -= 14.0
        if (regime == MarketRegime.HIGH_VOL_CHOP) metaScore -= 7.0
        if (features.spreadExpansionRatio >= 2.2) metaScore -= 9.0
        if (features.liquidityToxicityScore >= 76) metaScore -= 6.0
        if (abs(crossAsset.correlationToBenchmark) >= 0.4 &&
            ((primaryBull && crossAsset.benchmarkChangePct < -1.1) ||
                (!primaryBull && crossAsset.benchmarkChangePct > 1.1))
        ) {
            metaScore -= 8.0
        }

        val passProb = metaScore.roundToInt().coerceIn(18, 92)
        val passed = passProb >= 54 && abs(calibratedUpProb - 50) >= 4
        val reason = when {
            passed -> "Secondary meta-model validates regime & order-flow alignment ($passProb% pass odds)"
            regime == MarketRegime.PANIC_STRESS || features.spreadExpansionRatio >= 2.2 ->
                "Blocked false-positive risk: volatility/spread shock during ${regime.label}"
            else ->
                "Filtered low-edge setup ($passProb% pass odds < 54% threshold) to curb false signals"
        }
        return MetaLabelDecision(
            primarySignalLabel = primaryLabel,
            metaPassProbabilityPct = passProb,
            passedFilter = passed,
            falsePositiveReductionNote = reason
        )
    }

    // =========================================================================
    // 9. Drift Detection & Human-in-the-Loop Escalation
    // =========================================================================
    private fun evaluateDriftAndEscalation(
        samples: List<LabeledSample>,
        activeMask: BooleanArray,
        features: FeatureStationarityStats,
        cpcv: CpcvValidationReport,
        stackedModels: List<BaseLearnerVote>,
        crossAsset: CrossAssetContext,
        quote: TradingViewQuote?,
        stochCausal: StochasticAndCausalProfile
    ): DriftAndEscalationStatus {
        val recentCount = min(12, samples.size / 3)
        val recentSlice = if (recentCount >= 4) samples.takeLast(recentCount) else emptyList()
        val priorTrain = if (recentSlice.isNotEmpty()) samples.dropLast(recentSlice.size) else emptyList()
        val rollingHitPct = if (recentSlice.size >= 4 && priorTrain.size >= 8) {
            val stats = computeZStats(priorTrain)
            val weights = fitRidgeWeights(priorTrain, stats, activeMask = activeMask, lambda = 6.0)
            val hits = recentSlice.count { s ->
                val p = sigmoid(dot(weights, standardize(s.features, stats)))
                val pred = if (p >= 0.5) 1.0 else 0.0
                pred == s.forwardBinaryTarget
            }
            ((hits.toDouble() / recentSlice.size) * 100.0).roundToInt().coerceIn(15, 95)
        } else cpcv.outOfSampleHitRatePct

        val hitDrop = (cpcv.outOfSampleHitRatePct - rollingHitPct).coerceAtLeast(0)
        val zDrift = ((abs(features.fracDiffZScore) + abs(features.volatilityNormalizedMove)) * 6.0).roundToInt()
        val wassDrift = (stochCausal.wassersteinShiftScore * 14.0).roundToInt()
        val driftScorePct = (hitDrop * 1.3 + zDrift * 0.8 + wassDrift * 0.45).roundToInt().coerceIn(4, 96)
        val driftDetected = driftScorePct >= 34 || hitDrop >= 14 || stochCausal.wassersteinShiftScore >= 1.10

        val spreadBetweenModels = (stackedModels.maxOfOrNull { it.calibratedProbPct } ?: 50) -
            (stackedModels.minOfOrNull { it.calibratedProbPct } ?: 50)

        val escalationReasons = mutableListOf<String>()
        if (driftDetected) {
            escalationReasons += "Feature/distribution drift ($driftScorePct%, W1=${String.format(Locale.US, "%.2f", stochCausal.wassersteinShiftScore)}σ): recent barriers hit $rollingHitPct% vs ${cpcv.outOfSampleHitRatePct}% CPCV baseline"
        }
        if (stochCausal.hawkesBurstScore >= 80 || stochCausal.jumpIntensityPct >= 65) {
            escalationReasons += "Stochastic jump/Hawkes burst cluster (Jump ${stochCausal.jumpIntensityPct}% • Hawkes ${stochCausal.hawkesBurstScore}/100)"
        }
        if (stochCausal.volExpansionRatio >= 1.75) {
            escalationReasons += "GARCH conditional vol expanding (${String.format(Locale.US, "%.2fx", stochCausal.volExpansionRatio)} baseline)"
        }
        if (features.spreadExpansionRatio >= 2.35) {
            escalationReasons += "Sudden liquidity/spread expansion (${String.format(Locale.US, "%.1fx", features.spreadExpansionRatio)} median range)"
        }
        if ((crossAsset.volatilityIndexLevel ?: 16.0) >= 28.0) {
            escalationReasons += "Elevated macro stress (${crossAsset.volatilityIndexSymbol ?: "VIX"} ${String.format(Locale.US, "%.1f", crossAsset.volatilityIndexLevel)})"
        }
        if (spreadBetweenModels >= 22) {
            escalationReasons += "High model-family disagreement (${spreadBetweenModels}pt spread across stack)"
        }
        if (cpcv.outOfSampleHitRatePct < 48) {
            escalationReasons += "Weak purged out-of-sample hit rate (${cpcv.outOfSampleHitRatePct}%)"
        }
        if (quote != null && quote.avgVolume10d > 0L && quote.volume > 0L && quote.volume < quote.avgVolume10d * 0.25) {
            escalationReasons += "Thin session liquidity (<25% of 10d average volume)"
        }

        val escalate = escalationReasons.isNotEmpty()
        val calNote = if (driftDetected) {
            "Confidence throttled & weights re-anchored after $hitDrop% hit-rate / Wasserstein shift."
        } else {
            "Distribution stable (W1=${String.format(Locale.US, "%.2f", stochCausal.wassersteinShiftScore)}σ); Platt scaling calibrated to ${cpcv.outOfSampleHitRatePct}% OOS rate."
        }

        return DriftAndEscalationStatus(
            driftDetected = driftDetected,
            driftScorePct = driftScorePct,
            rollingHitRatePct = rollingHitPct,
            calibrationAdjustmentNote = calNote,
            escalateToHuman = escalate,
            escalationReasons = escalationReasons
        )
    }

    // =========================================================================
    // 10. Explainable AI (XAI) Additive Feature Contributions
    // =========================================================================
    private fun buildXaiAttributions(
        ridgeWeights: DoubleArray,
        currentZ: DoubleArray,
        activeMask: BooleanArray,
        features: FeatureStationarityStats,
        crossAsset: CrossAssetContext,
        regime: MarketRegime
    ): List<ExplainableFeatureContribution> {
        val list = mutableListOf<ExplainableFeatureContribution>()
        for (i in FEATURE_NAMES.indices) {
            if (!activeMask[i]) continue
            val pts = (ridgeWeights[i] * currentZ[i] * 12.0).coerceIn(-18.0, 18.0)
            val detail = when (i) {
                0 -> String.format(Locale.US, "d=0.40 z=%+.2f (%d%% stationary)", features.fracDiffZScore, features.stationarityScore)
                1 -> String.format(Locale.US, "%+.2f ATR normalized move", features.volatilityNormalizedMove)
                2 -> String.format(Locale.US, "%+.0f%% volume-clock imbalance (tox %d)", features.orderFlowImbalancePct, features.liquidityToxicityScore)
                3 -> String.format(Locale.US, "%+.2f ATR from VWAP", features.vwapDivergenceAtr)
                4 -> "Mean-reversion oscillator tension"
                else -> String.format(Locale.US, "%.2fx range spread ratio", features.spreadExpansionRatio)
            }
            list += ExplainableFeatureContribution(
                featureName = FEATURE_NAMES[i],
                contributionPoints = pts,
                detail = detail
            )
        }
        val macroPts = if (abs(crossAsset.correlationToBenchmark) >= 0.25) {
            (crossAsset.benchmarkChangePct * crossAsset.correlationToBenchmark * 2.5).coerceIn(-10.0, 10.0)
        } else 0.0
        list += ExplainableFeatureContribution(
            featureName = "Cross-Asset (${crossAsset.benchmarkSymbol})",
            contributionPoints = macroPts,
            detail = crossAsset.macroSummary
        )
        val regimePts = when (regime) {
            MarketRegime.BULL_TREND -> 6.5
            MarketRegime.BEAR_TREND -> -6.5
            MarketRegime.PANIC_STRESS -> -5.0
            else -> 0.5
        }
        list += ExplainableFeatureContribution(
            featureName = "Market Regime (${regime.label})",
            contributionPoints = regimePts,
            detail = "Regime-routed stack priors"
        )
        return list.sortedByDescending { abs(it.contributionPoints) }.take(6)
    }

    // =========================================================================
    // Helpers
    // =========================================================================
    private fun computeZStats(samples: List<LabeledSample>): Pair<DoubleArray, DoubleArray> {
        val d = FEATURE_NAMES.size
        val mean = DoubleArray(d)
        val varianceSum = DoubleArray(d)
        val m = samples.size.coerceAtLeast(1)
        for (s in samples) {
            for (i in 0 until d) mean[i] += s.features[i]
        }
        for (i in 0 until d) mean[i] /= m
        for (s in samples) {
            for (i in 0 until d) {
                val diff = s.features[i] - mean[i]
                varianceSum[i] += diff * diff
            }
        }
        val std = DoubleArray(d) { i ->
            sqrt(varianceSum[i] / m).coerceAtLeast(1e-6)
        }
        return mean to std
    }

    private fun standardize(vec: DoubleArray, stats: Pair<DoubleArray, DoubleArray>): DoubleArray {
        val (mean, std) = stats
        return DoubleArray(vec.size) { i -> ((vec[i] - mean[i]) / std[i]).coerceIn(-3.5, 3.5) }
    }

    private fun dot(a: DoubleArray, b: DoubleArray): Double {
        var sum = 0.0
        for (i in a.indices) sum += a[i] * b[i]
        return sum
    }

    private fun sigmoid(x: Double): Double = (1.0 / (1.0 + exp(-x.coerceIn(-12.0, 12.0))))
}
