package ph.kuhadala.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import ph.kuhadala.app.data.repository.SessionState
import ph.kuhadala.app.ui.common.LocalAppContainer
import ph.kuhadala.app.ui.navigation.KuhadalaRoot
import ph.kuhadala.app.ui.theme.KuhadalaTheme

class MainActivity : ComponentActivity() {

    private val openNotifications = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as KuhadalaApp).container
        val auth = container.authRepository
        splash.setKeepOnScreenCondition { auth.state.value is SessionState.Loading }
        if (auth.state.value is SessionState.Loading) {
            lifecycleScope.launch { auth.restore() }
        }
        handleIntent(intent)

        setContent {
            CompositionLocalProvider(LocalAppContainer provides container) {
                KuhadalaTheme {
                    KuhadalaRoot(
                        openNotifications = openNotifications.value,
                        onNotificationsOpened = { openNotifications.value = false },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_NOTIFICATIONS, false) == true) {
            openNotifications.value = true
            intent.removeExtra(EXTRA_OPEN_NOTIFICATIONS)
        }
    }

    companion object {
        const val EXTRA_OPEN_NOTIFICATIONS = "open_notifications"
    }
}
