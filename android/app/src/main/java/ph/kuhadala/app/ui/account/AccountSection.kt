package ph.kuhadala.app.ui.account

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import ph.kuhadala.app.data.remote.AppConfigDto
import ph.kuhadala.app.data.remote.userMessage
import ph.kuhadala.app.ui.common.LocalAppContainer
import ph.kuhadala.app.ui.common.UserMessage
import ph.kuhadala.app.ui.components.ConfirmDialog
import ph.kuhadala.app.ui.components.InfoRow
import ph.kuhadala.app.ui.components.KTextField
import ph.kuhadala.app.ui.components.SecondaryButton
import ph.kuhadala.app.ui.components.SectionCard
import ph.kuhadala.app.ui.theme.Spacing

/** Account details, change password and log out; shown on every role's profile screen. */
@Composable
fun AccountSection(onMessage: (UserMessage) -> Unit) {
    val container = LocalAppContainer.current
    val auth = container.authRepository
    val state by auth.state.collectAsStateWithLifecycle()
    val session = (state as? ph.kuhadala.app.data.repository.SessionState.LoggedIn)?.session
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var confirmLogout by remember { mutableStateOf(false) }
    var changePassword by remember { mutableStateOf(false) }
    var config by remember { mutableStateOf<AppConfigDto?>(null) }

    LaunchedEffect(Unit) {
        auth.appConfig().onSuccess { config = it }
    }

    SectionCard(title = "Kuhadala support") {
        val phone = config?.supportPhone
        val fb = config?.supportFacebookUrl
        if (phone.isNullOrBlank() && fb.isNullOrBlank()) {
            Text(
                "Need help with an order, cancellation, or your account? Reach out to the Kuhadala team in Poblacion, Monkayo.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                if (!phone.isNullOrBlank()) {
                    SecondaryButton("Call support ($phone)", {
                        runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))) }
                    }, icon = Icons.Filled.Phone)
                }
                if (!fb.isNullOrBlank()) {
                    SecondaryButton("Message on Facebook", {
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(fb))) }
                    }, icon = Icons.Filled.Forum)
                }
            }
        }
    }

    SectionCard(title = "Account") {
        session?.user?.let { user ->
            InfoRow(Icons.Filled.Person, "Name", user.fullName)
            InfoRow(Icons.Filled.Email, "Email", user.email)
            user.phone?.let { InfoRow(Icons.Filled.Phone, "Mobile", it) }
        }
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            SecondaryButton("Change password", { changePassword = true }, icon = Icons.Filled.Lock)
            SecondaryButton(
                "Log out",
                { confirmLogout = true },
                icon = Icons.AutoMirrored.Filled.Logout,
                contentColor = MaterialTheme.colorScheme.error,
            )
        }
    }

    if (confirmLogout) {
        ConfirmDialog(
            title = "Log out?",
            message = "You will stop receiving order notifications on this phone until you log in again.",
            confirmLabel = "Log out",
            destructive = true,
            onConfirm = {
                confirmLogout = false
                scope.launch { auth.logout() }
            },
            onDismiss = { confirmLogout = false },
        )
    }
    if (changePassword) {
        ChangePasswordDialog(
            onDismiss = { changePassword = false },
            onSubmit = { current, new, setError, setBusy ->
                scope.launch {
                    setBusy(true)
                    auth.changePassword(current, new)
                        .onSuccess {
                            changePassword = false
                            onMessage(UserMessage("Password changed"))
                        }
                        .onFailure { setError(it.userMessage) }
                    setBusy(false)
                }
            },
        )
    }
}

@Composable
internal fun ChangePasswordDialog(
    onDismiss: () -> Unit,
    onSubmit: (current: String, new: String, setError: (String?) -> Unit, setBusy: (Boolean) -> Unit) -> Unit,
) {
    var current by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Change password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                KTextField(current, { current = it }, "Current password", isPassword = true)
                KTextField(new, { new = it }, "New password", isPassword = true, supportingText = "At least 8 characters, letters and numbers")
                KTextField(confirm, { confirm = it }, "Confirm new password", isPassword = true)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                error = when {
                    new.length < 8 || !new.any(Char::isLetter) || !new.any(Char::isDigit) -> "Use at least 8 characters with letters and numbers"
                    new != confirm -> "New passwords do not match"
                    else -> null
                }
                if (error == null) onSubmit(current, new, { error = it }, { busy = it })
            }) { Text(if (busy) "Saving…" else "Save") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } },
    )
}
