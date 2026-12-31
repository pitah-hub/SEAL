package com.fitaa.seal.data

/** Pure maths for recording a Fuliza repayment. Money is rounded to cents. */
object FulizaPayoff {
    data class Result(val paid: Double, val debtLeft: Double, val sourceLeft: Double)

    private fun cents(x: Double) = Math.round(x * 100) / 100.0

    /** null when the amount is not positive. Never pays more than is owed or held. */
    fun apply(debt: Double, available: Double, amount: Double): Result? {
        val paid = cents(minOf(amount, debt, available))
        if (!(paid > 0)) return null
        return Result(paid, cents(debt - paid), cents(available - paid))
    }
}
