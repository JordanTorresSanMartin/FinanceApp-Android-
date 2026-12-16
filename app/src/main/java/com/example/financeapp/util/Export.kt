package com.example.financeapp.util

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.financeapp.data.model.Category
import com.example.financeapp.data.model.Transaction
import com.example.financeapp.data.model.TxType
import com.example.financeapp.domain.toIncomes
import com.example.financeapp.domain.toSpends
import java.io.File

/** CSV para Excel en español: separador ";", BOM UTF-8 y montos sin puntos (se leen como número). */
fun transactionsCsv(txs: List<Transaction>, categories: List<Category>): String {
    val names = categories.associate { it.id to it.name }
    fun cell(s: String?) = s.orEmpty().let { if (it.any { c -> c == ';' || c == '"' || c == '\n' || c == '\r' }) "\"" + it.replace("\"", "\"\"") + "\"" else it }
    return buildString {
        append('﻿')
        append("Fecha;Descripción;Categoría;Tipo;Monto;Notas\r\n")
        txs.sortedBy { it.date }.forEach { t ->
            append(listOf(
                t.date.toString(), cell(t.description), cell(t.categories?.name ?: names[t.categoryId]),
                if (t.type == TxType.INGRESO) "Ingreso" else "Gasto", t.amount.toLong().toString(), cell(t.notes),
            ).joinToString(";"))
            append("\r\n")
        }
    }
}

object Exporter {
    private fun file(context: Context, name: String) = File(context.cacheDir, "shared/$name").apply { parentFile?.mkdirs() }
    private fun uri(context: Context, f: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.files", f)

    fun csv(context: Context, txs: List<Transaction>, categories: List<Category>, label: String): Uri {
        val f = file(context, "movimientos-$label.csv")
        f.writeText(transactionsCsv(txs, categories), Charsets.UTF_8)
        return uri(context, f)
    }

    /** Resumen en PDF (A4): totales, gastos por categoría y la lista de movimientos. */
    fun pdf(context: Context, txs: List<Transaction>, categories: List<Category>, title: String, label: String): Uri {
        val spends = toSpends(txs, categories)
        val income = toIncomes(txs, categories).sumOf { it.amount }
        val expense = spends.sumOf { it.amount }
        val byCat = spends.groupBy { it.category }.mapValues { (_, l) -> l.sumOf { it.amount } }.filterValues { it > 0 }
            .entries.sortedByDescending { it.value }
        val names = categories.associate { it.id to it.name }

        val doc = PdfDocument()
        val w = 595; val h = 842; val m = 40f
        val text = Paint().apply { isAntiAlias = true; textSize = 10f }
        val bold = Paint(text).apply { typeface = Typeface.DEFAULT_BOLD }
        val big = Paint(bold).apply { textSize = 20f }
        val grey = Paint(text).apply { color = 0xFF666666.toInt() }
        val right = { p: Paint -> Paint(p).apply { textAlign = Paint.Align.RIGHT } }
        var pageNo = 0
        var page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, ++pageNo).create())
        var y = m + 10
        fun ensure(space: Float) {
            if (y + space <= h - m) return
            doc.finishPage(page)
            page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, ++pageNo).create())
            y = m + 10
        }
        fun clip(s: String, max: Int) = if (s.length > max) s.take(max - 1) + "…" else s
        val c = { page.canvas }

        c().drawText(title, m, y + 10, big); y += 30
        c().drawText("FinanceApp · ${txs.size} movimientos", m, y, grey); y += 26
        listOf("Ingresos" to income, "Gastos" to expense, "Diferencia" to income - expense).forEach { (k, v) ->
            c().drawText(k, m, y, text); c().drawText(formatMoneyRaw(v), w - m, y, right(bold)); y += 16
        }
        if (income > 0) { c().drawText("Ahorro", m, y, text); c().drawText("${((income - expense) / income * 100).toInt()}%", w - m, y, right(bold)); y += 16 }
        y += 14

        if (byCat.isNotEmpty()) {
            c().drawText("Gastos por categoría", m, y, bold); y += 18
            byCat.forEach { (cat, v) ->
                ensure(16f)
                c().drawText(clip(cat, 50), m, y, text)
                c().drawText(if (expense > 0) "${(v / expense * 100).toInt()}%" else "", w - m - 110, y, right(grey))
                c().drawText(formatMoneyRaw(v), w - m, y, right(text)); y += 15
            }
            y += 14
        }

        ensure(40f)
        c().drawText("Movimientos", m, y, bold); y += 18
        txs.sortedBy { it.date }.forEach { t ->
            ensure(15f)
            val sign = if (t.type == TxType.INGRESO) "+" else "-"
            c().drawText(t.date.toString(), m, y, grey)
            c().drawText(clip(t.description, 42), m + 70, y, text)
            c().drawText(clip(t.categories?.name ?: names[t.categoryId] ?: "", 22), m + 330, y, grey)
            c().drawText(sign + formatMoneyRaw(t.amount), w - m, y, right(text)); y += 14
        }
        doc.finishPage(page)

        val f = file(context, "resumen-$label.pdf")
        f.outputStream().use { doc.writeTo(it) }
        doc.close()
        return uri(context, f)
    }

    fun share(context: Context, uri: Uri, mime: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            // ClipData: el permiso de lectura llega también al selector (vista previa) y a la app elegida.
            clipData = android.content.ClipData.newRawUri("", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(send, "Compartir").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
    }
}
