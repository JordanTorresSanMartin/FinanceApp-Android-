@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.example.financeapp.ui.screens.main

import androidx.compose.material.icons.filled.CalendarMonth
import com.example.financeapp.ui.screens.analysis.AnalysisHub
import com.example.financeapp.ui.screens.upcoming.UpcomingScreen

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.ui.unit.dp
import com.example.financeapp.ui.components.CenteredContent
import com.example.financeapp.ui.components.isWideScreen
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.example.financeapp.ui.components.LocalHazeState
import com.example.financeapp.ui.components.LocalNavBarInset
import com.example.financeapp.ui.components.frostedGlass
import com.example.financeapp.ui.components.pressable
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.financeapp.ui.navigation.NavRoute
import com.example.financeapp.ui.screens.budgets.BudgetsScreen
import com.example.financeapp.ui.screens.dashboard.DashboardScreen
import com.example.financeapp.ui.screens.profile.ProfileScreen
import com.example.financeapp.ui.screens.summary.AnnualSummaryScreen
import com.example.financeapp.ui.screens.transactions.TransactionsScreen
import com.example.financeapp.util.LocalAppHaptics

private data class BottomNavItem(val label: String, val icon: ImageVector, val route: NavRoute)

@Composable
fun MainScaffold(
    onNavigateToNewTransaction: (String) -> Unit,
    onNavigateToEditTransaction: (String) -> Unit,
    onNavigateToAnalytics: () -> Unit,
    onNavigateToUpcoming: () -> Unit,
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val haptics = LocalAppHaptics.current

    val items = listOf(
        BottomNavItem("Inicio", Icons.Filled.Dashboard, NavRoute.Dashboard),
        BottomNavItem("Movimientos", Icons.AutoMirrored.Filled.ListAlt, NavRoute.Transactions),
        BottomNavItem("Pagos", Icons.Filled.CalendarMonth, NavRoute.Payments),
        BottomNavItem("Análisis", Icons.Filled.PieChart, NavRoute.AnalysisHub),
        BottomNavItem("Perfil", Icons.Filled.AccountCircle, NavRoute.Profile),
    )

    val isSelected = { item: BottomNavItem -> currentDestination?.hierarchy?.any { it.hasRoute(item.route::class) } == true }
    val onSelect = { item: BottomNavItem -> haptics?.selection(); navController.navigateToTab(item.route) }

    // Tablet: barra lateral a la izquierda y contenido en columna centrada.
    if (isWideScreen()) {
        Row(Modifier.fillMaxSize()) {
            NavigationRail(
                containerColor = MaterialTheme.colorScheme.background,
                modifier = Modifier.fillMaxHeight(),
            ) {
                Spacer(Modifier.weight(1f))
                items.forEach { item ->
                    NavigationRailItem(
                        icon = { Icon(item.icon, contentDescription = item.label) },
                        label = { Text(item.label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                        selected = isSelected(item),
                        onClick = { onSelect(item) },
                        colors = NavigationRailItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                        ),
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
            }
            CenteredContent(Modifier.weight(1f)) {
                MainTabsHost(navController, Modifier.fillMaxSize(), onNavigateToNewTransaction, onNavigateToEditTransaction)
            }
        }
        return
    }

    // Teléfono: el contenido corre por debajo de una barra flotante de vidrio esmerilado.
    val haze = rememberHazeState()
    val systemBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    CompositionLocalProvider(
        LocalHazeState provides haze,
        LocalNavBarInset provides NAV_PILL_HEIGHT + NAV_PILL_MARGIN * 2 + systemBottom,
    ) {
        Box(Modifier.fillMaxSize()) {
            MainTabsHost(navController, Modifier.fillMaxSize().hazeSource(haze), onNavigateToNewTransaction, onNavigateToEditTransaction)
            GlassNavBar(
                items, isSelected, onSelect,
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = NAV_PILL_MARGIN),
            )
        }
    }
}

private val NAV_PILL_HEIGHT = 68.dp
private val NAV_PILL_MARGIN = 12.dp

/**
 * Barra "píldora" flotante (Material 3 Expressive): la pestaña activa se ensancha con un resorte
 * y muestra su nombre; las demás quedan como icono. Al presionar, cada una se hunde (pressable).
 */
@Composable
private fun GlassNavBar(
    items: List<BottomNavItem>,
    isSelected: (BottomNavItem) -> Boolean,
    onSelect: (BottomNavItem) -> Unit,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Color>()
    Row(
        modifier.fillMaxWidth().height(NAV_PILL_HEIGHT).frostedGlass(CircleShape).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEach { item ->
            val selected = isSelected(item)
            val weight by animateFloatAsState(if (selected) 2.8f else 1f, spatial, label = "navWeight")
            val bg by animateColorAsState(if (selected) colors.secondaryContainer else Color.Transparent, effects, label = "navBg")
            val fg by animateColorAsState(if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant, effects, label = "navFg")
            Box(
                Modifier.weight(weight).fillMaxHeight().padding(vertical = 10.dp, horizontal = 2.dp)
                    .pressable(onClick = { onSelect(item) }, pressedScale = 0.9f, onClickLabel = item.label)
                    .clip(CircleShape).background(bg),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(item.icon, contentDescription = if (selected) null else item.label, tint = fg)
                    AnimatedVisibility(
                        selected,
                        enter = fadeIn() + expandHorizontally(MaterialTheme.motionScheme.fastSpatialSpec(), expandFrom = Alignment.Start),
                        exit = fadeOut() + shrinkHorizontally(MaterialTheme.motionScheme.fastSpatialSpec(), shrinkTowards = Alignment.Start),
                    ) {
                        Text(
                            item.label, color = fg, style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MainTabsHost(
    navController: androidx.navigation.NavHostController,
    modifier: Modifier,
    onNavigateToNewTransaction: (String) -> Unit,
    onNavigateToEditTransaction: (String) -> Unit,
) {
        NavHost(
            navController = navController,
            startDestination = NavRoute.Dashboard,
            modifier = modifier,
            // Material "fade through" para pestañas: sale rápido, entra con fundido y leve escala.
            enterTransition = { fadeIn(tween(220, delayMillis = 90)) + scaleIn(tween(220, delayMillis = 90), initialScale = 0.96f) },
            exitTransition = { fadeOut(tween(90)) },
            popEnterTransition = { fadeIn(tween(220, delayMillis = 90)) + scaleIn(tween(220, delayMillis = 90), initialScale = 0.96f) },
            popExitTransition = { fadeOut(tween(90)) },
        ) {
            composable<NavRoute.Dashboard> {
                DashboardScreen(
                    onNavigateToNewTransaction = onNavigateToNewTransaction,
                    // Ahora son pestañas: se cambia de pestaña en vez de abrir una pantalla encima.
                    onNavigateToAnalytics = { navController.navigateToTab(NavRoute.AnalysisHub) },
                    onNavigateToUpcoming = { navController.navigateToTab(NavRoute.Payments) },
                    onNavigateToProfile = { navController.navigateToTab(NavRoute.Profile) },
                )
            }
            composable<NavRoute.Transactions> {
                TransactionsScreen(
                    onNavigateToNewTransaction = { onNavigateToNewTransaction("gasto") },
                    onNavigateToEditTransaction = onNavigateToEditTransaction,
                )
            }
            composable<NavRoute.Payments> { UpcomingScreen(onBack = {}, showBack = false) }
            composable<NavRoute.AnalysisHub> { AnalysisHub() }
            composable<NavRoute.Profile> { ProfileScreen() }
        }
}

/** Cambiar de pestaña conservando el estado de cada una (scroll, mes elegido…). */
private fun androidx.navigation.NavController.navigateToTab(route: NavRoute) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}
