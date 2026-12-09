package com.example

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.data.model.PurchaseInitResult
import com.example.data.model.ServerUser
import com.razorpay.Checkout
import com.razorpay.PaymentData
import com.razorpay.PaymentResultWithDataListener
import org.json.JSONObject
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.components.StatusFeedbackDialog
import com.example.ui.screens.AiChatScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.KeyboardWorkbenchScreen
import com.example.ui.screens.PlansScreen
import com.example.ui.screens.SettingsAndSetupScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.KeyCraftTheme
import com.example.viewmodel.KeyCraftViewModel
import com.example.viewmodel.ServerAccountViewModel

enum class AppDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    KEYBOARD("keyboard_workbench", "Keyboard", Icons.Filled.Keyboard, Icons.Outlined.Keyboard),
    AI_CHAT("ai_chat", "Chat", Icons.Filled.Forum, Icons.Outlined.Forum),
    PLANS("plans_quota", "Plans", Icons.Filled.WorkspacePremium, Icons.Outlined.WorkspacePremium),
    STUDIO("writing_studio", "Studio", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    ACCOUNT("account_setup", "Account", Icons.Filled.ManageAccounts, Icons.Outlined.ManageAccounts)
}

class MainActivity : ComponentActivity(), PaymentResultWithDataListener {

    private var activeAccountViewModel: ServerAccountViewModel? = null
    private var activeCheckoutOrder: PurchaseInitResult? = null
    private var lastLaunchedOrderId: String? = null
    private var checkoutLaunched: Boolean = false

    override fun onResume() {
        super.onResume()
        if (checkoutLaunched && activeCheckoutOrder != null) {
            window.decorView.postDelayed({
                if (checkoutLaunched && activeCheckoutOrder != null && !isFinishing && !isDestroyed) {
                    checkoutLaunched = false
                    activeCheckoutOrder = null
                    lastLaunchedOrderId = null
                    activeAccountViewModel?.onRazorpayPaymentError(
                        "Payment window closed before completion. Please try again."
                    )
                }
            }, 700L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        setContent {
            val viewModel: KeyCraftViewModel = viewModel()
            val accountViewModel: ServerAccountViewModel = viewModel()
            activeAccountViewModel = accountViewModel

            val prefs by viewModel.preferences.collectAsStateWithLifecycle()
            val authState by accountViewModel.authState.collectAsStateWithLifecycle()
            val plansState by accountViewModel.plansState.collectAsStateWithLifecycle()

            val pendingOrder = plansState.pendingPaymentOrder
            LaunchedEffect(pendingOrder?.razorpayOrderId) {
                if (pendingOrder != null && pendingOrder.requiresPayment) {
                    val orderId = pendingOrder.razorpayOrderId?.trim().orEmpty()
                    if (orderId.isNotBlank() && orderId != lastLaunchedOrderId) {
                        lastLaunchedOrderId = orderId
                        val fallbackKey = plansState.catalog?.razorpayKeyId.orEmpty()
                        launchRazorpayCheckout(
                            order = pendingOrder,
                            fallbackKeyId = fallbackKey,
                            user = authState.currentUser
                        )
                    }
                } else {
                    lastLaunchedOrderId = null
                }
            }

            val themeEditor = plansState.overview?.themeEditor ?: authState.currentUser?.themeEditor
            val currentPlan = plansState.overview?.currentPlan
            val hasPhotoThemeAccess = themeEditor?.canUse == true ||
                themeEditor?.unlocked == true ||
                themeEditor?.viaPlan == true ||
                themeEditor?.inTrial == true ||
                (currentPlan != null && !currentPlan.isFree && currentPlan.status.equals("active", ignoreCase = true))

            LaunchedEffect(hasPhotoThemeAccess, authState.isAuthenticated) {
                if (authState.isAuthenticated) {
                    viewModel.setThemeEditorUnlockedCache(hasPhotoThemeAccess)
                }
            }

            LaunchedEffect(Unit) {
                viewModel.aiUsageEvents.collect {
                    accountViewModel.refreshUserQuota()
                }
            }

            KeyCraftTheme(darkTheme = prefs.appDarkMode) {
                when {
                    authState.isCheckingSession -> {
                        SessionLoadingSplash()
                    }
                    !authState.isAuthenticated -> {
                        Scaffold(
                            contentWindowInsets = WindowInsets.systemBars,
                            containerColor = MaterialTheme.colorScheme.background
                        ) { innerPadding ->
                            AuthScreen(
                                accountViewModel = accountViewModel,
                                initialServerUrl = prefs.customBackendBaseUrl,
                                modifier = Modifier
                                    .padding(innerPadding)
                                    .consumeWindowInsets(innerPadding)
                                    .imePadding()
                            )
                        }
                    }
                    else -> {
                        KeyCraftAppRoot(
                            viewModel = viewModel,
                            accountViewModel = accountViewModel
                        )
                    }
                }
            }
        }
    }

    private fun launchRazorpayCheckout(
        order: PurchaseInitResult,
        fallbackKeyId: String,
        user: ServerUser?
    ) {
        val orderId = order.razorpayOrderId?.trim().orEmpty()
        val keyId = order.razorpayKeyId?.trim().orEmpty().ifBlank { fallbackKeyId.trim() }
        if (orderId.isBlank() || keyId.isBlank() || order.amountPaise <= 0) {
            activeCheckoutOrder = null
            lastLaunchedOrderId = null
            activeAccountViewModel?.onRazorpayPaymentError(
                "Payment gateway details are missing from the server. Check Razorpay Key ID on your server."
            )
            return
        }

        activeCheckoutOrder = order
        val options = JSONObject().apply {
            put("name", "Vooj keyBoard")
            put("description", order.itemName.ifBlank { "Vooj keyBoard Subscription" })
            put("order_id", orderId)
            put("currency", order.currency.ifBlank { "INR" })
            put("amount", order.amountPaise.toString())
            put("send_sms_hash", false)
            put("theme", JSONObject().apply { put("color", "#0EA5E9") })
            put("retry", JSONObject().apply {
                put("enabled", true)
                put("max_count", 2)
            })
            val prefill = JSONObject()
            val email = user?.email?.trim().orEmpty()
            if (email.isNotBlank()) prefill.put("email", email)
            val name = user?.displayName?.trim().orEmpty().ifBlank { user?.username.orEmpty() }
            if (name.isNotBlank()) prefill.put("name", name)
            if (prefill.length() > 0) put("prefill", prefill)
        }

        window.decorView.post {
            if (isFinishing || isDestroyed) return@post
            try {
                checkoutLaunched = true
                val checkout = Checkout()
                checkout.setKeyID(keyId)
                checkout.open(this, options)
            } catch (e: Exception) {
                Log.e("KeyCraftCheckout", "Failed to launch Razorpay Checkout", e)
                checkoutLaunched = false
                activeCheckoutOrder = null
                lastLaunchedOrderId = null
                activeAccountViewModel?.onRazorpayPaymentError(
                    e.localizedMessage ?: "Could not open Razorpay payment gateway."
                )
            }
        }
    }

    override fun onPaymentSuccess(razorpayPaymentId: String?, paymentData: PaymentData?) {
        checkoutLaunched = false
        val order = activeCheckoutOrder ?: activeAccountViewModel?.plansState?.value?.pendingPaymentOrder
        activeCheckoutOrder = null
        lastLaunchedOrderId = null

        val orderId = paymentData?.orderId?.trim().takeUnless { it.isNullOrBlank() }
            ?: order?.razorpayOrderId?.trim().orEmpty()
        val paymentId = paymentData?.paymentId?.trim().takeUnless { it.isNullOrBlank() }
            ?: razorpayPaymentId?.trim().orEmpty()
        val signature = paymentData?.signature?.trim().orEmpty()
        val purchaseType = order?.purchaseType ?: "plan"

        activeAccountViewModel?.submitPaymentVerification(
            purchaseType = purchaseType,
            orderId = orderId,
            paymentId = paymentId,
            signature = signature
        )
    }

    override fun onPaymentError(code: Int, response: String?, paymentData: PaymentData?) {
        checkoutLaunched = false
        activeCheckoutOrder = null
        lastLaunchedOrderId = null

        val message = parseRazorpayErrorMessage(code, response)
        activeAccountViewModel?.onRazorpayPaymentError(message)
    }

    private fun parseRazorpayErrorMessage(code: Int, rawResponse: String?): String {
        if (code == Checkout.PAYMENT_CANCELED) {
            return "Payment cancelled. You can try again anytime."
        }
        val text = rawResponse?.trim().orEmpty()
        if (text.startsWith("{")) {
            try {
                val root = JSONObject(text)
                val err = root.optJSONObject("error") ?: root
                val desc = err.optString("description").trim()
                if (desc.isNotBlank()) return desc
                val reason = err.optString("reason").trim()
                if (reason.isNotBlank()) return reason
            } catch (_: Exception) {
            }
        }
        return if (text.isNotBlank()) text else "Payment could not be completed (code $code)."
    }
}

@Composable
private fun SessionLoadingSplash() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_keycraft_icon_1796521244245),
                contentDescription = "Vooj keyBoard",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(20.dp))
            )
            Text(
                text = "Vooj keyBoard",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(4.dp))
            CircularProgressIndicator(strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
            Text(
                text = "Connecting to your backend server...",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun KeyCraftAppRoot(
    viewModel: KeyCraftViewModel,
    accountViewModel: ServerAccountViewModel
) {
    var currentTab by rememberSaveable { mutableStateOf(AppDestination.KEYBOARD) }

    if (currentTab != AppDestination.KEYBOARD) {
        BackHandler {
            currentTab = AppDestination.KEYBOARD
        }
    }

    val isImeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 680.dp

        if (useNavRail) {
            Scaffold(
                contentWindowInsets = WindowInsets.systemBars,
                containerColor = MaterialTheme.colorScheme.background
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding)
                        .imePadding()
                ) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        AppDestination.entries.forEach { dest ->
                            val selected = currentTab == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        DestinationContent(
                            currentTab = currentTab,
                            viewModel = viewModel,
                            accountViewModel = accountViewModel,
                            onNavigate = { currentTab = it }
                        )
                    }
                }
            }
        } else {
            Scaffold(
                contentWindowInsets = WindowInsets.systemBars,
                containerColor = MaterialTheme.colorScheme.background,
                bottomBar = {
                    if (!isImeVisible) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            AppDestination.entries.forEach { dest ->
                                val selected = currentTab == dest
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentTab = dest },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = { Text(dest.label) },
                                    modifier = Modifier.testTag("nav_${dest.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding)
                        .imePadding()
                ) {
                    DestinationContent(
                        currentTab = currentTab,
                        viewModel = viewModel,
                        accountViewModel = accountViewModel,
                        onNavigate = { currentTab = it }
                    )
                }
            }
        }
    }

    val plansState by accountViewModel.plansState.collectAsStateWithLifecycle()
    if (!plansState.isVerifyingPayment && plansState.pendingPaymentOrder == null) {
        val errorMsg = plansState.errorMessage
        val successMsg = plansState.statusMessage
        if (!errorMsg.isNullOrBlank()) {
            StatusFeedbackDialog(
                message = errorMsg,
                isError = true,
                onDismiss = { accountViewModel.clearPlansFeedback() }
            )
        } else if (!successMsg.isNullOrBlank()) {
            StatusFeedbackDialog(
                message = successMsg,
                isError = false,
                onDismiss = { accountViewModel.clearPlansFeedback() }
            )
        }
    }
}

@Composable
private fun DestinationContent(
    currentTab: AppDestination,
    viewModel: KeyCraftViewModel,
    accountViewModel: ServerAccountViewModel,
    onNavigate: (AppDestination) -> Unit
) {
    val authState by accountViewModel.authState.collectAsStateWithLifecycle()
    val notificationsFeed by accountViewModel.notifications.collectAsStateWithLifecycle()
    val serverAssistants by accountViewModel.assistants.collectAsStateWithLifecycle()
    val serverHistory by accountViewModel.serverHistory.collectAsStateWithLifecycle()

    when (currentTab) {
        AppDestination.KEYBOARD -> KeyboardWorkbenchScreen(
            viewModel = viewModel,
            currentUser = authState.currentUser,
            unreadNotifications = notificationsFeed.unreadCount,
            onOpenPlans = { onNavigate(AppDestination.PLANS) },
            onOpenNotifications = { onNavigate(AppDestination.ACCOUNT) }
        )

        AppDestination.AI_CHAT -> AiChatScreen(
            viewModel = viewModel,
            serverAssistants = serverAssistants,
            onSendToKeyboard = { text ->
                viewModel.sendChatReplyToComposer(text)
                onNavigate(AppDestination.KEYBOARD)
            }
        )

        AppDestination.PLANS -> PlansScreen(
            accountViewModel = accountViewModel
        )

        AppDestination.STUDIO -> StudioScreen(
            viewModel = viewModel,
            serverHistory = serverHistory,
            onRefreshHistory = { accountViewModel.refreshServerHistory() },
            onTryToneInKeyboard = { tone ->
                onNavigate(AppDestination.KEYBOARD)
                viewModel.runToneTransform(tone)
            },
            onLoadTextToKeyboard = { text ->
                viewModel.sendChatReplyToComposer(text)
                onNavigate(AppDestination.KEYBOARD)
            }
        )

        AppDestination.ACCOUNT -> SettingsAndSetupScreen(
            viewModel = viewModel,
            accountViewModel = accountViewModel,
            onOpenPlans = { onNavigate(AppDestination.PLANS) }
        )
    }
}
