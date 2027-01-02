package ph.kuhadala.app.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import ph.kuhadala.app.ui.theme.Dahon
import ph.kuhadala.app.ui.theme.DahonTint
import ph.kuhadala.app.ui.theme.InkMuted
import ph.kuhadala.app.ui.theme.Line
import ph.kuhadala.app.ui.theme.Paper

data class ShellTab(val route: Any, val label: String, val icon: ImageVector, val badgeCount: Int = 0)

/**
 * Frame shared by the four role apps: a NavHost whose top-level tabs get a
 * clean docked white bottom navigation bar with an icon-only soft-orange active pill.
 * Detail screens are pushed over the tabs without it.
 */
@Composable
fun RoleShell(
    navController: NavHostController,
    tabs: List<ShellTab>,
    startDestination: Any,
    openNotifications: Boolean,
    onNotificationsOpened: () -> Unit,
    builder: NavGraphBuilder.() -> Unit,
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    val showBar = tabs.any { tab -> destination?.hasRoute(tab.route::class) == true }

    // Tapping an Android notification opens the in-app inbox.
    LaunchedEffect(openNotifications) {
        if (openNotifications) {
            navController.navigate(NotificationsRoute) { launchSingleTop = true }
            onNotificationsOpened()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBar) {
                DockedBottomNavBar(
                    tabs = tabs,
                    isSelected = { tab -> destination?.hierarchy?.any { it.hasRoute(tab.route::class) } == true },
                    onSelect = { tab ->
                        if (destination?.hasRoute(tab.route::class) != true) {
                            val isStart = tab.route == startDestination
                            navController.navigate(tab.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = !isStart
                                }
                                launchSingleTop = true
                                restoreState = !isStart
                            }
                        }
                    },
                )
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding()),
            builder = builder,
        )
    }
}

@Composable
private fun DockedBottomNavBar(
    tabs: List<ShellTab>,
    isSelected: (ShellTab) -> Boolean,
    onSelect: (ShellTab) -> Unit,
) {
    Surface(
        color = Paper,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            HorizontalDivider(color = Line, thickness = 1.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceAround,
            ) {
                tabs.forEach { tab ->
                    val selected = isSelected(tab)
                    val fg = if (selected) Dahon else InkMuted
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onSelect(tab) },
                            )
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(56.dp)
                                .height(34.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) DahonTint else Color.Transparent),
                            contentAlignment = Alignment.Center,
                        ) {
                            BadgedBox(
                                badge = {
                                    if (tab.badgeCount > 0) {
                                        Badge(
                                            containerColor = Dahon,
                                            contentColor = Color.White,
                                        ) {
                                            Text(tab.badgeCount.toString(), fontSize = 10.sp)
                                        }
                                    }
                                },
                            ) {
                                Icon(
                                    tab.icon,
                                    contentDescription = tab.label,
                                    tint = fg,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            tab.label,
                            fontSize = 11.5.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = fg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
