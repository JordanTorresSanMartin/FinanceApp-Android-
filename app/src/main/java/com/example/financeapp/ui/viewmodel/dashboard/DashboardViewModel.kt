package com.example.financeapp.ui.viewmodel.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.financeapp.data.model.BudgetStatus
import com.example.financeapp.data.model.MonthlySummary
import com.example.financeapp.domain.PayState
import com.example.financeapp.domain.use_case.GetDashboardDataUseCase
import com.example.financeapp.domain.use_case.GetRecurringStatusUseCase
import com.example.financeapp.util.friendlyError
import com.example.financeapp.util.shiftYearMonth
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** Resumen de pagos fijos del período para la tarjeta del inicio. */
data class RecurringSummary(val total: Int, val paid: Int, val overdue: Int, val dueSoon: Int)

/** Primeros pasos para dejar la app lista; la tarjeta se va sola cuando están todos. */
data class SetupChecklist(val tracking: Boolean, val salary: Boolean, val budgets: Boolean, val goal: Boolean) {
    val doneCount: Int get() = listOf(tracking, salary, budgets, goal).count { it }
    val complete: Boolean get() = doneCount == 4
}

data class DashboardUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val summary: MonthlySummary? = null,
    val budgetStatus: List<BudgetStatus> = emptyList(),
    val recurring: RecurringSummary? = null,
    /** null mientras carga (no mostrar la tarjeta de primeros pasos a medias). */
    val hasSalary: Boolean? = null,
    val currentYear: Int = LocalDate.now().year,
    val currentMonth: Int = LocalDate.now().monthValue,
    val error: String? = null,
)

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val getDashboardDataUseCase: GetDashboardDataUseCase,
    private val getRecurringStatus: GetRecurringStatusUseCase,
    private val goalsStore: com.example.financeapp.data.local.GoalsStore,
    private val tracking: com.example.financeapp.data.local.TrackingStore,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
) : ViewModel() {

    val goals: StateFlow<List<com.example.financeapp.data.local.SavingsGoal>> = goalsStore.goals

    private val setupPrefs = context.getSharedPreferences("setup", android.content.Context.MODE_PRIVATE)
    private val _setupDismissed = MutableStateFlow(setupPrefs.getBoolean("dismissed", false))
    val setupDismissed: StateFlow<Boolean> = _setupDismissed.asStateFlow()
    fun dismissSetup() { _setupDismissed.value = true; setupPrefs.edit().putBoolean("dismissed", true).apply() }

    fun checklist(state: DashboardUiState, goals: List<com.example.financeapp.data.local.SavingsGoal>): SetupChecklist? =
        if (state.isLoading || state.hasSalary == null) null
        else SetupChecklist(tracking.start != null, state.hasSalary, state.budgetStatus.isNotEmpty(), goals.isNotEmpty())

    fun saveGoal(goal: com.example.financeapp.data.local.SavingsGoal) = viewModelScope.launch { goalsStore.upsert(goal) }
    fun deleteGoal(id: String) = viewModelScope.launch { goalsStore.delete(id) }
    fun contribute(id: String, amount: Long) = viewModelScope.launch { goalsStore.contribute(id, amount) }

    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()
    private var loadJob: Job? = null

    /** [userRefresh] = pull-to-refresh: muestra el indicador sin vaciar la pantalla. */
    private val reload = com.example.financeapp.util.ReloadThrottle()

    /** Al volver a la pantalla: recarga solo si pasaron 30 s o la app cambió datos. */
    fun loadIfStale() { if (reload.ready()) load() }

    fun load(userRefresh: Boolean = false) {
        loadJob?.cancel() // la respuesta de un mes anterior nunca pisa al actual
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = userRefresh, error = null) }
            val (year, month) = _uiState.value.run { currentYear to currentMonth }
            try {
                runCatching { goalsStore.sync() }
                val data = getDashboardDataUseCase(year, month)
                val recurringList = runCatching { getRecurringStatus() }.getOrNull()
                val salary = recurringList?.any { r ->
                    SALARY.containsMatchIn(r.item.name) || SALARY.containsMatchIn(r.item.categories?.name.orEmpty())
                }
                val recurring = recurringList?.let { list ->
                    RecurringSummary(
                        total = list.size,
                        paid = list.count { it.status.state == PayState.PAGADO },
                        overdue = list.count { it.status.state == PayState.ATRASADO },
                        dueSoon = list.count { it.status.state == PayState.POR_VENCER },
                    )
                }
                _uiState.update {
                    it.copy(
                        isLoading = false, isRefreshing = false,
                        summary = data.summary, budgetStatus = data.budgetStatus,
                        recurring = recurring ?: it.recurring,
                        hasSalary = salary ?: it.hasSalary ?: false,
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, isRefreshing = false, error = friendlyError(e)) }
            }
        }
    }

    fun nextMonth() = shiftMonth(1)
    fun previousMonth() = shiftMonth(-1)

    private fun shiftMonth(delta: Int) {
        val (y, m) = _uiState.value.run { shiftYearMonth(currentYear, currentMonth, delta) }
        // Vaciamos para no mostrar cifras del mes anterior bajo la etiqueta nueva.
        _uiState.update { it.copy(currentYear = y, currentMonth = m, isLoading = true, summary = null, budgetStatus = emptyList()) }
        load()
    }
}

private val SALARY = Regex("sueldo|salario|remunera|honorario", RegexOption.IGNORE_CASE)
