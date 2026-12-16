package com.example.financeapp.data.ai

import com.example.financeapp.domain.normalizeDescription
import com.example.financeapp.domain.numbersAreGrounded
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * IA en el teléfono (Gemini Nano vía ML Kit GenAI): nada sale del equipo.
 *
 * Solo REDACTA: recibe los datos ya calculados por la app (domain/Insights.kt) y los dice más
 * natural. Si escribe una cifra que no le dimos, si tarda o si el teléfono no tiene el modelo,
 * devuelve null y la app usa su propio texto. Así una respuesta de la IA nunca trae números malos.
 */
@Singleton
class LocalAi @Inject constructor() {

    enum class Status { CHECKING, UNAVAILABLE, DOWNLOADABLE, DOWNLOADING, READY }

    private val model: GenerativeModel? by lazy { runCatching { Generation.getClient() }.getOrNull() }
    private val _status = MutableStateFlow(Status.CHECKING)
    val status: StateFlow<Status> = _status.asStateFlow()
    private val lock = Mutex() // el modelo atiende una petición a la vez

    suspend fun refresh(): Status {
        if (_status.value == Status.DOWNLOADING) return Status.DOWNLOADING
        val s = when (runCatching { model?.checkStatus() }.getOrNull()) {
            FeatureStatus.AVAILABLE -> Status.READY
            FeatureStatus.DOWNLOADABLE -> Status.DOWNLOADABLE
            FeatureStatus.DOWNLOADING -> Status.DOWNLOADING
            else -> Status.UNAVAILABLE
        }
        _status.value = s
        return s
    }

    /** Descarga el modelo (lo gestiona el sistema; puede tardar unos minutos con wifi). */
    suspend fun download() {
        val m = model ?: return
        _status.value = Status.DOWNLOADING
        runCatching {
            m.download().collect { st ->
                when (st) {
                    is DownloadStatus.DownloadCompleted -> _status.value = Status.READY
                    is DownloadStatus.DownloadFailed -> _status.value = Status.DOWNLOADABLE
                    else -> Unit
                }
            }
        }.onFailure { _status.value = Status.DOWNLOADABLE }
        if (_status.value == Status.DOWNLOADING) refreshAfterDownload()
    }

    private suspend fun refreshAfterDownload() { _status.value = Status.CHECKING; refresh() }

    /**
     * Redacta [facts] siguiendo [task]. null si no hay modelo, tarda más de 20 s o la respuesta
     * trae cifras que no están en [facts].
     */
    suspend fun write(task: String, facts: String): String? {
        if (refresh() != Status.READY) return null
        val prompt = """
            Eres un asistente de finanzas personales dentro de una app. $task
            Reglas: escribe en español de Chile, tuteando, cálido y directo, en máximo 3 frases.
            Usa SOLO las cifras que aparecen en DATOS, escritas igual (ej. ${'$'}12.500). No calcules,
            no redondees ni inventes números. Sin saludos, sin despedidas, sin emojis, sin markdown.

            DATOS:
            $facts
        """.trimIndent()
        val out = generate(prompt) ?: return null
        val clean = out.replace("*", "").replace("#", "").trim()
        return clean.takeIf { it.isNotBlank() && it.length <= 600 && numbersAreGrounded(it, facts) }
    }

    /** Elige una categoría de [names] para un gasto nuevo. null si no está segura o no hay modelo. */
    suspend fun pickCategory(description: String, names: List<String>): String? {
        if (names.isEmpty() || description.isBlank() || refresh() != Status.READY) return null
        val prompt = """
            Clasifica este gasto en UNA de estas categorías: ${names.joinToString(" | ")}.
            Gasto: "$description"
            Responde solo con el nombre exacto de la categoría. Si ninguna calza, responde: ninguna
        """.trimIndent()
        val out = normalizeDescription(generate(prompt) ?: return null)
        return names.firstOrNull { normalizeDescription(it) == out }
            ?: names.firstOrNull { n -> normalizeDescription(n).let { it.isNotEmpty() && out.contains(it) } }
    }

    private suspend fun generate(prompt: String): String? = lock.withLock {
        val m = model ?: return null
        withTimeoutOrNull(20_000) {
            runCatching { m.generateContent(prompt).candidates.firstOrNull()?.text }.getOrNull()
        }
    }
}
