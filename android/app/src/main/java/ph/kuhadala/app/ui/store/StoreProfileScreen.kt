package ph.kuhadala.app.ui.store

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import ph.kuhadala.app.core.ImageCompressor
import ph.kuhadala.app.core.isValidPhMobile
import ph.kuhadala.app.data.remote.AppConfigDto
import ph.kuhadala.app.data.remote.StoreProfileDto
import ph.kuhadala.app.data.remote.StoreProfileUpdate
import ph.kuhadala.app.data.remote.userMessage
import ph.kuhadala.app.data.repository.SessionState
import ph.kuhadala.app.data.repository.StoreOwnerRepository
import ph.kuhadala.app.ui.account.ChangePasswordDialog
import ph.kuhadala.app.ui.common.LoadViewModel
import ph.kuhadala.app.ui.common.LocalAppContainer
import ph.kuhadala.app.ui.common.UserMessage
import ph.kuhadala.app.ui.common.appViewModel
import ph.kuhadala.app.ui.components.AsyncContent
import ph.kuhadala.app.ui.components.ConfirmDialog
import ph.kuhadala.app.ui.components.ImageCropDialog
import ph.kuhadala.app.ui.components.KScreen
import ph.kuhadala.app.ui.components.KTextField
import ph.kuhadala.app.ui.components.PrimaryButton
import ph.kuhadala.app.ui.components.StoreCover

class StoreProfileViewModel(private val repo: StoreOwnerRepository) : LoadViewModel<StoreProfileDto>({ repo.profile() }) {
    var name by mutableStateOf("")
    var description by mutableStateOf("")
    var addressLine by mutableStateOf("")
    var contactPhone by mutableStateOf("")
    var operatingHours by mutableStateOf("")
    var errors by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    var saving by mutableStateOf(false)
        private set
    var uploadingLogo by mutableStateOf(false)
        private set
    private var filled = false

    fun fill(p: StoreProfileDto) {
        if (filled) return
        filled = true
        name = p.name
        description = p.description.orEmpty()
        addressLine = p.addressLine.orEmpty()
        contactPhone = p.contactPhone.orEmpty()
        operatingHours = p.operatingHours.orEmpty()
    }

    fun setOpen(open: Boolean) = runAction("open", if (open) "Store is open" else "Store is closed", { repo.setOpen(open) })

    fun uploadLogoBytes(bytes: ByteArray) {
        if (uploadingLogo) return
        uploadingLogo = true
        viewModelScope.launch {
            repo.uploadLogo(bytes)
                .onSuccess {
                    setData(it)
                    message = UserMessage("Store cover photo updated")
                }
                .onFailure { message = UserMessage(it.userMessage, isError = true) }
            uploadingLogo = false
        }
    }

    fun save(onSaved: () -> Unit) {
        errors = buildMap {
            if (name.isBlank()) put("name", "Enter the store name")
            if (addressLine.isBlank()) put("addressLine", "Enter the store address")
            if (contactPhone.isNotBlank() && !isValidPhMobile(contactPhone)) put("contactPhone", "Enter a mobile number like 09171234567")
        }
        if (errors.isNotEmpty() || saving) return
        saving = true
        viewModelScope.launch {
            repo.updateProfile(
                StoreProfileUpdate(
                    name = name.trim(),
                    description = description.trim(),
                    addressLine = addressLine.trim(),
                    contactPhone = contactPhone.trim(),
                    operatingHours = operatingHours.trim(),
                ),
            ).onSuccess {
                setData(it)
                message = UserMessage("Store details saved")
                onSaved()
            }.onFailure { message = UserMessage(it.userMessage, isError = true) }
            saving = false
        }
    }
}

@Composable
fun StoreProfileScreen(onNotifications: () -> Unit) {
    val auth = LocalAppContainer.current.authRepository
    val authState by auth.state.collectAsStateWithLifecycle()
    val user = (authState as? SessionState.LoggedIn)?.session?.user
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val vm = appViewModel { StoreProfileViewModel(it.storeOwnerRepository) }
    var pendingCoverUri by remember { mutableStateOf<Uri?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) pendingCoverUri = uri
    }
    var confirmLogout by remember { mutableStateOf(false) }
    var showChangePassword by remember { mutableStateOf(false) }
    var config by remember { mutableStateOf<AppConfigDto?>(null) }

    LaunchedEffect(Unit) {
        auth.appConfig().onSuccess { config = it }
    }

    KScreen(
        title = "Store profile",
        header = {
            StoreScreenHeader(
                eyebrow = "KUHADALA  /  MERCHANT",
                title = "Store profile",
                onNotifications = onNotifications,
            )
        },
        containerColor = StoreColors.CanvasBg,
        message = vm.message,
        onMessageShown = { vm.message = null },
    ) {
        AsyncContent(vm.state, onRetry = vm::load, onRefresh = vm::refresh) { store ->
            LaunchedEffect(store.id) { vm.fill(store) }
            val areaLabel = listOfNotNull(store.barangay, store.municipality).joinToString(", ")

            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Store cover + identity + upload photo button
                StoreCard(padding = 14.dp, contentSpacing = 12.dp) {
                    StoreCover(
                        store.name,
                        store.logoUrl,
                        Modifier.fillMaxWidth().height(132.dp),
                        shape = RoundedCornerShape(14.dp),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = store.name,
                                color = StoreColors.InkPrimary,
                                fontSize = 18.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (areaLabel.isNotBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.LocationOn,
                                        contentDescription = null,
                                        tint = StoreColors.InkSecondary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = areaLabel,
                                        color = StoreColors.InkSecondary,
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(11.dp))
                                .clickable(enabled = !vm.uploadingLogo) { picker.launch("image/*") },
                            shape = RoundedCornerShape(11.dp),
                            color = StoreColors.BrandTint,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (vm.uploadingLogo) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = StoreColors.Brand)
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.PhotoCamera,
                                        contentDescription = null,
                                        tint = StoreColors.BrandOnTint,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                Text(
                                    text = if (store.logoUrl != null) "Change photo" else "Upload photo",
                                    color = StoreColors.BrandOnTint,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }

                // Open for orders banner
                StoreStatusBanner(
                    isOpen = store.isOpen,
                    enabled = vm.busyAction == null,
                    onToggle = vm::setOpen,
                )

                // Store details form card with Save button inside
                StoreCard(padding = 16.dp, contentSpacing = 10.dp) {
                    StoreSectionTitle("Store details")
                    KTextField(vm.name, { vm.name = it }, "Store name", error = vm.errors["name"])
                    KTextField(vm.description, { vm.description = it }, "Description", singleLine = false, minLines = 2)
                    KTextField(vm.addressLine, { vm.addressLine = it }, "Address (for rider pickup)", error = vm.errors["addressLine"])
                    KTextField(vm.contactPhone, { vm.contactPhone = it }, "Contact number", keyboardType = KeyboardType.Phone, error = vm.errors["contactPhone"])
                    KTextField(vm.operatingHours, { vm.operatingHours = it }, "Operating hours", supportingText = "e.g. Mon–Sat, 7:00 AM – 7:00 PM")
                    Spacer(Modifier.height(2.dp))
                    PrimaryButton(
                        "Save store details",
                        { vm.save { scope.launch { auth.refreshSession() } } },
                        loading = vm.saving,
                    )
                }

                // Account card with icon badges and side-by-side Change password / Log out
                StoreCard(padding = 16.dp, contentSpacing = 10.dp) {
                    StoreSectionTitle("Account")
                    user?.let { u ->
                        AccountDetailRow(Icons.Outlined.Person, "Name", u.fullName)
                        AccountDetailRow(Icons.Outlined.Email, "Email", u.email)
                        u.phone?.takeIf { it.isNotBlank() }?.let { phone ->
                            AccountDetailRow(Icons.Outlined.Phone, "Mobile", phone)
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showChangePassword = true },
                            shape = RoundedCornerShape(12.dp),
                            color = StoreColors.BrandTint,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Key,
                                    contentDescription = null,
                                    tint = StoreColors.BrandOnTint,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "Change password",
                                    color = StoreColors.BrandOnTint,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { confirmLogout = true },
                            shape = RoundedCornerShape(12.dp),
                            color = StoreColors.CardBg,
                            border = BorderStroke(1.dp, StoreColors.Border),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Logout,
                                    contentDescription = null,
                                    tint = StoreColors.Danger,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "Log out",
                                    color = StoreColors.Danger,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }

                // Kuhadala support banner
                val supportPhone = config?.supportPhone?.takeIf { it.isNotBlank() }
                val supportFb = config?.supportFacebookUrl?.takeIf { it.isNotBlank() }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .then(
                            when {
                                supportPhone != null -> Modifier.clickable {
                                    runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$supportPhone"))) }
                                }
                                supportFb != null -> Modifier.clickable {
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(supportFb))) }
                                }
                                else -> Modifier
                            },
                        ),
                    shape = RoundedCornerShape(18.dp),
                    color = StoreColors.BrandTint.copy(alpha = 0.7f),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = StoreColors.BrandOnTint,
                            modifier = Modifier.padding(top = 1.dp).size(18.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Kuhadala support",
                                color = StoreColors.InkPrimary,
                                fontSize = 13.5.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "For help with an order, cancellation, or your account, reach out to the Kuhadala team in Poblacion, Monkayo.",
                                color = StoreColors.InkSecondary,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                            )
                        }
                    }
                }
            }
        }
    }

    pendingCoverUri?.let { uri ->
        ImageCropDialog(
            uri = uri,
            aspectRatio = 16f / 9f,
            title = "Crop store cover",
            onDismiss = { pendingCoverUri = null },
            onCropped = { bytes ->
                pendingCoverUri = null
                vm.uploadLogoBytes(bytes)
            },
        )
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

    if (showChangePassword) {
        ChangePasswordDialog(
            onDismiss = { showChangePassword = false },
            onSubmit = { current, new, setError, setBusy ->
                scope.launch {
                    setBusy(true)
                    auth.changePassword(current, new)
                        .onSuccess {
                            showChangePassword = false
                            vm.message = UserMessage("Password changed")
                        }
                        .onFailure { setError(it.userMessage) }
                    setBusy(false)
                }
            },
        )
    }
}

@Composable
private fun AccountDetailRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        StoreIconBadge(icon = icon, size = 32.dp, iconSize = 16.dp)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(label, color = StoreColors.InkSecondary, fontSize = 11.sp, lineHeight = 14.sp)
            Text(value, color = StoreColors.InkPrimary, fontSize = 13.5.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
