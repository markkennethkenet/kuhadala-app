package ph.kuhadala.app.ui.store

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.RestaurantMenu
import androidx.compose.material.icons.filled.SpaceDashboard
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.runtime.Composable
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import ph.kuhadala.app.ui.navigation.NotificationsRoute
import ph.kuhadala.app.ui.navigation.ProductEditorRoute
import ph.kuhadala.app.ui.navigation.RoleShell
import ph.kuhadala.app.ui.navigation.ShellTab
import ph.kuhadala.app.ui.navigation.StoreCategoriesRoute
import ph.kuhadala.app.ui.navigation.StoreDashboardRoute
import ph.kuhadala.app.ui.navigation.StoreOrderRoute
import ph.kuhadala.app.ui.navigation.StoreOrdersRoute
import ph.kuhadala.app.ui.navigation.StoreProductsRoute
import ph.kuhadala.app.ui.navigation.StoreProfileRoute
import ph.kuhadala.app.ui.notifications.NotificationsScreen

@Composable
fun StoreApp(openNotifications: Boolean, onNotificationsOpened: () -> Unit) {
    val nav = rememberNavController()
    val toNotifications = { nav.navigate(NotificationsRoute) }
    val openOrder = { id: String -> nav.navigate(StoreOrderRoute(id)) }

    RoleShell(
        navController = nav,
        tabs = listOf(
            ShellTab(StoreDashboardRoute, "Dashboard", Icons.Filled.SpaceDashboard),
            ShellTab(StoreOrdersRoute, "Orders", Icons.AutoMirrored.Filled.ReceiptLong),
            ShellTab(StoreProductsRoute, "Menu", Icons.Filled.RestaurantMenu),
            ShellTab(StoreProfileRoute, "Store", Icons.Filled.Storefront),
        ),
        startDestination = StoreDashboardRoute,
        openNotifications = openNotifications,
        onNotificationsOpened = onNotificationsOpened,
    ) {
        composable<StoreDashboardRoute> {
            StoreDashboardScreen(
                onOpenOrders = {
                    nav.navigate(StoreOrdersRoute) {
                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onOpenOrder = openOrder,
                onNotifications = toNotifications,
            )
        }
        composable<StoreOrdersRoute> { StoreOrdersScreen(onOpenOrder = openOrder, onNotifications = toNotifications) }
        composable<StoreOrderRoute> { entry ->
            StoreOrderDetailScreen(entry.toRoute<StoreOrderRoute>().orderId, onBack = { nav.popBackStack() })
        }
        composable<StoreProductsRoute> {
            StoreProductsScreen(
                onAdd = { nav.navigate(ProductEditorRoute(null)) },
                onEdit = { nav.navigate(ProductEditorRoute(it)) },
                onCategories = { nav.navigate(StoreCategoriesRoute) },
                onNotifications = toNotifications,
            )
        }
        composable<ProductEditorRoute> { entry ->
            ProductEditorScreen(entry.toRoute<ProductEditorRoute>().productId, onDone = { nav.popBackStack() })
        }
        composable<StoreCategoriesRoute> { StoreCategoriesScreen(onBack = { nav.popBackStack() }) }
        composable<StoreProfileRoute> { StoreProfileScreen(onNotifications = toNotifications) }
        composable<NotificationsRoute> { NotificationsScreen(onBack = { nav.popBackStack() }, onOpenOrder = openOrder) }
    }
}
