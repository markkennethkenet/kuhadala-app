package ph.kuhadala.app.ui.auth

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ph.kuhadala.app.BuildConfig
import ph.kuhadala.app.R
import ph.kuhadala.app.core.isValidEmail
import ph.kuhadala.app.core.isValidPhMobile
import ph.kuhadala.app.data.remote.ApiException
import ph.kuhadala.app.data.remote.userMessage
import ph.kuhadala.app.ui.common.LocalAppContainer
import ph.kuhadala.app.ui.components.InfoBanner
import ph.kuhadala.app.ui.components.KTextField
import ph.kuhadala.app.ui.components.LightStatusBarIcons
import ph.kuhadala.app.ui.components.LinkButton
import ph.kuhadala.app.ui.components.PrimaryButton
import ph.kuhadala.app.ui.theme.Spacing

private val FlameTop = Color(0xFFFD5117)
private val FlameBottom = Color(0xFFE03E0B)
private val WhatsAppGreen = Color(0xFF16A34A)
private val FacebookBlue = Color(0xFF1877F2)
private val GoogleBorder = Color(0xFFDADCE0)
private val GoogleInk = Color(0xFF1F1F1F)
private val GoogleBlue = Color(0xFF4285F4)

/**
 * Kuhadala welcome screen: Flame Orange hero on top with the K + Rider logo,
 * paired with a crisp white bottom sheet for Continue with Google, Continue with
 * Facebook, or Continue with Email.
 */
@Composable
fun AuthWelcomeScreen(
    onContinueEmail: () -> Unit,
) {
    val context = LocalContext.current
    val baseUrl = BuildConfig.API_BASE_URL.trimEnd('/')
    var socialProvider by remember { mutableStateOf<String?>(null) }

    LightStatusBarIcons()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(FlameTop, FlameBottom))),
    ) {
        // Upper Kuhadala brand hero
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .statusBarsPadding()
                .padding(horizontal = Spacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color.White,
                shadowElevation = 10.dp,
            ) {
                Image(
                    painter = painterResource(R.drawable.kuhadala_logo),
                    contentDescription = "Kuhadala",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .padding(4.dp)
                        .size(86.dp)
                        .clip(RoundedCornerShape(20.dp)),
                )
            }
            Spacer(Modifier.height(Spacing.lg))
            Text(
                "Local food & KuhaRun,\ndelivered fast.",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(Spacing.sm))
            Surface(
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.18f),
            ) {
                Text(
                    "Pick up & bring along · Monkayo",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
        }

        // Bottom crisp white rounded action sheet
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            shadowElevation = 12.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = Spacing.xl, vertical = Spacing.xl),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Sign up or Log in",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        "Choose how you want to continue",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(Modifier.height(2.dp))

                // 1. Continue with Google
                OutlinedButton(
                    onClick = { socialProvider = "GOOGLE" },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, GoogleBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color.White,
                        contentColor = GoogleInk,
                    ),
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(GoogleBlue.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "G",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                            color = GoogleBlue,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text("Continue with Google", style = MaterialTheme.typography.labelLarge)
                }

                // 2. Continue with Facebook
                Button(
                    onClick = { socialProvider = "FACEBOOK" },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FacebookBlue,
                        contentColor = Color.White,
                    ),
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color.White),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "f",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                            color = FacebookBlue,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text("Continue with Facebook", style = MaterialTheme.typography.labelLarge)
                }

                // 3. Continue with Email (customers, store partners, riders, dispatchers)
                OutlinedButton(
                    onClick = onContinueEmail,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                ) {
                    Icon(Icons.Filled.Email, contentDescription = null, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Continue with Email", style = MaterialTheme.typography.labelLarge)
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "By continuing, you agree to our ",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "Terms",
                        style = MaterialTheme.typography.bodySmall.copy(textDecoration = TextDecoration.Underline),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("$baseUrl/terms"))) }
                        },
                    )
                    Text(
                        " & ",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "Privacy Policy",
                        style = MaterialTheme.typography.bodySmall.copy(textDecoration = TextDecoration.Underline),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("$baseUrl/privacy"))) }
                        },
                    )
                }
            }
        }
    }

    socialProvider?.let { provider ->
        SocialSignInSheet(
            provider = provider,
            onDismiss = { socialProvider = null },
        )
    }
}

@Composable
private fun SocialSignInSheet(
    provider: String,
    onDismiss: () -> Unit,
) {
    val auth = LocalAppContainer.current.authRepository
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isGoogle = provider == "GOOGLE"
    val providerLabel = if (isGoogle) "Google" else "Facebook"

    var fullName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var fieldErrors by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    fun submit() {
        error = null
        val errs = buildMap {
            if (fullName.trim().length < 2) put("fullName", "Enter your full name")
            if (!isValidEmail(email)) put("email", "Enter a valid email address")
        }
        if (errs.isNotEmpty()) {
            fieldErrors = errs
            return
        }
        fieldErrors = emptyMap()
        busy = true
        scope.launch {
            auth.socialLogin(provider = provider, email = email, fullName = fullName)
                .onSuccess { onDismiss() }
                .onFailure { e ->
                    error = e.userMessage
                    fieldErrors = (e as? ApiException)?.fieldErrors.orEmpty()
                }
            busy = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!busy) onDismiss() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = Spacing.xl, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(
                "Continue with $providerLabel",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
            )
            Text(
                "Sign in with your $providerLabel account to order from local stores in Monkayo.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            error?.let {
                InfoBanner(
                    it,
                    Icons.Filled.ErrorOutline,
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                )
            }

            KTextField(
                value = fullName,
                onValueChange = { fullName = it },
                label = "Full name",
                leadingIcon = Icons.Filled.Person,
                error = fieldErrors["fullName"],
            )
            KTextField(
                value = email,
                onValueChange = { email = it },
                label = "$providerLabel email",
                leadingIcon = Icons.Filled.Email,
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Done,
                onImeAction = ::submit,
                error = fieldErrors["email"],
            )

            Spacer(Modifier.height(Spacing.xs))
            PrimaryButton(
                text = "Continue with $providerLabel",
                onClick = ::submit,
                loading = busy,
            )
            Spacer(Modifier.height(Spacing.sm))
        }
    }
}

/**
 * Two-step mobile sign-in / sign-up flow:
 * 1) Enter PH mobile number & pick Text message (SMS) or WhatsApp.
 * 2) Enter 6-digit code (+ full name if brand-new customer).
 */
@Composable
fun PhoneAuthScreen(
    initialChannel: String = "SMS",
    onBack: () -> Unit,
    onUseEmail: () -> Unit,
) {
    val auth = LocalAppContainer.current.authRepository
    val scope = rememberCoroutineScope()

    var channel by remember { mutableStateOf(if (initialChannel == "WHATSAPP") "WHATSAPP" else "SMS") }
    var phone by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var fullName by remember { mutableStateOf("") }

    var step by remember { mutableIntStateOf(1) }
    var isExistingUser by remember { mutableStateOf(false) }
    var devCode by remember { mutableStateOf<String?>(null) }
    var resendSeconds by remember { mutableIntStateOf(0) }

    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var fieldErrors by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    LaunchedEffect(resendSeconds) {
        if (resendSeconds > 0) {
            delay(1000)
            resendSeconds -= 1
        }
    }

    fun requestCode() {
        error = null
        fieldErrors = emptyMap()
        if (!isValidPhMobile(phone)) {
            fieldErrors = mapOf("phone" to "Enter a valid PH mobile number like 09171234567")
            return
        }
        busy = true
        scope.launch {
            auth.requestPhoneOtp(phone, channel)
                .onSuccess { res ->
                    phone = res.phone
                    isExistingUser = res.isExistingUser
                    devCode = res.devCode
                    code = ""
                    step = 2
                    resendSeconds = 30
                }
                .onFailure { e ->
                    error = e.userMessage
                    fieldErrors = (e as? ApiException)?.fieldErrors.orEmpty()
                }
            busy = false
        }
    }

    fun verifyCode() {
        error = null
        fieldErrors = emptyMap()
        val errs = buildMap {
            if (!Regex("^\\d{6}$").matches(code.trim())) put("code", "Enter the 6-digit code")
            if (!isExistingUser && fullName.trim().length < 2) put("fullName", "Enter your full name")
        }
        if (errs.isNotEmpty()) {
            fieldErrors = errs
            return
        }
        busy = true
        scope.launch {
            auth.verifyPhoneOtp(phone, code, if (isExistingUser) null else fullName)
                .onFailure { e ->
                    error = e.userMessage
                    fieldErrors = (e as? ApiException)?.fieldErrors.orEmpty()
                }
            busy = false
        }
    }

    LightStatusBarIcons()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .verticalScroll(rememberScrollState())
            .imePadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(FlameTop, FlameBottom)))
                .statusBarsPadding()
                .padding(horizontal = Spacing.md, vertical = Spacing.md),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { if (step == 2) { step = 1; error = null } else onBack() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Spacer(Modifier.width(4.dp))
                Image(
                    painter = painterResource(R.drawable.kuhadala_logo),
                    contentDescription = "Kuhadala",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "Kuhadala",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.xl, vertical = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            if (step == 1) {
                Text(
                    "What's your mobile number?",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                )
                Text(
                    "We'll send a 6-digit verification code via Text message or WhatsApp.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    ChannelChip(
                        label = "Text message",
                        icon = Icons.Filled.Sms,
                        selected = channel == "SMS",
                        accentColor = MaterialTheme.colorScheme.primary,
                        onClick = { channel = "SMS" },
                        modifier = Modifier.weight(1f),
                    )
                    ChannelChip(
                        label = "WhatsApp",
                        icon = Icons.AutoMirrored.Filled.Chat,
                        selected = channel == "WHATSAPP",
                        accentColor = WhatsAppGreen,
                        onClick = { channel = "WHATSAPP" },
                        modifier = Modifier.weight(1f),
                    )
                }

                error?.let {
                    InfoBanner(
                        it,
                        Icons.Filled.ErrorOutline,
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }

                KTextField(
                    value = phone,
                    onValueChange = { phone = it.filter { ch -> ch.isDigit() || ch == '+' }.take(13) },
                    label = "Mobile number (e.g. 09171234567)",
                    leadingIcon = Icons.Filled.Phone,
                    keyboardType = KeyboardType.Phone,
                    imeAction = ImeAction.Done,
                    onImeAction = ::requestCode,
                    error = fieldErrors["phone"],
                )

                Spacer(Modifier.height(Spacing.xs))
                PrimaryButton(
                    text = if (channel == "WHATSAPP") "Send code via WhatsApp" else "Send code via SMS",
                    onClick = ::requestCode,
                    loading = busy,
                )

                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    LinkButton("Use email & password instead", onClick = onUseEmail)
                }
            } else {
                val channelLabel = if (channel == "WHATSAPP") "WhatsApp" else "text message"
                Text(
                    "Enter 6-digit code",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                )
                Text(
                    "We sent a verification code via $channelLabel to $phone.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                devCode?.let { testCode ->
                    InfoBanner(
                        "Test mode (no SMS/WhatsApp provider connected yet): your 6-digit code is $testCode",
                        Icons.Filled.Info,
                    )
                }

                error?.let {
                    InfoBanner(
                        it,
                        Icons.Filled.ErrorOutline,
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }

                KTextField(
                    value = code,
                    onValueChange = { code = it.filter(Char::isDigit).take(6) },
                    label = "6-digit code",
                    leadingIcon = Icons.Filled.Pin,
                    keyboardType = KeyboardType.Number,
                    imeAction = if (isExistingUser) ImeAction.Done else ImeAction.Next,
                    onImeAction = if (isExistingUser) ::verifyCode else null,
                    error = fieldErrors["code"],
                )

                if (!isExistingUser) {
                    KTextField(
                        value = fullName,
                        onValueChange = { fullName = it },
                        label = "Your full name",
                        leadingIcon = Icons.Filled.Person,
                        imeAction = ImeAction.Done,
                        onImeAction = ::verifyCode,
                        error = fieldErrors["fullName"],
                    )
                }

                Spacer(Modifier.height(Spacing.xs))
                PrimaryButton(
                    text = if (isExistingUser) "Verify & log in" else "Verify & create account",
                    onClick = ::verifyCode,
                    loading = busy,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LinkButton("Change number", onClick = { step = 1; error = null; devCode = null })
                    if (resendSeconds > 0) {
                        Text(
                            "Resend in ${resendSeconds}s",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )
                    } else {
                        LinkButton("Resend code", onClick = { if (!busy) requestCode() })
                    }
                }
            }
        }
    }
}

/**
 * Shown right after social login when the user has not yet verified their mobile number.
 */
@Composable
fun PhoneVerificationScreen(
    fullName: String,
    onSignOut: () -> Unit,
) {
    val auth = LocalAppContainer.current.authRepository
    val scope = rememberCoroutineScope()

    val firstName = fullName.trim().substringBefore(' ').ifBlank { "there" }
    var channel by remember { mutableStateOf("SMS") }
    var phone by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }

    var step by remember { mutableIntStateOf(1) }
    var devCode by remember { mutableStateOf<String?>(null) }
    var resendSeconds by remember { mutableIntStateOf(0) }

    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var fieldErrors by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    LaunchedEffect(resendSeconds) {
        if (resendSeconds > 0) {
            delay(1000)
            resendSeconds -= 1
        }
    }

    fun sendCode() {
        error = null
        fieldErrors = emptyMap()
        if (!isValidPhMobile(phone)) {
            fieldErrors = mapOf("phone" to "Enter a valid PH mobile number like 09171234567")
            return
        }
        busy = true
        scope.launch {
            auth.requestPhoneOtp(phone, channel)
                .onSuccess { res ->
                    phone = res.phone
                    devCode = res.devCode
                    code = ""
                    step = 2
                    resendSeconds = 30
                }
                .onFailure { e ->
                    error = e.userMessage
                    fieldErrors = (e as? ApiException)?.fieldErrors.orEmpty()
                }
            busy = false
        }
    }

    fun verifyCode() {
        error = null
        fieldErrors = emptyMap()
        if (!Regex("^\\d{6}$").matches(code.trim())) {
            fieldErrors = mapOf("code" to "Enter the 6-digit code")
            return
        }
        busy = true
        scope.launch {
            auth.verifyAndLinkPhone(phone, code)
                .onFailure { e ->
                    error = e.userMessage
                    fieldErrors = (e as? ApiException)?.fieldErrors.orEmpty()
                }
            busy = false
        }
    }

    LightStatusBarIcons()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .verticalScroll(rememberScrollState())
            .imePadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(FlameTop, FlameBottom)))
                .statusBarsPadding()
                .padding(horizontal = Spacing.md, vertical = Spacing.md),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { if (step == 2) { step = 1; error = null } else onSignOut() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Spacer(Modifier.width(4.dp))
                Image(
                    painter = painterResource(R.drawable.kuhadala_logo),
                    contentDescription = "Kuhadala",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "Verify mobile number",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.xl, vertical = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            if (step == 1) {
                Text(
                    "Hi $firstName, what's your mobile number?",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                )
                Text(
                    "Riders use this number for deliveries. Pick how you'd like to receive your 6-digit Kuhadala code.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    ChannelChip(
                        label = "Text message",
                        icon = Icons.Filled.Sms,
                        selected = channel == "SMS",
                        accentColor = MaterialTheme.colorScheme.primary,
                        onClick = { channel = "SMS" },
                        modifier = Modifier.weight(1f),
                    )
                    ChannelChip(
                        label = "WhatsApp",
                        icon = Icons.AutoMirrored.Filled.Chat,
                        selected = channel == "WHATSAPP",
                        accentColor = WhatsAppGreen,
                        onClick = { channel = "WHATSAPP" },
                        modifier = Modifier.weight(1f),
                    )
                }

                error?.let {
                    InfoBanner(
                        it,
                        Icons.Filled.ErrorOutline,
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }

                KTextField(
                    value = phone,
                    onValueChange = { phone = it.filter { ch -> ch.isDigit() || ch == '+' }.take(13) },
                    label = "Mobile number (e.g. 09171234567)",
                    leadingIcon = Icons.Filled.Phone,
                    keyboardType = KeyboardType.Phone,
                    imeAction = ImeAction.Done,
                    onImeAction = ::sendCode,
                    error = fieldErrors["phone"],
                )

                Spacer(Modifier.height(Spacing.xs))
                PrimaryButton(
                    text = if (channel == "WHATSAPP") "Send code via WhatsApp" else "Send code via Text message",
                    onClick = ::sendCode,
                    loading = busy,
                )
            } else {
                val channelLabel = if (channel == "WHATSAPP") "WhatsApp" else "text message"
                Text(
                    "Enter 6-digit code",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                )
                Text(
                    "We sent a verification code via $channelLabel to $phone.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                devCode?.let { testCode ->
                    InfoBanner(
                        "Test mode (no SMS/WhatsApp provider connected yet): your 6-digit code is $testCode",
                        Icons.Filled.Info,
                    )
                }

                error?.let {
                    InfoBanner(
                        it,
                        Icons.Filled.ErrorOutline,
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }

                KTextField(
                    value = code,
                    onValueChange = { code = it.filter(Char::isDigit).take(6) },
                    label = "6-digit code",
                    leadingIcon = Icons.Filled.Pin,
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done,
                    onImeAction = ::verifyCode,
                    error = fieldErrors["code"],
                )

                Spacer(Modifier.height(Spacing.xs))
                PrimaryButton(
                    text = "Verify & continue",
                    onClick = ::verifyCode,
                    loading = busy,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LinkButton("Change number", onClick = { step = 1; error = null; devCode = null })
                    if (resendSeconds > 0) {
                        Text(
                            "Resend in ${resendSeconds}s",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )
                    } else {
                        LinkButton("Resend code", onClick = { if (!busy) sendCode() })
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(46.dp),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) accentColor.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accentColor else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = if (selected) accentColor else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
