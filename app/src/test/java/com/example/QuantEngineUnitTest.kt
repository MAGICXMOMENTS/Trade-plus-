package com.example

import com.example.data.model.OhlcvBar
import com.example.quant.PredictionEngine
import com.example.quant.RlTradingAgent
import com.example.quant.TechnicalIndicatorEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class QuantEngineUnitTest {

    private fun generateDeterministicUptrendBars(count: Int = 120): List<OhlcvBar> {
        var price = 100.0
        return (0 until count).map { i ->
            val drift = 0.45 + 1.2 * sin(i / 6.0)
            val open = price
            val close = (price + drift).coerceAtLeast(10.0)
            val high = maxOf(open, close) + 1.1
            val low = minOf(open, close) - 0.9
            price = close
            OhlcvBar(
                timestampSec = 1_700_000_000L + i * 86_400L,
                open = open,
                high = high,
                low = low,
                close = close,
                volume = 1_500_000L + (i * 10_000L)
            )
        }
    }

    @Test
    fun technicalIndicatorsAndTradeLevelsAreValid() {
        val bars = generateDeterministicUptrendBars()
        val res = TechnicalIndicatorEngine.analyze("NVDA", bars)

        assertEquals("NVDA", res.symbol)
        assertTrue(res.rsi14 in 0.0..100.0)
        assertTrue(res.mfi14 in 0.0..100.0)
        assertTrue(res.williamsR14 in -100.0..0.0)
        assertTrue(res.vwap > 0.0)
        assertTrue(res.supertrend > 0.0)
        assertTrue(res.atr14 > 0.0)
        assertTrue(res.stopLossLevel < res.currentPrice)
        assertTrue(res.takeProfit1 > res.currentPrice)
        assertTrue(res.takeProfit2 > res.takeProfit1)
        assertTrue(res.pivotLevels.r1 > res.pivotLevels.s1)
        assertTrue(res.fibLevels.swingHigh > res.fibLevels.swingLow)
        assertTrue(res.riskRewardRatio > 0.0)
        assertTrue(res.breakdown.size >= 10)
        assertTrue(
            res.tradeMarkers.all {
                it.barIndex in bars.indices &&
                    it.price > 0.0 &&
                    it.reason.isNotBlank() &&
                    it.score in 40..99 &&
                    (it.stopLossPrice == null || it.stopLossPrice > 0.0) &&
                    (it.targetPrice == null || it.targetPrice > 0.0)
            }
        )
    }

    @Test
    fun confluenceBuySellMarkers_detectTrendReversalsWithValidLevels() {
        // Construct a synthetic 90-bar regime: downtrend -> strong volume accumulation reversal -> uptrend -> distribution drop
        var price = 140.0
        val bars = (0 until 90).map { i ->
            val drift = when {
                i < 30 -> -1.1
                i < 60 -> +1.55
                else -> -1.35
            }
            val open = price
            val close = (price + drift).coerceAtLeast(20.0)
            val high = maxOf(open, close) + 1.2
            val low = minOf(open, close) - 1.0
            val vol = if (i in 29..36 || i in 59..66) 3_500_000L else 1_200_000L
            price = close
            OhlcvBar(
                timestampSec = 1_700_000_000L + i * 86_400L,
                open = open,
                high = high,
                low = low,
                close = close,
                volume = vol
            )
        }
        val res = TechnicalIndicatorEngine.analyze("REV", bars)
        assertTrue(res.tradeMarkers.isNotEmpty())
        assertTrue(res.tradeMarkers.any { it.isBuy })
        assertTrue(res.tradeMarkers.any { !it.isBuy })
        res.tradeMarkers.forEach { m ->
            val sl = m.stopLossPrice!!
            val tp = m.targetPrice!!
            if (m.isBuy) {
                assertTrue(sl < m.price)
                assertTrue(tp > m.price)
            } else {
                assertTrue(sl > m.price)
                assertTrue(tp < m.price)
            }
        }
    }

    @Test
    fun rlTradingAgentAndPredictionEngineProduceValidOutputs() {
        val bars = generateDeterministicUptrendBars()
        val tech = TechnicalIndicatorEngine.analyze("RELIANCE", bars, currencySymbol = "₹")
        val policy = RlTradingAgent.evaluatePolicy("RELIANCE", bars, tech)
        val prediction = PredictionEngine.predict("RELIANCE", bars, tech, policy, currencySymbol = "₹")

        assertEquals("RELIANCE", policy.symbol)
        assertTrue(policy.confidencePct in 1..100)
        assertTrue(policy.strategyEquityCurve.size >= 8)
        assertEquals(policy.strategyEquityCurve.size, policy.benchmarkEquityCurve.size)
        assertTrue(policy.historicalWinRatePct in 0.0..100.0)
        assertTrue(policy.maxDrawdownPct >= 0.0)

        assertEquals("RELIANCE", prediction.symbol)
        assertTrue(prediction.upProbabilityPct in 1..99)
        assertTrue(prediction.convictionScore in 1..100)
        assertTrue(prediction.stopLossPrice < tech.currentPrice)
        assertTrue(prediction.whenToBuy.isNotBlank())
        assertTrue(prediction.whenToSell.isNotBlank())
        assertTrue(prediction.suggestions.isNotEmpty())
    }

    private fun sampleQuote(
        symbol: String,
        exchange: String,
        price: Double,
        tvRecommendAll: Double,
        tvRsi: Double?
    ) = com.example.data.model.TradingViewQuote(
        symbol = symbol,
        exchange = exchange,
        companyName = symbol,
        sector = "Equities",
        price = price,
        changePct = 1.0,
        volume = 10_000_000L,
        avgVolume10d = 9_000_000L,
        marketCap = 100_000_000_000.0,
        tvRecommendAll = tvRecommendAll,
        tvRecommendMa = tvRecommendAll,
        tvRecommendOsc = tvRecommendAll,
        tvRsi = tvRsi,
        tvMacd = null,
        tvMacdSignal = null,
        tvEma20 = null,
        tvSma50 = null,
        tvSma200 = null,
        tvAdx = 24.0,
        tvAtr = 2.5,
        high52w = price * 1.15,
        low52w = price * 0.75,
        sentimentScore = 50,
        sentimentLabel = "Neutral"
    )

    @Test
    fun riskAlertEvaluatorDetectsThresholdBreachesAndFormatsCurrency() {
        val quotes = mapOf(
            "NVDA" to sampleQuote("NVDA", "NASDAQ", price = 112.0, tvRecommendAll = -0.45, tvRsi = 74.5),
            "RELIANCE" to sampleQuote("RELIANCE", "NSE", price = 2980.0, tvRecommendAll = 0.55, tvRsi = 62.0)
        )
        val positions = listOf(
            com.example.data.model.Position(
                id = "p1",
                symbol = "NVDA",
                exchange = "NASDAQ",
                shares = 10.0,
                avgEntryPrice = 125.0,
                stopLossPrice = 115.0,
                takeProfitPrice = 150.0,
                maxRiskPercent = 4.0
            )
        )
        val rules = listOf(
            com.example.data.model.RiskAlertRule(
                id = "r1",
                symbol = "NVDA",
                alertType = com.example.data.model.AlertType.RSI_OVERBOUGHT.name,
                thresholdValue = 70.0,
                active = true
            ),
            com.example.data.model.RiskAlertRule(
                id = "r2",
                symbol = "RELIANCE",
                alertType = com.example.data.model.AlertType.TAKE_PROFIT.name,
                thresholdValue = 2950.0,
                active = true
            )
        )

        val triggered = com.example.quant.RiskAlertEvaluator.evaluate(
            positions = positions,
            rules = rules,
            quotes = quotes,
            profile = com.example.data.model.RiskProfile()
        )

        assertTrue(triggered.any { it.symbol == "NVDA" && it.title.contains("Stop-Loss Breached") })
        assertTrue(triggered.any { it.symbol == "NVDA" && it.title.contains("RSI Overbought") })
        val relianceTp = triggered.firstOrNull { it.symbol == "RELIANCE" && it.id == "rule_r2" }
        assertTrue(relianceTp != null && relianceTp.title.contains("₹"))

        val zeroQuotes = mapOf(
            "NVDA" to sampleQuote("NVDA", "NASDAQ", price = 0.0, tvRecommendAll = -0.5, tvRsi = 80.0)
        )
        val zeroTriggered = com.example.quant.RiskAlertEvaluator.evaluate(
            positions = positions,
            rules = rules,
            quotes = zeroQuotes,
            profile = com.example.data.model.RiskProfile()
        )
        assertTrue(zeroTriggered.isEmpty())
    }

    @Test
    fun autoTrendlinesFibonacciPatternsAndBotsProduceValidStructure() {
        // Double-bottom + rising support + breakout regime
        val bars = (0 until 95).map { i ->
            val base = when {
                i < 25 -> 130.0 - i * 0.85
                i < 42 -> 109.0 + (i - 25) * 0.9
                i < 58 -> 124.0 - (i - 42) * 0.92
                i < 78 -> 109.5 + (i - 58) * 0.78
                else -> 125.0 + (i - 78) * 1.1
            }
            val open = base
            val close = base + (if (i >= 58) 0.65 else -0.25)
            val high = maxOf(open, close) + 1.15
            val low = minOf(open, close) - 1.05
            OhlcvBar(
                timestampSec = 1_700_000_000L + i * 900L,
                open = open,
                high = high,
                low = low,
                close = close,
                volume = if (i > 76) 3_200_000L else 1_400_000L
            )
        }

        val tech = TechnicalIndicatorEngine.analyze("TCS", bars, currencySymbol = "₹", isIntraday = true)
        val structure = tech.structureAnalysis
        assertTrue(structure != null)
        structure!!

        // Auto Trendlines
        assertTrue(structure.trendlines.isNotEmpty())
        structure.trendlines.forEach { tl ->
            assertTrue(tl.start.barIndex in bars.indices)
            assertTrue(tl.end.barIndex in bars.indices)
            assertTrue(tl.end.barIndex > tl.start.barIndex)
            assertTrue(tl.projectedCurrentPrice > 0.0)
            assertTrue(tl.touches >= 1)
        }

        // Auto-Anchored Fibonacci
        val autoFib = structure.autoFibonacci
        assertTrue(autoFib != null)
        autoFib!!
        assertTrue(autoFib.swingHigh > autoFib.swingLow)
        assertTrue(autoFib.level500 in autoFib.swingLow..autoFib.swingHigh)
        assertTrue(autoFib.level618 in autoFib.swingLow..autoFib.swingHigh)
        assertTrue(autoFib.activeZoneLabel.isNotBlank())

        // Pattern Recognition with Historical Odds + Pattern Bots
        assertTrue(structure.patterns.isNotEmpty())
        structure.patterns.forEach { pat ->
            assertTrue(pat.name.isNotBlank())
            assertTrue(pat.historicalWinRatePct in 1..99)
            assertTrue(pat.confidencePct in 1..99)
            assertTrue(pat.historicalMatches >= pat.historicalWins)
        }
        assertTrue(structure.patternBots.isNotEmpty())
        structure.patternBots.forEach { bot ->
            assertTrue(bot.entryPrice > 0.0)
            assertTrue(bot.stopLossPrice > 0.0)
            assertTrue(bot.targetPrice > 0.0)
            assertTrue(bot.confidencePct in 1..99)
        }
    }

    @Test
    fun intradayScannerEvaluatesValidEntryStopAndRiskReward() {
        val bars = generateDeterministicUptrendBars(80).mapIndexed { idx, b ->
            b.copy(timestampSec = 1_710_000_000L + idx * 300L)
        }
        val quote = sampleQuote("RELIANCE", "NSE", price = bars.last().close, tvRecommendAll = 0.52, tvRsi = 58.0)

        val setup = com.example.quant.IntradayScannerEngine.evaluateTicker(
            symbol = "RELIANCE",
            exchange = "NSE",
            companyName = "Reliance Industries",
            timeframe = com.example.data.model.ChartTimeframe.MIN5,
            bars = bars,
            quote = quote
        )

        assertTrue(setup != null)
        setup!!
        assertEquals("RELIANCE", setup.symbol)
        assertEquals("₹", setup.currencySymbol)
        assertTrue(setup.entryLow <= setup.entryHigh)
        assertTrue(setup.riskRewardRatio > 0.0)
        assertTrue(setup.confluenceScore in 0..100)
        if (setup.isBullishSetup) {
            assertTrue(setup.stopLossPrice < setup.currentPrice)
            assertTrue(setup.takeProfit1 > setup.currentPrice)
        } else {
            assertTrue(setup.stopLossPrice > setup.currentPrice)
            assertTrue(setup.takeProfit1 < setup.currentPrice)
        }
    }

    @Test
    fun institutionalQuantEngineValidatesAllModulesAndCalibration() {
        val bars = generateDeterministicUptrendBars(130)
        val benchBars = generateDeterministicUptrendBars(130).map { b ->
            b.copy(close = b.close * 18.5, open = b.open * 18.5, high = b.high * 18.5, low = b.low * 18.5)
        }
        val tech = TechnicalIndicatorEngine.analyze("NVDA", bars, currencySymbol = "$")
        val rl = RlTradingAgent.evaluatePolicy("NVDA", bars, tech)
        val pred = PredictionEngine.predict(
            symbol = "NVDA",
            bars = bars,
            tech = tech,
            rl = rl,
            currencySymbol = "$",
            benchmark = com.example.quant.BenchmarkSnapshot(
                benchmarkSymbol = "^GSPC",
                benchmarkBars = benchBars,
                benchmarkChangePct = 0.85,
                vixSymbol = "^VIX",
                vixLevel = 16.4,
                vixChangePct = -3.2
            )
        )

        val inst = pred.institutionalReport
        assertTrue(inst != null)
        inst!!

        // 1. Triple-Barrier probabilities & barrier ordering
        val tb = inst.tripleBarrier
        assertEquals(100, tb.tpFirstProbPct + tb.timeExpiryProbPct + tb.slFirstProbPct)
        assertTrue(tb.stopLossPrice < tech.currentPrice)
        assertTrue(tb.takeProfitPrice > tech.currentPrice)
        assertTrue(tb.historicalSampleCount >= 20)

        // 2. Meta-Labeling & Calibrated Probabilities
        assertTrue(inst.metaLabel.metaPassProbabilityPct in 10..95)
        assertTrue(inst.calibratedUpProbPct in 14..86)
        assertEquals(4, inst.stackedModels.size)
        assertTrue(inst.stackedModels.any { it.modelFamily == "Echo State Reservoir" })

        // 3. Fractional Diff & Volume-Clock Microstructure
        assertEquals(0.40, inst.features.fractionalDiffD, 0.001)
        assertTrue(inst.features.stationarityScore in 40..99)
        assertTrue(inst.features.volumeClockBarCount >= 1)
        assertTrue(inst.features.liquidityToxicityScore in 5..98)

        // 4. CPCV + Purging + Embargo + MDA
        assertEquals(5, inst.cpcv.numSplits)
        assertTrue(inst.cpcv.purgeBars >= 2)
        assertTrue(inst.cpcv.embargoBars >= 2)
        assertTrue(inst.cpcv.outOfSampleHitRatePct in 30..90)

        // 5. Cross-Asset Correlation & XAI
        assertEquals("^GSPC", inst.crossAsset.benchmarkSymbol)
        assertTrue(inst.crossAsset.correlationToBenchmark > 0.5)
        assertTrue(inst.xaiAttributions.isNotEmpty())
        assertTrue(inst.probabilityHeadline.isNotBlank())

        // 6. Signal Processing (Kalman, Hurst, Sample Entropy, Wavelets, Fourier Cycle)
        val sp = inst.signalProcessing
        assertTrue(sp != null)
        sp!!
        assertTrue(sp.kalmanFairValue > 0.0)
        assertTrue(sp.hurstExponent in 0.20..0.85)
        assertTrue(sp.waveletTrendEnergyPct in 10..92)
        assertTrue(sp.dominantCyclePeriodBars >= 5)

        // 7. Stochastic Tail-Risk, Granger Lead, Wasserstein Shift & Split-Conformal Interval
        val sc = inst.stochasticAndCausal
        assertTrue(sc != null)
        sc!!
        assertTrue(sc.garchAnnualizedVolPct > 0.0)
        assertTrue(sc.conformalLowPrice < tech.currentPrice)
        assertTrue(sc.conformalHighPrice > tech.currentPrice)
        assertTrue(sc.mcCvar95Pct >= sc.mcVar95Pct)
        assertTrue(sc.grangerBenchmarkLeadScore in 0..99)
        assertTrue(sc.wassersteinShiftScore > 0.0)
    }

    @Test
    fun flatShortAndZeroVolumeBarsDoNotCrashOrProduceNaN() {
        val flatBars = (0 until 12).map { i ->
            OhlcvBar(
                timestampSec = 1_710_000_000L + i * 300L,
                open = 100.0,
                high = 100.0,
                low = 100.0,
                close = 100.0,
                volume = 0L
            )
        }
        val tech = TechnicalIndicatorEngine.analyze("FLAT", flatBars, currencySymbol = "$", isIntraday = true)
        assertTrue(tech.currentPrice.isFinite() && tech.currentPrice > 0.0)
        assertTrue(tech.rsi14.isFinite() && tech.atr14.isFinite() && tech.atr14 > 0.0)
        assertTrue(tech.stopLossLevel.isFinite() && tech.takeProfit1.isFinite())

        val policy = RlTradingAgent.evaluatePolicy("FLAT", flatBars, tech)
        assertTrue(policy.confidencePct in 1..100)

        val pred = PredictionEngine.predict("FLAT", flatBars, tech, policy, currencySymbol = "$")
        assertTrue(pred.target7d.isFinite() && pred.stopLossPrice.isFinite())

        val scanSetup = com.example.quant.IntradayScannerEngine.evaluateTicker(
            symbol = "FLAT",
            exchange = "NASDAQ",
            companyName = "Flat Test",
            timeframe = com.example.data.model.ChartTimeframe.MIN5,
            bars = flatBars,
            quote = null
        )
        assertTrue(scanSetup != null)
        assertTrue(scanSetup!!.entryLow > 0.0 && scanSetup.riskRewardRatio.isFinite())
    }
}

