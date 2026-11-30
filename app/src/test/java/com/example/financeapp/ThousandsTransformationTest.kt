package com.example.financeapp

import com.example.financeapp.util.ThousandsTransformation as T
import org.junit.Assert.assertEquals
import org.junit.Test

class ThousandsTransformationTest {
    @Test fun formats() {
        assertEquals("", T.format(""))
        assertEquals("999", T.format("999"))
        assertEquals("1.000", T.format("1000"))
        assertEquals("1.216.035", T.format("1216035"))
        assertEquals("-458.500", T.format("-458500"))
    }

    @Test fun cursorAtEndStaysAtEnd() {
        // El bug: al escribir el 4° dígito aparece un punto y el cursor quedaba antes del último número.
        for (raw in listOf("1", "12", "123", "1234", "12345", "123456", "1234567", "-458500")) {
            assertEquals(raw, T.format(raw).length, T.toTransformed(raw, raw.length))
        }
    }

    @Test fun mappingIsConsistentBothWays() {
        val raw = "1216035"; val f = T.format(raw) // 1.216.035
        for (o in 0..raw.length) assertEquals(o, T.toOriginal(f, T.toTransformed(raw, o)))
        assertEquals(2, T.toTransformed(raw, 1)) // después del "1" viene el punto: cursor tras "1."
        assertEquals(1, T.toOriginal(f, 2))
    }
}
