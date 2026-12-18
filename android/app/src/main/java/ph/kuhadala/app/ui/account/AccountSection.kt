package ph.kuhadala.app.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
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
    var confirmLogout by remember { mutableStateOf(false) }
    var changePassword by remember { mutableStateOf(false) }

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
private fun ChangePasswordDialog(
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
