package com.example.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.api.ServerApiException
import com.example.data.KeyCraftContainer
import com.example.data.model.CreatedApiKeyResult
import com.example.data.model.MySubscriptionOverview
import com.example.data.model.NotificationsFeed
import com.example.data.model.PlansCatalog
import com.example.data.model.PurchaseInitResult
import com.example.data.model.ServerApiKey
import com.example.data.model.ServerAssistant
import com.example.data.model.ServerHistoryEntry
import com.example.data.model.ServerUser
import com.razorpay.Checkout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "ServerAccountVM"

enum class AuthMode { LOGIN, REGISTER, FORGOT_PASSWORD }

data class AuthUiState(
    val isCheckingSession: Boolean = true,
    val isAuthenticated: Boolean = false,
    val currentUser: ServerUser? = null,
    val mode: AuthMode = AuthMode.LOGIN,
    val otpStep: Int = 0, // 0 = Email, 1 = Verify OTP, 2 = Complete Form
    val pendingEmail: String = "",
    val verificationToken: String = "",
    val devFallbackOtp: String? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null
)

data class PlansUiState(
    val isLoading: Boolean = false,
    val catalog: PlansCatalog? = null,
    val overview: MySubscriptionOverview? = null,
    val pendingPaymentOrder: PurchaseInitResult? = null,
    val actionInProgress: Boolean = false,
    val isVerifyingPayment: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class ServerAccountViewModel(application: Application) : AndroidViewModel(application) {
    private val container = KeyCraftContainer.getInstance(application)
    private val api = container.backendClient
    private val prefsRepo = container.preferences

    private val _authState = MutableStateFlow(AuthUiState())
    val authState: StateFlow<AuthUiState> = _authState.asStateFlow()

    private val _plansState = MutableStateFlow(PlansUiState())
    val plansState: StateFlow<PlansUiState> = _plansState.asStateFlow()

    private val _assistants = MutableStateFlow<List<ServerAssistant>>(emptyList())
    val assistants: StateFlow<List<ServerAssistant>> = _assistants.asStateFlow()

    private val _notifications = MutableStateFlow(NotificationsFeed(emptyList(), 0, 0))
    val notifications: StateFlow<NotificationsFeed> = _notifications.asStateFlow()

    private val _serverHistory = MutableStateFlow<List<ServerHistoryEntry>>(emptyList())
    val serverHistory: StateFlow<List<ServerHistoryEntry>> = _serverHistory.asStateFlow()

    private val _apiKeys = MutableStateFlow<List<ServerApiKey>>(emptyList())
    val apiKeys: StateFlow<List<ServerApiKey>> = _apiKeys.asStateFlow()

    private val _createdApiKey = MutableStateFlow<CreatedApiKeyResult?>(null)
    val createdApiKey: StateFlow<CreatedApiKeyResult?> = _createdApiKey.asStateFlow()

    init {
        restoreSession()
    }

    fun restoreSession() {
        viewModelScope.launch {
            _authState.update { it.copy(isCheckingSession = true, errorMessage = null) }
            val prefs = prefsRepo.preferencesFlow.first()
            if (prefs.authToken.isBlank()) {
                _authState.update { it.copy(isCheckingSession = false, isAuthenticated = false) }
                return@launch
            }

            try {
                val user = api.verifySession()
                _authState.update {
                    it.copy(
                        isCheckingSession = false,
                        isAuthenticated = true,
                        currentUser = user,
                        errorMessage = null
                    )
                }
                refreshDashboardData()
            } catch (e: ServerApiException) {
                if (e.isUnauthorized) {
                    prefsRepo.clearSession()
                    _authState.update {
                        it.copy(
                            isCheckingSession = false,
                            isAuthenticated = false,
                            currentUser = null,
                            errorMessage = "Session expired. Please sign in again."
                        )
                    }
                } else {
                    // Offline or transient error: keep cached session logged in so user isn't kicked out
                    _authState.update {
                        it.copy(
                            isCheckingSession = false,
                            isAuthenticated = true,
                            currentUser = ServerUser(
                                username = prefs.cachedUsername,
                                displayName = prefs.cachedDisplayName.ifBlank { prefs.cachedUsername },
                                email = prefs.cachedEmail
                            )
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Session restore fallback to cached token", e)
                _authState.update {
                    it.copy(
                        isCheckingSession = false,
                        isAuthenticated = true,
                        currentUser = ServerUser(
                            username = prefs.cachedUsername,
                            displayName = prefs.cachedDisplayName.ifBlank { prefs.cachedUsername },
                            email = prefs.cachedEmail
                        )
                    )
                }
            }
        }
    }

    fun switchAuthMode(mode: AuthMode) {
        _authState.update {
            it.copy(
                mode = mode,
                otpStep = 0,
                verificationToken = "",
                devFallbackOtp = null,
                errorMessage = null,
                infoMessage = null
            )
        }
    }

    fun clearAuthMessages() {
        _authState.update { it.copy(errorMessage = null, infoMessage = null) }
    }

    fun login(identifier: String, password: String, serverUrl: String) {
        if (identifier.isBlank() || password.isBlank()) {
            _authState.update { it.copy(errorMessage = "Enter your username/email and password.") }
            return
        }
        viewModelScope.launch {
            _authState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
            try {
                if (serverUrl.isNotBlank()) {
                    prefsRepo.setCustomBackendBaseUrl(serverUrl)
                }
                val result = api.login(identifier, password, overrideBaseUrl = serverUrl.takeIf { it.isNotBlank() })
                prefsRepo.saveSession(
                    token = result.token,
                    username = result.user.username,
                    email = result.user.email,
                    displayName = result.user.displayName
                )
                _authState.update {
                    it.copy(
                        isLoading = false,
                        isAuthenticated = true,
                        currentUser = result.user,
                        errorMessage = null,
                        infoMessage = null
                    )
                }
                refreshDashboardData()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ServerApiException) {
                if (e.statusCode in 400..499) {
                    Log.w(TAG, "Login rejected (${e.statusCode}): ${e.message}")
                } else {
                    Log.e(TAG, "Login server error (${e.statusCode})", e)
                }
                _authState.update {
                    it.copy(isLoading = false, errorMessage = e.message.ifBlank { "Login failed." })
                }
            } catch (e: Exception) {
                Log.e(TAG, "Login failed", e)
                _authState.update {
                    it.copy(isLoading = false, errorMessage = e.localizedMessage ?: "Login failed.")
                }
            }
        }
    }

    fun sendOtp(email: String, purpose: String, serverUrl: String) {
        if (email.isBlank() || !email.contains("@")) {
            _authState.update { it.copy(errorMessage = "Please enter a valid email address.") }
            return
        }
        viewModelScope.launch {
            _authState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
            try {
                if (serverUrl.isNotBlank()) {
                    prefsRepo.setCustomBackendBaseUrl(serverUrl)
                }
                val res = api.sendOtp(email, purpose, overrideBaseUrl = serverUrl.takeIf { it.isNotBlank() })
                _authState.update {
                    it.copy(
                        isLoading = false,
                        otpStep = 1,
                        pendingEmail = email.trim().lowercase(),
                        devFallbackOtp = res.devFallbackOtp,
                        infoMessage = res.message
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Send OTP failed", e)
                _authState.update {
                    it.copy(isLoading = false, errorMessage = e.localizedMessage ?: "Failed to send OTP.")
                }
            }
        }
    }

    fun verifyOtp(email: String, otp: String, purpose: String, serverUrl: String) {
        val cleaned = otp.trim()
        if (cleaned.length != 6 || !cleaned.all { it.isDigit() }) {
            _authState.update { it.copy(errorMessage = "Enter the 6-digit OTP code.") }
            return
        }
        viewModelScope.launch {
            _authState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
            try {
                val res = api.verifyOtp(email, cleaned, purpose, overrideBaseUrl = serverUrl.takeIf { it.isNotBlank() })
                _authState.update {
                    it.copy(
                        isLoading = false,
                        otpStep = 2,
                        verificationToken = res.verificationToken,
                        devFallbackOtp = null,
                        infoMessage = res.message
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Verify OTP failed", e)
                _authState.update {
                    it.copy(isLoading = false, errorMessage = e.localizedMessage ?: "OTP verification failed.")
                }
            }
        }
    }

    fun completeRegistration(
        username: String,
        displayName: String,
        phone: String,
        password: String,
        serverUrl: String
    ) {
        val state = _authState.value
        if (username.trim().length < 3) {
            _authState.update { it.copy(errorMessage = "Username must be at least 3 characters.") }
            return
        }
        if (password.length < 6) {
            _authState.update { it.copy(errorMessage = "Password must be at least 6 characters.") }
            return
        }
        viewModelScope.launch {
            _authState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
            try {
                val res = api.register(
                    username = username,
                    password = password,
                    email = state.pendingEmail,
                    phone = phone,
                    displayName = displayName,
                    verificationToken = state.verificationToken,
                    overrideBaseUrl = serverUrl.takeIf { it.isNotBlank() }
                )
                prefsRepo.saveSession(
                    token = res.token,
                    username = res.user.username,
                    email = res.user.email,
                    displayName = res.user.displayName
                )
                _authState.update {
                    it.copy(
                        isLoading = false,
                        isAuthenticated = true,
                        currentUser = res.user,
                        otpStep = 0,
                        verificationToken = "",
                        infoMessage = res.message
                    )
                }
                refreshDashboardData()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Register failed", e)
                _authState.update {
                    it.copy(isLoading = false, errorMessage = e.localizedMessage ?: "Registration failed.")
                }
            }
        }
    }

    fun completePasswordReset(newPassword: String, confirmPassword: String, serverUrl: String) {
        val state = _authState.value
        if (newPassword.length < 6) {
            _authState.update { it.copy(errorMessage = "Password must be at least 6 characters.") }
            return
        }
        if (newPassword != confirmPassword) {
            _authState.update { it.copy(errorMessage = "Passwords do not match.") }
            return
        }
        viewModelScope.launch {
            _authState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
            try {
                val msg = api.resetPassword(
                    email = state.pendingEmail,
                    verificationToken = state.verificationToken,
                    newPassword = newPassword,
                    confirmPassword = confirmPassword,
                    overrideBaseUrl = serverUrl.takeIf { it.isNotBlank() }
                )
                _authState.update {
                    it.copy(
                        isLoading = false,
                        mode = AuthMode.LOGIN,
                        otpStep = 0,
                        verificationToken = "",
                        infoMessage = msg
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Reset password failed", e)
                _authState.update {
                    it.copy(isLoading = false, errorMessage = e.localizedMessage ?: "Password reset failed.")
                }
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
            try {
                Checkout.clearUserData(getApplication())
            } catch (_: Exception) {
            }
            prefsRepo.clearSession()
            _authState.value = AuthUiState(isCheckingSession = false, isAuthenticated = false)
            _plansState.value = PlansUiState()
            _notifications.value = NotificationsFeed(emptyList(), 0, 0)
            _serverHistory.value = emptyList()
            _apiKeys.value = emptyList()
        }
    }

    // ==================== SERVER DATA SYNC ====================

    fun refreshDashboardData() {
        refreshUserQuota()
        refreshPlansAndSubscription()
        refreshAssistants()
        refreshNotifications()
        refreshServerHistory()
        refreshApiKeys()
    }

    fun refreshUserQuota() {
        viewModelScope.launch {
            try {
                val synced = api.syncSettings()
                _authState.update { it.copy(currentUser = synced) }
            } catch (e: ServerApiException) {
                if (e.isUnauthorized) logout()
            } catch (e: Exception) {
                Log.w(TAG, "Quota sync failed", e)
            }
        }
    }

    fun refreshPlansAndSubscription() {
        viewModelScope.launch {
            _plansState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val catalog = api.fetchPlansCatalog()
                val overview = api.fetchMySubscription()
                _plansState.update {
                    it.copy(
                        isLoading = false,
                        catalog = catalog,
                        overview = overview,
                        errorMessage = null
                    )
                }
                _authState.update { it.copy(currentUser = overview.user) }
            } catch (e: ServerApiException) {
                if (e.isUnauthorized) {
                    logout()
                } else {
                    _plansState.update { it.copy(isLoading = false, errorMessage = e.message) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed loading plans", e)
                _plansState.update {
                    it.copy(isLoading = false, errorMessage = e.localizedMessage ?: "Could not load plans.")
                }
            }
        }
    }

    fun subscribeToPlan(planId: Int) {
        viewModelScope.launch {
            _plansState.update { it.copy(actionInProgress = true, errorMessage = null, statusMessage = null) }
            try {
                val res = api.subscribeToPlan(planId)
                _plansState.update {
                    it.copy(
                        actionInProgress = false,
                        pendingPaymentOrder = if (res.requiresPayment) res else null,
                        statusMessage = if (res.requiresPayment) null else res.message
                    )
                }
                if (!res.requiresPayment) {
                    refreshPlansAndSubscription()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _plansState.update {
                    it.copy(actionInProgress = false, errorMessage = e.localizedMessage ?: "Subscription failed.")
                }
            }
        }
    }

    fun buyAddonPack(addonPackId: Int) {
        viewModelScope.launch {
            _plansState.update { it.copy(actionInProgress = true, errorMessage = null, statusMessage = null) }
            try {
                val res = api.buyAddonPack(addonPackId)
                _plansState.update {
                    it.copy(
                        actionInProgress = false,
                        pendingPaymentOrder = if (res.requiresPayment) res else null,
                        statusMessage = if (res.requiresPayment) null else res.message
                    )
                }
                if (!res.requiresPayment) {
                    refreshPlansAndSubscription()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _plansState.update {
                    it.copy(actionInProgress = false, errorMessage = e.localizedMessage ?: "Add-on purchase failed.")
                }
            }
        }
    }

    fun unlockThemeEditor() {
        viewModelScope.launch {
            _plansState.update { it.copy(actionInProgress = true, errorMessage = null, statusMessage = null) }
            try {
                val res = api.buyThemeEditor()
                _plansState.update {
                    it.copy(
                        actionInProgress = false,
                        pendingPaymentOrder = if (res.requiresPayment) res else null,
                        statusMessage = if (res.requiresPayment) null else res.message
                    )
                }
                if (!res.requiresPayment) {
                    refreshPlansAndSubscription()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _plansState.update {
                    it.copy(actionInProgress = false, errorMessage = e.localizedMessage ?: "Theme editor request failed.")
                }
            }
        }
    }

    fun submitPaymentVerification(
        purchaseType: String,
        orderId: String,
        paymentId: String,
        signature: String
    ) {
        if (orderId.isBlank() || paymentId.isBlank() || signature.isBlank()) {
            _plansState.update {
                it.copy(
                    actionInProgress = false,
                    isVerifyingPayment = false,
                    pendingPaymentOrder = null,
                    errorMessage = "Incomplete payment confirmation received from Razorpay."
                )
            }
            return
        }
        viewModelScope.launch {
            _plansState.update {
                it.copy(
                    actionInProgress = true,
                    isVerifyingPayment = true,
                    errorMessage = null,
                    statusMessage = "Verifying payment with server..."
                )
            }
            try {
                val msg = api.verifyPaymentWebhook(purchaseType, orderId, paymentId, signature)
                _plansState.update {
                    it.copy(
                        actionInProgress = false,
                        isVerifyingPayment = false,
                        pendingPaymentOrder = null,
                        statusMessage = msg
                    )
                }
                refreshPlansAndSubscription()
                refreshUserQuota()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _plansState.update {
                    it.copy(
                        actionInProgress = false,
                        isVerifyingPayment = false,
                        pendingPaymentOrder = null,
                        errorMessage = e.localizedMessage ?: "Payment verification failed."
                    )
                }
            }
        }
    }

    fun onRazorpayPaymentError(message: String) {
        _plansState.update {
            it.copy(
                actionInProgress = false,
                isVerifyingPayment = false,
                pendingPaymentOrder = null,
                statusMessage = null,
                errorMessage = message
            )
        }
    }

    fun dismissPendingOrder() {
        _plansState.update {
            it.copy(pendingPaymentOrder = null, actionInProgress = false, isVerifyingPayment = false)
        }
    }

    fun clearPlansFeedback() {
        _plansState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    fun refreshAssistants() {
        viewModelScope.launch {
            try {
                val list = api.fetchAssistants()
                if (list.isNotEmpty()) {
                    _assistants.value = list
                }
            } catch (e: Exception) {
                Log.w(TAG, "Fetch assistants skipped", e)
            }
        }
    }

    fun refreshNotifications() {
        viewModelScope.launch {
            try {
                _notifications.value = api.fetchNotifications()
            } catch (e: Exception) {
                Log.w(TAG, "Fetch notifications failed", e)
            }
        }
    }

    fun markNotificationRead(id: Int, dismiss: Boolean = false) {
        viewModelScope.launch {
            try {
                val unread = api.markNotificationRead(notificationId = id, dismiss = dismiss)
                _notifications.update { feed ->
                    feed.copy(
                        notifications = if (dismiss) {
                            feed.notifications.filterNot { it.id == id }
                        } else {
                            feed.notifications.map { if (it.id == id) it.copy(isRead = true) else it }
                        },
                        unreadCount = unread
                    )
                }
            } catch (e: Exception) {
                Log.w(TAG, "Mark notification read failed", e)
            }
        }
    }

    fun markAllNotificationsRead() {
        viewModelScope.launch {
            try {
                api.markNotificationRead(markAll = true)
                _notifications.update { feed ->
                    feed.copy(
                        notifications = feed.notifications.map { it.copy(isRead = true) },
                        unreadCount = 0
                    )
                }
            } catch (e: Exception) {
                Log.w(TAG, "Mark all read failed", e)
            }
        }
    }

    fun refreshServerHistory() {
        viewModelScope.launch {
            try {
                _serverHistory.value = api.fetchUserHistory(limit = 40, offset = 0)
            } catch (e: Exception) {
                Log.w(TAG, "Fetch user history failed", e)
            }
        }
    }

    fun refreshApiKeys() {
        viewModelScope.launch {
            try {
                _apiKeys.value = api.fetchApiKeys()
            } catch (e: Exception) {
                Log.w(TAG, "Fetch API keys failed", e)
            }
        }
    }

    fun createApiKey(name: String) {
        viewModelScope.launch {
            try {
                val created = api.createApiKey(name)
                _createdApiKey.value = created
                refreshApiKeys()
            } catch (e: Exception) {
                Log.e(TAG, "Create API key failed", e)
            }
        }
    }

    fun clearCreatedApiKey() {
        _createdApiKey.value = null
    }

    fun revokeApiKey(id: Int) {
        viewModelScope.launch {
            try {
                api.revokeApiKey(id)
                refreshApiKeys()
            } catch (e: Exception) {
                Log.e(TAG, "Revoke API key failed", e)
            }
        }
    }
}
