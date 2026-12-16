package com.example.financeapp.domain

import com.example.financeapp.data.model.Category
import com.example.financeapp.data.model.Transaction
import com.example.financeapp.data.model.TxType
import com.example.financeapp.util.formatMoneyRaw
import com.example.financeapp.util.toJavaLocalDate
import java.text.Normalizer
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/*
 * Análisis de gastos: todo se calcula aquí, en Kotlin y sin IA. La IA (si el teléfono la tiene)
 * solo redacta a partir de estos resultados, nunca inventa ni calcula cifras.
 */

/** Un movimiento listo para analizar. [fixed] = pago fijo o cuota (no es gasto "recortable"). */
data class Spend(
    val date: LocalDate,
    val description: String,
    val category: String,
    val categoryId: String?,
    val amount: Double,
    val id: String? = null,
    val fixed: Boolean = false,
)

/** Gastos netos: los reembolsos (ingreso en categoría de gasto) restan. */
fun toSpends(txs: List<Transaction>, categories: List<Category>): List<Spend> {
    val expenseOnly = categories.expenseOnlyIds()
    val names = categories.associate { it.id to it.name }
    return txs.mapNotNull { t ->
        val amount = t.spendAmount(expenseOnly) ?: return@mapNotNull null
        Spend(
            date = t.date.toJavaLocalDate(), description = t.description,
            category = t.categories?.name ?: names[t.categoryId] ?: "Sin categoría", categoryId = t.categoryId,
            amount = amount, id = t.id, fixed = t.notes == RECURRING_NOTE || t.notes == INSTALLMENT_NOTE,
        )
    }
}

/** Ingresos reales (sin reembolsos). */
fun toIncomes(txs: List<Transaction>, categories: List<Category>): List<Spend> {
    val expenseOnly = categories.expenseOnlyIds()
    val names = categories.associate { it.id to it.name }
    return txs.filter { it.type == TxType.INGRESO && it.categoryId !in expenseOnly }.map { t ->
        Spend(t.date.toJavaLocalDate(), t.description, t.categories?.name ?: names[t.categoryId] ?: "Ingresos", t.categoryId, t.amount, t.id)
    }
}

private fun List<Spend>.between(from: LocalDate, to: LocalDate) = filter { !it.date.isBefore(from) && !it.date.isAfter(to) }
private fun List<Spend>.total() = sumOf { it.amount }
private fun List<Double>.median(): Double = sorted().let { s -> if (s.isEmpty()) 0.0 else if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2 }
private fun pct(a: Double, b: Double) = if (b == 0.0) 0 else ((a - b) / b * 100).roundToInt()

// ── Lo que veo este mes ──────────────────────────────────────────────────────────

/** Orden de prioridad al mostrar: primero alertas, después logros, al final datos. */
enum class Tone { WARN, GOOD, INFO }

data class Insight(val title: String, val detail: String, val tone: Tone)

/**
 * Compara [month] con el promedio de los 3 meses anteriores que tienen datos. Si [month] es el mes
 * en curso, compara contra lo que solías llevar al mismo día del mes (no contra el mes completo).
 */
fun monthInsights(spends: List<Spend>, month: YearMonth, today: LocalDate): List<Insight> {
    val partial = YearMonth.from(today) == month
    val day = if (partial) today.dayOfMonth else month.lengthOfMonth()
    fun upToDay(ym: YearMonth) = spends.between(ym.atDay(1), ym.atDay(minOf(day, ym.lengthOfMonth())))

    val current = upToDay(month)
    val history = (1..3).map { month.minusMonths(it.toLong()) }
        .filter { ym -> spends.any { YearMonth.from(it.date) == ym } }
    if (current.isEmpty()) return emptyList()

    val out = mutableListOf<Insight>()
    val curTotal = current.total()

    if (history.isNotEmpty()) {
        // Por categoría solo lo variable: una cuota o pago fijo nuevo no es "gastar de más".
        val refByCat = history.flatMap { upToDay(it) }.filter { !it.fixed }.groupBy { it.category }
            .mapValues { (_, l) -> l.total() / history.size }
        val curByCat = current.filter { !it.fixed }.groupBy { it.category }.mapValues { (_, l) -> l.total() }
        val when_ = if (partial) "a esta altura del mes" else "en un mes normal"

        curByCat.forEach { (cat, cur) ->
            val ref = refByCat[cat] ?: 0.0
            if (ref > 0 && cur > ref * 1.25 && cur - ref >= 10_000) {
                out += Insight(
                    if (cur >= ref * 3) "$cat: ${(cur / ref).roundToInt()} veces lo habitual" else "$cat: +${pct(cur, ref)}% sobre lo habitual",
                    "Llevas ${formatMoneyRaw(cur)}; $when_ sueles llevar ${formatMoneyRaw(ref)}. " +
                        "Volver a tu ritmo es ${formatMoneyRaw(cur - ref)} menos.",
                    Tone.WARN,
                )
            } else if (ref >= 20_000 && cur < ref * 0.75) {
                out += Insight(
                    "$cat: ${abs(pct(cur, ref))}% menos que lo habitual",
                    "Llevas ${formatMoneyRaw(cur)} contra ${formatMoneyRaw(ref)} $when_. ¡Bien!",
                    Tone.GOOD,
                )
            }
        }
        val refTotal = history.sumOf { upToDay(it).total() } / history.size
        if (partial && refTotal > 0) {
            val fullAvg = history.sumOf { ym -> spends.between(ym.atDay(1), ym.atEndOfMonth()).total() } / history.size
            val projected = curTotal + (fullAvg - refTotal).coerceAtLeast(0.0)
            out += Insight(
                "Proyección a fin de mes: ${formatMoneyRaw(projected)}",
                "Llevas ${formatMoneyRaw(curTotal)} gastado; tu promedio mensual es ${formatMoneyRaw(fullAvg)}.",
                if (projected > fullAvg * 1.1) Tone.WARN else Tone.INFO,
            )
        }
    }

    current.groupBy { it.category }.mapValues { (_, l) -> l.total() }.maxByOrNull { it.value }?.let { (cat, amount) ->
        if (curTotal > 0) out += Insight(
            "Tu mayor gasto: $cat",
            "${formatMoneyRaw(amount)}, el ${(amount / curTotal * 100).roundToInt()}% de lo que llevas gastado.",
            Tone.INFO,
        )
    }
    return out.sortedBy { it.tone.ordinal }.take(6)
}

// ── Gastos fuera de lo normal ────────────────────────────────────────────────────

/** Gasto puntual ≥ 3× la mediana de su categoría en los 90 días previos (mín. $20.000 y 3 datos). */
fun unusualSpends(spends: List<Spend>, from: LocalDate, to: LocalDate): List<Pair<Spend, Double>> =
    spends.between(from, to).filter { !it.fixed && it.amount >= 20_000 }.mapNotNull { s ->
        val past = spends.filter {
            it.category == s.category && !it.fixed && it.amount > 0 &&
                it.date.isBefore(s.date) && !it.date.isBefore(s.date.minusDays(90))
        }.map { it.amount }
        if (past.size < 3) return@mapNotNull null
        val median = past.median()
        if (s.amount >= median * 3) s to median else null
    }

// ── Suscripciones que no anotaste como pago fijo ─────────────────────────────────

data class SubscriptionCandidate(
    val name: String,
    val amount: Double,
    val billingDay: Int,
    val categoryId: String?,
    val months: Int,
)

/**
 * Mismo comercio en ≥ 3 de los últimos 4 meses, un cobro por mes y montos dentro de ±15% de la
 * mediana. Ignora lo que ya está como pago fijo/cuota y los nombres de [known].
 */
fun detectSubscriptions(txs: List<Transaction>, known: Collection<String>, today: LocalDate): List<SubscriptionCandidate> {
    val from = YearMonth.from(today).minusMonths(3).atDay(1)
    val knownKeys = known.map(::normalizeDescription).filter { it.isNotEmpty() }
    return txs.asSequence()
        .filter { it.type == TxType.GASTO && it.notes != RECURRING_NOTE && it.notes != INSTALLMENT_NOTE }
        .filter { !it.date.toJavaLocalDate().isBefore(from) && !it.date.toJavaLocalDate().isAfter(today) }
        .groupBy { normalizeDescription(it.description) }
        .filterKeys { key -> key.length >= 3 && knownKeys.none { k -> k == key || k.contains(key) || key.contains(k) } }
        .mapNotNull { (_, list) ->
            val byMonth = list.groupBy { YearMonth.from(it.date.toJavaLocalDate()) }
            if (byMonth.size < 3 || byMonth.values.any { it.size > 1 }) return@mapNotNull null
            val median = list.map { it.amount }.median()
            if (median <= 0 || list.any { abs(it.amount - median) > median * 0.15 }) return@mapNotNull null
            val latest = list.maxBy { it.date }
            SubscriptionCandidate(
                name = latest.description.trim(),
                amount = median,
                billingDay = list.map { it.date.dayOfMonth.toDouble() }.median().roundToInt().coerceIn(1, 31),
                categoryId = latest.categoryId,
                months = byMonth.size,
            )
        }
        .sortedByDescending { it.amount }
        .toList()
}

// ── Metas de ahorro ──────────────────────────────────────────────────────────────

/** Cuánto apartar por mes para llegar a [target] en [deadline] (mes incluido), redondeado a $1.000 hacia arriba. */
fun monthlyNeeded(target: Long, saved: Long, deadline: YearMonth?, now: YearMonth): Long? {
    deadline ?: return null
    val remaining = (target - saved).coerceAtLeast(0)
    if (remaining == 0L) return 0
    val months = ChronoUnit.MONTHS.between(now, deadline) + 1
    val perMonth = if (months <= 0) remaining.toDouble() else remaining.toDouble() / months
    return (ceil(perMonth / 1000) * 1000).toLong()
}

// ── Plan de ahorro ───────────────────────────────────────────────────────────────

data class PlanCut(val category: String, val average: Double, val cut: Long)

/**
 * Para ahorrar [extraMonthly] más al mes: recorta primero lo variable que más pesa (hasta 30% de
 * cada categoría), con el promedio de los 3 meses completos anteriores. Nunca toca pagos fijos ni cuotas.
 * Si la suma queda corta, el plan llega hasta donde es razonable.
 */
fun savingsPlan(spends: List<Spend>, today: LocalDate, extraMonthly: Long): List<PlanCut> {
    if (extraMonthly <= 0) return emptyList()
    val months = (1..3).map { YearMonth.from(today).minusMonths(it.toLong()) }
        .filter { ym -> spends.any { YearMonth.from(it.date) == ym } }
    if (months.isEmpty()) return emptyList()
    val avg = spends.filter { !it.fixed && YearMonth.from(it.date) in months }
        .groupBy { it.category }.mapValues { (_, l) -> l.total() / months.size }
        .filterValues { it >= 10_000 }
    var remaining = extraMonthly
    val out = mutableListOf<PlanCut>()
    for ((cat, a) in avg.entries.sortedByDescending { it.value }) {
        if (remaining <= 0) break
        val max = (a * 0.30 / 1000).toLong() * 1000 // tope 30%, a la baja en miles
        val cut = minOf(max, remaining)
        if (cut >= 1000) { out += PlanCut(cat, a, cut); remaining -= cut }
    }
    return out
}

// ── Resumen de la semana ─────────────────────────────────────────────────────────

data class WeekSummary(val spent: Double, val previous: Double, val count: Int, val topCategory: String?, val topAmount: Double)

/** Últimos 7 días (hoy incluido) contra los 7 anteriores. */
fun weekSummary(spends: List<Spend>, today: LocalDate): WeekSummary {
    val week = spends.between(today.minusDays(6), today)
    val prev = spends.between(today.minusDays(13), today.minusDays(7))
    val top = week.groupBy { it.category }.mapValues { (_, l) -> l.total() }.maxByOrNull { it.value }
    return WeekSummary(week.total(), prev.total(), week.size, top?.key, top?.value ?: 0.0)
}

fun WeekSummary.text(): String = buildString {
    if (count == 0) { append("Esta semana no anotaste gastos."); return@buildString }
    append("Gastaste ${formatMoneyRaw(spent)} en los últimos 7 días")
    if (previous > 0) {
        val p = pct(spent, previous)
        append(if (p >= 0) ", $p% más que la semana anterior" else ", ${-p}% menos que la semana anterior")
    }
    append(".")
    if (topCategory != null) append(" Lo que más pesó: $topCategory (${formatMoneyRaw(topAmount)}).")
}

// ── Pregúntale a tus finanzas ────────────────────────────────────────────────────

data class Answer(val text: String, val total: Double, val count: Int)

private val MONTHS = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")
private val STOP = setOf(
    "cuanto", "cuantos", "cuanta", "gaste", "gastado", "gasto", "gastos", "gastamos", "en", "el", "la", "los", "las",
    "de", "del", "este", "esta", "mes", "ano", "semana", "pasado", "pasada", "hoy", "ayer", "mi", "mis", "que", "y",
    "a", "al", "por", "para", "con", "un", "una", "me", "he", "llevo", "total", "ultimos", "ultimo", "dias",
    "meses", "ingrese", "ingresos", "ingreso", "gane", "recibi", "plata", "dinero", "lo", "se", "fue", "va", "voy",
    "donde", "mas", "mayor", "categoria", "categorias", "cual", "cuales", "es", "son", "hice", "pague", "pagado",
) + MONTHS

private fun normQ(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
    .replace(Regex("\\p{M}"), "").replace(Regex("[^a-z0-9ñ ]"), " ").replace(Regex("\\s+"), " ").trim()

/** Período que menciona la pregunta (por defecto, este mes) y cómo nombrarlo. */
internal fun parsePeriod(q: String, today: LocalDate): Triple<LocalDate, LocalDate, String> {
    val n = normQ(q)
    Regex("ultimos (\\d{1,3}) (dias|meses)").find(n)?.let { m ->
        val k = m.groupValues[1].toLong().coerceAtLeast(1)
        return if (m.groupValues[2] == "dias") Triple(today.minusDays(k - 1), today, "los últimos $k días")
        else Triple(today.minusMonths(k), today, "los últimos $k meses")
    }
    val thisMonth = YearMonth.from(today)
    return when {
        "ayer" in n.split(' ') -> Triple(today.minusDays(1), today.minusDays(1), "ayer")
        "hoy" in n.split(' ') -> Triple(today, today, "hoy")
        "semana pasada" in n -> today.minusWeeks(1).let { d -> val s = d.minusDays((d.dayOfWeek.value - 1).toLong()); Triple(s, s.plusDays(6), "la semana pasada") }
        "esta semana" in n || "la semana" in n -> Triple(today.minusDays((today.dayOfWeek.value - 1).toLong()), today, "esta semana")
        "mes pasado" in n -> thisMonth.minusMonths(1).let { Triple(it.atDay(1), it.atEndOfMonth(), "el mes pasado") }
        "ano pasado" in n -> (today.year - 1).let { Triple(LocalDate.of(it, 1, 1), LocalDate.of(it, 12, 31), "$it") }
        "este ano" in n || "el ano" in n -> Triple(LocalDate.of(today.year, 1, 1), today, "este año")
        else -> {
            val words = n.split(' ')
            val idx = MONTHS.indexOfFirst { it in words }
            if (idx >= 0) {
                val year = Regex("\\b(20\\d{2})\\b").find(n)?.value?.toInt()
                    ?: if (idx + 1 > today.monthValue) today.year - 1 else today.year // "noviembre" en enero = el pasado
                val ym = YearMonth.of(year, idx + 1)
                Triple(ym.atDay(1), ym.atEndOfMonth(), "${MONTHS[idx]} $year")
            } else Triple(thisMonth.atDay(1), today, "este mes")
        }
    }
}

/**
 * Responde con datos exactos preguntas como "¿cuánto gasté en Uber este año?", "¿en qué gasté más
 * el mes pasado?" o "¿cuánto me ingresó en noviembre?". El término se busca en categoría y descripción.
 */
fun answerQuestion(question: String, spends: List<Spend>, incomes: List<Spend>, today: LocalDate): Answer? {
    val n = normQ(question)
    if (n.isBlank()) return null
    val (from, to, label) = parsePeriod(question, today)
    val words = n.split(' ')
    val isIncome = listOf("ingres", "gane", "recibi", "sueldo").any { k -> words.any { it.startsWith(k) } }
    val source = (if (isIncome) incomes else spends).between(from, to)

    if (!isIncome && words.any { it == "mas" || it == "mayor" }) {
        val top = source.groupBy { it.category }.mapValues { (_, l) -> l.total() }.entries.sortedByDescending { it.value }.take(3)
        if (top.isEmpty()) return Answer("No encontré gastos en $label.", 0.0, 0)
        val list = top.joinToString(", ") { "${it.key} (${formatMoneyRaw(it.value)})" }
        return Answer("En $label lo que más pesó fue: $list.", top.sumOf { it.value }, source.size)
    }

    val terms = words.filter { it.length >= 3 && it !in STOP && it.toIntOrNull() == null }
    val matched = if (terms.isEmpty()) source else source.filter { s ->
        val hay = normQ(s.category) + " " + normQ(s.description)
        terms.all { t -> hay.contains(t) }
    }
    val what = if (isIncome) "Te ingresaron" else "Gastaste"
    val subject = if (terms.isEmpty()) "" else " en \"${terms.joinToString(" ")}\""
    if (matched.isEmpty()) {
        return Answer(
            if (terms.isEmpty()) "No hay ${if (isIncome) "ingresos" else "gastos"} anotados en $label."
            else "No encontré ${if (isIncome) "ingresos" else "gastos"}$subject en $label.",
            0.0, 0,
        )
    }
    val total = matched.total()
    val count = matched.size
    return Answer(
        "$what ${formatMoneyRaw(total)}$subject en $label ($count ${if (count == 1) "movimiento" else "movimientos"}).",
        total, count,
    )
}

// ── Seguro contra cifras inventadas ──────────────────────────────────────────────

/**
 * true si cada cifra de [text] (3+ dígitos o con separador de miles, y porcentajes) aparece en
 * [facts]. Si la IA escribe un número que no le dimos, se descarta su redacción.
 */
fun numbersAreGrounded(text: String, facts: String): Boolean {
    // "45 mil" y "1,5 millones" también son cifras: se pasan a dígitos antes de comparar.
    fun spelled(s: String) = Regex("(\\d+(?:,\\d+)?)\\s?(millones|millon|mil)\\b").replace(s) { m ->
        val v = m.groupValues[1].replace(',', '.').toDouble() * if (m.groupValues[2] == "mil") 1_000 else 1_000_000
        v.roundToLong().toString()
    }
    fun numbers(s: String) = Regex("\\d{1,3}(?:\\.\\d{3})+|\\d{3,}|\\d+(?=\\s?%)").findAll(spelled(Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")))
        .map { it.value.replace(".", "").trimStart('0').ifEmpty { "0" } }.toSet()
    val allowed = numbers(facts)
    return numbers(text).all { it in allowed }
}

