package com.example.financeapp.data.local

import io.github.jan.supabase.auth.Auth
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject

/**
 * Escribe [values] en el user_metadata de Supabase Auth conservando las demás claves (inicio de la
 * cuenta, metas…), para no depender de si el servidor mezcla o reemplaza. Sin red no hace nada:
 * queda la copia local y se sube en la próxima sincronización.
 */
internal suspend fun Auth.mergeUserMetadata(values: Map<String, JsonElement>) {
    runCatching {
        val current = currentUserOrNull()?.userMetadata.orEmpty()
        updateUser {
            data = buildJsonObject {
                current.forEach { (k, v) -> if (k !in values) put(k, v) }
                values.forEach { (k, v) -> put(k, v) }
            }
        }
    }
}
