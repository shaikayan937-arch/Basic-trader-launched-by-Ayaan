package com.example.data.repository

import com.example.data.AcademyCatalog
import com.example.data.local.AccountEntity
import com.example.data.local.HoldingEntity
import com.example.data.local.TradeRecordEntity
import com.example.data.local.TradingDao
import com.example.data.network.IndianMarketService
import com.example.model.MarketIndex
import com.example.model.MarketNewsItem
import com.example.model.RiskMode
import com.example.model.StockCandle
import com.example.model.StockQuote
import com.example.model.TradeRecordUi
import java.util.Calendar
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class TradeExecutionResult(
    val success: Boolean,
    val message: String
)

class TradingRepository(
    private val dao: TradingDao,
    private val marketService: IndianMarketService
) {
    companion object {
        const val STARTING_BALANCE_USD = 10_000.0
    }

    private val tradeMutex = Mutex()
    private val random = Random(System.currentTimeMillis())
    private var tickCounter = 0

    private val _stocks = MutableStateFlow(createInitialStocks())
    val stocks: StateFlow<List<StockQuote>> = _stocks.asStateFlow()

    private val _indices = MutableStateFlow(
        listOf(
            MarketIndex("^NSEI", "NIFTY 50", 24180.50, 24095.20, isLive = false),
            MarketIndex("^BSESN", "SENSEX", 79642.80, 79380.10, isLive = false)
        )
    )
    val indices: StateFlow<List<MarketIndex>> = _indices.asStateFlow()

    private val _newsFeed = MutableStateFlow(initialNews())
    val newsFeed: StateFlow<List<MarketNewsItem>> = _newsFeed.asStateFlow()

    private val _isFetchingLive = MutableStateFlow(false)
    val isFetchingLive: StateFlow<Boolean> = _isFetchingLive.asStateFlow()

    private val _liveDataStatus = MutableStateFlow("Connecting NSE Live...")
    val liveDataStatus: StateFlow<String> = _liveDataStatus.asStateFlow()

    private val _autoTradeAlerts = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val autoTradeAlerts: SharedFlow<String> = _autoTradeAlerts.asSharedFlow()

    val accountFlow: Flow<AccountEntity> = dao.observeAccount().map {
        it ?: AccountEntity(cashBalanceUsd = STARTING_BALANCE_USD)
    }

    val holdingsFlow: Flow<List<HoldingEntity>> = dao.observeHoldings()

    val tradeHistoryFlow: Flow<List<TradeRecordUi>> = dao.observeTradeHistory().map { list ->
        list.map {
            TradeRecordUi(
                id = it.id,
                symbol = it.symbol,
                actionType = it.actionType,
                shares = it.shares,
                priceUsd = it.priceUsd,
                totalUsd = it.totalUsd,
                leverage = it.leverage,
                pnlUsd = it.pnlUsd,
                note = it.note,
                timestampMs = it.timestampMs
            )
        }
    }

    suspend fun ensureInitialized() {
        if (dao.getAccountOnce() == null) {
            dao.upsertAccount(AccountEntity(cashBalanceUsd = STARTING_BALANCE_USD))
        }
    }

    fun isScheduledMarketOpen(nowMs: Long = System.currentTimeMillis()): Boolean {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val minutesOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val openMinutes = 9 * 60 + 30   // 9:30 AM
        val closeMinutes = 21 * 60 + 30 // 9:30 PM
        return minutesOfDay in openMinutes until closeMinutes
    }

    suspend fun refreshLiveMarketQuotes() {
        _isFetchingLive.value = true
        try {
            val currentList = _stocks.value
            val snapshot = marketService.fetchLiveIndianMarket(currentList.map { it.yahooSymbol })
            val fx = snapshot.usdToInr

            val updatedIndices = mutableListOf<MarketIndex>()
            updatedIndices.add(snapshot.nifty ?: _indices.value[0])
            updatedIndices.add(snapshot.sensex ?: _indices.value[1])
            _indices.value = updatedIndices

            if (snapshot.liveSymbolCount > 0) {
                _stocks.value = currentList.map { existing ->
                    val live = snapshot.stockQuotes[existing.yahooSymbol]
                    if (live != null) {
                        val priceUsd = max(0.50, live.price / fx)
                        val prevCloseUsd = max(0.50, live.previousClose / fx)
                        val highUsd = max(priceUsd, live.dayHigh / fx)
                        val lowUsd = min(priceUsd, max(0.50, live.dayLow / fx))
                        val convertedCandles = if (live.candles.isNotEmpty()) {
                            live.candles.map { c ->
                                StockCandle(
                                    open = max(0.50, c.open / fx),
                                    high = max(0.50, c.high / fx),
                                    low = max(0.50, c.low / fx),
                                    close = max(0.50, c.close / fx),
                                    timestampMs = c.timestampMs
                                )
                            }
                        } else {
                            existing.candles
                        }
                        existing.copy(
                            priceUsd = priceUsd,
                            openPriceUsd = prevCloseUsd,
                            usdToInrRate = fx,
                            dayHighUsd = highUsd,
                            dayLowUsd = lowUsd,
                            candles = convertedCandles,
                            isLiveFromApi = true
                        )
                    } else {
                        existing.copy(usdToInrRate = fx)
                    }
                }
                _liveDataStatus.value = "LIVE NSE (${snapshot.liveSymbolCount}/${currentList.size}) • ₹${String.format("%.1f", fx)}/$"
            } else {
                _liveDataStatus.value = "LIVE STREAM (SIMULATED)"
            }
        } catch (_: Exception) {
            _liveDataStatus.value = "LIVE STREAM (OFFLINE MODE)"
        } finally {
            _isFetchingLive.value = false
        }
    }

    suspend fun simulateMarketTick() {
        val account = dao.getAccountOnce() ?: AccountEntity(cashBalanceUsd = STARTING_BALANCE_USD)
        val isOpen = account.is24x7MarketOpen || isScheduledMarketOpen()
        if (!isOpen) return

        tickCounter++
        val riskMode = if (account.highRiskMode) RiskMode.HIGH_RISK else RiskMode.BALANCED

        var catalystSector: String? = null
        var catalystBias = 0.0
        if (tickCounter % 11 == 0) {
            val event = generateNewsCatalyst()
            catalystSector = event.sectorImpact
            catalystBias = event.impactPercent / 100.0
            _newsFeed.value = (listOf(event) + _newsFeed.value).take(10)
        }

        val currentStocks = _stocks.value
        val nowMs = System.currentTimeMillis()
        var avgMove = 0.0

        val updatedStocks = currentStocks.map { stock ->
            val baseSwing = 0.0085 * stock.betaRisk * riskMode.volatilityMultiplier
            val randomMove = (random.nextDouble() - 0.492) * 2.0 * baseSwing
            val sectorPush = if (stock.sector == catalystSector) catalystBias else 0.0
            val totalPct = (randomMove + sectorPush).coerceIn(-0.075, 0.075)

            val prevPrice = stock.priceUsd
            val nextPrice = max(0.50, prevPrice * (1.0 + totalPct))
            avgMove += totalPct

            val wickExtra = absOrSmall(totalPct) * 0.45
            val newCandle = StockCandle(
                open = prevPrice,
                high = max(prevPrice, nextPrice) * (1.0 + wickExtra),
                low = max(0.45, min(prevPrice, nextPrice) * (1.0 - wickExtra)),
                close = nextPrice,
                timestampMs = nowMs
            )

            val nextCandles = (stock.candles + newCandle).takeLast(32)
            stock.copy(
                priceUsd = nextPrice,
                dayHighUsd = max(stock.dayHighUsd, nextPrice),
                dayLowUsd = min(stock.dayLowUsd, nextPrice),
                candles = nextCandles
            )
        }

        _stocks.value = updatedStocks

        val meanPct = if (updatedStocks.isNotEmpty()) avgMove / updatedStocks.size else 0.0
        _indices.value = _indices.value.map { idx ->
            val drift = meanPct + (random.nextDouble() - 0.5) * 0.0025
            idx.copy(value = max(1000.0, idx.value * (1.0 + drift)))
        }

        checkAutomatedRiskTriggers(updatedStocks)
    }

    private suspend fun checkAutomatedRiskTriggers(latestStocks: List<StockQuote>) {
        tradeMutex.withLock {
            val holdings = dao.getHoldingsOnce()
            if (holdings.isEmpty()) return

            var account = dao.getAccountOnce() ?: return
            val stockMap = latestStocks.associateBy { it.symbol }

            for (holding in holdings) {
                val stock = stockMap[holding.symbol] ?: continue
                val currentPrice = stock.priceUsd
                val pnl = holding.shares * (currentPrice - holding.avgCostUsd)
                val returnOnMarginPct = if (holding.marginUsedUsd > 0.0) {
                    (pnl / holding.marginUsedUsd) * 100.0
                } else 0.0

                val liqPrice = if (holding.leverage > 1) {
                    max(0.01, holding.avgCostUsd * (1.0 - (0.85 / holding.leverage)))
                } else null

                val triggerAction: String? = when {
                    liqPrice != null && currentPrice <= liqPrice -> "LIQUIDATED"
                    holding.stopLossPct != null && returnOnMarginPct <= -holding.stopLossPct -> "STOP_LOSS"
                    holding.takeProfitPct != null && returnOnMarginPct >= holding.takeProfitPct -> "TAKE_PROFIT"
                    else -> null
                }

                if (triggerAction != null) {
                    val returnedCash = if (triggerAction == "LIQUIDATED") {
                        0.0
                    } else {
                        max(0.0, holding.marginUsedUsd + pnl)
                    }
                    account = account.copy(cashBalanceUsd = account.cashBalanceUsd + returnedCash)
                    dao.upsertAccount(account)
                    dao.deleteHoldingBySymbol(holding.symbol)
                    dao.insertTradeRecord(
                        TradeRecordEntity(
                            symbol = holding.symbol,
                            actionType = triggerAction,
                            shares = holding.shares,
                            priceUsd = currentPrice,
                            totalUsd = holding.shares * currentPrice,
                            leverage = holding.leverage,
                            pnlUsd = if (triggerAction == "LIQUIDATED") -holding.marginUsedUsd else pnl,
                            note = when (triggerAction) {
                                "LIQUIDATED" -> "${holding.leverage}x margin wiped out at $${fmt(currentPrice)}"
                                "STOP_LOSS" -> "Auto Stop-Loss hit (${holding.stopLossPct?.toInt()}%)"
                                else -> "Target Take-Profit hit (+${holding.takeProfitPct?.toInt()}%)"
                            },
                            timestampMs = System.currentTimeMillis()
                        )
                    )
                    val alertMsg = when (triggerAction) {
                        "LIQUIDATED" -> "LIQUIDATED: ${holding.symbol} (${holding.leverage}x) hit margin call!"
                        "STOP_LOSS" -> "Stop-Loss triggered on ${holding.symbol} (${formatSignedUsd(pnl)})"
                        else -> "Take-Profit hit on ${holding.symbol} (${formatSignedUsd(pnl)})!"
                    }
                    _autoTradeAlerts.tryEmit(alertMsg)
                }
            }
        }
    }

    suspend fun executeBuy(
        symbol: String,
        marginAmountUsd: Double,
        leverage: Int,
        stopLossPct: Double?,
        takeProfitPct: Double?
    ): TradeExecutionResult = tradeMutex.withLock {
        val account = dao.getAccountOnce() ?: AccountEntity(cashBalanceUsd = STARTING_BALANCE_USD)
        val isOpen = account.is24x7MarketOpen || isScheduledMarketOpen()
        if (!isOpen) {
            return TradeExecutionResult(
                false,
                "Market closed (Regular: 9:30 AM – 9:30 PM). Turn ON 24/7 Open Market to trade anytime!"
            )
        }
        val stock = _stocks.value.firstOrNull { it.symbol == symbol }
            ?: return TradeExecutionResult(false, "Stock not found.")

        if (marginAmountUsd <= 0.0 || marginAmountUsd > account.cashBalanceUsd + 0.01) {
            return TradeExecutionResult(false, "Insufficient fake cash balance.")
        }

        val actualMargin = min(marginAmountUsd, account.cashBalanceUsd)
        val safeLeverage = leverage.coerceIn(1, 5)
        val notionalUsd = actualMargin * safeLeverage
        val sharesBought = notionalUsd / stock.priceUsd

        val existing = dao.getHoldingBySymbol(symbol)
        val updatedHolding = if (existing != null) {
            val totalShares = existing.shares + sharesBought
            val totalMargin = existing.marginUsedUsd + actualMargin
            val totalNotional = (existing.shares * existing.avgCostUsd) + notionalUsd
            val blendedAvgCost = totalNotional / totalShares
            val effectiveLev = (totalNotional / totalMargin).roundToInt().coerceIn(1, 5)
            HoldingEntity(
                symbol = symbol,
                shares = totalShares,
                avgCostUsd = blendedAvgCost,
                leverage = effectiveLev,
                marginUsedUsd = totalMargin,
                stopLossPct = stopLossPct ?: existing.stopLossPct,
                takeProfitPct = takeProfitPct ?: existing.takeProfitPct
            )
        } else {
            HoldingEntity(
                symbol = symbol,
                shares = sharesBought,
                avgCostUsd = stock.priceUsd,
                leverage = safeLeverage,
                marginUsedUsd = actualMargin,
                stopLossPct = stopLossPct,
                takeProfitPct = takeProfitPct
            )
        }

        dao.upsertAccount(
            account.copy(
                cashBalanceUsd = max(0.0, account.cashBalanceUsd - actualMargin),
                xp = account.xp + 15
            )
        )
        dao.upsertHolding(updatedHolding)
        dao.insertTradeRecord(
            TradeRecordEntity(
                symbol = symbol,
                actionType = "BUY",
                shares = sharesBought,
                priceUsd = stock.priceUsd,
                totalUsd = notionalUsd,
                leverage = safeLeverage,
                pnlUsd = 0.0,
                note = buildString {
                    append("${safeLeverage}x Margin $${fmt(actualMargin)}")
                    if (stopLossPct != null) append(" • SL -${stopLossPct.toInt()}%")
                    if (takeProfitPct != null) append(" • TP +${takeProfitPct.toInt()}%")
                },
                timestampMs = System.currentTimeMillis()
            )
        )

        TradeExecutionResult(
            true,
            "Bought ${String.format("%.2f", sharesBought)} $symbol (${safeLeverage}x) at $${fmt(stock.priceUsd)}"
        )
    }

    suspend fun executeSell(
        symbol: String,
        dollarAmountUsd: Double,
        sellAll: Boolean = false
    ): TradeExecutionResult = tradeMutex.withLock {
        val account = dao.getAccountOnce() ?: AccountEntity(cashBalanceUsd = STARTING_BALANCE_USD)
        val isOpen = account.is24x7MarketOpen || isScheduledMarketOpen()
        if (!isOpen) {
            return TradeExecutionResult(
                false,
                "Market closed (Regular: 9:30 AM – 9:30 PM). Turn ON 24/7 Open Market to trade anytime!"
            )
        }

        val holding = dao.getHoldingBySymbol(symbol)
            ?: return TradeExecutionResult(false, "You do not own $symbol.")
        val stock = _stocks.value.firstOrNull { it.symbol == symbol }
            ?: return TradeExecutionResult(false, "Stock not found.")

        val currentPositionValue = holding.shares * stock.priceUsd
        val fraction = if (sellAll) {
            1.0
        } else {
            if (dollarAmountUsd <= 0.0) return TradeExecutionResult(false, "Enter a valid USD amount.")
            (dollarAmountUsd / currentPositionValue).coerceAtMost(1.0)
        }

        val sharesSold = holding.shares * fraction
        val marginReleased = holding.marginUsedUsd * fraction
        val pnl = sharesSold * (stock.priceUsd - holding.avgCostUsd)
        val cashReturned = max(0.0, marginReleased + pnl)

        val remainingShares = holding.shares - sharesSold
        if (remainingShares < 0.0005 || sellAll || fraction >= 0.999) {
            dao.deleteHoldingBySymbol(symbol)
        } else {
            dao.upsertHolding(
                holding.copy(
                    shares = remainingShares,
                    marginUsedUsd = max(0.0, holding.marginUsedUsd - marginReleased)
                )
            )
        }

        dao.upsertAccount(
            account.copy(
                cashBalanceUsd = account.cashBalanceUsd + cashReturned,
                xp = account.xp + if (pnl > 0) 25 else 10
            )
        )
        dao.insertTradeRecord(
            TradeRecordEntity(
                symbol = symbol,
                actionType = "SELL",
                shares = sharesSold,
                priceUsd = stock.priceUsd,
                totalUsd = sharesSold * stock.priceUsd,
                leverage = holding.leverage,
                pnlUsd = pnl,
                note = "Closed ${if (sellAll) "100%" else "${(fraction * 100).roundToInt()}%"} • ${holding.leverage}x",
                timestampMs = System.currentTimeMillis()
            )
        )

        TradeExecutionResult(
            true,
            "Sold ${String.format("%.2f", sharesSold)} $symbol • P&L: ${formatSignedUsd(pnl)}"
        )
    }

    suspend fun toggle24x7Market(enabled: Boolean) {
        val current = dao.getAccountOnce() ?: AccountEntity(cashBalanceUsd = STARTING_BALANCE_USD)
        dao.upsertAccount(current.copy(is24x7MarketOpen = enabled))
    }

    suspend fun toggleHighRiskMode(enabled: Boolean) {
        val current = dao.getAccountOnce() ?: AccountEntity(cashBalanceUsd = STARTING_BALANCE_USD)
        dao.upsertAccount(current.copy(highRiskMode = enabled))
    }

    suspend fun markLessonCompleted(lessonId: String, xpReward: Int) {
        val current = dao.getAccountOnce() ?: AccountEntity(cashBalanceUsd = STARTING_BALANCE_USD)
        val existing = current.completedLessonsCsv.split(",").filter { it.isNotBlank() }.toMutableSet()
        if (existing.add(lessonId)) {
            dao.upsertAccount(
                current.copy(
                    completedLessonsCsv = existing.joinToString(","),
                    xp = current.xp + xpReward
                )
            )
        }
    }

    suspend fun claimQuizReward(questionId: String): TradeExecutionResult {
        val question = AcademyCatalog.quizQuestions.firstOrNull { it.id == questionId }
            ?: return TradeExecutionResult(false, "Question not found.")
        val current = dao.getAccountOnce() ?: AccountEntity(cashBalanceUsd = STARTING_BALANCE_USD)
        val claimed = current.claimedQuizIdsCsv.split(",").filter { it.isNotBlank() }.toMutableSet()
        if (!claimed.add(questionId)) {
            return TradeExecutionResult(true, "Correct! Bonus already claimed for this question.")
        }

        dao.upsertAccount(
            current.copy(
                cashBalanceUsd = current.cashBalanceUsd + question.cashRewardUsd,
                xp = current.xp + question.xpReward,
                claimedQuizIdsCsv = claimed.joinToString(",")
            )
        )
        dao.insertTradeRecord(
            TradeRecordEntity(
                symbol = "ACADEMY",
                actionType = "QUIZ_BONUS",
                shares = 1.0,
                priceUsd = question.cashRewardUsd,
                totalUsd = question.cashRewardUsd,
                leverage = 1,
                pnlUsd = question.cashRewardUsd,
                note = "Quiz reward (+$${question.cashRewardUsd.toInt()} Fake USD)",
                timestampMs = System.currentTimeMillis()
            )
        )
        return TradeExecutionResult(
            true,
            "Correct! +$${question.cashRewardUsd.toInt()} Fake USD & +${question.xpReward} XP added!"
        )
    }

    suspend fun resetWallet(): TradeExecutionResult = tradeMutex.withLock {
        val current = dao.getAccountOnce() ?: AccountEntity(cashBalanceUsd = STARTING_BALANCE_USD)
        dao.upsertAccount(
            current.copy(
                cashBalanceUsd = STARTING_BALANCE_USD
            )
        )
        dao.clearAllHoldings()
        dao.clearTradeHistory()
        TradeExecutionResult(true, "Paper wallet reset to $10,000.00 Fake USD!")
    }

    private fun absOrSmall(v: Double): Double = kotlin.math.abs(v).coerceAtLeast(0.002)

    private fun fmt(v: Double): String = String.format("%.2f", v)

    private fun formatSignedUsd(v: Double): String {
        val sign = if (v >= 0) "+" else "-"
        return "$sign$${String.format("%.2f", kotlin.math.abs(v))}"
    }

    private fun generateNewsCatalyst(): MarketNewsItem {
        val templates = listOf(
            Triple("RBI liquidity boost sparks rally across Indian Bank stocks", "Banking", 2.4),
            Triple("Global crude oil spike triggers sharp swings in Energy & Auto", "Energy", -2.2),
            Triple("US cloud deal wins lift Indian IT blue-chips higher", "IT", 2.6),
            Triple("Festive auto sales beat forecasts — Auto sector surges", "Auto", 2.8),
            Triple("USFDA inspection clearance lifts Indian Pharma exporters", "Pharma", 2.3),
            Triple("Rural demand slowdown weighs slightly on FMCG margins", "FMCG", -1.8),
            Triple("5G tariff hike buzz fuels Telecom buying momentum", "Telecom", 2.5),
            Triple("Profit booking hits high-beta Banking & NBFC counters", "Banking", -2.3)
        )
        val picked = templates[random.nextInt(templates.size)]
        return MarketNewsItem(
            id = UUID.randomUUID().toString(),
            headline = picked.first,
            sectorImpact = picked.second,
            impactPercent = picked.third,
            timestampMs = System.currentTimeMillis()
        )
    }

    private fun initialNews(): List<MarketNewsItem> = listOf(
        MarketNewsItem(
            id = "init_1",
            headline = "NSE & BSE active in 24/7 Practice Mode • High Risk Volatility ON",
            sectorImpact = "All",
            impactPercent = 1.5,
            timestampMs = System.currentTimeMillis()
        )
    )

    private fun createInitialStocks(): List<StockQuote> {
        val fx = 84.50
        val seeds = listOf(
            StockSeed("RELIANCE", "RELIANCE.NS", "Reliance Industries", "Energy", 15.20, 1.18, 27.4, "₹17.3L Cr"),
            StockSeed("TCS", "TCS.NS", "Tata Consultancy Services", "IT", 48.50, 0.95, 31.2, "₹15.1L Cr"),
            StockSeed("HDFCBANK", "HDFCBANK.NS", "HDFC Bank Ltd", "Banking", 20.40, 1.12, 19.6, "₹13.2L Cr"),
            StockSeed("INFY", "INFY.NS", "Infosys Ltd", "IT", 22.10, 1.15, 28.5, "₹7.8L Cr"),
            StockSeed("ICICIBANK", "ICICIBANK.NS", "ICICI Bank Ltd", "Banking", 15.10, 1.22, 18.9, "₹9.0L Cr"),
            StockSeed("SBIN", "SBIN.NS", "State Bank of India", "Banking", 9.60, 1.40, 11.4, "₹7.3L Cr"),
            StockSeed("BHARTIARTL", "BHARTIARTL.NS", "Bharti Airtel Ltd", "Telecom", 18.90, 1.08, 52.1, "₹9.2L Cr"),
            StockSeed("TATAMOTORS", "TATAMOTORS.NS", "Tata Motors Ltd", "Auto", 10.85, 1.60, 12.8, "₹3.4L Cr"),
            StockSeed("ITC", "ITC.NS", "ITC Limited", "FMCG", 5.75, 0.78, 28.1, "₹5.9L Cr"),
            StockSeed("LT", "LT.NS", "Larsen & Toubro", "Energy", 42.30, 1.28, 36.2, "₹4.9L Cr"),
            StockSeed("WIPRO", "WIPRO.NS", "Wipro Ltd", "IT", 6.80, 1.25, 24.7, "₹3.0L Cr"),
            StockSeed("SUNPHARMA", "SUNPHARMA.NS", "Sun Pharma Ind.", "Pharma", 22.60, 0.92, 38.4, "₹4.5L Cr"),
            StockSeed("MARUTI", "MARUTI.NS", "Maruti Suzuki India", "Auto", 145.00, 1.14, 26.8, "₹3.8L Cr"),
            StockSeed("TITAN", "TITAN.NS", "Titan Company Ltd", "FMCG", 40.20, 1.20, 78.5, "₹3.0L Cr"),
            StockSeed("BAJFINANCE", "BAJFINANCE.NS", "Bajaj Finance Ltd", "Banking", 84.50, 1.52, 31.5, "₹4.4L Cr"),
            StockSeed("ADANIENT", "ADANIENT.NS", "Adani Enterprises", "Energy", 29.40, 1.88, 64.2, "₹2.9L Cr")
        )

        val now = System.currentTimeMillis()
        return seeds.map { seed ->
            val candles = mutableListOf<StockCandle>()
            var p = seed.baseUsd * 0.985
            for (i in 0 until 20) {
                val move = (random.nextDouble() - 0.47) * 0.014 * seed.beta
                val next = max(0.50, p * (1.0 + move))
                candles.add(
                    StockCandle(
                        open = p,
                        high = max(p, next) * 1.004,
                        low = max(0.45, min(p, next) * 0.996),
                        close = next,
                        timestampMs = now - ((20 - i) * 60_000L)
                    )
                )
                p = next
            }
            StockQuote(
                symbol = seed.symbol,
                yahooSymbol = seed.yahooSymbol,
                name = seed.name,
                sector = seed.sector,
                priceUsd = p,
                openPriceUsd = seed.baseUsd * 0.985,
                usdToInrRate = fx,
                betaRisk = seed.beta,
                peRatio = seed.pe,
                marketCapLabel = seed.cap,
                dayHighUsd = candles.maxOf { it.high },
                dayLowUsd = candles.minOf { it.low },
                candles = candles,
                isLiveFromApi = false
            )
        }
    }

    private data class StockSeed(
        val symbol: String,
        val yahooSymbol: String,
        val name: String,
        val sector: String,
        val baseUsd: Double,
        val beta: Double,
        val pe: Double,
        val cap: String
    )
}
