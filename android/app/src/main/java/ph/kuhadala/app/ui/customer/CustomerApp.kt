package ph.kuhadala.app.ui.customer

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import ph.kuhadala.app.ui.common.LocalAppContainer
import ph.kuhadala.app.ui.navigation.AccountRoute
import ph.kuhadala.app.ui.navigation.CartRoute
import ph.kuhadala.app.ui.navigation.CheckoutRoute
import ph.kuhadala.app.ui.navigation.CustomerOrderRoute
import ph.kuhadala.app.ui.navigation.CustomerOrdersRoute
import ph.kuhadala.app.ui.navigation.NotificationsRoute
import ph.kuhadala.app.ui.navigation.PabiliRoute
import ph.kuhadala.app.ui.navigation.RoleShell
import ph.kuhadala.app.ui.navigation.ShellTab
import ph.kuhadala.app.ui.navigation.StoreDetailRoute
import ph.kuhadala.app.ui.navigation.StoresRoute
import ph.kuhadala.app.ui.notifications.NotificationsScreen

@Composable
fun CustomerApp(openNotifications: Boolean, onNotificationsOpened: () -> Unit) {
    val nav = rememberNavController()
    val cart by LocalAppContainer.current.cartStore.cart.collectAsStateWithLifecycle()
    val toNotifications = { nav.navigate(NotificationsRoute) }

    RoleShell(
        navController = nav,
        tabs = listOf(
            ShellTab(StoresRoute, "Stores", Icons.Filled.Storefront),
            ShellTab(CartRoute, "Cart", Icons.Filled.ShoppingCart, badgeCount = cart.itemCount),
            ShellTab(CustomerOrdersRoute, "Orders", Icons.AutoMirrored.Filled.ReceiptLong),
            ShellTab(AccountRoute, "Profile", Icons.Filled.Person),
        ),
        startDestination = StoresRoute,
        openNotifications = openNotifications,
        onNotificationsOpened = onNotificationsOpened,
    ) {
        composable<StoresRoute> {
            StoresScreen(
                onOpenStore = { nav.navigate(StoreDetailRoute(it)) },
                onOpenOrder = { nav.navigate(CustomerOrderRoute(it)) },
                onOpenPabili = { nav.navigate(PabiliRoute) },
                onNotifications = toNotifications,
            )
        }
        composable<PabiliRoute> { PabiliScreen(onBack = { nav.popBackStack() }) }
        composable<StoreDetailRoute> { entry ->
            StoreDetailScreen(
                storeId = entry.toRoute<StoreDetailRoute>().storeId,
                onBack = { nav.popBackStack() },
                onViewCart = {
                    nav.navigate(CartRoute) {
                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
            )
        }
        composable<CartRoute> {
            CartScreen(
                onCheckout = { nav.navigate(CheckoutRoute) },
                onBrowse = { nav.navigate(StoresRoute) { popUpTo(StoresRoute) { inclusive = false } } },
                onOpenStore = { nav.navigate(StoreDetailRoute(it)) },
                onNotifications = toNotifications,
            )
        }
        composable<CheckoutRoute> {
            CheckoutScreen(
                onBack = { nav.popBackStack() },
                onOrderPlaced = { orderId ->
                    nav.navigate(CustomerOrderRoute(orderId)) { popUpTo(CartRoute) { inclusive = true } }
                },
            )
        }
        composable<CustomerOrdersRoute> {
            CustomerOrdersScreen(onOpenOrder = { nav.navigate(CustomerOrderRoute(it)) }, onNotifications = toNotifications)
        }
        composable<CustomerOrderRoute> { entry ->
            CustomerOrderDetailScreen(
                orderId = entry.toRoute<CustomerOrderRoute>().orderId,
                onBack = { nav.popBackStack() },
                onOpenCart = {
                    nav.navigate(CartRoute) {
                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
            )
        }
        composable<AccountRoute> {
            CustomerProfileScreen(
                onOpenOrders = {
                    nav.navigate(CustomerOrdersRoute) {
                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onOpenPabili = { nav.navigate(PabiliRoute) },
                onNotifications = toNotifications,
            )
        }
        composable<NotificationsRoute> {
            NotificationsScreen(onBack = { nav.popBackStack() }, onOpenOrder = { nav.navigate(CustomerOrderRoute(it)) })
        }
    }
}
