package com.example.financeapp.domain

import com.example.financeapp.data.model.Category
import com.example.financeapp.data.model.Transaction
import com.example.financeapp.data.model.TxType

/** Ids de categorías solo de gasto: un ingreso en una de ellas es un reembolso. */
fun List<Category>.expenseOnlyIds(): Set<String> = filter { it.type == TxType.GASTO }.mapNotNull { it.id }.toSet()

/**
 * Cuánto suma esta transacción al gasto de su categoría: gasto = +monto; reembolso (ingreso en una
 * categoría solo de gasto, ej. el seguro devuelve parte de un remedio en Salud) = −monto; otro = null.
 */
fun Transaction.spendAmount(expenseOnly: Set<String>): Double? = when {
    type == TxType.GASTO -> amount
    type == TxType.INGRESO && categoryId in expenseOnly -> -amount
    else -> null
}
