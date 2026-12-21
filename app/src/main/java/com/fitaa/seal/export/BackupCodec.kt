package com.fitaa.seal.export

import com.fitaa.seal.data.Category
import com.fitaa.seal.data.FrictionDecision
import com.fitaa.seal.data.FrictionPolicy
import com.fitaa.seal.data.NetWorthKind
import com.fitaa.seal.data.Percents
import com.fitaa.seal.data.ProfileType
import com.fitaa.seal.data.RuleChangeStatus
import com.fitaa.seal.data.TransactionType

data class BackupProfile(val type: ProfileType, val tillNumber: String?, val businessName: String?, val savings: Int, val reinvest: Int)

data class BackupEntry(
    val profileType: ProfileType,
    val code: String,
    val type: TransactionType,
    val amount: Double,
    val date: String,
    val time: String,
    val timestamp: Long,
    val category: Category?,
    val note: String?
)

data class BackupPayeeRule(val payeeKey: String, val category: Category)
data class BackupNetItem(val name: String, val kind: NetWorthKind, val value: Double, val note: String?, val updatedAt: Long)
data class BackupSnapshot(val takenAt: Long, val assets: Double, val liabilities: Double)
data class BackupSetAside(val profileType: ProfileType, val dayKey: String, val saved: Double, val reinvested: Double, val confirmedAt: Long)

data class BackupRuleChange(
    val profileType: ProfileType,
    val oldSavings: Int,
    val oldReinvest: Int,
    val newSavings: Int,
    val newReinvest: Int,
    val reason: String,
    val requestedAt: Long,
    val effectiveAt: Long,
    val status: RuleChangeStatus
)

data class BackupTaught(val messageType: String, val signalPhrase: String, val fieldPattern: String, val isActive: Boolean)

data class BackupData(
    val createdAt: Long,
    val profiles: List<BackupProfile> = emptyList(),
    val entries: List<BackupEntry> = emptyList(),
    val payeeRules: List<BackupPayeeRule> = emptyList(),
    val netWorthItems: List<BackupNetItem> = emptyList(),
    val snapshots: List<BackupSnapshot> = emptyList(),
    val setAsides: List<BackupSetAside> = emptyList(),
    val ruleChanges: List<BackupRuleChange> = emptyList(),
    val taughtRules: List<BackupTaught> = emptyList()
) {
    fun count(): Int = entries.size + payeeRules.size + netWorthItems.size + snapshots.size +
        setAsides.size + ruleChanges.size + taughtRules.size
}

sealed class DecodeResult {
    data class Ok(val data: BackupData, val badRows: Int) : DecodeResult()
    data class Error(val message: String) : DecodeResult()
}

object BackupMerge {
    /** A restore may raise the percentages but never lower them. Lowering has to go through the friction lock. */
    fun percentsToApply(current: Percents, backup: Percents): Percents? =
        if (FrictionPolicy.decide(current, backup) == FrictionDecision.ApplyNow) backup else null
}

private class Counter {
    var bad = 0
}

private fun Any?.asMap(): Map<String, Any?>? =
    (this as? Map<*, *>)?.let { m -> m.entries.associate { it.key.toString() to it.value } }

private fun Map<String, Any?>.str(k: String): String? = this[k] as? String
private fun Map<String, Any?>.long(k: String): Long? = (this[k] as? Number)?.toLong()
private fun Map<String, Any?>.int(k: String): Int? = (this[k] as? Number)?.toInt()
private fun Map<String, Any?>.dbl(k: String): Double? = (this[k] as? Number)?.toDouble()
private fun Map<String, Any?>.bool(k: String): Boolean? = this[k] as? Boolean
private fun Map<String, Any?>.rows(k: String): List<Map<String, Any?>> =
    (this[k] as? List<*>)?.mapNotNull { it.asMap() } ?: emptyList()

private inline fun <reified E : Enum<E>> enumOf(name: String?): E? =
    enumValues<E>().firstOrNull { it.name == name }

private fun <T> decodeRows(m: Map<String, Any?>, key: String, c: Counter, f: (Map<String, Any?>) -> T?): List<T> =
    m.rows(key).mapNotNull { r ->
        val v = f(r)
        if (v == null) c.bad++
        v
    }

private val DAY_KEY = Regex("""\d{4}-\d{2}-\d{2}""")

private fun percentOk(v: Int?): Boolean = v != null && v in 0..100

object BackupCodec {
    const val VERSION = 1

    fun encode(d: BackupData): String = MiniJson.write(
        linkedMapOf<String, Any?>(
            "app" to "seal",
            "version" to VERSION,
            "createdAt" to d.createdAt,
            "profiles" to d.profiles.map {
                linkedMapOf<String, Any?>(
                    "type" to it.type.name, "tillNumber" to it.tillNumber, "businessName" to it.businessName,
                    "savings" to it.savings, "reinvest" to it.reinvest
                )
            },
            "entries" to d.entries.map {
                linkedMapOf<String, Any?>(
                    "profileType" to it.profileType.name, "code" to it.code, "type" to it.type.name,
                    "amount" to it.amount, "date" to it.date, "time" to it.time, "timestamp" to it.timestamp,
                    "category" to it.category?.name, "note" to it.note
                )
            },
            "payeeRules" to d.payeeRules.map {
                linkedMapOf<String, Any?>("payeeKey" to it.payeeKey, "category" to it.category.name)
            },
            "netWorthItems" to d.netWorthItems.map {
                linkedMapOf<String, Any?>(
                    "name" to it.name, "kind" to it.kind.name, "value" to it.value,
                    "note" to it.note, "updatedAt" to it.updatedAt
                )
            },
            "snapshots" to d.snapshots.map {
                linkedMapOf<String, Any?>("takenAt" to it.takenAt, "assets" to it.assets, "liabilities" to it.liabilities)
            },
            "setAsides" to d.setAsides.map {
                linkedMapOf<String, Any?>(
                    "profileType" to it.profileType.name, "dayKey" to it.dayKey, "saved" to it.saved,
                    "reinvested" to it.reinvested, "confirmedAt" to it.confirmedAt
                )
            },
            "ruleChanges" to d.ruleChanges.map {
                linkedMapOf<String, Any?>(
                    "profileType" to it.profileType.name, "oldSavings" to it.oldSavings, "oldReinvest" to it.oldReinvest,
                    "newSavings" to it.newSavings, "newReinvest" to it.newReinvest, "reason" to it.reason,
                    "requestedAt" to it.requestedAt, "effectiveAt" to it.effectiveAt, "status" to it.status.name
                )
            },
            "taughtRules" to d.taughtRules.map {
                linkedMapOf<String, Any?>(
                    "messageType" to it.messageType, "signalPhrase" to it.signalPhrase,
                    "fieldPattern" to it.fieldPattern, "isActive" to it.isActive
                )
            }
        )
    )

    fun decode(text: String): DecodeResult {
        val root = try {
            MiniJson.parse(text)
        } catch (e: IllegalArgumentException) {
            return DecodeResult.Error("This is not a Seal backup file (${e.message}).")
        }
        val m = root.asMap() ?: return DecodeResult.Error("This is not a Seal backup file.")
        if (m.str("app") != "seal") return DecodeResult.Error("This file is not a Seal backup.")
        val version = m.long("version") ?: return DecodeResult.Error("This backup has no version number.")
        if (version > VERSION) return DecodeResult.Error("This backup was made by a newer Seal. Update Seal first.")

        val c = Counter()
        val data = BackupData(
            createdAt = m.long("createdAt") ?: 0L,
            profiles = decodeRows(m, "profiles", c) { decodeProfile(it) },
            entries = decodeRows(m, "entries", c) { decodeEntry(it) },
            payeeRules = decodeRows(m, "payeeRules", c) { decodePayee(it) },
            netWorthItems = decodeRows(m, "netWorthItems", c) { decodeItem(it) },
            snapshots = decodeRows(m, "snapshots", c) { decodeSnapshot(it) },
            setAsides = decodeRows(m, "setAsides", c) { decodeSetAside(it) },
            ruleChanges = decodeRows(m, "ruleChanges", c) { decodeRuleChange(it) },
            taughtRules = decodeRows(m, "taughtRules", c) { decodeTaught(it) }
        )
        return DecodeResult.Ok(data, c.bad)
    }

    private fun realProfileType(name: String?): ProfileType? =
        enumOf<ProfileType>(name)?.takeIf { it != ProfileType.TEST }

    private fun decodeProfile(r: Map<String, Any?>): BackupProfile? {
        val type = realProfileType(r.str("type")) ?: return null
        val s = r.int("savings") ?: 0
        val re = r.int("reinvest") ?: 0
        if (!percentOk(s) || !percentOk(re) || s + re > 100) return null
        return BackupProfile(type, r.str("tillNumber"), r.str("businessName"), s, re)
    }

    private fun decodeEntry(r: Map<String, Any?>): BackupEntry? {
        val pt = realProfileType(r.str("profileType")) ?: return null
        val type = enumOf<TransactionType>(r.str("type")) ?: return null
        if (type != TransactionType.MANUAL_INCOME && type != TransactionType.MANUAL_EXPENSE) return null
        val code = r.str("code") ?: return null
        if (!code.startsWith("MANUAL-")) return null
        val amount = r.dbl("amount") ?: return null
        if (amount.isNaN() || amount <= 0.0) return null
        return BackupEntry(
            pt, code, type, amount,
            r.str("date") ?: "", r.str("time") ?: "", r.long("timestamp") ?: 0L,
            r.str("category")?.let { enumOf<Category>(it) }, r.str("note")
        )
    }

    private fun decodePayee(r: Map<String, Any?>): BackupPayeeRule? {
        val key = r.str("payeeKey")?.takeIf { it.isNotBlank() } ?: return null
        val cat = enumOf<Category>(r.str("category")) ?: return null
        return BackupPayeeRule(key, cat)
    }

    private fun decodeItem(r: Map<String, Any?>): BackupNetItem? {
        val name = r.str("name")?.takeIf { it.isNotBlank() } ?: return null
        val kind = enumOf<NetWorthKind>(r.str("kind")) ?: return null
        val value = r.dbl("value") ?: return null
        if (value.isNaN() || value < 0.0) return null
        return BackupNetItem(name, kind, value, r.str("note"), r.long("updatedAt") ?: 0L)
    }

    private fun decodeSnapshot(r: Map<String, Any?>): BackupSnapshot? {
        val at = r.long("takenAt") ?: return null
        val a = r.dbl("assets") ?: return null
        val l = r.dbl("liabilities") ?: return null
        return BackupSnapshot(at, a, l)
    }

    private fun decodeSetAside(r: Map<String, Any?>): BackupSetAside? {
        val pt = realProfileType(r.str("profileType")) ?: return null
        val day = r.str("dayKey")?.takeIf { DAY_KEY.matches(it) } ?: return null
        val saved = r.dbl("saved") ?: return null
        val re = r.dbl("reinvested") ?: return null
        if (saved < 0.0 || re < 0.0) return null
        return BackupSetAside(pt, day, saved, re, r.long("confirmedAt") ?: 0L)
    }

    private fun decodeRuleChange(r: Map<String, Any?>): BackupRuleChange? {
        val pt = realProfileType(r.str("profileType")) ?: return null
        val status = enumOf<RuleChangeStatus>(r.str("status")) ?: return null
        val os = r.int("oldSavings")
        val or = r.int("oldReinvest")
        val ns = r.int("newSavings")
        val nr = r.int("newReinvest")
        if (!percentOk(os) || !percentOk(or) || !percentOk(ns) || !percentOk(nr)) return null
        return BackupRuleChange(
            pt, os!!, or!!, ns!!, nr!!, r.str("reason") ?: "",
            r.long("requestedAt") ?: 0L, r.long("effectiveAt") ?: 0L, status
        )
    }

    private fun decodeTaught(r: Map<String, Any?>): BackupTaught? {
        val type = r.str("messageType")?.takeIf { it.isNotBlank() } ?: return null
        val phrase = r.str("signalPhrase")?.takeIf { it.isNotBlank() } ?: return null
        return BackupTaught(type, phrase, r.str("fieldPattern") ?: "{}", r.bool("isActive") ?: true)
    }
}
