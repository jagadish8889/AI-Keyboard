package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ComposerMode
import com.example.data.model.ServerUser
import com.example.ui.keyboard.AiKeyboardDock
import com.example.ui.theme.AmberSpark
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.KeyboardThemePreset
import com.example.ui.theme.MintSignal
import com.example.viewmodel.KeyCraftViewModel
import kotlinx.coroutines.delay

@Composable
fun KeyboardWorkbenchScreen(
    viewModel: KeyCraftViewModel,
    currentUser: ServerUser?,
    unreadNotifications: Int,
    onOpenPlans: () -> Unit,
    onOpenNotifications: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.keyboardState.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val allTones by viewModel.allTones.collectAsStateWithLifecycle()
    val savedSnippets by viewModel.savedSnippets.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val keyboardTheme = remember(prefs.themeId) { KeyboardThemePreset.fromId(prefs.themeId) }
    var showAddToneDialog by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.statusBanner) {
        if (uiState.statusBanner != null) {
            delay(2200)
            viewModel.clearStatusBanner()
        }
    }

    fun copyToClipboard(text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("KeyCraft AI", text))
        Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Compact Top Studio Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(keyboardTheme.aiAccentStart, keyboardTheme.aiAccentEnd)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Column {
                    Text(
                        text = "KeyCraft AI",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = currentUser?.let { "${it.planName} • @${it.username}" } ?: "Live Server Keyboard",
                        style = MaterialTheme.typography.bodySmall,
                        color = MintSignal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = onOpenPlans,
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.testTag("keyboard_quota_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Default.Bolt,
                            contentDescription = "Server AI Quota",
                            tint = AmberSpark,
                            modifier = Modifier.size(15.dp)
                        )
                        val quotaText = currentUser?.let {
                            val bonus = if (it.bonusRequestsRemaining > 0) " +${it.bonusRequestsRemaining}" else ""
                            "${it.requestsToday}/${it.dailyLimit}$bonus"
                        } ?: "Plans"
                        Text(
                            text = quotaText,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Box {
                    Surface(
                        onClick = onOpenNotifications,
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("keyboard_notifications_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Notifications,
                                contentDescription = "Notifications",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (unreadNotifications > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(CoralAlert),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (unreadNotifications > 9) "9+" else unreadNotifications.toString(),
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // Composer Mode Switcher (Chat Reply / Email / Document)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ComposerMode.entries.forEach { mode ->
                val active = uiState.composerMode == mode
                Surface(
                    onClick = { viewModel.switchComposerMode(mode) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    else MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        1.dp,
                        if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("composer_mode_${mode.name.lowercase()}")
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (active) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }

        // Status Feedback Pill
        AnimatedVisibility(visible = uiState.statusBanner != null) {
            uiState.statusBanner?.let { banner ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MintSignal.copy(alpha = 0.15f),
                    border = BorderStroke(1.dp, MintSignal.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = banner,
                        style = MaterialTheme.typography.labelMedium,
                        color = MintSignal,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Live Interactive Writing Canvas above the Keyboard
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            if (uiState.composerMode == ComposerMode.CHAT_REPLY) {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(uiState.demoMessages, key = { it.id }) { msg ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (msg.isOutgoing) Arrangement.End else Arrangement.Start
                        ) {
                            Surface(
                                shape = RoundedCornerShape(
                                    topStart = 16.dp,
                                    topEnd = 16.dp,
                                    bottomStart = if (msg.isOutgoing) 16.dp else 4.dp,
                                    bottomEnd = if (msg.isOutgoing) 4.dp else 16.dp
                                ),
                                color = if (msg.isOutgoing) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                modifier = Modifier.fillMaxWidth(0.86f)
                            ) {
                                Column(modifier = Modifier.padding(11.dp)) {
                                    Text(
                                        text = if (msg.isOutgoing) "You" else "${msg.badge} • Incoming message (tap AI → Reply)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (msg.isOutgoing) {
                                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        }
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = msg.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (msg.isOutgoing) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Active Editable Draft Box (typed into via our custom KeyCraft AI Keyboard OR paste/edit)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (uiState.composerMode != ComposerMode.CHAT_REPLY) Modifier.weight(1f)
                        else Modifier
                    )
                    .padding(bottom = 8.dp)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = when (uiState.composerMode) {
                                ComposerMode.CHAT_REPLY -> "Active Message Draft"
                                ComposerMode.EMAIL_DRAFT -> "Email Composer Draft"
                                ComposerMode.FREE_NOTE -> "Smart Document Pad"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            val words = remember(uiState.draftText) {
                                uiState.draftText.trim().split(Regex("\\s+")).count { it.isNotBlank() }
                            }
                            Text(
                                text = "$words words",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            IconButton(
                                onClick = {
                                    if (uiState.draftText.isNotBlank()) copyToClipboard(uiState.draftText)
                                },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    Icons.Default.ContentCopy,
                                    contentDescription = "Copy draft",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            IconButton(
                                onClick = { viewModel.clearDraft() },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    Icons.Default.DeleteSweep,
                                    contentDescription = "Clear draft",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            if (uiState.draftText.isEmpty()) {
                                Text(
                                    text = uiState.composerMode.hint,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                )
                            }
                            BasicTextField(
                                value = uiState.draftText,
                                onValueChange = { viewModel.updateDraftText(it) },
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                maxLines = if (uiState.composerMode == ComposerMode.CHAT_REPLY) 4 else 10,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("composer_draft_input")
                            )
                        }

                        if (uiState.composerMode == ComposerMode.CHAT_REPLY) {
                            Surface(
                                onClick = { viewModel.sendDemoMessage() },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("composer_send_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = "Send message",
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Docked KeyCraft AI Keyboard (AI button prominently on the top-right!)
        AiKeyboardDock(
            uiState = uiState,
            theme = keyboardTheme,
            showNumberRow = prefs.showNumberRow,
            hapticEnabled = prefs.hapticFeedback,
            allTones = allTones,
            selectedTargetCodes = prefs.selectedTranslateCodes,
            pinnedLanguageCodes = prefs.pinnedLanguageCodes,
            savedSnippets = savedSnippets,
            onTypeChar = { viewModel.typeCharacter(it) },
            onSpace = { viewModel.typeSpace() },
            onBackspace = { viewModel.backspace() },
            onToggleShift = { viewModel.toggleShift() },
            onEnter = { viewModel.sendDemoMessage() },
            onUndo = { viewModel.undoDraft() },
            onSetDeckMode = { viewModel.setDeckMode(it) },
            onToggleAiDeck = { viewModel.toggleAiDeck() },
            onTriggerAiAction = { viewModel.triggerAiAction(it) },
            onSelectTone = { viewModel.runToneTransform(it) },
            onOpenAddCustomTone = { showAddToneDialog = true },
            onToggleTargetLanguage = { viewModel.toggleSelectedTargetLanguage(it) },
            onTogglePinLanguage = { viewModel.togglePinnedLanguage(it) },
            onRunMultiTranslate = { viewModel.runMultiTranslate(it) },
            onAskAiQueryChange = { viewModel.updateAskAiQuery(it) },
            onRunAskAi = { viewModel.runAskAi(it) },
            onReplaceDraft = { viewModel.applyAiTextReplace(it) },
            onInsertText = { viewModel.applyAiTextInsert(it) },
            onCopyText = { copyToClipboard(it) },
            onRegenerateAi = { viewModel.regenerateLastKeyboardAction() },
            onDismissAiResult = { viewModel.dismissAiResult() }
        )
    }

    if (showAddToneDialog) {
        AddCustomToneDialog(
            onDismiss = { showAddToneDialog = false },
            onSave = { name, emoji, desc, instruction ->
                viewModel.addCustomTone(name, emoji, desc, instruction)
                showAddToneDialog = false
            }
        )
    }
}

@Composable
fun AddCustomToneDialog(
    onDismiss: () -> Unit,
    onSave: (name: String, emoji: String, description: String, instruction: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var emoji by remember { mutableStateOf("🎯") }
    var description by remember { mutableStateOf("") }
    var instruction by remember { mutableStateOf("") }

    val emojiChoices = listOf("🎯", "🚀", "🧠", "💎", "🎭", "🤝", "🌿", "⚡", "👑", "🔥")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Create Custom Tone",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Pick an icon badge",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    emojiChoices.take(6).forEach { e ->
                        val selected = emoji == e
                        Surface(
                            onClick = { emoji = e },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(e, fontSize = 18.sp)
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Tone Name (e.g. Startup Founder)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_tone_name_input")
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Short Tagline (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = instruction,
                    onValueChange = { instruction = it },
                    label = { Text("AI Style Instruction") },
                    placeholder = { Text("e.g. Concise, energetic, clear action items, zero jargon") },
                    minLines = 3,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_tone_instruction_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, emoji, description, instruction) },
                enabled = name.isNotBlank() && instruction.isNotBlank(),
                modifier = Modifier.testTag("save_custom_tone_button")
            ) {
                Text("Save Tone")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
