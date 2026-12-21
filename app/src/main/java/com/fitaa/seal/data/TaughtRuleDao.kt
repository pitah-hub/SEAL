package com.fitaa.seal.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** Works on the existing parsing_rules table, so there is no schema change. */
@Dao
interface TaughtRuleDao {
    @Insert
    suspend fun insert(rule: ParsingRule): Long

    @Query("SELECT * FROM parsing_rules WHERE isActive = 1 ORDER BY id")
    suspend fun active(): List<ParsingRule>

    @Query("SELECT * FROM parsing_rules ORDER BY id DESC")
    fun observeAll(): Flow<List<ParsingRule>>

    @Query("DELETE FROM parsing_rules WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT rawMessage FROM unparseable_messages WHERE reviewed = 0")
    suspend fun unreviewedTexts(): List<String>

    @Query("SELECT rawMessage FROM transactions WHERE source = 'SMS'")
    suspend fun storedSmsTexts(): List<String>

    @Query("UPDATE unparseable_messages SET reason = :reason WHERE id = :id")
    suspend fun setReason(id: Long, reason: String)

    @Query("UPDATE unparseable_messages SET reviewed = 1 WHERE rawMessage = :raw")
    suspend fun markReviewedByRaw(raw: String)
}
