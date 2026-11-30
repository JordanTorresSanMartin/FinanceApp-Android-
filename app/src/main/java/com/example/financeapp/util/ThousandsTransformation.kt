package com.example.financeapp.util

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

/**
 * Muestra "1234567" como "1.234.567" mientras se escribe, SIN mover el cursor.
 * El campo guarda solo dígitos (y un "-" inicial opcional); los puntos solo se dibujan.
 * (Antes el valor ya venía con puntos y el cursor quedaba corrido una posición a la izquierda.)
 */
object ThousandsTransformation : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val out = format(raw)
        return TransformedText(AnnotatedString(out), object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int = toTransformed(raw, offset)
            override fun transformedToOriginal(offset: Int): Int = toOriginal(out, offset)
        })
    }

    fun format(raw: String): String {
        val neg = raw.startsWith("-")
        val d = if (neg) raw.drop(1) else raw
        val sb = StringBuilder(if (neg) "-" else "")
        d.forEachIndexed { i, c ->
            sb.append(c)
            val rest = d.length - i - 1
            if (rest > 0 && rest % 3 == 0) sb.append('.')
        }
        return sb.toString()
    }

    /** Posición en el texto crudo → posición en el texto con puntos. */
    fun toTransformed(raw: String, offset: Int): Int {
        val neg = raw.startsWith("-")
        val digits = raw.length - if (neg) 1 else 0
        val before = (offset - if (neg) 1 else 0).coerceIn(0, digits)
        // Un punto va después del dígito k (1-based) si quedan múltiplo de 3 dígitos a su derecha.
        val dots = (1..before).count { k -> val rest = digits - k; rest > 0 && rest % 3 == 0 }
        return offset + dots
    }

    /** Posición en el texto con puntos → posición en el texto crudo (se descuentan los puntos). */
    fun toOriginal(formatted: String, offset: Int): Int =
        offset.coerceIn(0, formatted.length).let { o -> o - formatted.take(o).count { it == '.' } }
}
