package com.example.financeapp

import com.example.financeapp.data.model.Category
import com.example.financeapp.data.model.Transaction
import com.example.financeapp.data.model.TxType
import com.example.financeapp.domain.expenseOnlyIds
import com.example.financeapp.domain.spendAmount
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReimbursementTest {
    private val cats = listOf(
        Category("salud", "Salud", TxType.GASTO),
        Category("sueldo", "Sueldo", TxType.INGRESO),
        Category("varios", "Varios", "ambos"),
    ).expenseOnlyIds()
    private fun tx(type: String, cat: String, amount: Double) = Transaction(date = LocalDate(2026, 12, 3), description = "x", categoryId = cat, type = type, amount = amount)

    @Test fun reembolsoRestaDelGasto() {
        val salud = listOf(tx(TxType.GASTO, "salud", 30_000.0), tx(TxType.INGRESO, "salud", 12_000.0))
        assertEquals(18_000.0, salud.mapNotNull { it.spendAmount(cats) }.sum(), 0.0)
    }

    @Test fun ingresosNormalesNoCuentan() {
        assertNull(tx(TxType.INGRESO, "sueldo", 1_216_035.0).spendAmount(cats))
        assertNull(tx(TxType.INGRESO, "varios", 5_000.0).spendAmount(cats)) // "ambos" = ingreso real
    }
}
