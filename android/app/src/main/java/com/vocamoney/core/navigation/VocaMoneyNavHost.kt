package com.vocamoney.core.navigation

import androidx.annotation.StringRes
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.vocamoney.R
import com.vocamoney.VocaMoneyApp
import com.vocamoney.core.designsystem.DuoGlyph
import com.vocamoney.core.designsystem.DuoIcon
import com.vocamoney.core.designsystem.GlowBackground
import com.vocamoney.core.designsystem.VocaColors
import com.vocamoney.feature.dashboard.DashboardScreen
import com.vocamoney.feature.history.EntryDetailRoute
import com.vocamoney.feature.history.EntryDetailViewModel
import com.vocamoney.feature.history.HistoryScreen
import kotlinx.coroutines.launch
import com.vocamoney.feature.settings.SettingsScreen
import com.vocamoney.domain.ledger.HistoryGrouping
import com.vocamoney.domain.parser.ParseContext
import com.vocamoney.feature.voice.VoiceRoute
import com.vocamoney.feature.voice.VoiceViewModel
import java.time.ZoneId

/** Bottom navigation tabs, in the order given by PRD §5 and the Figma BottomNav. */
enum class TopLevelDestination(
    val route: String,
    @StringRes val labelRes: Int,
    val glyph: DuoGlyph,
) {
    DASHBOARD("dashboard", R.string.tab_dashboard, DuoGlyph.HOME),
    HISTORY("history", R.string.tab_history, DuoGlyph.HISTORY),
    VOICE("voice", R.string.tab_voice, DuoGlyph.MIC),
    SETTINGS("settings", R.string.tab_settings, DuoGlyph.SETTINGS),
}

private fun NavHostController.navigateToTab(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private const val ENTRY_ROUTE = "entry"
private const val ENTRY_ARG = "entryId"

@Composable
fun VocaMoneyNavHost(app: VocaMoneyApp, categoryCount: Int) {
    val navController = rememberNavController()
    // Confirmed entries feed both the history list and the month total. Null until the first read.
    val historyFlow = remember { app.ledgerRepository.observeHistory() }
    val history by historyFlow.collectAsStateWithLifecycle(initialValue = null)
    val lastDeletion by app.ledgerRepository.lastDeletion.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val monthExpenses = remember(history) {
        HistoryGrouping.expensesInMonth(history.orEmpty(), System.currentTimeMillis(), ZoneId.of(ParseContext.DEFAULT_ZONE))
    }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val openVoice = { navController.navigateToTab(TopLevelDestination.VOICE) }
    val openHistory = { navController.navigateToTab(TopLevelDestination.HISTORY) }

    GlowBackground {
        Scaffold(
            containerColor = Color.Transparent,
            // Screens handle the status bar themselves so the green hero can run up under it.
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                PillBottomBar(
                    isSelected = { d -> currentDestination?.hierarchy?.any { it.route == d.route } == true },
                    onSelect = { navController.navigateToTab(it) },
                )
            },
        ) { innerPadding ->
            // Voice-first: the app opens on the voice tab.
            NavHost(
                navController = navController,
                startDestination = TopLevelDestination.VOICE.route,
                modifier = Modifier.padding(innerPadding),
            ) {
                composable(TopLevelDestination.DASHBOARD.route) {
                    DashboardScreen(
                        spentThisMonthDong = monthExpenses.sumOf { it.amountDong },
                        expenseCountThisMonth = monthExpenses.size,
                        onStartVoice = openVoice,
                    )
                }
                composable(TopLevelDestination.HISTORY.route) {
                    HistoryScreen(
                        lines = history,
                        onStartVoice = openVoice,
                        onOpenEntry = { id -> navController.navigate("$ENTRY_ROUTE/$id") },
                        deletedCount = lastDeletion?.size,
                        onUndoDelete = { lastDeletion?.let { ids -> scope.launch { app.ledgerRepository.restore(ids) } } },
                        onDismissDelete = app.ledgerRepository::dismissLastDeletion,
                    )
                }
                composable(
                    route = "$ENTRY_ROUTE/{$ENTRY_ARG}",
                    arguments = listOf(navArgument(ENTRY_ARG) { type = NavType.StringType }),
                ) { entry ->
                    val entryId = entry.arguments?.getString(ENTRY_ARG).orEmpty()
                    val detailViewModel: EntryDetailViewModel = viewModel(key = entryId, factory = EntryDetailViewModel.factory(app, entryId))
                    EntryDetailRoute(viewModel = detailViewModel, onBack = { navController.popBackStack() })
                }
                composable(TopLevelDestination.VOICE.route) {
                    val voiceViewModel: VoiceViewModel = viewModel(factory = VoiceViewModel.factory(app))
                    VoiceRoute(viewModel = voiceViewModel, onOpenHistory = openHistory)
                }
                composable(TopLevelDestination.SETTINGS.route) { SettingsScreen(categoryCount = categoryCount) }
            }
        }
    }
}

/**
 * Floating pill bar from the Figma BottomNav: the selected tab is a green pill with its label,
 * the others show only their icon (their label stays as the accessible name).
 */
@Composable
private fun PillBottomBar(
    isSelected: (TopLevelDestination) -> Boolean,
    onSelect: (TopLevelDestination) -> Unit,
) {
    Row(
        modifier = Modifier
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .fillMaxWidth()
            .clip(CircleShape)
            .background(VocaColors.BarFill)
            .border(1.dp, VocaColors.BorderSubtle, CircleShape)
            .padding(7.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TopLevelDestination.entries.forEach { destination ->
            val selected = isSelected(destination)
            val label = stringResource(destination.labelRes)
            Row(
                modifier = Modifier
                    .height(52.dp)
                    .widthIn(min = 52.dp)
                    .clip(CircleShape)
                    .background(if (selected) VocaColors.BrandGreen else Color.Transparent)
                    .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(destination) })
                    // Unselected tabs show no text, so the label becomes their accessible name.
                    .then(if (selected) Modifier else Modifier.semantics { contentDescription = label })
                    .animateContentSize()
                    .padding(horizontal = if (selected) 20.dp else 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val tone = if (selected) VocaColors.OnGreen else VocaColors.TextSecondary
                DuoIcon(
                    glyph = destination.glyph,
                    contentDescription = null,
                    color = tone,
                    // The selected tab sits on neon green, so its soft fill turns dark too.
                    accent = if (selected) VocaColors.OnGreen else VocaColors.BrandGreen,
                    modifier = Modifier.size(22.dp),
                )
                if (selected) {
                    Text(label, style = MaterialTheme.typography.labelLarge, color = VocaColors.OnGreen)
                }
            }
        }
    }
}
