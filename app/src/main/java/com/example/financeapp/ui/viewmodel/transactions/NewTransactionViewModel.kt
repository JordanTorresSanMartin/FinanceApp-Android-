package com.example.financeapp.ui.viewmodel.transactions

import com.example.financeapp.util.friendlyError
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.financeapp.data.model.Category
import com.example.financeapp.data.model.TxType
import com.example.financeapp.domain.repository.FinanceRepository
import com.example.financeapp.util.todayLocalDate
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import javax.inject.Inject

data class NewTransactionUiState(
    val amount: String = "",            // solo dígitos
    val description: String = "",
    val type: String = TxType.GASTO,    // "gasto" | "ingreso"
    val dateText: String = todayLocalDate().toString(), // ISO YYYY-MM-DD
    val selectedCategoryId: String? = null,
    /** La categoría seleccionada la sugirió la app (según anotaciones anteriores). */
    val suggested: Boolean = false,
    val notes: String = "",
    /** Ingreso que devuelve un gasto: va a una categoría de gasto y se descuenta de ella. */
    val reimbursement: Boolean = false,
    val categories: List<Category> = emptyList(),
    val loadingCategories: Boolean = true,
    val isLoading: Boolean = false,
    val isSuccess: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class NewTransactionViewModel @Inject constructor(
    private val repository: FinanceRepository,
    private val ai: com.example.financeapp.data.ai.LocalAi,
) : ViewModel() {

    private val _uiState = MutableStateFlow(NewTransactionUiState())
    val uiState: StateFlow<NewTransactionUiState> = _uiState.asStateFlow()

    private var initialTypeApplied = false

    init {
        loadCategories()
    }

    /** Tipo inicial provisto por el widget (?type=gasto|ingreso). Se aplica una vez. */
    fun setInitialType(type: String?) {
        if (initialTypeApplied) return
        initialTypeApplied = true
        if (type == TxType.INGRESO || type == TxType.GASTO) {
            _uiState.value = _uiState.value.copy(type = type)
        }
    }

    private fun loadCategories() {
        viewModelScope.launch {
            try {
                val cats = repository.getCategories()
                _uiState.value = _uiState.value.copy(categories = cats, loadingCategories = false)
                history = runCatching { repository.getCategoryHistory() }.getOrDefault(emptyMap())
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(loadingCategories = false, error = "Error al cargar categorías")
            }
        }
    }

    fun onAmountChange(raw: String) {
        _uiState.value = _uiState.value.copy(amount = raw.filter { it.isDigit() })
    }

    /** Descripción → categoría de anotaciones anteriores. Mientras el usuario no elija a mano, se sugiere sola. */
    private var history: Map<String, String> = emptyMap()
    private var manualCategory = false

    fun onDescriptionChange(value: String) {
        val s = _uiState.value
        val suggestion = if (manualCategory) null else com.example.financeapp.domain.suggestCategory(history, value)
            ?.takeIf { id -> s.categories.any { it.id == id && if (s.reimbursement) it.type == TxType.GASTO else (it.type == s.type || it.type == "ambos") } }
        _uiState.value = s.copy(
            description = value,
            selectedCategoryId = if (manualCategory) s.selectedCategoryId else suggestion ?: s.selectedCategoryId.takeIf { s.suggested.not() },
            suggested = !manualCategory && suggestion != null,
        )
        aiJob?.cancel()
        if (!manualCategory && suggestion == null && value.trim().length >= 3) aiJob = viewModelScope.launch {
            kotlinx.coroutines.delay(900) // espera a que termine de escribir
            val st = _uiState.value
            val allowed = st.categories.filter { if (st.reimbursement) it.type == TxType.GASTO else it.type == st.type || it.type == "ambos" }
            val name = ai.pickCategory(value.trim(), allowed.map { it.name }) ?: return@launch
            val now = _uiState.value
            if (manualCategory || now.description != value || now.selectedCategoryId != null) return@launch
            val id = allowed.firstOrNull { it.name == name }?.id ?: return@launch
            _uiState.value = now.copy(selectedCategoryId = id, suggested = true)
        }
    }

    /** Si no hay anotaciones parecidas, la IA del teléfono propone la categoría (si la hay). */
    private var aiJob: kotlinx.coroutines.Job? = null

    /** Datos leídos de una boleta: completa solo lo que encontró, sin pisar lo que ya escribió. */
    fun applyReceipt(r: com.example.financeapp.domain.ReceiptData) {
        // Una boleta es un gasto: si estaba en "ingreso", cambia y suelta la categoría de ingreso.
        if (_uiState.value.type != TxType.GASTO) onTypeChange(TxType.GASTO)
        val s = _uiState.value
        _uiState.value = s.copy(
            amount = r.total?.toString() ?: s.amount,
            dateText = r.date?.toString() ?: s.dateText,
        )
        if (s.description.isBlank() && r.merchant != null) onDescriptionChange(r.merchant)
        if (r.total == null) _uiState.value = _uiState.value.copy(error = "No encontré el total en la boleta: revísalo a mano.")
    }
    fun onTypeChange(type: String) { manualCategory = false; _uiState.value = _uiState.value.copy(type = type, selectedCategoryId = null, suggested = false, reimbursement = false) }
    fun onReimbursementChange(on: Boolean) { manualCategory = false; _uiState.value = _uiState.value.copy(reimbursement = on, selectedCategoryId = null, suggested = false) }
    fun onCategorySelected(id: String) { manualCategory = true; _uiState.value = _uiState.value.copy(selectedCategoryId = id, suggested = false) }
    fun onNotesChange(value: String) { _uiState.value = _uiState.value.copy(notes = value) }
    fun onDateChange(iso: String) { _uiState.value = _uiState.value.copy(dateText = iso) }
    fun setToday() { _uiState.value = _uiState.value.copy(dateText = todayLocalDate().toString()) }
    fun setYesterday() { _uiState.value = _uiState.value.copy(dateText = java.time.LocalDate.now().minusDays(1).toString()) }

    fun consumeError() { _uiState.value = _uiState.value.copy(error = null) }

    /** true si el usuario escribió algo (para confirmar antes de descartar). */
    val hasChanges: Boolean
        get() = _uiState.value.let { it.amount.isNotEmpty() || it.description.isNotBlank() || it.notes.isNotBlank() }

    fun save() {
        val s = _uiState.value
        val amountValue = s.amount.toLongOrNull() ?: 0L
        when {
            s.description.isBlank() -> { _uiState.value = s.copy(error = "Ingresa una descripción."); return }
            amountValue <= 0 -> { _uiState.value = s.copy(error = "El monto debe ser mayor a 0."); return }
            s.selectedCategoryId == null -> { _uiState.value = s.copy(error = "Selecciona una categoría."); return }
        }
        val date = try { LocalDate.parse(s.dateText) } catch (e: Exception) {
            _uiState.value = s.copy(error = "Fecha inválida (usa YYYY-MM-DD)."); return
        }

        if (s.isLoading) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            try {
                repository.insertTransaction(
                    date = date,
                    description = s.description.trim(),
                    categoryId = s.selectedCategoryId,
                    type = s.type,
                    amount = amountValue.toDouble(),
                    notes = s.notes.trim().ifBlank { null },
                )
                _uiState.value = _uiState.value.copy(isLoading = false, isSuccess = true)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false, error = friendlyError(e, "No se pudo guardar"))
            }
        }
    }
}
