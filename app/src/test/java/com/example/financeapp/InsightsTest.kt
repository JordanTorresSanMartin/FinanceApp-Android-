package com.example.financeapp

import com.example.financeapp.data.model.Transaction
import com.example.financeapp.data.model.TxType
import com.example.financeapp.domain.RECURRING_NOTE
import com.example.financeapp.domain.Spend
import com.example.financeapp.domain.Tone
import com.example.financeapp.domain.answerQuestion
import com.example.financeapp.domain.detectSubscriptions
import com.example.financeapp.domain.monthInsights
import com.example.financeapp.domain.monthlyNeeded
import com.example.financeapp.domain.numbersAreGrounded
import com.example.financeapp.domain.parsePeriod
import com.example.financeapp.domain.savingsPlan
import com.example.financeapp.domain.text
import com.example.financeapp.domain.unusualSpends
import com.example.financeapp.domain.weekSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class InsightsTest {
    private fun s(date: String, cat: String, amount: Double, desc: String = cat, fixed: Boolean = false) =
        Spend(LocalDate.parse(date), desc, cat, null, amount, fixed = fixed)

    private fun tx(date: String, desc: String, amount: Double, notes: String? = null, type: String = TxType.GASTO) =
        Transaction(date = kotlinx.datetime.LocalDate.parse(date), description = desc, type = type, amount = amount, notes = notes)

    // ── monthInsights ──
    private val history = listOf(
        // sep, oct, nov: comida 30.000 al día 10 de cada mes, ropa 50.000
        s("2026-09-05", "Comida", 30_000.0), s("2026-10-05", "Comida", 30_000.0), s("2026-11-05", "Comida", 30_000.0),
        s("2026-09-08", "Ropa", 50_000.0), s("2026-10-08", "Ropa", 50_000.0), s("2026-11-08", "Ropa", 50_000.0),
        s("2026-09-25", "Comida", 20_000.0), s("2026-10-25", "Comida", 20_000.0), s("2026-11-25", "Comida", 20_000.0),
    )

    @Test fun warnsWhenCategoryAboveHabitualPaceAtSameDay() {
        val spends = history + s("2026-12-03", "Comida", 60_000.0) + s("2026-12-04", "Ropa", 10_000.0)
        val out = monthInsights(spends, YearMonth.of(2026, 12), LocalDate.of(2026, 12, 10))
        val warn = out.first()
        assertEquals(Tone.WARN, warn.tone)
        assertTrue(warn.title, warn.title.startsWith("Comida: +100%"))
        // Al día 10 la referencia es 30.000 (el gasto del 25 no cuenta todavía).
        assertTrue(warn.detail, warn.detail.contains("$30.000") && warn.detail.contains("$60.000"))
        assertTrue(out.any { it.tone == Tone.GOOD && it.title.startsWith("Ropa") })
        assertTrue(out.any { it.title.startsWith("Proyección") })
    }

    @Test fun noComparisonsWithoutHistoryButStillTopCategory() {
        val out = monthInsights(listOf(s("2026-12-03", "Comida", 10_000.0)), YearMonth.of(2026, 12), LocalDate.of(2026, 12, 10))
        assertEquals(1, out.size)
        assertTrue(out[0].title.contains("Comida"))
    }

    @Test fun bigJumpsReadAsTimesAndFixedPaymentsAreNotCompared() {
        val spends = history + s("2026-12-03", "Comida", 150_000.0) + s("2026-12-04", "Ropa", 400_000.0, fixed = true)
        val out = monthInsights(spends, YearMonth.of(2026, 12), LocalDate.of(2026, 12, 10))
        assertTrue(out.any { it.title == "Comida: 5 veces lo habitual" })
        assertFalse(out.any { it.title.startsWith("Ropa:") }) // la cuota de ropa no cuenta como "gastar de más"
    }

    @Test fun emptyMonthHasNoInsights() =
        assertTrue(monthInsights(history, YearMonth.of(2026, 12), LocalDate.of(2026, 12, 10)).isEmpty())

    // ── unusualSpends ──
    @Test fun flagsSpendThreeTimesTheMedian() {
        val spends = listOf(
            s("2026-11-01", "Ropa", 10_000.0), s("2026-11-10", "Ropa", 12_000.0), s("2026-11-20", "Ropa", 11_000.0),
            s("2026-12-05", "Ropa", 40_000.0), s("2026-12-05", "Comida", 90_000.0), // comida sin historial: no se marca
        )
        val out = unusualSpends(spends, LocalDate.of(2026, 12, 4), LocalDate.of(2026, 12, 5))
        assertEquals(1, out.size)
        assertEquals(40_000.0, out[0].first.amount, 0.1)
        assertEquals(11_000.0, out[0].second, 0.1)
    }

    @Test fun fixedPaymentsAreNeverUnusual() {
        val spends = listOf(
            s("2026-11-01", "Hogar", 10_000.0), s("2026-11-10", "Hogar", 10_000.0), s("2026-11-20", "Hogar", 10_000.0),
            s("2026-12-05", "Hogar", 400_000.0, fixed = true),
        )
        assertTrue(unusualSpends(spends, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 5)).isEmpty())
    }

    // ── detectSubscriptions ──
    @Test fun detectsMonthlyChargeWithStableAmount() {
        val txs = listOf(
            tx("2026-09-14", "SPOTIFY", 4_990.0), tx("2026-10-14", "spotify", 4_990.0),
            tx("2026-11-15", "Spotify", 5_200.0), tx("2026-12-14", "Spotify", 4_990.0),
            // supermercado: varias veces al mes, no es suscripción
            tx("2026-10-01", "Lider", 30_000.0), tx("2026-10-15", "Lider", 25_000.0), tx("2026-11-02", "Lider", 28_000.0), tx("2026-12-01", "Lider", 31_000.0),
            // ya registrado como pago fijo
            tx("2026-10-05", "Netflix", 9_000.0, RECURRING_NOTE), tx("2026-11-05", "Netflix", 9_000.0, RECURRING_NOTE), tx("2026-12-05", "Netflix", 9_000.0, RECURRING_NOTE),
        )
        val out = detectSubscriptions(txs, known = emptyList(), today = LocalDate.of(2026, 12, 16))
        assertEquals(1, out.size)
        assertEquals("Spotify", out[0].name)
        assertEquals(4_990.0, out[0].amount, 0.1)
        assertEquals(14, out[0].billingDay)
        assertEquals(4, out[0].months)
    }

    @Test fun knownNamesAndUnstableAmountsAreSkipped() {
        val txs = listOf(
            tx("2026-10-10", "Entel", 20_000.0), tx("2026-11-10", "Entel", 20_000.0), tx("2026-12-10", "Entel", 20_000.0),
            tx("2026-10-03", "Uber", 5_000.0), tx("2026-11-03", "Uber", 15_000.0), tx("2026-12-03", "Uber", 9_000.0),
        )
        assertTrue(detectSubscriptions(txs, known = listOf("Entel plan"), today = LocalDate.of(2026, 12, 16)).isEmpty())
    }

    // ── monthlyNeeded ──
    @Test fun monthlyNeededRoundsUpAndCountsCurrentMonth() {
        // dic → jun = 7 meses; 800.000 - 100.000 = 700.000 / 7 = 100.000
        assertEquals(100_000L, monthlyNeeded(800_000, 100_000, YearMonth.of(2027, 6), YearMonth.of(2026, 12)))
        // 100.001 / 1 mes → 101.000
        assertEquals(101_000L, monthlyNeeded(100_001, 0, YearMonth.of(2026, 12), YearMonth.of(2026, 12)))
        assertEquals(0L, monthlyNeeded(50_000, 60_000, YearMonth.of(2027, 1), YearMonth.of(2026, 12)))
        assertNull(monthlyNeeded(50_000, 0, null, YearMonth.of(2026, 12)))
        // fecha ya pasada: todo lo que falta
        assertEquals(40_000L, monthlyNeeded(50_000, 10_000, YearMonth.of(2026, 10), YearMonth.of(2026, 12)))
    }

    // ── savingsPlan ──
    @Test fun planCutsBiggestVariableCategoriesUpTo30Percent() {
        val spends = (9..11).flatMap { m ->
            listOf(
                s("2026-%02d-05".format(m), "Comida", 200_000.0),
                s("2026-%02d-06".format(m), "Salidas", 100_000.0),
                s("2026-%02d-07".format(m), "Arriendo", 500_000.0, fixed = true),
            )
        }
        val plan = savingsPlan(spends, LocalDate.of(2026, 12, 16), 80_000)
        assertEquals(listOf("Comida" to 60_000L, "Salidas" to 20_000L), plan.map { it.category to it.cut })
        val short = savingsPlan(spends, LocalDate.of(2026, 12, 16), 1_000_000)
        assertEquals(90_000L, short.sumOf { it.cut }) // 30% de 200k + 30% de 100k: nunca toca el arriendo
    }

    // ── weekSummary ──
    @Test fun weekSummaryComparesWithPreviousWeek() {
        val spends = listOf(
            s("2026-12-16", "Comida", 30_000.0), s("2026-12-11", "Bencina", 20_000.0), // esta semana: 50.000
            s("2026-12-05", "Comida", 25_000.0), // semana anterior: 25.000
        )
        val w = weekSummary(spends, LocalDate.of(2026, 12, 16))
        assertEquals(50_000.0, w.spent, 0.1)
        assertEquals(25_000.0, w.previous, 0.1)
        assertEquals("Comida", w.topCategory)
        assertEquals("Gastaste $50.000 en los últimos 7 días, 100% más que la semana anterior. Lo que más pesó: Comida ($30.000).", w.text())
    }

    // ── preguntas ──
    private val spends = listOf(
        s("2026-12-02", "Transporte", 5_000.0, "Uber Viaje"), s("2026-12-09", "Transporte", 7_000.0, "UBER"),
        s("2026-11-20", "Transporte", 4_000.0, "Uber"), s("2026-12-10", "Comida", 30_000.0, "Lider"),
    )
    private val incomes = listOf(s("2026-11-30", "Sueldo", 1_200_000.0, "Sueldo"))
    private val today = LocalDate.of(2026, 12, 16)

    @Test fun answersTermInThisMonthByDefault() {
        val a = answerQuestion("¿Cuánto gasté en Uber?", spends, incomes, today)!!
        assertEquals(12_000.0, a.total, 0.1)
        assertEquals("Gastaste $12.000 en \"uber\" en este mes (2 movimientos).", a.text)
    }

    @Test fun answersNamedMonthAndYear() {
        assertEquals(4_000.0, answerQuestion("cuanto gaste en uber en noviembre", spends, incomes, today)!!.total, 0.1)
        assertEquals(16_000.0, answerQuestion("uber este año", spends, incomes, today)!!.total, 0.1)
    }

    @Test fun answersIncomeAndTopCategories() {
        assertEquals(1_200_000.0, answerQuestion("¿cuánto me ingresó el mes pasado?", spends, incomes, today)!!.total, 0.1)
        val top = answerQuestion("¿En qué gasté más este mes?", spends, incomes, today)!!
        assertTrue(top.text, top.text.startsWith("En este mes lo que más pesó fue: Comida ($30.000), Transporte ($12.000)"))
    }

    @Test fun unknownTermSaysSoInsteadOfGuessing() {
        val a = answerQuestion("cuanto gaste en cine", spends, incomes, today)!!
        assertEquals(0, a.count)
        assertTrue(a.text.startsWith("No encontré"))
    }

    @Test fun parsesPeriods() {
        assertEquals(LocalDate.of(2026, 12, 15), parsePeriod("ayer", today).first)
        assertEquals(LocalDate.of(2026, 12, 14), parsePeriod("esta semana", today).first) // lunes
        assertEquals(LocalDate.of(2026, 12, 7), parsePeriod("la semana pasada", today).first)
        assertEquals(LocalDate.of(2026, 9, 16), parsePeriod("últimos 3 meses", today).first)
        assertEquals(LocalDate.of(2026, 12, 10), parsePeriod("ultimos 7 dias", today).first)
        // "enero" estando en diciembre = enero de este año; "diciembre 2025" explícito
        assertEquals(LocalDate.of(2026, 1, 1), parsePeriod("enero", today).first)
        assertEquals(LocalDate.of(2025, 12, 31), parsePeriod("diciembre 2025", today).second)
        assertEquals(LocalDate.of(2025, 11, 1), parsePeriod("noviembre", LocalDate.of(2026, 2, 1)).first)
    }

    // ── seguro de cifras ──
    @Test fun groundedOnlyWhenEveryNumberWasGiven() {
        val facts = "Comida: llevas $60.000; sueles llevar $30.000 (+100%)."
        assertTrue(numbersAreGrounded("Vas con $60.000 en comida, el doble ($30.000 normal), un 100% más.", facts))
        assertTrue(numbersAreGrounded("Ojo con la comida este mes.", facts))
        assertFalse(numbersAreGrounded("Podrías ahorrar $45.000 al mes.", facts))
        assertFalse(numbersAreGrounded("Gastaste 45 mil de más.", facts))
        assertTrue(numbersAreGrounded("Llevas 60 mil en comida.", facts))
        assertFalse(numbersAreGrounded("Subió un 80%.", facts))
    }

    @Test fun notNullForAnyQuestion() = assertNotNull(answerQuestion("hola", spends, incomes, today))
}
