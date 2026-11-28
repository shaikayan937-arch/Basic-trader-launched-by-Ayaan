package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TradingDao {
    @Query("SELECT * FROM account_state WHERE id = 1")
    fun observeAccount(): Flow<AccountEntity?>

    @Query("SELECT * FROM account_state WHERE id = 1")
    suspend fun getAccountOnce(): AccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccount(account: AccountEntity)

    @Query("SELECT * FROM holdings")
    fun observeHoldings(): Flow<List<HoldingEntity>>

    @Query("SELECT * FROM holdings")
    suspend fun getHoldingsOnce(): List<HoldingEntity>

    @Query("SELECT * FROM holdings WHERE symbol = :symbol")
    suspend fun getHoldingBySymbol(symbol: String): HoldingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHolding(holding: HoldingEntity)

    @Query("DELETE FROM holdings WHERE symbol = :symbol")
    suspend fun deleteHoldingBySymbol(symbol: String)

    @Query("DELETE FROM holdings")
    suspend fun clearAllHoldings()

    @Query("SELECT * FROM trade_records ORDER BY timestampMs DESC LIMIT 100")
    fun observeTradeHistory(): Flow<List<TradeRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTradeRecord(record: TradeRecordEntity)

    @Query("DELETE FROM trade_records")
    suspend fun clearTradeHistory()
}
