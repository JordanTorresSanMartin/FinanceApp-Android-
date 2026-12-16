package com.example.financeapp.ui.screens.dashboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.financeapp.data.local.SavingsGoal
import com.example.financeapp.domain.monthlyNeeded
import com.example.financeapp.ui.components.AnimatedProgressBar
import com.example.financeapp.ui.components.RoundIconButton
import com.example.financeapp.ui.components.pressable
import com.example.financeapp.ui.theme.FinanceTheme
import com.example.financeapp.ui.viewmodel.dashboard.SetupChecklist
import com.example.financeapp.util.LocalAppHaptics
import com.example.financeapp.util.ThousandsTransformation
import com.example.financeapp.util.formatMoneyCLP
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val monthFmt = DateTimeFormatter.ofPattern("MMM yyyy", Locale.forLanguageTag("es-CL"))
private val monthLongFmt = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.forLanguageTag("es-CL"))

/** Aviso discreto cuando lo que se ve viene de la copia guardada (sin internet). */
@Composable
internal fun OfflineBanner() {
    Row(
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp).fillMaxWidth()
            .clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.CloudOff, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            "Sin conexión · mostrando tus últimos datos guardados",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ── Primeros pasos ───────────────────────────────────────────────────────────────

@Composable
internal fun SetupChecklistCard(
    checklist: SetupChecklist,
    onTracking: () -> Unit,
    onSalary: () -> Unit,
    onBudgets: () -> Unit,
    onGoal: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp).fillMaxWidth()
            .clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Deja tu app lista", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("${checklist.doneCount} de 4 pasos", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            RoundIconButton(Icons.Filled.Close, onDismiss, "Ocultar primeros pasos", size = 36.dp)
        }
        Spacer(Modifier.height(4.dp))
        AnimatedProgressBar(pct = checklist.doneCount * 25.0, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(4.dp))
        ChecklistRow("Define tu saldo inicial", "Perfil → Llevar la cuenta desde", checklist.tracking, onTracking)
        ChecklistRow("Agrega tu sueldo como pago fijo", "Pagos → Fijos → nuevo pago con categoría de ingreso", checklist.salary, onSalary)
        ChecklistRow("Crea tus presupuestos", "Análisis → Presupuesto", checklist.budgets, onBudgets)
        ChecklistRow("Crea una meta de ahorro", "Un viaje, un fondo de emergencia…", checklist.goal, onGoal)
    }
}

@Composable
private fun ChecklistRow(title: String, hint: String, done: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .pressable(onClick = onClick, enabled = !done, onClickLabel = title)
            .clip(RoundedCornerShape(16.dp)).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (done) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked, null,
            tint = if (done) FinanceTheme.colors.income else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(
                title, style = MaterialTheme.typography.bodyLarge,
                color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            if (!done) Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!done) Icon(Icons.Filled.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ── Metas de ahorro ──────────────────────────────────────────────────────────────

@Composable
internal fun GoalsSection(goals: List<SavingsGoal>, onOpen: (SavingsGoal?) -> Unit) {
    Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Metas de ahorro", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = { onOpen(null) }) {
                Icon(Icons.Filled.Add, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Nueva")
            }
        }
        if (goals.isEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().pressable(onClick = { onOpen(null) }, onClickLabel = "Crear meta")
                    .clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Savings, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                Column(Modifier.padding(start = 14.dp)) {
                    Text("Ponle nombre a tu próximo ahorro", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Te digo cuánto apartar cada mes para llegar a tiempo.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        goals.forEach { GoalCard(it) { onOpen(it) } }
    }
}

@Composable
private fun GoalCard(goal: SavingsGoal, onClick: () -> Unit) {
    val finance = FinanceTheme.colors
    val needed = monthlyNeeded(goal.target, goal.saved, goal.deadlineMonth, YearMonth.now())
    Column(
        modifier = Modifier.fillMaxWidth().pressable(onClick = onClick, onClickLabel = "Editar ${goal.name}")
            .clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(goal.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(
                "${(goal.progress * 100).toInt()}%", style = MaterialTheme.typography.labelLarge,
                color = if (goal.done) finance.income else MaterialTheme.colorScheme.primary,
            )
        }
        AnimatedProgressBar(pct = goal.progress * 100.0, color = if (goal.done) finance.income else MaterialTheme.colorScheme.primary)
        Text(
            "${formatMoneyCLP(goal.saved.toDouble())} de ${formatMoneyCLP(goal.target.toDouble())}",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val hint = when {
            goal.done -> "¡Meta cumplida!"
            needed != null && goal.deadlineMonth!!.isBefore(YearMonth.now()) -> "La fecha ya pasó: faltan ${formatMoneyCLP(needed.toDouble())}"
            needed != null -> "Aparta ${formatMoneyCLP(needed.toDouble())} al mes hasta ${goal.deadlineMonth!!.format(monthFmt)}"
            else -> null
        }
        hint?.let { Text(it, style = MaterialTheme.typography.labelLarge, color = if (goal.done) finance.income else MaterialTheme.colorScheme.onSurface) }
    }
}

/** Crear, editar, aportar o borrar una meta. [goal] null = nueva. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GoalSheet(
    goal: SavingsGoal?,
    onDismiss: () -> Unit,
    onSave: (SavingsGoal) -> Unit,
    onContribute: (Long) -> Unit,
    onDelete: () -> Unit,
) {
    val haptics = LocalAppHaptics.current
    var name by rememberSaveable { mutableStateOf(goal?.name.orEmpty()) }
    var target by rememberSaveable { mutableStateOf(goal?.target?.takeIf { it > 0 }?.toString().orEmpty()) }
    var saved by rememberSaveable { mutableStateOf(goal?.saved?.takeIf { it > 0 }?.toString().orEmpty()) }
    var deadline by rememberSaveable { mutableStateOf(goal?.deadline ?: YearMonth.now().plusMonths(6).toString()) }
    var hasDeadline by rememberSaveable { mutableStateOf(goal == null || goal.deadline != null) }
    var contribution by rememberSaveable { mutableStateOf("") }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val ym = YearMonth.parse(deadline)
    val targetValue = target.toLongOrNull() ?: 0L
    val valid = name.isNotBlank() && targetValue > 0
    val digits = { v: String -> v.filter { it.isDigit() }.take(12) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(if (goal == null) "Nueva meta" else goal.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

            if (goal != null && !goal.done) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = contribution, onValueChange = { contribution = digits(it) },
                        label = { Text("Aportar") }, prefix = { Text("$") }, singleLine = true,
                        visualTransformation = ThousandsTransformation,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    FilledTonalButton(
                        enabled = (contribution.toLongOrNull() ?: 0) > 0,
                        onClick = { haptics?.success(); onContribute(contribution.toLong()); onDismiss() },
                    ) { Text("Sumar") }
                }
            }

            OutlinedTextField(
                value = name, onValueChange = { name = it.take(40) }, label = { Text("Nombre (ej. Viaje al sur)") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = target, onValueChange = { target = digits(it) }, label = { Text("Monto objetivo") },
                prefix = { Text("$") }, singleLine = true, visualTransformation = ThousandsTransformation,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = saved, onValueChange = { saved = digits(it) }, label = { Text("Ya tengo ahorrado") },
                prefix = { Text("$") }, singleLine = true, visualTransformation = ThousandsTransformation,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Fecha límite", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                TextButton(onClick = { hasDeadline = !hasDeadline }) { Text(if (hasDeadline) "Sin fecha" else "Poner fecha") }
            }
            AnimatedVisibility(hasDeadline) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RoundIconButton(Icons.Filled.ChevronLeft, { deadline = ym.minusMonths(1).toString() }, "Mes anterior", size = 36.dp)
                    Text(
                        ym.format(monthLongFmt).replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
                    )
                    RoundIconButton(Icons.Filled.ChevronRight, { deadline = ym.plusMonths(1).toString() }, "Mes siguiente", size = 36.dp)
                }
            }
            if (valid && hasDeadline) {
                val needed = monthlyNeeded(targetValue, saved.toLongOrNull() ?: 0, ym, YearMonth.now())
                if (needed != null && needed > 0) Text(
                    "Necesitas apartar ${formatMoneyCLP(needed.toDouble())} al mes.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (goal != null) TextButton(onClick = { confirmDelete = true }) {
                    Text(if (confirmDelete) "Toca de nuevo para borrar" else "Borrar", color = MaterialTheme.colorScheme.error)
                }
                Box(Modifier.weight(1f))
                FilledTonalButton(
                    enabled = valid,
                    onClick = {
                        haptics?.success()
                        onSave(
                            (goal ?: SavingsGoal(name = "", target = 0)).copy(
                                name = name.trim(), target = targetValue, saved = saved.toLongOrNull() ?: 0,
                                deadline = if (hasDeadline) deadline else null,
                            ),
                        )
                        onDismiss()
                    },
                ) { Text("Guardar", fontWeight = FontWeight.SemiBold) }
            }
            if (confirmDelete) {
                // Segundo toque confirma: borrar una meta no se puede deshacer.
                TextButton(onClick = { haptics?.undo(); onDelete(); onDismiss() }, modifier = Modifier.align(Alignment.Start)) {
                    Text("Sí, borrar \"${goal?.name}\"", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** Ojo del encabezado: muestra u oculta los montos (modo privacidad). */
@Composable
internal fun PrivacyButton(enabled: Boolean, onToggle: () -> Unit) = RoundIconButton(
    icon = if (enabled) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
    onClick = onToggle,
    contentDescription = if (enabled) "Mostrar montos" else "Ocultar montos",
)

