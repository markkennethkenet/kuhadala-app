package ph.kuhadala.app.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import ph.kuhadala.app.core.isValidEmail
import ph.kuhadala.app.core.isValidPhMobile
import ph.kuhadala.app.data.remote.ApiException
import ph.kuhadala.app.data.remote.userMessage
import ph.kuhadala.app.data.repository.AuthRepository
import ph.kuhadala.app.ui.common.appViewModel
import ph.kuhadala.app.ui.components.InfoBanner
import ph.kuhadala.app.ui.components.KTextField
import ph.kuhadala.app.ui.components.LinkButton
import ph.kuhadala.app.ui.components.PrimaryButton
import ph.kuhadala.app.ui.theme.Spacing

class AuthViewModel(private val auth: AuthRepository) : ViewModel() {
    var fullName by mutableStateOf("")
    var email by mutableStateOf("")
    var phone by mutableStateOf("")
    var password by mutableStateOf("")
    var confirmPassword by mutableStateOf("")

    var submitting by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var fieldErrors by mutableStateOf<Map<String, String>>(emptyMap())
        private set

    fun login() {
        val errors = buildMap {
            if (!isValidEmail(email)) put("email", "Enter a valid email address")
            if (password.isEmpty()) put("password", "Enter your password")
        }
        submit(errors) { auth.login(email, password) }
    }

    fun register() {
        val errors = buildMap {
            if (fullName.isBlank()) put("fullName", "Enter your name")
            if (!isValidEmail(email)) put("email", "Enter a valid email address")
            if (!isValidPhMobile(phone)) put("phone", "Enter a mobile number like 09171234567")
            if (password.length < 8 || !password.any(Char::isLetter) || !password.any(Char::isDigit)) {
                put("password", "Use at least 8 characters with letters and numbers")
            }
            if (confirmPassword != password) put("confirmPassword", "Passwords do not match")
        }
        submit(errors) { auth.register(fullName, email, phone, password) }
    }

    private fun submit(localErrors: Map<String, String>, call: suspend () -> Result<Unit>) {
        fieldErrors = localErrors
        error = null
        if (localErrors.isNotEmpty() || submitting) return
        submitting = true
        viewModelScope.launch {
            call().onFailure { e ->
                error = e.userMessage
                fieldErrors = (e as? ApiException)?.fieldErrors.orEmpty()
            }
            // On success the session state changes and the app switches to the role's home.
            submitting = false
        }
    }

    fun clearMessages() {
        error = null
        fieldErrors = emptyMap()
    }
}

@Composable
private fun AuthFrame(title: String, subtitle: String, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .imePadding()
            .padding(horizontal = Spacing.xl, vertical = Spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(Spacing.xl))
        Box(
            Modifier.size(72.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(22.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.ShoppingBag, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(38.dp))
        }
        Spacer(Modifier.height(Spacing.lg))
        Text(title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(Spacing.xs))
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Spacer(Modifier.height(Spacing.xl))
        Column(Modifier.widthIn(max = 440.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            content()
        }
    }
}

@Composable
fun LoginScreen(onCreateAccount: () -> Unit) {
    val vm = appViewModel { AuthViewModel(it.authRepository) }
    AuthFrame("Kuhadala", "Order from local stores in Poblacion, Monkayo. Delivered by local riders.") {
        vm.error?.let { InfoBanner(it, Icons.Filled.ErrorOutline, containerColor = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer) }
        KTextField(
            vm.email, { vm.email = it }, "Email",
            leadingIcon = Icons.Filled.Email, keyboardType = KeyboardType.Email, error = vm.fieldErrors["email"],
        )
        KTextField(
            vm.password, { vm.password = it }, "Password",
            leadingIcon = Icons.Filled.Lock, isPassword = true, imeAction = ImeAction.Done, onImeAction = vm::login,
            error = vm.fieldErrors["password"],
        )
        Spacer(Modifier.height(Spacing.sm))
        PrimaryButton("Log in", vm::login, loading = vm.submitting)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Text("New to Kuhadala?", style = MaterialTheme.typography.bodyMedium)
            LinkButton("Create an account", onClick = {
                vm.clearMessages()
                onCreateAccount()
            })
        }
        Text(
            "Store, rider and dispatcher accounts are created by the Kuhadala team.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
fun RegisterScreen(onBackToLogin: () -> Unit) {
    val vm = appViewModel { AuthViewModel(it.authRepository) }
    AuthFrame("Create your account", "For customers ordering within Poblacion, Monkayo.") {
        vm.error?.let { InfoBanner(it, Icons.Filled.ErrorOutline, containerColor = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer) }
        KTextField(vm.fullName, { vm.fullName = it }, "Full name", leadingIcon = Icons.Filled.Person, error = vm.fieldErrors["fullName"])
        KTextField(vm.email, { vm.email = it }, "Email", leadingIcon = Icons.Filled.Email, keyboardType = KeyboardType.Email, error = vm.fieldErrors["email"])
        KTextField(
            vm.phone, { vm.phone = it }, "Mobile number",
            leadingIcon = Icons.Filled.Phone, keyboardType = KeyboardType.Phone, error = vm.fieldErrors["phone"],
            supportingText = "Riders call this number about your delivery",
        )
        KTextField(
            vm.password, { vm.password = it }, "Password", leadingIcon = Icons.Filled.Lock, isPassword = true,
            error = vm.fieldErrors["password"], supportingText = "At least 8 characters, letters and numbers",
        )
        KTextField(
            vm.confirmPassword, { vm.confirmPassword = it }, "Confirm password", leadingIcon = Icons.Filled.Lock,
            isPassword = true, imeAction = ImeAction.Done, onImeAction = vm::register, error = vm.fieldErrors["confirmPassword"],
        )
        Spacer(Modifier.height(Spacing.sm))
        PrimaryButton("Create account", vm::register, loading = vm.submitting)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Text("Already have an account?", style = MaterialTheme.typography.bodyMedium)
            LinkButton("Log in", onBackToLogin)
        }
    }
}
