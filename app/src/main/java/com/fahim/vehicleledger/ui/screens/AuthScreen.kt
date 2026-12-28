package com.fahim.vehicleledger.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.fahim.vehicleledger.ui.AuthMode
import com.fahim.vehicleledger.ui.AuthUiState
import com.fahim.vehicleledger.ui.components.DuskPlate
import com.fahim.vehicleledger.ui.components.HairlineIconButton
import com.fahim.vehicleledger.ui.components.LanguagePill
import com.fahim.vehicleledger.ui.components.LedgerIcons
import com.fahim.vehicleledger.ui.i18n.AppStrings
import com.fahim.vehicleledger.ui.theme.DuskThemeTokens

@Composable
fun AuthScreen(
    strings: AppStrings,
    state: AuthUiState,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onToggleLanguage: () -> Unit,
    onSwitchMode: (AuthMode) -> Unit,
    onSignIn: (email: String, password: String) -> Unit,
    onSignUp: (email: String, password: String) -> Unit,
    onVerifyOtp: (email: String, otp: String) -> Unit,
    onResendOtp: (email: String) -> Unit,
    onRequestPasswordReset: (email: String) -> Unit,
    onResetPassword: (email: String, otp: String, newPassword: String) -> Unit,
    onContinueOffline: (dontShowAgain: Boolean) -> Unit
) {
    val c = DuskThemeTokens.colors
    var email by rememberSaveable(state.email) { mutableStateOf(state.email) }
    var password by rememberSaveable { mutableStateOf("") }
    var otp by rememberSaveable { mutableStateOf("") }
    var localError by rememberSaveable { mutableStateOf<String?>(null) }
    var dontShowAgain by rememberSaveable { mutableStateOf(false) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = c.inputSurface,
        unfocusedContainerColor = c.inputSurface,
        focusedBorderColor = c.primary,
        unfocusedBorderColor = c.border,
        focusedTextColor = c.ink,
        unfocusedTextColor = c.ink,
        focusedLabelColor = c.primary,
        unfocusedLabelColor = c.muted,
        cursorColor = c.primary
    )

    fun cleanEmail() = email.trim()
    fun digitsOnlyAscii(raw: String, maxLen: Int = 6): String {
        val out = StringBuilder(raw.length.coerceAtMost(maxLen))
        for (ch in raw) {
            if (out.length >= maxLen) break
            when (ch) {
                in '0'..'9' -> out.append(ch)
                in '০'..'৯' -> out.append('0' + (ch - '০'))
            }
        }
        return out.toString()
    }
    fun cleanOtp() = digitsOnlyAscii(otp, 6)
    fun isValidEmail(value: String) = value.contains('@') && value.contains('.') && value.length >= 5

    Scaffold(
        containerColor = c.background,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.headerSurface)
                    .drawBehind {
                        drawLine(
                            color = c.border,
                            start = Offset(0f, size.height - 0.5f),
                            end = Offset(size.width, size.height - 0.5f),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (showBackButton) {
                        HairlineIconButton(
                            icon = LedgerIcons.Back,
                            contentDescription = strings.backContentDesc,
                            onClick = onBack
                        )
                    }
                    Text(
                        text = strings.cloudSyncTitle,
                        style = MaterialTheme.typography.titleLarge.copy(color = c.ink)
                    )
                }
                LanguagePill(
                    label = strings.langToggleShort,
                    onClick = onToggleLanguage
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Spacer(modifier = Modifier.height(4.dp))

            DuskPlate {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.badgeBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = LedgerIcons.Cloud,
                                contentDescription = null,
                                tint = c.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            val title = when (state.mode) {
                                AuthMode.SIGN_IN -> strings.signIn
                                AuthMode.SIGN_UP -> strings.signUp
                                AuthMode.VERIFY_OTP -> strings.verifyEmailTitle
                                AuthMode.FORGOT_REQUEST, AuthMode.FORGOT_RESET -> strings.resetPasswordTitle
                            }
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = c.ink,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            Text(
                                text = if (state.mode == AuthMode.VERIFY_OTP) {
                                    strings.verifyEmailBody.format(cleanEmail())
                                } else {
                                    strings.authSubtitle
                                },
                                style = MaterialTheme.typography.labelMedium.copy(color = c.muted)
                            )
                        }
                    }

                    // Mode toggle pills for Sign in / Sign up
                    if (state.mode == AuthMode.SIGN_IN || state.mode == AuthMode.SIGN_UP) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.wellSurface)
                                .border(1.dp, c.border, RoundedCornerShape(10.dp))
                                .padding(3.dp)
                        ) {
                            AuthTabButton(
                                label = strings.signIn,
                                selected = state.mode == AuthMode.SIGN_IN,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    localError = null
                                    onSwitchMode(AuthMode.SIGN_IN)
                                }
                            )
                            AuthTabButton(
                                label = strings.signUp,
                                selected = state.mode == AuthMode.SIGN_UP,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    localError = null
                                    onSwitchMode(AuthMode.SIGN_UP)
                                }
                            )
                        }
                    }

                    // Email field (all modes except OTP verify)
                    if (state.mode != AuthMode.VERIFY_OTP) {
                        OutlinedTextField(
                            value = email,
                            onValueChange = {
                                email = it
                                localError = null
                            },
                            label = { Text(strings.emailLabel) },
                            singleLine = true,
                            enabled = !state.busy && state.mode != AuthMode.FORGOT_RESET,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            colors = fieldColors,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // OTP field (verify + forgot reset)
                    if (state.mode == AuthMode.VERIFY_OTP || state.mode == AuthMode.FORGOT_RESET) {
                        OutlinedTextField(
                            value = otp,
                            onValueChange = { input ->
                                otp = digitsOnlyAscii(input, 6)
                                localError = null
                            },
                            label = { Text(strings.otpLabel) },
                            singleLine = true,
                            enabled = !state.busy,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = fieldColors,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // Password field
                    if (state.mode == AuthMode.SIGN_IN ||
                        state.mode == AuthMode.SIGN_UP ||
                        state.mode == AuthMode.FORGOT_RESET
                    ) {
                        OutlinedTextField(
                            value = password,
                            onValueChange = {
                                password = it
                                localError = null
                            },
                            label = {
                                Text(
                                    if (state.mode == AuthMode.FORGOT_RESET) strings.newPasswordLabel
                                    else strings.passwordLabel
                                )
                            },
                            singleLine = true,
                            enabled = !state.busy,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            colors = fieldColors,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    val shownError = localError ?: state.errorMessage
                    if (!shownError.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.dangerContainer)
                                .padding(horizontal = 12.dp, vertical = 9.dp)
                        ) {
                            Text(
                                text = shownError,
                                style = MaterialTheme.typography.labelMedium.copy(color = c.danger)
                            )
                        }
                    }

                    if (!state.infoMessage.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.badgeBg)
                                .padding(horizontal = 12.dp, vertical = 9.dp)
                        ) {
                            Text(
                                text = state.infoMessage,
                                style = MaterialTheme.typography.labelMedium.copy(color = c.badgeInk)
                            )
                        }
                    }

                    // Primary Action
                    Button(
                        onClick = {
                            localError = null
                            when (state.mode) {
                                AuthMode.SIGN_IN -> {
                                    val em = cleanEmail()
                                    if (!isValidEmail(em)) {
                                        localError = strings.authInvalidEmail
                                    } else if (password.isEmpty()) {
                                        localError = strings.requiredError
                                    } else {
                                        onSignIn(em, password)
                                    }
                                }
                                AuthMode.SIGN_UP -> {
                                    val em = cleanEmail()
                                    if (!isValidEmail(em)) {
                                        localError = strings.authInvalidEmail
                                    } else if (password.length < 8) {
                                        localError = strings.authPasswordShort
                                    } else {
                                        onSignUp(em, password)
                                    }
                                }
                                AuthMode.VERIFY_OTP -> {
                                    val code = cleanOtp()
                                    if (code.length != 6) {
                                        localError = strings.authOtpInvalid
                                    } else {
                                        onVerifyOtp(cleanEmail(), code)
                                    }
                                }
                                AuthMode.FORGOT_REQUEST -> {
                                    val em = cleanEmail()
                                    if (!isValidEmail(em)) {
                                        localError = strings.authInvalidEmail
                                    } else {
                                        onRequestPasswordReset(em)
                                    }
                                }
                                AuthMode.FORGOT_RESET -> {
                                    val code = cleanOtp()
                                    if (code.length != 6) {
                                        localError = strings.authOtpInvalid
                                    } else if (password.length < 8) {
                                        localError = strings.authPasswordShort
                                    } else {
                                        onResetPassword(cleanEmail(), code, password)
                                    }
                                }
                            }
                        },
                        enabled = !state.busy,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.primary,
                            contentColor = c.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                    ) {
                        if (state.busy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = c.onPrimary
                            )
                        } else {
                            val label = when (state.mode) {
                                AuthMode.SIGN_IN -> strings.signIn
                                AuthMode.SIGN_UP -> strings.signUp
                                AuthMode.VERIFY_OTP -> strings.verifyBtn
                                AuthMode.FORGOT_REQUEST -> strings.sendCode
                                AuthMode.FORGOT_RESET -> strings.resetPasswordBtn
                            }
                            Text(label, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    // Secondary actions
                    when (state.mode) {
                        AuthMode.SIGN_IN -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                TextButton(
                                    onClick = {
                                        localError = null
                                        onSwitchMode(AuthMode.FORGOT_REQUEST)
                                    },
                                    enabled = !state.busy
                                ) {
                                    Text(strings.forgotPassword, color = c.muted)
                                }
                                TextButton(
                                    onClick = {
                                        localError = null
                                        onSwitchMode(AuthMode.SIGN_UP)
                                    },
                                    enabled = !state.busy
                                ) {
                                    Text(strings.signUp, color = c.primary, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                        AuthMode.SIGN_UP -> {
                            TextButton(
                                onClick = {
                                    localError = null
                                    onSwitchMode(AuthMode.SIGN_IN)
                                },
                                enabled = !state.busy,
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                            ) {
                                Text(strings.authHaveAccount, color = c.primary)
                            }
                        }
                        AuthMode.VERIFY_OTP -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                TextButton(
                                    onClick = { onResendOtp(cleanEmail()) },
                                    enabled = !state.busy
                                ) {
                                    Text(strings.resendCode, color = c.primary)
                                }
                                TextButton(
                                    onClick = {
                                        localError = null
                                        onSwitchMode(AuthMode.SIGN_IN)
                                    },
                                    enabled = !state.busy
                                ) {
                                    Text(strings.signIn, color = c.muted)
                                }
                            }
                        }
                        AuthMode.FORGOT_REQUEST, AuthMode.FORGOT_RESET -> {
                            TextButton(
                                onClick = {
                                    localError = null
                                    otp = ""
                                    password = ""
                                    onSwitchMode(AuthMode.SIGN_IN)
                                },
                                enabled = !state.busy,
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                            ) {
                                Text(strings.signIn, color = c.muted)
                            }
                        }
                    }
                }
            }

            if (!showBackButton) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = !state.busy) { dontShowAgain = !dontShowAgain }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Checkbox(
                            checked = dontShowAgain,
                            onCheckedChange = { if (!state.busy) dontShowAgain = it },
                            colors = CheckboxDefaults.colors(
                                checkedColor = c.primary,
                                checkmarkColor = c.onPrimary,
                                uncheckedColor = c.muted
                            )
                        )
                        Text(
                            text = strings.dontShowLoginAgain,
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = c.inkSecondary,
                                fontWeight = FontWeight.Medium
                            )
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .border(1.dp, c.border, RoundedCornerShape(999.dp))
                            .clickable(enabled = !state.busy) { onContinueOffline(dontShowAgain) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = strings.continueOffline,
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = c.inkSecondary,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthTabButton(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val c = DuskThemeTokens.colors
    Box(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) c.cardSurface else androidx.compose.ui.graphics.Color.Transparent)
            .then(
                if (selected) Modifier.border(1.dp, c.cardBorder, RoundedCornerShape(8.dp))
                else Modifier
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                color = if (selected) c.ink else c.muted,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            )
        )
    }
}
