package com.example.financeapp.data.local

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.jan.supabase.auth.Auth
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.time.YearMonth
import javax.inject.Inject
import javax.inject.Singleton

/**
 * "Empezar de cero": desde qué mes se lleva la cuenta y con cuánto se parte. El saldo total y el
 * % de ahorro ignoran los meses anteriores (que quedaron sin anotar) y arrancan en [initialBalance].
 *
 * Se guarda en el user_metadata de Supabase Auth para que el teléfono y la tablet vean lo mismo;
 * las preferencias locales son solo caché (sin red se usa lo último sincronizado).
 */
// ponytail: metadata del usuario en vez de tabla; otra sesión ve un cambio al renovar el token (≤1 h).
@Singleton
class TrackingStore @Inject constructor(
    @ApplicationContext context: Context,
    private val auth: Auth,
) {
    private val prefs = context.getSharedPreferences("tracking", Context.MODE_PRIVATE)

    val start: YearMonth?
        get() = prefs.getString(KEY_START, null)?.let { runCatching { YearMonth.parse(it) }.getOrNull() }

    val initialBalance: Double
        get() = prefs.getLong(KEY_INITIAL, 0L).toDouble()

    suspend fun save(start: YearMonth?, initialBalance: Long) {
        saveLocal(start, initialBalance)
        push(start, initialBalance)
    }

    /**
     * Trae lo guardado en la cuenta; si la cuenta aún no lo tiene pero este equipo sí (versiones
     * anteriores lo guardaban solo en el teléfono), lo sube. Sin sesión, no hace nada.
     */
    suspend fun sync() {
        val meta = auth.currentUserOrNull()?.userMetadata ?: return
        if (meta.containsKey(META_START)) {
            val remoteStart = meta[META_START]?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() }?.let { runCatching { YearMonth.parse(it) }.getOrNull() }
            saveLocal(remoteStart, meta[META_INITIAL]?.jsonPrimitive?.longOrNull ?: 0L)
        } else if (prefs.contains(KEY_START) || prefs.contains(KEY_INITIAL)) {
            push(start, initialBalance.toLong())
        }
    }

    private fun saveLocal(start: YearMonth?, initialBalance: Long) {
        prefs.edit().putString(KEY_START, start?.toString()).putLong(KEY_INITIAL, initialBalance).apply()
    }

    // "" = desde siempre; la clave presente marca que ya se configuró. Sin red, queda local.
    private suspend fun push(start: YearMonth?, initialBalance: Long) {
        runCatching {
            auth.updateUser {
                data = buildJsonObject {
                    put(META_START, start?.toString() ?: "")
                    put(META_INITIAL, initialBalance)
                }
            }
        }
    }

    private companion object {
        const val KEY_START = "start"       // "2026-12"
        const val KEY_INITIAL = "initial"   // CLP
        const val META_START = "tracking_start"
        const val META_INITIAL = "tracking_initial"
    }
}
