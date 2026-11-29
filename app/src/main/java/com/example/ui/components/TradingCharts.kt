package com.example.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ChartTimeframe
import com.example.data.model.OhlcvBar
import com.example.data.model.OscillatorType
import com.example.data.model.TechnicalAnalysisResult
import com.example.quant.TechnicalIndicatorEngine
import com.example.ui.theme.AiCyan
import com.example.ui.theme.AiCyanDim
import com.example.ui.theme.BearCoral
import com.example.ui.theme.BearCoralDim
import com.example.ui.theme.BullEmerald
import com.example.ui.theme.BullEmeraldDim
import com.example.ui.theme.MonoNumericSmall
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.RiskAmber
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalSurface
import com.example.ui.theme.TerminalSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VwapViolet
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val PLOT_AREA_FRACTION = 0.80f
private val IchimokuKijunPink = Color(0xFFF472B6)

@Composable
fun PriceCandlestickChart(
    bars: List<OhlcvBar>,
    technicals: TechnicalAnalysisResult,
    currencySymbol: String = "$",
    timeframe: ChartTimeframe? = null,
    predictedUp: Boolean? = null,
    showBollinger: Boolean = true,
    showVwap: Boolean = false,
    showSupertrend: Boolean = true,
    showFibonacci: Boolean = false,
    showTrendlines: Boolean = true,
    showAutoPatterns: Boolean = true,
    showIchimoku: Boolean = false,
    showVolumeProfile: Boolean = false,
    showSmartMoney: Boolean = false,
    showBuySellMarkers: Boolean = true,
    showTradeLevels: Boolean = true,
    isLiveStreaming: Boolean = false,
    lastUpdatedMs: Long = 0L,
    onToggleLiveStreaming: (() -> Unit)? = null,
    onManualRefresh: (() -> Unit)? = null,
    selectedIndex: Int? = null,
    onSelectedIndexChange: ((Int?) -> Unit)? = null,
    onViewportChanged: ((startIndex: Int, visibleCount: Int) -> Unit)? = null,
    chartHeight: Dp = 256.dp,
    onOpenFullChart: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (bars.isEmpty()) return

    val chartKey = remember(technicals.symbol, timeframe?.name) {
        "${technicals.symbol}_${timeframe?.name ?: "DEFAULT"}"
    }
    val minZoomBars = min(bars.size, 14)
    val maxZoomBars = bars.size.coerceAtLeast(1)

    var zoomBarsFloat by remember(chartKey) { mutableFloatStateOf(bars.size.toFloat()) }
    var scrollFromRightFloat by remember(chartKey) { mutableFloatStateOf(0f) }
    var crosshairScrubMode by remember(chartKey) { mutableStateOf(false) }

    val clampedZoomFloat = zoomBarsFloat.coerceIn(minZoomBars.toFloat(), maxZoomBars.toFloat())
    val visibleCount = clampedZoomFloat.roundToInt().coerceIn(minZoomBars, maxZoomBars)
    val maxPan = (bars.size - visibleCount).coerceAtLeast(0)
    val panFromRight = scrollFromRightFloat.roundToInt().coerceIn(0, maxPan)
    val endIndex = (bars.size - panFromRight).coerceIn(visibleCount, bars.size)
    val startIndex = (endIndex - visibleCount).coerceAtLeast(0)

    LaunchedEffect(startIndex, visibleCount) {
        onViewportChanged?.invoke(startIndex, visibleCount)
    }

    val visibleBars = bars.safeSlice(startIndex, endIndex)
    val ema21 = technicals.ema21Series.safeSlice(startIndex, endIndex)
    val ema50 = technicals.ema50Series.safeSlice(startIndex, endIndex)
    val bbUpper = technicals.bollingerUpperSeries.safeSlice(startIndex, endIndex)
    val bbLower = technicals.bollingerLowerSeries.safeSlice(startIndex, endIndex)
    val vwapSeries = technicals.vwapSeries.safeSlice(startIndex, endIndex)
    val stSeries = technicals.supertrendSeries.safeSlice(startIndex, endIndex)
    val stBullSeries = technicals.supertrendBullSeries.safeSlice(startIndex, endIndex)
    val ichiTenkan = if (technicals.ichimokuTenkanSeries.size == bars.size) {
        technicals.ichimokuTenkanSeries.safeSlice(startIndex, endIndex)
    } else emptyList()
    val ichiKijun = if (technicals.ichimokuKijunSeries.size == bars.size) {
        technicals.ichimokuKijunSeries.safeSlice(startIndex, endIndex)
    } else emptyList()
    val ichiSenA = if (technicals.ichimokuSenkouASeries.size == bars.size) {
        technicals.ichimokuSenkouASeries.safeSlice(startIndex, endIndex)
    } else emptyList()
    val ichiSenB = if (technicals.ichimokuSenkouBSeries.size == bars.size) {
        technicals.ichimokuSenkouBSeries.safeSlice(startIndex, endIndex)
    } else emptyList()

    val visibleVolumeProfile = remember(visibleBars, showVolumeProfile) {
        if (showVolumeProfile) TechnicalIndicatorEngine.computeVolumeProfile(visibleBars, 24) else null
    }
    val visibleSmcZones = remember(technicals.smartMoneyZones, startIndex, endIndex, showSmartMoney) {
        if (!showSmartMoney) emptyList()
        else technicals.smartMoneyZones.filter { it.endBarIndex >= startIndex && it.startBarIndex < endIndex }
    }

    val visibleMarkers = remember(technicals.tradeMarkers, startIndex, endIndex) {
        technicals.tradeMarkers.filter { it.barIndex in startIndex until endIndex }
    }
    val markerByGlobalIdx = remember(visibleMarkers) {
        visibleMarkers.associateBy { it.barIndex }
    }

    var internalSelectedIndex by remember(chartKey) { mutableStateOf<Int?>(null) }
    val resolvedGlobalIndex = (selectedIndex ?: internalSelectedIndex)?.takeIf { it in bars.indices }
    val updateSelection: (Int?) -> Unit = { idx ->
        if (onSelectedIndexChange != null) {
            onSelectedIndexChange(idx)
        } else {
            internalSelectedIndex = idx
        }
    }

    val activeGlobalIdx = resolvedGlobalIndex?.coerceIn(startIndex, endIndex - 1) ?: (endIndex - 1)
    val activeBar = bars[activeGlobalIdx]
    val activeMarker = markerByGlobalIdx[activeGlobalIdx]

    val medianSpacingSec = remember(visibleBars) {
        if (visibleBars.size < 2) 86_400L
        else {
            val deltas = (1 until visibleBars.size)
                .map { visibleBars[it].timestampSec - visibleBars[it - 1].timestampSec }
                .filter { it > 0L }
                .sorted()
            if (deltas.isEmpty()) 86_400L else deltas[deltas.size / 2]
        }
    }
    val isIntradayBars = timeframe?.isIntraday ?: (medianSpacingSec < 43_200L)
    val spansMultipleDays = remember(visibleBars) {
        visibleBars.size >= 2 && (visibleBars.last().timestampSec - visibleBars.first().timestampSec) > 86_400L
    }

    val headerDateFormatter = remember(isIntradayBars, timeframe) {
        val pattern = when {
            timeframe == ChartTimeframe.Y5 || timeframe == ChartTimeframe.MAX -> "MMM d, yyyy"
            isIntradayBars -> "MMM d HH:mm"
            else -> "MMM d, yyyy"
        }
        SimpleDateFormat(pattern, Locale.US)
    }
    val axisDateFormatter = remember(isIntradayBars, spansMultipleDays, timeframe) {
        val pattern = when {
            timeframe == ChartTimeframe.MAX -> "yyyy"
            timeframe == ChartTimeframe.Y5 -> "MMM ''yy"
            isIntradayBars && !spansMultipleDays -> "HH:mm"
            isIntradayBars -> "MM/dd HH:mm"
            timeframe == ChartTimeframe.Y1 -> "MMM ''yy"
            else -> "MMM d"
        }
        SimpleDateFormat(pattern, Locale.US)
    }
    val liveTimeFormatter = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    val livePulseTransition = rememberInfiniteTransition(label = "live_dot")
    val livePulseAlpha by livePulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850),
            repeatMode = RepeatMode.Reverse
        ),
        label = "live_alpha"
    )

    val density = LocalDensity.current
    val axisLabelPx = with(density) { 10.sp.toPx() }
    val priceTagPx = with(density) { 10.sp.toPx() }
    val markerTextPx = with(density) { 9.5.sp.toPx() }
    val markerBadgePx = with(density) { 8.5.sp.toPx() }
    val zoneLabelPx = with(density) { 8.5.sp.toPx() }
    val projReservePx = with(density) { if (predictedUp != null && panFromRight == 0) 14.dp.toPx() else 0f }

    val markerTextPaint = remember(markerTextPx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ObsidianBg.toArgb()
            textSize = markerTextPx
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    }
    val markerTagPaint = remember(markerBadgePx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ObsidianBg.toArgb()
            textSize = markerBadgePx
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
    }
    val axisTextPaint = remember(axisLabelPx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TextMuted.toArgb()
            textSize = axisLabelPx
            textAlign = Paint.Align.LEFT
            typeface = Typeface.MONOSPACE
        }
    }
    val xAxisTextPaint = remember(axisLabelPx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TextMuted.toArgb()
            textSize = axisLabelPx
            textAlign = Paint.Align.CENTER
            typeface = Typeface.MONOSPACE
        }
    }
    val livePricePaint = remember(priceTagPx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ObsidianBg.toArgb()
            textSize = priceTagPx
            textAlign = Paint.Align.LEFT
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
    }
    val zoneTextPaint = remember(zoneLabelPx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.White.copy(alpha = 0.85f).toArgb()
            textSize = zoneLabelPx
            textAlign = Paint.Align.LEFT
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
    }
    val levelPillTextPaint = remember(zoneLabelPx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.White.toArgb()
            textSize = zoneLabelPx
            textAlign = Paint.Align.LEFT
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(TerminalSurface)
            .padding(12.dp)
    ) {
        // Real-Time Status Bar + OHLC Telemetry + Expand Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (onToggleLiveStreaming != null) {
                        Surface(
                            color = if (isLiveStreaming) BullEmeraldDim else TerminalSurfaceElevated,
                            border = BorderStroke(
                                1.dp,
                                if (isLiveStreaming) BullEmerald.copy(alpha = 0.5f) else TerminalBorder
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onToggleLiveStreaming() }
                                .testTag("live_stream_toggle")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .alpha(if (isLiveStreaming) livePulseAlpha else 0.5f)
                                        .clip(CircleShape)
                                        .background(if (isLiveStreaming) BullEmerald else TextMuted)
                                )
                                Icon(
                                    imageVector = if (isLiveStreaming) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (isLiveStreaming) "Pause live chart" else "Resume live chart",
                                    tint = if (isLiveStreaming) BullEmerald else TextSecondary,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = if (isLiveStreaming) {
                                        val stamp = if (lastUpdatedMs > 0L) " ${liveTimeFormatter.format(Date(lastUpdatedMs))}" else ""
                                        "LIVE$stamp"
                                    } else {
                                        "PAUSED"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isLiveStreaming) BullEmerald else TextSecondary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    if (timeframe != null) {
                        Text(
                            text = "${timeframe.label} • ${visibleCount}/${bars.size} bars",
                            style = MaterialTheme.typography.labelSmall,
                            color = AiCyan
                        )
                    }
                }
                Text(
                    text = "${headerDateFormatter.format(Date(activeBar.timestampSec * 1000L))}  O:${formatCompact(activeBar.open)} H:${formatCompact(activeBar.high)} L:${formatCompact(activeBar.low)} C:${formatCompact(activeBar.close)}",
                    style = MonoNumericSmall,
                    color = if (activeBar.close >= activeBar.open) BullEmerald else BearCoral
                )
                if (activeMarker != null) {
                    val tagTitle = when {
                        activeMarker.isBuy && activeMarker.isStrong -> "STRONG BUY (${activeMarker.score}%)"
                        activeMarker.isBuy -> "BUY (${activeMarker.score}%)"
                        activeMarker.isStrong -> "STRONG SELL (${activeMarker.score}%)"
                        else -> "SELL (${activeMarker.score}%)"
                    }
                    val targetTxt = activeMarker.targetPrice?.let { " • TP $currencySymbol${fmt(it)}" }.orEmpty()
                    val slTxt = activeMarker.stopLossPrice?.let { " • SL $currencySymbol${fmt(it)}" }.orEmpty()
                    Text(
                        text = "$tagTitle: ${activeMarker.reason} @ $currencySymbol${fmt(activeMarker.price)}$slTxt$targetTxt",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (activeMarker.isBuy) BullEmerald else BearCoral
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onManualRefresh != null) {
                    IconButton(
                        onClick = onManualRefresh,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("manual_refresh_chart_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Refresh Live Chart",
                            tint = TextSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
                if (onOpenFullChart != null) {
                    IconButton(
                        onClick = onOpenFullChart,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("open_full_chart_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.OpenInFull,
                            contentDescription = "Open Full-Screen Chart",
                            tint = AiCyan,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // Interactive Pan / Zoom / Crosshair / Reset Controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ChartControlPill(
                label = if (crosshairScrubMode) "Crosshair: Scrub" else "Drag: Swipe",
                icon = Icons.Filled.MyLocation,
                active = crosshairScrubMode,
                onClick = { crosshairScrubMode = !crosshairScrubMode },
                modifier = Modifier.testTag("chart_crosshair_mode_toggle")
            )
            ChartControlPill(
                label = "Zoom +",
                icon = Icons.Filled.ZoomIn,
                active = false,
                onClick = {
                    zoomBarsFloat = (clampedZoomFloat * 0.68f).coerceAtLeast(minZoomBars.toFloat())
                },
                modifier = Modifier.testTag("chart_zoom_in_button")
            )
            ChartControlPill(
                label = "Zoom -",
                icon = Icons.Filled.ZoomOut,
                active = false,
                onClick = {
                    zoomBarsFloat = (clampedZoomFloat * 1.45f).coerceAtMost(maxZoomBars.toFloat())
                    val newVis = zoomBarsFloat.roundToInt().coerceIn(minZoomBars, maxZoomBars)
                    scrollFromRightFloat = scrollFromRightFloat.coerceIn(0f, (bars.size - newVis).coerceAtLeast(0).toFloat())
                },
                modifier = Modifier.testTag("chart_zoom_out_button")
            )
            if (visibleCount < bars.size || panFromRight > 0 || resolvedGlobalIndex != null) {
                ChartControlPill(
                    label = if (panFromRight > 0) "Live →" else "Fit All",
                    icon = Icons.Filled.CenterFocusStrong,
                    active = true,
                    onClick = {
                        if (panFromRight > 0) {
                            scrollFromRightFloat = 0f
                        } else {
                            zoomBarsFloat = bars.size.toFloat()
                            scrollFromRightFloat = 0f
                        }
                        updateSelection(null)
                    },
                    modifier = Modifier.testTag("chart_fit_live_button")
                )
            }
        }

        if (showTradeLevels || showTrendlines) {
            val stopLossPct = ((technicals.stopLossLevel - technicals.currentPrice) / technicals.currentPrice.coerceAtLeast(0.01)) * 100.0
            val activeSup = technicals.structureAnalysis?.trendlines?.firstOrNull { it.isSupport }?.projectedCurrentPrice
                ?: technicals.pivotLevels.s1
            val activeRes = technicals.structureAnalysis?.trendlines?.firstOrNull { !it.isSupport }?.projectedCurrentPrice
                ?: technicals.pivotLevels.r1
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (showTradeLevels) {
                    Surface(color = AiCyan.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = "BUY ${formatAxisPrice(technicals.entryZoneLow, currencySymbol)}–${formatAxisPrice(technicals.entryZoneHigh, currencySymbol)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = AiCyan,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Surface(color = BullEmeraldDim.copy(alpha = 0.9f), shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = "TP1 ${formatAxisPrice(technicals.takeProfit1, currencySymbol)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = BullEmerald,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Surface(color = BearCoralDim.copy(alpha = 0.9f), shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = "SL ${formatAxisPrice(technicals.stopLossLevel, currencySymbol)} (${String.format(Locale.US, "%.1f%%", stopLossPct)})",
                            style = MaterialTheme.typography.labelSmall,
                            color = BearCoral,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                if (showTrendlines) {
                    Surface(color = BullEmeraldDim.copy(alpha = 0.72f), shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = "SUP ${formatAxisPrice(activeSup, currencySymbol)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = BullEmerald,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Surface(color = BearCoralDim.copy(alpha = 0.72f), shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = "RES ${formatAxisPrice(activeRes, currencySymbol)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = BearCoral,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                if (visibleVolumeProfile != null) {
                    Surface(color = RiskAmber.copy(alpha = 0.18f), shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = "POC ${formatAxisPrice(visibleVolumeProfile.pocPrice, currencySymbol)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = RiskAmber,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        } else {
            Spacer(modifier = Modifier.height(4.dp))
        }

        val barMin = visibleBars.minOf { it.low }
        val barMax = visibleBars.maxOf { it.high }
        val barSpan = (barMax - barMin).coerceAtLeast(barMax * 0.002).coerceAtLeast(0.01)

        var rawMin = barMin
        var rawMax = barMax
        if (showBollinger) {
            bbLower.filterNotNull()
                .filter { it >= barMin - barSpan * 0.6 && it <= barMax + barSpan * 0.6 }
                .minOrNull()?.let { rawMin = min(rawMin, it) }
            bbUpper.filterNotNull()
                .filter { it >= barMin - barSpan * 0.6 && it <= barMax + barSpan * 0.6 }
                .maxOrNull()?.let { rawMax = max(rawMax, it) }
        }
        if (showSupertrend) {
            stSeries.filterNotNull()
                .filter { it >= barMin - barSpan * 0.6 && it <= barMax + barSpan * 0.6 }
                .minOrNull()?.let { rawMin = min(rawMin, it) }
            stSeries.filterNotNull()
                .filter { it >= barMin - barSpan * 0.6 && it <= barMax + barSpan * 0.6 }
                .maxOrNull()?.let { rawMax = max(rawMax, it) }
        }
        if (showIchimoku) {
            (ichiSenA + ichiSenB + ichiTenkan + ichiKijun).filterNotNull()
                .filter { it >= barMin - barSpan * 0.5 && it <= barMax + barSpan * 0.5 }
                .forEach {
                    rawMin = min(rawMin, it)
                    rawMax = max(rawMax, it)
                }
        }
        if (showTradeLevels) {
            if (technicals.stopLossLevel in (barMin - barSpan * 0.25)..barMax) {
                rawMin = min(rawMin, technicals.stopLossLevel)
            }
            if (technicals.takeProfit1 in barMin..(barMax + barSpan * 0.25)) {
                rawMax = max(rawMax, technicals.takeProfit1)
            }
        }
        val rawSpan = (rawMax - rawMin).coerceAtLeast(0.01)
        val padFrac = if (showBuySellMarkers && visibleMarkers.isNotEmpty()) 0.11 else 0.06
        val minPrice = rawMin - rawSpan * padFrac
        val maxPrice = rawMax + rawSpan * padFrac
        val range = (maxPrice - minPrice).coerceAtLeast(0.01)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(chartKey, bars.size, crosshairScrubMode, projReservePx) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var moved = false
                            var totalHorizontal = 0f
                            var totalVertical = 0f
                            val downPos = down.position

                            while (true) {
                                val event = awaitPointerEvent()
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount == 0) {
                                    if (!moved) {
                                        val curZoom = zoomBarsFloat.roundToInt().coerceIn(minZoomBars, bars.size)
                                        val curMaxPan = (bars.size - curZoom).coerceAtLeast(0)
                                        val curPan = scrollFromRightFloat.roundToInt().coerceIn(0, curMaxPan)
                                        val curEnd = (bars.size - curPan).coerceIn(curZoom, bars.size)
                                        val curStart = (curEnd - curZoom).coerceAtLeast(0)
                                        val curReserve = if (predictedUp != null && curPan == 0) projReservePx else 0f
                                        val candlePlotW = (size.width * PLOT_AREA_FRACTION - curReserve).coerceAtLeast(40f)
                                        val localIdx = ((downPos.x / candlePlotW) * curZoom).toInt().coerceIn(0, curZoom - 1)
                                        val targetGlobal = curStart + localIdx
                                        updateSelection(if (resolvedGlobalIndex == targetGlobal) null else targetGlobal)
                                    } else if (crosshairScrubMode && pressedCount == 0) {
                                        // Keep last inspected candle visible after scrub release
                                    }
                                    break
                                }

                                if (pressedCount >= 2) {
                                    val zoom = event.calculateZoom()
                                    val pan = event.calculatePan()
                                    if (abs(zoom - 1f) > 0.005f) {
                                        moved = true
                                        val prevZoom = zoomBarsFloat.coerceIn(minZoomBars.toFloat(), bars.size.toFloat())
                                        val nextZoom = (prevZoom / zoom).coerceIn(minZoomBars.toFloat(), bars.size.toFloat())
                                        zoomBarsFloat = nextZoom
                                        val nextMaxPan = (bars.size - nextZoom).coerceAtLeast(0f)
                                        val candlePlotW = (size.width * PLOT_AREA_FRACTION).coerceAtLeast(40f)
                                        val panBars = (pan.x / candlePlotW) * nextZoom
                                        scrollFromRightFloat = (scrollFromRightFloat + panBars).coerceIn(0f, nextMaxPan)
                                    }
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                } else {
                                    val change = event.changes.first()
                                    val dx = change.position.x - change.previousPosition.x
                                    val dy = change.position.y - change.previousPosition.y
                                    totalHorizontal += abs(dx)
                                    totalVertical += abs(dy)

                                    if (totalHorizontal > 8f || totalVertical > 8f) {
                                        moved = true
                                    }

                                    if (crosshairScrubMode) {
                                        val curZoom = zoomBarsFloat.roundToInt().coerceIn(minZoomBars, bars.size)
                                        val curMaxPan = (bars.size - curZoom).coerceAtLeast(0)
                                        val curPan = scrollFromRightFloat.roundToInt().coerceIn(0, curMaxPan)
                                        val curEnd = (bars.size - curPan).coerceIn(curZoom, bars.size)
                                        val curStart = (curEnd - curZoom).coerceAtLeast(0)
                                        val curReserve = if (predictedUp != null && curPan == 0) projReservePx else 0f
                                        val candlePlotW = (size.width * PLOT_AREA_FRACTION - curReserve).coerceAtLeast(40f)
                                        val localIdx = ((change.position.x / candlePlotW) * curZoom).toInt().coerceIn(0, curZoom - 1)
                                        updateSelection(curStart + localIdx)
                                        if (abs(dx) >= abs(dy)) change.consume()
                                    } else if (totalHorizontal > totalVertical * 0.9f && abs(dx) > 0.5f) {
                                        val curZoom = zoomBarsFloat.coerceIn(minZoomBars.toFloat(), bars.size.toFloat())
                                        val curMaxPan = (bars.size - curZoom).coerceAtLeast(0f)
                                        if (curMaxPan > 0f) {
                                            val candlePlotW = (size.width * PLOT_AREA_FRACTION).coerceAtLeast(40f)
                                            val panBars = (dx / candlePlotW) * curZoom
                                            scrollFromRightFloat = (scrollFromRightFloat + panBars).coerceIn(0f, curMaxPan)
                                        }
                                        change.consume()
                                    }
                                }
                            }
                        }
                    }
            ) {
                val w = size.width
                val h = size.height
                val plotW = w * PLOT_AREA_FRACTION
                val candlePlotW = (plotW - projReservePx).coerceAtLeast(40f)
                val topPad = 14f
                val bottomPad = with(density) { 18.dp.toPx() }
                val chartBottom = (h - bottomPad).coerceAtLeast(topPad + 20f)
                val chartH = (chartBottom - topPad).coerceAtLeast(10f)

                fun yFor(price: Double): Float {
                    return topPad + chartH * (1f - ((price - minPrice) / range).toFloat())
                }

                val lastBarForAxis = visibleBars.last()
                val lastAxisY = yFor(lastBarForAxis.close).coerceIn(topPad, chartBottom)
                val axisPillH = priceTagPx + 10f
                val lastAxisPillTop = (lastAxisY - axisPillH / 2f).coerceIn(topPad, chartBottom - axisPillH)
                val occupiedAxisPills = mutableListOf(
                    (lastAxisPillTop - 2f)..(lastAxisPillTop + axisPillH + 2f)
                )
                val inlinePillH = zoneLabelPx + 8f
                val occupiedInlineLeftYs = mutableListOf<ClosedFloatingPointRange<Float>>()

                fun drawLevelInlinePill(
                    text: String,
                    anchorY: Float,
                    accentColor: Color,
                    preferredX: Float = 6f,
                    avoidLeftOverlap: Boolean = true,
                    placeAbove: Boolean = true
                ) {
                    levelPillTextPaint.color = accentColor.toArgb()
                    val textW = levelPillTextPaint.measureText(text)
                    val boxW = textW + 10f
                    val boxX = preferredX.coerceIn(4f, (plotW - boxW - 4f).coerceAtLeast(4f))
                    var boxTop = if (placeAbove) {
                        anchorY - inlinePillH - 2f
                    } else {
                        anchorY + 2f
                    }.coerceIn(topPad + 1f, (chartBottom - inlinePillH - 1f).coerceAtLeast(topPad + 1f))

                    if (avoidLeftOverlap && boxX < plotW * 0.45f) {
                        val stepShift = inlinePillH + 2f
                        var attempts = 0
                        while (attempts < 4 && occupiedInlineLeftYs.any { boxTop <= it.endInclusive && (boxTop + inlinePillH) >= it.start }) {
                            val altUp = (boxTop - stepShift).coerceAtLeast(topPad + 1f)
                            val altDown = (boxTop + stepShift).coerceAtMost((chartBottom - inlinePillH - 1f).coerceAtLeast(topPad + 1f))
                            boxTop = if (placeAbove && altUp != boxTop) altUp else altDown
                            attempts++
                        }
                        occupiedInlineLeftYs.add(boxTop..(boxTop + inlinePillH))
                    }

                    drawRoundRect(
                        color = ObsidianBg.copy(alpha = 0.88f),
                        topLeft = Offset(boxX, boxTop),
                        size = Size(boxW, inlinePillH),
                        cornerRadius = CornerRadius(5f, 5f)
                    )
                    drawRoundRect(
                        color = accentColor.copy(alpha = 0.72f),
                        topLeft = Offset(boxX, boxTop),
                        size = Size(boxW, inlinePillH),
                        cornerRadius = CornerRadius(5f, 5f),
                        style = Stroke(width = 1.2f)
                    )
                    drawContext.canvas.nativeCanvas.drawText(
                        text,
                        boxX + 5f,
                        boxTop + inlinePillH / 2f + zoneLabelPx * 0.34f,
                        levelPillTextPaint
                    )
                }

                fun drawLevelAxisPill(price: Double, accentColor: Color) {
                    if (price !in minPrice..maxPrice) return
                    val y = yFor(price).coerceIn(topPad, chartBottom)
                    val pTop = (y - inlinePillH / 2f).coerceIn(topPad, (chartBottom - inlinePillH).coerceAtLeast(topPad))
                    val rangePill = (pTop - 1.5f)..(pTop + inlinePillH + 1.5f)
                    if (occupiedAxisPills.any { rangePill.start <= it.endInclusive && rangePill.endInclusive >= it.start }) {
                        return
                    }
                    occupiedAxisPills.add(rangePill)
                    val pillWidth = (w - plotW - 6f).coerceAtLeast(24f)
                    drawRoundRect(
                        color = accentColor.copy(alpha = 0.22f),
                        topLeft = Offset(plotW + 4f, pTop),
                        size = Size(pillWidth, inlinePillH),
                        cornerRadius = CornerRadius(5f, 5f)
                    )
                    drawRoundRect(
                        color = accentColor.copy(alpha = 0.85f),
                        topLeft = Offset(plotW + 4f, pTop),
                        size = Size(pillWidth, inlinePillH),
                        cornerRadius = CornerRadius(5f, 5f),
                        style = Stroke(width = 1.1f)
                    )
                    levelPillTextPaint.color = accentColor.toArgb()
                    drawContext.canvas.nativeCanvas.drawText(
                        formatAxisPrice(price, currencySymbol),
                        plotW + 7f,
                        pTop + inlinePillH / 2f + zoneLabelPx * 0.34f,
                        levelPillTextPaint
                    )
                }

                // Horizontal gridlines + Right Y-Axis price scale
                val gridEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f), 0f)
                val gridSteps = 3
                for (step in 0..gridSteps) {
                    val frac = step.toFloat() / gridSteps
                    val y = topPad + chartH * frac
                    val gridPrice = maxPrice - range * frac
                    drawLine(
                        color = TerminalBorder.copy(alpha = 0.55f),
                        start = Offset(0f, y),
                        end = Offset(plotW, y),
                        strokeWidth = 1f,
                        pathEffect = gridEffect
                    )
                    val labelY = (y + axisLabelPx * 0.35f).coerceIn(topPad + axisLabelPx, chartBottom)
                    drawContext.canvas.nativeCanvas.drawText(
                        formatAxisPrice(gridPrice, currencySymbol),
                        plotW + 8f,
                        labelY,
                        axisTextPaint
                    )
                }

                // Axis dividers
                drawLine(
                    color = TerminalBorder.copy(alpha = 0.7f),
                    start = Offset(plotW, topPad),
                    end = Offset(plotW, chartBottom),
                    strokeWidth = 1f
                )
                drawLine(
                    color = TerminalBorder.copy(alpha = 0.7f),
                    start = Offset(0f, chartBottom),
                    end = Offset(plotW, chartBottom),
                    strokeWidth = 1f
                )

                val stepX = candlePlotW / visibleBars.size.coerceAtLeast(1)

                // X-Axis time/date labels
                val tickIndices = if (visibleBars.size <= 4) {
                    visibleBars.indices.toList()
                } else {
                    listOf(
                        0,
                        visibleBars.lastIndex / 3,
                        (visibleBars.lastIndex * 2) / 3,
                        visibleBars.lastIndex
                    ).distinct()
                }
                tickIndices.forEach { tIdx ->
                    val label = axisDateFormatter.format(Date(visibleBars[tIdx].timestampSec * 1000L))
                    val rawX = stepX * tIdx + stepX * 0.5f
                    val halfText = xAxisTextPaint.measureText(label) / 2f
                    val clampedX = rawX.coerceIn(halfText + 2f, (plotW - halfText - 2f).coerceAtLeast(halfText + 2f))
                    drawContext.canvas.nativeCanvas.drawText(
                        label,
                        clampedX,
                        h - 4f,
                        xAxisTextPaint
                    )
                }

                // PRO Indicator 1: Visible-Range Volume Profile (VPVR) + POC + Value Area
                if (visibleVolumeProfile != null) {
                    val vp = visibleVolumeProfile
                    val vaTopY = yFor(vp.vahPrice).coerceIn(topPad, chartBottom)
                    val vaBotY = yFor(vp.valPrice).coerceIn(topPad, chartBottom)
                    drawRect(
                        color = AiCyan.copy(alpha = 0.05f),
                        topLeft = Offset(0f, min(vaTopY, vaBotY)),
                        size = Size(plotW, abs(vaBotY - vaTopY).coerceAtLeast(2f))
                    )
                    val maxBarW = plotW * 0.20f
                    vp.bins.forEach { bin ->
                        val topY = yFor(bin.highPrice).coerceIn(topPad, chartBottom)
                        val botY = yFor(bin.lowPrice).coerceIn(topPad, chartBottom)
                        val rowH = abs(botY - topY).coerceAtLeast(2f)
                        val rowTop = min(topY, botY)
                        val totalW = ((bin.totalVolume / vp.maxBucketVolume) * maxBarW).toFloat()
                        val bullW = ((bin.bullVolume / vp.maxBucketVolume) * maxBarW).toFloat()
                        val bearW = (totalW - bullW).coerceAtLeast(0f)
                        val isPoc = vp.pocPrice in bin.lowPrice..bin.highPrice
                        if (bullW > 0f) {
                            drawRect(
                                color = if (isPoc) RiskAmber.copy(alpha = 0.55f) else BullEmerald.copy(alpha = 0.22f),
                                topLeft = Offset(plotW - totalW, rowTop),
                                size = Size(bullW, (rowH - 1f).coerceAtLeast(1f))
                            )
                        }
                        if (bearW > 0f) {
                            drawRect(
                                color = if (isPoc) RiskAmber.copy(alpha = 0.42f) else BearCoral.copy(alpha = 0.22f),
                                topLeft = Offset(plotW - bearW, rowTop),
                                size = Size(bearW, (rowH - 1f).coerceAtLeast(1f))
                            )
                        }
                    }
                    if (vp.pocPrice in minPrice..maxPrice) {
                        val pocY = yFor(vp.pocPrice)
                        drawLine(
                            color = RiskAmber.copy(alpha = 0.85f),
                            start = Offset(0f, pocY),
                            end = Offset(plotW, pocY),
                            strokeWidth = 1.6f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 4f), 0f)
                        )
                        drawContext.canvas.nativeCanvas.drawText(
                            "POC",
                            4f,
                            (pocY - 3f).coerceAtLeast(topPad + zoneLabelPx),
                            zoneTextPaint
                        )
                    }
                }

                // PRO Indicator 2: Smart Money Concepts (FVG & Order Blocks)
                if (visibleSmcZones.isNotEmpty()) {
                    visibleSmcZones.forEach { zone ->
                        if (zone.highPrice < minPrice || zone.lowPrice > maxPrice) return@forEach
                        val localStart = (zone.startBarIndex - startIndex).coerceIn(0, visibleBars.lastIndex)
                        val zoneX = stepX * localStart
                        val topY = yFor(zone.highPrice).coerceIn(topPad, chartBottom)
                        val botY = yFor(zone.lowPrice).coerceIn(topPad, chartBottom)
                        val boxTop = min(topY, botY)
                        val boxH = abs(botY - topY).coerceAtLeast(4f)
                        val zoneColor = if (zone.isBullish) BullEmerald else BearCoral
                        drawRect(
                            color = zoneColor.copy(alpha = 0.13f),
                            topLeft = Offset(zoneX, boxTop),
                            size = Size((plotW - zoneX).coerceAtLeast(6f), boxH)
                        )
                        drawRect(
                            color = zoneColor.copy(alpha = 0.48f),
                            topLeft = Offset(zoneX, boxTop),
                            size = Size((plotW - zoneX).coerceAtLeast(6f), boxH),
                            style = Stroke(width = 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f))
                        )
                        drawContext.canvas.nativeCanvas.drawText(
                            zone.type.tag,
                            zoneX + 4f,
                            (boxTop + zoneLabelPx + 2f).coerceAtMost(chartBottom - 2f),
                            zoneTextPaint
                        )
                    }
                }

                // PRO Indicator 3: Ichimoku Cloud (Kumo fill + Tenkan + Kijun)
                if (showIchimoku && ichiSenA.size == visibleBars.size && ichiSenB.size == visibleBars.size) {
                    for (i in 1 until visibleBars.size) {
                        val a1 = ichiSenA[i - 1] ?: continue
                        val a2 = ichiSenA[i] ?: continue
                        val b1 = ichiSenB[i - 1] ?: continue
                        val b2 = ichiSenB[i] ?: continue
                        val x1 = stepX * (i - 1) + stepX * 0.5f
                        val x2 = stepX * i + stepX * 0.5f
                        val cloudPath = Path().apply {
                            moveTo(x1, yFor(a1).coerceIn(topPad, chartBottom))
                            lineTo(x2, yFor(a2).coerceIn(topPad, chartBottom))
                            lineTo(x2, yFor(b2).coerceIn(topPad, chartBottom))
                            lineTo(x1, yFor(b1).coerceIn(topPad, chartBottom))
                            close()
                        }
                        val bullCloud = (a1 + a2) >= (b1 + b2)
                        drawPath(
                            path = cloudPath,
                            color = if (bullCloud) BullEmerald.copy(alpha = 0.16f) else BearCoral.copy(alpha = 0.16f)
                        )
                    }

                    val senAPath = Path()
                    val senBPath = Path()
                    val tenkanPath = Path()
                    val kijunPath = Path()
                    var aStart = false
                    var bStart = false
                    var tStart = false
                    var kStart = false
                    for (i in visibleBars.indices) {
                        val x = stepX * i + stepX * 0.5f
                        ichiSenA[i]?.let {
                            val y = yFor(it).coerceIn(topPad, chartBottom)
                            if (!aStart) { senAPath.moveTo(x, y); aStart = true } else senAPath.lineTo(x, y)
                        }
                        ichiSenB[i]?.let {
                            val y = yFor(it).coerceIn(topPad, chartBottom)
                            if (!bStart) { senBPath.moveTo(x, y); bStart = true } else senBPath.lineTo(x, y)
                        }
                        ichiTenkan.getOrNull(i)?.let {
                            val y = yFor(it).coerceIn(topPad, chartBottom)
                            if (!tStart) { tenkanPath.moveTo(x, y); tStart = true } else tenkanPath.lineTo(x, y)
                        }
                        ichiKijun.getOrNull(i)?.let {
                            val y = yFor(it).coerceIn(topPad, chartBottom)
                            if (!kStart) { kijunPath.moveTo(x, y); kStart = true } else kijunPath.lineTo(x, y)
                        }
                    }
                    drawPath(senAPath, color = BullEmerald.copy(alpha = 0.5f), style = Stroke(1.3f))
                    drawPath(senBPath, color = BearCoral.copy(alpha = 0.5f), style = Stroke(1.3f))
                    drawPath(tenkanPath, color = AiCyan.copy(alpha = 0.85f), style = Stroke(1.6f))
                    drawPath(kijunPath, color = IchimokuKijunPink.copy(alpha = 0.85f), style = Stroke(1.6f))
                }

                // Auto-Anchored Fibonacci Retracement, Golden Pocket & Extension
                if (showFibonacci) {
                    val autoFib = technicals.structureAnalysis?.autoFibonacci
                    val fibDash = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)
                    if (autoFib != null) {
                        val pocketTopY = yFor(max(autoFib.level500, autoFib.level618).coerceIn(minPrice, maxPrice))
                        val pocketBotY = yFor(min(autoFib.level500, autoFib.level618).coerceIn(minPrice, maxPrice))
                        drawRect(
                            color = RiskAmber.copy(alpha = 0.08f),
                            topLeft = Offset(0f, min(pocketTopY, pocketBotY)),
                            size = Size(plotW, abs(pocketBotY - pocketTopY).coerceAtLeast(3f))
                        )
                        val fibPairs = listOf(
                            "23.6%" to autoFib.level236,
                            "38.2%" to autoFib.level382,
                            "50.0%" to autoFib.level500,
                            "61.8%" to autoFib.level618,
                            "78.6%" to autoFib.level786,
                            "127.2%" to autoFib.ext1272
                        )
                        fibPairs.forEach { (ratioLabel, lvl) ->
                            if (lvl in minPrice..maxPrice) {
                                val fy = yFor(lvl)
                                val isGolden = ratioLabel == "50.0%" || ratioLabel == "61.8%"
                                val lineColor = when {
                                    ratioLabel == "127.2%" -> BullEmerald.copy(alpha = 0.55f)
                                    isGolden -> RiskAmber.copy(alpha = 0.72f)
                                    else -> RiskAmber.copy(alpha = 0.40f)
                                }
                                drawLine(
                                    color = lineColor,
                                    start = Offset(0f, fy),
                                    end = Offset(plotW, fy),
                                    strokeWidth = if (isGolden) 1.7f else 1.2f,
                                    pathEffect = fibDash
                                )
                                drawContext.canvas.nativeCanvas.drawText(
                                    "$ratioLabel ${formatAxisPrice(lvl, currencySymbol)}",
                                    4f,
                                    (fy - 3f).coerceAtLeast(topPad + zoneLabelPx),
                                    zoneTextPaint
                                )
                            }
                        }
                        // Draw auto-anchored swing impulse vector if endpoints are visible
                        val loLocal = autoFib.anchorLowBar - startIndex
                        val hiLocal = autoFib.anchorHighBar - startIndex
                        if (loLocal in visibleBars.indices || hiLocal in visibleBars.indices) {
                            val x1 = stepX * loLocal + stepX * 0.5f
                            val y1 = yFor(autoFib.swingLow).coerceIn(topPad, chartBottom)
                            val x2 = stepX * hiLocal + stepX * 0.5f
                            val y2 = yFor(autoFib.swingHigh).coerceIn(topPad, chartBottom)
                            drawLine(
                                color = RiskAmber.copy(alpha = 0.50f),
                                start = Offset(x1.coerceIn(0f, plotW), y1),
                                end = Offset(x2.coerceIn(0f, plotW), y2),
                                strokeWidth = 1.5f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 5f), 0f)
                            )
                        }
                    } else {
                        val fibs = listOf(
                            "38.2%" to technicals.fibLevels.level382,
                            "50.0%" to technicals.fibLevels.level500,
                            "61.8%" to technicals.fibLevels.level618
                        )
                        fibs.forEach { (ratioLabel, lvl) ->
                            if (lvl in minPrice..maxPrice) {
                                val fy = yFor(lvl)
                                drawLine(
                                    color = RiskAmber.copy(alpha = 0.52f),
                                    start = Offset(0f, fy),
                                    end = Offset(plotW, fy),
                                    strokeWidth = 1.4f,
                                    pathEffect = fibDash
                                )
                                drawContext.canvas.nativeCanvas.drawText(
                                    ratioLabel,
                                    4f,
                                    (fy - 3f).coerceAtLeast(topPad + zoneLabelPx),
                                    zoneTextPaint
                                )
                            }
                        }
                    }
                }

                // Auto-Drawn Support & Resistance Trendlines + Key Pivot S1/R1 Price Lines
                val structure = technicals.structureAnalysis
                if (showTrendlines) {
                    val srDash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    val s1Price = technicals.pivotLevels.s1
                    if (s1Price in minPrice..maxPrice) {
                        val s1Y = yFor(s1Price)
                        drawLine(
                            color = BullEmerald.copy(alpha = 0.60f),
                            start = Offset(0f, s1Y),
                            end = Offset(plotW, s1Y),
                            strokeWidth = 1.5f,
                            pathEffect = srDash
                        )
                        drawLevelInlinePill(
                            text = "SUP ${formatAxisPrice(s1Price, currencySymbol)}",
                            anchorY = s1Y,
                            accentColor = BullEmerald,
                            preferredX = 6f,
                            placeAbove = false
                        )
                        drawLevelAxisPill(s1Price, BullEmerald)
                    }
                    val r1Price = technicals.pivotLevels.r1
                    if (r1Price in minPrice..maxPrice) {
                        val r1Y = yFor(r1Price)
                        drawLine(
                            color = BearCoral.copy(alpha = 0.60f),
                            start = Offset(0f, r1Y),
                            end = Offset(plotW, r1Y),
                            strokeWidth = 1.5f,
                            pathEffect = srDash
                        )
                        drawLevelInlinePill(
                            text = "RES ${formatAxisPrice(r1Price, currencySymbol)}",
                            anchorY = r1Y,
                            accentColor = BearCoral,
                            preferredX = 6f,
                            placeAbove = true
                        )
                        drawLevelAxisPill(r1Price, BearCoral)
                    }

                    if (structure != null && structure.trendlines.isNotEmpty()) {
                        structure.trendlines.forEach { line ->
                            val drawStartIdx = max(line.start.barIndex, startIndex)
                            val drawEndIdx = min(line.end.barIndex, endIndex - 1)
                            if (drawEndIdx <= drawStartIdx) return@forEach

                            val startPrice = line.start.price + line.slopePerBar * (drawStartIdx - line.start.barIndex)
                            val endPrice = line.start.price + line.slopePerBar * (drawEndIdx - line.start.barIndex)
                            val x1 = stepX * (drawStartIdx - startIndex) + stepX * 0.5f
                            val x2 = stepX * (drawEndIdx - startIndex) + stepX * 0.5f
                            val y1 = yFor(startPrice).coerceIn(topPad, chartBottom)
                            val y2 = yFor(endPrice).coerceIn(topPad, chartBottom)

                            val lineColor = if (line.isSupport) {
                                if (line.breakoutTriggered) BearCoral else BullEmerald
                            } else {
                                if (line.breakoutTriggered) BullEmerald else BearCoral
                            }
                            drawLine(
                                color = lineColor.copy(alpha = 0.85f),
                                start = Offset(x1, y1),
                                end = Offset(x2, y2),
                                strokeWidth = if (line.breakoutTriggered) 2.8f else 2.1f,
                                cap = StrokeCap.Round
                            )
                            if (line.start.barIndex in startIndex until endIndex) {
                                drawCircle(
                                    color = lineColor,
                                    radius = 4f,
                                    center = Offset(x1, y1)
                                )
                            }
                            drawCircle(
                                color = lineColor,
                                radius = if (line.breakoutTriggered) 5.5f else 3.8f,
                                center = Offset(x2, y2)
                            )
                            val priceTag = formatAxisPrice(endPrice, currencySymbol)
                            val tag = if (line.isSupport) {
                                "SUP $priceTag • ${line.status}"
                            } else {
                                "RES $priceTag • ${line.status}"
                            }
                            levelPillTextPaint.color = lineColor.toArgb()
                            val tagW = levelPillTextPaint.measureText(tag)
                            val labelX = (x2 - tagW - 14f).coerceIn(4f, (plotW - tagW - 14f).coerceAtLeast(4f))
                            drawLevelInlinePill(
                                text = tag,
                                anchorY = y2,
                                accentColor = lineColor,
                                preferredX = labelX,
                                avoidLeftOverlap = false,
                                placeAbove = !line.isSupport
                            )
                            drawLevelAxisPill(endPrice, lineColor)
                        }
                    }
                }

                // Recognized Chart Pattern Geometry Overlay
                if (showAutoPatterns && structure != null && structure.patterns.isNotEmpty()) {
                    val topPattern = structure.patterns.first()
                    topPattern.lines.forEach { seg ->
                        val clampedStart = seg.startBar.coerceIn(startIndex, endIndex - 1)
                        val clampedEnd = seg.endBar.coerceIn(startIndex, endIndex - 1)
                        if (clampedEnd <= clampedStart && seg.startBar != seg.endBar) return@forEach
                        val dxSeg = (seg.endBar - seg.startBar).coerceAtLeast(1)
                        val pStart = seg.startPrice + (seg.endPrice - seg.startPrice) * ((clampedStart - seg.startBar).toDouble() / dxSeg)
                        val pEnd = seg.startPrice + (seg.endPrice - seg.startPrice) * ((clampedEnd - seg.startBar).toDouble() / dxSeg)
                        val sx1 = stepX * (clampedStart - startIndex) + stepX * 0.5f
                        val sx2 = stepX * (clampedEnd - startIndex) + stepX * 0.5f
                        val sy1 = yFor(pStart).coerceIn(topPad, chartBottom)
                        val sy2 = yFor(pEnd).coerceIn(topPad, chartBottom)
                        val patColor = when (topPattern.isBullish) {
                            true -> BullEmerald.copy(alpha = 0.72f)
                            false -> BearCoral.copy(alpha = 0.72f)
                            null -> AiCyan.copy(alpha = 0.72f)
                        }
                        drawLine(
                            color = patColor,
                            start = Offset(sx1, sy1),
                            end = Offset(sx2, sy2),
                            strokeWidth = 2.0f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 5f), 0f)
                        )
                    }
                    val patBadge = "${topPattern.name} • ${topPattern.historicalWinRatePct}% Odds (${topPattern.confidencePct}% Conf)"
                    drawContext.canvas.nativeCanvas.drawText(
                        patBadge,
                        4f,
                        topPad + zoneLabelPx + 2f,
                        zoneTextPaint
                    )
                }

                // Entry Zone, Take-Profit Target & Stop-Loss
                if (showTradeLevels) {
                    val entryHigh = technicals.entryZoneHigh
                    val entryLow = technicals.entryZoneLow
                    if (entryHigh >= minPrice && entryLow <= maxPrice) {
                        val bandTop = yFor(entryHigh.coerceIn(minPrice, maxPrice))
                        val bandBot = yFor(entryLow.coerceIn(minPrice, maxPrice))
                        val top = min(bandTop, bandBot)
                        val bandH = max(3f, abs(bandBot - bandTop))
                        drawRect(
                            color = AiCyan.copy(alpha = 0.11f),
                            topLeft = Offset(0f, top),
                            size = Size(plotW, bandH)
                        )
                        drawLine(
                            color = AiCyan.copy(alpha = 0.65f),
                            start = Offset(0f, top),
                            end = Offset(plotW, top),
                            strokeWidth = 1.4f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                        )
                        drawLevelInlinePill(
                            text = "ENTRY ${formatAxisPrice(entryLow, currencySymbol)}–${formatAxisPrice(entryHigh, currencySymbol)}",
                            anchorY = top,
                            accentColor = AiCyan,
                            preferredX = 6f,
                            placeAbove = true
                        )
                    }

                    val levelDash = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                    if (technicals.stopLossLevel in minPrice..maxPrice) {
                        val slY = yFor(technicals.stopLossLevel)
                        drawRect(
                            color = BearCoral.copy(alpha = 0.09f),
                            topLeft = Offset(0f, slY),
                            size = Size(plotW, (chartBottom - slY).coerceAtLeast(0f))
                        )
                        drawLine(
                            color = BearCoral.copy(alpha = 0.90f),
                            start = Offset(0f, slY),
                            end = Offset(plotW, slY),
                            strokeWidth = 2.2f,
                            pathEffect = levelDash
                        )
                        drawLevelInlinePill(
                            text = "SL ${formatAxisPrice(technicals.stopLossLevel, currencySymbol)}",
                            anchorY = slY,
                            accentColor = BearCoral,
                            preferredX = 6f,
                            placeAbove = false
                        )
                        drawLevelAxisPill(technicals.stopLossLevel, BearCoral)
                    }

                    if (technicals.takeProfit1 in minPrice..maxPrice) {
                        val tpY = yFor(technicals.takeProfit1)
                        drawLine(
                            color = BullEmerald.copy(alpha = 0.88f),
                            start = Offset(0f, tpY),
                            end = Offset(plotW, tpY),
                            strokeWidth = 2.2f,
                            pathEffect = levelDash
                        )
                        drawLevelInlinePill(
                            text = "TP1 ${formatAxisPrice(technicals.takeProfit1, currencySymbol)}",
                            anchorY = tpY,
                            accentColor = BullEmerald,
                            preferredX = 6f,
                            placeAbove = true
                        )
                        drawLevelAxisPill(technicals.takeProfit1, BullEmerald)
                    }
                }

                val candleW = (stepX * 0.64f).coerceIn(1.3f, 18f)
                val wickW = (stepX * 0.18f).coerceIn(1f, 2.4f)

                // Bollinger envelope
                if (showBollinger) {
                    val upperPath = Path()
                    val lowerPath = Path()
                    var uStarted = false
                    var lStarted = false
                    for (i in visibleBars.indices) {
                        val x = stepX * i + stepX * 0.5f
                        bbUpper.getOrNull(i)?.let {
                            val y = yFor(it).coerceIn(topPad, chartBottom)
                            if (!uStarted) { upperPath.moveTo(x, y); uStarted = true } else upperPath.lineTo(x, y)
                        }
                        bbLower.getOrNull(i)?.let {
                            val y = yFor(it).coerceIn(topPad, chartBottom)
                            if (!lStarted) { lowerPath.moveTo(x, y); lStarted = true } else lowerPath.lineTo(x, y)
                        }
                    }
                    drawPath(upperPath, color = AiCyan.copy(alpha = 0.35f), style = Stroke(1.4f))
                    drawPath(lowerPath, color = AiCyan.copy(alpha = 0.35f), style = Stroke(1.4f))
                }

                // Supertrend trailing line segments
                if (showSupertrend) {
                    for (i in 1 until visibleBars.size) {
                        val prevVal = stSeries.getOrNull(i - 1) ?: continue
                        val curVal = stSeries.getOrNull(i) ?: continue
                        val curBull = stBullSeries.getOrNull(i) ?: true
                        val prevBull = stBullSeries.getOrNull(i - 1) ?: curBull
                        if (curBull == prevBull && prevVal in minPrice..maxPrice && curVal in minPrice..maxPrice) {
                            val x1 = stepX * (i - 1) + stepX * 0.5f
                            val x2 = stepX * i + stepX * 0.5f
                            drawLine(
                                color = if (curBull) BullEmerald.copy(alpha = 0.78f) else BearCoral.copy(alpha = 0.78f),
                                start = Offset(x1, yFor(prevVal)),
                                end = Offset(x2, yFor(curVal)),
                                strokeWidth = 2.2f,
                                cap = StrokeCap.Round
                            )
                        }
                    }
                }

                // Candlesticks
                for (i in visibleBars.indices) {
                    val bar = visibleBars[i]
                    val cx = stepX * i + stepX * 0.5f
                    val isBull = bar.close >= bar.open
                    val color = if (isBull) BullEmerald else BearCoral

                    val yHigh = yFor(bar.high)
                    val yLow = yFor(bar.low)
                    val yOpen = yFor(bar.open)
                    val yClose = yFor(bar.close)

                    drawLine(
                        color = color,
                        start = Offset(cx, yHigh),
                        end = Offset(cx, yLow),
                        strokeWidth = wickW
                    )

                    val bodyTop = min(yOpen, yClose)
                    val bodyHeight = max(1.8f, abs(yClose - yOpen))
                    drawRect(
                        color = color,
                        topLeft = Offset(cx - candleW / 2f, bodyTop),
                        size = Size(candleW, bodyHeight)
                    )
                }

                // VWAP Overlay
                if (showVwap) {
                    val vwapPath = Path()
                    var vStarted = false
                    for (i in visibleBars.indices) {
                        val x = stepX * i + stepX * 0.5f
                        vwapSeries.getOrNull(i)?.let {
                            val y = yFor(it).coerceIn(topPad, chartBottom)
                            if (!vStarted) { vwapPath.moveTo(x, y); vStarted = true } else vwapPath.lineTo(x, y)
                        }
                    }
                    drawPath(vwapPath, color = VwapViolet, style = Stroke(2.2f, cap = StrokeCap.Round))
                }

                // EMA 21 & EMA 50 overlays
                val ema21Path = Path()
                var e21Started = false
                val ema50Path = Path()
                var e50Started = false
                for (i in visibleBars.indices) {
                    val x = stepX * i + stepX * 0.5f
                    ema21.getOrNull(i)?.let {
                        val y = yFor(it).coerceIn(topPad, chartBottom)
                        if (!e21Started) { ema21Path.moveTo(x, y); e21Started = true } else ema21Path.lineTo(x, y)
                    }
                    ema50.getOrNull(i)?.let {
                        val y = yFor(it).coerceIn(topPad, chartBottom)
                        if (!e50Started) { ema50Path.moveTo(x, y); e50Started = true } else ema50Path.lineTo(x, y)
                    }
                }
                drawPath(ema21Path, color = AiCyan, style = Stroke(2.1f, cap = StrokeCap.Round))
                drawPath(ema50Path, color = RiskAmber, style = Stroke(2.1f, cap = StrokeCap.Round))

                // Strong Institutional BUY & SELL Trade Markers
                if (showBuySellMarkers && visibleMarkers.isNotEmpty()) {
                    var lastBuyBadgeRight = Float.NEGATIVE_INFINITY
                    var lastSellBadgeRight = Float.NEGATIVE_INFINITY

                    visibleMarkers.forEach { marker ->
                        val localIdx = marker.barIndex - startIndex
                        val bar = visibleBars.getOrNull(localIdx) ?: return@forEach
                        val cx = stepX * localIdx + stepX * 0.5f
                        val markerColor = if (marker.isBuy) BullEmerald else BearCoral
                        val isSelectedMarker = resolvedGlobalIndex == marker.barIndex
                        val showFullPill = marker.isStrong && stepX >= 10f

                        if (marker.isBuy) {
                            val candleLowY = yFor(bar.low).coerceIn(topPad + 10f, chartBottom - 26f)
                            val tipY = (candleLowY + 4f).coerceAtMost(chartBottom - 22f)
                            val arrowBaseY = (tipY + if (marker.isStrong) 9f else 7f).coerceAtMost(chartBottom - 13f)

                            if (marker.isStrong || isSelectedMarker) {
                                drawLine(
                                    color = markerColor.copy(alpha = if (isSelectedMarker) 0.55f else 0.25f),
                                    start = Offset(cx, yFor(bar.high).coerceIn(topPad, chartBottom)),
                                    end = Offset(cx, tipY),
                                    strokeWidth = if (isSelectedMarker) 2.2f else 1.4f,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 3f), 0f)
                                )
                            }

                            val arrowHalf = if (marker.isStrong) 6.5f else 5f
                            val tri = Path().apply {
                                moveTo(cx, tipY)
                                lineTo(cx - arrowHalf, arrowBaseY)
                                lineTo(cx + arrowHalf, arrowBaseY)
                                close()
                            }
                            drawPath(tri, color = ObsidianBg, style = Stroke(width = 3f))
                            drawPath(tri, color = markerColor)

                            val label = when {
                                showFullPill -> "BUY+"
                                marker.isStrong -> "B+"
                                else -> "B"
                            }
                            val textW = markerTagPaint.measureText(label)
                            val pillW = max(if (marker.isStrong) 22f else 18f, textW + 10f)
                            val pillH = if (marker.isStrong) 17f else 15f
                            val pillLeft = (cx - pillW / 2f).coerceIn(2f, (plotW - pillW - 2f).coerceAtLeast(2f))
                            val pillTop = (arrowBaseY + 1f).coerceAtMost(chartBottom - pillH - 2f)

                            val canDrawBadge = pillLeft >= lastBuyBadgeRight + 3f || marker.isStrong || isSelectedMarker
                            if (canDrawBadge) {
                                if (marker.isStrong || isSelectedMarker) {
                                    drawRoundRect(
                                        color = markerColor.copy(alpha = if (isSelectedMarker) 0.45f else 0.26f),
                                        topLeft = Offset(pillLeft - 2.5f, pillTop - 2.5f),
                                        size = Size(pillW + 5f, pillH + 5f),
                                        cornerRadius = CornerRadius(7f, 7f)
                                    )
                                }
                                drawRoundRect(
                                    color = ObsidianBg,
                                    topLeft = Offset(pillLeft - 1f, pillTop - 1f),
                                    size = Size(pillW + 2f, pillH + 2f),
                                    cornerRadius = CornerRadius(5.5f, 5.5f)
                                )
                                drawRoundRect(
                                    color = markerColor,
                                    topLeft = Offset(pillLeft, pillTop),
                                    size = Size(pillW, pillH),
                                    cornerRadius = CornerRadius(5f, 5f)
                                )
                                drawContext.canvas.nativeCanvas.drawText(
                                    label,
                                    pillLeft + pillW / 2f,
                                    pillTop + pillH / 2f + markerBadgePx * 0.34f,
                                    markerTagPaint
                                )
                                lastBuyBadgeRight = pillLeft + pillW
                            }
                        } else {
                            val candleHighY = yFor(bar.high).coerceIn(topPad + 26f, chartBottom - 10f)
                            val tipY = (candleHighY - 4f).coerceAtLeast(topPad + 22f)
                            val arrowBaseY = (tipY - if (marker.isStrong) 9f else 7f).coerceAtLeast(topPad + 13f)

                            if (marker.isStrong || isSelectedMarker) {
                                drawLine(
                                    color = markerColor.copy(alpha = if (isSelectedMarker) 0.55f else 0.25f),
                                    start = Offset(cx, tipY),
                                    end = Offset(cx, yFor(bar.low).coerceIn(topPad, chartBottom)),
                                    strokeWidth = if (isSelectedMarker) 2.2f else 1.4f,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 3f), 0f)
                                )
                            }

                            val arrowHalf = if (marker.isStrong) 6.5f else 5f
                            val tri = Path().apply {
                                moveTo(cx, tipY)
                                lineTo(cx - arrowHalf, arrowBaseY)
                                lineTo(cx + arrowHalf, arrowBaseY)
                                close()
                            }
                            drawPath(tri, color = ObsidianBg, style = Stroke(width = 3f))
                            drawPath(tri, color = markerColor)

                            val label = when {
                                showFullPill -> "SELL+"
                                marker.isStrong -> "S+"
                                else -> "S"
                            }
                            val textW = markerTagPaint.measureText(label)
                            val pillW = max(if (marker.isStrong) 22f else 18f, textW + 10f)
                            val pillH = if (marker.isStrong) 17f else 15f
                            val pillLeft = (cx - pillW / 2f).coerceIn(2f, (plotW - pillW - 2f).coerceAtLeast(2f))
                            val pillTop = (arrowBaseY - pillH - 1f).coerceAtLeast(topPad + 2f)

                            val canDrawBadge = pillLeft >= lastSellBadgeRight + 3f || marker.isStrong || isSelectedMarker
                            if (canDrawBadge) {
                                if (marker.isStrong || isSelectedMarker) {
                                    drawRoundRect(
                                        color = markerColor.copy(alpha = if (isSelectedMarker) 0.45f else 0.26f),
                                        topLeft = Offset(pillLeft - 2.5f, pillTop - 2.5f),
                                        size = Size(pillW + 5f, pillH + 5f),
                                        cornerRadius = CornerRadius(7f, 7f)
                                    )
                                }
                                drawRoundRect(
                                    color = ObsidianBg,
                                    topLeft = Offset(pillLeft - 1f, pillTop - 1f),
                                    size = Size(pillW + 2f, pillH + 2f),
                                    cornerRadius = CornerRadius(5.5f, 5.5f)
                                )
                                drawRoundRect(
                                    color = markerColor,
                                    topLeft = Offset(pillLeft, pillTop),
                                    size = Size(pillW, pillH),
                                    cornerRadius = CornerRadius(5f, 5f)
                                )
                                drawContext.canvas.nativeCanvas.drawText(
                                    label,
                                    pillLeft + pillW / 2f,
                                    pillTop + pillH / 2f + markerBadgePx * 0.34f,
                                    markerTagPaint
                                )
                                lastSellBadgeRight = pillLeft + pillW
                            }
                        }
                    }

                    // Show selected marker's suggested Target & Stop-Loss preview segment + amounts on chart
                    activeMarker?.let { sel ->
                        val localIdx = sel.barIndex - startIndex
                        if (localIdx in visibleBars.indices) {
                            val startX = stepX * localIdx + stepX * 0.5f
                            val endX = (startX + stepX * 6f).coerceAtMost(plotW)
                            val guideDash = PathEffect.dashPathEffect(floatArrayOf(5f, 3f), 0f)
                            sel.stopLossPrice?.takeIf { it in minPrice..maxPrice }?.let { sl ->
                                val ySl = yFor(sl)
                                drawLine(
                                    color = BearCoral.copy(alpha = 0.85f),
                                    start = Offset(startX, ySl),
                                    end = Offset(endX, ySl),
                                    strokeWidth = 2f,
                                    pathEffect = guideDash
                                )
                                drawLevelInlinePill(
                                    text = "SL ${formatAxisPrice(sl, currencySymbol)}",
                                    anchorY = ySl,
                                    accentColor = BearCoral,
                                    preferredX = endX + 4f,
                                    avoidLeftOverlap = false,
                                    placeAbove = false
                                )
                            }
                            sel.targetPrice?.takeIf { it in minPrice..maxPrice }?.let { tp ->
                                val yTp = yFor(tp)
                                drawLine(
                                    color = BullEmerald.copy(alpha = 0.85f),
                                    start = Offset(startX, yTp),
                                    end = Offset(endX, yTp),
                                    strokeWidth = 2f,
                                    pathEffect = guideDash
                                )
                                drawLevelInlinePill(
                                    text = "TP ${formatAxisPrice(tp, currencySymbol)}",
                                    anchorY = yTp,
                                    accentColor = BullEmerald,
                                    preferredX = endX + 4f,
                                    avoidLeftOverlap = false,
                                    placeAbove = true
                                )
                            }
                        }
                    }
                }

                // Current/last bar horizontal price line & Y-axis pill tag
                val lastBar = visibleBars.last()
                val lastY = yFor(lastBar.close).coerceIn(topPad, chartBottom)
                val lastColor = if (lastBar.close >= lastBar.open) BullEmerald else BearCoral
                drawLine(
                    color = lastColor.copy(alpha = 0.65f),
                    start = Offset(0f, lastY),
                    end = Offset(plotW, lastY),
                    strokeWidth = 1.4f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f)
                )
                val pillH = priceTagPx + 10f
                val pillTop = (lastY - pillH / 2f).coerceIn(topPad, chartBottom - pillH)
                drawRoundRect(
                    color = lastColor,
                    topLeft = Offset(plotW + 4f, pillTop),
                    size = Size((w - plotW - 6f).coerceAtLeast(24f), pillH),
                    cornerRadius = CornerRadius(6f, 6f)
                )
                drawContext.canvas.nativeCanvas.drawText(
                    formatAxisPrice(lastBar.close, currencySymbol),
                    plotW + 8f,
                    pillTop + pillH / 2f + priceTagPx * 0.35f,
                    livePricePaint
                )

                // Live close beacon + Forecast trajectory arrow when pinned at live edge
                if (panFromRight == 0) {
                    val lastX = stepX * visibleBars.lastIndex + stepX * 0.5f
                    if (isLiveStreaming) {
                        drawCircle(
                            color = lastColor.copy(alpha = 0.25f * livePulseAlpha),
                            radius = 9f,
                            center = Offset(lastX, lastY)
                        )
                        drawCircle(
                            color = lastColor,
                            radius = 3.8f,
                            center = Offset(lastX, lastY)
                        )
                    }
                    if (predictedUp != null) {
                        val targetPrice = if (predictedUp) technicals.takeProfit1 else technicals.stopLossLevel
                        val targetY = yFor(targetPrice).coerceIn(topPad + 6f, chartBottom - 6f)
                        val endX = (plotW - 5f).coerceAtLeast(lastX + 6f)
                        val projColor = if (predictedUp) BullEmerald else BearCoral
                        val projDash = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f)
                        drawLine(
                            color = projColor,
                            start = Offset(lastX, lastY),
                            end = Offset(endX, targetY),
                            strokeWidth = 2.6f,
                            pathEffect = projDash,
                            cap = StrokeCap.Round
                        )
                        drawCircle(
                            color = projColor.copy(alpha = 0.28f),
                            radius = 8f,
                            center = Offset(endX, targetY)
                        )
                        drawCircle(
                            color = projColor,
                            radius = 4.5f,
                            center = Offset(endX, targetY)
                        )
                    }
                }

                // Vertical + Horizontal Crosshair Lines
                resolvedGlobalIndex?.takeIf { it in startIndex until endIndex }?.let { gIdx ->
                    val localIdx = gIdx - startIndex
                    val cx = stepX * localIdx + stepX * 0.5f
                    val cy = yFor(bars[gIdx].close).coerceIn(topPad, chartBottom)
                    val crossDash = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)
                    drawLine(
                        color = Color.White.copy(alpha = 0.55f),
                        start = Offset(cx, topPad),
                        end = Offset(cx, chartBottom),
                        strokeWidth = 1.4f,
                        pathEffect = crossDash
                    )
                    drawLine(
                        color = Color.White.copy(alpha = 0.35f),
                        start = Offset(0f, cy),
                        end = Offset(plotW, cy),
                        strokeWidth = 1.2f,
                        pathEffect = crossDash
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 4.5f,
                        center = Offset(cx, cy)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (showBuySellMarkers) {
                ChartLegendDot("BUY+ / B = High-Conviction Buy", BullEmerald)
                ChartLegendDot("SELL+ / S = High-Conviction Sell", BearCoral)
            }
            ChartLegendDot("EMA21", AiCyan)
            ChartLegendDot("EMA50", RiskAmber)
            if (showVwap) ChartLegendDot("VWAP", VwapViolet)
            if (showTrendlines) ChartLegendDot("Auto Trendlines", AiCyan)
            if (showAutoPatterns) ChartLegendDot("Auto Patterns", BullEmerald)
            if (showFibonacci) ChartLegendDot("Auto Fib & Golden Pocket", RiskAmber)
            if (showSupertrend) ChartLegendDot("Supertrend", if (technicals.supertrendBullish) BullEmerald else BearCoral)
            if (showIchimoku) {
                ChartLegendDot("Kumo Cloud", BullEmerald)
                ChartLegendDot("Tenkan / Kijun", IchimokuKijunPink)
            }
            if (showVolumeProfile) ChartLegendDot("VPVR & POC", RiskAmber)
            if (showSmartMoney) ChartLegendDot("SMC FVG/OB", AiCyan)
        }
    }
}

@Composable
private fun ChartControlPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (active) AiCyanDim else TerminalSurfaceElevated,
        border = BorderStroke(1.dp, if (active) AiCyan.copy(alpha = 0.55f) else TerminalBorder),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) AiCyan else TextSecondary,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) AiCyan else TextSecondary,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun OscillatorSubChart(
    technicals: TechnicalAnalysisResult,
    oscillatorType: OscillatorType,
    hasForecastGap: Boolean = true,
    visibleStartIndex: Int = 0,
    visibleCount: Int? = null,
    selectedIndex: Int? = null,
    modifier: Modifier = Modifier
) {
    val totalCount = technicals.rsiSeries.size
    if (totalCount == 0) return

    val safeStart = visibleStartIndex.coerceIn(0, (totalCount - 1).coerceAtLeast(0))
    val safeCount = (visibleCount ?: (totalCount - safeStart)).coerceIn(1, totalCount - safeStart)
    val safeEnd = (safeStart + safeCount).coerceAtMost(totalCount)

    val density = LocalDensity.current
    val axisLabelPx = with(density) { 9.5.sp.toPx() }
    val projReservePx = with(density) { if (hasForecastGap && safeEnd == totalCount) 14.dp.toPx() else 0f }
    val axisTextPaint = remember(axisLabelPx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TextMuted.toArgb()
            textSize = axisLabelPx
            textAlign = Paint.Align.LEFT
            typeface = Typeface.MONOSPACE
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(106.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(TerminalSurface)
            .padding(10.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val plotW = w * PLOT_AREA_FRACTION
            val candlePlotW = (plotW - projReservePx).coerceAtLeast(40f)
            val stepX = candlePlotW / safeCount.coerceAtLeast(1)

            drawLine(
                color = TerminalBorder.copy(alpha = 0.65f),
                start = Offset(plotW, 0f),
                end = Offset(plotW, h),
                strokeWidth = 1f
            )

            when (oscillatorType) {
                OscillatorType.RSI -> {
                    fun yRsi(v: Double): Float = h * (1f - (v.coerceIn(0.0, 100.0) / 100.0).toFloat())
                    val y70 = yRsi(70.0)
                    val y30 = yRsi(30.0)
                    val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    drawLine(BearCoral.copy(alpha = 0.5f), Offset(0f, y70), Offset(plotW, y70), 1.4f, pathEffect = dash)
                    drawLine(BullEmerald.copy(alpha = 0.5f), Offset(0f, y30), Offset(plotW, y30), 1.4f, pathEffect = dash)
                    drawContext.canvas.nativeCanvas.drawText("70", plotW + 8f, y70 + axisLabelPx * 0.35f, axisTextPaint)
                    drawContext.canvas.nativeCanvas.drawText("30", plotW + 8f, y30 + axisLabelPx * 0.35f, axisTextPaint)

                    val path = Path()
                    var started = false
                    for (local in 0 until safeCount) {
                        val v = technicals.rsiSeries.getOrNull(safeStart + local) ?: continue
                        val x = stepX * local + stepX * 0.5f
                        val y = yRsi(v)
                        if (!started) { path.moveTo(x, y); started = true } else path.lineTo(x, y)
                    }
                    drawPath(path, color = AiCyan, style = Stroke(2.2f, cap = StrokeCap.Round))
                }
                OscillatorType.MFI -> {
                    fun yMfi(v: Double): Float = h * (1f - (v.coerceIn(0.0, 100.0) / 100.0).toFloat())
                    val y80 = yMfi(80.0)
                    val y20 = yMfi(20.0)
                    val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    drawLine(BearCoral.copy(alpha = 0.5f), Offset(0f, y80), Offset(plotW, y80), 1.4f, pathEffect = dash)
                    drawLine(BullEmerald.copy(alpha = 0.5f), Offset(0f, y20), Offset(plotW, y20), 1.4f, pathEffect = dash)
                    drawContext.canvas.nativeCanvas.drawText("80", plotW + 8f, y80 + axisLabelPx * 0.35f, axisTextPaint)
                    drawContext.canvas.nativeCanvas.drawText("20", plotW + 8f, y20 + axisLabelPx * 0.35f, axisTextPaint)

                    val path = Path()
                    var started = false
                    for (local in 0 until safeCount) {
                        val v = technicals.mfiSeries.getOrNull(safeStart + local) ?: continue
                        val x = stepX * local + stepX * 0.5f
                        val y = yMfi(v)
                        if (!started) { path.moveTo(x, y); started = true } else path.lineTo(x, y)
                    }
                    drawPath(path, color = VwapViolet, style = Stroke(2.2f, cap = StrokeCap.Round))
                }
                OscillatorType.STOCHASTIC -> {
                    fun yStoch(v: Double): Float = h * (1f - (v.coerceIn(0.0, 100.0) / 100.0).toFloat())
                    val y80 = yStoch(80.0)
                    val y20 = yStoch(20.0)
                    val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    drawLine(BearCoral.copy(alpha = 0.5f), Offset(0f, y80), Offset(plotW, y80), 1.4f, pathEffect = dash)
                    drawLine(BullEmerald.copy(alpha = 0.5f), Offset(0f, y20), Offset(plotW, y20), 1.4f, pathEffect = dash)
                    drawContext.canvas.nativeCanvas.drawText("80", plotW + 8f, y80 + axisLabelPx * 0.35f, axisTextPaint)
                    drawContext.canvas.nativeCanvas.drawText("20", plotW + 8f, y20 + axisLabelPx * 0.35f, axisTextPaint)

                    val kPath = Path()
                    val dPath = Path()
                    var kStarted = false
                    var dStarted = false
                    for (local in 0 until safeCount) {
                        val x = stepX * local + stepX * 0.5f
                        technicals.stochKSeries.getOrNull(safeStart + local)?.let {
                            val y = yStoch(it)
                            if (!kStarted) { kPath.moveTo(x, y); kStarted = true } else kPath.lineTo(x, y)
                        }
                        technicals.stochDSeries.getOrNull(safeStart + local)?.let {
                            val y = yStoch(it)
                            if (!dStarted) { dPath.moveTo(x, y); dStarted = true } else dPath.lineTo(x, y)
                        }
                    }
                    drawPath(kPath, color = AiCyan, style = Stroke(2.2f, cap = StrokeCap.Round))
                    drawPath(dPath, color = RiskAmber, style = Stroke(1.9f, cap = StrokeCap.Round))
                }
                OscillatorType.MACD -> {
                    val mSlice = technicals.macdSeries.safeSlice(safeStart, safeEnd)
                    val sSlice = technicals.macdSignalSeries.safeSlice(safeStart, safeEnd)
                    val hSlice = technicals.macdHistSeries.safeSlice(safeStart, safeEnd)

                    val allVals = (mSlice + sSlice + hSlice).filterNotNull()
                    val maxAbs = allVals.maxOfOrNull { abs(it) }?.coerceAtLeast(0.01) ?: 1.0
                    val midY = h / 2f

                    fun yMacd(v: Double): Float = midY - ((v / maxAbs).toFloat() * (h * 0.44f))

                    drawLine(TerminalBorder, Offset(0f, midY), Offset(plotW, midY), 1f)
                    drawContext.canvas.nativeCanvas.drawText("0.00", plotW + 8f, midY + axisLabelPx * 0.35f, axisTextPaint)

                    val barW = (stepX * 0.55f).coerceIn(1.2f, 12f)
                    for (local in 0 until safeCount) {
                        val hv = hSlice.getOrNull(local) ?: continue
                        val cx = stepX * local + stepX * 0.5f
                        val barY = yMacd(hv)
                        val top = min(midY, barY)
                        val height = max(1.5f, abs(barY - midY))
                        drawRect(
                            color = if (hv >= 0) BullEmerald.copy(alpha = 0.65f) else BearCoral.copy(alpha = 0.65f),
                            topLeft = Offset(cx - barW / 2f, top),
                            size = Size(barW, height)
                        )
                    }

                    val macdPath = Path()
                    val sigPath = Path()
                    var mStart = false
                    var sStart = false
                    for (local in 0 until safeCount) {
                        val x = stepX * local + stepX * 0.5f
                        mSlice.getOrNull(local)?.let {
                            val y = yMacd(it)
                            if (!mStart) { macdPath.moveTo(x, y); mStart = true } else macdPath.lineTo(x, y)
                        }
                        sSlice.getOrNull(local)?.let {
                            val y = yMacd(it)
                            if (!sStart) { sigPath.moveTo(x, y); sStart = true } else sigPath.lineTo(x, y)
                        }
                    }
                    drawPath(macdPath, color = AiCyan, style = Stroke(2.1f))
                    drawPath(sigPath, color = RiskAmber, style = Stroke(1.9f))
                }
                OscillatorType.SQUEEZE_MOMENTUM -> {
                    val momSlice = technicals.squeezeMomentumSeries.safeSlice(safeStart, safeEnd)
                    val sqzSlice = technicals.squeezeOnSeries.safeSlice(safeStart, safeEnd)

                    val maxAbs = momSlice.filterNotNull().maxOfOrNull { abs(it) }?.coerceAtLeast(0.01) ?: 1.0
                    val midY = h / 2f
                    fun ySqz(v: Double): Float = midY - ((v / maxAbs).toFloat() * (h * 0.42f))

                    drawLine(TerminalBorder, Offset(0f, midY), Offset(plotW, midY), 1f)
                    drawContext.canvas.nativeCanvas.drawText("SQZ", plotW + 8f, midY + axisLabelPx * 0.35f, axisTextPaint)

                    val barW = (stepX * 0.60f).coerceIn(1.2f, 14f)
                    for (local in momSlice.indices) {
                        val v = momSlice[local] ?: continue
                        val prev = if (local > 0) momSlice[local - 1] else null
                        val cx = stepX * local + stepX * 0.5f
                        val barY = ySqz(v)
                        val top = min(midY, barY)
                        val barH = max(1.5f, abs(barY - midY))
                        val barColor = when {
                            v >= 0 && (prev == null || v >= prev) -> BullEmerald
                            v >= 0 -> BullEmerald.copy(alpha = 0.45f)
                            v < 0 && (prev == null || v <= prev) -> BearCoral
                            else -> BearCoral.copy(alpha = 0.45f)
                        }
                        drawRect(
                            color = barColor,
                            topLeft = Offset(cx - barW / 2f, top),
                            size = Size(barW, barH)
                        )
                    }
                    // Squeeze compression / release dots on zero line
                    val dotRadius = (stepX * 0.25f).coerceIn(1.5f, 3.2f)
                    for (local in sqzSlice.indices) {
                        val isSqz = sqzSlice[local] ?: continue
                        val cx = stepX * local + stepX * 0.5f
                        drawCircle(
                            color = if (isSqz) RiskAmber else BullEmerald,
                            radius = dotRadius,
                            center = Offset(cx, midY)
                        )
                    }
                }
            }

            selectedIndex?.takeIf { it in safeStart until safeEnd }?.let { gIdx ->
                val localIdx = gIdx - safeStart
                val cx = stepX * localIdx + stepX * 0.5f
                drawLine(
                    color = Color.White.copy(alpha = 0.45f),
                    start = Offset(cx, 0f),
                    end = Offset(cx, h),
                    strokeWidth = 1.2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)
                )
            }
        }

        val headerText = when (oscillatorType) {
            OscillatorType.RSI -> "RSI(14): ${fmt(technicals.rsi14)}"
            OscillatorType.MACD -> "MACD: ${fmt(technicals.macd)} / Sig: ${fmt(technicals.macdSignal)}"
            OscillatorType.STOCHASTIC -> "Stoch %K/%D: ${fmt(technicals.stochK)} / ${fmt(technicals.stochD)}"
            OscillatorType.MFI -> "MFI(14): ${fmt(technicals.mfi14)} (Vol-Weighted)"
            OscillatorType.SQUEEZE_MOMENTUM -> {
                val sqz = technicals.squeezeOnSeries.lastOrNull { it != null }
                val mom = technicals.squeezeMomentumSeries.lastOrNull { it != null } ?: 0.0
                val tag = if (sqz == true) "SQUEEZE ON" else "FIRED"
                "TTM Squeeze ($tag): ${String.format(Locale.US, "%+.2f", mom)}"
            }
        }

        Text(
            text = headerText,
            style = MonoNumericSmall,
            color = TextSecondary,
            modifier = Modifier.align(Alignment.TopStart)
        )
    }
}

@Composable
fun RlEquityCurveChart(
    strategyCurve: List<Double>,
    benchmarkCurve: List<Double>,
    modifier: Modifier = Modifier
) {
    if (strategyCurve.size < 2 || benchmarkCurve.size < 2) return

    val density = LocalDensity.current
    val axisLabelPx = with(density) { 10.sp.toPx() }
    val axisTextPaint = remember(axisLabelPx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TextMuted.toArgb()
            textSize = axisLabelPx
            textAlign = Paint.Align.LEFT
            typeface = Typeface.MONOSPACE
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(TerminalSurface)
            .padding(12.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(145.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val plotW = w * PLOT_AREA_FRACTION
                val h = size.height
                val minVal = min(strategyCurve.min(), benchmarkCurve.min())
                val maxVal = max(strategyCurve.max(), benchmarkCurve.max())
                val range = (maxVal - minVal).coerceAtLeast(0.5)

                fun yFor(v: Double): Float = 10f + (h - 20f) * (1f - ((v - minVal) / range).toFloat())

                if (100.0 in minVal..maxVal) {
                    val baseY = yFor(100.0)
                    drawLine(
                        color = TerminalBorder.copy(alpha = 0.7f),
                        start = Offset(0f, baseY),
                        end = Offset(plotW, baseY),
                        strokeWidth = 1.2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    )
                }

                listOf(maxVal, (maxVal + minVal) / 2.0, minVal).forEach { lvl ->
                    val y = yFor(lvl)
                    val retPct = lvl - 100.0
                    drawContext.canvas.nativeCanvas.drawText(
                        String.format(Locale.US, "%+.1f%%", retPct),
                        plotW + 8f,
                        (y + axisLabelPx * 0.35f).coerceIn(axisLabelPx + 2f, h - 2f),
                        axisTextPaint
                    )
                }

                val benchPath = Path()
                val stratPath = Path()
                val fillPath = Path()
                val curveCount = min(strategyCurve.size, benchmarkCurve.size)
                val stepX = plotW / (curveCount - 1).coerceAtLeast(1)

                for (i in 0 until curveCount) {
                    val x = stepX * i
                    val ys = yFor(strategyCurve[i])
                    val yb = yFor(benchmarkCurve[i])
                    if (i == 0) {
                        stratPath.moveTo(x, ys)
                        benchPath.moveTo(x, yb)
                        fillPath.moveTo(x, h)
                        fillPath.lineTo(x, ys)
                    } else {
                        stratPath.lineTo(x, ys)
                        benchPath.lineTo(x, yb)
                        fillPath.lineTo(x, ys)
                    }
                }
                fillPath.lineTo(plotW, h)
                fillPath.close()

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(BullEmerald.copy(alpha = 0.24f), Color.Transparent)
                    )
                )
                drawPath(benchPath, color = TextMuted.copy(alpha = 0.8f), style = Stroke(2.2f))
                drawPath(stratPath, color = BullEmerald, style = Stroke(3.0f, cap = StrokeCap.Round))
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ChartLegendDot("RL Q-Policy Equity", BullEmerald)
            ChartLegendDot("Buy & Hold Benchmark", TextMuted)
        }
    }
}

@Composable
private fun ChartLegendDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .width(12.dp)
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary
        )
    }
}

private fun formatAxisPrice(value: Double, currencySymbol: String): String {
    return when {
        value >= 10_000.0 -> "$currencySymbol${String.format(Locale.US, "%.0f", value)}"
        value >= 1000.0 -> "$currencySymbol${String.format(Locale.US, "%.1f", value)}"
        value < 10.0 -> "$currencySymbol${String.format(Locale.US, "%.3f", value)}"
        else -> "$currencySymbol${String.format(Locale.US, "%.2f", value)}"
    }
}

private fun formatCompact(v: Double): String =
    if (v < 10.0) String.format(Locale.US, "%.3f", v) else String.format(Locale.US, "%.2f", v)

private fun <T> List<T>.safeSlice(start: Int, end: Int): List<T> {
    if (isEmpty() || start >= size || end <= start) return emptyList()
    return subList(start.coerceAtLeast(0), end.coerceAtMost(size))
}

private fun fmt(v: Double): String = String.format(Locale.US, "%.2f", v)
