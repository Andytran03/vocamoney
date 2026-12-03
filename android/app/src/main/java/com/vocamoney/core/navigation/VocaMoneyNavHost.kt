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
import androidx.navigation.compose.navigation
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.vocamoney.R
import com.vocamoney.VocaMoneyApp
import com.vocamoney.core.designsystem.DuoGlyph
import com.vocamoney.core.designsystem.DuoIcon
import com.vocamoney.core.designsystem.GlowBackground
import com.vocamoney.core.designsystem.VocaColors
import com.vocamoney.feature.dashboard.DashboardScreen
import com.vocamoney.feature.grow.GoalDetailRoute
import com.vocamoney.feature.grow.GoalDetailViewModel
import com.vocamoney.feature.grow.GoalEditRoute
import com.vocamoney.feature.grow.GoalEditViewModel
import com.vocamoney.feature.grow.ChallengeActionsViewModel
import com.vocamoney.feature.grow.ChallengeDetailRoute
import com.vocamoney.feature.grow.GrowScreen
import com.vocamoney.feature.grow.JoinChallengeRoute
import com.vocamoney.feature.grow.JoinChallengeViewModel
import com.vocamoney.domain.challenge.ChallengeTemplate
import com.vocamoney.feature.history.EntryDetailRoute
import com.vocamoney.feature.history.EntryDetailViewModel
import com.vocamoney.feature.history.HistoryScreen
import kotlinx.coroutines.launch
import com.vocamoney.feature.settings.SettingsRoute
import com.vocamoney.domain.ledger.DashboardStats
import com.vocamoney.domain.parser.ParseContext
import com.vocamoney.feature.voice.VoiceRoute
import com.vocamoney.feature.voice.VoiceViewModel
import com.vocamoney.feature.bank.BankInboxRoute
import com.vocamoney.feature.bank.BankInboxViewModel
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

// Tích lũy is nested under the Tổng quan tab, so its pill stays selected there (spec v2.1 §2, AND-03).
private const val DASHBOARD_HOME = "dashboard/home"
private const val GROW = "grow"
private const val GROW_NEW = "grow/new"
private const val GROW_GOAL = "grow/goal"
private const val GOAL_ARG = "goalId"
private const val GROW_JOIN = "grow/join"
private const val GROW_CHALLENGE = "grow/challenge"
private const val CODE_ARG = "code"
private const val ENROLL_ARG = "enrollmentId"
private const val ENTRY_ARG = "entryId"
private const val BANK_INBOX = "bank/inbox"
private const val BANK_VOICE = "bank/voice"
private const val TX_ARG = "txId"

@Composable
fun VocaMoneyNavHost(app: VocaMoneyApp, categoryCount: Int, onReplayIntro: () -> Unit = {}) {
    val navController = rememberNavController()
    // Confirmed entries feed both the history list and the month total. Null until the first read.
    val historyFlow = remember { app.ledgerRepository.observeHistory() }
    val history by historyFlow.collectAsStateWithLifecycle(initialValue = null)
    val lastDeletion by app.ledgerRepository.lastDeletion.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val stats = remember(history) {
        DashboardStats.compute(history.orEmpty(), System.currentTimeMillis(), ZoneId.of(ParseContext.DEFAULT_ZONE))
    }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val openVoice = { navController.navigateToTab(TopLevelDestination.VOICE) }
    val openHistory = { navController.navigateToTab(TopLevelDestination.HISTORY) }
    val goalsFlow = remember { app.savingRepository.observeGoals() }
    val goals by goalsFlow.collectAsStateWithLifecycle(initialValue = null)
    val enrollmentsFlow = remember { app.challengeRepository.observeEnrollments() }
    val enrollments by enrollmentsFlow.collectAsStateWithLifecycle(initialValue = null)
    val bankPendingFlow = remember { app.bankRepository.observePending() }
    val bankPending by bankPendingFlow.collectAsStateWithLifecycle(initialValue = emptyList())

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
                navigation(route = TopLevelDestination.DASHBOARD.route, startDestination = DASHBOARD_HOME) {
                    composable(DASHBOARD_HOME) {
                        DashboardScreen(
                            stats = stats,
                            onStartVoice = openVoice,
                            goals = goals,
                            today = app.savingRepository.today(),
                            onOpenGrow = { navController.navigate(GROW) },
                            challenge = enrollments?.firstOrNull { it.isOpen },
                            bankPendingCount = bankPending.size,
                            onOpenBankInbox = { navController.navigate(BANK_INBOX) },
                        )
                    }
                    composable(GROW) {
                        GrowScreen(
                            goals = goals,
                            today = app.savingRepository.today(),
                            onBack = { navController.popBackStack() },
                            onCreate = { navController.navigate(GROW_NEW) },
                            onOpenGoal = { id -> navController.navigate("$GROW_GOAL/$id") },
                            enrollments = enrollments,
                            onJoinChallenge = { t -> navController.navigate("$GROW_JOIN/${t.code}") },
                            onOpenChallenge = { id -> navController.navigate("$GROW_CHALLENGE/$id") },
                        )
                    }
                    composable(
                        route = "$GROW_JOIN/{$CODE_ARG}",
                        arguments = listOf(navArgument(CODE_ARG) { type = NavType.StringType }),
                    ) { entry ->
                        val template = ChallengeTemplate.byCode(entry.arguments?.getString(CODE_ARG).orEmpty()) ?: ChallengeTemplate.SAVE_DAILY
                        val joinViewModel: JoinChallengeViewModel = viewModel(key = "join-${template.code}", factory = JoinChallengeViewModel.factory(app, template))
                        JoinChallengeRoute(
                            viewModel = joinViewModel,
                            onJoined = { id -> navController.navigate("$GROW_CHALLENGE/$id") { popUpTo("$GROW_JOIN/{$CODE_ARG}") { inclusive = true } } },
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(
                        route = "$GROW_CHALLENGE/{$ENROLL_ARG}",
                        arguments = listOf(navArgument(ENROLL_ARG) { type = NavType.StringType }),
                    ) { entry ->
                        val id = entry.arguments?.getString(ENROLL_ARG).orEmpty()
                        val actions: ChallengeActionsViewModel = viewModel(key = "challenge-$id", factory = ChallengeActionsViewModel.factory(app, id))
                        ChallengeDetailRoute(
                            view = enrollments?.firstOrNull { it.id == id },
                            loading = enrollments == null,
                            actions = actions,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(GROW_NEW) {
                        val editViewModel: GoalEditViewModel = viewModel(factory = GoalEditViewModel.factory(app, null))
                        GoalEditRoute(
                            viewModel = editViewModel,
                            // Replace the form with the new goal, so Back returns to the list.
                            onDone = { id -> navController.navigate("$GROW_GOAL/$id") { popUpTo(GROW_NEW) { inclusive = true } } },
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(
                        route = "$GROW_GOAL/{$GOAL_ARG}",
                        arguments = listOf(navArgument(GOAL_ARG) { type = NavType.StringType }),
                    ) { entry ->
                        val goalId = entry.arguments?.getString(GOAL_ARG).orEmpty()
                        val detailViewModel: GoalDetailViewModel = viewModel(key = "goal-$goalId", factory = GoalDetailViewModel.factory(app, goalId))
                        GoalDetailRoute(
                            viewModel = detailViewModel,
                            onEdit = { navController.navigate("$GROW_GOAL/$goalId/edit") },
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(
                        route = "$GROW_GOAL/{$GOAL_ARG}/edit",
                        arguments = listOf(navArgument(GOAL_ARG) { type = NavType.StringType }),
                    ) { entry ->
                        val goalId = entry.arguments?.getString(GOAL_ARG).orEmpty()
                        val editViewModel: GoalEditViewModel = viewModel(key = "edit-$goalId", factory = GoalEditViewModel.factory(app, goalId))
                        GoalEditRoute(viewModel = editViewModel, onDone = { navController.popBackStack() }, onBack = { navController.popBackStack() })
                    }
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
                    VoiceRoute(
                        viewModel = voiceViewModel,
                        onOpenHistory = openHistory,
                        onOpenGrow = {
                            navController.navigateToTab(TopLevelDestination.DASHBOARD)
                            navController.navigate(GROW) { launchSingleTop = true }
                        },
                        onOpenGoal = { id ->
                            navController.navigateToTab(TopLevelDestination.DASHBOARD)
                            navController.navigate("$GROW_GOAL/$id")
                        },
                    )
                }
                composable(TopLevelDestination.SETTINGS.route) {
                    SettingsRoute(
                        app = app,
                        categoryCount = categoryCount,
                        onReplayIntro = onReplayIntro,
                        onOpenBankInbox = { navController.navigate(BANK_INBOX) },
                    )
                }
                composable(BANK_INBOX) {
                    val inboxViewModel: BankInboxViewModel = viewModel(factory = BankInboxViewModel.factory(app))
                    BankInboxRoute(
                        viewModel = inboxViewModel,
                        onSpeak = { id -> navController.navigate("$BANK_VOICE/$id") },
                        onBack = { navController.popBackStack() },
                    )
                }
                // UF-03: the voice screen tied to one bank transaction; the user opened it with a tap.
                composable(
                    route = "$BANK_VOICE/{$TX_ARG}",
                    arguments = listOf(navArgument(TX_ARG) { type = NavType.StringType }),
                ) { entry ->
                    val txId = entry.arguments?.getString(TX_ARG).orEmpty()
                    val voiceViewModel: VoiceViewModel = viewModel(key = "bank-$txId", factory = VoiceViewModel.bankFactory(app, txId))
                    VoiceRoute(
                        viewModel = voiceViewModel,
                        onOpenHistory = openHistory,
                        onBack = { navController.popBackStack() },
                    )
                }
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
