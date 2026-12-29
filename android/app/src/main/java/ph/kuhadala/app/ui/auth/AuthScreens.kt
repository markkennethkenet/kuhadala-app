package ph.kuhadala.app.ui.auth

import android.content.Intent
import android.net.Uri
import ph.kuhadala.app.BuildConfig
import ph.kuhadala.app.ui.components.LightStatusBarIcons
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import ph.kuhadala.app.R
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
import androidx.compose.ui.platform.LocalContext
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

/** Warm cream welcome header with brand logo and crisp white form card. */
@Composable
private fun AuthFrame(title: String, subtitle: String, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .imePadding(),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = Spacing.xl, end = Spacing.xl, top = Spacing.xl, bottom = Spacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                Image(
                    painter = painterResource(R.drawable.kuhadala_logo),
                    contentDescription = "Kuhadala",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp)),
                )
                Text("Kuhadala", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
            }
            Spacer(Modifier.height(Spacing.xs))
            Text(
                "Fast. Local. Monkayo.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Spacing.md))
            Text(
                "Your Cravings & Errands,\nOur Priority",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
        }
        Column(
            Modifier
                .offset(y = 0.dp)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerLowest, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .padding(start = Spacing.xl, end = Spacing.xl, top = Spacing.xl, bottom = Spacing.lg),
        ) {
            Text(title, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(Spacing.xs))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(Spacing.xl))
            Column(Modifier.widthIn(max = 480.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                content()
            }
        }
    }
}

@Composable
fun LoginScreen(onCreateAccount: () -> Unit, onForgotPassword: () -> Unit) {
    val vm = appViewModel { AuthViewModel(it.authRepository) }
    val context = LocalContext.current
    AuthFrame("Log in", "Use the email and password of your Kuhadala account.") {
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
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            LinkButton("Forgot password?", onClick = {
                vm.clearMessages()
                onForgotPassword()
            })
        }
        Spacer(Modifier.height(Spacing.xs))
        PrimaryButton("Log in", vm::login, loading = vm.submitting)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Text("New to Kuhadala?", style = MaterialTheme.typography.bodyMedium)
            LinkButton("Create an account", onClick = {
                vm.clearMessages()
                onCreateAccount()
            })
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Text("Own a local store?", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LinkButton("Apply as a partner", onClick = {
                val url = BuildConfig.API_BASE_URL.trimEnd('/') + "/partner"
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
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

class ForgotPasswordViewModel(private val auth: AuthRepository) : ViewModel() {
    var email by mutableStateOf("")
    var code by mutableStateOf("")
    var newPassword by mutableStateOf("")
    var codeSent by mutableStateOf(false)
    var done by mutableStateOf(false)
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    fun sendCode() {
        if (!isValidEmail(email)) {
            error = "Enter a valid email address"
            return
        }
        error = null
        busy = true
        viewModelScope.launch {
            auth.forgotPassword(email)
                .onSuccess { codeSent = true }
                .onFailure { error = it.userMessage }
            busy = false
        }
    }

    fun reset() {
        if (code.trim().length != 6) {
            error = "Enter the 6-digit code sent to your email"
            return
        }
        if (newPassword.length < 8 || !newPassword.any(Char::isLetter) || !newPassword.any(Char::isDigit)) {
            error = "Password must be at least 8 characters with letters and numbers"
            return
        }
        error = null
        busy = true
        viewModelScope.launch {
            auth.resetPassword(email, code, newPassword)
                .onSuccess { done = true }
                .onFailure { error = it.userMessage }
            busy = false
        }
    }
}

@Composable
fun ForgotPasswordScreen(onBackToLogin: () -> Unit) {
    val vm = appViewModel { ForgotPasswordViewModel(it.authRepository) }
    AuthFrame(
        title = "Reset password",
        subtitle = if (vm.codeSent) "Enter the 6-digit code emailed to you and choose a new password." else "We'll send a 6-digit reset code to your email.",
    ) {
        vm.error?.let {
            InfoBanner(it, Icons.Filled.ErrorOutline, containerColor = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer)
        }
        if (vm.done) {
            InfoBanner("Your password has been updated. You can now log in with your new password.", Icons.Filled.Lock)
            Spacer(Modifier.height(Spacing.sm))
            PrimaryButton("Back to log in", onBackToLogin)
        } else if (!vm.codeSent) {
            KTextField(vm.email, { vm.email = it }, "Email", leadingIcon = Icons.Filled.Email, keyboardType = KeyboardType.Email)
            Spacer(Modifier.height(Spacing.sm))
            PrimaryButton("Send reset code", vm::sendCode, loading = vm.busy)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                LinkButton("Back to log in", onBackToLogin)
            }
        } else {
            KTextField(vm.code, { vm.code = it.filter(Char::isDigit).take(6) }, "6-digit code", keyboardType = KeyboardType.Number)
            KTextField(
                vm.newPassword, { vm.newPassword = it }, "New password",
                leadingIcon = Icons.Filled.Lock, isPassword = true,
                supportingText = "At least 8 characters with letters and numbers",
            )
            Spacer(Modifier.height(Spacing.sm))
            PrimaryButton("Update password", vm::reset, loading = vm.busy)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                LinkButton("Send a new code", vm::sendCode)
                LinkButton("Back to log in", onBackToLogin)
            }
        }
    }
}
