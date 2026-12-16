package com.example.financeapp.ui.screens.dashboard

import com.example.financeapp.ui.components.Bone
import com.example.financeapp.ui.components.SkeletonCardList
import com.example.financeapp.ui.components.SkeletonScope
import com.example.financeapp.ui.components.FadeThrough
import com.example.financeapp.ui.components.animatedAmount

import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.ExperimentalMaterial3Api
import com.example.financeapp.domain.BUDGET_WARNING
import com.example.financeapp.domain.BUDGET_EXCEEDED
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.financeapp.data.model.BudgetStatus
import com.example.financeapp.ui.components.AlertBanner
import com.example.financeapp.ui.components.AnimatedProgressBar
import com.example.financeapp.ui.components.BudgetAlertItem
import com.example.financeapp.ui.components.CategoryAvatar
import com.example.financeapp.ui.components.QuickAddFab
import com.example.financeapp.ui.components.RoundIconButton
import com.example.financeapp.ui.components.pressable
import com.example.financeapp.ui.theme.FinanceTheme
import com.example.financeapp.ui.viewmodel.dashboard.DashboardUiState
import com.example.financeapp.ui.viewmodel.dashboard.DashboardViewModel
import com.example.financeapp.util.categoryIcon
import com.example.financeapp.util.formatMoneyCLP
import com.example.financeapp.util.monthYearLabel
import com.example.financeapp.util.parseHexColor
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    onNavigateToNewTransaction: (String) -> Unit,
    onNavigateToAnalytics: () -> Unit,
    onNavigateToUpcoming: () -> Unit,
    onNavigateToProfile: () -> Unit = {},
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val goals by viewModel.goals.collectAsStateWithLifecycle()
    val setupDismissed by viewModel.setupDismissed.collectAsStateWithLifecycle()
    val offline by com.example.financeapp.util.OfflineState.offline.collectAsStateWithLifecycle()
    // null = cerrado; Pair(false, null) = nueva meta; Pair(true, meta) = editar.
    var goalSheet by remember { mutableStateOf<Pair<Boolean, com.example.financeapp.data.local.SavingsGoal?>?>(null) }
    val haptics = com.example.financeapp.util.LocalAppHaptics.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.loadIfStale() }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(modifier = Modifier.fillMaxSize()) {
            DashboardHeader(
                monthLabel = monthYearLabel(state.currentYear, state.currentMonth),
                onPrevious = viewModel::previousMonth,
                onNext = viewModel::nextMonth,
                onAnalytics = onNavigateToAnalytics,
                privacy = com.example.financeapp.util.PrivacyMode.enabled,
                onTogglePrivacy = { haptics?.toggle(!com.example.financeapp.util.PrivacyMode.enabled); com.example.financeapp.util.PrivacyMode.toggle() },
            )
            PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = { haptics?.threshold(); viewModel.load(userRefresh = true) },
                modifier = Modifier.fillMaxSize(),
            ) {
                DashboardBody(
                    state = state,
                    onNavigateToUpcoming = onNavigateToUpcoming,
                    offline = offline,
                    goals = goals,
                    checklist = if (setupDismissed) null else viewModel.checklist(state, goals)?.takeUnless { it.complete },
                    onOpenGoal = { goalSheet = (it != null) to it },
                    onSetupTracking = onNavigateToProfile,
                    onSetupSalary = onNavigateToUpcoming,
                    onSetupBudgets = onNavigateToAnalytics,
                    onDismissSetup = viewModel::dismissSetup,
                )
            }
        }
        QuickAddFab(
            onSelectType = onNavigateToNewTransaction,
            modifier = Modifier.align(Alignment.BottomEnd).padding(bottom = com.example.financeapp.ui.components.navBarInset()).padding(20.dp),
        )
    }

    goalSheet?.let { (_, goal) ->
        GoalSheet(
            goal = goal,
            onDismiss = { goalSheet = null },
            onSave = viewModel::saveGoal,
            onContribute = { amount -> goal?.id?.let { viewModel.contribute(it, amount) } },
            onDelete = { goal?.id?.let(viewModel::deleteGoal) },
        )
    }
}

@Composable
private fun DashboardHeader(
    monthLabel: String,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onAnalytics: () -> Unit,
    privacy: Boolean,
    onTogglePrivacy: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundIconButton(Icons.Filled.ChevronLeft, onPrevious, "Mes anterior")
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "PRESUPUESTO",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(monthLabel, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton(Icons.Filled.ChevronRight, onNext, "Mes siguiente")
            Spacer(Modifier.width(8.dp))
            PrivacyButton(privacy, onTogglePrivacy)
            Spacer(Modifier.width(8.dp))
            RoundIconButton(
                icon = Icons.Filled.BarChart,
                onClick = onAnalytics,
                contentDescription = "Análisis por categoría",
                container = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

@Composable
private fun DashboardBody(
    state: DashboardUiState,
    onNavigateToUpcoming: () -> Unit,
    offline: Boolean,
    goals: List<com.example.financeapp.data.local.SavingsGoal>,
    checklist: com.example.financeapp.ui.viewmodel.dashboard.SetupChecklist?,
    onOpenGoal: (com.example.financeapp.data.local.SavingsGoal?) -> Unit,
    onSetupTracking: () -> Unit,
    onSetupSalary: () -> Unit,
    onSetupBudgets: () -> Unit,
    onDismissSetup: () -> Unit,
) {
    val finance = FinanceTheme.colors
    val summary = state.summary
    val monthNet = summary?.balance ?: 0.0
    val cumulative = summary?.cumulativeBalance ?: monthNet
    val income = summary?.totalIncome ?: 0.0
    val expenses = summary?.totalExpenses ?: 0.0
    val savings = summary?.savingsPct ?: 0.0

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 110.dp + com.example.financeapp.ui.components.navBarInset()),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        state.error?.let { err ->
            item {
                Text(
                    "No se pudieron cargar los datos: $err",
                    modifier = Modifier
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .padding(12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
        if (offline) item(key = "offline") { OfflineBanner() }
        // Hero balance
        item {
            Column(
                modifier = Modifier
                    .padding(horizontal = 20.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(24.dp),
            ) {
                Text(
                    "Saldo total",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                )
                // autoSize: montos de 8+ dígitos se achican en vez de cortarse.
                FadeThrough(state.isLoading) { loading -> if (loading) SkeletonScope {
                    Bone(Modifier.padding(vertical = 6.dp).width(220.dp).height(44.dp), RoundedCornerShape(12.dp), MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.14f))
                } else BasicText(
                    formatMoneyCLP(animatedAmount(cumulative)),
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontWeight = FontWeight.Black,
                        color = if (cumulative < 0) finance.expense else MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = 24.sp, maxFontSize = 45.sp),
                ) }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.12f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        if (monthNet >= 0) Icons.Filled.TrendingUp else Icons.Filled.TrendingDown, null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    if (state.isLoading) SkeletonScope { Bone(Modifier.width(170.dp).height(12.dp), color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.18f)) } else Text(
                        "Este mes ${if (monthNet >= 0) "+" else "-"}${formatMoneyCLP(abs(monthNet))} · ${"%.1f".format(savings)}% ahorro",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }

        checklist?.let { c ->
            item(key = "setup") {
                SetupChecklistCard(
                    c, onTracking = onSetupTracking, onSalary = onSetupSalary, onBudgets = onSetupBudgets,
                    onGoal = { onOpenGoal(null) }, onDismiss = onDismissSetup,
                )
            }
        }

        // Alert banner
        item {
            val alertItems = state.budgetStatus.map {
                BudgetAlertItem(
                    id = it.categoryId ?: "",
                    name = it.categoryName ?: "",
                    budget = it.budgetAmount ?: 0.0,
                    spent = it.spent ?: 0.0,
                )
            }
            Box(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                AlertBanner(items = alertItems)
            }
        }

        // Income / Expense
        item {
            Row(
                modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TonalAmountCard(
                    modifier = Modifier.weight(1f),
                    label = "Ingresos",
                    amount = if (state.isLoading) null else income,
                    container = finance.incomeContainer,
                    onContainer = finance.onIncomeContainer,
                    iconBg = finance.income,
                    onIcon = finance.onIncome,
                    icon = Icons.Filled.ArrowDownward,
                )
                TonalAmountCard(
                    modifier = Modifier.weight(1f),
                    label = "Gastos",
                    amount = if (state.isLoading) null else expenses,
                    container = finance.expenseContainer,
                    onContainer = finance.onExpenseContainer,
                    iconBg = finance.expense,
                    onIcon = finance.onExpense,
                    icon = Icons.Filled.ArrowUpward,
                )
            }
        }

        // Próximos pagos access
        item {
            Row(
                modifier = Modifier
                    .padding(horizontal = 20.dp, vertical = 16.dp)
                    .fillMaxWidth()
                    .pressable(onClick = onNavigateToUpcoming, onClickLabel = "Ver próximos pagos")
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.CreditCard, null, tint = MaterialTheme.colorScheme.primary)
                }
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text("Próximos pagos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    val rec = state.recurring
                    val (subtitle, subColor) = when {
                        rec == null || rec.total == 0 -> "Pagos fijos y cuotas de tus estados de cuenta" to MaterialTheme.colorScheme.onSurfaceVariant
                        rec.overdue > 0 -> "${rec.overdue} ${if (rec.overdue == 1) "pago atrasado" else "pagos atrasados"} · ${rec.paid}/${rec.total} pagados" to finance.expense
                        rec.dueSoon > 0 -> "${rec.dueSoon} por vencer · ${rec.paid}/${rec.total} pagados" to finance.warning
                        rec.paid == rec.total -> "Pagos fijos al día (${rec.total}/${rec.total})" to finance.income
                        else -> "${rec.paid}/${rec.total} pagos fijos pagados" to MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = subColor)
                }
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForwardIos, null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp),
                )
            }
        }

        item(key = "goals") { GoalsSection(goals, onOpenGoal) }

        // Section header
        item {
            Row(
                modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth().padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Estado del presupuesto", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "${state.budgetStatus.size} categorías",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (state.isLoading) {
            item(key = "skeleton") {
                SkeletonScope(Modifier.animateItem().padding(horizontal = 20.dp)) { SkeletonCardList(rows = 4) }
            }
        } else if (state.budgetStatus.isEmpty()) {
            item { EmptyBudget() }
        } else {
            items(state.budgetStatus, key = { it.categoryId ?: it.categoryName ?: "" }) { cat ->
                Box(Modifier.animateItem()) { BudgetStatusCard(cat) } // entra con fundido al reemplazar el esqueleto
            }
        }
    }
}

@Composable
private fun TonalAmountCard(
    modifier: Modifier,
    label: String,
    amount: Double?, // null = cargando
    container: Color,
    onContainer: Color,
    iconBg: Color,
    onIcon: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(container)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(30.dp).clip(CircleShape).background(iconBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = onIcon, modifier = Modifier.size(17.dp))
            }
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = onContainer)
        }
        Spacer(Modifier.height(12.dp))
        FadeThrough(amount == null) { loading ->
            if (loading) SkeletonScope { Bone(Modifier.padding(vertical = 4.dp).width(110.dp).height(24.dp), color = onContainer.copy(alpha = 0.16f)) }
            else Text(formatMoneyCLP(animatedAmount(amount ?: 0.0)), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = onContainer)
        }
    }
}

@Composable
private fun BudgetStatusCard(cat: BudgetStatus) {
    val finance = FinanceTheme.colors
    val status = cat.status ?: "ok"
    val statusColor = when (status) {
        BUDGET_EXCEEDED -> finance.expense
        BUDGET_WARNING -> finance.warning
        else -> finance.income
    }
    val statusIcon = when (status) {
        BUDGET_EXCEEDED -> Icons.Filled.Error
        BUDGET_WARNING -> Icons.Filled.Warning
        else -> Icons.Filled.CheckCircle
    }
    val catColor = parseHexColor(cat.color, MaterialTheme.colorScheme.primary)
    val spent = cat.spent ?: 0.0
    val budget = cat.budgetAmount ?: 0.0
    val pct = cat.pctUsed ?: 0.0

    Row(
        modifier = Modifier
            .padding(horizontal = 20.dp, vertical = 5.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryAvatar(icon = categoryIcon(cat.icon), color = catColor)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    cat.categoryName ?: "Sin categoría",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(
                    modifier = Modifier.clip(CircleShape).background(statusColor.copy(alpha = 0.14f))
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(statusIcon, null, tint = statusColor, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("${pct.roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = statusColor)
                }
            }
            Spacer(Modifier.height(10.dp))
            AnimatedProgressBar(pct = pct, color = statusColor)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "${formatMoneyCLP(spent)} de ${formatMoneyCLP(budget)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (status == BUDGET_EXCEEDED) {
                    Text(
                        "+${formatMoneyCLP(spent - budget)} excedido",
                        style = MaterialTheme.typography.labelMedium,
                        color = finance.expense,
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyBudget() {
    Column(
        modifier = Modifier
            .padding(horizontal = 20.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            Icons.Filled.PieChart, null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(42.dp),
        )
        Text("Sin presupuestos este mes", style = MaterialTheme.typography.titleMedium)
        Text(
            "Define montos por categoría en la pestaña Presupuesto para ver tu progreso aquí.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}
