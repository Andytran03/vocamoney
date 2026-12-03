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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.vocamoney.R
import com.vocamoney.core.designsystem.GlowBackground
import com.vocamoney.core.designsystem.VocaColors
import com.vocamoney.feature.dashboard.DashboardScreen
import com.vocamoney.feature.history.HistoryScreen
import com.vocamoney.feature.settings.SettingsScreen
import com.vocamoney.feature.voice.VoiceScreen

/** Bottom navigation tabs, in the order given by PRD §5 and the Figma BottomNav. */
enum class TopLevelDestination(
    val route: String,
    @StringRes val labelRes: Int,
    val icon: ImageVector,
) {
    DASHBOARD("dashboard", R.string.tab_dashboard, Icons.Rounded.Home),
    HISTORY("history", R.string.tab_history, Icons.Rounded.History),
    VOICE("voice", R.string.tab_voice, Icons.Rounded.Mic),
    SETTINGS("settings", R.string.tab_settings, Icons.Rounded.Tune),
}

private fun NavHostController.navigateToTab(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
fun VocaMoneyNavHost(categoryCount: Int) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val openVoice = { navController.navigateToTab(TopLevelDestination.VOICE) }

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
                composable(TopLevelDestination.DASHBOARD.route) { DashboardScreen(onStartVoice = openVoice) }
                composable(TopLevelDestination.HISTORY.route) { HistoryScreen(onStartVoice = openVoice) }
                composable(TopLevelDestination.VOICE.route) { VoiceScreen() }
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
                Icon(
                    imageVector = destination.icon,
                    contentDescription = null,
                    tint = if (selected) VocaColors.OnGreen else VocaColors.TextSecondary,
                    modifier = Modifier.size(22.dp),
                )
                if (selected) {
                    Text(label, style = MaterialTheme.typography.labelLarge, color = VocaColors.OnGreen)
                }
            }
        }
    }
}
