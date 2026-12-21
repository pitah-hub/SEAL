package com.fitaa.seal.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class RuleChangeStatus { PENDING, APPLIED, CANCELLED }

/** What was actually set aside on one day. One row per (profile, day), so re-confirming updates it. */
@Entity(
    tableName = "set_asides",
    foreignKeys = [
        ForeignKey(
            entity = Profile::class,
            parentColumns = ["id"],
            childColumns = ["profileId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["profileId", "dayKey"], unique = true)]
)
data class SetAside(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val dayKey: String, // ISO local date, for example 2026-12-15
    val saved: Double,
    val reinvested: Double,
    val confirmedAt: Long
)

/** Audit log of every change to the savings and reinvestment percentages. */
@Entity(
    tableName = "rule_changes",
    foreignKeys = [
        ForeignKey(
            entity = Profile::class,
            parentColumns = ["id"],
            childColumns = ["profileId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["profileId", "status"])]
)
data class RuleChange(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val oldSavings: Int,
    val oldReinvest: Int,
    val newSavings: Int,
    val newReinvest: Int,
    val reason: String,
    val requestedAt: Long,
    val effectiveAt: Long,
    val status: RuleChangeStatus
)
