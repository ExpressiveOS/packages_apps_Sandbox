/*
 * Copyright (C) 2025-2026 AxionOS Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.android.axion.sandbox

import android.app.Activity
import android.content.ComponentCallbacks2
import android.content.ComponentName
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Bundle
import android.os.CancellationSignal
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.lifecycleScope
import com.android.axion.compose.expressive.ExpressiveBlurSurface
import com.android.axion.compose.expressive.ExpressiveWavyCircularProgress
import com.android.axion.compose.preferences.ExpressiveShapes
import com.android.axion.sandbox.io.BackupManager
import com.android.axion.sandbox.io.FileVaultManager
import com.android.axion.sandbox.io.VaultAccessController
import com.android.axion.sandbox.security.PrivateSectionBehavior
import com.android.axion.sandbox.security.SandboxSecurityManager
import com.android.axion.sandbox.security.SecurityType
import com.android.axion.sandbox.ui.AppIconCache
import com.android.axion.sandbox.ui.ExpressivePasswordScreen
import com.android.axion.sandbox.ui.ExpressivePatternScreen
import com.android.axion.sandbox.ui.ExpressivePinScreen
import com.android.axion.sandbox.ui.ForgotPasswordScreen
import com.android.axion.sandbox.ui.SandboxApp
import com.android.axion.sandbox.ui.SecurityQuestionSetupScreen
import com.android.axion.sandbox.ui.SecuritySetupScreen
import com.android.axion.sandbox.ui.SettingsScreen
import com.android.axion.sandbox.ui.theme.SandboxTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private lateinit var securityManager: SandboxSecurityManager
    private lateinit var backupManager: BackupManager
    private val backupOperationLabel = mutableStateOf<String?>(null)
    private var biometricCancellationSignal: CancellationSignal? = null
    private var backupAuthVerified: Boolean = false

    private val createBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val authorized = backupAuthVerified || !securityManager.isSetup()
        backupAuthVerified = false
        if (!authorized) return@registerForActivityResult
        uri?.let {
            lifecycleScope.launch {
                backupOperationLabel.value = getString(R.string.settings_backup_applist)
                val success = try {
                    backupManager.exportConfig(it)
                } finally {
                    backupOperationLabel.value = null
                }
                val resId = if (success) R.string.backup_success else R.string.backup_error
                Toast.makeText(this@MainActivity, resId, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val restoreBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val authorized = backupAuthVerified || !securityManager.isSetup()
        backupAuthVerified = false
        if (!authorized) return@registerForActivityResult
        uri?.let {
            lifecycleScope.launch {
                backupOperationLabel.value = getString(R.string.settings_restore_applist)
                val success = try {
                    backupManager.importConfig(it)
                } finally {
                    backupOperationLabel.value = null
                }
                val resId = if (success) R.string.restore_success else R.string.restore_error
                Toast.makeText(this@MainActivity, resId, Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        securityManager = SandboxSecurityManager(this)
        backupManager = BackupManager(this)
        VaultAccessController.lock(this)

        setContent {
            SandboxTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    SandboxNavigation(
                        securityManager = securityManager,
                        onShowBiometricPrompt = { onSuccess ->
                            showBiometricPrompt(onSuccess)
                        },
                        onBackupAppList = {
                            backupAuthVerified = true
                            createBackupLauncher.launch("sandbox_config.json")
                        },
                        onRestoreAppList = {
                            backupAuthVerified = true
                            restoreBackupLauncher.launch(arrayOf("application/json"))
                        },
                    )

                    backupOperationLabel.value?.let { message ->
                        Dialog(onDismissRequest = {}) {
                            ExpressiveBlurSurface(
                                shape = ExpressiveShapes.extraLarge,
                                tintColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                applyDialogWindowBlur = true,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .widthIn(min = 260.dp)
                                        .padding(horizontal = 24.dp, vertical = 22.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    ExpressiveWavyCircularProgress(
                                        size = 44.dp,
                                        strokeWidth = 4.dp,
                                    )
                                    Text(
                                        text = message,
                                        style = MaterialTheme.typography.titleMediumEmphasized,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            biometricCancellationSignal?.cancel()
            biometricCancellationSignal = null
        }
    }

    override fun onDestroy() {
        biometricCancellationSignal?.cancel()
        biometricCancellationSignal = null
        if (!isChangingConfigurations) {
            VaultAccessController.revokeSingleFileAccess()
            VaultAccessController.lock(this)
        }
        super.onDestroy()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND
        ) {
            AppIconCache.evictAll()
            FileVaultManager.trimThumbnailCache()
        }
    }

    private fun showBiometricPrompt(onSuccess: () -> Unit) {
        biometricCancellationSignal?.cancel()
        val signal = CancellationSignal()
        biometricCancellationSignal = signal

        val prompt = BiometricPrompt.Builder(this)
            .setTitle(getString(R.string.biometric_title))
            .setNegativeButton(getString(R.string.action_cancel), mainExecutor) { _, _ ->
                biometricCancellationSignal = null
            }
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.BIOMETRIC_WEAK,
            )
            .setConfirmationRequired(false)
            .build()

        prompt.authenticate(
            signal,
            mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(
                    result: BiometricPrompt.AuthenticationResult?,
                ) {
                    super.onAuthenticationSucceeded(result)
                    biometricCancellationSignal = null
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                    super.onAuthenticationError(errorCode, errString)
                    biometricCancellationSignal = null
                    val userDismissed =
                        errorCode == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED ||
                            errorCode == BiometricPrompt.BIOMETRIC_ERROR_NEGATIVE_BUTTON ||
                            errorCode == BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                    if (!userDismissed) {
                        Log.w(TAG, "BiometricPrompt error=$errorCode msg=$errString")
                        val message = errString?.takeIf { it.isNotBlank() }
                            ?: getString(R.string.auth_biometric_error)
                        Toast.makeText(this@MainActivity, message, Toast.LENGTH_SHORT).show()
                    }
                }
            },
        )
    }

    private companion object {
        private const val TAG = "AxSandbox.Main"
    }
}

enum class SandboxScreen {
    UNLOCK_PRIVATE,
    SETUP_TYPE_SELECTOR,
    SETUP_CREDENTIAL,
    SETUP_SECURITY_QUESTION,
    MAIN,
    SETTINGS,
    SETTINGS_RECOVERY,
    VERIFY_CURRENT_CREDENTIAL,
    CHANGE_SECURITY,
    FORGOT_PASSWORD,
}

@Composable
fun SandboxNavigation(
    securityManager: SandboxSecurityManager,
    onShowBiometricPrompt: (() -> Unit) -> Unit,
    onBackupAppList: () -> Unit,
    onRestoreAppList: () -> Unit,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentScreen by rememberSaveable {
        mutableStateOf(
            if (securityManager.isSetup()) SandboxScreen.MAIN else SandboxScreen.SETUP_TYPE_SELECTOR,
        )
    }
    var pendingUnlockDestination by rememberSaveable { mutableStateOf(SandboxScreen.MAIN) }
    var selectedSecurityType by rememberSaveable { mutableStateOf(SecurityType.PIN) }
    var pendingSecurityType by rememberSaveable { mutableStateOf<SecurityType?>(null) }
    var firstCredential by remember { mutableStateOf<Any?>(null) }
    var isConfirmStep by remember { mutableStateOf(false) }
    var isSearchExpanded by rememberSaveable { mutableStateOf(false) }

    var isPrivateUnlocked by rememberSaveable { mutableStateOf(false) }
    var isPrivateAreaExpanded by rememberSaveable { mutableStateOf(false) }
    var selectedTabIndex by rememberSaveable { mutableStateOf(0) }
    var isPickingFiles by rememberSaveable { mutableStateOf(false) }
    var lastPauseElapsedMs by rememberSaveable { mutableStateOf(0L) }

    var currentLockedAppBehavior by remember { mutableStateOf(securityManager.getLockedAppBehavior()) }
    var currentLockedAppTimeout by remember { mutableStateOf(securityManager.getLockedAppTimeout()) }
    var currentPrivateBehavior by remember { mutableStateOf(securityManager.getPrivateSectionBehavior()) }
    var currentPrivateTimeout by remember { mutableStateOf(securityManager.getPrivateSectionTimeout()) }
    var currentSecurityType by remember { mutableStateOf(securityManager.getSecurityType()) }
    var currentBiometricEnabled by remember { mutableStateOf(securityManager.isBiometricEnabled()) }
    var currentPreferBiometric by remember { mutableStateOf(securityManager.isPreferBiometric()) }
    var hasSecurityQuestion by remember { mutableStateOf(securityManager.hasSecurityQuestion()) }
    var isLauncherIconHidden by remember {
        val alias = ComponentName(context, "com.android.axion.sandbox.LauncherAlias")
        val state = try {
            context.packageManager.getComponentEnabledSetting(alias)
        } catch (_: Exception) {
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        }
        mutableStateOf(state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
    }
    var forgotPasswordReturnScreen by rememberSaveable { mutableStateOf(SandboxScreen.UNLOCK_PRIVATE) }

    val currentPrivateBehaviorState = rememberUpdatedState(currentPrivateBehavior)
    val currentPrivateTimeoutState = rememberUpdatedState(currentPrivateTimeout)

    LaunchedEffect(isPrivateUnlocked) {
        if (isPrivateUnlocked) {
            VaultAccessController.unlock()
        } else {
            VaultAccessController.lock(context)
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            val changingConfig = (context as? Activity)?.isChangingConfigurations == true
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    if (!changingConfig) {
                        lastPauseElapsedMs = SystemClock.elapsedRealtime()
                        VaultAccessController.lock(context)
                        if (
                            securityManager.isSetup() &&
                            !isPickingFiles &&
                            currentPrivateBehaviorState.value == PrivateSectionBehavior.ON_LEAVE
                        ) {
                            isPrivateUnlocked = false
                            isPrivateAreaExpanded = false
                        }
                    }
                }

                Lifecycle.Event.ON_STOP -> {
                    if (!changingConfig) {
                        VaultAccessController.lock(context)
                        if (
                            securityManager.isSetup() &&
                            !isPickingFiles &&
                            currentPrivateBehaviorState.value == PrivateSectionBehavior.ON_LEAVE
                        ) {
                            isPrivateUnlocked = false
                            isPrivateAreaExpanded = false
                        }
                    }
                }

                Lifecycle.Event.ON_RESUME -> {
                    VaultAccessController.revokeSingleFileAccess()
                    if (securityManager.isSetup()) {
                        val wasPicking = isPickingFiles
                        isPickingFiles = false
                        val behavior = currentPrivateBehaviorState.value
                        val elapsedMs = if (lastPauseElapsedMs > 0L) {
                            (SystemClock.elapsedRealtime() - lastPauseElapsedMs).coerceAtLeast(0L)
                        } else {
                            0L
                        }
                        if (!wasPicking && isPrivateUnlocked) {
                            when (behavior) {
                                PrivateSectionBehavior.ON_LEAVE -> {
                                    if (lastPauseElapsedMs > 0L) {
                                        isPrivateUnlocked = false
                                        isPrivateAreaExpanded = false
                                    }
                                }

                                PrivateSectionBehavior.TIMEOUT -> {
                                    val timeoutMs = currentPrivateTimeoutState.value.coerceAtLeast(0) * 1000L
                                    if (elapsedMs >= timeoutMs || securityManager.isTimeoutExpired()) {
                                        isPrivateUnlocked = false
                                        isPrivateAreaExpanded = false
                                    }
                                }
                            }
                        }
                        lastPauseElapsedMs = 0L

                        if (isPrivateUnlocked) {
                            VaultAccessController.unlock()
                            securityManager.setLastUnlockTime()
                        } else {
                            VaultAccessController.lock(context)
                        }
                    }
                }

                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            val changingConfig = (context as? Activity)?.isChangingConfigurations == true
            if (!changingConfig) {
                VaultAccessController.lock(context)
            }
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(currentScreen) {
        if (
            currentScreen == SandboxScreen.SETUP_CREDENTIAL ||
            currentScreen == SandboxScreen.CHANGE_SECURITY
        ) {
            if (!isConfirmStep || firstCredential == null) {
                isConfirmStep = false
                firstCredential = null
            }
        }
    }

    when (currentScreen) {
        SandboxScreen.UNLOCK_PRIVATE -> {
            val securityType = securityManager.getSecurityType()

            if (securityType == SecurityType.NONE || !securityManager.isSetup()) {
                val dest = pendingUnlockDestination
                pendingUnlockDestination = SandboxScreen.MAIN
                isPrivateUnlocked = true
                if (dest == SandboxScreen.MAIN) {
                    isPrivateAreaExpanded = true
                }
                currentScreen = dest
                return@SandboxNavigation
            }

            val onUnlockSuccess = {
                isPrivateUnlocked = true
                securityManager.setLastUnlockTime()
                if (securityManager.isSetup() && !securityManager.hasSecurityQuestion()) {
                    currentScreen = SandboxScreen.SETUP_SECURITY_QUESTION
                } else {
                    val dest = pendingUnlockDestination
                    pendingUnlockDestination = SandboxScreen.MAIN
                    if (dest == SandboxScreen.MAIN) {
                        isPrivateAreaExpanded = true
                    }
                    currentScreen = dest
                }
            }

            BackHandler {
                pendingUnlockDestination = SandboxScreen.MAIN
                currentScreen = SandboxScreen.MAIN
            }

            LaunchedEffect(Unit) {
                if (
                    currentBiometricEnabled &&
                    securityManager.isBiometricAvailable() &&
                    currentPreferBiometric
                ) {
                    onShowBiometricPrompt(onUnlockSuccess)
                }
            }

            val activeBioType = if (
                currentBiometricEnabled &&
                securityManager.isBiometricAvailable()
            ) {
                securityManager.getBiometricType()
            } else {
                SandboxSecurityManager.BiometricType.NONE
            }

            when (securityType) {
                SecurityType.PIN -> {
                    ExpressivePinScreen(
                        isSetup = false,
                        onUnlock = onUnlockSuccess,
                        onPinEntered = { pin ->
                            withContext(Dispatchers.Default) {
                                securityManager.verifyCredential(pin)
                            }
                        },
                        biometricType = activeBioType,
                        onBiometricClick = { onShowBiometricPrompt(onUnlockSuccess) },
                        onBack = {
                            pendingUnlockDestination = SandboxScreen.MAIN
                            currentScreen = SandboxScreen.MAIN
                        },
                        onForgotPassword = if (securityManager.hasSecurityQuestion()) {
                            {
                                forgotPasswordReturnScreen = SandboxScreen.UNLOCK_PRIVATE
                                currentScreen = SandboxScreen.FORGOT_PASSWORD
                            }
                        } else {
                            null
                        },
                    )
                }

                SecurityType.PASSWORD -> {
                    ExpressivePasswordScreen(
                        isSetup = false,
                        onUnlock = onUnlockSuccess,
                        onPasswordEntered = { password ->
                            withContext(Dispatchers.Default) {
                                securityManager.verifyCredential(password)
                            }
                        },
                        biometricType = activeBioType,
                        onBiometricClick = { onShowBiometricPrompt(onUnlockSuccess) },
                        onBack = {
                            pendingUnlockDestination = SandboxScreen.MAIN
                            currentScreen = SandboxScreen.MAIN
                        },
                        onForgotPassword = if (securityManager.hasSecurityQuestion()) {
                            {
                                forgotPasswordReturnScreen = SandboxScreen.UNLOCK_PRIVATE
                                currentScreen = SandboxScreen.FORGOT_PASSWORD
                            }
                        } else {
                            null
                        },
                        requestInitialFocus = !currentPreferBiometric ||
                            !currentBiometricEnabled ||
                            !securityManager.isBiometricAvailable(),
                    )
                }

                SecurityType.PATTERN -> {
                    ExpressivePatternScreen(
                        isSetup = false,
                        onUnlock = onUnlockSuccess,
                        onPatternEntered = { pattern ->
                            withContext(Dispatchers.Default) {
                                securityManager.verifyPattern(pattern)
                            }
                        },
                        biometricType = activeBioType,
                        onBiometricClick = { onShowBiometricPrompt(onUnlockSuccess) },
                        onBack = {
                            pendingUnlockDestination = SandboxScreen.MAIN
                            currentScreen = SandboxScreen.MAIN
                        },
                        onForgotPassword = if (securityManager.hasSecurityQuestion()) {
                            {
                                forgotPasswordReturnScreen = SandboxScreen.UNLOCK_PRIVATE
                                currentScreen = SandboxScreen.FORGOT_PASSWORD
                            }
                        } else {
                            null
                        },
                    )
                }

                SecurityType.NONE -> {
                    val dest = pendingUnlockDestination
                    pendingUnlockDestination = SandboxScreen.MAIN
                    isPrivateUnlocked = true
                    if (dest == SandboxScreen.MAIN) {
                        isPrivateAreaExpanded = true
                    }
                    currentScreen = dest
                }
            }
        }

        SandboxScreen.SETUP_TYPE_SELECTOR -> {
            val handleSetupBack: () -> Unit = {
                if (securityManager.isSetup()) {
                    currentScreen = SandboxScreen.MAIN
                } else {
                    (context as? Activity)?.finish()
                }
            }

            BackHandler { handleSetupBack() }

            SecuritySetupScreen(
                onSecurityTypeSelected = { type ->
                    selectedSecurityType = type
                    firstCredential = null
                    isConfirmStep = false
                    currentScreen = SandboxScreen.SETUP_CREDENTIAL
                },
                onSkip = {
                    currentScreen = SandboxScreen.MAIN
                },
                onBack = handleSetupBack,
                showSkip = securityManager.isSetup(),
            )
        }

        SandboxScreen.SETUP_CREDENTIAL -> {
            val handleBack = {
                if (isConfirmStep) {
                    isConfirmStep = false
                    firstCredential = null
                } else {
                    currentScreen = SandboxScreen.SETUP_TYPE_SELECTOR
                }
            }

            BackHandler { handleBack() }

            when (selectedSecurityType) {
                SecurityType.PIN -> {
                    ExpressivePinScreen(
                        isSetup = true,
                        onUnlock = {
                            if (!isConfirmStep) {
                                isConfirmStep = true
                            } else {
                                val pin = firstCredential as? String
                                if (pin == null) {
                                    isConfirmStep = false
                                    return@ExpressivePinScreen
                                }
                                scope.launch {
                                    val saved = withContext(Dispatchers.Default) {
                                        securityManager.setPin(pin)
                                    }
                                    if (saved) {
                                        firstCredential = null
                                        isConfirmStep = false
                                        currentSecurityType = SecurityType.PIN
                                        currentScreen = SandboxScreen.SETUP_SECURITY_QUESTION
                                    }
                                }
                            }
                        },
                        onPinEntered = { pin ->
                            if (!isConfirmStep) {
                                firstCredential = pin
                                true
                            } else {
                                pin == (firstCredential as? String)
                            }
                        },
                        confirmPin = if (isConfirmStep) firstCredential as? String else null,
                        onBack = handleBack,
                    )
                }

                SecurityType.PASSWORD -> {
                    ExpressivePasswordScreen(
                        isSetup = true,
                        onUnlock = {
                            if (!isConfirmStep) {
                                isConfirmStep = true
                            } else {
                                val password = firstCredential as? String
                                if (password == null) {
                                    isConfirmStep = false
                                    return@ExpressivePasswordScreen
                                }
                                scope.launch {
                                    val saved = withContext(Dispatchers.Default) {
                                        securityManager.setPassword(password)
                                    }
                                    if (saved) {
                                        firstCredential = null
                                        isConfirmStep = false
                                        currentSecurityType = SecurityType.PASSWORD
                                        currentScreen = SandboxScreen.SETUP_SECURITY_QUESTION
                                    }
                                }
                            }
                        },
                        onPasswordEntered = { password ->
                            if (!isConfirmStep) {
                                firstCredential = password
                                true
                            } else {
                                password == (firstCredential as? String)
                            }
                        },
                        confirmPassword = if (isConfirmStep) firstCredential as? String else null,
                        onBack = handleBack,
                    )
                }

                SecurityType.PATTERN -> {
                    ExpressivePatternScreen(
                        isSetup = true,
                        onUnlock = {
                            if (!isConfirmStep) {
                                isConfirmStep = true
                            } else {
                                @Suppress("UNCHECKED_CAST")
                                val pattern = firstCredential as? List<Int>
                                if (pattern == null) {
                                    isConfirmStep = false
                                    return@ExpressivePatternScreen
                                }
                                scope.launch {
                                    val saved = withContext(Dispatchers.Default) {
                                        securityManager.setPattern(pattern)
                                    }
                                    if (saved) {
                                        firstCredential = null
                                        isConfirmStep = false
                                        currentSecurityType = SecurityType.PATTERN
                                        currentScreen = SandboxScreen.SETUP_SECURITY_QUESTION
                                    }
                                }
                            }
                        },
                        onPatternEntered = { pattern ->
                            if (!isConfirmStep) {
                                firstCredential = pattern
                                true
                            } else {
                                @Suppress("UNCHECKED_CAST")
                                pattern == (firstCredential as? List<Int>)
                            }
                        },
                        confirmPattern = if (isConfirmStep) {
                            @Suppress("UNCHECKED_CAST")
                            firstCredential as? List<Int>
                        } else {
                            null
                        },
                        onBack = handleBack,
                    )
                }

                SecurityType.NONE -> {
                    currentScreen = SandboxScreen.MAIN
                }
            }
        }

        SandboxScreen.MAIN -> {
            BackHandler(enabled = isSearchExpanded) {
                isSearchExpanded = false
            }

            SandboxApp(
                onSettingsClick = {
                    if (securityManager.isSetup() && !isPrivateUnlocked) {
                        pendingUnlockDestination = SandboxScreen.SETTINGS
                        currentScreen = SandboxScreen.UNLOCK_PRIVATE
                    } else {
                        currentScreen = SandboxScreen.SETTINGS
                    }
                },
                isSearchExpanded = isSearchExpanded,
                onSearchExpandedChange = { expanded -> isSearchExpanded = expanded },
                isPrivateUnlocked = isPrivateUnlocked,
                onUnlockRequest = {
                    pendingUnlockDestination = SandboxScreen.MAIN
                    currentScreen = SandboxScreen.UNLOCK_PRIVATE
                },
                isPrivateAreaExpanded = isPrivateAreaExpanded,
                onPrivateAreaExpandChange = { expanded ->
                    isPrivateAreaExpanded = expanded
                },
                isSecuritySetup = securityManager.isSetup(),
                onSetupSecurity = {
                    currentScreen = SandboxScreen.SETUP_TYPE_SELECTOR
                },
                selectedTabIndex = selectedTabIndex,
                onTabIndexChange = { index -> selectedTabIndex = index },
                isPickingFiles = isPickingFiles,
                onPickingFilesChange = { picking -> isPickingFiles = picking },
            )
        }

        SandboxScreen.SETTINGS -> {
            if (securityManager.isSetup() && !isPrivateUnlocked) {
                LaunchedEffect(Unit) {
                    pendingUnlockDestination = SandboxScreen.SETTINGS
                    currentScreen = SandboxScreen.UNLOCK_PRIVATE
                }
                return@SandboxNavigation
            }

            BackHandler {
                currentScreen = SandboxScreen.MAIN
            }

            SettingsScreen(
                currentSecurityType = currentSecurityType,
                currentLockedAppBehavior = currentLockedAppBehavior,
                currentLockedAppTimeout = currentLockedAppTimeout,
                currentPrivateBehavior = currentPrivateBehavior,
                currentPrivateTimeout = currentPrivateTimeout,
                isBiometricAvailable = securityManager.isBiometricAvailable(),
                isBiometricEnabled = currentBiometricEnabled,
                isPreferBiometric = currentPreferBiometric,
                isLauncherIconHidden = isLauncherIconHidden,
                onBackClick = { currentScreen = SandboxScreen.MAIN },
                onChangeSecurityType = { type ->
                    if (securityManager.isSetup()) {
                        pendingSecurityType = type
                        currentScreen = SandboxScreen.VERIFY_CURRENT_CREDENTIAL
                    } else {
                        selectedSecurityType = type
                        firstCredential = null
                        isConfirmStep = false
                        currentScreen = SandboxScreen.CHANGE_SECURITY
                    }
                },
                onChangeLockedAppBehavior = { behavior ->
                    securityManager.setLockedAppBehavior(behavior)
                    currentLockedAppBehavior = behavior
                },
                onChangeLockedAppTimeout = { timeout ->
                    securityManager.setLockedAppTimeout(timeout)
                    currentLockedAppTimeout = timeout
                },
                onChangePrivateBehavior = { behavior ->
                    securityManager.setPrivateSectionBehavior(behavior)
                    currentPrivateBehavior = behavior
                    if (behavior == PrivateSectionBehavior.TIMEOUT) {
                        securityManager.setLastUnlockTime()
                    }
                },
                onChangePrivateTimeout = { timeout ->
                    securityManager.setPrivateSectionTimeout(timeout)
                    currentPrivateTimeout = timeout
                },
                onChangeBiometricEnabled = { enabled ->
                    securityManager.setBiometricEnabled(enabled)
                    currentBiometricEnabled = enabled
                    if (!enabled) {
                        currentPreferBiometric = false
                    }
                },
                onChangePreferBiometric = { preferred ->
                    securityManager.setPreferBiometric(preferred)
                    currentPreferBiometric = preferred
                },
                onChangeLauncherIconHidden = { hidden ->
                    val alias = ComponentName(context, "com.android.axion.sandbox.LauncherAlias")
                    val newState = if (hidden) {
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                    } else {
                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    }
                    try {
                        context.packageManager.setComponentEnabledSetting(
                            alias,
                            newState,
                            PackageManager.DONT_KILL_APP,
                        )
                        isLauncherIconHidden = hidden
                    } catch (e: Exception) {
                        Log.e("MainActivity", "Failed updating Sandbox launcher visibility", e)
                    }
                },
                hasSecurityQuestion = hasSecurityQuestion,
                onSetupRecovery = {
                    currentScreen = SandboxScreen.SETTINGS_RECOVERY
                },
                onForgotPassword = {
                    forgotPasswordReturnScreen = SandboxScreen.SETTINGS
                    currentScreen = SandboxScreen.FORGOT_PASSWORD
                },
                onBackupAppList = {
                    if (!securityManager.isSetup() || isPrivateUnlocked) {
                        isPickingFiles = true
                        onBackupAppList()
                    }
                },
                onRestoreAppList = {
                    if (!securityManager.isSetup() || isPrivateUnlocked) {
                        isPickingFiles = true
                        onRestoreAppList()
                    }
                },
            )
        }

        SandboxScreen.VERIFY_CURRENT_CREDENTIAL -> {
            val securityType = securityManager.getSecurityType()

            val onVerified = {
                selectedSecurityType = pendingSecurityType ?: SecurityType.PIN
                pendingSecurityType = null
                firstCredential = null
                isConfirmStep = false
                currentScreen = SandboxScreen.CHANGE_SECURITY
            }

            BackHandler {
                pendingSecurityType = null
                currentScreen = SandboxScreen.SETTINGS
            }

            val activeBioType = if (
                currentBiometricEnabled &&
                securityManager.isBiometricAvailable()
            ) {
                securityManager.getBiometricType()
            } else {
                SandboxSecurityManager.BiometricType.NONE
            }

            when (securityType) {
                SecurityType.PIN -> {
                    ExpressivePinScreen(
                        isSetup = false,
                        promptText = null,
                        onUnlock = onVerified,
                        onPinEntered = { pin ->
                            withContext(Dispatchers.Default) {
                                securityManager.verifyCredential(pin)
                            }
                        },
                        biometricType = activeBioType,
                        onBiometricClick = { onShowBiometricPrompt(onVerified) },
                        onBack = {
                            pendingSecurityType = null
                            currentScreen = SandboxScreen.SETTINGS
                        },
                    )
                }

                SecurityType.PASSWORD -> {
                    ExpressivePasswordScreen(
                        isSetup = false,
                        promptText = null,
                        onUnlock = onVerified,
                        onPasswordEntered = { password ->
                            withContext(Dispatchers.Default) {
                                securityManager.verifyCredential(password)
                            }
                        },
                        biometricType = activeBioType,
                        onBiometricClick = { onShowBiometricPrompt(onVerified) },
                        onBack = {
                            pendingSecurityType = null
                            currentScreen = SandboxScreen.SETTINGS
                        },
                    )
                }

                SecurityType.PATTERN -> {
                    ExpressivePatternScreen(
                        isSetup = false,
                        promptText = null,
                        onUnlock = onVerified,
                        onPatternEntered = { pattern ->
                            withContext(Dispatchers.Default) {
                                securityManager.verifyPattern(pattern)
                            }
                        },
                        biometricType = activeBioType,
                        onBiometricClick = { onShowBiometricPrompt(onVerified) },
                        onBack = {
                            pendingSecurityType = null
                            currentScreen = SandboxScreen.SETTINGS
                        },
                    )
                }

                SecurityType.NONE -> {
                    selectedSecurityType = pendingSecurityType ?: SecurityType.PIN
                    pendingSecurityType = null
                    firstCredential = null
                    isConfirmStep = false
                    currentScreen = SandboxScreen.CHANGE_SECURITY
                }
            }
        }

        SandboxScreen.CHANGE_SECURITY -> {
            if (securityManager.isSetup() && !isPrivateUnlocked) {
                LaunchedEffect(Unit) {
                    pendingUnlockDestination = SandboxScreen.SETTINGS
                    currentScreen = SandboxScreen.UNLOCK_PRIVATE
                }
                return@SandboxNavigation
            }

            val handleBack = {
                if (isConfirmStep) {
                    isConfirmStep = false
                    firstCredential = null
                } else {
                    currentScreen = SandboxScreen.SETTINGS
                }
            }

            BackHandler { handleBack() }

            when (selectedSecurityType) {
                SecurityType.PIN -> {
                    ExpressivePinScreen(
                        isSetup = true,
                        onUnlock = {
                            if (!isConfirmStep) {
                                isConfirmStep = true
                            } else {
                                val pin = firstCredential as? String
                                if (pin == null) {
                                    isConfirmStep = false
                                    return@ExpressivePinScreen
                                }
                                scope.launch {
                                    val saved = withContext(Dispatchers.Default) {
                                        securityManager.setPin(pin)
                                    }
                                    if (saved) {
                                        firstCredential = null
                                        isConfirmStep = false
                                        currentSecurityType = SecurityType.PIN
                                        currentScreen = SandboxScreen.SETTINGS
                                    }
                                }
                            }
                        },
                        onPinEntered = { pin ->
                            if (!isConfirmStep) {
                                firstCredential = pin
                                true
                            } else {
                                pin == (firstCredential as? String)
                            }
                        },
                        confirmPin = if (isConfirmStep) firstCredential as? String else null,
                        onBack = handleBack,
                    )
                }

                SecurityType.PASSWORD -> {
                    ExpressivePasswordScreen(
                        isSetup = true,
                        onUnlock = {
                            if (!isConfirmStep) {
                                isConfirmStep = true
                            } else {
                                val password = firstCredential as? String
                                if (password == null) {
                                    isConfirmStep = false
                                    return@ExpressivePasswordScreen
                                }
                                scope.launch {
                                    val saved = withContext(Dispatchers.Default) {
                                        securityManager.setPassword(password)
                                    }
                                    if (saved) {
                                        firstCredential = null
                                        isConfirmStep = false
                                        currentSecurityType = SecurityType.PASSWORD
                                        currentScreen = SandboxScreen.SETTINGS
                                    }
                                }
                            }
                        },
                        onPasswordEntered = { password ->
                            if (!isConfirmStep) {
                                firstCredential = password
                                true
                            } else {
                                password == (firstCredential as? String)
                            }
                        },
                        confirmPassword = if (isConfirmStep) firstCredential as? String else null,
                        onBack = handleBack,
                    )
                }

                SecurityType.PATTERN -> {
                    ExpressivePatternScreen(
                        isSetup = true,
                        onUnlock = {
                            if (!isConfirmStep) {
                                isConfirmStep = true
                            } else {
                                @Suppress("UNCHECKED_CAST")
                                val pattern = firstCredential as? List<Int>
                                if (pattern == null) {
                                    isConfirmStep = false
                                    return@ExpressivePatternScreen
                                }
                                scope.launch {
                                    val saved = withContext(Dispatchers.Default) {
                                        securityManager.setPattern(pattern)
                                    }
                                    if (saved) {
                                        firstCredential = null
                                        isConfirmStep = false
                                        currentSecurityType = SecurityType.PATTERN
                                        currentScreen = SandboxScreen.SETTINGS
                                    }
                                }
                            }
                        },
                        onPatternEntered = { pattern ->
                            if (!isConfirmStep) {
                                firstCredential = pattern
                                true
                            } else {
                                @Suppress("UNCHECKED_CAST")
                                pattern == (firstCredential as? List<Int>)
                            }
                        },
                        confirmPattern = if (isConfirmStep) {
                            @Suppress("UNCHECKED_CAST")
                            firstCredential as? List<Int>
                        } else {
                            null
                        },
                        onBack = handleBack,
                    )
                }

                SecurityType.NONE -> {
                    currentScreen = SandboxScreen.SETTINGS
                }
            }
        }

        SandboxScreen.SETUP_SECURITY_QUESTION -> {
            val finishQuestionSetup = {
                val dest = pendingUnlockDestination
                pendingUnlockDestination = SandboxScreen.MAIN
                isPrivateUnlocked = true
                if (dest == SandboxScreen.MAIN) {
                    isPrivateAreaExpanded = true
                }
                securityManager.setLastUnlockTime()
                currentScreen = dest
            }
            SecurityQuestionSetupScreen(
                onComplete = { question, answer ->
                    scope.launch {
                        withContext(Dispatchers.Default) {
                            securityManager.setSecurityQuestion(question, answer)
                        }
                        hasSecurityQuestion = true
                        finishQuestionSetup()
                    }
                },
                onBack = finishQuestionSetup,
            )
        }

        SandboxScreen.SETTINGS_RECOVERY -> {
            if (securityManager.isSetup() && !isPrivateUnlocked) {
                LaunchedEffect(Unit) {
                    pendingUnlockDestination = SandboxScreen.SETTINGS
                    currentScreen = SandboxScreen.UNLOCK_PRIVATE
                }
                return@SandboxNavigation
            }

            BackHandler {
                currentScreen = SandboxScreen.SETTINGS
            }

            SecurityQuestionSetupScreen(
                onComplete = { question, answer ->
                    scope.launch {
                        withContext(Dispatchers.Default) {
                            securityManager.setSecurityQuestion(question, answer)
                        }
                        hasSecurityQuestion = true
                        currentScreen = SandboxScreen.SETTINGS
                    }
                },
                onBack = {
                    currentScreen = SandboxScreen.SETTINGS
                },
            )
        }

        SandboxScreen.FORGOT_PASSWORD -> {
            val securityQuestion = securityManager.getSecurityQuestion()

            if (securityQuestion == null) {
                currentScreen = SandboxScreen.UNLOCK_PRIVATE
                return@SandboxNavigation
            }

            BackHandler {
                currentScreen = forgotPasswordReturnScreen
            }

            ForgotPasswordScreen(
                securityQuestion = securityQuestion,
                onAnswerSubmit = { answer ->
                    withContext(Dispatchers.Default) {
                        securityManager.verifySecurityAnswer(answer)
                    }
                },
                onSuccess = {
                    securityManager.clearCredentials()
                    currentSecurityType = SecurityType.NONE
                    currentBiometricEnabled = false
                    currentPreferBiometric = false
                    hasSecurityQuestion = false
                    isPrivateUnlocked = true
                    isPrivateAreaExpanded = true
                    currentScreen = SandboxScreen.SETUP_TYPE_SELECTOR
                },
                onBack = {
                    currentScreen = forgotPasswordReturnScreen
                },
            )
        }
    }
}
