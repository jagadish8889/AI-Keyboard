package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.data.model.AddonPack
import com.example.data.model.PurchaseInitResult
import com.example.data.model.SubscriptionPlan
import com.example.ui.theme.AmberSpark
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LuminousIndigo
import com.example.ui.theme.MintSignal
import com.example.viewmodel.ServerAccountViewModel
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlansScreen(
    accountViewModel: ServerAccountViewModel,
    modifier: Modifier = Modifier
) {
    val authState by accountViewModel.authState.collectAsStateWithLifecycle()
    val plansState by accountViewModel.plansState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        if (plansState.catalog == null && !plansState.isLoading) {
            accountViewModel.refreshPlansAndSubscription()
        }
    }

    val user = plansState.overview?.user ?: authState.currentUser
    val currency = plansState.catalog?.currencySymbol
        ?: plansState.overview?.currencySymbol
        ?: "₹"

    fun copyValue(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Plans & Quota",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Live subscription, daily limits, add-on packs & theme unlocks",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { accountViewModel.refreshPlansAndSubscription() },
                    modifier = Modifier.testTag("plans_refresh_button")
                ) {
                    if (plansState.isLoading) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    } else {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "Refresh plans",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Status / Error Banner
        plansState.statusMessage?.let { msg ->
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MintSignal.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, MintSignal.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MintSignal,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        plansState.errorMessage?.let { err ->
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CoralAlert.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, CoralAlert.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = CoralAlert,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        // Current Plan & Daily Quota Card
        item {
            val currentPlan = plansState.overview?.currentPlan
            val dailyLimit = (user?.dailyLimit ?: currentPlan?.dailyLimit ?: 100).coerceAtLeast(1)
            val usedToday = (user?.requestsToday ?: 0).coerceAtLeast(0)
            val bonusRemaining = plansState.overview?.bonusRemaining ?: user?.bonusRequestsRemaining ?: 0
            val progress = (usedToday.toFloat() / dailyLimit.toFloat()).coerceIn(0f, 1f)

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Brush.linearGradient(listOf(ElectricCyan, LuminousIndigo))),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.WorkspacePremium,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = currentPlan?.name ?: user?.planName ?: "Free Plan",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                val subMeta = when {
                                    currentPlan != null && currentPlan.daysLeft > 0 ->
                                        "${currentPlan.daysLeft} days left • Ends ${currentPlan.endDate.take(10)}"
                                    else -> "Status: ${user?.subscriptionStatus ?: "Active"}"
                                }
                                Text(
                                    text = subMeta,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MintSignal.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = (currentPlan?.status ?: user?.subscriptionStatus ?: "ACTIVE").uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MintSignal,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // Daily Request Progress Bar
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Daily AI Requests",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "$usedToday / $dailyLimit used",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (progress > 0.85f) AmberSpark else MaterialTheme.colorScheme.primary
                            )
                        }
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(99.dp)),
                            color = if (progress > 0.9f) CoralAlert else ElectricCyan,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        )
                    }

                    // Bonus Quota Pill
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QuotaStatTile(
                            label = "Daily Left",
                            value = "${(dailyLimit - usedToday).coerceAtLeast(0)}",
                            accent = ElectricCyan,
                            modifier = Modifier.weight(1f)
                        )
                        QuotaStatTile(
                            label = "Bonus Credits",
                            value = "$bonusRemaining",
                            accent = MintSignal,
                            modifier = Modifier.weight(1f)
                        )
                        QuotaStatTile(
                            label = "Active Packs",
                            value = "${plansState.overview?.activePacks ?: 0}",
                            accent = AmberSpark,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    val features = currentPlan?.features?.takeIf { it.isNotEmpty() }
                        ?: user?.features.orEmpty()
                    if (features.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            features.take(8).forEach { feat ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                                ) {
                                    Text(
                                        text = feat.replace("_", " "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Theme Editor Unlock Card (from theme-editor.php / my-subscription.php)
        plansState.overview?.themeEditor?.let { themeStatus ->
            if (themeStatus.enabled) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            1.dp,
                            if (themeStatus.canUse) MintSignal.copy(alpha = 0.5f)
                            else MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.secondaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Palette,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Custom Theme Editor",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = themeStatus.message.ifBlank {
                                        if (themeStatus.canUse) "Unlocked on your account"
                                        else "One-time unlock for ${themeStatus.currencySymbol}${formatPrice(themeStatus.price)}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (themeStatus.canUse) {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = "Unlocked",
                                    tint = MintSignal
                                )
                            } else {
                                Button(
                                    onClick = { accountViewModel.unlockThemeEditor() },
                                    enabled = !plansState.actionInProgress,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("unlock_theme_editor_button")
                                ) {
                                    Text(
                                        if (themeStatus.price <= 0.0) "Unlock Free"
                                        else "Unlock ${themeStatus.currencySymbol}${formatPrice(themeStatus.price)}",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Subscription Plans Catalog
        val catalogPlans = plansState.catalog?.plans.orEmpty()
        item {
            Text(
                text = "Subscription Plans",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (catalogPlans.isEmpty() && !plansState.isLoading) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Tap the refresh icon above to load subscription plans from your server.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(catalogPlans, key = { "plan_${it.id}" }) { plan ->
                val isCurrent = plansState.overview?.currentPlan?.id == plan.id &&
                    plansState.overview?.currentPlan?.status.equals("active", ignoreCase = true)
                PlanCatalogCard(
                    plan = plan,
                    currency = currency,
                    isCurrent = isCurrent,
                    busy = plansState.actionInProgress,
                    onSubscribe = { accountViewModel.subscribeToPlan(plan.id) }
                )
            }
        }

        // Add-on Bonus Request Packs
        val addonPacks = plansState.catalog?.addonPacks.orEmpty()
        if (addonPacks.isNotEmpty()) {
            item {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Bonus Request Add-On Packs",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Stack extra AI requests on top of your daily plan limit — never expires until used.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            items(addonPacks, key = { "addon_${it.id}" }) { pack ->
                AddonPackCard(
                    pack = pack,
                    currency = currency,
                    busy = plansState.actionInProgress,
                    onBuy = { accountViewModel.buyAddonPack(pack.id) }
                )
            }
        }

        // Active / Past Add-on Purchases
        val userAddons = plansState.overview?.addons.orEmpty()
        if (userAddons.isNotEmpty()) {
            item {
                Text(
                    text = "Your Add-On Purchases",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            items(userAddons, key = { "user_addon_${it.id}" }) { item ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "${item.requestsRemaining} / ${item.bonusRequests} requests left • ${item.purchasedAt.take(10)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                        ) {
                            Text(
                                text = item.status.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }

        // Subscription History
        val subHistory = plansState.overview?.subscriptions.orEmpty()
        if (subHistory.isNotEmpty()) {
            item {
                Text(
                    text = "Subscription History",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            items(subHistory, key = { "sub_hist_${it.id}" }) { sub ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(sub.planName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "${sub.startDate.take(10)} → ${sub.endDate.take(10)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "$currency${formatPrice(sub.price)}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = sub.status.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (sub.status.equals("active", true)) MintSignal
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    // Razorpay Order & Webhook Verification Modal
    plansState.pendingPaymentOrder?.let { order ->
        RazorpayOrderDialog(
            order = order,
            currencySymbol = currency,
            busy = plansState.actionInProgress,
            onCopyOrderId = { id -> copyValue("Razorpay Order ID", id) },
            onVerifyPayment = { paymentId, signature ->
                accountViewModel.submitPaymentVerification(
                    purchaseType = order.purchaseType,
                    orderId = order.razorpayOrderId.orEmpty(),
                    paymentId = paymentId,
                    signature = signature
                )
            },
            onDismiss = { accountViewModel.dismissPendingOrder() }
        )
    }
}

@Composable
private fun QuotaStatTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PlanCatalogCard(
    plan: SubscriptionPlan,
    currency: String,
    isCurrent: Boolean,
    busy: Boolean,
    onSubscribe: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (plan.isPopular || isCurrent) 1.5.dp else 1.dp,
            color = when {
                isCurrent -> MintSignal
                plan.isPopular -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(plan.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        if (plan.isPopular) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "POPULAR",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 9.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    if (plan.description.isNotBlank()) {
                        Text(
                            text = plan.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (plan.price <= 0.0) "FREE" else "$currency${formatPrice(plan.price)}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${plan.durationDays} days • ${plan.dailyLimit}/day",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (plan.features.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    plan.features.forEach { feat ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = MintSignal,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = feat.replace("_", " "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            Button(
                onClick = onSubscribe,
                enabled = !busy && !isCurrent,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("subscribe_plan_${plan.id}")
            ) {
                Text(
                    text = when {
                        isCurrent -> "Current Active Plan"
                        plan.price <= 0.0 -> "Claim Free Plan"
                        else -> "Subscribe • $currency${formatPrice(plan.price)}"
                    },
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun AddonPackCard(
    pack: AddonPack,
    currency: String,
    busy: Boolean,
    onBuy: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            if (pack.isPopular) AmberSpark.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(AmberSpark.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Bolt, contentDescription = null, tint = AmberSpark)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(pack.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    text = "+${pack.bonusRequests} bonus AI requests" +
                        if (pack.description.isNotBlank()) " • ${pack.description}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(
                onClick = onBuy,
                enabled = !busy,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag("buy_addon_${pack.id}")
            ) {
                Icon(Icons.Default.AddShoppingCart, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    text = if (pack.price <= 0.0) "Claim" else "$currency${formatPrice(pack.price)}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun RazorpayOrderDialog(
    order: PurchaseInitResult,
    currencySymbol: String,
    busy: Boolean,
    onCopyOrderId: (String) -> Unit,
    onVerifyPayment: (paymentId: String, signature: String) -> Unit,
    onDismiss: () -> Unit
) {
    var paymentId by remember { mutableStateOf("") }
    var signature by remember { mutableStateOf("") }
    val displayAmount = order.amountPaise / 100.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Razorpay Order Ready",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = order.itemName.ifBlank { "Order created on your backend server" },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Amount: $currencySymbol${formatPrice(displayAmount)} (${order.currency})",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Order: ${order.razorpayOrderId ?: "-"}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                modifier = Modifier.weight(1f)
                            )
                            order.razorpayOrderId?.let { oid ->
                                IconButton(
                                    onClick = { onCopyOrderId(oid) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy Order ID", modifier = Modifier.size(15.dp))
                                }
                            }
                        }
                        if (!order.razorpayKeyId.isNullOrBlank()) {
                            Text(
                                text = "Key: ${order.razorpayKeyId}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Text(
                    text = "After completing Razorpay checkout, enter the payment ID and signature to verify via your server webhook:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = paymentId,
                    onValueChange = { paymentId = it },
                    label = { Text("razorpay_payment_id") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = signature,
                    onValueChange = { signature = it },
                    label = { Text("razorpay_signature") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onVerifyPayment(paymentId.trim(), signature.trim()) },
                enabled = !busy && paymentId.isNotBlank() && signature.isNotBlank()
            ) {
                Text(if (busy) "Verifying..." else "Verify Payment")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

private fun formatPrice(value: Double): String {
    return if (value % 1.0 == 0.0) {
        value.toInt().toString()
    } else {
        String.format(Locale.US, "%.2f", value)
    }
}
