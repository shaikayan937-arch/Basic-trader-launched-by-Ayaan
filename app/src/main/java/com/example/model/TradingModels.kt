package com.example.model

import kotlin.math.max

data class StockCandle(
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val timestampMs: Long
)

data class MarketIndex(
    val symbol: String,
    val name: String,
    val value: Double,
    val previousClose: Double,
    val isLive: Boolean = false
) {
    val changePercent: Double
        get() = if (previousClose > 0.0) ((value - previousClose) / previousClose) * 100.0 else 0.0
}

data class StockQuote(
    val symbol: String,
    val yahooSymbol: String,
    val name: String,
    val sector: String,
    val priceUsd: Double,
    val openPriceUsd: Double,
    val usdToInrRate: Double,
    val betaRisk: Double,
    val peRatio: Double,
    val marketCapLabel: String,
    val dayHighUsd: Double,
    val dayLowUsd: Double,
    val candles: List<StockCandle>,
    val isLiveFromApi: Boolean = false
) {
    val changePercent: Double
        get() = if (openPriceUsd > 0.0) ((priceUsd - openPriceUsd) / openPriceUsd) * 100.0 else 0.0

    val priceInr: Double
        get() = priceUsd * usdToInrRate

    val priceHistory: List<Double>
        get() = candles.map { it.close }
}

data class MarketNewsItem(
    val id: String,
    val headline: String,
    val sectorImpact: String,
    val impactPercent: Double,
    val timestampMs: Long
)

data class HoldingUi(
    val symbol: String,
    val name: String,
    val sector: String,
    val shares: Double,
    val avgCostUsd: Double,
    val leverage: Int,
    val marginUsedUsd: Double,
    val stopLossPct: Double?,
    val takeProfitPct: Double?,
    val currentPriceUsd: Double
) {
    val positionValueUsd: Double
        get() = shares * currentPriceUsd

    val entryNotionalUsd: Double
        get() = shares * avgCostUsd

    val unrealizedPnlUsd: Double
        get() = positionValueUsd - entryNotionalUsd

    val returnOnMarginPct: Double
        get() = if (marginUsedUsd > 0.0) (unrealizedPnlUsd / marginUsedUsd) * 100.0 else 0.0

    val returnOnPricePct: Double
        get() = if (avgCostUsd > 0.0) ((currentPriceUsd - avgCostUsd) / avgCostUsd) * 100.0 else 0.0

    val liquidationPriceUsd: Double?
        get() = if (leverage > 1) {
            max(0.01, avgCostUsd * (1.0 - (0.85 / leverage)))
        } else {
            null
        }
}

data class TradeRecordUi(
    val id: String,
    val symbol: String,
    val actionType: String, // BUY, SELL, STOP_LOSS, TAKE_PROFIT, LIQUIDATED, QUIZ_BONUS
    val shares: Double,
    val priceUsd: Double,
    val totalUsd: Double,
    val leverage: Int,
    val pnlUsd: Double,
    val note: String,
    val timestampMs: Long
)

enum class RiskMode(val label: String, val volatilityMultiplier: Double) {
    BALANCED("Balanced", 1.0),
    HIGH_RISK("High Risk 2.5x", 2.5)
}

enum class SortMode(val label: String) {
    DEFAULT("Featured"),
    TOP_GAINERS("Gainers"),
    TOP_LOSERS("Losers"),
    MOST_VOLATILE("High Beta")
}

enum class TraderRank(val title: String, val minXp: Int) {
    ROOKIE("Rookie Trader", 0),
    SWING_LEARNER("Swing Learner", 150),
    RISK_TACTICIAN("Risk Tactician", 350),
    NIFTY_PRO("Nifty Tactician", 600),
    MARKET_SHARK("Dalal Street Pro", 900);

    companion object {
        fun fromXp(xp: Int): TraderRank {
            return entries.lastOrNull { xp >= it.minXp } ?: ROOKIE
        }
    }
}

data class LearnLesson(
    val id: String,
    val title: String,
    val category: String,
    val readTime: String,
    val summary: String,
    val keyPoints: List<String>,
    val proTip: String,
    val xpReward: Int = 50
)

data class QuizQuestion(
    val id: String,
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val cashRewardUsd: Double = 250.0,
    val xpReward: Int = 75
)
