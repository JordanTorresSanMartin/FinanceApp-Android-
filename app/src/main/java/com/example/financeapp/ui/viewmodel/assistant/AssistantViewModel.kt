package com.example.financeapp.ui.viewmodel.assistant

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.financeapp.data.ai.LocalAi
import com.example.financeapp.data.model.Frequency
import com.example.financeapp.domain.Insight
import com.example.financeapp.domain.Spend
import com.example.financeapp.domain.SubscriptionCandidate
import com.example.financeapp.domain.answerQuestion
import com.example.financeapp.domain.detectSubscriptions
import com.example.financeapp.domain.monthInsights
import com.example.financeapp.domain.repository.FinanceRepository
import com.example.financeapp.domain.savingsPlan
import com.example.financeapp.domain.text
import com.example.financeapp.domain.toIncomes
import com.example.financeapp.domain.toSpends
import com.example.financeapp.domain.weekSummary
import com.example.financeapp.util.formatMoneyRaw
import com.example.financeapp.util.friendlyError
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

/** Texto de una sección: el de la app, y [byAi] si la IA lo redactó (con las mismas cifras). */
data class Phrase(val text: String, val byAi: Boolean = false)

data class AssistantUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val week: Phrase? = null,
    val insights: List<Insight> = emptyList(),
    val subscriptions: List<SubscriptionCandidate> = emptyList(),
    val answer: Phrase? = null,
    val answering: Boolean = false,
    val plan: Phrase? = null,
    val planning: Boolean = false,
    val message: String? = null,
)

@HiltViewModel
class AssistantViewModel @Inject constructor(
    private val repository: FinanceRepository,
    private val ai: LocalAi,
) : ViewModel() {

    private val _state = MutableStateFlow(AssistantUiState())
    val state: StateFlow<AssistantUiState> = _state.asStateFlow()
    val aiStatus: StateFlow<LocalAi.Status> = ai.status

    private var spends: List<Spend> = emptyList()
    private var incomes: List<Spend> = emptyList()

    init { load() }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = it.week == null, error = null) }
            ai.refresh()
            try {
                val today = LocalDate.now()
                val from = today.minusMonths(13).withDayOfMonth(1)
                val categories = repository.getCategories()
                val txs = repository.getTransactionsBetween(
                    kotlinx.datetime.LocalDate(from.year, from.monthValue, 1),
                    kotlinx.datetime.LocalDate(today.year, today.monthValue, today.dayOfMonth),
                )
                val known = runCatching { repository.getRecurringPayments().map { it.name } }.getOrDefault(emptyList())
                spends = toSpends(txs, categories)
                incomes = toIncomes(txs, categories)
                val week = weekSummary(spends, today).text()
                _state.update {
                    it.copy(
                        loading = false,
                        week = Phrase(week),
                        insights = monthInsights(spends, YearMonth.from(today), today),
                        subscriptions = detectSubscriptions(txs, known, today),
                    )
                }
                ai.write("Resume la semana de gastos y, si los datos lo permiten, da un consejo breve.", week)
                    ?.let { t -> _state.update { it.copy(week = Phrase(t, byAi = true)) } }
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = friendlyError(e, "No se pudo cargar el análisis")) }
            }
        }
    }

    fun ask(question: String) {
        val q = question.trim()
        if (q.isEmpty() || _state.value.answering) return
        viewModelScope.launch {
            val answer = answerQuestion(q, spends, incomes, LocalDate.now())
                ?: run { _state.update { it.copy(answer = Phrase("Prueba con algo como: ¿cuánto gasté en Uber este año?")) }; return@launch }
            _state.update { it.copy(answer = Phrase(answer.text), answering = true) }
            val better = ai.write("Responde en una o dos frases la pregunta \"$q\" usando estos datos.", answer.text)
            _state.update { it.copy(answering = false, answer = better?.let { t -> Phrase(t, byAi = true) } ?: it.answer) }
        }
    }

    fun plan(extraMonthly: Long) {
        if (extraMonthly <= 0 || _state.value.planning) return
        viewModelScope.launch {
            val cuts = savingsPlan(spends, LocalDate.now(), extraMonthly)
            val facts = if (cuts.isEmpty()) {
                "Todavía no hay suficientes gastos variables registrados (de al menos un mes completo) para armar un plan."
            } else buildString {
                append("Para ahorrar ${formatMoneyRaw(extraMonthly.toDouble())} más al mes, recorta: ")
                append(cuts.joinToString("; ") { "${it.category} ${formatMoneyRaw(it.cut.toDouble())} (hoy gastas ${formatMoneyRaw(it.average)} al mes)" })
                append(".")
                val total = cuts.sumOf { it.cut }
                if (total < extraMonthly) append(" Con recortes razonables (máximo 30% por categoría) llegas a ${formatMoneyRaw(total.toDouble())} al mes; el resto tendría que salir de otros ingresos o pagos fijos.")
            }
            _state.update { it.copy(plan = Phrase(facts), planning = cuts.isNotEmpty()) }
            if (cuts.isEmpty()) return@launch
            val better = ai.write("Presenta este plan de ahorro de forma motivadora y concreta, mencionando cada recorte.", facts)
            _state.update { it.copy(planning = false, plan = better?.let { t -> Phrase(t, byAi = true) } ?: it.plan) }
        }
    }

    fun addSubscription(c: SubscriptionCandidate) {
        viewModelScope.launch {
            try {
                repository.upsertRecurringPayment(null, c.name, c.amount, c.categoryId, Frequency.MENSUAL, c.billingDay, null)
                _state.update { s -> s.copy(subscriptions = s.subscriptions - c, message = "${c.name} agregado a tus pagos fijos") }
            } catch (e: Exception) {
                _state.update { it.copy(message = friendlyError(e, "No se pudo agregar")) }
            }
        }
    }

    fun dismissSubscription(c: SubscriptionCandidate) = _state.update { it.copy(subscriptions = it.subscriptions - c) }

    fun downloadAi() { viewModelScope.launch { ai.download() } }

    fun consumeMessage() = _state.update { it.copy(message = null) }
}
