package com.example.financeapp

import com.example.financeapp.data.model.Category
import com.example.financeapp.data.model.Transaction
import com.example.financeapp.data.model.TxType
import com.example.financeapp.util.transactionsCsv
import org.junit.Assert.assertEquals
import org.junit.Test

class ExportTest {
    @Test fun csvEscapesAndSortsByDate() {
        val cats = listOf(Category(id = "c1", name = "Comida", type = TxType.GASTO))
        val txs = listOf(
            Transaction(date = kotlinx.datetime.LocalDate(2026, 12, 5), description = "Sueldo", type = TxType.INGRESO, amount = 1_000_000.0),
            Transaction(date = kotlinx.datetime.LocalDate(2026, 12, 1), description = "Pan; \"marraqueta\"", categoryId = "c1", type = TxType.GASTO, amount = 2_350.0),
        )
        val lines = transactionsCsv(txs, cats).removePrefix("﻿").split("\r\n")
        assertEquals("Fecha;Descripción;Categoría;Tipo;Monto;Notas", lines[0])
        assertEquals("2026-12-01;\"Pan; \"\"marraqueta\"\"\";Comida;Gasto;2350;", lines[1])
        assertEquals("2026-12-05;Sueldo;;Ingreso;1000000;", lines[2])
    }
}
