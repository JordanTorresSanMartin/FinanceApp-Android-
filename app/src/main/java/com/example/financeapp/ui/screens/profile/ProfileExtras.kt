package com.example.financeapp.ui.screens.profile

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.financeapp.data.ai.LocalAi
import com.example.financeapp.notifications.DueAlerts
import com.example.financeapp.notifications.NotifPrefs
import com.example.financeapp.notifications.SmartAlerts
import com.example.financeapp.util.AmoledMode
import com.example.financeapp.util.LocalAppHaptics
import com.example.financeapp.util.PrivacyMode

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
        )
        Column(Modifier.clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow)) { content() }
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String?, checked: Boolean, icon: ImageVector? = null, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val haptics = LocalAppHaptics.current
    Row(
        Modifier.fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = { haptics?.toggle(it); onChange(it) })
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon?.let { Icon(it, null, tint = MaterialTheme.colorScheme.primary); }
        Column(Modifier.weight(1f).padding(start = if (icon != null) 14.dp else 0.dp, end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
internal fun AppearanceGroup() = Group("Apariencia") {
    ToggleRow(
        "Ocultar montos", "Modo privacidad: tapa los saldos en pantalla (también con el ojo de Inicio).",
        PrivacyMode.enabled, Icons.Filled.VisibilityOff,
    ) { PrivacyMode.set(it) }
    ToggleRow(
        "Negro puro", "En modo oscuro usa fondo negro total: se ve más premium y gasta menos batería en pantallas OLED.",
        AmoledMode.enabled, Icons.Filled.DarkMode,
    ) { AmoledMode.set(it) }
}

@Composable
internal fun NotificationsGroup() {
    val context = LocalContext.current
    var permitted by remember { mutableStateOf(SmartAlerts.canNotify(context)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { permitted = it }
    // Estado local para que el interruptor responda al tiro (NotifPrefs no es observable).
    val keys = listOf(
        NotifPrefs.DUE to ("Pagos y cuotas del día" to "Aviso con lo que vence hoy."),
        NotifPrefs.BUDGET to ("Presupuesto al 80% y 100%" to "Una vez por categoría al mes."),
        NotifPrefs.UNUSUAL to ("Gasto inusual" to "Cuando un gasto es mucho mayor a lo normal en su categoría."),
        NotifPrefs.SALARY to ("Día de sueldo" to "Recordatorio para apartar el ahorro (y tu meta) apenas llega."),
        NotifPrefs.WEEKLY to ("Resumen semanal" to "Los domingos: cuánto gastaste y en qué."),
        NotifPrefs.MONTH_END to ("Cierre de mes" to "El último día: ingresos, gastos y cuánto ahorraste."),
    )
    val states = remember { keys.associate { (k, _) -> k to mutableStateOf(NotifPrefs.isOn(context, k)) } }
    Group("Notificaciones") {
        if (!permitted && Build.VERSION.SDK_INT >= 33) Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Las notificaciones están desactivadas para la app.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            TextButton(onClick = { ask.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text("Permitir") }
        }
        keys.forEach { (k, labels) ->
            val s = states.getValue(k)
            ToggleRow(labels.first, labels.second, s.value) { on ->
                s.value = on
                NotifPrefs.set(context, k, on)
                if (k == NotifPrefs.DUE) DueAlerts.checkNow(context) // limpia o vuelve a mostrar el aviso de hoy
            }
        }
    }
}

@Composable
internal fun ExportGroup(exporting: Boolean, onExport: (wholeYear: Boolean, pdf: Boolean) -> Unit) = Group("Exportar") {
    var year by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "Descarga tus movimientos para Excel o un resumen en PDF para guardar o enviar.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !year, onClick = { year = false }, label = { Text("Este mes") })
            FilterChip(selected = year, onClick = { year = true }, label = { Text("Este año") })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(enabled = !exporting, onClick = { onExport(year, false) }, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.Description, null, Modifier.size(18.dp)); Text("  Excel (CSV)")
            }
            FilledTonalButton(enabled = !exporting, onClick = { onExport(year, true) }, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.PictureAsPdf, null, Modifier.size(18.dp)); Text(if (exporting) "  Preparando…" else "  PDF")
            }
        }
    }
}

@Composable
internal fun AiGroup(status: LocalAi.Status, onDownload: () -> Unit) = Group("Inteligencia artificial") {
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text("IA en el teléfono", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Normal)
            Text(
                when (status) {
                    LocalAi.Status.READY -> "Activa. Redacta resúmenes y sugiere categorías sin enviar tus datos a internet."
                    LocalAi.Status.DOWNLOADABLE -> "Disponible para tu teléfono (Gemini Nano). Se descarga una vez, con wifi."
                    LocalAi.Status.DOWNLOADING -> "Descargando… puedes seguir usando la app."
                    LocalAi.Status.CHECKING -> "Revisando…"
                    LocalAi.Status.UNAVAILABLE -> "Este equipo no la soporta. Los análisis funcionan igual, redactados por la app."
                },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (status == LocalAi.Status.DOWNLOADABLE) TextButton(onClick = onDownload) { Text("Activar") }
    }
}
