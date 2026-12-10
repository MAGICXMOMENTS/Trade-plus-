package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.InstitutionalQuantReport
import com.example.data.model.MarketRegime
import com.example.data.model.formatAssetNumber
import com.example.ui.theme.AiCyan
import com.example.ui.theme.AiCyanDim
import com.example.ui.theme.BearCoral
import com.example.ui.theme.BearCoralDim
import com.example.ui.theme.BullEmerald
import com.example.ui.theme.BullEmeraldDim
import com.example.ui.theme.MonoNumericSmall
import com.example.ui.theme.RiskAmber
import com.example.ui.theme.RiskAmberDim
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalSurface
import com.example.ui.theme.TerminalSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.abs

@Composable
fun InstitutionalQuantEdgeCard(
    currency: String,
    report: InstitutionalQuantReport,
    exchange: String = "",
    symbol: String = "",
    modifier: Modifier = Modifier
) {
    val regimeColor = when (report.regime) {
        MarketRegime.BULL_TREND -> BullEmerald
        MarketRegime.BEAR_TREND, MarketRegime.PANIC_STRESS -> BearCoral
        MarketRegime.LOW_VOL_RANGE -> AiCyan
        MarketRegime.HIGH_VOL_CHOP -> RiskAmber
    }
    val metaColor = if (report.metaLabel.passedFilter) BullEmerald else RiskAmber
    val escalation = report.driftAndEscalation

    Card(
        colors = CardDefaults.cardColors(containerColor = TerminalSurface),
        border = BorderStroke(
            1.dp,
            if (escalation.escalateToHuman) RiskAmber.copy(alpha = 0.7f) else AiCyan.copy(alpha = 0.45f)
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("institutional_quant_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Analytics, contentDescription = null, tint = AiCyan, modifier = Modifier.size(18.dp))
                    Column {
                        Text(
                            text = "INSTITUTIONAL QUANT & VALIDATION",
                            style = MaterialTheme.typography.labelSmall,
                            color = AiCyan,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Triple-Barrier • Meta-Label • CPCV",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Surface(
                    color = AiCyanDim,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "${report.calibratedUpProbPct}% CAL UP",
                        style = MaterialTheme.typography.labelMedium,
                        color = AiCyan,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Human-in-the-Loop Escalation Alert Banner
            if (escalation.escalateToHuman) {
                Surface(
                    color = RiskAmberDim.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, RiskAmber.copy(alpha = 0.75f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = RiskAmber, modifier = Modifier.size(16.dp))
                            Text(
                                text = "HUMAN-IN-THE-LOOP ESCALATION (SIGNAL THROTTLED)",
                                style = MaterialTheme.typography.labelSmall,
                                color = RiskAmber,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        escalation.escalationReasons.forEach { reason ->
                            Text("• $reason", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }

            // Regime, Meta-Labeling & CPCV Summary Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = regimeColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, regimeColor.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "Regime: ${report.regime.label} (${report.regimeConfidencePct}%)",
                        style = MaterialTheme.typography.labelSmall,
                        color = regimeColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Surface(
                    color = metaColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, metaColor.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (report.metaLabel.passedFilter) Icons.Filled.CheckCircle else Icons.Filled.WarningAmber,
                            contentDescription = null,
                            tint = metaColor,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "Meta-Label: ${if (report.metaLabel.passedFilter) "PASS" else "FILTERED"} (${report.metaLabel.metaPassProbabilityPct}%)",
                            style = MaterialTheme.typography.labelSmall,
                            color = metaColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Surface(
                    color = TerminalSurfaceElevated,
                    border = BorderStroke(1.dp, TerminalBorder),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "CPCV ${report.cpcv.numSplits}F (P=${report.cpcv.purgeBars}, E=${report.cpcv.embargoBars}): ${report.cpcv.outOfSampleHitRatePct}% OOS",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // 1. Calibrated Triple-Barrier Probabilities
            val tb = report.tripleBarrier
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(TerminalSurfaceElevated)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Triple-Barrier Outcome (${tb.verticalHorizonBars}-Bar Horizon)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = String.format(Locale.US, "Exp %+.2fR", tb.expectedPayoffR),
                        style = MonoNumericSmall,
                        color = if (tb.expectedPayoffR >= 0.0) BullEmerald else BearCoral,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = report.probabilityHeadline,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                // Stacked Horizontal Probability Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                ) {
                    Box(
                        modifier = Modifier
                            .weight(tb.tpFirstProbPct.coerceAtLeast(1).toFloat())
                            .height(8.dp)
                            .background(BullEmerald)
                    )
                    Box(
                        modifier = Modifier
                            .weight(tb.timeExpiryProbPct.coerceAtLeast(1).toFloat())
                            .height(8.dp)
                            .background(RiskAmber)
                    )
                    Box(
                        modifier = Modifier
                            .weight(tb.slFirstProbPct.coerceAtLeast(1).toFloat())
                            .height(8.dp)
                            .background(BearCoral)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "TP First: ${tb.tpFirstProbPct}% ($currency${fmtQ(tb.takeProfitPrice, exchange, symbol)})",
                        style = MonoNumericSmall,
                        color = BullEmerald
                    )
                    Text(
                        text = "Time: ${tb.timeExpiryProbPct}%",
                        style = MonoNumericSmall,
                        color = RiskAmber
                    )
                    Text(
                        text = "SL First: ${tb.slFirstProbPct}% ($currency${fmtQ(tb.stopLossPrice, exchange, symbol)})",
                        style = MonoNumericSmall,
                        color = BearCoral
                    )
                }
                Text(
                    text = "Meta-Filter: ${report.metaLabel.falsePositiveReductionNote}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }

            // 2. Uncorrelated 3-Family Model Stack & Platt Calibration
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(TerminalSurfaceElevated)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Uncorrelated Model Stack (Platt Calibrated)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Raw ${report.rawStackedUpProbPct}% → Cal ${report.calibratedUpProbPct}%",
                        style = MonoNumericSmall,
                        color = AiCyan
                    )
                }
                report.stackedModels.forEach { m ->
                    val col = when {
                        m.calibratedProbPct >= 56 -> BullEmerald
                        m.calibratedProbPct <= 44 -> BearCoral
                        else -> RiskAmber
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${m.modelFamily} (${m.weightPct}%)",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${m.signalLabel} ${m.calibratedProbPct}% (raw ${m.rawProbPct}%)",
                            style = MonoNumericSmall,
                            color = col
                        )
                    }
                }
            }

            // 3. Explainable AI (XAI) Feature Attribution & MDA Pruning
            if (report.xaiAttributions.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(TerminalSurfaceElevated)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Explainable Attribution (SHAP-Style Drivers)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    report.xaiAttributions.forEach { attr ->
                        val isPos = attr.contributionPoints >= 0.0
                        val barColor = if (isPos) BullEmerald else BearCoral
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(attr.featureName, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                Text(attr.detail, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            }
                            Surface(
                                color = if (isPos) BullEmeraldDim else BearCoralDim,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = String.format(Locale.US, "%+.1f pts", attr.contributionPoints),
                                    style = MonoNumericSmall,
                                    color = barColor,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    if (report.cpcv.prunedDecayingFeatures.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "MDA Auto-Pruned (Decayed): ${report.cpcv.prunedDecayingFeatures.joinToString()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = RiskAmber
                        )
                    }
                }
            }

            // 4. Fractional Diff, Volume-Clock Microstructure & Cross-Asset Macro + Drift Footer
            val feat = report.features
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(TerminalSurfaceElevated)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Stationarity, Microstructure & Macro Correlation",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = String.format(
                        Locale.US,
                        "FracDiff(d=%.2f) z=%+.2f (%d%% stat) • Vol-Norm %+.2f ATR • ATR %.2f%%",
                        feat.fractionalDiffD,
                        feat.fracDiffZScore,
                        feat.stationarityScore,
                        feat.volatilityNormalizedMove,
                        feat.atrPct
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Text(
                    text = String.format(
                        Locale.US,
                        "Volume-Clock %d bars • Flow Imb %+.0f%% • Spread %.2fx • Toxicity %d/100",
                        feat.volumeClockBarCount,
                        feat.orderFlowImbalancePct,
                        feat.spreadExpansionRatio,
                        feat.liquidityToxicityScore
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Text(
                    text = "Cross-Asset: ${report.crossAsset.macroSummary}",
                    style = MaterialTheme.typography.bodySmall,
                    color = AiCyan
                )
                Text(
                    text = "Drift Monitor (${escalation.driftScorePct}%): ${escalation.calibrationAdjustmentNote}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (escalation.driftDetected) RiskAmber else TextMuted
                )
            }

            // 5. Signal Processing, Stochastic Tail-Risk, Causality & Conformal Bounds
            val sp = report.signalProcessing
            val sc = report.stochasticAndCausal
            if (sp != null || sc != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(TerminalSurfaceElevated)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = "Signal Processing, Causality & Tail-Risk",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    if (sp != null) {
                        Text(
                            text = "Kalman Fair $currency${fmtQ(sp.kalmanFairValue, exchange, symbol)} " +
                                String.format(Locale.US, "(z=%+.2f) • Hurst H=%.2f (%s)", sp.kalmanZScore, sp.hurstExponent, sp.hurstRegimeLabel),
                            style = MaterialTheme.typography.bodySmall,
                            color = AiCyan
                        )
                        Text(
                            text = String.format(
                                Locale.US,
                                "Entropy %.2f • Haar Wavelet Trend %d%% • Fourier Cycle %dB (%s)",
                                sp.sampleEntropy,
                                sp.waveletTrendEnergyPct,
                                sp.dominantCyclePeriodBars,
                                sp.cyclePhaseLabel
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    if (sc != null) {
                        Text(
                            text = String.format(
                                Locale.US,
                                "GARCH(1,1) %.1f%% Ann Vol (%.2fx) • Jump %d%% • Hawkes %d/100",
                                sc.garchAnnualizedVolPct,
                                sc.volExpansionRatio,
                                sc.jumpIntensityPct,
                                sc.hawkesBurstScore
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (sc.hawkesBurstScore >= 75 || sc.jumpIntensityPct >= 55) RiskAmber else TextSecondary
                        )
                        Text(
                            text = String.format(
                                Locale.US,
                                "Wasserstein-1 %.2fσ • Granger Lead %d/100 • Coint Spread z=%+.2f",
                                sc.wassersteinShiftScore,
                                sc.grangerBenchmarkLeadScore,
                                sc.cointegrationSpreadZ
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Conformal 80%: $currency${fmtQ(sc.conformalLowPrice, exchange, symbol)}–$currency${fmtQ(sc.conformalHighPrice, exchange, symbol)}",
                                style = MonoNumericSmall,
                                color = BullEmerald,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = String.format(Locale.US, "95%% VaR -%.1f%% / CVaR -%.1f%%", sc.mcVar95Pct, sc.mcCvar95Pct),
                                style = MonoNumericSmall,
                                color = BearCoral,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun fmtQ(v: Double, exchange: String = "", symbol: String = ""): String =
    formatAssetNumber(abs(v), exchange = exchange, symbol = symbol)
