package com.example.data.remote

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserAccountDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Trader",
    val cashBalanceUsd: Double = 10_000.0,
    val openMarket24x7: Boolean = true,
    val highRiskMode: Boolean = true,
    val xp: Long = 0L,
    val completedLessonIds: List<String> = emptyList(),
    val claimedQuizIds: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class HoldingDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val symbol: String = "",
    val shares: Double = 0.0,
    val avgCostUsd: Double = 0.0,
    val leverage: Long = 1L,
    val marginUsedUsd: Double = 0.0,
    val stopLossPct: Double? = null,
    val takeProfitPct: Double? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TradeRecordDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val symbol: String = "",
    val actionType: String = "BUY",
    val shares: Double = 0.0,
    val priceUsd: Double = 0.0,
    val totalUsd: Double = 0.0,
    val leverage: Long = 1L,
    val pnlUsd: Double = 0.0,
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)
