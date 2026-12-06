package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.theme.AmberSpark
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.MintSignal
import com.example.viewmodel.AuthMode
import com.example.viewmodel.ServerAccountViewModel

@Composable
fun AuthScreen(
    accountViewModel: ServerAccountViewModel,
    initialServerUrl: String,
    modifier: Modifier = Modifier
) {
    val authState by accountViewModel.authState.collectAsStateWithLifecycle()

    var serverUrl by remember(initialServerUrl) { mutableStateOf(initialServerUrl) }
    var showServerUrlField by remember { mutableStateOf(false) }

    // Login fields
    var loginIdentifier by remember { mutableStateOf("") }
    var loginPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    // Register & Forgot Password shared OTP fields
    var emailInput by remember { mutableStateOf("") }
    var otpInput by remember { mutableStateOf("") }

    // Register final step fields
    var usernameInput by remember { mutableStateOf("") }
    var displayNameInput by remember { mutableStateOf("") }
    var phoneInput by remember { mutableStateOf("") }
    var regPassword by remember { mutableStateOf("") }

    // Reset password fields
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero Brand Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
                    .clip(RoundedCornerShape(22.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_studio_banner_1796521244681),
                    contentDescription = "KeyCraft AI Banner",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0x88080D1B), Color(0xEE080D1B))
                            )
                        )
                )
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_keycraft_icon_1796521244245),
                        contentDescription = "KeyCraft AI App Icon",
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                    Column {
                        Text(
                            text = "KeyCraft AI",
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "AI Keyboard • Tone Changer • Multi-Translate • Chat",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.82f)
                        )
                    }
                }
            }

            // Auth Mode Switcher
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AuthModeTab(
                    label = "Sign In",
                    selected = authState.mode == AuthMode.LOGIN,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("auth_tab_login"),
                    onClick = { accountViewModel.switchAuthMode(AuthMode.LOGIN) }
                )
                AuthModeTab(
                    label = "Register",
                    selected = authState.mode == AuthMode.REGISTER,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("auth_tab_register"),
                    onClick = { accountViewModel.switchAuthMode(AuthMode.REGISTER) }
                )
                AuthModeTab(
                    label = "Reset",
                    selected = authState.mode == AuthMode.FORGOT_PASSWORD,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("auth_tab_forgot"),
                    onClick = { accountViewModel.switchAuthMode(AuthMode.FORGOT_PASSWORD) }
                )
            }

            // Status / Error / Dev Fallback OTP Banners
            authState.errorMessage?.let { err ->
                Surface(
                    shape = RoundedCornerShape(13.dp),
                    color = CoralAlert.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, CoralAlert.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = CoralAlert,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    )
                }
            }

            authState.infoMessage?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(13.dp),
                    color = MintSignal.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, MintSignal.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MintSignal,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    )
                }
            }

            authState.devFallbackOtp?.let { otpCode ->
                Surface(
                    shape = RoundedCornerShape(13.dp),
                    color = AmberSpark.copy(alpha = 0.15f),
                    border = BorderStroke(1.dp, AmberSpark.copy(alpha = 0.5f)),
                    onClick = { otpInput = otpCode }
                ) {
                    Text(
                        text = "Server returned OTP: $otpCode (Tap to auto-fill)",
                        style = MaterialTheme.typography.labelLarge,
                        color = AmberSpark,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    )
                }
            }

            // Main Form Surface
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (authState.mode) {
                        AuthMode.LOGIN -> {
                            Text(
                                text = "Sign in to your account",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            OutlinedTextField(
                                value = loginIdentifier,
                                onValueChange = { loginIdentifier = it },
                                label = { Text("Username or Email") },
                                leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                                singleLine = true,
                                shape = RoundedCornerShape(13.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("login_identifier_input")
                            )
                            OutlinedTextField(
                                value = loginPassword,
                                onValueChange = { loginPassword = it },
                                label = { Text("Password") },
                                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                trailingIcon = {
                                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                        Icon(
                                            imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = "Toggle password visibility"
                                        )
                                    }
                                },
                                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                singleLine = true,
                                shape = RoundedCornerShape(13.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("login_password_input")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(onClick = { accountViewModel.switchAuthMode(AuthMode.FORGOT_PASSWORD) }) {
                                    Text("Forgot Password?")
                                }
                            }
                            Button(
                                onClick = { accountViewModel.login(loginIdentifier, loginPassword, serverUrl) },
                                enabled = !authState.isLoading,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("login_submit_button")
                            ) {
                                if (authState.isLoading) {
                                    CircularProgressIndicator(strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
                                } else {
                                    Text("Sign In", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        AuthMode.REGISTER -> {
                            Text(
                                text = "Create Account • Step ${authState.otpStep + 1} of 3",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            when (authState.otpStep) {
                                0 -> {
                                    Text(
                                        text = "We will send a 6-digit verification code to your email.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedTextField(
                                        value = emailInput,
                                        onValueChange = { emailInput = it },
                                        label = { Text("Email Address") },
                                        leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                        singleLine = true,
                                        shape = RoundedCornerShape(13.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("register_email_input")
                                    )
                                    Button(
                                        onClick = { accountViewModel.sendOtp(emailInput, "registration", serverUrl) },
                                        enabled = !authState.isLoading,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(50.dp)
                                            .testTag("register_send_otp_button")
                                    ) {
                                        if (authState.isLoading) {
                                            CircularProgressIndicator(strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
                                        } else {
                                            Text("Send 6-Digit OTP", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }

                                1 -> {
                                    Text(
                                        text = "Enter the 6-digit OTP sent to ${authState.pendingEmail}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedTextField(
                                        value = otpInput,
                                        onValueChange = { if (it.length <= 6) otpInput = it },
                                        label = { Text("6-Digit OTP Code") },
                                        leadingIcon = { Icon(Icons.Default.Key, contentDescription = null) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        shape = RoundedCornerShape(13.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("register_otp_input")
                                    )
                                    Button(
                                        onClick = { accountViewModel.verifyOtp(authState.pendingEmail, otpInput, "registration", serverUrl) },
                                        enabled = !authState.isLoading,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(50.dp)
                                            .testTag("register_verify_otp_button")
                                    ) {
                                        if (authState.isLoading) {
                                            CircularProgressIndicator(strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
                                        } else {
                                            Text("Verify Email OTP", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    TextButton(
                                        onClick = { accountViewModel.sendOtp(authState.pendingEmail, "registration", serverUrl) },
                                        modifier = Modifier.align(Alignment.End)
                                    ) {
                                        Text("Resend OTP")
                                    }
                                }

                                else -> {
                                    Text(
                                        text = "Email verified (${authState.pendingEmail}). Choose your username and password.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MintSignal
                                    )
                                    OutlinedTextField(
                                        value = usernameInput,
                                        onValueChange = { usernameInput = it },
                                        label = { Text("Username (letters, numbers, _)") },
                                        leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                                        singleLine = true,
                                        shape = RoundedCornerShape(13.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("register_username_input")
                                    )
                                    OutlinedTextField(
                                        value = displayNameInput,
                                        onValueChange = { displayNameInput = it },
                                        label = { Text("Display Name") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(13.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = phoneInput,
                                        onValueChange = { phoneInput = it },
                                        label = { Text("Phone (optional)") },
                                        leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                        singleLine = true,
                                        shape = RoundedCornerShape(13.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = regPassword,
                                        onValueChange = { regPassword = it },
                                        label = { Text("Password (min 6 characters)") },
                                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                        visualTransformation = PasswordVisualTransformation(),
                                        singleLine = true,
                                        shape = RoundedCornerShape(13.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("register_password_input")
                                    )
                                    Button(
                                        onClick = {
                                            accountViewModel.completeRegistration(
                                                username = usernameInput,
                                                displayName = displayNameInput,
                                                phone = phoneInput,
                                                password = regPassword,
                                                serverUrl = serverUrl
                                            )
                                        },
                                        enabled = !authState.isLoading,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(50.dp)
                                            .testTag("register_complete_button")
                                    ) {
                                        if (authState.isLoading) {
                                            CircularProgressIndicator(strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
                                        } else {
                                            Text("Create Account & Claim Bonus", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }

                        AuthMode.FORGOT_PASSWORD -> {
                            Text(
                                text = "Reset Password • Step ${authState.otpStep + 1} of 3",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            when (authState.otpStep) {
                                0 -> {
                                    OutlinedTextField(
                                        value = emailInput,
                                        onValueChange = { emailInput = it },
                                        label = { Text("Account Email") },
                                        leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                        singleLine = true,
                                        shape = RoundedCornerShape(13.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("reset_email_input")
                                    )
                                    Button(
                                        onClick = { accountViewModel.sendOtp(emailInput, "password_reset", serverUrl) },
                                        enabled = !authState.isLoading,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(50.dp)
                                            .testTag("reset_send_otp_button")
                                    ) {
                                        if (authState.isLoading) {
                                            CircularProgressIndicator(strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
                                        } else {
                                            Text("Send Password Reset OTP", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }

                                1 -> {
                                    Text(
                                        text = "Enter the 6-digit reset OTP sent to ${authState.pendingEmail}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedTextField(
                                        value = otpInput,
                                        onValueChange = { if (it.length <= 6) otpInput = it },
                                        label = { Text("6-Digit OTP Code") },
                                        leadingIcon = { Icon(Icons.Default.Key, contentDescription = null) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        shape = RoundedCornerShape(13.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Button(
                                        onClick = { accountViewModel.verifyOtp(authState.pendingEmail, otpInput, "password_reset", serverUrl) },
                                        enabled = !authState.isLoading,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(50.dp)
                                    ) {
                                        if (authState.isLoading) {
                                            CircularProgressIndicator(strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
                                        } else {
                                            Text("Verify Reset OTP", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }

                                else -> {
                                    OutlinedTextField(
                                        value = newPassword,
                                        onValueChange = { newPassword = it },
                                        label = { Text("New Password (min 6 chars)") },
                                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                        visualTransformation = PasswordVisualTransformation(),
                                        singleLine = true,
                                        shape = RoundedCornerShape(13.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = confirmPassword,
                                        onValueChange = { confirmPassword = it },
                                        label = { Text("Confirm New Password") },
                                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                        visualTransformation = PasswordVisualTransformation(),
                                        singleLine = true,
                                        shape = RoundedCornerShape(13.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Button(
                                        onClick = {
                                            accountViewModel.completePasswordReset(newPassword, confirmPassword, serverUrl)
                                        },
                                        enabled = !authState.isLoading,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(50.dp)
                                    ) {
                                        if (authState.isLoading) {
                                            CircularProgressIndicator(strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
                                        } else {
                                            Text("Set New Password", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Server Endpoint Toggle (default: https://ai.vjpinfotech.in/api)
            Surface(
                onClick = { showServerUrlField = !showServerUrlField },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Default.SettingsEthernet,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = "Server: $serverUrl",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = if (showServerUrlField) "Hide" else "Change",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            AnimatedVisibility(visible = showServerUrlField) {
                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it },
                    label = { Text("Backend Server API URL") },
                    placeholder = { Text("https://ai.vjpinfotech.in/api") },
                    singleLine = true,
                    shape = RoundedCornerShape(13.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_server_url_input")
                )
            }
        }
    }
}

@Composable
private fun AuthModeTab(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
        else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier.padding(vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}
