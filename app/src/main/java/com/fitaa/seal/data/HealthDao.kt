package com.fitaa.seal.data

import androidx.room.Dao
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface HealthDao {
    // Live, so the "recovered" count updates when the on-open rescan saves its rows.
    @Query(
        "SELECT * FROM transactions WHERE type = 'TILL_RECEIVED' AND source = 'SMS' " +
            "AND timestamp >= :since " +
            "AND profileId IN (SELECT id FROM profiles WHERE type != 'TEST') " +
            "ORDER BY timestamp DESC"
    )
    fun observeTillSince(since: Long): Flow<List<Transaction>>
}
