package com.example.financeapp.util

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** true mientras la app muestra datos guardados porque no hay conexión. */
object OfflineState {
    private val _offline = MutableStateFlow(false)
    val offline: StateFlow<Boolean> = _offline.asStateFlow()
    fun set(value: Boolean) { _offline.value = value }
}

/** Falla de red (sin internet, DNS, timeout), no un error de permisos o de datos. */
fun isNetworkError(e: Throwable): Boolean =
    generateSequence(e) { it.cause }.take(8).any {
        it is java.io.IOException || it is io.github.jan.supabase.exceptions.HttpRequestException
    }
