package com.fitaa.seal.export

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.fitaa.seal.data.AppDatabase
import com.fitaa.seal.data.ParsingRule
import com.fitaa.seal.data.PayeeRule
import com.fitaa.seal.data.Percents
import com.fitaa.seal.data.NetWorthItem
import com.fitaa.seal.data.NetWorthSnapshot
import com.fitaa.seal.data.Profile
import com.fitaa.seal.data.ProfileType
import com.fitaa.seal.data.RuleChange
import com.fitaa.seal.data.RuleChangeStatus
import com.fitaa.seal.data.SetAside
import com.fitaa.seal.data.Transaction
import com.fitaa.seal.data.TxSource
import com.fitaa.seal.sms.TaughtRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

data class RestoreSummary(val added: Int, val skipped: Int, val bad: Int) {
    fun text(): String =
        "Restore finished: $added added, $skipped already in Seal and left alone" +
            (if (bad > 0) ", $bad unreadable rows ignored." else ".")
}

object BackupRepository {
    private const val MAX_BYTES = 20 * 1024 * 1024

    suspend fun collect(db: AppDatabase, now: Long): BackupData = withContext(Dispatchers.IO) {
        val x = db.extrasDao()
        val profiles = db.profileDao().getAll().filter { it.type != ProfileType.TEST }
        val typeOf = profiles.associate { it.id to it.type }
        BackupData(
            createdAt = now,
            profiles = profiles.map {
                BackupProfile(it.type, it.tillNumber, it.businessName, it.savingsPercent, it.reinvestPercent)
            },
            entries = x.manualTransactions().mapNotNull { t ->
                val pt = typeOf[t.profileId] ?: return@mapNotNull null
                BackupEntry(pt, t.code, t.type, t.amount, t.date, t.time, t.timestamp, t.category, t.note)
            },
            payeeRules = x.payeeRules().map { BackupPayeeRule(it.payeeKey, it.category) },
            netWorthItems = x.netWorthItems().map { BackupNetItem(it.name, it.kind, it.value, it.note, it.updatedAt) },
            snapshots = x.netWorthSnapshots().map { BackupSnapshot(it.takenAt, it.assets, it.liabilities) },
            setAsides = x.setAsides().mapNotNull { s ->
                val pt = typeOf[s.profileId] ?: return@mapNotNull null
                BackupSetAside(pt, s.dayKey, s.saved, s.reinvested, s.confirmedAt)
            },
            ruleChanges = x.ruleChanges().filter { it.status != RuleChangeStatus.PENDING }.mapNotNull { c ->
                val pt = typeOf[c.profileId] ?: return@mapNotNull null
                BackupRuleChange(
                    pt, c.oldSavings, c.oldReinvest, c.newSavings, c.newReinvest,
                    c.reason, c.requestedAt, c.effectiveAt, c.status
                )
            },
            taughtRules = x.parsingRules().map { BackupTaught(it.messageType, it.signalPhrase, it.fieldPattern, it.isActive) }
        )
    }

    suspend fun save(ctx: Context, db: AppDatabase, uri: Uri): String = withContext(Dispatchers.IO) {
        val data = collect(db, System.currentTimeMillis())
        val bytes = BackupCodec.encode(data).toByteArray(Charsets.UTF_8)
        val out = ctx.contentResolver.openOutputStream(uri, "wt") ?: error("Could not open the file")
        out.use { it.write(bytes) }
        "Backup saved: ${data.count()} items. The file is not encrypted, so keep it somewhere private."
    }

    suspend fun read(ctx: Context, uri: Uri): DecodeResult = withContext(Dispatchers.IO) {
        val input = ctx.contentResolver.openInputStream(uri)
            ?: return@withContext DecodeResult.Error("Could not open that file.")
        val buffer = ByteArrayOutputStream()
        input.use { s ->
            val chunk = ByteArray(8192)
            var total = 0
            while (true) {
                val n = s.read(chunk)
                if (n < 0) break
                total += n
                if (total > MAX_BYTES) return@withContext DecodeResult.Error("That file is too large to be a Seal backup.")
                buffer.write(chunk, 0, n)
            }
        }
        BackupCodec.decode(buffer.toString("UTF-8"))
    }

    /** Adds what is missing. Never deletes and never overwrites. */
    suspend fun restore(db: AppDatabase, data: BackupData, bad: Int): RestoreSummary = withContext(Dispatchers.IO) {
        val summary = db.withTransaction {
            var added = 0
            var skipped = 0
            val x = db.extrasDao()
            val existing = db.profileDao().getAll().filter { it.type != ProfileType.TEST }
            val idOf = HashMap<ProfileType, Long>()
            for (t in listOf(ProfileType.TILL, ProfileType.PERSONAL)) {
                existing.firstOrNull { it.type == t }?.let { idOf[t] = it.id }
            }

            for (bp in data.profiles) {
                val cur = existing.firstOrNull { it.type == bp.type }
                if (cur == null) {
                    idOf[bp.type] = db.profileDao().insert(
                        Profile(
                            tillNumber = bp.tillNumber, businessName = bp.businessName, type = bp.type,
                            savingsPercent = bp.savings, reinvestPercent = bp.reinvest
                        )
                    )
                } else {
                    val raised = BackupMerge.percentsToApply(
                        Percents(cur.savingsPercent, cur.reinvestPercent), Percents(bp.savings, bp.reinvest)
                    )
                    if (raised != null) db.allocationDao().setPercents(cur.id, raised.savings, raised.reinvest)
                }
            }

            for (e in data.entries) {
                val pid = idOf[e.profileType]
                if (pid == null) {
                    skipped++
                    continue
                }
                val id = db.transactionDao().insert(
                    Transaction(
                        profileId = pid, code = e.code, type = e.type, amount = e.amount,
                        date = e.date, time = e.time, rawMessage = e.note ?: "", timestamp = e.timestamp,
                        category = e.category, source = TxSource.MANUAL, note = e.note
                    )
                )
                if (id == -1L) skipped++ else added++
            }

            for (p in data.payeeRules) {
                if (db.payeeRuleDao().find(p.payeeKey) == null) {
                    db.payeeRuleDao().upsert(PayeeRule(payeeKey = p.payeeKey, category = p.category))
                    db.transactionDao().categoriseUntaggedPayee(p.payeeKey, p.category)
                    added++
                } else {
                    skipped++
                }
            }

            val haveItems = x.netWorthItems().map { it.kind to it.name.lowercase() }.toHashSet()
            for (i in data.netWorthItems) {
                if (haveItems.add(i.kind to i.name.lowercase())) {
                    db.netWorthDao().insertItem(
                        NetWorthItem(name = i.name, kind = i.kind, value = i.value, note = i.note, updatedAt = i.updatedAt)
                    )
                    added++
                } else {
                    skipped++
                }
            }

            val haveSnaps = x.netWorthSnapshots().map { it.takenAt }.toHashSet()
            for (s in data.snapshots) {
                if (haveSnaps.add(s.takenAt)) {
                    db.netWorthDao().insertSnapshot(NetWorthSnapshot(takenAt = s.takenAt, assets = s.assets, liabilities = s.liabilities))
                    added++
                } else {
                    skipped++
                }
            }

            for (s in data.setAsides) {
                val pid = idOf[s.profileType]
                if (pid == null) {
                    skipped++
                    continue
                }
                if (db.allocationDao().findSetAside(pid, s.dayKey) == null) {
                    db.allocationDao().insertSetAside(
                        SetAside(profileId = pid, dayKey = s.dayKey, saved = s.saved, reinvested = s.reinvested, confirmedAt = s.confirmedAt)
                    )
                    added++
                } else {
                    skipped++
                }
            }

            val haveChanges = x.ruleChanges().map { it.profileId to it.requestedAt }.toHashSet()
            for (c in data.ruleChanges) {
                val pid = idOf[c.profileType]
                if (pid == null || c.status == RuleChangeStatus.PENDING) {
                    skipped++
                    continue
                }
                if (haveChanges.add(pid to c.requestedAt)) {
                    db.allocationDao().insertChange(
                        RuleChange(
                            profileId = pid, oldSavings = c.oldSavings, oldReinvest = c.oldReinvest,
                            newSavings = c.newSavings, newReinvest = c.newReinvest, reason = c.reason,
                            requestedAt = c.requestedAt, effectiveAt = c.effectiveAt, status = c.status
                        )
                    )
                    added++
                } else {
                    skipped++
                }
            }

            val haveRules = x.parsingRules().map { it.messageType to it.signalPhrase }.toHashSet()
            for (r in data.taughtRules) {
                if (haveRules.add(r.messageType to r.signalPhrase)) {
                    db.taughtRuleDao().insert(
                        ParsingRule(messageType = r.messageType, signalPhrase = r.signalPhrase, fieldPattern = r.fieldPattern, isActive = r.isActive)
                    )
                    added++
                } else {
                    skipped++
                }
            }
            RestoreSummary(added, skipped, bad)
        }
        TaughtRules.invalidate()
        summary
    }
}
