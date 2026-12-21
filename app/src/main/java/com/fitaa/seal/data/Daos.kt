package com.fitaa.seal.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    @Insert
    suspend fun insert(profile: Profile): Long

    @Query("SELECT * FROM profiles ORDER BY id")
    suspend fun getAll(): List<Profile>

    @Query("SELECT * FROM profiles ORDER BY id")
    fun observeAll(): Flow<List<Profile>>

    @Query("SELECT * FROM profiles WHERE id = :id")
    suspend fun getById(id: Long): Profile?

    @Query("SELECT * FROM profiles WHERE tillNumber = :tillNumber LIMIT 1")
    suspend fun findByTillNumber(tillNumber: String): Profile?

    @Query("SELECT COUNT(*) FROM profiles")
    suspend fun count(): Int
}

@Dao
interface TransactionDao {
    // Returns the new row id, or -1 when (profileId, code) already exists.
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(transaction: Transaction): Long

    @Query("SELECT * FROM transactions WHERE profileId = :profileId AND code = :code LIMIT 1")
    suspend fun findByCode(profileId: Long, code: String): Transaction?

    @Query("UPDATE transactions SET status = :status WHERE id = :id")
    suspend fun setStatus(id: Long, status: TransactionStatus)

    @Query("SELECT COUNT(*) FROM transactions WHERE profileId = :profileId")
    suspend fun countFor(profileId: Long): Int

    @Query("SELECT * FROM transactions WHERE profileId = :profileId ORDER BY id DESC LIMIT :limit")
    suspend fun recent(profileId: Long, limit: Int): List<Transaction>

    @Query("UPDATE transactions SET category = :category WHERE id = :id")
    suspend fun setCategory(id: Long, category: Category?)

    // Tagging a payee also tags every untagged payment to that payee, past ones included.
    @Query("UPDATE transactions SET category = :category WHERE payeeKey = :payeeKey AND category IS NULL")
    suspend fun categoriseUntaggedPayee(payeeKey: String, category: Category): Int

    @Query("SELECT * FROM transactions WHERE profileId = :profileId AND balanceAfter IS NOT NULL ORDER BY timestamp DESC LIMIT 1")
    suspend fun latestWithBalance(profileId: Long): Transaction?

    @Query("SELECT * FROM transactions WHERE type = :type AND otherBalance IS NOT NULL ORDER BY timestamp DESC LIMIT 1")
    suspend fun latestWithOtherBalance(type: TransactionType): Transaction?

    @Query(
        "SELECT * FROM transactions WHERE profileId IN (SELECT id FROM profiles WHERE type != 'TEST') " +
            "AND timestamp >= :start AND timestamp < :end ORDER BY timestamp DESC"
    )
    suspend fun betweenAll(start: Long, end: Long): List<Transaction>
}

@Dao
interface ParsingRuleDao {
    @Insert
    suspend fun insert(rule: ParsingRule): Long

    @Query("SELECT * FROM parsing_rules WHERE isActive = 1")
    suspend fun activeRules(): List<ParsingRule>

    @Query("SELECT COUNT(*) FROM parsing_rules")
    suspend fun count(): Int
}

@Dao
interface UnparseableDao {
    @Insert
    suspend fun insert(message: UnparseableMessage): Long

    @Query("SELECT * FROM unparseable_messages WHERE reviewed = 0 ORDER BY id DESC")
    suspend fun unreviewed(): List<UnparseableMessage>

    @Query("SELECT COUNT(*) FROM unparseable_messages WHERE reviewed = 0")
    suspend fun unreviewedCount(): Int

    @Query("SELECT * FROM unparseable_messages WHERE reviewed = 0 ORDER BY id DESC LIMIT 100")
    fun observeUnreviewed(): Flow<List<UnparseableMessage>>

    @Query("UPDATE unparseable_messages SET reviewed = 1 WHERE id = :id")
    suspend fun markReviewed(id: Long)

    // Same text already in quarantine? Stops a rescan of the inbox from re-adding it.
    @Query("SELECT COUNT(*) FROM unparseable_messages WHERE rawMessage = :raw")
    suspend fun countByRaw(raw: String): Int
}

@Dao
interface PayeeRuleDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: PayeeRule): Long

    @Query("SELECT * FROM payee_rules WHERE payeeKey = :key LIMIT 1")
    suspend fun find(key: String): PayeeRule?
}

@Dao
interface NetWorthDao {
    @Insert
    suspend fun insertItem(item: NetWorthItem): Long

    @Update
    suspend fun updateItem(item: NetWorthItem)

    @Delete
    suspend fun deleteItem(item: NetWorthItem)

    @Query("SELECT * FROM net_worth_items ORDER BY kind, name")
    fun observeItems(): Flow<List<NetWorthItem>>

    @Query("SELECT * FROM net_worth_items WHERE kind = :kind LIMIT 1")
    suspend fun firstOfKind(kind: NetWorthKind): NetWorthItem?

    @Insert
    suspend fun insertSnapshot(snapshot: NetWorthSnapshot): Long

    @Query("SELECT * FROM net_worth_snapshots ORDER BY takenAt DESC LIMIT :limit")
    fun observeSnapshots(limit: Int): Flow<List<NetWorthSnapshot>>
}
