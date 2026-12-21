package com.fitaa.seal.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AllocationDao {
    @Query("SELECT * FROM profiles WHERE id = :id")
    suspend fun profile(id: Long): Profile?

    @Query("UPDATE profiles SET savingsPercent = :savings, reinvestPercent = :reinvest WHERE id = :id")
    suspend fun setPercents(id: Long, savings: Int, reinvest: Int)

    @Query("SELECT * FROM set_asides WHERE profileId = :profileId AND dayKey = :dayKey LIMIT 1")
    suspend fun findSetAside(profileId: Long, dayKey: String): SetAside?

    @Insert
    suspend fun insertSetAside(setAside: SetAside): Long

    @Update
    suspend fun updateSetAside(setAside: SetAside)

    @Query("SELECT * FROM set_asides")
    fun observeSetAsides(): Flow<List<SetAside>>

    @Insert
    suspend fun insertChange(change: RuleChange): Long

    @Query("SELECT * FROM rule_changes WHERE id = :id")
    suspend fun changeById(id: Long): RuleChange?

    @Query("SELECT * FROM rule_changes WHERE profileId = :profileId AND status = 'PENDING' ORDER BY requestedAt DESC LIMIT 1")
    suspend fun pendingFor(profileId: Long): RuleChange?

    @Query("SELECT * FROM rule_changes WHERE status = 'PENDING' ORDER BY requestedAt DESC LIMIT 1")
    fun observePending(): Flow<RuleChange?>

    @Query("UPDATE rule_changes SET status = :status WHERE id = :id")
    suspend fun setChangeStatus(id: Long, status: RuleChangeStatus)
}
