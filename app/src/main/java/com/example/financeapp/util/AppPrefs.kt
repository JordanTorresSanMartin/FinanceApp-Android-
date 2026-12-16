package com.example.financeapp.util

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Preferencias de la app en este equipo (no se sincronizan: cada uno decide en su teléfono).
 * Son estado de Compose: cambiar una recompone al tiro las pantallas que la leen.
 * [init] se llama una vez en FinanceApplication.
 */
private const val PREFS = "app_prefs"

/** Oculta todos los montos de las pantallas ("$ •••••"). Para usar la app en público. */
object PrivacyMode {
    var enabled by mutableStateOf(false)
        private set
    private var prefs: android.content.SharedPreferences? = null

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).also { enabled = it.getBoolean("privacy", false) }
    }

    fun set(value: Boolean) { enabled = value; prefs?.edit()?.putBoolean("privacy", value)?.apply() }
    fun toggle() = set(!enabled)
}

/** Fondo negro puro en modo oscuro (pantallas OLED): resalta el vidrio y ahorra batería. */
object AmoledMode {
    var enabled by mutableStateOf(false)
        private set
    private var prefs: android.content.SharedPreferences? = null

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).also { enabled = it.getBoolean("amoled", false) }
    }

    fun set(value: Boolean) { enabled = value; prefs?.edit()?.putBoolean("amoled", value)?.apply() }
}
