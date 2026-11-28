package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.AccountEntity
import com.example.data.repository.TradingRepository
import com.example.model.HoldingUi
import com.example.model.MarketIndex
import com.example.model.MarketNewsItem
import com.example.model.RiskMode
import com.example.model.SortMode
import com.example.model.StockQuote
import com.example.model.TradeRecordUi
import com.example.model.TraderRank
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class TradingUiState(
    val cashBalanceUsd: Double = TradingRepository.STARTING_BALANCE_USD,
    val totalHoldingsMarketValueUsd: Double = 0.0,
    val totalMarginLockedUsd: Double = 0.0,
    val totalUnrealizedPnlUsd: Double = 0.0,
    val totalAccountEquityUsd: Double = TradingRepository.STARTING_BALANCE_USD,
    val totalPnlFromStartUsd: Double = 0.0,
    val is24x7MarketOpen: Boolean = true,
    val isScheduledMarketOpen: Boolean = true,
    val isMarketOpenNow: Boolean = true,
    val riskMode: RiskMode = RiskMode.HIGH_RISK,
    val xp: Int = 0,
    val traderRank: TraderRank = TraderRank.ROOKIE,
    val completedLessonIds: Set<String> = emptySet(),
    val claimedQuizIds: Set<String> = emptySet(),
    val indices: List<MarketIndex> = emptyList(),
    val allStocks: List<StockQuote> = emptyList(),
    val filteredStocks: List<StockQuote> = emptyList(),
    val holdings: List<HoldingUi> = emptyList(),
    val tradeHistory: List<TradeRecordUi> = emptyList(),
    val latestNews: MarketNewsItem? = null,
    val searchQuery: String = "",
    val selectedSector: String = "All",
    val sortMode: SortMode = SortMode.DEFAULT,
    val liveDataStatus: String = "Connecting NSE Live...",
    val isFetchingLive: Boolean = false
)

class TradingViewModel(
    private val repository: TradingRepository
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val selectedSector = MutableStateFlow("All")
    private val sortMode = MutableStateFlow(SortMode.DEFAULT)

    private val _selectedTradeStockSymbol = MutableStateFlow<String?>(null)
    val selectedTradeStockSymbol: StateFlow<String?> = _selectedTradeStockSymbol

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private val marketMetaFlow = combine(
        repository.stocks,
        repository.indices,
        repository.newsFeed,
        repository.liveDataStatus,
        repository.isFetchingLive
    ) { stocks, indices, news, liveStatus, fetching ->
        MarketMeta(stocks, indices, news, liveStatus, fetching)
    }

    private val filterFlow = combine(
        searchQuery,
        selectedSector,
        sortMode
    ) { query, sector, sort ->
        FilterParams(query, sector, sort)
    }

    val uiState: StateFlow<TradingUiState> = combine(
        repository.accountFlow,
        repository.holdingsFlow,
        repository.tradeHistoryFlow,
        marketMetaFlow,
        filterFlow
    ) { account, holdingEntities, history, marketMeta, filters ->
        buildUiState(account, holdingEntities, history, marketMeta, filters)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TradingUiState()
    )

    init {
        viewModelScope.launch {
            repository.ensureInitialized()
            repository.refreshLiveMarketQuotes()
        }

        // Live 2-second streaming market ticker
        viewModelScope.launch {
            while (isActive) {
                delay(2_000L)
                repository.simulateMarketTick()
            }
        }

        // Periodic live NSE quote refresh every 60 seconds
        viewModelScope.launch {
            while (isActive) {
                delay(60_000L)
                repository.refreshLiveMarketQuotes()
            }
        }

        // Forward auto Stop-Loss / Take-Profit / Liquidation alerts
        viewModelScope.launch {
            repository.autoTradeAlerts.collect { alert ->
                _snackbarEvents.tryEmit(alert)
            }
        }
    }

    private fun buildUiState(
        account: AccountEntity,
        holdingEntities: List<com.example.data.local.HoldingEntity>,
        history: List<TradeRecordUi>,
        marketMeta: MarketMeta,
        filters: FilterParams
    ): TradingUiState {
        val stockMap = marketMeta.stocks.associateBy { it.symbol }

        val holdingsUi = holdingEntities.mapNotNull { entity ->
            val stock = stockMap[entity.symbol] ?: return@mapNotNull null
            HoldingUi(
                symbol = entity.symbol,
                name = stock.name,
                sector = stock.sector,
                shares = entity.shares,
                avgCostUsd = entity.avgCostUsd,
                leverage = entity.leverage,
                marginUsedUsd = entity.marginUsedUsd,
                stopLossPct = entity.stopLossPct,
                takeProfitPct = entity.takeProfitPct,
                currentPriceUsd = stock.priceUsd
            )
        }

        val totalMargin = holdingsUi.sumOf { it.marginUsedUsd }
        val totalNotional = holdingsUi.sumOf { it.positionValueUsd }
        val totalUnrealizedPnl = holdingsUi.sumOf { it.unrealizedPnlUsd }
        val totalEquity = account.cashBalanceUsd + totalMargin + totalUnrealizedPnl
        val totalPnlFromStart = totalEquity - TradingRepository.STARTING_BALANCE_USD

        val q = filters.query.trim().lowercase()
        val filtered = marketMeta.stocks
            .filter { stock ->
                val sectorMatch = filters.sector == "All" || stock.sector.equals(filters.sector, ignoreCase = true)
                val queryMatch = q.isEmpty() ||
                    stock.symbol.lowercase().contains(q) ||
                    stock.name.lowercase().contains(q) ||
                    stock.sector.lowercase().contains(q)
                sectorMatch && queryMatch
            }
            .let { list ->
                when (filters.sort) {
                    SortMode.DEFAULT -> list
                    SortMode.TOP_GAINERS -> list.sortedByDescending { it.changePercent }
                    SortMode.TOP_LOSERS -> list.sortedBy { it.changePercent }
                    SortMode.MOST_VOLATILE -> list.sortedByDescending { it.betaRisk }
                }
            }

        val scheduledOpen = repository.isScheduledMarketOpen()
        val openNow = account.is24x7MarketOpen || scheduledOpen

        return TradingUiState(
            cashBalanceUsd = account.cashBalanceUsd,
            totalHoldingsMarketValueUsd = totalNotional,
            totalMarginLockedUsd = totalMargin,
            totalUnrealizedPnlUsd = totalUnrealizedPnl,
            totalAccountEquityUsd = totalEquity,
            totalPnlFromStartUsd = totalPnlFromStart,
            is24x7MarketOpen = account.is24x7MarketOpen,
            isScheduledMarketOpen = scheduledOpen,
            isMarketOpenNow = openNow,
            riskMode = if (account.highRiskMode) RiskMode.HIGH_RISK else RiskMode.BALANCED,
            xp = account.xp,
            traderRank = TraderRank.fromXp(account.xp),
            completedLessonIds = account.completedLessonsCsv.split(",").filter { it.isNotBlank() }.toSet(),
            claimedQuizIds = account.claimedQuizIdsCsv.split(",").filter { it.isNotBlank() }.toSet(),
            indices = marketMeta.indices,
            allStocks = marketMeta.stocks,
            filteredStocks = filtered,
            holdings = holdingsUi,
            tradeHistory = history,
            latestNews = marketMeta.news.firstOrNull(),
            searchQuery = filters.query,
            selectedSector = filters.sector,
            sortMode = filters.sort,
            liveDataStatus = marketMeta.liveStatus,
            isFetchingLive = marketMeta.fetching
        )
    }

    fun onSearchQueryChanged(query: String) {
        searchQuery.value = query
    }

    fun onSectorSelected(sector: String) {
        selectedSector.value = sector
    }

    fun onSortSelected(mode: SortMode) {
        sortMode.value = mode
    }

    fun openTradeSheet(symbol: String) {
        _selectedTradeStockSymbol.value = symbol
    }

    fun closeTradeSheet() {
        _selectedTradeStockSymbol.value = null
    }

    fun refreshLiveMarket() {
        viewModelScope.launch {
            repository.refreshLiveMarketQuotes()
            _snackbarEvents.tryEmit("Live Indian market data refreshed")
        }
    }

    fun toggle24x7Market(enabled: Boolean) {
        viewModelScope.launch {
            repository.toggle24x7Market(enabled)
            _snackbarEvents.tryEmit(
                if (enabled) "24/7 Open Market enabled" else "Switched to 9:30 AM – 9:30 PM schedule"
            )
        }
    }

    fun toggleRiskMode(highRisk: Boolean) {
        viewModelScope.launch {
            repository.toggleHighRiskMode(highRisk)
            _snackbarEvents.tryEmit(
                if (highRisk) "High Risk 2.5x Volatility enabled!" else "Balanced Volatility mode enabled"
            )
        }
    }

    fun buyStock(
        symbol: String,
        marginUsd: Double,
        leverage: Int,
        stopLossPct: Double?,
        takeProfitPct: Double?
    ) {
        viewModelScope.launch {
            val result = repository.executeBuy(symbol, marginUsd, leverage, stopLossPct, takeProfitPct)
            _snackbarEvents.tryEmit(result.message)
        }
    }

    fun sellStock(symbol: String, dollarAmountUsd: Double, sellAll: Boolean = false) {
        viewModelScope.launch {
            val result = repository.executeSell(symbol, dollarAmountUsd, sellAll)
            _snackbarEvents.tryEmit(result.message)
        }
    }

    fun markLessonCompleted(lessonId: String, xpReward: Int) {
        viewModelScope.launch {
            repository.markLessonCompleted(lessonId, xpReward)
            _snackbarEvents.tryEmit("Lesson completed! +$xpReward XP earned")
        }
    }

    fun claimQuizReward(questionId: String) {
        viewModelScope.launch {
            val result = repository.claimQuizReward(questionId)
            _snackbarEvents.tryEmit(result.message)
        }
    }

    fun resetWallet() {
        viewModelScope.launch {
            val result = repository.resetWallet()
            _snackbarEvents.tryEmit(result.message)
        }
    }

    private data class MarketMeta(
        val stocks: List<StockQuote>,
        val indices: List<MarketIndex>,
        val news: List<MarketNewsItem>,
        val liveStatus: String,
        val fetching: Boolean
    )

    private data class FilterParams(
        val query: String,
        val sector: String,
        val sort: SortMode
    )

    class Factory(private val repository: TradingRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TradingViewModel(repository) as T
        }
    }
}
