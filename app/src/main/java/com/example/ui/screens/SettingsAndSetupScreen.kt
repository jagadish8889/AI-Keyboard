package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoCameraBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.data.model.KeyShapeStyle
import com.example.ui.theme.AmberSpark
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.KeyboardThemePreset
import com.example.ui.theme.LuminousIndigo
import com.example.ui.theme.MintSignal
import com.example.viewmodel.KeyCraftViewModel
import com.example.viewmodel.ServerAccountViewModel
import kotlin.math.roundToInt

private enum class AccountSubPage {
    MAIN,
    PHOTO_STUDIO,
    SIZE_SHAPE_FEEDBACK
}

@Composable
fun SettingsAndSetupScreen(
    viewModel: KeyCraftViewModel,
    accountViewModel: ServerAccountViewModel,
    onOpenPlans: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val authState by accountViewModel.authState.collectAsStateWithLifecycle()
    val plansState by accountViewModel.plansState.collectAsStateWithLifecycle()
    val notificationsFeed by accountViewModel.notifications.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val themeEditorStatus = plansState.overview?.themeEditor ?: authState.currentUser?.themeEditor
    val currentPlan = plansState.overview?.currentPlan
    val hasPhotoThemeSubscription = themeEditorStatus?.canUse == true ||
        themeEditorStatus?.unlocked == true ||
        themeEditorStatus?.viaPlan == true ||
        themeEditorStatus?.inTrial == true ||
        (currentPlan != null && !currentPlan.isFree && currentPlan.status.equals("active", ignoreCase = true)) ||
        prefs.themeEditorUnlockedCache

    var activeSubPage by rememberSaveable { mutableStateOf(AccountSubPage.MAIN) }
    var isImeEnabled by remember { mutableStateOf(false) }
    var showSupportEmailDialog by remember { mutableStateOf(false) }

    fun checkImeStatus(): Boolean {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        return imm.enabledInputMethodList.any { it.packageName == context.packageName }
    }

    LaunchedEffect(Unit) {
        isImeEnabled = checkImeStatus()
    }

    when (activeSubPage) {
        AccountSubPage.PHOTO_STUDIO -> {
            PhotoStudioPage(
                prefs = prefs,
                themeEditorStatus = themeEditorStatus,
                isSubscriptionUnlocked = hasPhotoThemeSubscription,
                isUnlocking = plansState.actionInProgress,
                viewModel = viewModel,
                onUnlockThemeEditor = { accountViewModel.unlockThemeEditor() },
                onOpenPlans = onOpenPlans,
                onBack = { activeSubPage = AccountSubPage.MAIN },
                modifier = modifier
            )
            return
        }

        AccountSubPage.SIZE_SHAPE_FEEDBACK -> {
            KeyboardSizeShapeFeedbackPage(
                prefs = prefs,
                viewModel = viewModel,
                onBack = { activeSubPage = AccountSubPage.MAIN },
                modifier = modifier
            )
            return
        }

        AccountSubPage.MAIN -> Unit
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Account & Setup",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Profile, notifications, system keyboard & customization",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // 1. LOGGED-IN ACCOUNT PROFILE CARD
        item {
            val user = authState.currentUser
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.2.dp, MintSignal.copy(alpha = 0.55f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(ElectricCyan, LuminousIndigo))),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Person,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = user?.displayName?.ifBlank { user.username } ?: "Signed In User",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = buildString {
                                    if (!user?.username.isNullOrBlank()) append("@${user?.username}")
                                    if (!user?.email.isNullOrBlank()) {
                                        if (isNotEmpty()) append(" • ")
                                        append(user?.email)
                                    }
                                }.ifBlank { "Connected to server" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MintSignal.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = user?.planName ?: "Active",
                                style = MaterialTheme.typography.labelSmall,
                                color = MintSignal,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(11.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("Today's Usage", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    "${user?.requestsToday ?: 0} / ${user?.dailyLimit ?: 100}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = ElectricCyan
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(11.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("Bonus Credits", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    "${user?.bonusRequestsRemaining ?: 0}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MintSignal
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                accountViewModel.refreshDashboardData()
                                Toast.makeText(context, "Syncing with server...", Toast.LENGTH_SHORT).show()
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("account_sync_button")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sync Now")
                        }
                        OutlinedButton(
                            onClick = { accountViewModel.logout() },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralAlert),
                            border = BorderStroke(1.dp, CoralAlert.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("account_logout_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sign Out")
                        }
                    }
                }
            }
        }

        // 2. SERVER NOTIFICATIONS INBOX
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                text = "Notifications" + if (notificationsFeed.unreadCount > 0) " (${notificationsFeed.unreadCount})" else "",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (notificationsFeed.unreadCount > 0) {
                            TextButton(onClick = { accountViewModel.markAllNotificationsRead() }) {
                                Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Mark all read", style = MaterialTheme.typography.labelMedium)
                            }
                        } else {
                            IconButton(
                                onClick = { accountViewModel.refreshNotifications() },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = "Refresh notifications", modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    if (notificationsFeed.notifications.isEmpty()) {
                        Text(
                            text = "No server announcements or alerts right now.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        notificationsFeed.notifications.take(6).forEach { notif ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (!notif.isRead) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                                else MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(
                                    1.dp,
                                    if (!notif.isRead) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                    else Color.Transparent
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = notif.title,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (notif.body.isNotBlank()) {
                                            Text(
                                                text = notif.body,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = notif.createdAt.take(16),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                        )
                                    }
                                    if (!notif.isRead) {
                                        IconButton(
                                            onClick = { accountViewModel.markNotificationRead(notif.id, dismiss = false) },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = "Mark read", tint = MintSignal, modifier = Modifier.size(17.dp))
                                        }
                                    }
                                    IconButton(
                                        onClick = { accountViewModel.markNotificationRead(notif.id, dismiss = true) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "Dismiss notification", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. ANDROID SYSTEM KEYBOARD (IME) SETUP
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    1.dp,
                    if (isImeEnabled) MintSignal.copy(alpha = 0.6f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                )
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Keyboard, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Android System Keyboard (IME)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        if (isImeEnabled) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(Icons.Default.CheckCircle, contentDescription = "Enabled", tint = MintSignal, modifier = Modifier.size(16.dp))
                                Text("Enabled", style = MaterialTheme.typography.labelSmall, color = MintSignal)
                            }
                        }
                    }

                    Text(
                        text = "Use Vooj keyBoard directly inside WhatsApp, Gmail, Messages, and any app using your logged-in server account.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                val intent = Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                                isImeEnabled = checkImeStatus()
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("open_ime_settings_button")
                        ) {
                            Text("1. Enable IME", style = MaterialTheme.typography.labelLarge)
                        }
                        OutlinedButton(
                            onClick = {
                                val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                                imm.showInputMethodPicker()
                                isImeEnabled = checkImeStatus()
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("open_ime_picker_button")
                        ) {
                            Text("2. Switch Keyboard", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        // 4. KEYBOARD CUSTOMIZATION PAGES (Photo Studio & Size, Shape & Feedback)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Keyboard Customization",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 2.dp)
                )

                val activeThemePreset = remember(prefs.themeId) { KeyboardThemePreset.fromId(prefs.themeId) }
                val activeShape = remember(prefs.keyShapeStyle) { KeyShapeStyle.fromId(prefs.keyShapeStyle) }

                AccountNavigationOptionCard(
                    title = "Photo Studio",
                    subtitle = if (prefs.hasActivePhotoTheme) {
                        "Custom photo wallpaper active • ${activeThemePreset.displayName}"
                    } else {
                        "Custom photo wallpaper, ${activeThemePreset.displayName}, key opacity & colors"
                    },
                    badgeText = if (hasPhotoThemeSubscription) {
                        if (prefs.hasActivePhotoTheme) "ACTIVE" else "PRO"
                    } else {
                        "LOCKED"
                    },
                    badgeColor = if (hasPhotoThemeSubscription) MintSignal else AmberSpark,
                    icon = Icons.Default.PhotoCameraBack,
                    iconGradient = listOf(ElectricCyan, LuminousIndigo),
                    testTag = "account_option_photo_studio",
                    onClick = { activeSubPage = AccountSubPage.PHOTO_STUDIO }
                )

                AccountNavigationOptionCard(
                    title = "Keyboard Size, Shape & Feedback",
                    subtitle = "Height ${(prefs.keyboardHeightScale * 100f).roundToInt()}% • ${activeShape.label} keys • Sound, vibration & typing controls",
                    badgeText = activeShape.label.uppercase(),
                    badgeColor = ElectricCyan,
                    icon = Icons.Default.Tune,
                    iconGradient = listOf(LuminousIndigo, MintSignal),
                    testTag = "account_option_size_shape_feedback",
                    onClick = { activeSubPage = AccountSubPage.SIZE_SHAPE_FEEDBACK }
                )
            }
        }

        // 5. HELP & SUPPORT
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Help & Support",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 2.dp)
                )

                AccountNavigationOptionCard(
                    title = "Contact Support",
                    subtitle = "Email support@vjpinfotech.in with your app version, account & device info",
                    badgeText = "EMAIL",
                    badgeColor = MintSignal,
                    icon = Icons.Default.SupportAgent,
                    iconGradient = listOf(MintSignal, ElectricCyan),
                    testTag = "account_option_support",
                    onClick = { showSupportEmailDialog = true }
                )

                Text(
                    text = "Vooj keyBoard • Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                    modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
                )
            }
        }
    }

    if (showSupportEmailDialog) {
        val user = authState.currentUser
        val supportEmail = "support@vjpinfotech.in"
        val subject = "Vooj keyBoard Support Request (v${BuildConfig.VERSION_NAME})"
        val detailsBody = buildString {
            appendLine("Please describe your issue or question below:")
            appendLine()
            appendLine()
            appendLine("--- Diagnostic & Account Details ---")
            appendLine("App: Vooj keyBoard v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})")
            appendLine("Package: ${BuildConfig.APPLICATION_ID}")
            appendLine("User: ${user?.displayName?.ifBlank { user.username } ?: "Guest"}")
            appendLine("Username: ${user?.username?.takeIf { it.isNotBlank() }?.let { "@$it" } ?: "N/A"}")
            appendLine("Email: ${user?.email?.ifBlank { "N/A" } ?: "N/A"}")
            appendLine("Plan: ${user?.planName?.ifBlank { "Free" } ?: "Free"}")
            appendLine("Usage Today: ${user?.requestsToday ?: 0}/${user?.dailyLimit ?: 0} (Bonus: ${user?.bonusRequestsRemaining ?: 0})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        }

        AlertDialog(
            onDismissRequest = { showSupportEmailDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(22.dp),
            icon = {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(MintSignal.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Email,
                        contentDescription = "Email support",
                        tint = MintSignal,
                        modifier = Modifier.size(26.dp)
                    )
                }
            },
            title = {
                Text(
                    text = "Open Email for Support?",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "You will be redirected to your email app to message $supportEmail with your app version, account details, and device info pre-filled.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "App: Vooj keyBoard v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Account: ${user?.username?.let { "@$it" } ?: "N/A"} • ${user?.email ?: "N/A"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Plan: ${user?.planName ?: "Free"} • Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSupportEmailDialog = false
                        val mailUri = Uri.parse(
                            "mailto:$supportEmail" +
                                "?subject=${Uri.encode(subject)}" +
                                "&body=${Uri.encode(detailsBody)}"
                        )
                        val emailIntent = Intent(Intent.ACTION_SENDTO, mailUri).apply {
                            putExtra(Intent.EXTRA_EMAIL, arrayOf(supportEmail))
                            putExtra(Intent.EXTRA_SUBJECT, subject)
                            putExtra(Intent.EXTRA_TEXT, detailsBody)
                        }
                        try {
                            context.startActivity(Intent.createChooser(emailIntent, "Send Support Email"))
                        } catch (_: Exception) {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(
                                ClipData.newPlainText("Vooj keyBoard Support Details", "To: $supportEmail\n\n$detailsBody")
                            )
                            Toast.makeText(
                                context,
                                "No email app found. Support email & details copied to clipboard.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("support_confirm_email_button")
                ) {
                    Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open Email", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showSupportEmailDialog = false },
                    modifier = Modifier.testTag("support_cancel_email_button")
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}
