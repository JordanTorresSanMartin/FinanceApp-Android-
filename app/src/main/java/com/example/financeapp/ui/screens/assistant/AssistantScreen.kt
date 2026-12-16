package com.example.financeapp.ui.screens.assistant

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.financeapp.data.ai.LocalAi
import com.example.financeapp.domain.Insight
import com.example.financeapp.domain.Tone
import com.example.financeapp.ui.components.Bone
import com.example.financeapp.ui.components.RoundIconButton
import com.example.financeapp.ui.components.SkeletonScope
import com.example.financeapp.ui.components.navBarInset
import com.example.financeapp.ui.theme.FinanceTheme
import com.example.financeapp.ui.viewmodel.assistant.AssistantViewModel
import com.example.financeapp.ui.viewmodel.assistant.Phrase
import com.example.financeapp.util.ThousandsTransformation
import com.example.financeapp.util.formatMoneyCLP
import com.example.financeapp.util.privacyText

/** Pestaña "Asistente": análisis calculado por la app, redactado por la IA del teléfono si está. */
@Composable
fun AssistantScreen(viewModel: AssistantViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val aiStatus by viewModel.aiStatus.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(state.message) {
        state.message?.let { android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_SHORT).show(); viewModel.consumeMessage() }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 24.dp + navBarInset()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "ai") { AiStatusCard(aiStatus, viewModel::downloadAi) }

        if (state.loading) {
            item(key = "skeleton") {
                SkeletonScope {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        repeat(3) { Bone(Modifier.fillMaxWidth().height(96.dp), RoundedCornerShape(24.dp)) }
                    }
                }
            }
            return@LazyColumn
        }
        state.error?.let { err ->
            item(key = "error") {
                Section("No pude cargar tus datos") {
                    Text(err, style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = viewModel::load) { Text("Reintentar") }
                }
            }
            return@LazyColumn
        }

        state.week?.let { w -> item(key = "week") { Section("Tu semana") { PhraseText(w) } } }

        if (state.insights.isNotEmpty()) item(key = "insights") {
            Section("Este mes") { state.insights.forEach { InsightRow(it) } }
        }

        item(key = "ask") { AskSection(state.answer, state.answering, viewModel::ask) }
        item(key = "plan") { PlanSection(state.plan, state.planning, viewModel::plan) }

        if (state.subscriptions.isNotEmpty()) {
            item(key = "subs-title") {
                Column {
                    Text("¿Son pagos fijos?", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        "Se cobran todos los meses y aún no están en tus pagos fijos.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(state.subscriptions, key = { "sub-" + it.name }) { c ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow).padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(c.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${formatMoneyCLP(c.amount)} · día ${c.billingDay} · ${c.months} meses seguidos",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FilledTonalButton(onClick = { viewModel.addSubscription(c) }) { Text("Agregar") }
                    RoundIconButton(Icons.Filled.Close, { viewModel.dismissSubscription(c) }, "Descartar ${c.name}", size = 36.dp, container = Color.Transparent)
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(18.dp).animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        content()
    }
}

@Composable
private fun PhraseText(p: Phrase) {
    Text(privacyText(p.text), style = MaterialTheme.typography.bodyLarge)
    if (p.byAi) Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text("Redactado por la IA de tu teléfono", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun InsightRow(i: Insight) {
    val finance = FinanceTheme.colors
    val color = when (i.tone) {
        Tone.WARN -> finance.expense
        Tone.GOOD -> finance.income
        Tone.INFO -> MaterialTheme.colorScheme.primary
    }
    Row(Modifier.padding(vertical = 4.dp)) {
        Spacer(Modifier.padding(top = 6.dp).size(8.dp).clip(RoundedCornerShape(4.dp)).background(color))
        Column(Modifier.padding(start = 12.dp)) {
            Text(privacyText(i.title), style = MaterialTheme.typography.titleSmall)
            Text(privacyText(i.detail), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AskSection(answer: Phrase?, answering: Boolean, onAsk: (String) -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current
    val send = { if (q.isNotBlank()) { keyboard?.hide(); onAsk(q) } }
    Section("Pregúntale a tus finanzas") {
        OutlinedTextField(
            value = q, onValueChange = { q = it.take(120) }, singleLine = true,
            placeholder = { Text("¿Cuánto gasté en Uber este año?") },
            trailingIcon = { RoundIconButton(Icons.AutoMirrored.Filled.Send, send, "Preguntar", size = 36.dp, container = Color.Transparent) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { send() }),
            modifier = Modifier.fillMaxWidth(),
        )
        answer?.let { PhraseText(it) }
        if (answering) Bone(Modifier.fillMaxWidth(0.6f).height(12.dp))
    }
}

@Composable
private fun PlanSection(plan: Phrase?, planning: Boolean, onPlan: (Long) -> Unit) {
    var amount by rememberSaveable { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current
    Section("Plan para ahorrar más") {
        Text(
            "¿Cuánto más quieres ahorrar al mes? Te digo de dónde sacarlo según tus gastos reales.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = amount, onValueChange = { v -> amount = v.filter { it.isDigit() }.take(10) },
                prefix = { Text("$") }, singleLine = true, visualTransformation = ThousandsTransformation,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
            FilledTonalButton(
                enabled = (amount.toLongOrNull() ?: 0) > 0,
                onClick = { keyboard?.hide(); onPlan(amount.toLong()) },
            ) { Text("Armar plan") }
        }
        plan?.let { PhraseText(it) }
        if (planning) Bone(Modifier.fillMaxWidth(0.6f).height(12.dp))
    }
}

@Composable
private fun AiStatusCard(status: LocalAi.Status, onDownload: () -> Unit) {
    val (text, action) = when (status) {
        LocalAi.Status.READY -> "IA del teléfono activa: redacta tus resúmenes sin enviar nada a internet." to false
        LocalAi.Status.DOWNLOADABLE -> "Tu teléfono puede usar IA local (Gemini Nano) para redactar los análisis." to true
        LocalAi.Status.DOWNLOADING -> "Descargando la IA del teléfono… sigue usando la app." to false
        LocalAi.Status.CHECKING -> "Revisando si tu teléfono tiene IA local…" to false
        LocalAi.Status.UNAVAILABLE -> "Este equipo no tiene IA local: los análisis los arma la app igual, con las mismas cifras." to false
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.AutoAwesome, null, modifier = Modifier.size(20.dp),
            tint = if (status == LocalAi.Status.READY) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f).padding(horizontal = 10.dp))
        if (action) TextButton(onClick = onDownload) { Text("Activar") }
    }
}
