package com.fitaa.seal.data

import androidx.room.Dao
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** Live queries for the screens. They re-emit when the receiver saves a new row. */
@Dao
interface ReportDao {
    @Query(
        "SELECT * FROM transactions WHERE profileId = :profileId " +
            "AND timestamp >= :start AND timestamp < :end ORDER BY timestamp DESC"
    )
    fun observeBetween(profileId: Long, start: Long, end: Long): Flow<List<Transaction>>

    // Every real profile (till and personal), so cash flow can look across both lines.
    @Query(
        "SELECT * FROM transactions WHERE profileId IN (SELECT id FROM profiles WHERE type != 'TEST') " +
            "AND timestamp >= :start AND timestamp < :end ORDER BY timestamp DESC"
    )
    fun observeAllBetween(start: Long, end: Long): Flow<List<Transaction>>

    // The same code on two of YOUR profiles means you paid yourself: a transfer, not income.
    @Query(
        "SELECT code FROM transactions WHERE profileId IN (SELECT id FROM profiles WHERE type != 'TEST') " +
            "GROUP BY code HAVING COUNT(DISTINCT profileId) > 1"
    )
    fun observeTransferCodes(): Flow<List<String>>

    @Query(
        "SELECT code FROM transactions WHERE profileId IN (SELECT id FROM profiles WHERE type != 'TEST') " +
            "GROUP BY code HAVING COUNT(DISTINCT profileId) > 1"
    )
    suspend fun transferCodes(): List<String>

    @Query("SELECT COUNT(*) FROM unparseable_messages WHERE reviewed = 0")
    fun observeUnreviewedCount(): Flow<Int>
}
