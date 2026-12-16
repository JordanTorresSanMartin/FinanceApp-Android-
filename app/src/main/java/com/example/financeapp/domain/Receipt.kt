package com.example.financeapp.domain

import java.text.Normalizer
import java.time.LocalDate

/** Lo que se pudo leer de una boleta; lo que falta queda en null y el usuario lo completa. */
data class ReceiptData(val total: Long?, val date: LocalDate?, val merchant: String?)

private val AMOUNT = Regex("(?<![\\d.,])\\$?\\s?(\\d{1,3}(?:[.,]\\d{3})+|\\d{3,7})(?:,\\d{2})?(?![\\d.,]*\\d)")
private val DATE = Regex("(?<!\\d)(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{4}|\\d{2})(?!\\d)")
private val NOT_TOTAL = Regex("SUBTOTAL|SUB TOTAL|NETO|IVA|DESCUENTO|DSCTO|AHORRO|VUELTO|EXENTO|ITEMS|ARTICULOS|PRODUCTOS")
private val NOT_MERCHANT = Regex("RUT|R\\.U\\.T|BOLETA|FACTURA|ELECTRONICA|SII|GIRO|DIRECCION|FONO|TEL|CASA MATRIZ|SUCURSAL|WWW|HTTP|@|S\\.I\\.I")

private fun norm(s: String) = Normalizer.normalize(s.uppercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").trim()

private fun amounts(line: String): List<Long> =
    AMOUNT.findAll(line).mapNotNull { it.groupValues[1].replace(".", "").replace(",", "").toLongOrNull() }.toList()

/**
 * Lee el texto de una boleta chilena (líneas del OCR, en orden). Total = el mayor monto en una línea
 * "TOTAL" (o en las 2 siguientes, porque el OCR suele separar etiqueta y número), ignorando subtotal,
 * neto, IVA, descuentos y vuelto. Sin línea TOTAL, el mayor monto con "$".
 */
fun parseReceipt(lines: List<String>, today: LocalDate = LocalDate.now()): ReceiptData {
    val n = lines.map(::norm).filter { it.isNotEmpty() }

    val totals = n.flatMapIndexed { i, l ->
        if ("TOTAL" !in l || NOT_TOTAL.containsMatchIn(l)) emptyList()
        else amounts(l).ifEmpty { n.drop(i + 1).take(2).firstOrNull { amounts(it).isNotEmpty() && !NOT_TOTAL.containsMatchIn(it) }?.let(::amounts).orEmpty() }
    }
    val total = (totals.ifEmpty { n.filter { '$' in it && !NOT_TOTAL.containsMatchIn(it) }.flatMap(::amounts) })
        .filter { it in 10..50_000_000 }.maxOrNull()

    val date = n.firstNotNullOfOrNull { l ->
        DATE.findAll(l).firstNotNullOfOrNull { m ->
            val (d, mo, y) = m.destructured
            val year = if (y.length == 2) 2000 + y.toInt() else y.toInt()
            runCatching { LocalDate.of(year, mo.toInt(), d.toInt()) }.getOrNull()
                ?.takeIf { !it.isAfter(today) && it.isAfter(today.minusYears(2)) }
        }
    }

    val merchant = n.take(6).firstOrNull { l ->
        '$' !in l && !NOT_MERCHANT.containsMatchIn(l) && l.count { it.isLetter() } >= 3 && l.count { it.isDigit() } <= l.length / 3
    }?.lowercase()?.split(Regex("\\s+"))?.joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }?.take(40)

    return ReceiptData(total, date, merchant)
}
