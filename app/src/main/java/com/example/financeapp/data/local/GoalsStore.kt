package com.example.financeapp.data.local

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.jan.supabase.auth.Auth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.time.YearMonth
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Meta de ahorro: [saved] lo va sumando el usuario con "Aportar". [deadline] = "2027-06" o null. */
@Serializable
data class SavingsGoal(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val target: Long,
    val saved: Long = 0,
    val deadline: String? = null,
) {
    val deadlineMonth: YearMonth? get() = deadline?.let { runCatching { YearMonth.parse(it) }.getOrNull() }
    val progress: Float get() = if (target <= 0) 0f else (saved.toFloat() / target).coerceIn(0f, 1f)
    val done: Boolean get() = saved >= target
}

/**
 * Metas de ahorro de la cuenta: viven en el user_metadata de Supabase Auth (teléfono y tablet ven
 * las mismas) y en una copia local para abrir rápido y sin red.
 */
// ponytail: metadata del usuario (pocas metas, texto corto); tabla propia si crecen a decenas.
@Singleton
class GoalsStore @Inject constructor(
    @ApplicationContext context: Context,
    private val auth: Auth,
) {
    private val prefs = context.getSharedPreferences("goals", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(SavingsGoal.serializer())

    private val _goals = MutableStateFlow(decode(prefs.getString(KEY, null)))
    val goals: StateFlow<List<SavingsGoal>> = _goals.asStateFlow()

    /** Trae las metas de la cuenta; si la cuenta aún no tiene y este equipo sí, las sube. */
    suspend fun sync() {
        val meta = auth.currentUserOrNull()?.userMetadata ?: return
        val remote = meta[META]?.jsonPrimitive?.contentOrNull
        if (remote != null) saveLocal(decode(remote))
        else if (_goals.value.isNotEmpty()) push()
    }

    suspend fun upsert(goal: SavingsGoal) {
        val list = _goals.value
        saveLocal(if (list.any { it.id == goal.id }) list.map { if (it.id == goal.id) goal else it } else list + goal)
        push()
    }

    suspend fun delete(id: String) {
        saveLocal(_goals.value.filterNot { it.id == id })
        push()
    }

    /** Suma (o resta, si es negativo) a lo ahorrado; nunca baja de 0. */
    suspend fun contribute(id: String, amount: Long) {
        _goals.value.firstOrNull { it.id == id }?.let { upsert(it.copy(saved = (it.saved + amount).coerceAtLeast(0))) }
    }

    private fun saveLocal(list: List<SavingsGoal>) {
        _goals.value = list
        prefs.edit().putString(KEY, json.encodeToString(serializer, list)).apply()
    }

    private suspend fun push() = auth.mergeUserMetadata(mapOf(META to JsonPrimitive(json.encodeToString(serializer, _goals.value))))

    private fun decode(raw: String?): List<SavingsGoal> =
        raw?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() }.orEmpty()

    private companion object {
        const val KEY = "goals"
        const val META = "savings_goals"
    }
}
