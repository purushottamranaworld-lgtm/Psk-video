package com.psk.videoplayer.feature.private_folder

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.psk.videoplayer.MainViewModel
import com.psk.videoplayer.core.common.Formatters
import com.psk.videoplayer.core.database.entity.PrivateMediaEntity
import com.psk.videoplayer.core.designsystem.PskEmptyState
import com.psk.videoplayer.core.security.VaultOperationState
import kotlinx.coroutines.launch
import kotlin.math.ceil

@Composable
fun PrivateFolderScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val privateItems by viewModel.privateMedia.collectAsStateWithLifecycle()
    var unlocked by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var verifying by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var pendingRestoreItem by remember { mutableStateOf<PrivateMediaEntity?>(null) }

    val restoreDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { destUri ->
        val item = pendingRestoreItem
        pendingRestoreItem = null
        if (item != null && destUri != null) {
            viewModel.restoreFromPrivateVault(item, destinationUri = destUri)
        }
    }

    val biometricAvailable = remember(context) {
        val mgr = BiometricManager.from(context)
        mgr.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK
        ) == BiometricManager.BIOMETRIC_SUCCESS
    }

    val launchBiometricPrompt = remember(context) {
        {
            val activity = context as? FragmentActivity
            if (activity != null) {
                val executor = ContextCompat.getMainExecutor(context)
                val prompt = BiometricPrompt(
                    activity,
                    executor,
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                            unlocked = true
                            errorMsg = null
                        }

                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                            if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                                errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON
                            ) {
                                errorMsg = errString.toString()
                            }
                        }
                    }
                )
                val info = BiometricPrompt.PromptInfo.Builder()
                    .setTitle("Unlock PSK Private Vault")
                    .setSubtitle("Authenticate to access encrypted private videos")
                    .setNegativeButtonText("Use PIN")
                    .build()
                prompt.authenticate(info)
            }
        }
    }

    LaunchedEffect(prefs.biometricVaultEnabled, prefs.privatePinHash, biometricAvailable) {
        if (!unlocked && prefs.privatePinHash.isNotBlank() && prefs.biometricVaultEnabled && biometricAvailable) {
            launchBiometricPrompt()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("PSK Private Vault") },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
            },
            actions = {
                if (unlocked) {
                    IconButton(onClick = { unlocked = false; pinInput = "" }) {
                        Icon(Icons.Rounded.Lock, contentDescription = "Lock vault")
                    }
                }
            }
        )

        if (!unlocked) {
            val hasPin = prefs.privatePinHash.isNotBlank()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(12.dp))
                Text(
                    text = if (hasPin) "Enter Vault PIN" else "Create Vault PIN",
                    style = MaterialTheme.typography.titleLarge
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Files encrypted here use AES-256-GCM backed by device-bound Android Keystore keys (excluded from cloud backup and device transfer). Your PIN is protected with salted PBKDF2-HMAC-SHA256.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { pinInput = it; errorMsg = null },
                    label = { Text("4+ character PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    enabled = !verifying,
                    modifier = Modifier.fillMaxWidth()
                )
                errorMsg?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    enabled = !verifying,
                    onClick = {
                        if (!hasPin) {
                            val validationError = viewModel.validatePrivatePin(pinInput)
                            if (validationError != null) {
                                errorMsg = validationError
                            } else {
                                viewModel.setPrivatePin(pinInput)
                                unlocked = true
                                pinInput = ""
                            }
                        } else {
                            verifying = true
                            errorMsg = null
                            scope.launch {
                                val res = viewModel.verifyPrivatePinWithThrottling(pinInput)
                                verifying = false
                                when {
                                    res.isValid -> {
                                        unlocked = true
                                        pinInput = ""
                                    }
                                    res.isLockedOut -> {
                                        val sec = ceil(res.remainingLockoutMs / 1000.0).toInt().coerceAtLeast(1)
                                        errorMsg = "Too many incorrect attempts. Try again in ${sec}s."
                                    }
                                    else -> {
                                        errorMsg = "Incorrect PIN."
                                    }
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        when {
                            verifying -> "Verifying..."
                            hasPin -> "Unlock Vault"
                            else -> "Set PIN & Unlock"
                        }
                    )
                }

                if (hasPin && prefs.biometricVaultEnabled && biometricAvailable) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = launchBiometricPrompt,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Fingerprint, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Unlock with Biometrics")
                    }
                }
            }
        } else {
            if (biometricAvailable) {
                ListItem(
                    headlineContent = { Text("Biometric Unlock") },
                    supportingContent = { Text("Allow fingerprint or face unlock alongside your vault PIN") },
                    trailingContent = {
                        Switch(
                            checked = prefs.biometricVaultEnabled,
                            onCheckedChange = { enabled ->
                                scope.launch { viewModel.preferencesRepository.setBiometricVaultEnabled(enabled) }
                            }
                        )
                    }
                )
            }
            if (privateItems.isEmpty()) {
                PskEmptyState(
                    title = "Private Vault is empty",
                    subtitle = "Encrypt any video from Video Details or Multi-Selection. Originals remain untouched until you confirm deletion.",
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                LazyColumn(contentPadding = PaddingValues(16.dp)) {
                    items(privateItems, key = { it.vaultId }) { item ->
                        val statusLabel = when {
                            item.operationState == VaultOperationState.RESTORE_PENDING -> "Restore pending"
                            item.operationState == VaultOperationState.FAILED -> "Last action failed — vault copy safe"
                            item.sourceDeleted -> "Moved (original deleted)"
                            else -> "Encrypted copy saved — original kept"
                        }
                        ListItem(
                            headlineContent = { Text(item.originalDisplayName) },
                            supportingContent = {
                                Text(
                                    "${Formatters.formatDuration(item.durationMs)} • ${Formatters.formatFileSize(item.fileSizeBytes)} • AES-256-GCM\n$statusLabel"
                                )
                            },
                            trailingContent = {
                                Row {
                                    if (!item.sourceDeleted) {
                                        IconButton(onClick = { viewModel.requestDeleteVaultSource(item) }) {
                                            Icon(
                                                Icons.Rounded.DeleteOutline,
                                                contentDescription = "Delete original copy from gallery"
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            if (item.sourceDeleted) {
                                                pendingRestoreItem = item
                                                restoreDocumentLauncher.launch(item.originalDisplayName)
                                            } else {
                                                viewModel.restoreFromPrivateVault(item)
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Rounded.Restore, contentDescription = "Restore from vault")
                                    }
                                }
                            },
                            modifier = Modifier.clickable { viewModel.playPrivateVaultItem(item) }
                        )
                    }
                }
            }
        }
    }
}
