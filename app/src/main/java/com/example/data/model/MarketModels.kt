package com.example.data.model

enum class TimeframeCategory(val label: String) {
    ALL("All"),
    SCALP("Scalp"),
    INTRADAY("Intraday"),
    SWING("Swing"),
    MACRO("Position / Macro")
}

enum class ChartTimeframe(
    val label: String,
    val yahooRange: String,
    val yahooInterval: String,
    val isIntraday: Boolean = false,
    val category: TimeframeCategory = TimeframeCategory.SWING,
    val useCase: String = "",
    val aggregateGroupSize: Int = 1,
    val refreshIntervalMs: Long = 20_000L
) {
    MIN1(
        label = "1m",
        yahooRange = "1d",
        yahooInterval = "1m",
        isIntraday = true,
        category = TimeframeCategory.SCALP,
        useCase = "Scalping & micro tick entries (1d live)",
        refreshIntervalMs = 5_000L
    ),
    MIN5(
        label = "5m",
        yahooRange = "5d",
        yahooInterval = "5m",
        isIntraday = true,
        category = TimeframeCategory.SCALP,
        useCase = "Opening range & fast momentum (5d)",
        refreshIntervalMs = 5_000L
    ),
    MIN15(
        label = "15m",
        yahooRange = "5d",
        yahooInterval = "15m",
        isIntraday = true,
        category = TimeframeCategory.INTRADAY,
        useCase = "Intraday trend & VWAP setups (5d)",
        refreshIntervalMs = 8_000L
    ),
    MIN30(
        label = "30m",
        yahooRange = "1mo",
        yahooInterval = "30m",
        isIntraday = true,
        category = TimeframeCategory.INTRADAY,
        useCase = "Multi-session intraday structure (1m)",
        refreshIntervalMs = 10_000L
    ),
    H1(
        label = "1h",
        yahooRange = "1mo",
        yahooInterval = "60m",
        isIntraday = true,
        category = TimeframeCategory.INTRADAY,
        useCase = "Intraday-to-swing transitions (1m)",
        refreshIntervalMs = 12_000L
    ),
    H4(
        label = "4h",
        yahooRange = "3mo",
        yahooInterval = "60m",
        isIntraday = true,
        category = TimeframeCategory.SWING,
        useCase = "Clean multi-day swing structure (3m)",
        aggregateGroupSize = 4,
        refreshIntervalMs = 15_000L
    ),
    D1(
        label = "1D",
        yahooRange = "1d",
        yahooInterval = "5m",
        isIntraday = true,
        category = TimeframeCategory.INTRADAY,
        useCase = "Today's live session tape (5m feed)",
        refreshIntervalMs = 5_000L
    ),
    W1(
        label = "1W",
        yahooRange = "5d",
        yahooInterval = "30m",
        isIntraday = true,
        category = TimeframeCategory.SWING,
        useCase = "This week's 30m price progression",
        refreshIntervalMs = 15_000L
    ),
    M1(
        label = "1M",
        yahooRange = "1mo",
        yahooInterval = "1d",
        category = TimeframeCategory.SWING,
        useCase = "1-month daily swing momentum",
        refreshIntervalMs = 20_000L
    ),
    M3(
        label = "3M",
        yahooRange = "3mo",
        yahooInterval = "1d",
        category = TimeframeCategory.SWING,
        useCase = "Quarterly technical & RL setups",
        refreshIntervalMs = 20_000L
    ),
    M6(
        label = "6M",
        yahooRange = "6mo",
        yahooInterval = "1d",
        category = TimeframeCategory.MACRO,
        useCase = "Half-year intermediate trend",
        refreshIntervalMs = 30_000L
    ),
    YTD(
        label = "YTD",
        yahooRange = "ytd",
        yahooInterval = "1d",
        category = TimeframeCategory.MACRO,
        useCase = "Year-to-date institutional benchmark",
        refreshIntervalMs = 30_000L
    ),
    Y1(
        label = "1Y",
        yahooRange = "1y",
        yahooInterval = "1d",
        category = TimeframeCategory.MACRO,
        useCase = "1-year primary trend & SMA200",
        refreshIntervalMs = 30_000L
    ),
    Y5(
        label = "5Y",
        yahooRange = "5y",
        yahooInterval = "1wk",
        category = TimeframeCategory.MACRO,
        useCase = "5-year weekly macro cycle",
        refreshIntervalMs = 60_000L
    ),
    MAX(
        label = "MAX",
        yahooRange = "max",
        yahooInterval = "1mo",
        category = TimeframeCategory.MACRO,
        useCase = "All-time secular market structure",
        refreshIntervalMs = 60_000L
    );

    companion object {
        val ALL_LABELS: Set<String> = entries.map { it.label }.toSet()

        fun fromLabel(label: String): ChartTimeframe =
            entries.firstOrNull { it.label == label } ?: M3
    }
}

enum class SignalTier(val label: String) {
    STRONG_BUY("STRONG BUY"),
    BUY("BUY"),
    HOLD("HOLD"),
    SELL("SELL"),
    STRONG_SELL("STRONG SELL")
}

enum class RlAction(val label: String, val guidance: String) {
    ENTER_LONG("ENTER / ACCUMULATE", "Q-policy favors long exposure on trend & momentum edge."),
    HOLD_POSITION("HOLD POSITION", "Maintain current allocation; trend intact with controlled risk."),
    TRIM_REDUCE("TRIM / PARTIAL EXIT", "Take partial profits; elevated overbought or volatility risk."),
    STAY_FLAT("EXIT / STAY FLAT", "Capital preservation mode; unfavorable risk-adjusted reward.")
}

data class OhlcvBar(
    val timestampSec: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Long
)

data class TradingViewQuote(
    val symbol: String,
    val exchange: String,
    val companyName: String,
    val sector: String,
    val price: Double,
    val changePct: Double,
    val volume: Long,
    val avgVolume10d: Long,
    val marketCap: Double,
    val tvRecommendAll: Double,
    val tvRecommendMa: Double,
    val tvRecommendOsc: Double,
    val tvRsi: Double?,
    val tvMacd: Double?,
    val tvMacdSignal: Double?,
    val tvEma20: Double?,
    val tvSma50: Double?,
    val tvSma200: Double?,
    val tvAdx: Double?,
    val tvAtr: Double?,
    val high52w: Double?,
    val low52w: Double?,
    val sentimentScore: Int,
    val sentimentLabel: String,
    val fetchedAtMs: Long = System.currentTimeMillis()
)

data class SymbolSearchResult(
    val symbol: String,
    val exchange: String,
    val description: String,
    val type: String
)

enum class OscillatorType(val label: String, val isPremium: Boolean = false) {
    RSI("RSI (14)"),
    MACD("MACD (12,26,9)"),
    STOCHASTIC("Stochastic"),
    MFI("MFI (14)"),
    SQUEEZE_MOMENTUM("PRO: Squeeze", isPremium = true)
}

data class PivotLevels(
    val pivot: Double,
    val r1: Double,
    val r2: Double,
    val s1: Double,
    val s2: Double
)

data class FibonacciLevels(
    val swingHigh: Double,
    val swingLow: Double,
    val level236: Double,
    val level382: Double,
    val level500: Double,
    val level618: Double,
    val level786: Double
)

data class IndicatorSignalItem(
    val name: String,
    val valueFormatted: String,
    val stance: String,
    val bullish: Boolean?
)

data class ChartTradeMarker(
    val barIndex: Int,
    val timestampSec: Long,
    val isBuy: Boolean,
    val price: Double,
    val reason: String,
    val score: Int = 70,
    val isStrong: Boolean = false,
    val stopLossPrice: Double? = null,
    val targetPrice: Double? = null
)

enum class SmartMoneyZoneType(val tag: String) {
    BULLISH_FVG("FVG+"),
    BEARISH_FVG("FVG-"),
    BULLISH_OB("OB+"),
    BEARISH_OB("OB-")
}

data class SmartMoneyZone(
    val startBarIndex: Int,
    val endBarIndex: Int,
    val lowPrice: Double,
    val highPrice: Double,
    val isBullish: Boolean,
    val type: SmartMoneyZoneType
)

data class VolumeProfileBin(
    val lowPrice: Double,
    val highPrice: Double,
    val bullVolume: Double,
    val bearVolume: Double
) {
    val totalVolume: Double get() = bullVolume + bearVolume
}

data class VolumeProfileResult(
    val bins: List<VolumeProfileBin>,
    val pocPrice: Double,
    val vahPrice: Double,
    val valPrice: Double,
    val maxBucketVolume: Double
)

data class TrendlinePoint(
    val barIndex: Int,
    val price: Double
)

data class AutoTrendline(
    val isSupport: Boolean,
    val start: TrendlinePoint,
    val end: TrendlinePoint,
    val projectedCurrentPrice: Double,
    val slopePerBar: Double,
    val touches: Int,
    val status: String, // e.g., "Rising Support", "Breakout Above", "Resistance Cap"
    val breakoutTriggered: Boolean = false
)

data class AutoFibonacciSetup(
    val anchorLowBar: Int,
    val anchorHighBar: Int,
    val swingLow: Double,
    val swingHigh: Double,
    val isBullishImpulse: Boolean,
    val level236: Double,
    val level382: Double,
    val level500: Double,
    val level618: Double,
    val level786: Double,
    val ext1272: Double,
    val ext1618: Double,
    val activeZoneLabel: String
)

data class PatternLineSegment(
    val startBar: Int,
    val startPrice: Double,
    val endBar: Int,
    val endPrice: Double,
    val isBullishColor: Boolean
)

data class RecognizedPattern(
    val name: String,
    val category: String, // "Chart Structure" or "Candlestick"
    val isBullish: Boolean?,
    val historicalWinRatePct: Int,
    val historicalMatches: Int,
    val historicalWins: Int,
    val avgForwardMovePct: Double,
    val confidencePct: Int,
    val targetPrice: Double?,
    val invalidationPrice: Double?,
    val summary: String,
    val lines: List<PatternLineSegment> = emptyList()
)

data class PatternBotStatus(
    val botName: String,
    val stateLabel: String, // "LONG TRIGGERED", "SHORT TRIGGERED", "ARMED", "WATCHING"
    val isBullish: Boolean?,
    val triggerCondition: String,
    val entryPrice: Double,
    val stopLossPrice: Double,
    val targetPrice: Double,
    val confidencePct: Int
)

data class ChartStructureAnalysis(
    val trendlines: List<AutoTrendline> = emptyList(),
    val autoFibonacci: AutoFibonacciSetup? = null,
    val patterns: List<RecognizedPattern> = emptyList(),
    val patternBots: List<PatternBotStatus> = emptyList()
)

data class IntradayScanSetup(
    val symbol: String,
    val exchange: String,
    val companyName: String,
    val currencySymbol: String,
    val timeframe: ChartTimeframe,
    val currentPrice: Double,
    val changePct: Double,
    val isBullishSetup: Boolean,
    val signalLabel: String, // "STRONG BUY", "BUY", "STRONG SELL", "SELL", "WATCH"
    val confluenceScore: Int,
    val setupReason: String,
    val patternName: String?,
    val patternOddsPct: Int?,
    val entryLow: Double,
    val entryHigh: Double,
    val stopLossPrice: Double,
    val takeProfit1: Double,
    val riskRewardRatio: Double,
    val volumeRatio: Double,
    val rsi14: Double,
    val lastBarTimestampSec: Long
)

data class TechnicalAnalysisResult(
    val symbol: String,
    val currentPrice: Double,
    val rsi14: Double,
    val macd: Double,
    val macdSignal: Double,
    val macdHistogram: Double,
    val ema9: Double,
    val ema21: Double,
    val ema50: Double,
    val ema200: Double,
    val sma20: Double,
    val sma50: Double,
    val sma200: Double,
    val bollingerUpper: Double,
    val bollingerMiddle: Double,
    val bollingerLower: Double,
    val bollingerPercentB: Double,
    val atr14: Double,
    val stochK: Double,
    val stochD: Double,
    val adx14: Double,
    val volumeRatio: Double,
    val vwap: Double,
    val supertrend: Double,
    val supertrendBullish: Boolean,
    val mfi14: Double,
    val cci20: Double,
    val williamsR14: Double,
    val obvTrendBullish: Boolean,
    val obvChangePct: Double,
    val pivotLevels: PivotLevels,
    val fibLevels: FibonacciLevels,
    val ema21Series: List<Double?>,
    val ema50Series: List<Double?>,
    val bollingerUpperSeries: List<Double?>,
    val bollingerLowerSeries: List<Double?>,
    val vwapSeries: List<Double?>,
    val supertrendSeries: List<Double?>,
    val supertrendBullSeries: List<Boolean?>,
    val rsiSeries: List<Double?>,
    val macdSeries: List<Double?>,
    val macdSignalSeries: List<Double?>,
    val macdHistSeries: List<Double?>,
    val stochKSeries: List<Double?>,
    val stochDSeries: List<Double?>,
    val mfiSeries: List<Double?>,
    val ichimokuTenkanSeries: List<Double?> = emptyList(),
    val ichimokuKijunSeries: List<Double?> = emptyList(),
    val ichimokuSenkouASeries: List<Double?> = emptyList(),
    val ichimokuSenkouBSeries: List<Double?> = emptyList(),
    val squeezeMomentumSeries: List<Double?> = emptyList(),
    val squeezeOnSeries: List<Boolean?> = emptyList(),
    val smartMoneyZones: List<SmartMoneyZone> = emptyList(),
    val tradeMarkers: List<ChartTradeMarker>,
    val entryZoneLow: Double,
    val entryZoneHigh: Double,
    val stopLossLevel: Double,
    val takeProfit1: Double,
    val takeProfit2: Double,
    val riskRewardRatio: Double,
    val compositeScore: Int,
    val signalTier: SignalTier,
    val breakdown: List<IndicatorSignalItem>,
    val structureAnalysis: ChartStructureAnalysis? = null
)

data class RlPolicyResult(
    val symbol: String,
    val optimalAction: RlAction,
    val confidencePct: Int,
    val qLong: Double,
    val qFlat: Double,
    val qReduce: Double,
    val currentStateDescription: String,
    val historicalWinRatePct: Double,
    val strategyReturnPct: Double,
    val buyAndHoldReturnPct: Double,
    val sharpeRatio: Double,
    val maxDrawdownPct: Double,
    val episodesTrained: Int,
    val strategyEquityCurve: List<Double>,
    val benchmarkEquityCurve: List<Double>,
    val rationale: String
)

enum class PredictionDirectionVote(val label: String) {
    BULLISH("BULLISH"),
    NEUTRAL("NEUTRAL"),
    BEARISH("BEARISH")
}

data class AiAgentPrediction(
    val agentId: String,
    val agentName: String,
    val specialty: String,
    val direction: PredictionDirectionVote,
    val upProbabilityPct: Int,
    val confidencePercent: Int,
    val targetLow: Double,
    val targetBase: Double,
    val targetHigh: Double,
    val keySignal: String,
    val horizonNote: String,
    val weight: Double
)

data class AiForecastResult(
    val symbol: String,
    val shortTermBias: String,
    val mediumTermBias: String,
    val longTermThesis: String,
    val projectedTargetLow: Double,
    val projectedTargetBase: Double,
    val projectedTargetHigh: Double,
    val confidencePercent: Int,
    val sentimentScore: Int,
    val sentimentLabel: String,
    val keyCatalysts: List<String>,
    val keyRiskFactors: List<String>,
    val entryExitGuidance: String,
    val riskManagementAdvice: String,
    val agentPredictions: List<AiAgentPrediction> = emptyList(),
    val consensusVerdict: String = "",
    val agreementPercent: Int = 0,
    val bullishVotes: Int = 0,
    val neutralVotes: Int = 0,
    val bearishVotes: Int = 0,
    val ensembleSpreadPct: Double = 0.0,
    val comparisonSummary: String = "",
    val recommendedAction: String = "",
    val conformalLowPrice: Double? = null,
    val conformalHighPrice: Double? = null,
    val tailRiskCvarNote: String = "",
    val generatedAtMs: Long = System.currentTimeMillis()
)

enum class AlertSeverity {
    CRITICAL,
    WARNING,
    INFO
}

data class TriggeredRiskAlert(
    val id: String,
    val symbol: String,
    val title: String,
    val detail: String,
    val severity: AlertSeverity
)

enum class MarketRegime(val label: String) {
    BULL_TREND("Bullish Trend"),
    BEAR_TREND("Bearish Trend"),
    LOW_VOL_RANGE("Low-Vol Mean Reversion"),
    HIGH_VOL_CHOP("High-Vol Chop"),
    PANIC_STRESS("Volatility Stress")
}

data class TripleBarrierSummary(
    val takeProfitPrice: Double,
    val stopLossPrice: Double,
    val verticalHorizonBars: Int,
    val tpFirstProbPct: Int,
    val slFirstProbPct: Int,
    val timeExpiryProbPct: Int,
    val historicalSampleCount: Int,
    val historicalTpHitRatePct: Int,
    val expectedPayoffR: Double
)

data class MetaLabelDecision(
    val primarySignalLabel: String,
    val metaPassProbabilityPct: Int,
    val passedFilter: Boolean,
    val falsePositiveReductionNote: String
)

data class FeatureStationarityStats(
    val fractionalDiffD: Double,
    val fracDiffZScore: Double,
    val stationarityScore: Int,
    val volatilityNormalizedMove: Double,
    val atrPct: Double,
    val volumeClockBarCount: Int,
    val orderFlowImbalancePct: Double,
    val spreadExpansionRatio: Double,
    val vwapDivergenceAtr: Double,
    val liquidityToxicityScore: Int
)

data class CpcvValidationReport(
    val numSplits: Int,
    val purgeBars: Int,
    val embargoBars: Int,
    val outOfSampleHitRatePct: Int,
    val brierSkillScore: Double,
    val overfitRiskLabel: String,
    val prunedDecayingFeatures: List<String>,
    val activeFeatureMda: List<Pair<String, Int>>
)

data class BaseLearnerVote(
    val modelFamily: String,
    val rawProbPct: Int,
    val calibratedProbPct: Int,
    val weightPct: Int,
    val signalLabel: String
)

data class CrossAssetContext(
    val benchmarkSymbol: String,
    val benchmarkChangePct: Double,
    val correlationToBenchmark: Double,
    val volatilityIndexSymbol: String?,
    val volatilityIndexLevel: Double?,
    val volatilityIndexChangePct: Double?,
    val macroSummary: String
)

data class ExplainableFeatureContribution(
    val featureName: String,
    val contributionPoints: Double,
    val detail: String
)

data class DriftAndEscalationStatus(
    val driftDetected: Boolean,
    val driftScorePct: Int,
    val rollingHitRatePct: Int,
    val calibrationAdjustmentNote: String,
    val escalateToHuman: Boolean,
    val escalationReasons: List<String>
)

data class SignalProcessingProfile(
    val kalmanFairValue: Double,
    val kalmanZScore: Double,
    val hurstExponent: Double,
    val hurstRegimeLabel: String,
    val sampleEntropy: Double,
    val waveletTrendEnergyPct: Int,
    val dominantCyclePeriodBars: Int,
    val cyclePhaseLabel: String
)

data class StochasticAndCausalProfile(
    val garchAnnualizedVolPct: Double,
    val volExpansionRatio: Double,
    val jumpIntensityPct: Int,
    val hawkesBurstScore: Int,
    val wassersteinShiftScore: Double,
    val grangerBenchmarkLeadScore: Int,
    val cointegrationSpreadZ: Double,
    val mcVar95Pct: Double,
    val mcCvar95Pct: Double,
    val conformalLowPrice: Double,
    val conformalHighPrice: Double
)

data class InstitutionalQuantReport(
    val regime: MarketRegime,
    val regimeConfidencePct: Int,
    val tripleBarrier: TripleBarrierSummary,
    val metaLabel: MetaLabelDecision,
    val features: FeatureStationarityStats,
    val cpcv: CpcvValidationReport,
    val stackedModels: List<BaseLearnerVote>,
    val rawStackedUpProbPct: Int,
    val calibratedUpProbPct: Int,
    val crossAsset: CrossAssetContext,
    val xaiAttributions: List<ExplainableFeatureContribution>,
    val driftAndEscalation: DriftAndEscalationStatus,
    val probabilityHeadline: String,
    val signalProcessing: SignalProcessingProfile? = null,
    val stochasticAndCausal: StochasticAndCausalProfile? = null
)

sealed interface UiState<out T> {
    data object Idle : UiState<Nothing>
    data object Loading : UiState<Nothing>
    data class Streaming(val partialText: String) : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
