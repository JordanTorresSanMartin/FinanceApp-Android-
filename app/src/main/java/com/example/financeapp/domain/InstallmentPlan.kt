package com.example.financeapp.domain

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Compra o deuda en cuotas, sincronizada con Supabase (tablas installment_plans / installment_payments).
 * `paid` = cuotas pagadas antes de agregarla a la app + las marcadas desde la app o la planilla.
 */
@Serializable
data class InstallmentPlan(
    val id: String,
    val name: String,
    /** Monto de cada cuota (CLP). */
    val amount: Long,
    /** Cuotas totales. */
    val total: Int,
    /** Cuotas que ya estaban pagadas al agregarla. */
    val paidBefore: Int = 0,
    /** Fecha ISO de cada cuota marcada como pagada desde la app o el widget. */
    val payments: List<String> = emptyList(),
    /** Día de vencimiento mensual (1–31), opcional. */
    val dueDay: Int? = null,
    /** Fecha ISO en que se agregó; evita marcar "atrasada" un mes previo al seguimiento. */
    val createdOn: String = LocalDate.now().toString(),
    /** Quién te debe estas cuotas (ej. "Fran"). Si está, la planilla en pareja las cobra y registra sus pagos. */
    val owedBy: String? = null,
) {
    val paid: Int get() = (paidBefore + payments.size).coerceAtMost(total)
    val remaining: Int get() = (total - paid).coerceAtLeast(0)
    val remainingAmount: Long get() = remaining * amount
    val totalAmount: Long get() = total * amount
    val isDone: Boolean get() = remaining == 0
    val progress: Float get() = if (total <= 0) 0f else paid.toFloat() / total
}

/** Orden = urgencia. */
enum class CuotaState { ATRASADA, POR_VENCER, PENDIENTE, PAGADA_MES, TERMINADA }

data class CuotaStatus(val state: CuotaState, val label: String)

private const val SOON_DAYS = 3
private val es = Locale.forLanguageTag("es-CL")
private val dayMonth = DateTimeFormatter.ofPattern("d MMM", es)
private val monthName = DateTimeFormatter.ofPattern("MMMM", es)

private fun dueIn(month: YearMonth, day: Int): LocalDate = month.atDay(day.coerceAtMost(month.lengthOfMonth()))

fun InstallmentPlan.status(today: LocalDate = LocalDate.now()): CuotaStatus {
    if (isDone) return CuotaStatus(CuotaState.TERMINADA, "¡Pagada completa!")
    val month = YearMonth.from(today)
    val mes = today.format(monthName)
    val next = dueDay?.let { " · próxima ${dueIn(month.plusMonths(1), it).format(dayMonth)}" } ?: ""
    if (paymentsIn(month) > 0) return CuotaStatus(CuotaState.PAGADA_MES, "Cuota de $mes pagada$next")
    if (paidInAdvance(month)) return CuotaStatus(CuotaState.PAGADA_MES, "Cuota de $mes pagada por adelantado$next")
    val day = dueDay ?: return CuotaStatus(CuotaState.PENDIENTE, "Cuota de $mes pendiente")
    var due = dueIn(month, day)
    // Agregada después del vencimiento de este mes: el seguimiento parte el mes siguiente.
    val created = runCatching { LocalDate.parse(createdOn) }.getOrNull()
    if (created != null && YearMonth.from(created) == month && created.isAfter(due)) due = dueIn(month.plusMonths(1), day)
    val days = ChronoUnit.DAYS.between(today, due)
    return when {
        days < 0 -> CuotaStatus(CuotaState.ATRASADA, if (days == -1L) "Atrasada 1 día" else "Atrasada ${-days} días")
        days == 0L -> CuotaStatus(CuotaState.POR_VENCER, "Vence hoy")
        days == 1L -> CuotaStatus(CuotaState.POR_VENCER, "Vence mañana")
        days <= SOON_DAYS -> CuotaStatus(CuotaState.POR_VENCER, "Vence en $days días")
        else -> CuotaStatus(CuotaState.PENDIENTE, "Vence el ${due.format(dayMonth)}")
    }
}

fun InstallmentPlan.paidToday(today: LocalDate = LocalDate.now()): Boolean = payments.lastOrNull() == today.toString()

private fun InstallmentPlan.paymentsIn(m: YearMonth): Int =
    payments.count { runCatching { YearMonth.from(LocalDate.parse(it)) == m }.getOrDefault(false) }

/**
 * Meses que la app no cobra: antes de agregar la compra (los cubren las "ya pagadas"), el mes en que
 * se agregó si ya había pasado su vencimiento, o, sin día de vencimiento, si ya traía cuotas pagadas.
 */
private fun InstallmentPlan.notCharged(m: YearMonth): Boolean {
    val created = runCatching { LocalDate.parse(createdOn) }.getOrNull() ?: return false
    val cm = YearMonth.from(created)
    if (m.isBefore(cm)) return true
    if (m != cm) return false
    return if (dueDay != null) created.isAfter(dueIn(m, dueDay)) else paidBefore > 0
}

/** Pagos de [m] que ese mes no necesitaba (ej. pagaste en noviembre la cuota que vence el 1 de diciembre). */
private fun InstallmentPlan.surplus(m: YearMonth, depth: Int): Int {
    val needsOne = !(notCharged(m) || (depth > 0 && surplus(m.minusMonths(1), depth - 1) > 0))
    return paymentsIn(m) - if (needsOne) 1 else 0
}

/** [m] no tiene pago propio pero lo cubre un pago adelantado del mes anterior. */
internal fun InstallmentPlan.paidInAdvance(m: YearMonth): Boolean =
    paymentsIn(m) == 0 && surplus(m.minusMonths(1), 2) > 0

/**
 * Orden estable por día de vencimiento (terminadas al final). No se reordena al pagar:
 * el botón ✓ se vuelve "deshacer" en el mismo lugar, bajo el dedo. La urgencia la dan color y texto.
 */
fun List<InstallmentPlan>.byDueDay(): List<InstallmentPlan> =
    sortedWith(compareBy<InstallmentPlan>({ it.isDone }, { it.dueDay ?: 32 }, { it.name.lowercase() }))

/**
 * Qué cambiar en el servidor para que sus pagos (id, fecha) queden iguales a [desired] (fechas ISO).
 * Empareja por fecha; sobrantes se borran (los más antiguos primero, como hace [withPaidCount]).
 */
fun paymentDiff(remote: List<Pair<String, String>>, desired: List<String>): Pair<List<String>, List<String>> {
    val pending = desired.groupingBy { it }.eachCount().toMutableMap()
    val toDelete = mutableListOf<String>()
    remote.sortedBy { it.second }.reversed().forEach { (id, date) ->
        val left = pending[date] ?: 0
        if (left > 0) pending[date] = left - 1 else toDelete += id
    }
    val toInsert = pending.flatMap { (date, n) -> List(n) { date } }.sorted()
    return toDelete to toInsert
}

/** Aplica un nuevo "cuotas pagadas" editado a mano, conservando las fechas registradas que quepan. */
fun InstallmentPlan.withPaidCount(newPaid: Int): InstallmentPlan {
    val p = newPaid.coerceIn(0, total)
    val kept = payments.takeLast(p)
    return copy(payments = kept, paidBefore = p - kept.size)
}
