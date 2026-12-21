package com.fitaa.seal.data

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class CashFlowTest {
    private val till = 1L
    private val personal = 2L
    private val types = mapOf(till to ProfileType.TILL, personal to ProfileType.PERSONAL, 9L to ProfileType.TEST)

    private fun tx(
        profile: Long, code: String, type: TransactionType, amount: Double, cost: Double? = null,
        category: Category? = null, key: String? = null, name: String? = null,
        source: TxSource = TxSource.SMS, status: TransactionStatus = TransactionStatus.NONE
    ) = Transaction(
        profileId = profile, code = code, type = type, amount = amount, cost = cost,
        category = category, payeeKey = key, counterpartyName = name, source = source,
        status = status, date = "", time = "", rawMessage = ""
    )

    private fun near(label: String, expected: Double, actual: Double) =
        assertTrue("$label expected $expected but was $actual", abs(expected - actual) < 1e-9)

    private val rows = listOf(
        tx(till, "A1", TransactionType.TILL_RECEIVED, 500.0, cost = 0.0, category = Category.INCOME),
        tx(till, "A2", TransactionType.TILL_RECEIVED, 100.0, category = Category.INCOME),
        // you paid your own till: the same code on both profiles
        tx(personal, "OWN1", TransactionType.TILL_PAYMENT_MADE, 6.0, cost = 0.0, key = "my till", name = "ME"),
        tx(till, "OWN1", TransactionType.TILL_RECEIVED, 6.0, category = Category.INCOME),
        tx(personal, "P1", TransactionType.PERSONAL_RECEIVED, 1000.0, category = Category.INCOME),
        tx(personal, "P2", TransactionType.SENT_TO_PERSON, 300.0, cost = 7.0, category = Category.ESSENTIAL, key = "0700000001"),
        tx(personal, "P3", TransactionType.PAYBILL_PAYMENT, 200.0, cost = 0.0, key = "bank|1", name = "Bank"),
        tx(personal, "P4", TransactionType.AIRTIME_PURCHASE, 50.0, key = "airtime"),
        // Fuliza: the 20 borrowed is financing, only the 0.20 fee is a cost
        tx(personal, "F1", TransactionType.FULIZA_DRAW, 20.0, cost = 0.20, category = Category.DEBT_SERVICING),
        // own money moving between own accounts
        tx(personal, "M1", TransactionType.MSHWARI_TO_MPESA, 30.0, cost = 0.0),
        // a test profile never counts
        tx(9L, "T1", TransactionType.TILL_RECEIVED, 99999.0),
        // reversed away
        tx(till, "R1", TransactionType.TILL_RECEIVED, 400.0, status = TransactionStatus.CONFIRMED),
        // cash gig income typed by hand, and cash spent
        tx(personal, "MAN1", TransactionType.MANUAL_INCOME, 2000.0, category = Category.INCOME, source = TxSource.MANUAL),
        tx(personal, "MAN2", TransactionType.MANUAL_EXPENSE, 80.0, category = Category.DISCRETIONARY, source = TxSource.MANUAL)
    )
    private val transfers = setOf("OWN1")

    @Test fun combinedLeavesOutTransfersTestsAndReversals() {
        val r = CashFlow.compute(rows, types, transfers, FlowScope.COMBINED)
        near("in", 500.0 + 100.0 + 1000.0 + 2000.0, r.moneyIn)
        near("essential", 300.0, r.essential)
        near("debt servicing (fuliza fee only)", 0.20, r.debtServicing)
        near("discretionary", 80.0, r.discretionary)
        near("untagged", 200.0 + 50.0, r.untagged)
        near("fees", 7.0, r.fees)
        assertEquals(2, r.transferRows)                        // both sides of OWN1
        near("surplus", 3600.0 - (300.0 + 0.20 + 80.0 + 250.0 + 7.0), r.surplus)
    }

    @Test fun tillScopeSeesOnlyCustomerMoney() {
        val r = CashFlow.compute(rows, types, transfers, FlowScope.TILL)
        near("in", 600.0, r.moneyIn)
        near("out", 0.0, r.moneyOut)
    }

    @Test fun personalScope() {
        val r = CashFlow.compute(rows, types, transfers, FlowScope.PERSONAL)
        near("in", 3000.0, r.moneyIn)
        near("untagged", 250.0, r.untagged)
    }

    @Test fun untaggedPayeesAreRankedAndExcludeTransfersAndTaggedSpending() {
        val list = CashFlow.untaggedPayees(rows, types, transfers, FlowScope.COMBINED, 10)
        assertEquals(listOf("bank|1", "airtime"), list.map { it.key })
        near("bank total", 200.0, list[0].total)
        assertEquals("Bank", list[0].name)
        assertEquals("airtime", list[1].name)                  // falls back to the key when there is no name
    }

    @Test fun periodRanges() {
        val zone = ZoneId.of("Africa/Nairobi")
        val today = LocalDate.of(2026, 12, 13)
        val (s0, e0) = Periods.range(Period.TODAY, today, zone)
        assertEquals(24L * 60 * 60 * 1000, e0 - s0)
        val (s7, e7) = Periods.range(Period.LAST_7_DAYS, today, zone)
        assertEquals(7L * 24 * 60 * 60 * 1000, e7 - s7)
        val (s30, e30) = Periods.range(Period.LAST_30_DAYS, today, zone)
        assertEquals(30L * 24 * 60 * 60 * 1000, e30 - s30)
        val (sm, em) = Periods.range(Period.THIS_MONTH, today, zone)
        assertEquals(13L * 24 * 60 * 60 * 1000, em - sm)       // Dec 1 .. start of Dec 14
        assertEquals(e0, em)
    }
}
