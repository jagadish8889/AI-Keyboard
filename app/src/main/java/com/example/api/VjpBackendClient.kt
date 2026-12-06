package com.example.api

import android.util.Log
import com.example.BuildConfig
import com.example.data.local.KeyboardPreferencesRepository
import com.example.data.model.AddonPack
import com.example.data.model.AuthResult
import com.example.data.model.CreatedApiKeyResult
import com.example.data.model.CurrentPlanInfo
import com.example.data.model.FreePlanAvailability
import com.example.data.model.MySubscriptionOverview
import com.example.data.model.NotificationsFeed
import com.example.data.model.OtpSendResult
import com.example.data.model.OtpVerifyResult
import com.example.data.model.PlansCatalog
import com.example.data.model.PurchaseInitResult
import com.example.data.model.ServerApiKey
import com.example.data.model.ServerAssistant
import com.example.data.model.ServerHistoryEntry
import com.example.data.model.ServerNotification
import com.example.data.model.ServerUser
import com.example.data.model.SubscriptionHistoryItem
import com.example.data.model.SubscriptionPlan
import com.example.data.model.ThemeEditorStatus
import com.example.data.model.UserAddonPurchase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.logging.HttpLoggingInterceptor
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

private const val TAG = "VjpBackendClient"
private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

class ServerApiException(
    val statusCode: Int,
    override val message: String,
    val isUnauthorized: Boolean = statusCode == 401
) : IOException(message)

/**
 * Full REST API client wired directly to the user's PHP backend server
 * (default: https://ai.vjpinfotech.in/api).
 */
class VjpBackendClient(
    private val prefsRepo: KeyboardPreferencesRepository
) {

    private val client: OkHttpClient by lazy {
        val builder = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)

        if (BuildConfig.DEBUG) {
            val logging = HttpLoggingInterceptor { msg -> Log.d(TAG, msg) }.apply {
                level = HttpLoggingInterceptor.Level.BASIC
                redactHeader("Authorization")
            }
            builder.addInterceptor(logging)
        }
        builder.build()
    }

    private suspend fun baseUrl(): String {
        val raw = prefsRepo.preferencesFlow.first().customBackendBaseUrl.trim().trimEnd('/')
        if (raw.isEmpty()) return "https://ai.vjpinfotech.in/api"
        return if (raw.endsWith("/api")) raw else "$raw/api"
    }

    private suspend fun authToken(): String {
        return prefsRepo.preferencesFlow.first().authToken.trim()
    }

    private suspend fun executeRequest(
        endpoint: String,
        method: String = "GET",
        body: JSONObject? = null,
        requireAuth: Boolean = true,
        overrideBaseUrl: String? = null
    ): JSONObject = withContext(Dispatchers.IO) {
        val base = overrideBaseUrl?.trim()?.trimEnd('/')?.let {
            if (it.endsWith("/api")) it else "$it/api"
        } ?: baseUrl()

        if (!base.startsWith("http://") && !base.startsWith("https://")) {
            throw ServerApiException(0, "Server URL must start with https:// or http://")
        }

        val cleanEndpoint = if (endpoint.startsWith("/")) endpoint else "/$endpoint"
        val url = "$base$cleanEndpoint"

        val reqBuilder = Request.Builder()
            .url(url)
            .header("Accept", "application/json")

        if (requireAuth) {
            val token = authToken()
            if (token.isEmpty()) {
                throw ServerApiException(401, "Please sign in to continue.", isUnauthorized = true)
            }
            reqBuilder.header("Authorization", "Bearer $token")
        }

        when (method.uppercase()) {
            "POST" -> reqBuilder.post((body ?: JSONObject()).toString().toRequestBody(JSON_MEDIA))
            "DELETE" -> reqBuilder.delete()
            else -> reqBuilder.get()
        }

        val maxAttempts = if (method.equals("GET", ignoreCase = true) || endpoint.endsWith("chat.php") ||
            endpoint.endsWith("generate.php") || endpoint.endsWith("tone.php") ||
            endpoint.endsWith("reply.php") || endpoint.endsWith("translate.php") ||
            endpoint.endsWith("rephrase.php") || endpoint.endsWith("expand.php") ||
            endpoint.endsWith("shorten.php") || endpoint.endsWith("summarize.php")
        ) 2 else 1

        var lastException: ServerApiException? = null
        for (attempt in 1..maxAttempts) {
            client.newCall(reqBuilder.build()).execute().use { response ->
                val raw = response.body?.string().orEmpty().trim()
                val parsed = try {
                    if (raw.startsWith("{")) JSONObject(raw) else JSONObject()
                } catch (_: Exception) {
                    JSONObject()
                }

                val isSuccess = parsed.optBoolean("success", response.isSuccessful)
                if (response.isSuccessful && isSuccess) {
                    return@withContext parsed
                }

                val errMsg = parsed.optString("error")
                    .ifBlank { parsed.optString("message") }
                    .ifBlank {
                        if (raw.isNotBlank() && !raw.startsWith("<")) raw.take(180)
                        else "Server error (HTTP ${response.code})"
                    }

                val friendlyMsg = if (response.code == 503 && errMsg.contains("HTTP 500", ignoreCase = true)) {
                    "$errMsg. Your backend server's configured upstream AI API returned an internal error (500) — check the AI provider settings on your server or tap Retry."
                } else {
                    errMsg
                }

                lastException = ServerApiException(
                    statusCode = response.code,
                    message = friendlyMsg,
                    isUnauthorized = response.code == 401
                )

                // Retry once on transient 502/503/504 errors (PHP backend only increments quota on success)
                if (attempt < maxAttempts && response.code in listOf(502, 503, 504)) {
                    delay(750L)
                } else {
                    throw lastException!!
                }
            }
        }
        throw lastException ?: ServerApiException(500, "Unknown server error")
    }

    // ==================== AUTH ENDPOINTS ====================

    suspend fun login(identifier: String, password: String, overrideBaseUrl: String? = null): AuthResult {
        val body = JSONObject().apply {
            put("username", identifier.trim())
            put("email", identifier.trim())
            put("password", password)
        }
        val json = executeRequest("/login.php", "POST", body, requireAuth = false, overrideBaseUrl = overrideBaseUrl)
        val dataObj = json.optJSONObject("data") ?: json
        val token = dataObj.optString("token").ifBlank { json.optString("token") }
        val userObj = dataObj.optJSONObject("user") ?: json.optJSONObject("user")
            ?: throw ServerApiException(500, "Invalid login response: missing user object")
        return AuthResult(
            token = token,
            user = parseUser(userObj),
            message = json.optString("message", "Welcome back!")
        )
    }

    suspend fun sendOtp(email: String, purpose: String, overrideBaseUrl: String? = null): OtpSendResult {
        val body = JSONObject().apply {
            put("email", email.trim().lowercase())
            put("purpose", purpose)
        }
        val json = executeRequest("/send-otp.php", "POST", body, requireAuth = false, overrideBaseUrl = overrideBaseUrl)
        return OtpSendResult(
            message = json.optString("message", "OTP sent to your email"),
            expiresIn = json.optInt("expires_in", 300),
            devFallbackOtp = json.optString("otp").takeIf { it.isNotBlank() },
            warning = json.optString("warning").takeIf { it.isNotBlank() }
        )
    }

    suspend fun verifyOtp(email: String, otp: String, purpose: String, overrideBaseUrl: String? = null): OtpVerifyResult {
        val body = JSONObject().apply {
            put("email", email.trim().lowercase())
            put("otp", otp.trim())
            put("purpose", purpose)
        }
        val json = executeRequest("/verify-otp.php", "POST", body, requireAuth = false, overrideBaseUrl = overrideBaseUrl)
        val dataObj = json.optJSONObject("data")
        val verificationToken = dataObj?.optString("verification_token").orEmpty()
            .ifBlank { json.optString("verification_token") }
            .ifBlank { json.optString("token") }
        if (verificationToken.isBlank()) {
            throw ServerApiException(500, "Verification token missing from server response.")
        }
        return OtpVerifyResult(
            verificationToken = verificationToken,
            message = json.optString("message", "OTP verified successfully")
        )
    }

    suspend fun register(
        username: String,
        password: String,
        email: String,
        phone: String,
        displayName: String,
        verificationToken: String,
        overrideBaseUrl: String? = null
    ): AuthResult {
        val body = JSONObject().apply {
            put("username", username.trim())
            put("password", password)
            put("email", email.trim().lowercase())
            put("phone", phone.trim())
            put("display_name", displayName.trim().ifEmpty { username.trim() })
            put("verification_token", verificationToken)
        }
        val json = executeRequest("/register.php", "POST", body, requireAuth = false, overrideBaseUrl = overrideBaseUrl)
        val dataObj = json.optJSONObject("data") ?: json
        val token = dataObj.optString("token").ifBlank { json.optString("token") }
        val userObj = dataObj.optJSONObject("user") ?: json.optJSONObject("user")
            ?: throw ServerApiException(500, "Registration response missing user object")
        return AuthResult(
            token = token,
            user = parseUser(userObj),
            message = json.optString("message", "Account created!")
        )
    }

    suspend fun resetPassword(
        email: String,
        verificationToken: String,
        newPassword: String,
        confirmPassword: String,
        overrideBaseUrl: String? = null
    ): String {
        val body = JSONObject().apply {
            put("email", email.trim().lowercase())
            put("verification_token", verificationToken)
            put("new_password", newPassword)
            put("confirm_password", confirmPassword)
        }
        val json = executeRequest("/reset-password.php", "POST", body, requireAuth = false, overrideBaseUrl = overrideBaseUrl)
        return json.optString("message", "Password reset successfully!")
    }

    suspend fun verifySession(): ServerUser {
        val json = executeRequest("/verify.php", "GET", requireAuth = true)
        val userObj = json.optJSONObject("data")?.optJSONObject("user")
            ?: json.optJSONObject("user")
            ?: throw ServerApiException(500, "Invalid verify response")
        return parseUser(userObj)
    }

    suspend fun syncSettings(): ServerUser {
        val json = executeRequest("/sync-settings.php", "GET", requireAuth = true)
        val userObj = json.optJSONObject("data")?.optJSONObject("user")
            ?: throw ServerApiException(500, "Invalid sync-settings response")
        return parseUser(userObj)
    }

    // ==================== AI KEYBOARD ENDPOINTS ====================

    suspend fun aiGenerate(text: String, language: String = "en"): String {
        val body = JSONObject().apply {
            put("text", text)
            put("language", language)
        }
        val json = executeRequest("/generate.php", "POST", body)
        return json.optJSONObject("data")?.optString("generated").orEmpty()
    }

    suspend fun aiRewrite(text: String, language: String = "en"): String {
        val body = JSONObject().apply {
            put("text", text)
            put("language", language)
        }
        val json = executeRequest("/rewrite.php", "POST", body)
        return json.optJSONObject("data")?.optString("rewritten").orEmpty()
    }

    suspend fun aiRephrase(text: String): String {
        val body = JSONObject().apply { put("text", text) }
        val json = executeRequest("/rephrase.php", "POST", body)
        return json.optJSONObject("data")?.optString("rephrased").orEmpty()
    }

    suspend fun aiTone(text: String, tone: String, language: String = "en"): String {
        val body = JSONObject().apply {
            put("text", text)
            put("tone", tone.take(100))
            put("language", language)
        }
        val json = executeRequest("/tone.php", "POST", body)
        return json.optJSONObject("data")?.optString("generated").orEmpty()
    }

    suspend fun aiReply(message: String, language: String = "en"): String {
        val body = JSONObject().apply {
            put("message", message)
            put("language", language)
        }
        val json = executeRequest("/reply.php", "POST", body)
        return json.optJSONObject("data")?.optString("reply").orEmpty()
    }

    suspend fun aiTranslate(text: String, sourceLang: String = "auto", targetLang: String): String {
        val body = JSONObject().apply {
            put("text", text)
            put("source_lang", sourceLang)
            put("target_lang", targetLang)
        }
        val json = executeRequest("/translate.php", "POST", body)
        return json.optJSONObject("data")?.optString("translated").orEmpty()
    }

    suspend fun aiExpand(text: String): String {
        val body = JSONObject().apply { put("text", text) }
        val json = executeRequest("/expand.php", "POST", body)
        return json.optJSONObject("data")?.optString("expanded").orEmpty()
    }

    suspend fun aiShorten(text: String): String {
        val body = JSONObject().apply { put("text", text) }
        val json = executeRequest("/shorten.php", "POST", body)
        return json.optJSONObject("data")?.optString("shortened").orEmpty()
    }

    suspend fun aiSummarize(text: String, style: String = "short"): String {
        val body = JSONObject().apply {
            put("text", text)
            put("style", style)
        }
        val json = executeRequest("/summarize.php", "POST", body)
        return json.optJSONObject("data")?.optString("summary").orEmpty()
    }

    suspend fun aiExplain(text: String): String {
        val body = JSONObject().apply { put("text", text) }
        val json = executeRequest("/explain.php", "POST", body)
        return json.optJSONObject("data")?.optString("explained").orEmpty()
    }

    suspend fun aiChat(
        message: String,
        assistantType: String,
        systemPrompt: String,
        history: List<Pair<Boolean, String>>
    ): String {
        val cleanHistory = sanitizeAlternatingHistory(history)
        val historyArray = JSONArray().apply {
            cleanHistory.forEach { (isUser, content) ->
                put(
                    JSONObject().apply {
                        put("role", if (isUser) "user" else "assistant")
                        put("content", content.take(800))
                    }
                )
            }
        }
        val body = JSONObject().apply {
            put("message", message.trim())
            if (assistantType.isNotBlank()) put("assistant_type", assistantType.trim())
            if (systemPrompt.isNotBlank()) put("system_prompt", systemPrompt.trim().take(600))
            put("history", historyArray)
        }

        return try {
            val json = executeRequest("/chat.php", "POST", body)
            json.optJSONObject("data")?.optString("message").orEmpty()
        } catch (e: ServerApiException) {
            // Some upstream custom LLM APIs reject multi-turn history or custom system_prompt with HTTP 500.
            // If we sent extra context, retry once with a minimal single-turn payload before failing.
            val hadExtraContext = cleanHistory.isNotEmpty() || systemPrompt.isNotBlank() || assistantType.isNotBlank()
            if (e.statusCode >= 500 && hadExtraContext) {
                Log.w(TAG, "chat.php returned ${e.statusCode}; retrying with minimal single-turn payload")
                val minimalBody = JSONObject().apply {
                    put("message", message.trim())
                    put("assistant_type", "")
                    put("system_prompt", "")
                    put("history", JSONArray())
                }
                val fallbackJson = executeRequest("/chat.php", "POST", minimalBody)
                fallbackJson.optJSONObject("data")?.optString("message").orEmpty()
            } else {
                throw e
            }
        }
    }

    /**
     * Ensures chat history strictly alternates user -> assistant pairs and never ends with an
     * unanswered user turn (which causes HTTP 400/500 on many upstream LLM APIs).
     */
    private fun sanitizeAlternatingHistory(rawHistory: List<Pair<Boolean, String>>): List<Pair<Boolean, String>> {
        val cleaned = mutableListOf<Pair<Boolean, String>>()
        for ((isUser, content) in rawHistory.takeLast(12)) {
            val text = content.trim()
            if (text.isEmpty()) continue
            if (cleaned.isEmpty()) {
                if (!isUser) continue // Always start history with a user message
                cleaned.add(true to text)
            } else {
                val lastIsUser = cleaned.last().first
                if (lastIsUser == isUser) {
                    // Replace consecutive duplicate-role turn to preserve strict alternation
                    cleaned[cleaned.lastIndex] = isUser to text
                } else {
                    cleaned.add(isUser to text)
                }
            }
        }
        // History sent to chat.php must end on an assistant turn because chat.php appends the new user message
        while (cleaned.isNotEmpty() && cleaned.last().first) {
            cleaned.removeAt(cleaned.lastIndex)
        }
        return cleaned.takeLast(6)
    }

    suspend fun fetchAssistants(): List<ServerAssistant> {
        val json = executeRequest("/assistants.php", "GET", requireAuth = true)
        val arr = json.optJSONObject("data")?.optJSONArray("assistants") ?: return emptyList()
        return (0 until arr.length()).map { idx ->
            val obj = arr.getJSONObject(idx)
            ServerAssistant(
                id = obj.optString("id"),
                name = obj.optString("name"),
                description = obj.optString("description"),
                icon = obj.optString("icon", "✨"),
                systemPrompt = obj.optString("system_prompt")
            )
        }
    }

    // ==================== PLANS, ADD-ONS, SUBSCRIPTION & THEME EDITOR ====================

    suspend fun fetchPlansCatalog(): PlansCatalog {
        val json = executeRequest("/plans.php", "GET", requireAuth = false)
        val plansArr = json.optJSONArray("plans") ?: json.optJSONArray("data") ?: JSONArray()
        val plans = (0 until plansArr.length()).map { idx ->
            val obj = plansArr.getJSONObject(idx)
            SubscriptionPlan(
                id = obj.optInt("id"),
                name = obj.optString("name"),
                description = obj.optString("description"),
                price = obj.optDouble("price", 0.0),
                currency = obj.optString("currency", "INR"),
                durationDays = obj.optInt("duration_days", 30),
                dailyLimit = obj.optInt("daily_limit", 100),
                features = parseStringList(obj.optJSONArray("features")),
                isPopular = obj.optBoolean("is_popular", false)
            )
        }

        val addonsArr = json.optJSONArray("addon_packs") ?: JSONArray()
        val addons = (0 until addonsArr.length()).map { idx ->
            val obj = addonsArr.getJSONObject(idx)
            AddonPack(
                id = obj.optInt("id"),
                name = obj.optString("name"),
                description = obj.optString("description"),
                price = obj.optDouble("price", 0.0),
                bonusRequests = obj.optInt("bonus_requests", 0),
                isPopular = obj.optBoolean("is_popular", false)
            )
        }

        return PlansCatalog(
            plans = plans,
            addonPacks = addons,
            currencySymbol = json.optString("currency_symbol", "₹"),
            razorpayKeyId = json.optString("razorpay_key_id", "")
        )
    }

    suspend fun fetchMySubscription(): MySubscriptionOverview {
        val json = executeRequest("/my-subscription.php", "GET", requireAuth = true)
        val root = json.optJSONObject("data") ?: json
        val user = root.optJSONObject("user")?.let { parseUser(it) } ?: ServerUser()
        val currentPlanObj = root.optJSONObject("current_plan")
        val currentPlan = currentPlanObj?.let { p ->
            CurrentPlanInfo(
                id = p.optInt("id"),
                name = p.optString("name"),
                price = p.optDouble("price", 0.0),
                dailyLimit = p.optInt("daily_limit", 100),
                features = parseStringList(p.optJSONArray("features")),
                status = p.optString("status", "active"),
                startDate = p.optString("start_date"),
                endDate = p.optString("end_date"),
                daysLeft = p.optInt("days_left", 0),
                isFree = p.optBoolean("is_free", false)
            )
        }

        val subsArr = root.optJSONArray("subscriptions") ?: JSONArray()
        val subs = (0 until subsArr.length()).map { idx ->
            val obj = subsArr.getJSONObject(idx)
            SubscriptionHistoryItem(
                id = obj.optInt("id"),
                planName = obj.optString("plan_name").ifBlank { obj.optString("name", "Plan") },
                status = obj.optString("status"),
                startDate = obj.optString("start_date"),
                endDate = obj.optString("end_date"),
                price = obj.optDouble("price", obj.optDouble("plan_price", 0.0))
            )
        }

        val addonsArr = root.optJSONArray("addons") ?: JSONArray()
        val addons = (0 until addonsArr.length()).map { idx ->
            val obj = addonsArr.getJSONObject(idx)
            UserAddonPurchase(
                id = obj.optInt("id"),
                name = obj.optString("name").ifBlank { obj.optString("pack_name", "Add-on Pack") },
                bonusRequests = obj.optInt("bonus_requests", 0),
                requestsRemaining = obj.optInt("requests_remaining", 0),
                status = obj.optString("status", "active"),
                purchasedAt = obj.optString("purchased_at")
            )
        }

        val bonusObj = root.optJSONObject("bonus")
        val freeObj = root.optJSONObject("free_plan")
        val freePlan = freeObj?.let { f ->
            FreePlanAvailability(
                planId = if (f.isNull("plan_id")) null else f.optInt("plan_id"),
                cooldownHours = f.optInt("cooldown_hours", 24),
                canClaim = f.optBoolean("can_claim", false),
                hoursLeft = f.optInt("hours_left", 0),
                message = f.optString("message")
            )
        }

        val themeEditor = root.optJSONObject("theme_editor")?.let { parseThemeEditor(it) }

        return MySubscriptionOverview(
            user = user.copy(themeEditor = themeEditor ?: user.themeEditor),
            currentPlan = currentPlan,
            subscriptions = subs,
            addons = addons,
            bonusRemaining = bonusObj?.optInt("remaining", user.bonusRequestsRemaining) ?: user.bonusRequestsRemaining,
            bonusPurchased = bonusObj?.optInt("purchased", 0) ?: 0,
            bonusConsumed = bonusObj?.optInt("consumed", 0) ?: 0,
            activePacks = bonusObj?.optInt("active_packs", 0) ?: 0,
            freePlan = freePlan,
            themeEditor = themeEditor,
            currencySymbol = root.optString("currency_symbol", "₹")
        )
    }

    suspend fun subscribeToPlan(planId: Int): PurchaseInitResult {
        val body = JSONObject().apply { put("plan_id", planId) }
        val json = executeRequest("/subscribe.php", "POST", body)
        val data = json.optJSONObject("data") ?: json
        return PurchaseInitResult(
            message = data.optString("message").ifBlank { json.optString("message", "Subscription updated") },
            requiresPayment = data.optBoolean("requires_payment", false),
            razorpayOrderId = data.optString("razorpay_order_id").takeIf { it.isNotBlank() },
            razorpayKeyId = data.optString("razorpay_key_id").takeIf { it.isNotBlank() },
            amountPaise = data.optInt("amount", 0),
            currency = data.optString("currency", "INR"),
            itemName = data.optString("plan_name", "Subscription Plan"),
            purchaseType = "plan"
        )
    }

    suspend fun buyAddonPack(addonPackId: Int): PurchaseInitResult {
        val body = JSONObject().apply { put("addon_pack_id", addonPackId) }
        val json = executeRequest("/buy-addon.php", "POST", body)
        val data = json.optJSONObject("data") ?: json
        return PurchaseInitResult(
            message = data.optString("message").ifBlank { json.optString("message", "Add-on initiated") },
            requiresPayment = data.optBoolean("requires_payment", false),
            razorpayOrderId = data.optString("razorpay_order_id").takeIf { it.isNotBlank() },
            razorpayKeyId = data.optString("razorpay_key_id").takeIf { it.isNotBlank() },
            amountPaise = data.optInt("amount", 0),
            currency = data.optString("currency", "INR"),
            itemName = data.optString("plan_name", "Bonus Add-on Pack"),
            purchaseType = "addon"
        )
    }

    suspend fun buyThemeEditor(): PurchaseInitResult {
        val json = executeRequest("/buy-theme-editor.php", "POST", JSONObject())
        val data = json.optJSONObject("data") ?: json
        return PurchaseInitResult(
            message = data.optString("message").ifBlank { json.optString("message", "Theme editor status updated") },
            requiresPayment = data.optBoolean("requires_payment", false),
            razorpayOrderId = data.optString("razorpay_order_id").takeIf { it.isNotBlank() },
            razorpayKeyId = data.optString("razorpay_key_id").takeIf { it.isNotBlank() },
            amountPaise = data.optInt("amount", 0),
            currency = data.optString("currency", "INR"),
            itemName = data.optString("plan_name", "Theme Editor"),
            purchaseType = "theme_editor"
        )
    }

    suspend fun verifyPaymentWebhook(
        purchaseType: String,
        orderId: String,
        paymentId: String,
        signature: String
    ): String {
        val endpoint = when (purchaseType) {
            "addon" -> "/addon-webhook.php"
            "theme_editor" -> "/theme-editor-webhook.php"
            else -> "/payment-webhook.php"
        }
        val body = JSONObject().apply {
            put("razorpay_order_id", orderId)
            put("razorpay_payment_id", paymentId)
            put("razorpay_signature", signature)
        }
        val json = executeRequest(endpoint, "POST", body, requireAuth = false)
        return json.optString("message", "Payment verified!")
    }

    // ==================== NOTIFICATIONS, HISTORY & API KEYS ====================

    suspend fun fetchNotifications(sinceId: Int = 0, limit: Int = 50): NotificationsFeed {
        val json = executeRequest("/notifications.php?since_id=$sinceId&limit=$limit", "GET", requireAuth = true)
        val root = json.optJSONObject("data") ?: json
        val arr = root.optJSONArray("notifications") ?: JSONArray()
        val list = (0 until arr.length()).map { idx ->
            val obj = arr.getJSONObject(idx)
            ServerNotification(
                id = obj.optInt("id"),
                title = obj.optString("title"),
                body = obj.optString("body"),
                type = obj.optString("type", "info"),
                actionUrl = obj.optString("action_url").takeIf { it.isNotBlank() },
                actionLabel = obj.optString("action_label").takeIf { it.isNotBlank() },
                isPinned = obj.optBoolean("is_pinned", false) || obj.optInt("is_pinned", 0) == 1,
                isRead = obj.optBoolean("is_read", false) || obj.optInt("is_read", 0) == 1,
                createdAt = obj.optString("sent_at").ifBlank { obj.optString("created_at") }
            )
        }
        return NotificationsFeed(
            notifications = list,
            unreadCount = root.optInt("unread", 0),
            latestId = root.optInt("latest_id", 0)
        )
    }

    suspend fun markNotificationRead(notificationId: Int? = null, markAll: Boolean = false, dismiss: Boolean = false): Int {
        val body = JSONObject().apply {
            if (markAll) {
                put("all", true)
            } else if (notificationId != null) {
                put("notification_id", notificationId)
                if (dismiss) put("dismiss", true)
            }
        }
        val json = executeRequest("/notification-read.php", "POST", body)
        return json.optJSONObject("data")?.optInt("unread", 0) ?: json.optInt("unread", 0)
    }

    suspend fun fetchUserHistory(limit: Int = 30, offset: Int = 0): List<ServerHistoryEntry> {
        val json = executeRequest("/user-history.php?limit=$limit&offset=$offset", "GET", requireAuth = true)
        val arr = json.optJSONArray("data") ?: return emptyList()
        return (0 until arr.length()).map { idx ->
            val obj = arr.getJSONObject(idx)
            ServerHistoryEntry(
                id = obj.optInt("id"),
                feature = obj.optString("feature"),
                inputText = obj.optString("input_text").ifBlank { obj.optString("input") },
                outputText = obj.optString("output_text").ifBlank { obj.optString("output") },
                tone = obj.optString("tone").takeIf { it.isNotBlank() && it != "null" },
                language = obj.optString("language").takeIf { it.isNotBlank() && it != "null" },
                latencyMs = obj.optInt("ai_latency_ms", 0),
                createdAt = obj.optString("created_at")
            )
        }
    }

    suspend fun fetchApiKeys(): List<ServerApiKey> {
        val json = executeRequest("/keys.php", "GET", requireAuth = true)
        val arr = json.optJSONArray("keys") ?: return emptyList()
        return (0 until arr.length()).map { idx ->
            val obj = arr.getJSONObject(idx)
            ServerApiKey(
                id = obj.optInt("id"),
                keyName = obj.optString("key_name", "Key"),
                maskedKey = obj.optString("api_key_masked").ifBlank { obj.optString("api_key") },
                isActive = obj.optInt("is_active", 1) == 1 || obj.optBoolean("is_active", true),
                lastUsedAt = obj.optString("last_used_at").takeIf { it.isNotBlank() && it != "null" },
                createdAt = obj.optString("created_at")
            )
        }
    }

    suspend fun createApiKey(name: String): CreatedApiKeyResult {
        val body = JSONObject().apply { put("name", name.trim().ifEmpty { "Android App" }) }
        val json = executeRequest("/keys.php", "POST", body)
        return CreatedApiKeyResult(
            id = json.optInt("id"),
            apiKey = json.optString("api_key"),
            message = json.optString("message", "API key created"),
            warning = json.optString("warning", "Save this key now.")
        )
    }

    suspend fun revokeApiKey(id: Int): String {
        val json = executeRequest("/keys.php?id=$id", "DELETE", requireAuth = true)
        return json.optString("message", "API key revoked")
    }

    // ==================== PARSERS ====================

    private fun parseUser(obj: JSONObject): ServerUser {
        return ServerUser(
            id = obj.optInt("id", 0),
            username = obj.optString("username"),
            displayName = obj.optString("display_name").ifBlank { obj.optString("username") },
            email = obj.optString("email"),
            role = obj.optString("role", "user"),
            requestsToday = obj.optInt("requests_today", 0),
            dailyLimit = obj.optInt("daily_limit", 100),
            bonusRequestsRemaining = obj.optInt("bonus_requests_remaining", 0),
            planId = if (obj.has("plan_id") && !obj.isNull("plan_id")) obj.optInt("plan_id") else null,
            planName = obj.optString("plan_name", "Free"),
            subscriptionStatus = obj.optString("subscription_status", "none"),
            subscriptionEndDate = obj.optString("subscription_end_date").takeIf { it.isNotBlank() && it != "null" },
            features = parseStringList(obj.optJSONArray("features")),
            themeEditor = obj.optJSONObject("theme_editor")?.let { parseThemeEditor(it) }
        )
    }

    private fun parseThemeEditor(obj: JSONObject): ThemeEditorStatus {
        return ThemeEditorStatus(
            enabled = obj.optBoolean("enabled", true),
            unlocked = obj.optBoolean("unlocked", false),
            viaPlan = obj.optBoolean("via_plan", false),
            inTrial = obj.optBoolean("in_trial", false),
            canUse = obj.optBoolean("can_use", false),
            price = obj.optDouble("price", 0.0),
            currencySymbol = obj.optString("currency_symbol", "₹"),
            needsPayment = obj.optBoolean("needs_payment", false),
            daysLeft = obj.optInt("days_left", 0),
            message = obj.optString("message")
        )
    }

    private fun parseStringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { idx ->
            arr.optString(idx).takeIf { it.isNotBlank() }
        }
    }
}
