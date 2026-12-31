package com.fitaa.seal.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** TEST profiles belong to the dev-tools self test only. They never count anywhere. */
enum class ProfileType { TILL, PERSONAL, TEST }

enum class TransactionType {
    TILL_RECEIVED,
    REVERSAL_CONFIRMED,
    PERSONAL_RECEIVED,
    SENT_TO_PERSON,
    PAYBILL_PAYMENT,
    TILL_PAYMENT_MADE,
    AIRTIME_PURCHASE,
    FULIZA_DRAW,          // borrowing on Fuliza: the amount is financing, only the fee is a cost
    MSHWARI_TO_MPESA,     // your own money moving between your own accounts
    MANUAL_INCOME,
    MANUAL_EXPENSE,
    WITHDRAWAL,
    FULIZA_REPAY
}

// NONE = untouched, INITIATED = reversal notice seen, CONFIRMED = reversal completed
enum class TransactionStatus { NONE, INITIATED, CONFIRMED }

/** What a payment was for. null on a transaction means "not tagged yet". */
enum class Category { INCOME, ESSENTIAL, DEBT_SERVICING, DISCRETIONARY }

enum class TxSource { SMS, MANUAL }

/** The things you can own or owe. Values are always typed in KES by hand. */
enum class NetWorthKind(val isAsset: Boolean, val label: String, val liquid: Boolean = false) {
    MPESA_WALLET(true, "M-PESA wallet", true),
    TILL_FLOAT(true, "Till float (business)", true),
    CASH(true, "Cash at hand", true),
    BANK(true, "Bank account", true),
    SAVINGS(true, "Savings (M-Shwari, SACCO)", true),
    CRYPTO(true, "Crypto"),
    STOCKS(true, "Stocks"),
    OWED_TO_ME(true, "Money owed to me"),
    AIRTIME(true, "Airtime"),
    OTHER_ASSET(true, "Other asset"),
    FULIZA(false, "Fuliza"),
    LOAN(false, "Loan (bank, SACCO, M-Shwari)"),
    BILLS(false, "Unpaid bills"),
    OWED_BY_ME(false, "Money I owe"),
    OTHER_LIABILITY(false, "Other liability")
}

@Entity(tableName = "profiles")
data class Profile(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tillNumber: String? = null,
    val businessName: String? = null,
    val type: ProfileType,
    val savingsPercent: Int = 0,
    val reinvestPercent: Int = 0
)

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = Profile::class,
            parentColumns = ["id"],
            childColumns = ["profileId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        // A code is unique inside one profile, never across profiles
        Index(value = ["profileId", "code"], unique = true),
        Index(value = ["profileId", "originalCode"]),
        // daily / weekly / monthly totals filter by profile and time range
        Index(value = ["profileId", "timestamp"])
    ]
)
data class Transaction(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val code: String,
    val type: TransactionType,
    val amount: Double,
    val counterpartyName: String? = null,
    val counterpartyPhone: String? = null,
    val date: String,
    val time: String,
    val balanceAfter: Double? = null,
    val cost: Double? = null,
    val originalCode: String? = null,
    val status: TransactionStatus = TransactionStatus.NONE,
    val rawMessage: String,
    // SMS arrival time in epoch millis. The one reliable ordering key.
    val timestamp: Long = 0L,
    val sender: String? = null,
    // the OTHER balance a text carries: M-Shwari balance, or Fuliza outstanding
    val otherBalance: Double? = null,
    val category: Category? = null,
    val source: TxSource = TxSource.SMS,
    val note: String? = null,
    // who the money went to, normalised. Used to remember a category per payee.
    val payeeKey: String? = null,
    // When Seal wrote this row (epoch millis). 0 for rows saved before database version 3.
    // A row saved long after its SMS arrived was recovered by an inbox rescan.
    @ColumnInfo(defaultValue = "0") val savedAt: Long = 0L
)

@Entity(tableName = "parsing_rules")
data class ParsingRule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val messageType: String,
    val signalPhrase: String,
    val fieldPattern: String,
    val isActive: Boolean = true
)

@Entity(tableName = "unparseable_messages")
data class UnparseableMessage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val rawMessage: String,
    val receivedAt: String,
    val reviewed: Boolean = false,
    val sender: String? = null,
    val reason: String? = null
)

/** One thing you own or owe, at its latest value. Never computed from transactions. */
@Entity(tableName = "net_worth_items")
data class NetWorthItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val kind: NetWorthKind,
    val value: Double,
    val note: String? = null,
    val updatedAt: Long = 0L
)

/** Totals at a check-in. A history of these is how you see net worth move. */
@Entity(tableName = "net_worth_snapshots")
data class NetWorthSnapshot(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val takenAt: Long,
    val assets: Double,
    val liabilities: Double
)

/** "Everything paid to this payee is ESSENTIAL." Tag once, applies forever. */
@Entity(tableName = "payee_rules", indices = [Index(value = ["payeeKey"], unique = true)])
data class PayeeRule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val payeeKey: String,
    val category: Category
)
