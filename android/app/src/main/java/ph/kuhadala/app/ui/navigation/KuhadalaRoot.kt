package ph.kuhadala.app.ui.navigation

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.launch
import ph.kuhadala.app.data.repository.Role
import ph.kuhadala.app.data.repository.SessionState
import ph.kuhadala.app.ui.auth.LoginScreen
import ph.kuhadala.app.ui.auth.RegisterScreen
import ph.kuhadala.app.ui.common.LocalAppContainer
import ph.kuhadala.app.ui.components.EmptyState
import ph.kuhadala.app.ui.components.LoadingState
import ph.kuhadala.app.ui.customer.CustomerApp
import ph.kuhadala.app.ui.dispatcher.DispatcherApp
import ph.kuhadala.app.ui.rider.RiderApp
import ph.kuhadala.app.ui.store.StoreApp

/** Chooses what to show from the session: sign-in, or the signed-in role's own app. */
@Composable
fun KuhadalaRoot(openNotifications: Boolean, onNotificationsOpened: () -> Unit) {
    val auth = LocalAppContainer.current.authRepository
    val state by auth.state.collectAsStateWithLifecycle()

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        when (val s = state) {
            SessionState.Loading -> LoadingState()
            SessionState.LoggedOut -> AuthFlow()
            is SessionState.LoggedIn -> key(s.session.user.id) {
                NotificationPermissionRequest()
                when (s.role) {
                    Role.CUSTOMER -> CustomerApp(openNotifications, onNotificationsOpened)
                    Role.STORE -> StoreApp(openNotifications, onNotificationsOpened)
                    Role.RIDER -> RiderApp(openNotifications, onNotificationsOpened)
                    Role.DISPATCHER -> DispatcherApp(openNotifications, onNotificationsOpened)
                    null -> UnsupportedRole()
                }
            }
        }
    }
}

@Composable
private fun AuthFlow() {
    val nav = rememberNavController()
    NavHost(nav, startDestination = LoginRoute) {
        composable<LoginRoute> { LoginScreen(onCreateAccount = { nav.navigate(RegisterRoute) }) }
        composable<RegisterRoute> { RegisterScreen(onBackToLogin = { nav.popBackStack() }) }
    }
}

@Composable
private fun UnsupportedRole() {
    val auth = LocalAppContainer.current.authRepository
    val scope = rememberCoroutineScope()
    EmptyState(
        icon = Icons.Filled.ErrorOutline,
        title = "This account type isn't supported",
        message = "Please update the app or contact the Kuhadala team.",
        actionLabel = "Log out",
        onAction = { scope.launch { auth.logout() } },
    )
}

/** Android 13+ needs runtime permission to show order notifications. Asked once after sign-in. */
@Composable
private fun NotificationPermissionRequest() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val notifier = LocalAppContainer.current.systemNotifier
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (!notifier.canPost()) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
