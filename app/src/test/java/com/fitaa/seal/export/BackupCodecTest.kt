package com.fitaa.seal.export

import com.fitaa.seal.data.Category
import com.fitaa.seal.data.NetWorthKind
import com.fitaa.seal.data.Percents
import com.fitaa.seal.data.ProfileType
import com.fitaa.seal.data.RuleChangeStatus
import com.fitaa.seal.data.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {
    private val sample = BackupData(
        createdAt = 1_765_000_000_000L,
        profiles = listOf(
            BackupProfile(ProfileType.TILL, "123456", "My Shop", 31, 25),
            BackupProfile(ProfileType.PERSONAL, null, "Personal M-PESA", 0, 0)
        ),
        entries = listOf(
            BackupEntry(ProfileType.PERSONAL, "MANUAL-1", TransactionType.MANUAL_EXPENSE, 250.5, "15/12/26", "", 1_765_000_000_001L, Category.ESSENTIAL, "lunch, \"special\""),
            BackupEntry(ProfileType.PERSONAL, "MANUAL-2", TransactionType.MANUAL_INCOME, 1000.0, "16/12/26", "", 1_765_000_000_002L, Category.INCOME, null)
        ),
        payeeRules = listOf(BackupPayeeRule("kplc", Category.ESSENTIAL)),
        netWorthItems = listOf(BackupNetItem("Cash box", NetWorthKind.CASH, 5000.0, "drawer", 10L)),
        snapshots = listOf(BackupSnapshot(20L, 20700.0, 3047.42)),
        setAsides = listOf(BackupSetAside(ProfileType.TILL, "2026-12-15", 300.0, 200.0, 30L)),
        ruleChanges = listOf(BackupRuleChange(ProfileType.TILL, 40, 25, 31, 25, "lowered for rent", 40L, 50L, RuleChangeStatus.APPLIED)),
        taughtRules = listOf(BackupTaught("AIRTIME_PURCHASE", "widget subscription", "{}", true))
    )

    @Test fun everythingRoundTrips() {
        val result = BackupCodec.decode(BackupCodec.encode(sample))
        assertEquals(DecodeResult.Ok(sample, 0), result)
        assertEquals(8, sample.count())
    }

    @Test fun anEmptyBackupRoundTrips() {
        val empty = BackupData(createdAt = 5L)
        assertEquals(DecodeResult.Ok(empty, 0), BackupCodec.decode(BackupCodec.encode(empty)))
    }

    @Test fun notJsonIsAnError() {
        assertTrue(BackupCodec.decode("hello") is DecodeResult.Error)
        assertTrue(BackupCodec.decode("[1,2]") is DecodeResult.Error)
    }

    @Test fun otherAppsAndNewerVersionsAreRefused() {
        assertTrue(BackupCodec.decode("""{"app":"other","version":1}""") is DecodeResult.Error)
        assertTrue(BackupCodec.decode("""{"app":"seal"}""") is DecodeResult.Error)
        assertTrue(BackupCodec.decode("""{"app":"seal","version":99}""") is DecodeResult.Error)
    }

    @Test fun badRowsAreDroppedAndCounted() {
        val json = """
            {"app":"seal","version":1,"createdAt":1,
             "profiles":[{"type":"TEST","savings":0,"reinvest":0},{"type":"TILL","savings":60,"reinvest":50}],
             "entries":[
               {"profileType":"PERSONAL","code":"MANUAL-1","type":"MANUAL_EXPENSE","amount":10.0},
               {"profileType":"PERSONAL","code":"AB12CD34EF","type":"MANUAL_EXPENSE","amount":10.0},
               {"profileType":"PERSONAL","code":"MANUAL-3","type":"TILL_RECEIVED","amount":10.0},
               {"profileType":"PERSONAL","code":"MANUAL-4","type":"MANUAL_INCOME","amount":-5.0}
             ],
             "setAsides":[{"profileType":"TILL","dayKey":"15 Dec","saved":1.0,"reinvested":1.0}],
             "netWorthItems":[{"name":" ","kind":"CASH","value":1.0},{"name":"ok","kind":"NOT_A_KIND","value":1.0}]}
        """.trimIndent()
        val r = BackupCodec.decode(json) as DecodeResult.Ok
        assertEquals(1, r.data.entries.size)
        assertEquals("MANUAL-1", r.data.entries[0].code)
        assertTrue(r.data.profiles.isEmpty())
        assertTrue(r.data.setAsides.isEmpty())
        assertTrue(r.data.netWorthItems.isEmpty())
        assertEquals(8, r.badRows)
    }

    @Test fun restoreCanRaisePercentsButNeverLowerThem() {
        val cur = Percents(30, 20)
        assertEquals(Percents(40, 20), BackupMerge.percentsToApply(cur, Percents(40, 20)))
        assertEquals(Percents(30, 25), BackupMerge.percentsToApply(cur, Percents(30, 25)))
        assertNull(BackupMerge.percentsToApply(cur, Percents(10, 20)))
        assertNull(BackupMerge.percentsToApply(cur, Percents(40, 10)))
        assertNull(BackupMerge.percentsToApply(cur, Percents(30, 20)))
        assertNull(BackupMerge.percentsToApply(cur, Percents(80, 40)))
    }
}
