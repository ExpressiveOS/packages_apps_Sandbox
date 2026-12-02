/*
 * Copyright (C) 2025-2026 ExpressiveOS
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

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package com.android.axion.sandbox.ui

import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.Pattern
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.android.axion.compose.expressive.ExpressiveBlurSurface
import com.android.axion.compose.expressive.ExpressiveMorphButton
import com.android.axion.compose.expressive.ExpressiveMorphContainer
import com.android.axion.compose.expressive.ExpressivePolygons
import com.android.axion.compose.expressive.ExpressiveShapePreset
import com.android.axion.compose.expressive.MorphPolygonShape
import com.android.axion.compose.expressive.rememberExpressiveHaptics
import com.android.axion.compose.expressive.rememberExpressiveMorph
import com.android.axion.compose.expressive.rememberExpressiveReducedMotion
import com.android.axion.compose.preferences.PreferenceTokens
import com.android.axion.compose.scaffold.ExpressiveBackButton
import com.android.axion.compose.theme.withTabularNums
import com.android.axion.sandbox.R
import com.android.axion.sandbox.security.SandboxSecurityManager.BiometricType
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
private fun AuthShell(
    title: String,
    subtitle: String,
    isError: Boolean,
    icon: ImageVector,
    frostedSheet: Boolean,
    onBack: (() -> Unit)?,
    onForgotPassword: (() -> Unit)?,
    shakeTranslation: Float = 0f,
    content: @Composable () -> Unit,
) {
    val headerSection: @Composable () -> Unit = {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ExpressiveMorphContainer(
                active = false,
                inactivePreset = ExpressiveShapePreset.COOKIE_7,
                activePreset = ExpressiveShapePreset.COOKIE_7,
                containerColor = if (isError) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                },
                contentColor = if (isError) {
                    MaterialTheme.colorScheme.onErrorContainer
                } else {
                    MaterialTheme.colorScheme.onPrimaryContainer
                },
                modifier = Modifier.size(72.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(34.dp),
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer { translationX = shakeTranslation },
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMediumEmphasized,
                    color = if (isError) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 20.dp)
                        .semantics {
                            if (isError) liveRegion = LiveRegionMode.Assertive
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (subtitle.isNotEmpty()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isError) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }

    val forgotAction: @Composable () -> Unit = {
        if (onForgotPassword != null) {
            Spacer(modifier = Modifier.height(16.dp))
            TextButton(
                onClick = onForgotPassword,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Text(
                    text = stringResource(R.string.action_forgot_password),
                    style = MaterialTheme.typography.labelLargeEmphasized,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (frostedSheet) {
                    Modifier
                } else {
                    Modifier.background(MaterialTheme.colorScheme.surface)
                },
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .displayCutoutPadding()
            .imePadding(),
    ) {
        val isCompactLandscape = maxWidth > maxHeight && maxWidth >= 640.dp

        val body: @Composable () -> Unit = {
            if (isCompactLandscape) {
                Row(
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        headerSection()
                        forgotAction()
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        content()
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .widthIn(max = 420.dp)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    headerSection()
                    Spacer(modifier = Modifier.height(24.dp))
                    content()
                    forgotAction()
                }
            }
        }

        if (onBack != null) {
            ExpressiveBackButton(
                onClick = onBack,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 16.dp, top = 8.dp),
            )
        }

        if (frostedSheet) {
            ExpressiveBlurSurface(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 16.dp, vertical = 24.dp)
                    .widthIn(max = if (isCompactLandscape) 780.dp else 440.dp)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(PreferenceTokens.CornerRadiusSheet),
                tintColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentAlignment = Alignment.Center,
            ) {
                body()
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = if (onBack != null) 48.dp else 0.dp),
                contentAlignment = Alignment.Center,
            ) {
                body()
            }
        }
    }
}

@Composable
fun ExpressivePinScreen(
    isSetup: Boolean = false,
    promptText: String? = null,
    onUnlock: () -> Unit,
    onPinEntered: suspend (String) -> Boolean,
    confirmPin: String? = null,
    onBack: (() -> Unit)? = null,
    biometricType: BiometricType = BiometricType.NONE,
    onBiometricClick: () -> Unit = {},
    onForgotPassword: (() -> Unit)? = null,
    frostedSheet: Boolean = false,
) {
    val reducedMotion = rememberExpressiveReducedMotion()
    val haptics = rememberExpressiveHaptics()
    var enteredPin by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    var isVerifying by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }

    val errorMismatch = stringResource(R.string.pin_error_mismatch)
    val errorIncorrect = stringResource(R.string.pin_error_incorrect)

    LaunchedEffect(confirmPin) {
        enteredPin = ""
        isError = false
    }

    val shakeProgress by animateFloatAsState(
        targetValue = if (isError && !reducedMotion) 1f else 0f,
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            MaterialTheme.motionScheme.fastSpatialSpec()
        },
        label = "SandboxPinShake",
    )
    val shakeTranslation = if (isError && !reducedMotion) {
        sin(shakeProgress * 4f * PI.toFloat()) * 18f
    } else {
        0f
    }

    LaunchedEffect(enteredPin) {
        if (enteredPin.length == 4) {
            isVerifying = true
            try {
                if (!reducedMotion) delay(90)
                if (onPinEntered(enteredPin)) {
                    haptics.performConfirm()
                    enteredPin = ""
                    onUnlock()
                } else {
                    haptics.performBoundaryBump()
                    errorMessage = if (isSetup && confirmPin != null) errorMismatch else errorIncorrect
                    isError = true
                    delay(if (reducedMotion) 120L else 380L)
                    isError = false
                    enteredPin = ""
                }
            } finally {
                isVerifying = false
            }
        }
    }

    val titleText = when {
        !isSetup -> stringResource(R.string.pin_title_enter)
        confirmPin == null -> stringResource(R.string.pin_title_create)
        else -> stringResource(R.string.pin_title_confirm)
    }
    val subtitleText = when {
        isError -> errorMessage
        promptText != null -> promptText
        !isSetup -> stringResource(R.string.pin_prompt_unlock)
        confirmPin == null -> stringResource(R.string.pin_prompt_create)
        else -> stringResource(R.string.pin_prompt_confirm)
    }
    val pinDotsDesc = stringResource(R.string.pin_dots_content_description, enteredPin.length, 4)

    AuthShell(
        title = titleText,
        subtitle = subtitleText,
        isError = isError,
        icon = if (isSetup) Icons.Rounded.Pin else Icons.Rounded.Lock,
        frostedSheet = frostedSheet,
        onBack = onBack,
        onForgotPassword = if (!isSetup) onForgotPassword else null,
        shakeTranslation = shakeTranslation,
    ) {
        val dotMorph = rememberExpressiveMorph(
            start = ExpressivePolygons.Squircle,
            end = ExpressivePolygons.Cookie7,
        )

        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            val keySpacing = if (maxWidth < 268.dp) 10.dp else 18.dp
            val keySize = ((maxWidth - keySpacing * 2) / 3f).coerceIn(48.dp, 72.dp)

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    modifier = Modifier
                        .graphicsLayer { translationX = shakeTranslation }
                        .padding(bottom = 24.dp)
                        .semantics { contentDescription = pinDotsDesc },
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(4) { index ->
                        val filled = index < enteredPin.length
                        val progress by animateFloatAsState(
                            targetValue = if (filled) 1f else 0f,
                            animationSpec = if (reducedMotion) {
                                snap()
                            } else {
                                MaterialTheme.motionScheme.fastSpatialSpec()
                            },
                            label = "SandboxPinDot_$index",
                        )
                        val dotColor by animateColorAsState(
                            targetValue = when {
                                isError -> MaterialTheme.colorScheme.error
                                filled -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.outlineVariant
                            },
                            animationSpec = if (reducedMotion) {
                                snap()
                            } else {
                                MaterialTheme.motionScheme.fastEffectsSpec()
                            },
                            label = "SandboxPinDotColor_$index",
                        )
                        val dotShape = remember(dotMorph, progress) {
                            MorphPolygonShape(morph = dotMorph, progress = progress)
                        }
                        Box(
                            modifier = Modifier.size(24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(if (filled) 22.dp else 14.dp)
                                    .clip(dotShape)
                                    .background(dotColor),
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    listOf(
                        listOf("1", "2", "3"),
                        listOf("4", "5", "6"),
                        listOf("7", "8", "9"),
                    ).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(keySpacing)) {
                            row.forEach { digit ->
                                ExpressivePinKey(
                                    digit = digit,
                                    keySize = keySize,
                                    onClick = {
                                        if (enteredPin.length < 4 && !isError && !isVerifying) {
                                            haptics.performStepTick()
                                            enteredPin += digit
                                        }
                                    },
                                )
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(keySpacing),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!isSetup && biometricType != BiometricType.NONE) {
                            ExpressiveMorphContainer(
                                active = false,
                                inactivePreset = ExpressiveShapePreset.SQUIRCLE,
                                activePreset = ExpressiveShapePreset.PILL,
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                onClick = onBiometricClick,
                                modifier = Modifier.size(keySize),
                            ) {
                                Icon(
                                    imageVector = if (biometricType == BiometricType.FACE) {
                                        Icons.Rounded.Face
                                    } else {
                                        Icons.Rounded.Fingerprint
                                    },
                                    contentDescription = stringResource(R.string.action_biometric_unlock),
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.size(keySize))
                        }

                        ExpressivePinKey(
                            digit = "0",
                            keySize = keySize,
                            onClick = {
                                if (enteredPin.length < 4 && !isError && !isVerifying) {
                                    haptics.performStepTick()
                                    enteredPin += "0"
                                }
                            },
                        )

                        ExpressiveMorphContainer(
                            active = false,
                            inactivePreset = ExpressiveShapePreset.SQUIRCLE,
                            activePreset = ExpressiveShapePreset.PILL,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            hapticOnClick = false,
                            onClick = {
                                if (enteredPin.isNotEmpty() && !isError && !isVerifying) {
                                    haptics.performStepTick()
                                    enteredPin = enteredPin.dropLast(1)
                                }
                            },
                            modifier = Modifier.size(keySize),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Backspace,
                                contentDescription = stringResource(R.string.action_backspace),
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpressivePinKey(
    digit: String,
    keySize: Dp,
    onClick: () -> Unit,
) {
    ExpressiveMorphContainer(
        active = false,
        inactivePreset = ExpressiveShapePreset.SQUIRCLE,
        activePreset = ExpressiveShapePreset.PILL,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        hapticOnClick = false,
        onClick = onClick,
        modifier = Modifier.size(keySize),
    ) {
        Text(
            text = digit,
            style = MaterialTheme.typography.headlineMediumEmphasized.withTabularNums(),
        )
    }
}

@Composable
fun ExpressivePasswordScreen(
    isSetup: Boolean = false,
    promptText: String? = null,
    onUnlock: () -> Unit,
    onPasswordEntered: suspend (String) -> Boolean,
    confirmPassword: String? = null,
    onBack: (() -> Unit)? = null,
    biometricType: BiometricType = BiometricType.NONE,
    onBiometricClick: () -> Unit = {},
    onForgotPassword: (() -> Unit)? = null,
    requestInitialFocus: Boolean = true,
    frostedSheet: Boolean = false,
) {
    val reducedMotion = rememberExpressiveReducedMotion()
    val haptics = rememberExpressiveHaptics()
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }

    var password by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var isError by remember { mutableStateOf(false) }
    var isVerifying by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }

    val errorMismatch = stringResource(R.string.password_error_mismatch)
    val errorIncorrect = stringResource(R.string.password_error_incorrect)

    LaunchedEffect(confirmPassword) {
        password = ""
        isError = false
    }

    LaunchedEffect(requestInitialFocus) {
        if (requestInitialFocus) {
            focusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    val shakeProgress by animateFloatAsState(
        targetValue = if (isError && !reducedMotion) 1f else 0f,
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            MaterialTheme.motionScheme.fastSpatialSpec()
        },
        label = "SandboxPasswordShake",
    )
    val shakeTranslation = if (isError && !reducedMotion) {
        sin(shakeProgress * 4f * PI.toFloat()) * 16f
    } else {
        0f
    }

    val submit: () -> Unit = {
        if (password.length >= 4 && !isVerifying) {
            val candidate = password
            isVerifying = true
            scope.launch {
                try {
                    if (onPasswordEntered(candidate)) {
                        haptics.performConfirm()
                        password = ""
                        onUnlock()
                    } else {
                        haptics.performBoundaryBump()
                        errorMessage = if (isSetup && confirmPassword != null) errorMismatch else errorIncorrect
                        isError = true
                    }
                } finally {
                    isVerifying = false
                }
            }
        }
    }

    val titleText = when {
        !isSetup -> stringResource(R.string.password_title_enter)
        confirmPassword == null -> stringResource(R.string.password_title_create)
        else -> stringResource(R.string.password_title_confirm)
    }
    val subtitleText = when {
        isError -> errorMessage
        promptText != null -> promptText
        !isSetup -> stringResource(R.string.password_prompt_unlock)
        confirmPassword == null -> stringResource(R.string.password_prompt_create)
        else -> stringResource(R.string.password_prompt_confirm)
    }

    AuthShell(
        title = titleText,
        subtitle = subtitleText,
        isError = isError,
        icon = if (isSetup) Icons.Rounded.Password else Icons.Rounded.Lock,
        frostedSheet = frostedSheet,
        onBack = onBack,
        onForgotPassword = if (!isSetup) onForgotPassword else null,
        shakeTranslation = shakeTranslation,
    ) {
        OutlinedTextField(
            value = password,
            onValueChange = {
                password = it
                if (isError) isError = false
            },
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .graphicsLayer { translationX = shakeTranslation },
            label = { Text(stringResource(R.string.password_label)) },
            placeholder = { Text(stringResource(R.string.password_placeholder)) },
            singleLine = true,
            enabled = !isVerifying,
            isError = isError,
            shape = CircleShape,
            visualTransformation = if (visible) {
                VisualTransformation.None
            } else {
                PasswordVisualTransformation()
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            trailingIcon = {
                IconButton(
                    onClick = {
                        haptics.performStepTick()
                        visible = !visible
                    },
                ) {
                    Icon(
                        imageVector = if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = stringResource(
                            if (visible) R.string.action_hide_password else R.string.action_show_password,
                        ),
                    )
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        )

        Spacer(modifier = Modifier.height(20.dp))

        val ctaLabel = when {
            !isSetup -> stringResource(R.string.action_continue)
            confirmPassword == null -> stringResource(R.string.action_continue)
            else -> stringResource(R.string.action_set_password)
        }

        ExpressiveMorphButton(
            onClick = submit,
            enabled = password.length >= 4 && !isVerifying,
            selected = true,
            restingPreset = ExpressiveShapePreset.PILL,
            pressedPreset = ExpressiveShapePreset.SQUIRCLE,
            selectedPreset = ExpressiveShapePreset.PILL,
            hapticOnClick = false,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp),
        ) {
            Text(text = ctaLabel)
        }

        if (!isSetup && biometricType != BiometricType.NONE) {
            Spacer(modifier = Modifier.height(14.dp))
            ExpressiveMorphButton(
                onClick = onBiometricClick,
                selected = false,
                restingPreset = ExpressiveShapePreset.PILL,
                pressedPreset = ExpressiveShapePreset.SQUIRCLE,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                leadingIcon = {
                    Icon(
                        imageVector = if (biometricType == BiometricType.FACE) {
                            Icons.Rounded.Face
                        } else {
                            Icons.Rounded.Fingerprint
                        },
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                },
            ) {
                Text(text = stringResource(R.string.action_biometric_unlock))
            }
        }
    }
}

@Composable
fun ExpressivePatternScreen(
    isSetup: Boolean = false,
    promptText: String? = null,
    onUnlock: () -> Unit,
    onPatternEntered: suspend (List<Int>) -> Boolean,
    confirmPattern: List<Int>? = null,
    onBack: (() -> Unit)? = null,
    biometricType: BiometricType = BiometricType.NONE,
    onBiometricClick: () -> Unit = {},
    onForgotPassword: (() -> Unit)? = null,
    frostedSheet: Boolean = false,
) {
    val context = LocalContext.current
    val reducedMotion = rememberExpressiveReducedMotion()
    val haptics = rememberExpressiveHaptics()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    var selectedDots by remember { mutableStateOf<List<Int>>(emptyList()) }
    var currentTouch by remember { mutableStateOf<Offset?>(null) }
    var padSize by remember { mutableStateOf(IntSize.Zero) }
    var isError by remember { mutableStateOf(false) }
    var isVerifying by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }

    val accessibilityManager = remember(context) {
        context.getSystemService(AccessibilityManager::class.java)
    }
    var touchExplorationEnabled by remember {
        mutableStateOf(accessibilityManager?.isTouchExplorationEnabled == true)
    }
    DisposableEffect(accessibilityManager) {
        val listener = AccessibilityManager.TouchExplorationStateChangeListener { enabled ->
            touchExplorationEnabled = enabled
        }
        accessibilityManager?.addTouchExplorationStateChangeListener(listener)
        onDispose {
            accessibilityManager?.removeTouchExplorationStateChangeListener(listener)
        }
    }

    val dotPositions = remember(padSize) {
        computeSandboxPatternDotPositions(padSize)
    }

    val errorMismatch = stringResource(R.string.pattern_error_mismatch)
    val errorIncorrect = stringResource(R.string.pattern_error_incorrect)
    val errorTooShort = stringResource(R.string.pattern_error_too_short)
    val patternHint = stringResource(R.string.pattern_accessibility_hint)

    LaunchedEffect(confirmPattern) {
        selectedDots = emptyList()
        isError = false
    }

    LaunchedEffect(isError, reducedMotion) {
        if (isError) {
            delay(if (reducedMotion) 250L else 1200L)
            isError = false
            selectedDots = emptyList()
        }
    }

    fun appendPatternDot(hit: Int) {
        if (selectedDots.contains(hit)) return
        val next = ArrayList<Int>(selectedDots.size + 2)
        next.addAll(selectedDots)
        if (selectedDots.isNotEmpty()) {
            val mid = interpolateSandboxPatternMidpoint(selectedDots.last(), hit)
            if (mid != null && !next.contains(mid)) {
                next.add(mid)
            }
        }
        next.add(hit)
        selectedDots = next
        haptics.performStepTick()
    }

    fun submitPattern(pattern: List<Int>) {
        if (isVerifying || pattern.isEmpty()) return
        if (pattern.size < 4) {
            haptics.performBoundaryBump()
            errorMessage = errorTooShort
            isError = true
            return
        }
        isVerifying = true
        scope.launch {
            try {
                if (onPatternEntered(pattern)) {
                    haptics.performConfirm()
                    selectedDots = emptyList()
                    onUnlock()
                } else {
                    haptics.performBoundaryBump()
                    errorMessage = if (isSetup && confirmPattern != null) {
                        errorMismatch
                    } else {
                        errorIncorrect
                    }
                    isError = true
                }
            } finally {
                isVerifying = false
            }
        }
    }

    val shakeProgress by animateFloatAsState(
        targetValue = if (isError && !reducedMotion) 1f else 0f,
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            MaterialTheme.motionScheme.fastSpatialSpec()
        },
        label = "SandboxPatternShake",
    )
    val shakeTranslation = if (isError && !reducedMotion) {
        sin(shakeProgress * 4f * PI.toFloat()) * 16f
    } else {
        0f
    }

    val dotRadius = with(density) { 10.dp.toPx() }
    val touchRadius = with(density) { 38.dp.toPx() }
    val primaryColor = MaterialTheme.colorScheme.primary
    val errorColor = MaterialTheme.colorScheme.error
    val inactiveColor = MaterialTheme.colorScheme.outlineVariant

    val titleText = when {
        !isSetup -> stringResource(R.string.pattern_title_enter)
        confirmPattern == null -> stringResource(R.string.pattern_title_create)
        else -> stringResource(R.string.pattern_title_confirm)
    }
    val subtitleText = when {
        isError -> errorMessage
        promptText != null -> promptText
        !isSetup -> stringResource(R.string.pattern_prompt_unlock)
        confirmPattern == null -> stringResource(R.string.pattern_prompt_create)
        else -> stringResource(R.string.pattern_prompt_confirm)
    }

    AuthShell(
        title = titleText,
        subtitle = subtitleText,
        isError = isError,
        icon = if (isSetup) Icons.Rounded.Pattern else Icons.Rounded.Lock,
        frostedSheet = frostedSheet,
        onBack = onBack,
        onForgotPassword = if (!isSetup) onForgotPassword else null,
        shakeTranslation = shakeTranslation,
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            val padSide = minOf(272.dp, maxWidth).coerceAtLeast(180.dp)

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(padSide)
                        .graphicsLayer { translationX = shakeTranslation }
                        .clip(RoundedCornerShape(PreferenceTokens.CornerRadiusOuter))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                            shape = RoundedCornerShape(PreferenceTokens.CornerRadiusOuter),
                        )
                        .semantics { contentDescription = patternHint }
                        .onSizeChanged { padSize = it }
                        .pointerInput(confirmPattern, dotPositions, touchExplorationEnabled) {
                            if (touchExplorationEnabled) return@pointerInput
                            detectDragGestures(
                                onDragStart = { offset ->
                                    if (isVerifying) return@detectDragGestures
                                    isError = false
                                    errorMessage = ""
                                    selectedDots = emptyList()
                                    currentTouch = offset
                                    val hit = locatePatternDot(offset, dotPositions, touchRadius)
                                    if (hit != null) {
                                        appendPatternDot(hit)
                                    }
                                },
                                onDrag = { change, _ ->
                                    if (isVerifying) return@detectDragGestures
                                    currentTouch = change.position
                                    val hit = locatePatternDot(change.position, dotPositions, touchRadius)
                                    if (hit != null) {
                                        appendPatternDot(hit)
                                    }
                                },
                                onDragEnd = {
                                    currentTouch = null
                                    submitPattern(selectedDots)
                                },
                                onDragCancel = {
                                    currentTouch = null
                                    selectedDots = emptyList()
                                },
                            )
                        },
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val positions = if (dotPositions.isNotEmpty()) {
                            dotPositions
                        } else {
                            computeSandboxPatternDotPositions(IntSize(size.width.toInt(), size.height.toInt()))
                        }

                        val lineColor = if (isError) errorColor else primaryColor
                        if (selectedDots.size > 1) {
                            for (i in 0 until selectedDots.size - 1) {
                                val from = positions[selectedDots[i]]
                                val to = positions[selectedDots[i + 1]]
                                if (from != null && to != null) {
                                    drawLine(
                                        color = lineColor,
                                        start = from,
                                        end = to,
                                        strokeWidth = 7.dp.toPx(),
                                        cap = StrokeCap.Round,
                                    )
                                }
                            }
                        }

                        val touch = currentTouch
                        if (selectedDots.isNotEmpty() && touch != null) {
                            positions[selectedDots.last()]?.let { last ->
                                drawLine(
                                    color = lineColor.copy(alpha = 0.45f),
                                    start = last,
                                    end = touch,
                                    strokeWidth = 7.dp.toPx(),
                                    cap = StrokeCap.Round,
                                )
                            }
                        }

                        positions.forEach { (idx, center) ->
                            val active = selectedDots.contains(idx)
                            val color = when {
                                isError && active -> errorColor
                                active -> primaryColor
                                else -> inactiveColor
                            }
                            if (active) {
                                drawCircle(
                                    color = color.copy(alpha = 0.22f),
                                    radius = dotRadius * 2.4f,
                                    center = center,
                                )
                            }
                            drawCircle(
                                color = color,
                                radius = if (active) dotRadius * 1.3f else dotRadius * 0.9f,
                                center = center,
                            )
                        }
                    }

                    if (touchExplorationEnabled) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            for (row in 0 until 3) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                ) {
                                    for (col in 0 until 3) {
                                        val idx = row * 3 + col
                                        val active = selectedDots.contains(idx)
                                        val dotDesc = stringResource(
                                            if (active) {
                                                R.string.pattern_dot_selected_description
                                            } else {
                                                R.string.pattern_dot_description
                                            },
                                            row + 1,
                                            col + 1,
                                        )
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .semantics {
                                                    contentDescription = dotDesc
                                                    selected = active
                                                }
                                                .clickable(
                                                    enabled = !isVerifying && !active,
                                                    role = Role.Button,
                                                ) {
                                                    isError = false
                                                    errorMessage = ""
                                                    appendPatternDot(idx)
                                                },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (touchExplorationEnabled) {
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TextButton(
                            onClick = {
                                isError = false
                                errorMessage = ""
                                selectedDots = emptyList()
                            },
                            enabled = selectedDots.isNotEmpty() && !isVerifying,
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        ) {
                            Text(text = stringResource(R.string.pattern_action_clear))
                        }
                        ExpressiveMorphButton(
                            onClick = { submitPattern(selectedDots) },
                            enabled = selectedDots.size >= 4 && !isVerifying,
                            selected = true,
                            restingPreset = ExpressiveShapePreset.PILL,
                            pressedPreset = ExpressiveShapePreset.SQUIRCLE,
                            selectedPreset = ExpressiveShapePreset.PILL,
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        ) {
                            Text(text = stringResource(R.string.pattern_action_submit))
                        }
                    }
                }
            }
        }

        if (!isSetup && biometricType != BiometricType.NONE) {
            Spacer(modifier = Modifier.height(18.dp))
            ExpressiveMorphButton(
                onClick = onBiometricClick,
                selected = false,
                restingPreset = ExpressiveShapePreset.PILL,
                pressedPreset = ExpressiveShapePreset.SQUIRCLE,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                leadingIcon = {
                    Icon(
                        imageVector = if (biometricType == BiometricType.FACE) {
                            Icons.Rounded.Face
                        } else {
                            Icons.Rounded.Fingerprint
                        },
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                },
            ) {
                Text(text = stringResource(R.string.action_biometric_unlock))
            }
        }
    }
}

private fun interpolateSandboxPatternMidpoint(from: Int, to: Int): Int? {
    val r1 = from / 3
    val c1 = from % 3
    val r2 = to / 3
    val c2 = to % 3
    val dr = r2 - r1
    val dc = c2 - c1
    return if (dr % 2 == 0 && dc % 2 == 0 && (dr != 0 || dc != 0)) {
        ((r1 + r2) / 2) * 3 + ((c1 + c2) / 2)
    } else {
        null
    }
}

private fun computeSandboxPatternDotPositions(size: IntSize): Map<Int, Offset> {
    if (size.width <= 0 || size.height <= 0) return emptyMap()
    val cellW = size.width / 3f
    val cellH = size.height / 3f
    val positions = HashMap<Int, Offset>(9)
    for (row in 0 until 3) {
        for (col in 0 until 3) {
            positions[row * 3 + col] = Offset(
                x = col * cellW + cellW / 2f,
                y = row * cellH + cellH / 2f,
            )
        }
    }
    return positions
}

private fun locatePatternDot(
    touch: Offset,
    dotPositions: Map<Int, Offset>,
    touchRadius: Float,
): Int? {
    for ((idx, pos) in dotPositions) {
        val dist = sqrt((touch.x - pos.x).pow(2) + (touch.y - pos.y).pow(2))
        if (dist <= touchRadius) return idx
    }
    return null
}
