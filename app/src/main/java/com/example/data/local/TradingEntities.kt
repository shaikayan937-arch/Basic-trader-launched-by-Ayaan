package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "account_state")
data class AccountEntity(
    @PrimaryKey val id: Int = 1,
    val cashBalanceUsd: Double = 10_000.0,
    val is24x7MarketOpen: Boolean = true,
    val highRiskMode: Boolean = true,
    val xp: Int = 0,
    val completedLessonsCsv: String = "",
    val claimedQuizIdsCsv: String = ""
)

@Entity(tableName = "holdings")
data class HoldingEntity(
    @PrimaryKey val symbol: String,
    val shares: Double,
    val avgCostUsd: Double,
    val leverage: Int = 1,
    val marginUsedUsd: Double,
    val stopLossPct: Double? = null,
    val takeProfitPct: Double? = null
)

@Entity(tableName = "trade_records")
data class TradeRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val symbol: String,
    val actionType: String,
    val shares: Double,
    val priceUsd: Double,
    val totalUsd: Double,
    val leverage: Int = 1,
    val pnlUsd: Double = 0.0,
    val note: String = "",
    val timestampMs: Long = System.currentTimeMillis()
)
