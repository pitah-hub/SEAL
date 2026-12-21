package com.fitaa.seal.data

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        Profile::class,
        Transaction::class,
        ParsingRule::class,
        UnparseableMessage::class,
        NetWorthItem::class,
        NetWorthSnapshot::class,
        PayeeRule::class,
        SetAside::class,
        RuleChange::class
    ],
    version = 3,
    exportSchema = true,
    // 1 -> 2 added two tables. 2 -> 3 adds the savedAt column (default 0). Neither loses a row.
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)]
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao
    abstract fun transactionDao(): TransactionDao
    abstract fun parsingRuleDao(): ParsingRuleDao
    abstract fun unparseableDao(): UnparseableDao
    abstract fun reportDao(): ReportDao
    abstract fun payeeRuleDao(): PayeeRuleDao
    abstract fun netWorthDao(): NetWorthDao
    abstract fun allocationDao(): AllocationDao
    abstract fun healthDao(): HealthDao
    abstract fun taughtRuleDao(): TaughtRuleDao
    abstract fun extrasDao(): ExtrasDao
}
