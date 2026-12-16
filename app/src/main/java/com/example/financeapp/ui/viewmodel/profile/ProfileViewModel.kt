package com.example.financeapp.ui.viewmodel.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.financeapp.domain.repository.FinanceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ProfileUiState(
    val email: String = "",
    val name: String = "Usuario",
)

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val repository: FinanceRepository,
    private val tracking: com.example.financeapp.data.local.TrackingStore,
    private val ai: com.example.financeapp.data.ai.LocalAi,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
) : ViewModel() {

    val aiStatus = ai.status
    fun refreshAi() { viewModelScope.launch { ai.refresh() } }
    fun downloadAi() { viewModelScope.launch { ai.download() } }

    /** Archivo listo para compartir (uri, tipo); la pantalla abre "Compartir" y lo consume. */
    private val _share = kotlinx.coroutines.flow.MutableStateFlow<Pair<android.net.Uri, String>?>(null)
    val share: kotlinx.coroutines.flow.StateFlow<Pair<android.net.Uri, String>?> = _share
    fun consumeShare() { _share.value = null }
    private val _exporting = kotlinx.coroutines.flow.MutableStateFlow(false)
    val exporting: kotlinx.coroutines.flow.StateFlow<Boolean> = _exporting

    /** [wholeYear] false = mes actual. [pdf] false = CSV. */
    fun export(wholeYear: Boolean, pdf: Boolean) {
        if (_exporting.value) return
        viewModelScope.launch {
            _exporting.value = true
            try {
                val today = java.time.LocalDate.now()
                val from = if (wholeYear) today.withDayOfYear(1) else today.withDayOfMonth(1)
                val to = if (wholeYear) today.withMonth(12).withDayOfMonth(31) else today.withDayOfMonth(today.lengthOfMonth())
                val txs = repository.getTransactionsBetween(
                    kotlinx.datetime.LocalDate(from.year, from.monthValue, from.dayOfMonth),
                    kotlinx.datetime.LocalDate(to.year, to.monthValue, to.dayOfMonth),
                )
                val cats = repository.getCategories()
                val label = if (wholeYear) "${today.year}" else "%d-%02d".format(today.year, today.monthValue)
                val title = if (wholeYear) "Resumen ${today.year}" else "Resumen de " + com.example.financeapp.util.monthYearLabel(today.year, today.monthValue)
                val uri = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    if (pdf) com.example.financeapp.util.Exporter.pdf(context, txs, cats, title, label)
                    else com.example.financeapp.util.Exporter.csv(context, txs, cats, label)
                }
                _share.value = uri to if (pdf) "application/pdf" else "text/csv"
            } catch (e: Exception) {
                _message.value = com.example.financeapp.util.friendlyError(e, "No se pudo exportar")
            } finally {
                _exporting.value = false
            }
        }
    }

    /** Desde qué mes se lleva la cuenta y con cuánto se parte (null = desde siempre). */
    val trackingStart: java.time.YearMonth? get() = tracking.start
    val initialBalance: Long get() = tracking.initialBalance.toLong()

    private val _categories = kotlinx.coroutines.flow.MutableStateFlow<List<com.example.financeapp.data.model.Category>>(emptyList())
    val categories: kotlinx.coroutines.flow.StateFlow<List<com.example.financeapp.data.model.Category>> = _categories
    private val _message = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    val message: kotlinx.coroutines.flow.StateFlow<String?> = _message
    fun consumeMessage() { _message.value = null }

    fun loadCategories() {
        viewModelScope.launch {
            runCatching { repository.getCategories() }
                .onSuccess { _categories.value = it }
                .onFailure { _message.value = com.example.financeapp.util.friendlyError(it, "No se pudieron cargar las categorías.") }
        }
    }

    fun saveCategory(id: String?, name: String, type: String, icon: String, color: String) {
        viewModelScope.launch {
            runCatching { repository.saveCategory(id, name.trim(), type, icon, color) }
                .onSuccess { _message.value = if (id == null) "Categoría \"${name.trim()}\" creada" else "Categoría actualizada"; loadCategories() }
                .onFailure { _message.value = com.example.financeapp.util.friendlyError(it, "No se pudo guardar la categoría.") }
        }
    }

    fun saveTracking(start: java.time.YearMonth?, initial: Long) {
        viewModelScope.launch {
            tracking.save(start, initial)
            com.example.financeapp.util.DataVersion.bump() // el inicio recalcula el saldo al volver
        }
    }

    val uiState: ProfileUiState = repository.currentUserEmail().orEmpty().let { email ->
        ProfileUiState(email = email, name = email.substringBefore('@').ifBlank { "Usuario" })
    }

    /** La navegación al login la hace FinanceNavHost al cambiar la sesión. */
    fun logout() {
        viewModelScope.launch { runCatching { repository.signOut() } }
    }
}
