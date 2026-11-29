package com.example.quant

import com.example.data.model.ChartTimeframe
import com.example.data.model.IntradayScanSetup
import com.example.data.model.OhlcvBar
import com.example.data.model.SignalTier
import com.example.data.model.TradingViewQuote
import com.example.data.remote.currencyFor
import kotlin.math.abs

object IntradayScannerEngine {

    fun evaluateTicker(
        symbol: String,
        exchange: String,
        companyName: String,
        timeframe: ChartTimeframe,
        bars: List<OhlcvBar>,
        quote: TradingViewQuote?
    ): IntradayScanSetup? {
        if (bars.size < 10) return null

        val curr = currencyFor(exchange, symbol)
        val tech = TechnicalIndicatorEngine.analyze(
            symbol = symbol,
            bars = bars,
            tvQuote = quote,
            currencySymbol = curr,
            isIntraday = true
        )

        val lastBar = bars.last()
        val prevBar = bars[bars.lastIndex - 1]
        val livePrice = quote?.price?.takeIf { it > 0.0 } ?: lastBar.close
        val chgPct = quote?.changePct ?: if (bars.first().open > 0.0) {
            ((livePrice - bars.first().open) / bars.first().open) * 100.0
        } else 0.0

        val recentMarker = tech.tradeMarkers.lastOrNull { it.barIndex >= bars.size - 4 }
        val topPattern = tech.structureAnalysis?.patterns?.firstOrNull()
        val activeBot = tech.structureAnalysis?.patternBots?.firstOrNull {
            it.stateLabel.contains("TRIGGERED") || it.stateLabel.contains("ARMED")
        }

        val bullish = when {
            recentMarker != null -> recentMarker.isBuy
            tech.compositeScore >= 10 -> true
            tech.compositeScore <= -10 -> false
            else -> livePrice >= tech.vwap && tech.supertrendBullish
        }

        // Compute directional entry, stop-loss, and target1 strictly matched to setup side
        val atr = tech.atr14.coerceAtLeast(livePrice * 0.004)
        val entryLow: Double
        val entryHigh: Double
        val stopLoss: Double
        val target1: Double

        if (bullish) {
            entryLow = minOf(livePrice, tech.vwap, tech.ema21)
                .coerceAtLeast((livePrice - 0.55 * atr).coerceAtLeast(0.01))
            entryHigh = livePrice + 0.15 * atr
            val atrSl = (livePrice - 1.6 * atr).coerceAtLeast(0.01)
            stopLoss = if (tech.supertrendBullish && tech.supertrend < livePrice && tech.supertrend > livePrice * 0.90) {
                maxOf(atrSl, tech.supertrend)
            } else atrSl
            target1 = livePrice + 2.6 * atr
        } else {
            entryLow = (livePrice - 0.15 * atr).coerceAtLeast(0.01)
            entryHigh = maxOf(livePrice, tech.vwap, tech.ema21).coerceAtMost(livePrice + 0.55 * atr)
            val atrSl = livePrice + 1.6 * atr
            stopLoss = if (!tech.supertrendBullish && tech.supertrend > livePrice && tech.supertrend < livePrice * 1.10) {
                minOf(atrSl, tech.supertrend)
            } else atrSl
            target1 = (livePrice - 2.6 * atr).coerceAtLeast(0.01)
        }

        val risk = abs(livePrice - stopLoss).coerceAtLeast(0.01)
        val reward = abs(target1 - livePrice).coerceAtLeast(0.01)
        val rr = (reward / risk).coerceIn(0.5, 6.0)

        var setupScore = abs(tech.compositeScore)
        if (recentMarker != null) setupScore += 24
        if (tech.volumeRatio >= 1.25) setupScore += 14
        if (topPattern != null && topPattern.isBullish == bullish) setupScore += 12
        if (activeBot != null && activeBot.isBullish == bullish) setupScore += 10
        val clampedScore = setupScore.coerceIn(15, 98)

        val signalLabel = when {
            bullish && (tech.signalTier == SignalTier.STRONG_BUY || clampedScore >= 68) -> "STRONG BUY"
            bullish && (recentMarker?.isBuy == true || tech.compositeScore >= 12) -> "BUY"
            !bullish && (tech.signalTier == SignalTier.STRONG_SELL || clampedScore >= 68) -> "STRONG SELL"
            !bullish && (recentMarker?.isBuy == false || tech.compositeScore <= -12) -> "SELL"
            else -> "WATCH"
        }

        val setupReason = buildString {
            when {
                recentMarker != null -> append(recentMarker.reason)
                activeBot != null -> append(activeBot.triggerCondition)
                livePrice > tech.vwap && prevBar.close <= tech.vwap -> append("VWAP Reclaim")
                livePrice < tech.vwap && prevBar.close >= tech.vwap -> append("VWAP Breakdown")
                tech.supertrendBullish -> append("Supertrend Bullish > VWAP")
                else -> append("Supertrend Bearish < VWAP")
            }
            if (tech.volumeRatio >= 1.25) {
                append(" • ${String.format(java.util.Locale.US, "%.1fx", tech.volumeRatio)} Vol")
            }
        }

        return IntradayScanSetup(
            symbol = symbol,
            exchange = exchange.ifBlank { quote?.exchange.orEmpty() },
            companyName = companyName.ifBlank { quote?.companyName ?: symbol },
            currencySymbol = curr,
            timeframe = timeframe,
            currentPrice = livePrice,
            changePct = chgPct,
            isBullishSetup = bullish,
            signalLabel = signalLabel,
            confluenceScore = clampedScore,
            setupReason = setupReason,
            patternName = topPattern?.name,
            patternOddsPct = topPattern?.historicalWinRatePct,
            entryLow = entryLow,
            entryHigh = entryHigh,
            stopLossPrice = stopLoss,
            takeProfit1 = target1,
            riskRewardRatio = rr,
            volumeRatio = tech.volumeRatio,
            rsi14 = tech.rsi14,
            lastBarTimestampSec = lastBar.timestampSec
        )
    }
}
