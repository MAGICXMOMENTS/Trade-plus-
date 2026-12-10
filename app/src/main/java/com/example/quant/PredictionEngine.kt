package com.example.quant

import com.example.data.model.InstitutionalQuantReport
import com.example.data.model.OhlcvBar
import com.example.data.model.RlAction
import com.example.data.model.RlPolicyResult
import com.example.data.model.TechnicalAnalysisResult
import com.example.data.model.TradingViewQuote
import com.example.data.model.formatAssetNumber
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class PredictionDirection(val label: String) {
    STRONG_UP("STRONG UP"),
    UP("BULLISH UP"),
    DOWN("BEARISH DOWN"),
    STRONG_DOWN("STRONG DOWN")
}

data class TradeSuggestion(
    val title: String,
    val detail: String,
    val actionLabel: String,
    val bullish: Boolean?
)

data class StrongPredictionResult(
    val symbol: String,
    val direction: PredictionDirection,
    val isUp: Boolean,
    val upProbabilityPct: Int,
    val convictionScore: Int, // 0..100
    val target7d: Double,
    val target30d: Double,
    val stopLossPrice: Double,
    val whenToBuy: String,
    val whenToSell: String,
    val buyNowRecommended: Boolean,
    val primaryAction: String,
    val headlineSummary: String,
    val suggestions: List<TradeSuggestion>,
    val institutionalReport: InstitutionalQuantReport? = null
)

object PredictionEngine {

    fun predict(
        symbol: String,
        bars: List<OhlcvBar>,
        tech: TechnicalAnalysisResult,
        rl: RlPolicyResult,
        quote: TradingViewQuote? = null,
        currencySymbol: String = "$",
        benchmark: BenchmarkSnapshot? = null
    ): StrongPredictionResult {
        val price = tech.currentPrice.coerceAtLeast(1e-9)
        val closes = bars.map { it.close }

        val instReport = InstitutionalQuantEngine.analyze(
            symbol = symbol,
            bars = bars,
            tech = tech,
            quote = quote,
            benchmark = benchmark,
            currencySymbol = currencySymbol
        )

        // 1. Linear regression slope & R^2 over last 20 bars
        val regWindow = closes.takeLast(min(20, closes.size))
        val (slopePerBar, r2) = linearRegression(regWindow)
        val normalizedSlopePct = (slopePerBar / price) * 100.0

        // 2. Momentum & Regime Confluence (-100 to +100)
        var ensembleScore = tech.compositeScore * 0.50

        val regSignal = (normalizedSlopePct * 16.0 * (0.4 + 0.6 * r2)).coerceIn(-22.0, 22.0)
        ensembleScore += regSignal

        val rlEdge = (rl.qLong - max(rl.qFlat, rl.qReduce)) * 18.0
        ensembleScore += rlEdge.coerceIn(-16.0, 16.0)

        if (tech.supertrendBullish && price > tech.vwap) ensembleScore += 7.0
        if (!tech.supertrendBullish && price < tech.vwap) ensembleScore -= 7.0
        if (tech.obvTrendBullish && tech.volumeRatio >= 1.1) ensembleScore += 5.0
        if (!tech.obvTrendBullish && tech.volumeRatio >= 1.1) ensembleScore -= 5.0

        if (quote != null) {
            ensembleScore += (quote.tvRecommendAll * 12.0).coerceIn(-12.0, 12.0)
        }

        // Blend Institutional Calibrated Stacked Probabilities into ensemble score
        if (instReport != null) {
            val instEdge = (instReport.calibratedUpProbPct - 50) * 0.85
            ensembleScore += instEdge.coerceIn(-24.0, 24.0)
        }

        val clamped = ensembleScore.coerceIn(-100.0, 100.0)
        val rawUpProb = (50.0 + clamped * 0.40).toInt().coerceIn(8, 92)
        val calibratedUpProb = if (instReport != null) {
            (rawUpProb * 0.40 + instReport.calibratedUpProbPct * 0.60).roundToInt().coerceIn(12, 88)
        } else {
            rawUpProb
        }

        val escalated = instReport?.driftAndEscalation?.escalateToHuman == true
        val metaBlocked = instReport?.metaLabel?.passedFilter == false
        val isUp = calibratedUpProb >= 50

        // Downgrade STRONG signals if Meta-Labeling or Human-in-the-Loop Escalation flags elevated risk
        val direction = when {
            calibratedUpProb >= 64 && !escalated && !metaBlocked -> PredictionDirection.STRONG_UP
            isUp -> PredictionDirection.UP
            calibratedUpProb <= 36 && !escalated && !metaBlocked -> PredictionDirection.STRONG_DOWN
            else -> PredictionDirection.DOWN
        }

        var conviction = (abs(clamped) * 0.58 + r2 * 18.0 + (rl.confidencePct * 0.14) +
            ((instReport?.cpcv?.outOfSampleHitRatePct ?: 55) - 45) * 0.45)
            .toInt()
            .coerceIn(32, 94)
        if (escalated) conviction = min(conviction, 58)
        if (metaBlocked) conviction = min(conviction, 64)

        val (dailyAtrPct, isDailyOrHigher) = estimateDailyVolatilityAndCadence(bars, tech, quote, price)
        val strengthFactor = (0.45 + abs(clamped) / 100.0).coerceIn(0.45, 1.35)
        val move7d = price * dailyAtrPct * 2.1 * strengthFactor
        val move30d = price * dailyAtrPct * 4.4 * strengthFactor

        val target7d = if (isUp) {
            if (isDailyOrHigher) max(price + move7d, tech.takeProfit1) else price + move7d
        } else {
            (price - move7d).coerceAtLeast(price * 0.65)
        }
        val target30d = if (isUp) {
            if (isDailyOrHigher) max(price + move30d, tech.takeProfit2) else price + move30d
        } else {
            (price - move30d).coerceAtLeast(price * 0.50)
        }

        val buyNowRecommended = isUp && !escalated && !metaBlocked && tech.rsi14 < 70.0 && (tech.supertrendBullish || tech.rsi14 < 38.0)

        val ex = quote?.exchange.orEmpty()
        fun fmtPrice(v: Double): String = formatAssetNumber(v, exchange = ex, symbol = symbol)

        val whenToBuy = when {
            escalated ->
                "HOLD / HUMAN REVIEW — Anomaly or drift detected (${instReport.driftAndEscalation.escalationReasons.firstOrNull() ?: "elevated uncertainty"}). Wait for volatility normalization."
            metaBlocked && isUp ->
                "META-FILTER CAUTION — Wait for order-flow confirmation above $currencySymbol${fmtPrice(tech.entryZoneLow)} before entering."
            direction == PredictionDirection.STRONG_UP && tech.rsi14 < 70.0 ->
                "BUY NOW inside $currencySymbol${fmtPrice(tech.entryZoneLow)}–$currencySymbol${fmtPrice(tech.entryZoneHigh)} (trend, Meta-Filter & RL aligned)"
            isUp && tech.rsi14 >= 70.0 ->
                "WAIT PULLBACK TO BUY near VWAP $currencySymbol${fmtPrice(tech.vwap)} or EMA21 $currencySymbol${fmtPrice(tech.ema21)} (RSI overheated)"
            isUp ->
                "ACCUMULATE ON DIP near $currencySymbol${fmtPrice(tech.entryZoneLow)} or on breakout above R1 $currencySymbol${fmtPrice(tech.pivotLevels.r1)}"
            else ->
                "WAIT TO BUY — Do not enter long until price reclaims Supertrend $currencySymbol${fmtPrice(tech.supertrend)} & EMA21 $currencySymbol${fmtPrice(tech.ema21)}"
        }

        val whenToSell = when {
            !isUp ->
                "SELL / EXIT NOW on rallies into $currencySymbol${fmtPrice(tech.ema21)}–$currencySymbol${fmtPrice(tech.pivotLevels.r1)}; hard exit if price drops under SL $currencySymbol${fmtPrice(tech.stopLossLevel)}"
            tech.rsi14 >= 72.0 ->
                "TRIM / SELL 50% NOW near overbought R1 $currencySymbol${fmtPrice(tech.pivotLevels.r1)}; sell remainder at TP2 $currencySymbol${fmtPrice(target30d)} or below SL $currencySymbol${fmtPrice(tech.stopLossLevel)}"
            else ->
                "SELL 50% at TP1 $currencySymbol${fmtPrice(target7d)}, trail remaining shares to TP2 $currencySymbol${fmtPrice(target30d)}; exit immediately on break below SL $currencySymbol${fmtPrice(tech.stopLossLevel)}"
        }

        val primaryAction = when {
            escalated ->
                "HUMAN REVIEW / PAUSE AUTOMATED ENTRIES (Risk Guard Active)"
            metaBlocked && direction == PredictionDirection.UP ->
                "SELECTIVE WAIT — Meta-model filters weak edge below ${currencySymbol}${fmtPrice(tech.pivotLevels.r1)}"
            direction == PredictionDirection.STRONG_UP && tech.rsi14 < 72.0 ->
                "BUY / ACCUMULATE near $currencySymbol${fmtPrice(tech.entryZoneLow)}–$currencySymbol${fmtPrice(tech.entryZoneHigh)}"
            direction == PredictionDirection.UP && tech.rsi14 >= 72.0 ->
                "HOLD / WAIT PULLBACK to VWAP ($currencySymbol${fmtPrice(tech.vwap)})"
            direction == PredictionDirection.UP ->
                "ACCUMULATE ON DIPS above SL $currencySymbol${fmtPrice(tech.stopLossLevel)}"
            direction == PredictionDirection.STRONG_DOWN ->
                "SELL / PROTECT CAPITAL — Hard Stop $currencySymbol${fmtPrice(tech.stopLossLevel)}"
            else ->
                "TRIM / STAY DEFENSIVE below EMA21 ($currencySymbol${fmtPrice(tech.ema21)})"
        }

        val headlineSummary = if (instReport != null) {
            "${instReport.probabilityHeadline} • Regime: ${instReport.regime.label} • CPCV OOS ${instReport.cpcv.outOfSampleHitRatePct}%"
        } else {
            buildString {
                append(if (isUp) "Upward trajectory favored ($calibratedUpProb% prob)" else "Downward pressure favored (${100 - calibratedUpProb}% prob)")
                append(" • Trend R²=${String.format(Locale.US, "%.2f", r2)}")
                append(" • RL: ${rl.optimalAction.label}")
            }
        }

        val suggestions = buildSuggestions(
            symbol = symbol,
            exchange = ex,
            price = price,
            tech = tech,
            rl = rl,
            isUp = isUp,
            r2 = r2,
            target7d = target7d,
            currency = currencySymbol
        )

        return StrongPredictionResult(
            symbol = symbol,
            direction = direction,
            isUp = isUp,
            upProbabilityPct = calibratedUpProb,
            convictionScore = conviction,
            target7d = target7d,
            target30d = target30d,
            stopLossPrice = tech.stopLossLevel,
            whenToBuy = whenToBuy,
            whenToSell = whenToSell,
            buyNowRecommended = buyNowRecommended,
            primaryAction = primaryAction,
            headlineSummary = headlineSummary,
            suggestions = suggestions,
            institutionalReport = instReport
        )
    }

    private fun buildSuggestions(
        symbol: String,
        exchange: String,
        price: Double,
        tech: TechnicalAnalysisResult,
        rl: RlPolicyResult,
        isUp: Boolean,
        r2: Double,
        target7d: Double,
        currency: String
    ): List<TradeSuggestion> {
        fun fmtPrice(v: Double): String = formatAssetNumber(v, exchange = exchange, symbol = symbol)
        val list = mutableListOf<TradeSuggestion>()

        if (isUp) {
            val slPct = ((tech.stopLossLevel - price) / price) * 100.0
            list.add(
                TradeSuggestion(
                    title = "Optimal Entry & Stop Protection",
                    detail = "Scale in between $currency${fmtPrice(tech.entryZoneLow)} and $currency${fmtPrice(tech.entryZoneHigh)}. Place protective stop-loss at $currency${fmtPrice(tech.stopLossLevel)} (${String.format(Locale.US, "%.1f%%", slPct)}) with first sell target at $currency${fmtPrice(target7d)}.",
                    actionLabel = "1:${fmtRatio(tech.riskRewardRatio)} R:R",
                    bullish = true
                )
            )
        } else {
            list.add(
                TradeSuggestion(
                    title = "Capital Preservation & Exit Guard",
                    detail = "Bearish regime active (${if (!tech.supertrendBullish) "below Supertrend" else "weak momentum"}). Avoid fresh longs until price reclaims VWAP $currency${fmtPrice(tech.vwap)} and EMA21 $currency${fmtPrice(tech.ema21)}; enforce stop at $currency${fmtPrice(tech.stopLossLevel)}.",
                    actionLabel = "DEFENSIVE",
                    bullish = false
                )
            )
        }

        when {
            tech.rsi14 < 34.0 || tech.mfi14 < 25.0 -> list.add(
                TradeSuggestion(
                    title = "Oversold Mean-Reversion Watch",
                    detail = "RSI (${fmtOsc(tech.rsi14)}) & MFI (${fmtOsc(tech.mfi14)}) sit in oversold exhaustion. Look for a bullish candle close above $currency${fmtPrice(tech.ema9)} before entering.",
                    actionLabel = "OVERSOLD",
                    bullish = true
                )
            )
            tech.rsi14 > 72.0 || tech.williamsR14 > -15.0 -> list.add(
                TradeSuggestion(
                    title = "Overbought Trim / Profit Lock",
                    detail = "RSI (${fmtOsc(tech.rsi14)}) is stretched. Trail stop up to Supertrend ($currency${fmtPrice(tech.supertrend)}) or book partial profits near R1 ($currency${fmtPrice(tech.pivotLevels.r1)}).",
                    actionLabel = "TRAIL STOP",
                    bullish = null
                )
            )
            else -> list.add(
                TradeSuggestion(
                    title = "Institutional Flow & Trend Quality",
                    detail = "Price is ${if (price >= tech.vwap) "above" else "below"} VWAP ($currency${fmtPrice(tech.vwap)}) with ${if (tech.obvTrendBullish) "rising OBV accumulation" else "soft OBV volume"} and regression R²=${String.format(Locale.US, "%.2f", r2)}.",
                    actionLabel = if (tech.obvTrendBullish) "INFLOW" else "OUTFLOW",
                    bullish = tech.obvTrendBullish
                )
            )
        }

        val rlSummary = when (rl.optimalAction) {
            RlAction.ENTER_LONG -> "Q-Policy favors long exposure (${rl.confidencePct}% conf, ${String.format(Locale.US, "%.0f%%", rl.historicalWinRatePct)} backtest win rate)."
            RlAction.HOLD_POSITION -> "Q-Policy recommends holding existing exposure while guarding S1 support at $currency${fmtPrice(tech.pivotLevels.s1)}."
            RlAction.TRIM_REDUCE -> "Q-Policy detects elevated reward-to-risk decay; trim into R1 resistance ($currency${fmtPrice(tech.pivotLevels.r1)})."
            RlAction.STAY_FLAT -> "Q-Policy stays flat (${String.format(Locale.US, "%.2f", rl.sharpeRatio)} Sharpe); wait for Fib 61.8% support ($currency${fmtPrice(tech.fibLevels.level618)}) stabilization."
        }
        list.add(
            TradeSuggestion(
                title = "RL Policy & Key Level Playbook",
                detail = rlSummary,
                actionLabel = rl.optimalAction.label.substringBefore(" "),
                bullish = rl.optimalAction == RlAction.ENTER_LONG || rl.optimalAction == RlAction.HOLD_POSITION
            )
        )

        return list
    }

    private fun linearRegression(values: List<Double>): Pair<Double, Double> {
        val n = values.size
        if (n < 3) return 0.0 to 0.0

        val meanX = (n - 1) / 2.0
        val meanY = values.average()
        var sxx = 0.0
        var sxy = 0.0
        var syy = 0.0

        for (i in values.indices) {
            val dx = i - meanX
            val dy = values[i] - meanY
            sxx += dx * dx
            sxy += dx * dy
            syy += dy * dy
        }
        if (sxx <= 0.0) return 0.0 to 0.0
        val slope = sxy / sxx
        val r2 = if (syy > 0.0) ((sxy * sxy) / (sxx * syy)).coerceIn(0.0, 1.0) else 0.0
        return slope to r2
    }

    private fun estimateDailyVolatilityAndCadence(
        bars: List<OhlcvBar>,
        tech: TechnicalAnalysisResult,
        quote: TradingViewQuote?,
        price: Double
    ): Pair<Double, Boolean> {
        val barAtrPct = (tech.atr14 / price).coerceAtLeast(1e-6)
        val diffs = if (bars.size >= 4) {
            (1 until bars.size)
                .map { bars[it].timestampSec - bars[it - 1].timestampSec }
                .filter { it > 0L }
                .sorted()
        } else emptyList()
        val medianDtSec = if (diffs.isNotEmpty()) diffs[diffs.size / 2] else 86_400L

        val scaledBarDailyAtrPct = when {
            medianDtSec < 43_200L -> {
                val tradingBarsPerDay = (23_400.0 / medianDtSec.toDouble()).coerceIn(1.0, 390.0)
                barAtrPct * sqrt(tradingBarsPerDay)
            }
            medianDtSec <= 172_800L -> barAtrPct
            medianDtSec <= 900_000L -> barAtrPct / sqrt(5.0)
            else -> barAtrPct / sqrt(21.0)
        }
        val tvDailyAtrPct = quote?.tvAtr?.takeIf { it > 0.0 }?.let { it / price }
        val dailyAtrPct = when {
            medianDtSec < 43_200L && tvDailyAtrPct != null -> (tvDailyAtrPct * 0.65 + scaledBarDailyAtrPct * 0.35)
            tvDailyAtrPct != null && medianDtSec > 172_800L -> tvDailyAtrPct
            else -> scaledBarDailyAtrPct
        }.coerceIn(0.0025, 0.12)

        return dailyAtrPct to (medianDtSec >= 43_200L)
    }

    private fun fmtRatio(v: Double): String = String.format(Locale.US, "%.2f", v)
    private fun fmtOsc(v: Double): String = String.format(Locale.US, "%.1f", v)
}
