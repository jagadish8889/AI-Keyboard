package com.example.ui.keyboard

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardCapslock
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.SavedSnippetEntity
import com.example.data.model.AiAction
import com.example.data.model.CountryLanguage
import com.example.data.model.KeyboardAiResult
import com.example.data.model.ToneOption
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.KeyboardThemePreset
import com.example.viewmodel.KeyboardDeckMode
import com.example.viewmodel.KeyboardUiState

private val NUMBER_ROW = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
private val QWERTY_ROW_1 = listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p")
private val QWERTY_ROW_2 = listOf("a", "s", "d", "f", "g", "h", "j", "k", "l")
private val QWERTY_ROW_3 = listOf("z", "x", "c", "v", "b", "n", "m")

private val SYMBOLS_ROW_1 = listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/")
private val SYMBOLS_ROW_2 = listOf("*", "\"", "'", ":", ";", "!", "?", "~", "%")
private val SYMBOLS_ROW_3 = listOf("=", "[", "]", "{", "}", "\\", "|")

private val QUICK_EMOJIS = listOf(
    "😀", "😊", "😂", "🤩", "😍", "😉", "😎", "🥳",
    "🙏", "👍", "🔥", "✨", "🚀", "❤️", "🎉", "💡",
    "💼", "📧", "📅", "✅", "⚡", "🌍", "🤝", "👏",
    "😅", "🤔", "😢", "😤", "😏", "🫶", "🙌", "⭐"
)

@Composable
fun AiKeyboardDock(
    uiState: KeyboardUiState,
    theme: KeyboardThemePreset,
    showNumberRow: Boolean,
    hapticEnabled: Boolean,
    allTones: List<ToneOption>,
    selectedTargetCodes: List<String>,
    pinnedLanguageCodes: List<String>,
    savedSnippets: List<SavedSnippetEntity>,
    onTypeChar: (String) -> Unit,
    onSpace: () -> Unit,
    onBackspace: () -> Unit,
    onToggleShift: () -> Unit,
    onEnter: () -> Unit,
    onUndo: () -> Unit,
    onSetDeckMode: (KeyboardDeckMode) -> Unit,
    onToggleAiDeck: () -> Unit,
    onTriggerAiAction: (AiAction) -> Unit,
    onSelectTone: (ToneOption) -> Unit,
    onOpenAddCustomTone: () -> Unit,
    onToggleTargetLanguage: (String) -> Unit,
    onTogglePinLanguage: (String) -> Unit,
    onRunMultiTranslate: (List<CountryLanguage>) -> Unit,
    onAskAiQueryChange: (String) -> Unit,
    onRunAskAi: (String?) -> Unit,
    onReplaceDraft: (String) -> Unit,
    onInsertText: (String) -> Unit,
    onCopyText: (String) -> Unit,
    onRegenerateAi: () -> Unit,
    onDismissAiResult: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    fun triggerHaptic() {
        if (hapticEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }

    val isAiDeckOpen = uiState.deckMode in listOf(
        KeyboardDeckMode.AI_MENU,
        KeyboardDeckMode.TONE_PICKER,
        KeyboardDeckMode.TRANSLATE_PICKER,
        KeyboardDeckMode.ASK_AI
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(theme.boardBg)
            .border(width = 1.dp, color = theme.keyBorder.copy(alpha = 0.55f))
    ) {
        // Live AI Result Preview Panel directly above the keyboard toolbar when active
        if (uiState.aiResult !is KeyboardAiResult.Idle) {
            AiResultPreviewCard(
                result = uiState.aiResult,
                theme = theme,
                onReplace = onReplaceDraft,
                onInsert = onInsertText,
                onCopy = onCopyText,
                onRegenerate = onRegenerateAi,
                onDismiss = onDismissAiResult
            )
        }

        // Top Keyboard Utility Bar — with prominent AI Button on the TOP RIGHT!
        KeyboardTopToolbar(
            deckMode = uiState.deckMode,
            isAiDeckOpen = isAiDeckOpen,
            canUndo = uiState.undoStack.isNotEmpty(),
            selectedLangCount = selectedTargetCodes.size,
            theme = theme,
            onUndo = {
                triggerHaptic()
                onUndo()
            },
            onSetDeckMode = { mode ->
                triggerHaptic()
                onSetDeckMode(mode)
            },
            onQuickAction = { action ->
                triggerHaptic()
                onTriggerAiAction(action)
            },
            onToggleAiDeck = {
                triggerHaptic()
                onToggleAiDeck()
            }
        )

        // Main Keyboard Surface (smooth switch between Keys, Symbols, Emoji, Snippets, and AI Decks)
        AnimatedContent(
            targetState = uiState.deckMode,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "keyboard_deck_transition"
        ) { mode ->
            when (mode) {
                KeyboardDeckMode.QWERTY -> QwertyKeysDeck(
                    theme = theme,
                    showNumberRow = showNumberRow,
                    isShifted = uiState.isShifted,
                    isCapsLock = uiState.isCapsLock,
                    onKeyTap = { ch ->
                        triggerHaptic()
                        onTypeChar(ch)
                    },
                    onShiftTap = {
                        triggerHaptic()
                        onToggleShift()
                    },
                    onBackspaceTap = {
                        triggerHaptic()
                        onBackspace()
                    },
                    onSymbolsTap = {
                        triggerHaptic()
                        onSetDeckMode(KeyboardDeckMode.SYMBOLS)
                    },
                    onEmojiTap = {
                        triggerHaptic()
                        onSetDeckMode(KeyboardDeckMode.EMOJI)
                    },
                    onSpaceTap = {
                        triggerHaptic()
                        onSpace()
                    },
                    onEnterTap = {
                        triggerHaptic()
                        onEnter()
                    }
                )

                KeyboardDeckMode.SYMBOLS -> SymbolsKeysDeck(
                    theme = theme,
                    onKeyTap = { ch ->
                        triggerHaptic()
                        onTypeChar(ch)
                    },
                    onBackspaceTap = {
                        triggerHaptic()
                        onBackspace()
                    },
                    onAlphaTap = {
                        triggerHaptic()
                        onSetDeckMode(KeyboardDeckMode.QWERTY)
                    },
                    onSpaceTap = {
                        triggerHaptic()
                        onSpace()
                    },
                    onEnterTap = {
                        triggerHaptic()
                        onEnter()
                    }
                )

                KeyboardDeckMode.EMOJI -> EmojiDeck(
                    theme = theme,
                    onEmojiTap = { emoji ->
                        triggerHaptic()
                        onInsertText(emoji)
                    },
                    onBackToKeys = { onSetDeckMode(KeyboardDeckMode.QWERTY) }
                )

                KeyboardDeckMode.SNIPPETS -> SnippetsDeck(
                    theme = theme,
                    snippets = savedSnippets,
                    onSelectSnippet = { text ->
                        triggerHaptic()
                        onInsertText(text)
                    },
                    onBackToKeys = { onSetDeckMode(KeyboardDeckMode.QWERTY) }
                )

                KeyboardDeckMode.AI_MENU -> AiActionMenuDeck(
                    theme = theme,
                    onSelectAction = { action ->
                        triggerHaptic()
                        onTriggerAiAction(action)
                    },
                    onBackToKeys = { onSetDeckMode(KeyboardDeckMode.QWERTY) }
                )

                KeyboardDeckMode.TONE_PICKER -> ToneChangerDeck(
                    theme = theme,
                    tones = allTones,
                    onSelectTone = { tone ->
                        triggerHaptic()
                        onSelectTone(tone)
                    },
                    onAddCustomTone = onOpenAddCustomTone,
                    onBackToAiMenu = { onSetDeckMode(KeyboardDeckMode.AI_MENU) }
                )

                KeyboardDeckMode.TRANSLATE_PICKER -> MultiTranslateDeck(
                    theme = theme,
                    selectedCodes = selectedTargetCodes,
                    pinnedCodes = pinnedLanguageCodes,
                    onToggleLanguage = { code ->
                        triggerHaptic()
                        onToggleTargetLanguage(code)
                    },
                    onTogglePin = onTogglePinLanguage,
                    onTranslateNow = { langs ->
                        triggerHaptic()
                        onRunMultiTranslate(langs)
                    },
                    onBackToAiMenu = { onSetDeckMode(KeyboardDeckMode.AI_MENU) }
                )

                KeyboardDeckMode.ASK_AI -> AskAiDeck(
                    theme = theme,
                    query = uiState.askAiQuery,
                    onQueryChange = onAskAiQueryChange,
                    onSubmit = { q ->
                        triggerHaptic()
                        onRunAskAi(q)
                    },
                    onBackToAiMenu = { onSetDeckMode(KeyboardDeckMode.AI_MENU) }
                )
            }
        }
    }
}

@Composable
private fun KeyboardTopToolbar(
    deckMode: KeyboardDeckMode,
    isAiDeckOpen: Boolean,
    canUndo: Boolean,
    selectedLangCount: Int,
    theme: KeyboardThemePreset,
    onUndo: () -> Unit,
    onSetDeckMode: (KeyboardDeckMode) -> Unit,
    onQuickAction: (AiAction) -> Unit,
    onToggleAiDeck: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(theme.toolbarBg)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left scrollable quick strip
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ToolbarIconChip(
                active = deckMode == KeyboardDeckMode.QWERTY,
                theme = theme,
                contentDesc = "Keyboard keys",
                testTag = "toolbar_keys_button",
                onClick = { onSetDeckMode(KeyboardDeckMode.QWERTY) }
            ) {
                Icon(
                    imageVector = Icons.Default.Keyboard,
                    contentDescription = "Keys",
                    tint = if (deckMode == KeyboardDeckMode.QWERTY) theme.aiAccentStart else theme.keyText.copy(alpha = 0.78f),
                    modifier = Modifier.size(18.dp)
                )
            }

            ToolbarIconChip(
                active = deckMode == KeyboardDeckMode.SNIPPETS,
                theme = theme,
                contentDesc = "Saved snippets",
                testTag = "toolbar_snippets_button",
                onClick = {
                    onSetDeckMode(
                        if (deckMode == KeyboardDeckMode.SNIPPETS) KeyboardDeckMode.QWERTY
                        else KeyboardDeckMode.SNIPPETS
                    )
                }
            ) {
                Icon(
                    imageVector = Icons.Default.BookmarkBorder,
                    contentDescription = "Snippets",
                    tint = if (deckMode == KeyboardDeckMode.SNIPPETS) theme.aiAccentStart else theme.keyText.copy(alpha = 0.78f),
                    modifier = Modifier.size(18.dp)
                )
            }

            if (canUndo) {
                ToolbarIconChip(
                    active = false,
                    theme = theme,
                    contentDesc = "Undo draft edit",
                    testTag = "toolbar_undo_button",
                    onClick = onUndo
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Undo,
                        contentDescription = "Undo",
                        tint = theme.keyText.copy(alpha = 0.85f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Quick shortcuts for Grammar & Translate directly on the strip
            QuickToolPill(
                label = "Grammar",
                theme = theme,
                testTag = "toolbar_quick_grammar",
                onClick = { onQuickAction(AiAction.GRAMMAR) }
            )

            QuickToolPill(
                label = "Translate ($selectedLangCount)",
                theme = theme,
                leadingIcon = true,
                testTag = "toolbar_quick_translate",
                onClick = { onQuickAction(AiAction.TRANSLATE) }
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        // RIGHT SIDE PROMINENT AI BUTTON (Explicit user requirement!)
        val aiBrush = Brush.horizontalGradient(listOf(theme.aiAccentStart, theme.aiAccentEnd))
        Surface(
            onClick = onToggleAiDeck,
            shape = RoundedCornerShape(14.dp),
            color = Color.Transparent,
            border = if (isAiDeckOpen) BorderStroke(1.5.dp, Color.White.copy(alpha = 0.85f)) else null,
            modifier = Modifier
                .height(38.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(aiBrush)
                .testTag("keyboard_ai_button")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = if (isAiDeckOpen) Icons.Default.Close else Icons.Default.AutoAwesome,
                    contentDescription = "Open AI Keyboard Menu",
                    tint = Color.White,
                    modifier = Modifier.size(17.dp)
                )
                Text(
                    text = if (isAiDeckOpen) "Close" else "AI",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun ToolbarIconChip(
    active: Boolean,
    theme: KeyboardThemePreset,
    contentDesc: String,
    testTag: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (active) theme.aiAccentStart.copy(alpha = 0.18f) else theme.keySpecialBg,
        border = BorderStroke(
            width = 1.dp,
            color = if (active) theme.aiAccentStart.copy(alpha = 0.6f) else theme.keyBorder.copy(alpha = 0.5f)
        ),
        modifier = Modifier
            .size(36.dp)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}

@Composable
private fun QuickToolPill(
    label: String,
    theme: KeyboardThemePreset,
    leadingIcon: Boolean = false,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = theme.keySpecialBg,
        border = BorderStroke(1.dp, theme.keyBorder.copy(alpha = 0.6f)),
        modifier = Modifier
            .height(36.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (leadingIcon) {
                Icon(
                    imageVector = Icons.Default.Translate,
                    contentDescription = null,
                    tint = theme.aiAccentStart,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = theme.keyText.copy(alpha = 0.9f),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun QwertyKeysDeck(
    theme: KeyboardThemePreset,
    showNumberRow: Boolean,
    isShifted: Boolean,
    isCapsLock: Boolean,
    onKeyTap: (String) -> Unit,
    onShiftTap: () -> Unit,
    onBackspaceTap: () -> Unit,
    onSymbolsTap: () -> Unit,
    onEmojiTap: () -> Unit,
    onSpaceTap: () -> Unit,
    onEnterTap: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (showNumberRow) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                NUMBER_ROW.forEach { digit ->
                    KeyCapButton(
                        label = digit,
                        theme = theme,
                        heightDp = 34,
                        isSpecial = true,
                        modifier = Modifier.weight(1f),
                        onClick = { onKeyTap(digit) }
                    )
                }
            }
        }

        // Row 1: QWERTYUIOP
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            QWERTY_ROW_1.forEach { ch ->
                val shown = if (isShifted || isCapsLock) ch.uppercase() else ch
                KeyCapButton(
                    label = shown,
                    theme = theme,
                    modifier = Modifier.weight(1f),
                    onClick = { onKeyTap(ch) }
                )
            }
        }

        // Row 2: ASDFGHJKL
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            QWERTY_ROW_2.forEach { ch ->
                val shown = if (isShifted || isCapsLock) ch.uppercase() else ch
                KeyCapButton(
                    label = shown,
                    theme = theme,
                    modifier = Modifier.weight(1f),
                    onClick = { onKeyTap(ch) }
                )
            }
        }

        // Row 3: Shift + ZXCVBNM + Backspace
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SpecialIconKey(
                theme = theme,
                highlighted = isShifted || isCapsLock,
                modifier = Modifier.weight(1.4f),
                testTag = "key_shift",
                onClick = onShiftTap
            ) {
                Icon(
                    imageVector = if (isCapsLock) Icons.Default.KeyboardCapslock else Icons.Outlined.ArrowUpward,
                    contentDescription = "Shift",
                    tint = if (isShifted || isCapsLock) theme.aiAccentStart else theme.keyText,
                    modifier = Modifier.size(19.dp)
                )
            }

            QWERTY_ROW_3.forEach { ch ->
                val shown = if (isShifted || isCapsLock) ch.uppercase() else ch
                KeyCapButton(
                    label = shown,
                    theme = theme,
                    modifier = Modifier.weight(1f),
                    onClick = { onKeyTap(ch) }
                )
            }

            SpecialIconKey(
                theme = theme,
                modifier = Modifier.weight(1.4f),
                testTag = "key_backspace",
                onClick = onBackspaceTap
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Backspace,
                    contentDescription = "Backspace",
                    tint = theme.keyText,
                    modifier = Modifier.size(19.dp)
                )
            }
        }

        // Row 4: ?123, Emoji, comma, Spacebar, period, Enter
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            KeyCapButton(
                label = "?123",
                theme = theme,
                isSpecial = true,
                fontSizeSp = 13,
                modifier = Modifier.weight(1.45f),
                onClick = onSymbolsTap
            )
            SpecialIconKey(
                theme = theme,
                modifier = Modifier.weight(1.1f),
                testTag = "key_emoji",
                onClick = onEmojiTap
            ) {
                Icon(
                    imageVector = Icons.Default.EmojiEmotions,
                    contentDescription = "Emoji",
                    tint = theme.keyText.copy(alpha = 0.85f),
                    modifier = Modifier.size(19.dp)
                )
            }
            KeyCapButton(
                label = ",",
                theme = theme,
                isSpecial = true,
                modifier = Modifier.weight(0.9f),
                onClick = { onKeyTap(",") }
            )
            KeyCapButton(
                label = "KeyCraft AI",
                theme = theme,
                fontSizeSp = 12,
                mutedLabel = true,
                modifier = Modifier
                    .weight(3.8f)
                    .testTag("key_space"),
                onClick = onSpaceTap
            )
            KeyCapButton(
                label = ".",
                theme = theme,
                isSpecial = true,
                modifier = Modifier.weight(0.9f),
                onClick = { onKeyTap(".") }
            )
            Surface(
                onClick = onEnterTap,
                shape = RoundedCornerShape(9.dp),
                color = theme.aiAccentStart,
                modifier = Modifier
                    .weight(1.55f)
                    .height(44.dp)
                    .testTag("key_enter")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardReturn,
                        contentDescription = "Send or Enter",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SymbolsKeysDeck(
    theme: KeyboardThemePreset,
    onKeyTap: (String) -> Unit,
    onBackspaceTap: () -> Unit,
    onAlphaTap: () -> Unit,
    onSpaceTap: () -> Unit,
    onEnterTap: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            NUMBER_ROW.forEach { d ->
                KeyCapButton(d, theme, Modifier.weight(1f)) { onKeyTap(d) }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            SYMBOLS_ROW_1.forEach { s ->
                KeyCapButton(s, theme, Modifier.weight(1f)) { onKeyTap(s) }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SYMBOLS_ROW_2.forEach { s ->
                KeyCapButton(s, theme, Modifier.weight(1f)) { onKeyTap(s) }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            KeyCapButton("ABC", theme, Modifier.weight(1.5f), isSpecial = true, fontSizeSp = 13, onClick = onAlphaTap)
            SYMBOLS_ROW_3.forEach { s ->
                KeyCapButton(s, theme, Modifier.weight(1f)) { onKeyTap(s) }
            }
            SpecialIconKey(theme = theme, modifier = Modifier.weight(1.5f), testTag = "sym_backspace", onClick = onBackspaceTap) {
                Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = "Backspace", tint = theme.keyText, modifier = Modifier.size(19.dp))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            KeyCapButton("ABC", theme, Modifier.weight(1.6f), isSpecial = true, fontSizeSp = 13, onClick = onAlphaTap)
            KeyCapButton("Space", theme, Modifier.weight(4.5f), fontSizeSp = 13, mutedLabel = true, onClick = onSpaceTap)
            Surface(
                onClick = onEnterTap,
                shape = RoundedCornerShape(9.dp),
                color = theme.aiAccentStart,
                modifier = Modifier
                    .weight(1.6f)
                    .height(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardReturn, contentDescription = "Enter", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun EmojiDeck(
    theme: KeyboardThemePreset,
    onEmojiTap: (String) -> Unit,
    onBackToKeys: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(228.dp)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Quick Emojis",
                style = MaterialTheme.typography.labelLarge,
                color = theme.keyText
            )
            Surface(
                onClick = onBackToKeys,
                shape = RoundedCornerShape(8.dp),
                color = theme.keySpecialBg
            ) {
                Text(
                    text = "ABC",
                    style = MaterialTheme.typography.labelMedium,
                    color = theme.aiAccentStart,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        LazyVerticalGrid(
            columns = GridCells.Fixed(8),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(QUICK_EMOJIS) { emoji ->
                Box(
                    modifier = Modifier
                        .height(44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(theme.keyBg.copy(alpha = 0.65f))
                        .clickable { onEmojiTap(emoji) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = emoji, fontSize = 21.sp)
                }
            }
        }
    }
}

@Composable
private fun SnippetsDeck(
    theme: KeyboardThemePreset,
    snippets: List<SavedSnippetEntity>,
    onSelectSnippet: (String) -> Unit,
    onBackToKeys: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(228.dp)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Saved Quick Snippets",
                style = MaterialTheme.typography.labelLarge,
                color = theme.keyText
            )
            Surface(
                onClick = onBackToKeys,
                shape = RoundedCornerShape(8.dp),
                color = theme.keySpecialBg
            ) {
                Text(
                    text = "Keys",
                    style = MaterialTheme.typography.labelMedium,
                    color = theme.aiAccentStart,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        if (snippets.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    text = "Add quick snippets in the Studio tab for 1-tap insertion.",
                    style = MaterialTheme.typography.bodySmall,
                    color = theme.keyText.copy(alpha = 0.65f)
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(1),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(bottom = 6.dp)
            ) {
                items(snippets, key = { it.id }) { snippet ->
                    Surface(
                        onClick = { onSelectSnippet(snippet.content) },
                        shape = RoundedCornerShape(12.dp),
                        color = theme.keyBg,
                        border = BorderStroke(1.dp, theme.keyBorder.copy(alpha = 0.6f))
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = snippet.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = theme.aiAccentStart,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = snippet.category,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = theme.keyText.copy(alpha = 0.6f)
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = snippet.content,
                                style = MaterialTheme.typography.bodySmall,
                                color = theme.keyText.copy(alpha = 0.9f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyCapButton(
    label: String,
    theme: KeyboardThemePreset,
    modifier: Modifier = Modifier,
    heightDp: Int = 44,
    isSpecial: Boolean = false,
    fontSizeSp: Int = 18,
    mutedLabel: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(9.dp),
        color = if (isSpecial) theme.keySpecialBg else theme.keyBg,
        border = BorderStroke(0.8.dp, theme.keyBorder.copy(alpha = 0.65f)),
        modifier = modifier.height(heightDp.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontFamily = if (mutedLabel) null else JetBrainsMonoFontFamily,
                fontSize = fontSizeSp.sp,
                fontWeight = if (isSpecial || mutedLabel) FontWeight.Medium else FontWeight.Normal,
                color = if (mutedLabel) theme.keyText.copy(alpha = 0.58f) else theme.keyText,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SpecialIconKey(
    theme: KeyboardThemePreset,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    testTag: String,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(9.dp),
        color = if (highlighted) theme.aiAccentStart.copy(alpha = 0.2f) else theme.keySpecialBg,
        border = BorderStroke(
            0.8.dp,
            if (highlighted) theme.aiAccentStart.copy(alpha = 0.7f) else theme.keyBorder.copy(alpha = 0.65f)
        ),
        modifier = modifier
            .height(44.dp)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            icon()
        }
    }
}
