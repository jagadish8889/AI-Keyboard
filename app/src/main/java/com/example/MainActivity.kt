package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        setContent {
            val viewModel: KeyCraftViewModel = viewModel()
            val accountViewModel: ServerAccountViewModel = viewModel()
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()
            val authState by accountViewModel.authState.collectAsStateWithLifecycle()
            val plansState by accountViewModel.plansState.collectAsStateWithLifecycle()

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
                    accountViewModel.refreshServerHistory()
                }
            }

            KeyCraftTheme(darkTheme = prefs.appDarkMode) {
                when {
                    authState.isCheckingSession -> {
                        SessionLoadingSplash()
                    }
                    !authState.isAuthenticated -> {
                        Scaffold(
                            contentWindowInsets = WindowInsets.safeDrawing,
                            containerColor = MaterialTheme.colorScheme.background
                        ) { innerPadding ->
                            AuthScreen(
                                accountViewModel = accountViewModel,
                                initialServerUrl = prefs.customBackendBaseUrl,
                                modifier = Modifier.padding(innerPadding)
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
                contentDescription = "KeyCraft AI",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(20.dp))
            )
            Text(
                text = "KeyCraft AI",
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

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 680.dp

        if (useNavRail) {
            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                containerColor = MaterialTheme.colorScheme.background
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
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
                contentWindowInsets = WindowInsets.safeDrawing,
                containerColor = MaterialTheme.colorScheme.background,
                bottomBar = {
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
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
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
