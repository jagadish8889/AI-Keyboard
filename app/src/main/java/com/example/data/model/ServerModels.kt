package com.example.data.model

data class ServerUser(
    val id: Int = 0,
    val username: String = "",
    val displayName: String = "",
    val email: String = "",
    val role: String = "user",
    val requestsToday: Int = 0,
    val dailyLimit: Int = 100,
    val bonusRequestsRemaining: Int = 0,
    val planId: Int? = null,
    val planName: String = "Free",
    val subscriptionStatus: String = "none",
    val subscriptionEndDate: String? = null,
    val features: List<String> = emptyList(),
    val themeEditor: ThemeEditorStatus? = null
)

data class AuthResult(
    val token: String,
    val user: ServerUser,
    val message: String = ""
)

data class OtpSendResult(
    val message: String,
    val expiresIn: Int = 300,
    val devFallbackOtp: String? = null,
    val warning: String? = null
)

data class OtpVerifyResult(
    val verificationToken: String,
    val message: String
)

data class SubscriptionPlan(
    val id: Int,
    val name: String,
    val description: String,
    val price: Double,
    val currency: String = "INR",
    val durationDays: Int = 30,
    val dailyLimit: Int = 100,
    val features: List<String> = emptyList(),
    val isPopular: Boolean = false
)

data class AddonPack(
    val id: Int,
    val name: String,
    val description: String,
    val price: Double,
    val bonusRequests: Int,
    val isPopular: Boolean = false
)

data class PlansCatalog(
    val plans: List<SubscriptionPlan>,
    val addonPacks: List<AddonPack>,
    val currencySymbol: String = "₹",
    val razorpayKeyId: String = ""
)

data class CurrentPlanInfo(
    val id: Int,
    val name: String,
    val price: Double,
    val dailyLimit: Int,
    val features: List<String>,
    val status: String,
    val startDate: String,
    val endDate: String,
    val daysLeft: Int,
    val isFree: Boolean
)

data class SubscriptionHistoryItem(
    val id: Int,
    val planName: String,
    val status: String,
    val startDate: String,
    val endDate: String,
    val price: Double
)

data class UserAddonPurchase(
    val id: Int,
    val name: String,
    val bonusRequests: Int,
    val requestsRemaining: Int,
    val status: String,
    val purchasedAt: String
)

data class FreePlanAvailability(
    val planId: Int?,
    val cooldownHours: Int,
    val canClaim: Boolean,
    val hoursLeft: Int,
    val message: String
)

data class ThemeEditorStatus(
    val enabled: Boolean = true,
    val unlocked: Boolean = false,
    val viaPlan: Boolean = false,
    val inTrial: Boolean = false,
    val canUse: Boolean = false,
    val price: Double = 0.0,
    val currencySymbol: String = "₹",
    val needsPayment: Boolean = false,
    val daysLeft: Int = 0,
    val message: String = ""
)

data class MySubscriptionOverview(
    val user: ServerUser,
    val currentPlan: CurrentPlanInfo?,
    val subscriptions: List<SubscriptionHistoryItem>,
    val addons: List<UserAddonPurchase>,
    val bonusRemaining: Int,
    val bonusPurchased: Int,
    val bonusConsumed: Int,
    val activePacks: Int,
    val freePlan: FreePlanAvailability?,
    val themeEditor: ThemeEditorStatus?,
    val currencySymbol: String = "₹"
)

data class PurchaseInitResult(
    val message: String,
    val requiresPayment: Boolean,
    val razorpayOrderId: String? = null,
    val razorpayKeyId: String? = null,
    val amountPaise: Int = 0,
    val currency: String = "INR",
    val itemName: String = "",
    val purchaseType: String = "plan" // "plan", "addon", "theme_editor"
)

data class ServerAssistant(
    val id: String,
    val name: String,
    val description: String,
    val icon: String,
    val systemPrompt: String
)

data class ServerNotification(
    val id: Int,
    val title: String,
    val body: String,
    val type: String,
    val actionUrl: String?,
    val actionLabel: String?,
    val isPinned: Boolean,
    val isRead: Boolean,
    val createdAt: String
)

data class NotificationsFeed(
    val notifications: List<ServerNotification>,
    val unreadCount: Int,
    val latestId: Int
)

data class ServerHistoryEntry(
    val id: Int,
    val feature: String,
    val inputText: String,
    val outputText: String,
    val tone: String?,
    val language: String?,
    val latencyMs: Int,
    val createdAt: String
)

data class ServerApiKey(
    val id: Int,
    val keyName: String,
    val maskedKey: String,
    val isActive: Boolean,
    val lastUsedAt: String?,
    val createdAt: String
)

data class CreatedApiKeyResult(
    val id: Int,
    val apiKey: String,
    val message: String,
    val warning: String
)
