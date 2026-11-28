package com.example.data.repository

import com.example.data.AcademyCatalog
import com.example.data.network.IndianMarketService
import com.example.data.remote.HoldingDoc
import com.example.data.remote.OperationType
import com.example.data.remote.TradeRecordDoc
import com.example.data.remote.UserAccountDoc
import com.example.data.remote.handleFirestoreError
import com.example.model.MarketIndex
import com.example.model.MarketNewsItem
import com.example.model.RiskMode
import com.example.model.StockCandle
import com.example.model.StockQuote
import com.example.model.TradeRecordUi
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import java.util.Calendar
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

data class TradeExecutionResult(
    val success: Boolean,
    val message: String
)

class TradingRepository(
    private val db: FirebaseFirestore,
    private val marketService: IndianMarketService,
    private val auth: FirebaseAuth = Firebase.auth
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

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeAccount(userId: String): Flow<UserAccountDoc> {
        val path = "users/$userId"
        return db.collection("users").document(userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObject(
                    UserAccountDoc::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: UserAccountDoc(userId = userId, cashBalanceUsd = STARTING_BALANCE_USD)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                    handleFirestoreError(exceptionToLog, OperationType.GET, path)
                }
                throw error
            }
    }

    fun observeHoldings(userId: String): Flow<List<HoldingDoc>> {
        val path = "users/$userId/holdings"
        return db.collection("users").document(userId).collection("holdings")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    HoldingDoc::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                    handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                }
                throw error
            }
    }

    fun observeTradeHistory(userId: String): Flow<List<TradeRecordUi>> {
        val path = "users/$userId/trades"
        return db.collection("users").document(userId).collection("trades")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(100)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    TradeRecordDoc::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).map { doc ->
                    TradeRecordUi(
                        id = doc.id,
                        symbol = doc.symbol,
                        actionType = doc.actionType,
                        shares = doc.shares,
                        priceUsd = doc.priceUsd,
                        totalUsd = doc.totalUsd,
                        leverage = doc.leverage.toInt().coerceIn(1, 5),
                        pnlUsd = doc.pnlUsd,
                        note = doc.note,
                        timestampMs = doc.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                    )
                }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                    handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                }
                throw error
            }
    }

    suspend fun ensureAccountInitialized(userId: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val userRef = db.collection("users").document(uid)
            val existing = userRef.get().await()
            if (!existing.exists()) {
                val rawName = auth.currentUser?.displayName?.trim().orEmpty()
                val safeName = if (rawName.isBlank()) "Trader" else rawName.take(80)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "cashBalanceUsd" to STARTING_BALANCE_USD,
                    "openMarket24x7" to true,
                    "highRiskMode" to true,
                    "xp" to 0L,
                    "completedLessonIds" to emptyList<String>(),
                    "claimedQuizIds" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                userRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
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
                _liveDataStatus.value =
                    "LIVE NSE (${snapshot.liveSymbolCount}/${currentList.size}) • ₹${String.format("%.1f", fx)}/$"
            } else {
                _liveDataStatus.value = "LIVE STREAM (SIMULATED)"
            }
        } catch (_: Exception) {
            _liveDataStatus.value = "LIVE STREAM (OFFLINE MODE)"
        } finally {
            _isFetchingLive.value = false
        }
    }

    suspend fun simulateMarketTick(userId: String) {
        if (auth.currentUser?.uid != userId) return
        val account = getAccountSnapshot(userId) ?: return
        val isOpen = account.openMarket24x7 || isScheduledMarketOpen()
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

            val wickExtra = abs(totalPct).coerceAtLeast(0.002) * 0.45
            val newCandle = StockCandle(
                open = prevPrice,
                high = max(prevPrice, nextPrice) * (1.0 + wickExtra),
                low = max(0.45, min(prevPrice, nextPrice) * (1.0 - wickExtra)),
                close = nextPrice,
                timestampMs = nowMs
            )

            stock.copy(
                priceUsd = nextPrice,
                dayHighUsd = max(stock.dayHighUsd, nextPrice),
                dayLowUsd = min(stock.dayLowUsd, nextPrice),
                candles = (stock.candles + newCandle).takeLast(32)
            )
        }

        _stocks.value = updatedStocks

        val meanPct = if (updatedStocks.isNotEmpty()) avgMove / updatedStocks.size else 0.0
        _indices.value = _indices.value.map { idx ->
            val drift = meanPct + (random.nextDouble() - 0.5) * 0.0025
            idx.copy(value = max(1000.0, idx.value * (1.0 + drift)))
        }

        checkAutomatedRiskTriggers(userId, updatedStocks)
    }

    private suspend fun getAccountSnapshot(userId: String): UserAccountDoc? {
        return try {
            db.collection("users").document(userId).get().await()
                .toObject(UserAccountDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "users/$userId")
            null
        }
    }

    private suspend fun checkAutomatedRiskTriggers(userId: String, latestStocks: List<StockQuote>) {
        tradeMutex.withLock {
            if (auth.currentUser?.uid != userId) return
            val holdingsPath = "users/$userId/holdings"
            val holdings = try {
                db.collection("users").document(userId).collection("holdings")
                    .get().await()
                    .toObjects(HoldingDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.LIST, holdingsPath)
                return
            }

            if (holdings.isEmpty()) return
            var account = getAccountSnapshot(userId) ?: return
            val stockMap = latestStocks.associateBy { it.symbol }

            for (holding in holdings) {
                val stock = stockMap[holding.symbol] ?: continue
                val currentPrice = stock.priceUsd
                val lev = holding.leverage.toInt().coerceIn(1, 5)
                val pnl = holding.shares * (currentPrice - holding.avgCostUsd)
                val returnOnMarginPct = if (holding.marginUsedUsd > 0.0) {
                    (pnl / holding.marginUsedUsd) * 100.0
                } else 0.0

                val liqPrice = if (lev > 1) {
                    max(0.01, holding.avgCostUsd * (1.0 - (0.85 / lev)))
                } else null

                val triggerAction: String? = when {
                    liqPrice != null && currentPrice <= liqPrice -> "LIQUIDATED"
                    holding.stopLossPct != null && returnOnMarginPct <= -holding.stopLossPct -> "STOP_LOSS"
                    holding.takeProfitPct != null && returnOnMarginPct >= holding.takeProfitPct -> "TAKE_PROFIT"
                    else -> null
                }

                if (triggerAction != null) {
                    val returnedCash = if (triggerAction == "LIQUIDATED") 0.0 else max(0.0, holding.marginUsedUsd + pnl)
                    val newCash = (account.cashBalanceUsd + returnedCash).coerceIn(0.0, 100_000_000.0)
                    val noteText = when (triggerAction) {
                        "LIQUIDATED" -> "${lev}x margin wiped out at $${fmt(currentPrice)}"
                        "STOP_LOSS" -> "Auto Stop-Loss hit (${holding.stopLossPct?.toInt()}%)"
                        else -> "Target Take-Profit hit (+${holding.takeProfitPct?.toInt()}%)"
                    }.take(200)

                    try {
                        val batch = db.batch()
                        val userRef = db.collection("users").document(userId)
                        val holdingRef = userRef.collection("holdings").document(holding.symbol)
                        val tradeRef = userRef.collection("trades").document()

                        batch.update(
                            userRef,
                            mapOf(
                                "cashBalanceUsd" to newCash,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        batch.delete(holdingRef)
                        batch.set(
                            tradeRef,
                            mapOf(
                                "userId" to userId,
                                "symbol" to holding.symbol,
                                "actionType" to triggerAction,
                                "shares" to holding.shares,
                                "priceUsd" to currentPrice,
                                "totalUsd" to (holding.shares * currentPrice),
                                "leverage" to lev.toLong(),
                                "pnlUsd" to (if (triggerAction == "LIQUIDATED") -holding.marginUsedUsd else pnl),
                                "note" to noteText,
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                        batch.commit().await()
                        account = account.copy(cashBalanceUsd = newCash)

                        val alertMsg = when (triggerAction) {
                            "LIQUIDATED" -> "LIQUIDATED: ${holding.symbol} (${lev}x) hit margin call!"
                            "STOP_LOSS" -> "Stop-Loss triggered on ${holding.symbol} (${formatSignedUsd(pnl)})"
                            else -> "Take-Profit hit on ${holding.symbol} (${formatSignedUsd(pnl)})!"
                        }
                        _autoTradeAlerts.tryEmit(alertMsg)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        handleFirestoreError(e, OperationType.WRITE, "users/$userId")
                    }
                }
            }
        }
    }

    suspend fun executeBuy(
        userId: String,
        symbol: String,
        marginAmountUsd: Double,
        leverage: Int,
        stopLossPct: Double?,
        takeProfitPct: Double?
    ): Result<TradeExecutionResult> = tradeMutex.withLock {
        val docPath = "users/$userId/holdings/$symbol"
        try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            require(symbol.isNotBlank() && symbol.length <= 20) { "Invalid symbol." }

            val account = getAccountSnapshot(uid)
                ?: return Result.success(TradeExecutionResult(false, "Account is still loading."))
            val isOpen = account.openMarket24x7 || isScheduledMarketOpen()
            if (!isOpen) {
                return Result.success(
                    TradeExecutionResult(
                        false,
                        "Market closed (Regular: 9:30 AM – 9:30 PM). Turn ON 24/7 Open Market to trade anytime!"
                    )
                )
            }
            val stock = _stocks.value.firstOrNull { it.symbol == symbol }
                ?: return Result.success(TradeExecutionResult(false, "Stock not found."))

            if (marginAmountUsd <= 0.0 || marginAmountUsd > account.cashBalanceUsd + 0.01) {
                return Result.success(TradeExecutionResult(false, "Insufficient fake cash balance."))
            }

            val actualMargin = min(marginAmountUsd, account.cashBalanceUsd)
            if (actualMargin <= 0.0) {
                return Result.success(TradeExecutionResult(false, "Invalid trade amount."))
            }
            val safeLeverage = leverage.coerceIn(1, 5)
            val notionalUsd = actualMargin * safeLeverage
            val sharesBought = notionalUsd / stock.priceUsd

            val userRef = db.collection("users").document(uid)
            val holdingRef = userRef.collection("holdings").document(symbol)
            val tradeRef = userRef.collection("trades").document()

            val existing = holdingRef.get().await()
                .toObject(HoldingDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

            val batch = db.batch()
            val newCash = max(0.0, account.cashBalanceUsd - actualMargin)
            batch.update(
                userRef,
                mapOf(
                    "cashBalanceUsd" to newCash,
                    "xp" to (account.xp + 15L).coerceAtMost(1_000_000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            if (existing != null) {
                val totalShares = existing.shares + sharesBought
                val totalMargin = existing.marginUsedUsd + actualMargin
                val totalNotional = (existing.shares * existing.avgCostUsd) + notionalUsd
                val blendedAvgCost = totalNotional / totalShares
                val effectiveLev = (totalNotional / totalMargin).roundToInt().coerceIn(1, 5)
                val finalSl = stopLossPct ?: existing.stopLossPct
                val finalTp = takeProfitPct ?: existing.takeProfitPct

                val updateMap = mutableMapOf<String, Any?>(
                    "shares" to totalShares,
                    "avgCostUsd" to blendedAvgCost,
                    "leverage" to effectiveLev.toLong(),
                    "marginUsedUsd" to totalMargin,
                    "stopLossPct" to finalSl,
                    "takeProfitPct" to finalTp,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.update(holdingRef, updateMap)
            } else {
                val createMap = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "symbol" to symbol,
                    "shares" to sharesBought,
                    "avgCostUsd" to stock.priceUsd,
                    "leverage" to safeLeverage.toLong(),
                    "marginUsedUsd" to actualMargin,
                    "stopLossPct" to stopLossPct,
                    "takeProfitPct" to takeProfitPct,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                batch.set(holdingRef, createMap)
            }

            val noteText = buildString {
                append("${safeLeverage}x Margin $${fmt(actualMargin)}")
                if (stopLossPct != null) append(" • SL -${stopLossPct.toInt()}%")
                if (takeProfitPct != null) append(" • TP +${takeProfitPct.toInt()}%")
            }.take(200)

            batch.set(
                tradeRef,
                mapOf(
                    "userId" to uid,
                    "symbol" to symbol,
                    "actionType" to "BUY",
                    "shares" to sharesBought,
                    "priceUsd" to stock.priceUsd,
                    "totalUsd" to notionalUsd,
                    "leverage" to safeLeverage.toLong(),
                    "pnlUsd" to 0.0,
                    "note" to noteText,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            Result.success(
                TradeExecutionResult(
                    true,
                    "Bought ${String.format("%.2f", sharesBought)} $symbol (${safeLeverage}x) at $${fmt(stock.priceUsd)}"
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun executeSell(
        userId: String,
        symbol: String,
        dollarAmountUsd: Double,
        sellAll: Boolean = false
    ): Result<TradeExecutionResult> = tradeMutex.withLock {
        val docPath = "users/$userId/holdings/$symbol"
        try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }

            val account = getAccountSnapshot(uid)
                ?: return Result.success(TradeExecutionResult(false, "Account is still loading."))
            val isOpen = account.openMarket24x7 || isScheduledMarketOpen()
            if (!isOpen) {
                return Result.success(
                    TradeExecutionResult(
                        false,
                        "Market closed (Regular: 9:30 AM – 9:30 PM). Turn ON 24/7 Open Market to trade anytime!"
                    )
                )
            }

            val userRef = db.collection("users").document(uid)
            val holdingRef = userRef.collection("holdings").document(symbol)
            val holding = holdingRef.get().await()
                .toObject(HoldingDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.success(TradeExecutionResult(false, "You do not own $symbol."))

            val stock = _stocks.value.firstOrNull { it.symbol == symbol }
                ?: return Result.success(TradeExecutionResult(false, "Stock not found."))

            val currentPositionValue = holding.shares * stock.priceUsd
            val fraction = if (sellAll) {
                1.0
            } else {
                if (dollarAmountUsd <= 0.0) {
                    return Result.success(TradeExecutionResult(false, "Enter a valid USD amount."))
                }
                (dollarAmountUsd / currentPositionValue).coerceAtMost(1.0)
            }

            val sharesSold = holding.shares * fraction
            val marginReleased = holding.marginUsedUsd * fraction
            val pnl = sharesSold * (stock.priceUsd - holding.avgCostUsd)
            val cashReturned = max(0.0, marginReleased + pnl)
            val remainingShares = holding.shares - sharesSold
            val remainingMargin = max(0.0, holding.marginUsedUsd - marginReleased)

            val batch = db.batch()
            val newCash = (account.cashBalanceUsd + cashReturned).coerceIn(0.0, 100_000_000.0)
            val earnedXp = if (pnl > 0) 25L else 10L
            batch.update(
                userRef,
                mapOf(
                    "cashBalanceUsd" to newCash,
                    "xp" to (account.xp + earnedXp).coerceAtMost(1_000_000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            if (remainingShares < 0.0005 || remainingMargin <= 0.01 || sellAll || fraction >= 0.999) {
                batch.delete(holdingRef)
            } else {
                batch.update(
                    holdingRef,
                    mapOf(
                        "shares" to remainingShares,
                        "marginUsedUsd" to remainingMargin,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val tradeRef = userRef.collection("trades").document()
            batch.set(
                tradeRef,
                mapOf(
                    "userId" to uid,
                    "symbol" to symbol,
                    "actionType" to "SELL",
                    "shares" to sharesSold,
                    "priceUsd" to stock.priceUsd,
                    "totalUsd" to (sharesSold * stock.priceUsd),
                    "leverage" to holding.leverage.coerceIn(1L, 5L),
                    "pnlUsd" to pnl,
                    "note" to "Closed ${if (sellAll) "100%" else "${(fraction * 100).roundToInt()}%"} • ${holding.leverage}x",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            Result.success(
                TradeExecutionResult(
                    true,
                    "Sold ${String.format("%.2f", sharesSold)} $symbol • P&L: ${formatSignedUsd(pnl)}"
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggle24x7Market(userId: String, enabled: Boolean): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            db.collection("users").document(uid).update(
                mapOf(
                    "openMarket24x7" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleHighRiskMode(userId: String, enabled: Boolean): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            db.collection("users").document(uid).update(
                mapOf(
                    "highRiskMode" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markLessonCompleted(userId: String, lessonId: String, xpReward: Int): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val account = getAccountSnapshot(uid) ?: return Result.success(Unit)
            val updatedLessons = (account.completedLessonIds + lessonId).distinct().take(20)
            if (updatedLessons.size == account.completedLessonIds.size) {
                return Result.success(Unit)
            }
            db.collection("users").document(uid).update(
                mapOf(
                    "completedLessonIds" to updatedLessons,
                    "xp" to (account.xp + xpReward).coerceAtMost(1_000_000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun claimQuizReward(userId: String, questionId: String): Result<TradeExecutionResult> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val question = AcademyCatalog.quizQuestions.firstOrNull { it.id == questionId }
                ?: return Result.success(TradeExecutionResult(false, "Question not found."))
            val account = getAccountSnapshot(uid)
                ?: return Result.success(TradeExecutionResult(false, "Account is still loading."))

            if (account.claimedQuizIds.contains(questionId)) {
                return Result.success(TradeExecutionResult(true, "Correct! Bonus already claimed for this question."))
            }

            val updatedQuizzes = (account.claimedQuizIds + questionId).distinct().take(20)
            val userRef = db.collection("users").document(uid)
            val tradeRef = userRef.collection("trades").document()

            val batch = db.batch()
            batch.update(
                userRef,
                mapOf(
                    "cashBalanceUsd" to (account.cashBalanceUsd + question.cashRewardUsd).coerceIn(0.0, 100_000_000.0),
                    "xp" to (account.xp + question.xpReward).coerceAtMost(1_000_000L),
                    "claimedQuizIds" to updatedQuizzes,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                tradeRef,
                mapOf(
                    "userId" to uid,
                    "symbol" to "ACADEMY",
                    "actionType" to "QUIZ_BONUS",
                    "shares" to 1.0,
                    "priceUsd" to question.cashRewardUsd,
                    "totalUsd" to question.cashRewardUsd,
                    "leverage" to 1L,
                    "pnlUsd" to question.cashRewardUsd,
                    "note" to "Quiz reward (+$${question.cashRewardUsd.toInt()} Fake USD)",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(
                TradeExecutionResult(
                    true,
                    "Correct! +$${question.cashRewardUsd.toInt()} Fake USD & +${question.xpReward} XP added!"
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun resetWallet(userId: String): Result<TradeExecutionResult> = tradeMutex.withLock {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val userRef = db.collection("users").document(uid)
            val holdingsSnap = userRef.collection("holdings").get().await()
            val tradesSnap = userRef.collection("trades").get().await()

            val batch = db.batch()
            batch.update(
                userRef,
                mapOf(
                    "cashBalanceUsd" to STARTING_BALANCE_USD,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            holdingsSnap.documents.forEach { batch.delete(it.reference) }
            tradesSnap.documents.forEach { batch.delete(it.reference) }
            batch.commit().await()

            Result.success(TradeExecutionResult(true, "Paper wallet reset to $10,000.00 Fake USD!"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private fun fmt(v: Double): String = String.format("%.2f", v)

    private fun formatSignedUsd(v: Double): String {
        val sign = if (v >= 0) "+" else "-"
        return "$sign$${String.format("%.2f", abs(v))}"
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
