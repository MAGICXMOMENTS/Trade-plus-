package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AlertType
import com.example.data.model.AssetClass
import com.example.data.model.ChartTimeframe
import com.example.data.model.TradingViewQuote
import com.example.data.model.UiState
import com.example.data.model.formatAssetNumber
import com.example.data.model.watchlistSymbolsMatch
import com.example.data.remote.currencyFor
import com.example.data.remote.isIndianStock
import com.example.ui.components.CompactPillTab
import com.example.ui.components.ErrorCard
import com.example.ui.components.LiveIntradayScannerSection
import com.example.ui.components.LoadingCard
import com.example.ui.components.SentimentBar
import com.example.ui.components.TerminalPullToRefreshBox
import com.example.ui.components.TerminalSectionHeader
import com.example.ui.components.TerminalSegmentedTabBar
import com.example.ui.theme.AiCyan
import com.example.ui.theme.AiCyanDim
import com.example.ui.theme.BearCoral
import com.example.ui.theme.BearCoralDim
import com.example.ui.theme.BullEmerald
import com.example.ui.theme.BullEmeraldDim
import com.example.ui.theme.MonoNumericMedium
import com.example.ui.theme.MonoNumericSmall
import com.example.ui.theme.RiskAmber
import com.example.ui.theme.RiskAmberDim
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalSurface
import com.example.ui.theme.TerminalSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.TradePulseViewModel
import com.example.worker.AlertMonitorScheduler
import java.util.Locale

private enum class MarketsWorkspaceTab(val label: String) {
    MARKETS("Markets"),
    INTRADAY("Scanner"),
    WATCHLIST("Watchlist")
}

private enum class AssetScopeFilter(val label: String) {
    ALL("All"),
    STOCKS("Stocks"),
    CRYPTO("Crypto"),
    FOREX("Forex"),
    COMMODITIES("Commodities"),
    FUTURES("Futures"),
    INDICES("Indices"),
    INDIA("India NSE"),
    US("US")
}

private enum class TechnicalScreenerFilter(val label: String) {
    ALL("All Signals"),
    BULLISH("Bullish Consensus"),
    OVERSOLD("RSI < 38"),
    MOMENTUM("High Volume"),
    BREAKOUT("Near 52W High"),
    HIGH_VOL("High Volatility")
}

private data class QuickTickerPreset(
    val symbol: String,
    val exchange: String,
    val assetScope: AssetScopeFilter
)

private val QuickStockPresets = listOf(
    QuickTickerPreset("NVDA", "NASDAQ", AssetScopeFilter.US),
    QuickTickerPreset("AAPL", "NASDAQ", AssetScopeFilter.US),
    QuickTickerPreset("BTCUSDT", "BINANCE", AssetScopeFilter.CRYPTO),
    QuickTickerPreset("ETHUSDT", "BINANCE", AssetScopeFilter.CRYPTO),
    QuickTickerPreset("SOLUSDT", "BINANCE", AssetScopeFilter.CRYPTO),
    QuickTickerPreset("EURUSD", "FX", AssetScopeFilter.FOREX),
    QuickTickerPreset("USDINR", "FX_IDC", AssetScopeFilter.FOREX),
    QuickTickerPreset("USDJPY", "FX", AssetScopeFilter.FOREX),
    QuickTickerPreset("XAUUSD", "OANDA", AssetScopeFilter.COMMODITIES),
    QuickTickerPreset("USOIL", "TVC", AssetScopeFilter.COMMODITIES),
    QuickTickerPreset("ES1!", "CME_MINI", AssetScopeFilter.FUTURES),
    QuickTickerPreset("NQ1!", "CME_MINI", AssetScopeFilter.FUTURES),
    QuickTickerPreset("GC1!", "COMEX", AssetScopeFilter.FUTURES),
    QuickTickerPreset("CL1!", "NYMEX", AssetScopeFilter.FUTURES),
    QuickTickerPreset("NIFTY", "NSE", AssetScopeFilter.INDICES),
    QuickTickerPreset("SPX", "SP", AssetScopeFilter.INDICES),
    QuickTickerPreset("RELIANCE", "NSE", AssetScopeFilter.INDIA),
    QuickTickerPreset("TCS", "NSE", AssetScopeFilter.INDIA),
    QuickTickerPreset("HDFCBANK", "NSE", AssetScopeFilter.INDIA),
    QuickTickerPreset("TSLA", "NASDAQ", AssetScopeFilter.US)
)

@Composable
fun MarketsScreen(
    viewModel: TradePulseViewModel,
    onOpenStock: (symbol: String, exchange: String, timeframe: ChartTimeframe?) -> Unit
) {
    val context = LocalContext.current
    val quotesUi by viewModel.marketQuotesState.collectAsStateWithLifecycle()
    val watchlistUi by viewModel.watchlistState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchAssetFilter by viewModel.searchAssetFilter.collectAsStateWithLifecycle()
    val searchUi by viewModel.searchResultsState.collectAsStateWithLifecycle()
    val intradayScanUi by viewModel.intradayScanState.collectAsStateWithLifecycle()
    val scannerTimeframe by viewModel.scannerTimeframe.collectAsStateWithLifecycle()
    val isLiveScannerEnabled by viewModel.isLiveScannerEnabled.collectAsStateWithLifecycle()
    val lastScannerUpdatedMs by viewModel.lastScannerUpdatedMs.collectAsStateWithLifecycle()
    val isMarketsRefreshing by viewModel.isMarketsRefreshing.collectAsStateWithLifecycle()
    val isScannerRefreshing by viewModel.isScannerRefreshing.collectAsStateWithLifecycle()

    DisposableEffect(Unit) {
        viewModel.startLiveIntradayScanner()
        onDispose { viewModel.stopLiveIntradayScanner() }
    }

    var workspaceTab by remember { mutableStateOf(MarketsWorkspaceTab.MARKETS) }
    var assetScope by remember { mutableStateOf(AssetScopeFilter.ALL) }
    var screenerFilter by remember { mutableStateOf(TechnicalScreenerFilter.ALL) }
    var showScreenerMenu by remember { mutableStateOf(false) }

    val watchlistItems = remember(watchlistUi) {
        (watchlistUi as? UiState.Success)?.data.orEmpty()
    }

    val scopedPresets = remember(assetScope) {
        when (assetScope) {
            AssetScopeFilter.ALL -> listOf(
                QuickTickerPreset("NVDA", "NASDAQ", AssetScopeFilter.US),
                QuickTickerPreset("BTCUSDT", "BINANCE", AssetScopeFilter.CRYPTO),
                QuickTickerPreset("EURUSD", "FX", AssetScopeFilter.FOREX),
                QuickTickerPreset("XAUUSD", "OANDA", AssetScopeFilter.COMMODITIES),
                QuickTickerPreset("ES1!", "CME_MINI", AssetScopeFilter.FUTURES),
                QuickTickerPreset("NIFTY", "NSE", AssetScopeFilter.INDICES),
                QuickTickerPreset("RELIANCE", "NSE", AssetScopeFilter.INDIA)
            )
            AssetScopeFilter.STOCKS -> QuickStockPresets.filter {
                it.assetScope == AssetScopeFilter.US || it.assetScope == AssetScopeFilter.INDIA
            }
            else -> QuickStockPresets.filter { it.assetScope == assetScope }
        }
    }

    val isPullRefreshing = if (searchQuery.isBlank() && workspaceTab == MarketsWorkspaceTab.INTRADAY) {
        isScannerRefreshing
    } else {
        isMarketsRefreshing
    }

    TerminalPullToRefreshBox(
        isRefreshing = isPullRefreshing,
        onRefresh = {
            viewModel.pullRefreshMarkets(
                isScannerTab = workspaceTab == MarketsWorkspaceTab.INTRADAY,
                activeSearchQuery = searchQuery
            )
        },
        modifier = Modifier
            .fillMaxSize()
            .testTag("markets_pull_to_refresh"),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Clean Executive Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "GLOBAL MULTI-ASSET TERMINAL",
                            style = MaterialTheme.typography.labelSmall,
                            color = AiCyan,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Markets",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { viewModel.openFullScreenChart() },
                            modifier = Modifier.testTag("open_full_chart_from_markets_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Fullscreen,
                                contentDescription = "Open Full-Screen TradingView Terminal",
                                tint = AiCyan
                            )
                        }
                        IconButton(
                            onClick = {
                                viewModel.pullRefreshMarkets(
                                    isScannerTab = workspaceTab == MarketsWorkspaceTab.INTRADAY,
                                    activeSearchQuery = searchQuery
                                )
                            },
                            modifier = Modifier.testTag("refresh_markets_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Refresh Scanner",
                                tint = TextSecondary
                            )
                        }
                    }
                }
            }

            // 2. Unified Search Input
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { viewModel.onSearchQueryChanged(it) },
                    placeholder = {
                        Text(
                            "Search ticker, crypto, forex, gold, futures...",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search", tint = TextSecondary) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { viewModel.onSearchQueryChanged("") }) {
                                Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = TerminalSurface,
                        unfocusedContainerColor = TerminalSurface,
                        focusedBorderColor = AiCyan,
                        unfocusedBorderColor = TerminalBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("market_search_input")
                )
            }

            if (searchQuery.isNotBlank()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CompactPillTab(
                            label = "All",
                            selected = searchAssetFilter == null,
                            onClick = { viewModel.selectSearchAssetFilter(null) },
                            modifier = Modifier.testTag("search_filter_all")
                        )
                        AssetClass.entries.forEach { ac ->
                            CompactPillTab(
                                label = ac.label,
                                selected = searchAssetFilter == ac,
                                onClick = { viewModel.selectSearchAssetFilter(ac) },
                                modifier = Modifier.testTag("search_filter_${ac.name.lowercase()}")
                            )
                        }
                    }
                }
                when (val s = searchUi) {
                    is UiState.Loading -> item { LoadingCard("Searching TradingView global markets...") }
                    is UiState.Error -> item { ErrorCard(s.message) }
                    is UiState.Success -> {
                        if (s.data.isEmpty()) {
                            item {
                                Text(
                                    text = "No matching symbols found on TradingView.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                            }
                        } else {
                            items(s.data, key = { "${it.exchange}:${it.symbol}" }) { hit ->
                                val inWatchlist = watchlistItems.any {
                                    watchlistSymbolsMatch(it.symbol, it.exchange, hit.symbol, hit.exchange)
                                }
                                val isInd = isIndianStock(hit.exchange, hit.symbol)
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = TerminalSurface),
                                    border = BorderStroke(1.dp, TerminalBorder),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            viewModel.onSearchQueryChanged("")
                                            onOpenStock(hit.symbol, hit.exchange, null)
                                        }
                                        .testTag("search_result_${hit.symbol}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "${hit.symbol} • ${hit.exchange}",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Surface(
                                                    color = AiCyanDim,
                                                    shape = RoundedCornerShape(5.dp)
                                                ) {
                                                    Text(
                                                        text = hit.assetClass.shortBadge,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = AiCyan,
                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                    )
                                                }
                                                if (isInd) {
                                                    Surface(
                                                        color = BullEmeraldDim,
                                                        shape = RoundedCornerShape(5.dp)
                                                    ) {
                                                        Text(
                                                            text = "INR",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = BullEmerald,
                                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                text = hit.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                viewModel.toggleWatchlist(
                                                    hit.symbol,
                                                    hit.exchange,
                                                    hit.description,
                                                    hit.assetClass.label
                                                )
                                            }
                                        ) {
                                            Icon(
                                                imageVector = if (inWatchlist) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                                contentDescription = "Toggle Watchlist",
                                                tint = if (inWatchlist) RiskAmber else TextSecondary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    else -> Unit
                }
            } else {
                // 3. Clean 3-Tab Segmented Switcher (Quotes | Intraday Scanner | Watchlist)
                item {
                    TerminalSegmentedTabBar(
                        items = MarketsWorkspaceTab.entries,
                        selectedItem = workspaceTab,
                        labelFor = { tab ->
                            when (tab) {
                                MarketsWorkspaceTab.WATCHLIST -> "Watchlist (${watchlistItems.size})"
                                MarketsWorkspaceTab.INTRADAY -> "Intraday (${scannerTimeframe.label})"
                                MarketsWorkspaceTab.MARKETS -> tab.label
                            }
                        },
                        onSelect = { workspaceTab = it },
                        tagPrefix = "markets_tab"
                    )
                }

                when (workspaceTab) {
                    MarketsWorkspaceTab.INTRADAY -> {
                        item {
                            LiveIntradayScannerSection(
                                scanState = intradayScanUi,
                                selectedTimeframe = scannerTimeframe,
                                isLiveEnabled = isLiveScannerEnabled,
                                lastUpdatedMs = lastScannerUpdatedMs,
                                onSelectTimeframe = { tf -> viewModel.selectScannerTimeframe(tf) },
                                onToggleLive = { viewModel.toggleLiveScanner() },
                                onManualRefresh = { viewModel.refreshIntradayScanner(forceRefresh = true) },
                                onOpenSetupChart = { setup ->
                                    onOpenStock(setup.symbol, setup.exchange, setup.timeframe)
                                },
                                onCreateStopAlert = { setup ->
                                    viewModel.addRiskAlert(
                                        symbol = setup.symbol,
                                        alertType = AlertType.STOP_LOSS,
                                        thresholdValue = setup.stopLossPrice,
                                        notes = "Intraday ${setup.timeframe.label} ${setup.signalLabel} SL"
                                    )
                                    AlertMonitorScheduler.runImmediateCheck(context, forceNotify = false)
                                }
                            )
                        }
                    }

                    MarketsWorkspaceTab.WATCHLIST -> {
                        when (val qState = quotesUi) {
                            is UiState.Loading -> item { LoadingCard("Syncing watchlist telemetry...") }
                            is UiState.Error -> item { ErrorCard(qState.message, onRetry = { viewModel.refreshMarketData() }) }
                            is UiState.Success -> {
                                val starred = qState.data.filter { q ->
                                    watchlistItems.any { watchlistSymbolsMatch(it.symbol, it.exchange, q.symbol, q.exchange) }
                                }
                                if (starred.isEmpty() && watchlistItems.isEmpty()) {
                                    item {
                                        Card(
                                            colors = CardDefaults.cardColors(containerColor = TerminalSurface),
                                            border = BorderStroke(1.dp, TerminalBorder),
                                            shape = RoundedCornerShape(16.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(18.dp),
                                                verticalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Text(
                                                    text = "Your Watchlist is Empty",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = "Tap the star icon on any market quote or launch a flagship symbol below to track it here.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = TextSecondary
                                                )
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .horizontalScroll(rememberScrollState()),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    scopedPresets.forEach { preset ->
                                                        CompactPillTab(
                                                            label = preset.symbol,
                                                            selected = false,
                                                            onClick = { onOpenStock(preset.symbol, preset.exchange, null) },
                                                            modifier = Modifier.testTag("quick_chip_${preset.symbol}")
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else if (starred.isEmpty()) {
                                    item {
                                        TerminalSectionHeader(
                                            title = "Tracked Watchlist (${watchlistItems.size})",
                                            subtitle = "Tap any symbol to load live telemetry"
                                        )
                                    }
                                    items(watchlistItems, key = { "wl_raw_${it.exchange}:${it.symbol}" }) { wl ->
                                        Card(
                                            colors = CardDefaults.cardColors(containerColor = TerminalSurface),
                                            border = BorderStroke(1.dp, TerminalBorder),
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onOpenStock(wl.symbol, wl.exchange, null) }
                                                .testTag("watchlist_fallback_${wl.symbol}")
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = if (wl.exchange.isNotBlank()) "${wl.symbol} • ${wl.exchange}" else wl.symbol,
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    Text(
                                                        text = wl.companyName.ifBlank { "Open chart & live telemetry" },
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = TextSecondary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                IconButton(
                                                    onClick = {
                                                        viewModel.toggleWatchlist(
                                                            wl.symbol,
                                                            wl.exchange,
                                                            wl.companyName,
                                                            wl.sector
                                                        )
                                                    }
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Star,
                                                        contentDescription = "Remove from watchlist",
                                                        tint = RiskAmber
                                                    )
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    item {
                                        TerminalSectionHeader(
                                            title = "Tracked Watchlist (${starred.size})",
                                            subtitle = "Real-time quotes across your starred tickers"
                                        )
                                    }
                                    items(starred, key = { "wl_${it.exchange}:${it.symbol}" }) { quote ->
                                        MarketStockCard(
                                            quote = quote,
                                            inWatchlist = true,
                                            onToggleWatchlist = {
                                                viewModel.toggleWatchlist(
                                                    quote.symbol,
                                                    quote.exchange,
                                                    quote.companyName,
                                                    quote.sector
                                                )
                                            },
                                            onClick = { onOpenStock(quote.symbol, quote.exchange, null) }
                                        )
                                    }
                                }
                            }
                            else -> Unit
                        }
                    }

                    MarketsWorkspaceTab.MARKETS -> {
                        // Clean Row 1: Asset Class Pills
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AssetScopeFilter.entries.forEach { scope ->
                                    CompactPillTab(
                                        label = scope.label,
                                        selected = assetScope == scope,
                                        onClick = { assetScope = scope },
                                        modifier = Modifier.testTag("filter_${scope.name.lowercase()}")
                                    )
                                }
                            }
                        }

                        // Clean Row 2: Compact Screener Dropdown + Contextual Quick-Launch Tickers
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box {
                                    val screenerActive = screenerFilter != TechnicalScreenerFilter.ALL
                                    Surface(
                                        color = if (screenerActive) RiskAmberDim.copy(alpha = 0.8f) else TerminalSurfaceElevated,
                                        border = BorderStroke(
                                            1.dp,
                                            if (screenerActive) RiskAmber.copy(alpha = 0.7f) else TerminalBorder
                                        ),
                                        shape = RoundedCornerShape(9.dp),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(9.dp))
                                            .clickable { showScreenerMenu = true }
                                            .testTag("screener_dropdown_button")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.FilterList,
                                                contentDescription = "Technical Screener",
                                                tint = if (screenerActive) RiskAmber else TextSecondary,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = if (screenerActive) screenerFilter.label else "Screener",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (screenerActive) FontWeight.Bold else FontWeight.Medium,
                                                color = if (screenerActive) RiskAmber else TextSecondary
                                            )
                                            Icon(
                                                imageVector = Icons.Filled.ExpandMore,
                                                contentDescription = null,
                                                tint = if (screenerActive) RiskAmber else TextMuted,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                    DropdownMenu(
                                        expanded = showScreenerMenu,
                                        onDismissRequest = { showScreenerMenu = false },
                                        modifier = Modifier.background(TerminalSurfaceElevated)
                                    ) {
                                        TechnicalScreenerFilter.entries.forEach { sf ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = sf.label,
                                                        fontWeight = if (screenerFilter == sf) FontWeight.Bold else FontWeight.Normal,
                                                        color = if (screenerFilter == sf) AiCyan else MaterialTheme.colorScheme.onSurface
                                                    )
                                                },
                                                onClick = {
                                                    screenerFilter = sf
                                                    showScreenerMenu = false
                                                },
                                                modifier = Modifier.testTag("screener_opt_${sf.name.lowercase()}")
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    scopedPresets.forEach { preset ->
                                        val isInd = preset.exchange == "NSE"
                                        CompactPillTab(
                                            label = if (isInd) "${preset.symbol} · NSE" else preset.symbol,
                                            selected = false,
                                            accentColor = if (isInd) BullEmerald else AiCyan,
                                            onClick = { onOpenStock(preset.symbol, preset.exchange, null) },
                                            modifier = Modifier.testTag("quick_chip_${preset.symbol}")
                                        )
                                    }
                                }
                            }
                        }

                        when (val qState = quotesUi) {
                            is UiState.Loading -> item { LoadingCard("Collecting live TradingView multi-asset telemetry...") }
                            is UiState.Error -> item {
                                ErrorCard(qState.message, onRetry = { viewModel.refreshMarketData() })
                            }
                            is UiState.Success -> {
                                val assetScopedQuotes = qState.data.filter { q ->
                                    when (assetScope) {
                                        AssetScopeFilter.ALL -> true
                                        AssetScopeFilter.STOCKS -> q.assetClass == AssetClass.STOCKS
                                        AssetScopeFilter.CRYPTO -> q.assetClass == AssetClass.CRYPTO
                                        AssetScopeFilter.FOREX -> q.assetClass == AssetClass.FOREX
                                        AssetScopeFilter.COMMODITIES -> q.assetClass == AssetClass.COMMODITIES
                                        AssetScopeFilter.FUTURES -> q.assetClass == AssetClass.FUTURES
                                        AssetScopeFilter.INDICES -> q.assetClass == AssetClass.INDICES
                                        AssetScopeFilter.INDIA -> isIndianStock(q.exchange, q.symbol)
                                        AssetScopeFilter.US -> q.assetClass == AssetClass.STOCKS && !isIndianStock(q.exchange, q.symbol)
                                    }
                                }

                                val suggestions = buildMarketSuggestions(assetScopedQuotes)
                                if (suggestions.isNotEmpty() && screenerFilter == TechnicalScreenerFilter.ALL) {
                                    item {
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            TerminalSectionHeader(
                                                title = "Top Quant Setups",
                                                trailing = {
                                                    Icon(
                                                        imageVector = Icons.Filled.AutoAwesome,
                                                        contentDescription = null,
                                                        tint = AiCyan,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            )
                                            LazyRow(
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                items(suggestions, key = { "sug_${it.quote.exchange}_${it.quote.symbol}" }) { item ->
                                                    MarketSuggestionCard(
                                                        suggestion = item,
                                                        onClick = { onOpenStock(item.quote.symbol, item.quote.exchange, null) }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                val filtered = assetScopedQuotes.filter { q ->
                                    when (screenerFilter) {
                                        TechnicalScreenerFilter.ALL -> true
                                        TechnicalScreenerFilter.BULLISH -> q.tvRecommendAll >= 0.1
                                        TechnicalScreenerFilter.OVERSOLD -> (q.tvRsi ?: 50.0) < 38.0
                                        TechnicalScreenerFilter.MOMENTUM -> q.avgVolume10d > 0 && q.volume > q.avgVolume10d
                                        TechnicalScreenerFilter.BREAKOUT -> q.high52w != null && q.high52w > 0 && q.price >= q.high52w * 0.94
                                        TechnicalScreenerFilter.HIGH_VOL -> q.tvAtr != null && q.price > 0 && (q.tvAtr / q.price) >= 0.025
                                    }
                                }

                                item {
                                    TerminalSectionHeader(
                                        title = "${assetScope.label} Quotes (${filtered.size})",
                                        subtitle = if (screenerFilter != TechnicalScreenerFilter.ALL) "Filtered by ${screenerFilter.label}" else null
                                    )
                                }

                                if (filtered.isEmpty()) {
                                    item {
                                        Card(
                                            colors = CardDefaults.cardColors(containerColor = TerminalSurface),
                                            border = BorderStroke(1.dp, TerminalBorder),
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = "No instruments match the current asset and screener filter.",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = TextSecondary,
                                                modifier = Modifier.padding(18.dp)
                                            )
                                        }
                                    }
                                } else {
                                    items(filtered, key = { "${it.exchange}:${it.symbol}" }) { quote ->
                                        MarketStockCard(
                                            quote = quote,
                                            inWatchlist = watchlistItems.any {
                                                watchlistSymbolsMatch(it.symbol, it.exchange, quote.symbol, quote.exchange)
                                            },
                                            onToggleWatchlist = {
                                                viewModel.toggleWatchlist(
                                                    quote.symbol,
                                                    quote.exchange,
                                                    quote.companyName,
                                                    quote.sector
                                                )
                                            },
                                            onClick = { onOpenStock(quote.symbol, quote.exchange, null) }
                                        )
                                    }
                                }
                            }
                            else -> Unit
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MarketStockCard(
    quote: TradingViewQuote,
    inWatchlist: Boolean,
    onToggleWatchlist: () -> Unit,
    onClick: () -> Unit
) {
    val isUp = quote.changePct >= 0.0
    val chgColor = if (isUp) BullEmerald else BearCoral
    val currency = currencyFor(quote.exchange, quote.symbol)
    val tvRatingLabel = when {
        quote.tvRecommendAll >= 0.5 -> "STRONG BUY"
        quote.tvRecommendAll >= 0.1 -> "BUY"
        quote.tvRecommendAll <= -0.5 -> "STRONG SELL"
        quote.tvRecommendAll <= -0.1 -> "SELL"
        else -> "NEUTRAL"
    }
    val tvColor = when {
        quote.tvRecommendAll >= 0.1 -> BullEmerald
        quote.tvRecommendAll <= -0.1 -> BearCoral
        else -> RiskAmber
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = TerminalSurface),
        border = BorderStroke(1.dp, TerminalBorder),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag("market_card_${quote.symbol}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = quote.symbol,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            color = TerminalSurfaceElevated,
                            shape = RoundedCornerShape(5.dp)
                        ) {
                            Text(
                                text = quote.exchange.ifBlank { quote.assetClass.shortBadge },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isIndianStock(quote.exchange, quote.symbol)) BullEmerald else TextMuted,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                        if (quote.assetClass != AssetClass.STOCKS) {
                            Surface(
                                color = AiCyanDim.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(5.dp)
                            ) {
                                Text(
                                    text = quote.assetClass.shortBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AiCyan,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = "${quote.companyName} • ${quote.sector}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "$currency${formatAssetNumber(quote.price, quote.exchange, quote.symbol, withThousands = true)}",
                            style = MonoNumericMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            color = if (isUp) BullEmeraldDim else BearCoralDim,
                            shape = RoundedCornerShape(5.dp)
                        ) {
                            Text(
                                text = String.format(Locale.US, "%+.2f%%", quote.changePct),
                                style = MonoNumericSmall,
                                color = chgColor,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                    IconButton(onClick = onToggleWatchlist) {
                        Icon(
                            imageVector = if (inWatchlist) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = if (inWatchlist) "Remove from Watchlist" else "Add to Watchlist",
                            tint = if (inWatchlist) RiskAmber else TextMuted
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = tvColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, tvColor.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = tvRatingLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = tvColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
                Text(
                    text = "RSI ${quote.tvRsi?.let { String.format(Locale.US, "%.1f", it) } ?: "—"}  •  ADX ${quote.tvAdx?.let { String.format(Locale.US, "%.1f", it) } ?: "—"}",
                    style = MonoNumericSmall,
                    color = TextSecondary
                )
            }

            SentimentBar(
                score = quote.sentimentScore,
                label = quote.sentimentLabel
            )
        }
    }
}

private data class MarketSuggestionItem(
    val quote: TradingViewQuote,
    val isUp: Boolean,
    val badgeText: String,
    val actionHint: String,
    val stopLoss: Double,
    val targetPrice: Double,
    val rankScore: Double
)

private fun buildMarketSuggestions(quotes: List<TradingViewQuote>): List<MarketSuggestionItem> {
    return quotes
        .filter { it.price > 0.0 }
        .map { q ->
            val atr = (q.tvAtr ?: (q.price * 0.02)).coerceAtLeast(q.price * 0.005)
            val rsi = q.tvRsi ?: 50.0
            val adx = q.tvAdx ?: 18.0
            val maBonus = if (q.tvEma20 != null && q.price > q.tvEma20) 0.18 else -0.18
            val rsiBonus = when {
                rsi < 35.0 -> 0.22
                rsi in 48.0..66.0 -> 0.15
                rsi > 74.0 -> -0.25
                else -> 0.0
            }
            val score = q.tvRecommendAll + maBonus + rsiBonus + (if (adx >= 25.0) 0.12 else 0.0)
            val isUp = score >= 0.0
            val badgeText = when {
                score >= 0.45 -> "STRONG UP"
                isUp -> "BUY SETUP"
                score <= -0.45 -> "STRONG DOWN"
                else -> "BEAR RISK"
            }
            val actionHint = when {
                rsi < 35.0 -> "Oversold bounce setup"
                score >= 0.45 -> "Trend + momentum aligned"
                isUp -> "Bullish above EMA20"
                else -> "Protect capital / stay flat"
            }
            val priceFloor = (q.price * 0.0001).coerceAtLeast(1e-7)
            val sl = (q.price - 1.8 * atr).coerceAtLeast(priceFloor)
            val target = if (isUp) q.price + 2.4 * atr else (q.price - 2.0 * atr).coerceAtLeast(priceFloor)
            MarketSuggestionItem(
                quote = q,
                isUp = isUp,
                badgeText = badgeText,
                actionHint = actionHint,
                stopLoss = sl,
                targetPrice = target,
                rankScore = kotlin.math.abs(score) + (if (q.avgVolume10d > 0 && q.volume > q.avgVolume10d) 0.15 else 0.0)
            )
        }
        .sortedByDescending { it.rankScore }
        .take(10)
}

@Composable
private fun MarketSuggestionCard(
    suggestion: MarketSuggestionItem,
    onClick: () -> Unit
) {
    val q = suggestion.quote
    val currency = currencyFor(q.exchange, q.symbol)
    val dirColor = if (suggestion.isUp) BullEmerald else BearCoral
    val dirBg = if (suggestion.isUp) BullEmeraldDim else BearCoralDim

    Card(
        colors = CardDefaults.cardColors(containerColor = TerminalSurfaceElevated),
        border = BorderStroke(1.dp, dirColor.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .width(210.dp)
            .clickable { onClick() }
            .testTag("suggestion_card_${q.symbol}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = q.symbol,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    color = dirBg,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = if (suggestion.isUp) Icons.Filled.ArrowUpward else Icons.Filled.ArrowDownward,
                            contentDescription = null,
                            tint = dirColor,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = suggestion.badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = dirColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            Text(
                text = "$currency${formatAssetNumber(q.price, q.exchange, q.symbol, withThousands = true)}  (${String.format(Locale.US, "%+.2f%%", q.changePct)})",
                style = MonoNumericSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = suggestion.actionHint,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "TGT $currency${formatAssetNumber(suggestion.targetPrice, q.exchange, q.symbol)}",
                    style = MonoNumericSmall,
                    color = dirColor
                )
                Text(
                    text = "SL $currency${formatAssetNumber(suggestion.stopLoss, q.exchange, q.symbol)}",
                    style = MonoNumericSmall,
                    color = BearCoral
                )
            }
        }
    }
}
