package com.example.financeapp

import com.example.financeapp.domain.parseReceipt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class ReceiptTest {
    private val today = LocalDate.of(2026, 12, 16)

    @Test fun supermarketWithDiscountAndChange() {
        val r = parseReceipt(
            listOf(
                "SUPERMERCADO LÍDER", "R.U.T: 76.042.014-K", "BOLETA ELECTRONICA N° 123456",
                "Fecha: 14/12/2026 18:32", "LECHE 1L   $1.190", "PAN   $2.350",
                "SUBTOTAL  $15.480", "DESCUENTO  $1.000", "TOTAL  $14.480", "EFECTIVO $20.000", "VUELTO $5.520",
            ),
            today,
        )
        assertEquals(14_480L, r.total)
        assertEquals(LocalDate.of(2026, 12, 14), r.date)
        assertEquals("Supermercado Lider", r.merchant)
    }

    @Test fun labelAndAmountOnSeparateLines() {
        val r = parseReceipt(listOf("Café Altura", "12-11-26", "TOTAL A PAGAR", "$ 4.500"), today)
        assertEquals(4_500L, r.total)
        assertEquals(LocalDate.of(2026, 11, 12), r.date)
        assertEquals("Cafe Altura", r.merchant)
    }

    @Test fun fallsBackToBiggestDollarAmountAndIgnoresFutureDates() {
        val r = parseReceipt(listOf("123456", "Bebida $1.500", "Sandwich $3.990", "Vence 01/01/2030"), today)
        assertEquals(3_990L, r.total)
        assertNull(r.date)
        assertNull(r.merchant) // líneas con montos no son el comercio
    }

    @Test fun nothingReadable() {
        val r = parseReceipt(listOf("12", "--"), today)
        assertNull(r.total); assertNull(r.date); assertNull(r.merchant)
    }

    @Test fun decimalsAndTipLine() =
        assertEquals(25_300L, parseReceipt(listOf("Restaurant", "Total 23.000,00", "Total con propina 25.300"), today).total)
}
