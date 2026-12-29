package ph.kuhadala.app.ui.store

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import ph.kuhadala.app.core.ImageCompressor
import ph.kuhadala.app.core.isValidPhMobile
import ph.kuhadala.app.data.remote.StoreProfileDto
import ph.kuhadala.app.data.remote.StoreProfileUpdate
import ph.kuhadala.app.data.remote.userMessage
import ph.kuhadala.app.data.repository.StoreOwnerRepository
import ph.kuhadala.app.ui.account.AccountSection
import ph.kuhadala.app.ui.common.LoadViewModel
import ph.kuhadala.app.ui.common.LocalAppContainer
import ph.kuhadala.app.ui.common.UserMessage
import ph.kuhadala.app.ui.common.appViewModel
import ph.kuhadala.app.ui.components.AsyncContent
import ph.kuhadala.app.ui.components.InfoRow
import ph.kuhadala.app.ui.components.KScreen
import ph.kuhadala.app.ui.components.KTextField
import ph.kuhadala.app.ui.components.PrimaryButton
import ph.kuhadala.app.ui.components.SecondaryButton
import ph.kuhadala.app.ui.components.SectionCard
import ph.kuhadala.app.ui.components.StoreCover
import ph.kuhadala.app.ui.theme.Spacing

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

    fun uploadLogo(context: Context, uri: Uri) {
        if (uploadingLogo) return
        uploadingLogo = true
        viewModelScope.launch {
            val bytes = runCatching { ImageCompressor.compress(context, uri) }.getOrNull()
            if (bytes == null) {
                message = UserMessage("Could not read that image", isError = true)
            } else {
                repo.uploadLogo(bytes)
                    .onSuccess {
                        setData(it)
                        message = UserMessage("Store cover photo updated")
                    }
                    .onFailure { message = UserMessage(it.userMessage, isError = true) }
            }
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
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val vm = appViewModel { StoreProfileViewModel(it.storeOwnerRepository) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) vm.uploadLogo(context, uri)
    }

    KScreen(title = "Store profile", onNotifications = onNotifications, message = vm.message, onMessageShown = { vm.message = null }) {
        AsyncContent(vm.state, onRetry = vm::load, onRefresh = vm::refresh) { store ->
            LaunchedEffect(store.id) { vm.fill(store) }
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                SectionCard(title = "Store photo") {
                    StoreCover(store.name, store.logoUrl, Modifier.fillMaxWidth().height(140.dp), shape = RoundedCornerShape(16.dp))
                    Spacer(Modifier.height(Spacing.sm))
                    SecondaryButton(
                        if (store.logoUrl != null) "Change store photo" else "Upload store photo",
                        { picker.launch("image/*") },
                        icon = Icons.Filled.PhotoCamera,
                        loading = vm.uploadingLogo,
                    )
                }
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(if (store.isOpen) "Open for orders" else "Closed", style = MaterialTheme.typography.titleMedium)
                            Text("Operating status shown to customers", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = store.isOpen, onCheckedChange = vm::setOpen, enabled = vm.busyAction == null)
                    }
                    InfoRow(Icons.Filled.LocationOn, "Service area", listOfNotNull(store.barangay, store.municipality).joinToString(", "))
                }
                SectionCard(title = "Store details") {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        KTextField(vm.name, { vm.name = it }, "Store name", error = vm.errors["name"])
                        KTextField(vm.description, { vm.description = it }, "Description", singleLine = false, minLines = 2)
                        KTextField(vm.addressLine, { vm.addressLine = it }, "Address (for rider pickup)", error = vm.errors["addressLine"])
                        KTextField(vm.contactPhone, { vm.contactPhone = it }, "Contact number", keyboardType = KeyboardType.Phone, error = vm.errors["contactPhone"])
                        KTextField(vm.operatingHours, { vm.operatingHours = it }, "Operating hours", supportingText = "e.g. Mon–Sat, 7:00 AM – 7:00 PM")
                    }
                }
                PrimaryButton("Save store details", { vm.save { scope.launch { auth.refreshSession() } } }, loading = vm.saving)
                AccountSection(onMessage = { vm.message = it })
                Spacer(Modifier.height(Spacing.xl))
            }
        }
    }
}
