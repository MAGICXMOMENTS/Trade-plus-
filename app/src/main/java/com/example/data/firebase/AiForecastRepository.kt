package com.example.data.firebase

import android.util.Log
import com.example.data.model.AiForecastResult
import com.example.data.model.Position
import com.example.data.model.PredictionDirectionVote
import com.example.data.model.RiskProfile
import com.example.data.model.RlPolicyResult
import com.example.data.model.TechnicalAnalysisResult
import com.example.data.model.TradingViewQuote
import com.example.data.remote.currencyFor
import com.example.data.remote.isIndianStock
import com.example.quant.AiPredictorOutput
import com.example.quant.EnsemblePredictionAggregator
import com.example.quant.PredictionEngine
import com.example.quant.StrongPredictionResult
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.appcheck.FirebaseAppCheck
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.Locale

class AiForecastRepository {

    private val appCheckRecoveryMutex = Mutex()

    private val agentForecastSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "directionVote" to Schema.enumeration(
                    values = listOf("BULLISH", "NEUTRAL", "BEARISH"),
                    description = "Primary directional vote"
                ),
                "shortTermBias" to Schema.string(description = "Short-term (1-2 weeks) directional market bias"),
                "mediumTermBias" to Schema.string(description = "Medium-term (1-3 months) directional trend outlook"),
                "upProbabilityPct" to Schema.integer(description = "Estimated upside probability percentage from 5 to 95"),
                "confidencePercent" to Schema.integer(description = "Predictor conviction from 10 to 98"),
                "sentimentScore" to Schema.integer(description = "Sentiment score from -100 to 100"),
                "projectedTargetLow" to Schema.double(description = "Conservative bear-case price target in asset currency"),
                "projectedTargetBase" to Schema.double(description = "Base-case 3-6 month price target in asset currency"),
                "projectedTargetHigh" to Schema.double(description = "Bull-case upside price target in asset currency"),
                "keySignal" to Schema.string(description = "One crisp 3-6 word headline signal from this specialist lens"),
                "thesis" to Schema.string(description = "Concise 2-sentence institutional thesis from this specialist perspective"),
                "keyCatalysts" to Schema.array(
                    items = Schema.string(),
                    description = "2 concise catalysts or setups supporting the view"
                ),
                "keyRiskFactors" to Schema.array(
                    items = Schema.string(),
                    description = "2 concise risk factors or price invalidation levels"
                ),
                "entryExitGuidance" to Schema.string(description = "Concrete entry zone, stop-loss, and scaling profit plan"),
                "riskManagementAdvice" to Schema.string(description = "Sizing and capital preservation guidance tailored to user risk limits")
            )
        )
    }

    // Specialist Predictor 1: Technical & Market Structure AI
    private val technicalStrategistModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = agentForecastSchema
                temperature = 0.15f
            }
        )
    }

    // Specialist Predictor 2: Fast Quantitative & RL Probability AI
    private val quantAnalystModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = agentForecastSchema
                temperature = 0.15f
            }
        )
    }

    // Specialist Predictor 3: Econometric, Signal Processing & Causal Tail-Risk AI
    private val econometricTailRiskModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = agentForecastSchema
                temperature = 0.20f
            }
        )
    }

    // Specialist Predictor 4: Institutional Macro & Risk Sentinel AI
    private val riskSentinelModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = agentForecastSchema
                temperature = 0.25f
            }
        )
    }

    private val streamingModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                temperature = 0.3f
            }
        )
    }

    suspend fun generatePredictiveForecast(
        quote: TradingViewQuote,
        technicals: TechnicalAnalysisResult,
        rlPolicy: RlPolicyResult,
        riskProfile: RiskProfile,
        quantPrediction: StrongPredictionResult? = null
    ): AiForecastResult {
        val curr = currencyFor(quote.exchange, quote.symbol)
        val currCode = if (curr == "₹") "INR" else "USD"
        val telemetryBlock = buildSharedTelemetry(
            quote = quote,
            technicals = technicals,
            rlPolicy = rlPolicy,
            riskProfile = riskProfile,
            quantPrediction = quantPrediction,
            curr = curr,
            currCode = currCode
        )

        val techPrompt = buildString {
            appendLine("ROLE: AI Technical & Price-Action Strategist.")
            appendLine("Focus heavily on chart structure, Supertrend, Ichimoku Cloud, TTM Squeeze, Smart Money FVG/Order Blocks, VWAP, Kalman fair-value z-score, Fourier cycle phase, and Fibonacci pivots.")
            appendLine(telemetryBlock)
            appendLine("Keep projectedTargetLow < projectedTargetBase < projectedTargetHigh in $currCode, anchored strictly to ATR, pivots, conformal bounds, and 52W range.")
        }

        val quantPrompt = buildString {
            appendLine("ROLE: AI Quantitative, Reservoir & Reinforcement-Learning Analyst.")
            appendLine("Focus heavily on 4-family stack (Boosted Stumps, Sequence Attention, L2 Ridge, Echo State Reservoir), Triple-Barrier odds, Meta-Labeling, CPCV OOS accuracy, Q-Learning Q-values, and Sharpe ratio.")
            appendLine(telemetryBlock)
            appendLine("Keep projectedTargetLow < projectedTargetBase < projectedTargetHigh in $currCode calibrated to statistical volatility.")
        }

        val econometricPrompt = buildString {
            appendLine("ROLE: AI Econometric, Causal Inference & Tail-Risk Analyst.")
            appendLine("Focus heavily on Kalman Filter fair value, Hurst Exponent regime persistence, Sample Entropy, Haar Wavelet trend energy, GARCH(1,1) vol expansion, Jump-Diffusion VaR/CVaR, Hawkes burst clusters, 1-Wasserstein shift, Granger causality lead score, cointegration spread Z, and Split-Conformal 80% intervals.")
            appendLine(telemetryBlock)
            appendLine("Keep projectedTargetLow < projectedTargetBase < projectedTargetHigh in $currCode tightly grounded in conformal quantile bounds and tail-risk symmetry.")
        }

        val riskPrompt = buildString {
            appendLine("ROLE: AI Macro Sentiment & Risk Sentinel.")
            appendLine("Focus heavily on TradingView institutional rating consensus, cross-asset macro beta, Wasserstein drift, MC 95% CVaR downside tail, OBV accumulation/distribution, and strict adherence to user risk limits.")
            appendLine(telemetryBlock)
            appendLine("Keep projectedTargetLow < projectedTargetBase < projectedTargetHigh in $currCode with disciplined capital protection.")
        }

        suspend fun runAllPredictors(): List<Result<AiPredictorOutput>> = withTimeout(60_000L) {
            coroutineScope {
                val dTech = async {
                    runAgentPrediction(
                        model = technicalStrategistModel,
                        agentId = "tech_strategist",
                        agentName = "AI Technical Strategist",
                        specialty = "Chart Structure, SMC & Cycles",
                        weight = 0.26,
                        prompt = techPrompt,
                        referencePrice = quote.price
                    )
                }
                val dQuant = async {
                    runAgentPrediction(
                        model = quantAnalystModel,
                        agentId = "quant_rl_analyst",
                        agentName = "AI Quant, Reservoir & RL",
                        specialty = "4-Model Stack, Q-Policy & CPCV",
                        weight = 0.22,
                        prompt = quantPrompt,
                        referencePrice = quote.price
                    )
                }
                val dEcon = async {
                    runAgentPrediction(
                        model = econometricTailRiskModel,
                        agentId = "econometric_causal_analyst",
                        agentName = "AI Econometric & Causal",
                        specialty = "Kalman, Hurst, GARCH, Granger & CVaR",
                        weight = 0.18,
                        prompt = econometricPrompt,
                        referencePrice = quote.price
                    )
                }
                val dRisk = async {
                    runAgentPrediction(
                        model = riskSentinelModel,
                        agentId = "risk_sentinel",
                        agentName = "AI Macro & Risk Sentinel",
                        specialty = "Tail-Risk, Drift & Downside Guard",
                        weight = 0.18,
                        prompt = riskPrompt,
                        referencePrice = quote.price
                    )
                }
                listOf(dTech.await(), dQuant.await(), dEcon.await(), dRisk.await())
            }
        }

        var outcomes = runAllPredictors()
        var successes = outcomes.mapNotNull { it.getOrNull() }
        if (successes.isEmpty()) {
            val firstErr = outcomes.firstNotNullOfOrNull { it.exceptionOrNull() }
            if (firstErr != null && isAppCheckError(firstErr)) {
                val recovery = tryRecoverWithRecaptchaFallback()
                if (recovery.isSuccess) {
                    val retryOutcomes = runAllPredictors()
                    val retrySuccesses = retryOutcomes.mapNotNull { it.getOrNull() }
                    if (retrySuccesses.isNotEmpty()) {
                        successes = retrySuccesses
                    } else {
                        val retryErr = retryOutcomes.firstNotNullOfOrNull { it.exceptionOrNull() } ?: firstErr
                        if (isAppCheckError(retryErr)) {
                            restoreDebugAppCheckProvider()
                        }
                        throw retryErr
                    }
                } else {
                    val fallbackMsg = recovery.exceptionOrNull()?.localizedMessage?.takeIf { it.isNotBlank() }
                    if (fallbackMsg != null && !fallbackMsg.contains("Launch debug token", ignoreCase = true)) {
                        throw IllegalStateException(
                            "${firstErr.localizedMessage ?: "Firebase App Check token is invalid."} (reCAPTCHA fallback: $fallbackMsg)",
                            firstErr
                        )
                    }
                    throw firstErr
                }
            } else {
                throw firstErr ?: IllegalStateException("All AI predictors returned empty responses.")
            }
        }

        val anchorQuant = quantPrediction ?: PredictionEngine.predict(
            symbol = quote.symbol,
            bars = emptyList(),
            tech = technicals,
            rl = rlPolicy,
            quote = quote,
            currencySymbol = curr
        )

        return EnsemblePredictionAggregator.synthesizeEnsemble(
            quote = quote,
            technicals = technicals,
            rlPolicy = rlPolicy,
            riskProfile = riskProfile,
            cloudPredictions = successes,
            quantPrediction = anchorQuant,
            currencySymbol = curr
        )
    }

    private suspend fun runAgentPrediction(
        model: GenerativeModel,
        agentId: String,
        agentName: String,
        specialty: String,
        weight: Double,
        prompt: String,
        referencePrice: Double
    ): Result<AiPredictorOutput> {
        return try {
            val response = model.generateContent(prompt)
            val jsonText = response.text
                ?: throw IllegalStateException("$agentName returned empty response.")
            val json = JSONObject(jsonText)

            val catalystsArr = json.optJSONArray("keyCatalysts")
            val risksArr = json.optJSONArray("keyRiskFactors")
            val catalysts = if (catalystsArr != null) {
                (0 until catalystsArr.length()).map { catalystsArr.optString(it).trim() }.filter { it.isNotEmpty() }
            } else emptyList()
            val risks = if (risksArr != null) {
                (0 until risksArr.length()).map { risksArr.optString(it).trim() }.filter { it.isNotEmpty() }
            } else emptyList()

            val rawLow = json.optDouble("projectedTargetLow", referencePrice * 0.92)
                .takeIf { it.isFinite() && it > 0.0 } ?: (referencePrice * 0.92)
            val rawBase = json.optDouble("projectedTargetBase", referencePrice * 1.06)
                .takeIf { it.isFinite() && it > 0.0 } ?: (referencePrice * 1.06)
            val rawHigh = json.optDouble("projectedTargetHigh", referencePrice * 1.18)
                .takeIf { it.isFinite() && it > 0.0 } ?: (referencePrice * 1.18)
            val ordered = listOf(rawLow, rawBase, rawHigh).sorted()

            val voteRaw = json.optString("directionVote", "NEUTRAL").trim().uppercase(Locale.US)
            val vote = when (voteRaw) {
                "BULLISH" -> PredictionDirectionVote.BULLISH
                "BEARISH" -> PredictionDirectionVote.BEARISH
                else -> PredictionDirectionVote.NEUTRAL
            }

            Result.success(
                AiPredictorOutput(
                    agentId = agentId,
                    agentName = agentName,
                    specialty = specialty,
                    weight = weight,
                    shortTermBias = json.optString("shortTermBias", "Neutral"),
                    mediumTermBias = json.optString("mediumTermBias", "Constructive"),
                    directionVote = vote,
                    upProbabilityPct = json.optInt("upProbabilityPct", 50).coerceIn(1, 99),
                    confidencePercent = json.optInt("confidencePercent", 65).coerceIn(1, 99),
                    sentimentScore = json.optInt("sentimentScore", 0).coerceIn(-100, 100),
                    targetLow = ordered[0],
                    targetBase = ordered[1],
                    targetHigh = ordered[2],
                    keySignal = json.optString("keySignal", vote.label),
                    thesis = json.optString("thesis", ""),
                    catalysts = catalysts,
                    riskFactors = risks,
                    entryExitGuidance = json.optString("entryExitGuidance", ""),
                    riskManagementAdvice = json.optString("riskManagementAdvice", "")
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "$agentName inference error: ${e.message}", e)
            Result.failure(e)
        }
    }

    private fun buildSharedTelemetry(
        quote: TradingViewQuote,
        technicals: TechnicalAnalysisResult,
        rlPolicy: RlPolicyResult,
        riskProfile: RiskProfile,
        quantPrediction: StrongPredictionResult?,
        curr: String,
        currCode: String
    ): String {
        val tenkan = technicals.ichimokuTenkanSeries.lastOrNull { it != null }
        val kijun = technicals.ichimokuKijunSeries.lastOrNull { it != null }
        val squeezeMom = technicals.squeezeMomentumSeries.lastOrNull { it != null }
        val squeezeOn = technicals.squeezeOnSeries.lastOrNull { it != null }
        val inst = quantPrediction?.institutionalReport

        return buildString {
            appendLine("ASSET: ${quote.symbol} (${quote.companyName}) | Currency: $currCode ($curr)")
            appendLine("=== LIVE MARKET DATA (TradingView) ===")
            appendLine("Price: $curr${fmt(quote.price)} (${String.format(Locale.US, "%+.2f", quote.changePct)}%)")
            appendLine("Sector: ${quote.sector} | Exchange: ${quote.exchange}")
            appendLine("52W Range: $curr${fmt(quote.low52w ?: quote.price * 0.8)} - $curr${fmt(quote.high52w ?: quote.price * 1.2)}")
            appendLine("TV Consensus (All / MA / Osc): ${fmt(quote.tvRecommendAll)} / ${fmt(quote.tvRecommendMa)} / ${fmt(quote.tvRecommendOsc)}")
            appendLine("TV Sentiment Score: ${quote.sentimentScore} (${quote.sentimentLabel})")
            appendLine()
            if (inst != null) {
                appendLine("=== INSTITUTIONAL QUANT & VALIDATION ARCHITECTURE ===")
                appendLine("Market Regime: ${inst.regime.label} (${inst.regimeConfidencePct}% conf)")
                appendLine("Triple-Barrier Odds: ${inst.probabilityHeadline} | TP=${inst.tripleBarrier.tpFirstProbPct}%, Timeout=${inst.tripleBarrier.timeExpiryProbPct}%, SL=${inst.tripleBarrier.slFirstProbPct}% | Exp R=${fmt(inst.tripleBarrier.expectedPayoffR)}")
                appendLine("Meta-Labeling Gate: ${inst.metaLabel.primarySignalLabel} -> ${if (inst.metaLabel.passedFilter) "PASSED" else "FILTERED"} (${inst.metaLabel.metaPassProbabilityPct}% pass prob) | ${inst.metaLabel.falsePositiveReductionNote}")
                appendLine("Calibrated Stack Up-Prob: ${inst.calibratedUpProbPct}% (Raw ${inst.rawStackedUpProbPct}%) across [${inst.stackedModels.joinToString { "${it.modelFamily}: ${it.calibratedProbPct}%" }}]")
                appendLine("CPCV Purged OOS Validation (${inst.cpcv.numSplits} folds, purge=${inst.cpcv.purgeBars}, embargo=${inst.cpcv.embargoBars}): Hit Rate=${inst.cpcv.outOfSampleHitRatePct}% | Brier Skill=${fmt(inst.cpcv.brierSkillScore)} | Pruned Decayed Features=${inst.cpcv.prunedDecayingFeatures.ifEmpty { listOf("None") }.joinToString()}")
                appendLine("Stationarity & Microstructure: FracDiff(d=0.40) z=${fmt(inst.features.fracDiffZScore)} (${inst.features.stationarityScore}% stat) | Vol-Norm Move=${fmt(inst.features.volatilityNormalizedMove)} ATR | Order-Flow Imbalance=${fmt(inst.features.orderFlowImbalancePct)}% | Spread Ratio=${fmt(inst.features.spreadExpansionRatio)}x | Flow Toxicity=${inst.features.liquidityToxicityScore}/100")
                appendLine("Cross-Asset Macro: ${inst.crossAsset.macroSummary}")
                inst.signalProcessing?.let { sp ->
                    appendLine("Signal Processing: Kalman Fair=$curr${fmt(sp.kalmanFairValue)} (z=${String.format(Locale.US, "%+.2f", sp.kalmanZScore)}) | Hurst=${fmt(sp.hurstExponent)} (${sp.hurstRegimeLabel}) | SampleEntropy=${fmt(sp.sampleEntropy)} | Haar Wavelet Trend Energy=${sp.waveletTrendEnergyPct}% | Fourier Cycle=${sp.dominantCyclePeriodBars} bars (${sp.cyclePhaseLabel})")
                }
                inst.stochasticAndCausal?.let { sc ->
                    appendLine("Stochastic, Causal & Conformal: GARCH(1,1) AnnVol=${fmt(sc.garchAnnualizedVolPct)}% (${fmt(sc.volExpansionRatio)}x) | JumpIntensity=${sc.jumpIntensityPct}% | HawkesBurst=${sc.hawkesBurstScore}/100 | Wasserstein-1 Shift=${fmt(sc.wassersteinShiftScore)}σ | GrangerLead=${sc.grangerBenchmarkLeadScore}/100 | CointZ=${String.format(Locale.US, "%+.2f", sc.cointegrationSpreadZ)} | Split-Conformal 80%=[$curr${fmt(sc.conformalLowPrice)}..$curr${fmt(sc.conformalHighPrice)}] | MC 95% VaR=-${fmt(sc.mcVar95Pct)}% / CVaR=-${fmt(sc.mcCvar95Pct)}%")
                }
                appendLine("Drift & Human Escalation: Drift=${inst.driftAndEscalation.driftScorePct}% (Detected=${inst.driftAndEscalation.driftDetected}) | EscalateToHuman=${inst.driftAndEscalation.escalateToHuman} (${inst.driftAndEscalation.escalationReasons.joinToString().ifBlank { "No anomalies" }})")
                appendLine()
            }
            appendLine("=== TECHNICAL & PRO INDICATORS (OHLCV) ===")
            appendLine("Composite Score: ${technicals.compositeScore}/100 (${technicals.signalTier.label})")
            appendLine("RSI(14): ${fmt(technicals.rsi14)} | Stochastic %K/%D: ${fmt(technicals.stochK)}/${fmt(technicals.stochD)} | MFI(14): ${fmt(technicals.mfi14)}")
            appendLine("MACD(12,26,9): ${fmt(technicals.macd)} | Signal: ${fmt(technicals.macdSignal)} | Hist: ${fmt(technicals.macdHistogram)}")
            appendLine("Supertrend(10,3): $curr${fmt(technicals.supertrend)} (${if (technicals.supertrendBullish) "Bullish" else "Bearish"}) | VWAP: $curr${fmt(technicals.vwap)}")
            if (tenkan != null && kijun != null) {
                appendLine("Ichimoku Tenkan/Kijun: $curr${fmt(tenkan)} / $curr${fmt(kijun)}")
            }
            if (squeezeMom != null) {
                appendLine("TTM Squeeze: ${if (squeezeOn == true) "COMPRESSION ON" else "FIRED"} | Momentum: ${fmt(squeezeMom)}")
            }
            appendLine("Smart Money Zones Detected: ${technicals.smartMoneyZones.size} (Bullish=${technicals.smartMoneyZones.count { it.isBullish }}, Bearish=${technicals.smartMoneyZones.count { !it.isBullish }})")
            appendLine("EMA9/21/50/200: ${fmt(technicals.ema9)} / ${fmt(technicals.ema21)} / ${fmt(technicals.ema50)} / ${fmt(technicals.ema200)}")
            appendLine("Bollinger %B: ${fmt(technicals.bollingerPercentB * 100)}% | ATR(14): $curr${fmt(technicals.atr14)} | ADX(14): ${fmt(technicals.adx14)}")
            appendLine("Volume Ratio vs 20d Avg: ${fmt(technicals.volumeRatio)}x | CCI(20): ${fmt(technicals.cci20)} | OBV Flow: ${if (technicals.obvTrendBullish) "Accumulation" else "Distribution"}")
            appendLine("ATR Trade Levels -> Entry: $curr${fmt(technicals.entryZoneLow)}-$curr${fmt(technicals.entryZoneHigh)}, SL: $curr${fmt(technicals.stopLossLevel)}, TP1: $curr${fmt(technicals.takeProfit1)}, TP2: $curr${fmt(technicals.takeProfit2)} (R:R ${fmt(technicals.riskRewardRatio)})")
            appendLine()
            appendLine("=== REINFORCEMENT LEARNING (Q-LEARNING) TELEMETRY ===")
            appendLine("State: ${rlPolicy.currentStateDescription}")
            appendLine("Optimal Action: ${rlPolicy.optimalAction.label} (${rlPolicy.confidencePct}% policy confidence)")
            appendLine("Q-Values -> Long: ${fmt(rlPolicy.qLong)}, Flat: ${fmt(rlPolicy.qFlat)}, Reduce: ${fmt(rlPolicy.qReduce)}")
            appendLine("Walk-Forward Backtest -> Strategy Return: ${fmt(rlPolicy.strategyReturnPct)}% vs Buy&Hold: ${fmt(rlPolicy.buyAndHoldReturnPct)}% | Win Rate: ${fmt(rlPolicy.historicalWinRatePct)}% | Sharpe: ${fmt(rlPolicy.sharpeRatio)} | Max DD: ${fmt(rlPolicy.maxDrawdownPct)}%")
            appendLine()
            appendLine("=== USER RISK PROFILE ===")
            appendLine("Tolerance: ${riskProfile.riskTolerance} | Capital: ${fmt(riskProfile.accountCapital)} | Risk/Trade: ${riskProfile.defaultRiskPerTradePct}% | Max DD Limit: ${riskProfile.maxPortfolioDrawdownPct}%")
        }
    }

    fun streamPortfolioRiskAudit(
        positions: List<Position>,
        liveQuotes: Map<String, TradingViewQuote>,
        riskProfile: RiskProfile
    ): Flow<String> = flow {
        val portCurr = if (positions.isNotEmpty() && positions.all { isIndianStock(it.exchange, it.symbol) }) "₹" else "$"
        val prompt = buildString {
            appendLine("You are an institutional portfolio risk manager. Provide a concise, actionable portfolio risk & exit-timing briefing in plain structured sections (1. Portfolio Risk Score & Concentration, 2. Stop-Loss & Drawdown Alerts, 3. Tactical Rebalancing Guidance).")
            appendLine("User Risk Profile: ${riskProfile.riskTolerance}, Capital $portCurr${fmt(riskProfile.accountCapital)}, Max Risk/Trade ${riskProfile.defaultRiskPerTradePct}%, Max Drawdown ${riskProfile.maxPortfolioDrawdownPct}%.")
            appendLine("Active Positions:")
            if (positions.isEmpty()) {
                appendLine("- No open positions yet. Advise on disciplined watchlist screening and position sizing.")
            } else {
                positions.forEach { pos ->
                    val quote = liveQuotes[pos.symbol.uppercase()]
                    val posCurr = currencyFor(quote?.exchange?.ifBlank { pos.exchange } ?: pos.exchange, pos.symbol)
                    val curPrice = quote?.price ?: pos.avgEntryPrice
                    val pnlPct = if (pos.avgEntryPrice > 0.0) {
                        ((curPrice - pos.avgEntryPrice) / pos.avgEntryPrice) * 100.0
                    } else 0.0
                    val value = curPrice * pos.shares
                    appendLine("- ${pos.symbol}: ${pos.shares} sh @ avg $posCurr${fmt(pos.avgEntryPrice)} | Live $posCurr${fmt(curPrice)} (${String.format(Locale.US, "%+.2f", pnlPct)}%) | Value $posCurr${fmt(value)} | SL $posCurr${fmt(pos.stopLossPrice)} | TP $posCurr${fmt(pos.takeProfitPrice)} | TV RSI: ${quote?.tvRsi?.let { fmt(it) } ?: "N/A"} | TV Sentiment: ${quote?.sentimentLabel ?: "N/A"}")
                }
            }
            appendLine("Be concise, specific to the tickers and levels above, and end with a one-line informational research disclaimer.")
        }

        val accumulated = StringBuilder()
        suspend fun executeStream() {
            accumulated.setLength(0)
            withTimeout(60_000L) {
                streamingModel.generateContentStream(prompt).collect { chunk ->
                    val piece = chunk.text.orEmpty()
                    if (piece.isNotEmpty()) {
                        accumulated.append(piece)
                        emit(accumulated.toString())
                    }
                }
            }
            if (accumulated.isBlank()) {
                throw IllegalStateException("AI risk audit returned an empty stream.")
            }
        }

        try {
            executeStream()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (accumulated.isBlank() && isAppCheckError(e)) {
                val recovery = tryRecoverWithRecaptchaFallback()
                if (recovery.isSuccess) {
                    try {
                        executeStream()
                        return@flow
                    } catch (retryErr: CancellationException) {
                        throw retryErr
                    } catch (retryErr: Exception) {
                        if (isAppCheckError(retryErr)) {
                            restoreDebugAppCheckProvider()
                        }
                        Log.e(TAG, "Portfolio risk audit failed after reCAPTCHA fallback", retryErr)
                        throw retryErr
                    }
                } else {
                    val fallbackMsg = recovery.exceptionOrNull()?.localizedMessage?.takeIf { it.isNotBlank() }
                    Log.e(TAG, "Portfolio risk audit failed (App Check fallback: $fallbackMsg)", e)
                    if (fallbackMsg != null && !fallbackMsg.contains("Launch debug token", ignoreCase = true)) {
                        throw IllegalStateException(
                            "${e.localizedMessage ?: "Firebase App Check token is invalid."} (reCAPTCHA fallback: $fallbackMsg)",
                            e
                        )
                    }
                }
            }
            Log.e(TAG, "Portfolio risk audit failed", e)
            throw e
        }
    }

    private suspend fun tryRecoverWithRecaptchaFallback(): Result<Unit> = appCheckRecoveryMutex.withLock {
        val appContext = try {
            FirebaseApp.getInstance().applicationContext
        } catch (t: Throwable) {
            return Result.failure(t)
        }
        val activation = activateRecaptchaFallback(appContext)
        if (activation.isFailure) return activation
        return try {
            FirebaseAppCheck.getInstance().getAppCheckToken(true).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.w(TAG, "reCAPTCHA App Check fallback token refresh failed: ${t.message}")
            restoreDebugAppCheckProvider()
            Result.failure(t)
        }
    }

    private fun isAppCheckError(error: Throwable): Boolean {
        val chain = generateSequence(error) { it.cause }
            .mapNotNull { it.message }
            .joinToString(" | ")
        return chain.contains("App Check", ignoreCase = true) ||
            chain.contains("attestation", ignoreCase = true) ||
            chain.contains("403", ignoreCase = true)
    }

    private fun fmt(v: Double): String = String.format(Locale.US, "%.2f", v)

    companion object {
        private const val TAG = "AiForecastRepo"
    }
}
