package com.example.financeapp.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.financeapp.R
import com.example.financeapp.data.ai.LocalAi
import com.example.financeapp.data.local.GoalsStore
import com.example.financeapp.data.model.TxType
import com.example.financeapp.domain.monthlyNeeded
import com.example.financeapp.domain.repository.FinanceRepository
import com.example.financeapp.domain.text
import com.example.financeapp.domain.toSpends
import com.example.financeapp.domain.unusualSpends
import com.example.financeapp.domain.weekSummary
import com.example.financeapp.util.formatMoneyRaw
import com.example.financeapp.util.monthYearLabel
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/** Qué avisos quiere cada uno (en este equipo) y cuáles ya se mandaron, para no repetirlos. */
object NotifPrefs {
    const val BUDGET = "budget"
    const val UNUSUAL = "unusual"
    const val SALARY = "salary"
    const val WEEKLY = "weekly"
    const val MONTH_END = "month_end"
    const val DUE = "due"

    private fun prefs(c: Context) = c.getSharedPreferences("notif_prefs", Context.MODE_PRIVATE)
    fun isOn(c: Context, key: String) = prefs(c).getBoolean("on:$key", true)
    fun set(c: Context, key: String, on: Boolean) = prefs(c).edit().putBoolean("on:$key", on).apply()

    // ponytail: una clave por aviso enviado (incluye fecha o mes); son pocas al mes, no se limpian.
    fun wasSent(c: Context, key: String) = prefs(c).getBoolean("sent:$key", false)
    fun markSent(c: Context, key: String) = prefs(c).edit().putBoolean("sent:$key", true).apply()
}

/**
 * Alertas y resúmenes: presupuesto al 80/100%, gasto inusual, día de sueldo, resumen semanal (domingo)
 * y cierre de mes (último día). Revisa 2 veces al día con internet; cada aviso sale una sola vez.
 */
object SmartAlerts {
    private const val CHANNEL = "consejos"

    fun schedule(context: Context) {
        val req = PeriodicWorkRequestBuilder<SmartAlertsWorker>(12, TimeUnit.HOURS)
            .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("smart-alerts", ExistingPeriodicWorkPolicy.KEEP, req)
    }

    fun canNotify(context: Context) = android.os.Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Manda el aviso [key] si no salió antes. */
    fun notifyOnce(context: Context, key: String, title: String, text: String) {
        if (NotifPrefs.wasSent(context, key) || !canNotify(context)) return
        ensureChannel(context)
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(context, key.hashCode(), it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_finance)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(key.hashCode(), n) }
            .onSuccess { NotifPrefs.markSent(context, key) }
    }

    private fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) != null) return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Alertas y resúmenes", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Presupuestos, gastos inusuales, día de sueldo y resúmenes de tus finanzas"
            },
        )
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface SmartAlertsEntryPoint {
    fun repository(): FinanceRepository
    fun goals(): GoalsStore
    fun ai(): LocalAi
}

class SmartAlertsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private val salaryRegex = Regex("sueldo|salario|remunera|honorario", RegexOption.IGNORE_CASE)

    override suspend fun doWork(): Result {
        val now = LocalTime.now()
        // De noche no se avisa: lo pendiente sale en la revisión siguiente (12 h después).
        if (now.hour < 8 || now.hour >= 22) return Result.success()
        val ep = EntryPointAccessors.fromApplication(applicationContext, SmartAlertsEntryPoint::class.java)
        kotlinx.coroutines.withTimeoutOrNull(60_000) {
            runCatching { check(ep, LocalDate.now()) }
        }
        return Result.success()
    }

    private suspend fun check(ep: SmartAlertsEntryPoint, today: LocalDate) {
        val c = applicationContext
        val repo = ep.repository()
        repo.currentUserId() ?: return
        val ym = YearMonth.from(today)
        val on = { key: String -> NotifPrefs.isOn(c, key) }
        val categories = repo.getCategories()

        if (on(NotifPrefs.BUDGET)) runCatching {
            repo.getBudgetStatus(today.year, today.monthValue).forEach { b ->
                val pct = b.pctUsed ?: return@forEach
                val budget = b.budgetAmount ?: return@forEach
                if (budget <= 0) return@forEach
                val spent = b.spent ?: 0.0
                val name = b.categoryName ?: "una categoría"
                val base = "$ym:${b.categoryId}"
                if (pct >= 100) {
                    NotifPrefs.markSent(c, "budget80:$base") // ya no tiene sentido el de 80%
                    SmartAlerts.notifyOnce(
                        c, "budget100:$base", "Te pasaste en $name",
                        "Llevas ${formatMoneyRaw(spent)} de ${formatMoneyRaw(budget)}: ${formatMoneyRaw(spent - budget)} sobre el presupuesto del mes.",
                    )
                } else if (pct >= 80) {
                    SmartAlerts.notifyOnce(
                        c, "budget80:$base", "$name al ${pct.roundToInt()}% del presupuesto",
                        "Llevas ${formatMoneyRaw(spent)} de ${formatMoneyRaw(budget)}. Te quedan ${formatMoneyRaw(budget - spent)} para lo que resta del mes.",
                    )
                }
            }
        }

        val needTx = on(NotifPrefs.UNUSUAL) || on(NotifPrefs.WEEKLY)
        val spends = if (needTx) runCatching {
            val from = today.minusDays(100)
            toSpends(
                repo.getTransactionsBetween(
                    kotlinx.datetime.LocalDate(from.year, from.monthValue, from.dayOfMonth),
                    kotlinx.datetime.LocalDate(today.year, today.monthValue, today.dayOfMonth),
                ),
                categories,
            )
        }.getOrDefault(emptyList()) else emptyList()

        if (on(NotifPrefs.UNUSUAL)) unusualSpends(spends, today.minusDays(2), today).forEach { (s, median) ->
            val times = (s.amount / median).roundToInt()
            SmartAlerts.notifyOnce(
                c, "unusual:${s.id ?: "${s.date}:${s.description}:${s.amount}"}", "Gasto inusual en ${s.category}",
                "${s.description}: ${formatMoneyRaw(s.amount)}, unas $times veces lo que sueles gastar ahí. ¿Era esperado?",
            )
        }

        if (on(NotifPrefs.SALARY)) runCatching {
            val incomeIds = categories.filter { it.type == TxType.INGRESO }.mapNotNull { it.id }.toSet()
            val day = today.dayOfMonth
            val salaryToday = repo.getRecurringPayments().any { r ->
                val isSalary = r.categoryId in incomeIds || salaryRegex.containsMatchIn(r.name)
                val billing = r.billingDay?.coerceAtMost(ym.lengthOfMonth())
                isSalary && billing == day
            }
            if (salaryToday) {
                val goal = ep.goals().goals.value.filter { !it.done && it.deadlineMonth != null }
                    .minByOrNull { it.deadlineMonth!! }
                val needed = goal?.let { monthlyNeeded(it.target, it.saved, it.deadlineMonth, ym) }
                val text = if (goal != null && needed != null && needed > 0)
                    "Aparta ${formatMoneyRaw(needed.toDouble())} para \"${goal.name}\" apenas llegue: así vas al día con tu meta."
                else "Buen momento para apartar tu ahorro del mes antes de empezar a gastar."
                SmartAlerts.notifyOnce(c, "salary:$today", "Hoy llega tu sueldo", text)
            }
        }

        if (on(NotifPrefs.WEEKLY) && today.dayOfWeek == DayOfWeek.SUNDAY) {
            val facts = weekSummary(spends, today).text()
            val text = ep.ai().write("Resume la semana de gastos y, si los datos lo permiten, da un consejo breve.", facts) ?: facts
            SmartAlerts.notifyOnce(c, "weekly:$today", "Tu semana en números", text)
        }

        if (on(NotifPrefs.MONTH_END) && today.dayOfMonth == ym.lengthOfMonth()) runCatching {
            val s = repo.getMonthlySummary(today.year, today.monthValue) ?: return@runCatching
            val income = s.totalIncome ?: 0.0
            val expenses = s.totalExpenses ?: 0.0
            val net = income - expenses
            val text = if (net >= 0)
                "Ingresos ${formatMoneyRaw(income)}, gastos ${formatMoneyRaw(expenses)}: te sobraron ${formatMoneyRaw(net)} (${"%.0f".format(s.savingsPct ?: 0.0)}% de ahorro)."
            else "Ingresos ${formatMoneyRaw(income)}, gastos ${formatMoneyRaw(expenses)}: gastaste ${formatMoneyRaw(-net)} más de lo que entró."
            SmartAlerts.notifyOnce(c, "monthend:$ym", "Cierre de ${monthYearLabel(today.year, today.monthValue)}", text)
        }
    }
}

