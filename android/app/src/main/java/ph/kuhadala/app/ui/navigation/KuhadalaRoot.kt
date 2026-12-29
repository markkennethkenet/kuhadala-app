package ph.kuhadala.app.ui.navigation

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.launch
import ph.kuhadala.app.BuildConfig
import ph.kuhadala.app.data.remote.AppConfigDto
import ph.kuhadala.app.data.repository.Role
import ph.kuhadala.app.data.repository.SessionState
import ph.kuhadala.app.ui.auth.AuthWelcomeScreen
import ph.kuhadala.app.ui.auth.ForgotPasswordScreen
import ph.kuhadala.app.ui.auth.LoginScreen
import ph.kuhadala.app.ui.auth.PhoneVerificationScreen
import ph.kuhadala.app.ui.auth.RegisterScreen
import ph.kuhadala.app.ui.common.LocalAppContainer
import ph.kuhadala.app.ui.components.EmptyState
import ph.kuhadala.app.ui.components.LoadingState
import ph.kuhadala.app.ui.components.PrimaryButton
import ph.kuhadala.app.ui.components.SecondaryButton
import ph.kuhadala.app.ui.customer.CustomerApp
import ph.kuhadala.app.ui.dispatcher.DispatcherApp
import ph.kuhadala.app.ui.rider.RiderApp
import ph.kuhadala.app.ui.store.StoreApp
import ph.kuhadala.app.ui.theme.Spacing

/** Chooses what to show from the session: sign-in, or the signed-in role's own app. */
@Composable
fun KuhadalaRoot(openNotifications: Boolean, onNotificationsOpened: () -> Unit) {
    val auth = LocalAppContainer.current.authRepository
    val state by auth.state.collectAsStateWithLifecycle()
    var updateConfig by remember { mutableStateOf<AppConfigDto?>(null) }
    var updateDismissed by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        auth.appConfig().onSuccess { cfg ->
            if (cfg.latestAndroidVersionCode > BuildConfig.VERSION_CODE && !cfg.androidDownloadUrl.isNullOrBlank()) {
                updateConfig = cfg
            }
        }
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        when (val s = state) {
            SessionState.Loading -> LoadingState()
            SessionState.LoggedOut -> AuthFlow()
            is SessionState.LoggedIn -> key(s.session.user.id) {
                if (s.role == Role.CUSTOMER && !s.session.user.phoneVerified) {
                    val scope = rememberCoroutineScope()
                    PhoneVerificationScreen(
                        fullName = s.session.user.fullName,
                        onSignOut = { scope.launch { auth.logout() } },
                    )
                } else {
                    NotificationPermissionRequest()
                    when (s.role) {
                        Role.CUSTOMER -> CustomerApp(openNotifications, onNotificationsOpened)
                        Role.STORE -> StoreApp(openNotifications, onNotificationsOpened)
                        Role.RIDER -> RiderApp(openNotifications, onNotificationsOpened)
                        Role.DISPATCHER -> DispatcherApp(openNotifications, onNotificationsOpened)
                        Role.ADMIN -> AdminWebRedirect()
                        null -> UnsupportedRole()
                    }
                }
            }
        }

        val cfg = updateConfig
        if (cfg != null && !updateDismissed) {
            val context = LocalContext.current
            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = Spacing.md, vertical = Spacing.sm)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.tertiary,
                contentColor = MaterialTheme.colorScheme.onTertiary,
                shadowElevation = 6.dp,
            ) {
                Row(
                    Modifier.padding(start = Spacing.md, end = Spacing.xs, top = Spacing.xs, bottom = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    Icon(Icons.Filled.SystemUpdate, contentDescription = null)
                    Text("New Kuhadala version available", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(cfg.androidDownloadUrl))) }
                    }) {
                        Text("Download", color = MaterialTheme.colorScheme.onTertiary)
                    }
                    IconButton(onClick = { updateDismissed = true }) {
                        Icon(Icons.Filled.Close, contentDescription = "Dismiss")
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthFlow() {
    val nav = rememberNavController()
    NavHost(nav, startDestination = AuthWelcomeRoute) {
        composable<AuthWelcomeRoute> {
            AuthWelcomeScreen(
                onContinueEmail = { nav.navigate(LoginRoute) },
            )
        }
        composable<LoginRoute> {
            LoginScreen(
                onCreateAccount = { nav.navigate(RegisterRoute) },
                onForgotPassword = { nav.navigate(ForgotPasswordRoute) },
            )
        }
        composable<RegisterRoute> { RegisterScreen(onBackToLogin = { nav.popBackStack() }) }
        composable<ForgotPasswordRoute> { ForgotPasswordScreen(onBackToLogin = { nav.popBackStack() }) }
    }
}

@Composable
private fun AdminWebRedirect() {
    val auth = LocalAppContainer.current.authRepository
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    Column(
        Modifier.fillMaxSize().padding(Spacing.xl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        EmptyState(
            icon = Icons.Filled.AdminPanelSettings,
            title = "Admin panel is on the web",
            message = "Manage stores, partner requests, riders, delivery fees, and cash remittances in the Kuhadala Admin Web Panel.",
        )
        Spacer(Modifier.height(Spacing.lg))
        PrimaryButton("Open Admin Web Panel", onClick = {
            val url = BuildConfig.API_BASE_URL.trimEnd('/') + "/admin"
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        })
        Spacer(Modifier.height(Spacing.sm))
        SecondaryButton("Log out", onClick = { scope.launch { auth.logout() } })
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
