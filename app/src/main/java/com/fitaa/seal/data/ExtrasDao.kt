package com.fitaa.seal.data

import androidx.room.Dao
import androidx.room.Query

/** Reads for backup, and the profile edit. No schema change. */
@Dao
interface ExtrasDao {
    @Query("SELECT * FROM transactions WHERE source = 'MANUAL'")
    suspend fun manualTransactions(): List<Transaction>

    @Query("SELECT * FROM payee_rules")
    suspend fun payeeRules(): List<PayeeRule>

    @Query("SELECT * FROM net_worth_items")
    suspend fun netWorthItems(): List<NetWorthItem>

    @Query("SELECT * FROM net_worth_snapshots")
    suspend fun netWorthSnapshots(): List<NetWorthSnapshot>

    @Query("SELECT * FROM set_asides")
    suspend fun setAsides(): List<SetAside>

    @Query("SELECT * FROM rule_changes")
    suspend fun ruleChanges(): List<RuleChange>

    @Query("SELECT * FROM parsing_rules")
    suspend fun parsingRules(): List<ParsingRule>

    @Query("UPDATE profiles SET tillNumber = :till, businessName = :name WHERE id = :id")
    suspend fun updateProfile(id: Long, till: String?, name: String?)
}
