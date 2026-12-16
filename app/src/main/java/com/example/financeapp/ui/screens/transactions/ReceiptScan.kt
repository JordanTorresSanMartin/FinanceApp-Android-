package com.example.financeapp.ui.screens.transactions

import android.content.Context
import android.graphics.Rect
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.financeapp.domain.ReceiptData
import com.example.financeapp.domain.parseReceipt
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text as MlText
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import kotlin.math.abs

/** Botones "Escanear boleta" (cámara) y "Desde galería": leen la foto en el teléfono (ML Kit) y completan el formulario. */
@Composable
internal fun ReceiptScanRow(onResult: (ReceiptData) -> Unit, onError: (String) -> Unit) {
    val context = LocalContext.current
    var reading by remember { mutableStateOf(false) }
    var pendingPhoto by rememberSaveable { mutableStateOf<String?>(null) }

    val read: (Uri) -> Unit = { uri ->
        reading = true
        readReceipt(context, uri) { result ->
            reading = false
            result.fold(onResult) { onError("No pude leer la boleta. Prueba con más luz y la boleta derecha.") }
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = pendingPhoto?.let(Uri::parse)
        if (ok && uri != null) read(uri)
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(read) }

    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AssistChip(
            enabled = !reading,
            onClick = {
                val file = File(context.cacheDir, "shared/boleta.jpg").apply { parentFile?.mkdirs() }
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                pendingPhoto = uri.toString()
                runCatching { camera.launch(uri) }.onFailure { onError("No encontré una app de cámara") }
            },
            label = { Text(if (reading) "Leyendo boleta…" else "Escanear boleta") },
            leadingIcon = { Icon(Icons.Filled.PhotoCamera, null, Modifier.size(18.dp)) },
        )
        AssistChip(
            enabled = !reading,
            onClick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            label = { Text("Desde galería") },
            leadingIcon = { Icon(Icons.Filled.PhotoLibrary, null, Modifier.size(18.dp)) },
        )
    }
}

private fun readReceipt(context: Context, uri: Uri, done: (Result<ReceiptData>) -> Unit) {
    val image = runCatching { InputImage.fromFilePath(context, uri) }.getOrElse { done(Result.failure(it)); return }
    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    recognizer.process(image)
        .addOnSuccessListener { text -> done(Result.success(parseReceipt(rows(text)))) }
        .addOnFailureListener { done(Result.failure(it)) }
        .addOnCompleteListener { recognizer.close() }
}

/**
 * El OCR entrega bloques por columna ("TOTAL" a la izquierda, "$14.480" a la derecha): se rearman
 * las filas juntando líneas a la misma altura, de izquierda a derecha.
 */
private fun rows(text: MlText): List<String> {
    val lines = text.textBlocks.flatMap { it.lines }.mapNotNull { l -> l.boundingBox?.let { it to l.text } }
        .sortedBy { it.first.centerY() }
    val rows = mutableListOf<MutableList<Pair<Rect, String>>>()
    for (l in lines) {
        val head = rows.lastOrNull()?.first()?.first
        if (head != null && abs(head.centerY() - l.first.centerY()) < head.height() / 2) rows.last() += l
        else rows += mutableListOf(l)
    }
    return rows.map { r -> r.sortedBy { it.first.left }.joinToString(" ") { it.second } }
}
