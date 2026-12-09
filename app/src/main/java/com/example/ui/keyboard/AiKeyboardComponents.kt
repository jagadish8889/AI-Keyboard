package com.example.ui.keyboard

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CustomThemeSwatches
import com.example.ui.theme.KeyboardPhotoStorage
import com.example.data.local.KeyboardPreferences
import com.example.data.local.SavedSnippetEntity
import com.example.data.model.AiAction
import com.example.data.model.CountryLanguage
import com.example.data.model.EmojiCatalog
import com.example.data.model.KeyShapeStyle
import com.example.data.model.KeyboardAiResult
import com.example.data.model.ToneOption
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.KeyboardThemePreset
import com.example.viewmodel.KeyboardDeckMode
import com.example.viewmodel.KeyboardUiState
import kotlin.math.roundToInt

private val NUMBER_ROW = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
private val QWERTY_ROW_1 = listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p")
private val QWERTY_ROW_2 = listOf("a", "s", "d", "f", "g", "h", "j", "k", "l")
private val QWERTY_ROW_3 = listOf("z", "x", "c", "v", "b", "n", "m")

private val SYMBOLS_ROW_1 = listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/")
private val SYMBOLS_ROW_2 = listOf("*", "\"", "'", ":", ";", "!", "?", "~", "%")
private val SYMBOLS_ROW_3 = listOf("=", "[", "]", "{", "}", "\\", "|")

@Composable
fun AiKeyboardDock(
    uiState: KeyboardUiState,
    theme: KeyboardThemePreset,
    prefs: KeyboardPreferences,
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
    onSetOneHandedMode: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val keyShape = remember(prefs.keyShapeStyle) { KeyShapeStyle.fromId(prefs.keyShapeStyle) }
    val photoBitmap = remember(
        prefs.photoBackgroundPath,
        prefs.photoBackgroundUpdatedAt,
        prefs.themeEditorUnlockedCache
    ) {
        if (prefs.hasActivePhotoTheme) {
            KeyboardPhotoStorage.loadBitmap(prefs.photoBackgroundPath)?.asImageBitmap()
        } else {
            null
        }
    }
    val hasPhoto = photoBitmap != null
    val customUnlocked = prefs.themeEditorUnlockedCache
    val effectiveKeyAlpha = if (customUnlocked && hasPhoto) prefs.keyOpacity else if (customUnlocked) prefs.keyOpacity.coerceAtLeast(0.45f) else 1f
    val effectiveKeyText = if (customUnlocked) {
        CustomThemeSwatches.toComposeColorOrNull(prefs.customKeyTextColorHex) ?: theme.keyText
    } else {
        theme.keyText
    }
    val effectiveAccent = if (customUnlocked) {
        CustomThemeSwatches.toComposeColorOrNull(prefs.customAccentColorHex) ?: theme.aiAccentStart
    } else {
        theme.aiAccentStart
    }

    fun triggerFeedback(soundType: KeySoundType = KeySoundType.STANDARD) {
        KeyboardFeedbackHelper.triggerKeyFeedback(
            context = context,
            view = view,
            hapticEnabled = prefs.hapticFeedback,
            vibrationIntensity = prefs.vibrationIntensity,
            soundEnabled = prefs.soundEnabled,
            soundVolume = prefs.soundVolume,
            soundType = soundType
        )
    }

    val isAiDeckOpen = uiState.deckMode in listOf(
        KeyboardDeckMode.AI_MENU,
        KeyboardDeckMode.TONE_PICKER,
        KeyboardDeckMode.TRANSLATE_PICKER,
        KeyboardDeckMode.ASK_AI
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(theme.boardBg)
            .border(width = 1.dp, color = theme.keyBorder.copy(alpha = 0.55f))
    ) {
        if (photoBitmap != null) {
            Image(
                bitmap = photoBitmap,
                contentDescription = "Custom keyboard photo background",
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(Color.Black.copy(alpha = prefs.photoBackgroundDim))
            )
        }

        Column(modifier = Modifier.fillMaxWidth()) {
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
                hasPhotoBg = hasPhoto,
                accentOverride = effectiveAccent,
                onUndo = {
                    triggerFeedback()
                    onUndo()
                },
                onSetDeckMode = { mode ->
                    triggerFeedback()
                    onSetDeckMode(mode)
                },
                onQuickAction = { action ->
                    triggerFeedback()
                    onTriggerAiAction(action)
                },
                onToggleAiDeck = {
                    triggerFeedback()
                    onToggleAiDeck()
                }
            )

            // Main Keyboard Surface with optional One-Handed Mode side rail
            val oneHanded = prefs.oneHandedMode
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (oneHanded == "right") {
                    OneHandedSideRail(
                        isDockedRight = true,
                        accent = effectiveAccent,
                        iconTint = effectiveKeyText,
                        onExpand = {
                            triggerFeedback()
                            onSetOneHandedMode("off")
                        },
                        onFlipSide = {
                            triggerFeedback()
                            onSetOneHandedMode("left")
                        }
                    )
                }

                Box(modifier = Modifier.weight(1f)) {
                    AnimatedContent(
                        targetState = uiState.deckMode,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "keyboard_deck_transition"
                    ) { mode ->
                        when (mode) {
                            KeyboardDeckMode.QWERTY -> QwertyKeysDeck(
                                theme = theme,
                                showNumberRow = prefs.showNumberRow,
                                heightScale = prefs.keyboardHeightScale,
                                fontScale = prefs.keyFontScale,
                                keyShape = keyShape,
                                keyAlpha = effectiveKeyAlpha,
                                keyTextColor = effectiveKeyText,
                                accentColor = effectiveAccent,
                                isShifted = uiState.isShifted,
                                isCapsLock = uiState.isCapsLock,
                                onKeyTap = { ch ->
                                    triggerFeedback(KeySoundType.STANDARD)
                                    onTypeChar(ch)
                                },
                                onShiftTap = {
                                    triggerFeedback(KeySoundType.STANDARD)
                                    onToggleShift()
                                },
                                onBackspaceTap = {
                                    triggerFeedback(KeySoundType.DELETE)
                                    onBackspace()
                                },
                                onSymbolsTap = {
                                    triggerFeedback(KeySoundType.STANDARD)
                                    onSetDeckMode(KeyboardDeckMode.SYMBOLS)
                                },
                                onEmojiTap = {
                                    triggerFeedback(KeySoundType.STANDARD)
                                    onSetDeckMode(KeyboardDeckMode.EMOJI)
                                },
                                onSpaceTap = {
                                    triggerFeedback(KeySoundType.SPACE)
                                    onSpace()
                                },
                                onEnterTap = {
                                    triggerFeedback(KeySoundType.RETURN)
                                    onEnter()
                                }
                            )

                            KeyboardDeckMode.SYMBOLS -> SymbolsKeysDeck(
                                theme = theme,
                                showNumberRow = prefs.showNumberRow,
                                heightScale = prefs.keyboardHeightScale,
                                fontScale = prefs.keyFontScale,
                                keyShape = keyShape,
                                keyAlpha = effectiveKeyAlpha,
                                keyTextColor = effectiveKeyText,
                                accentColor = effectiveAccent,
                                onKeyTap = { ch ->
                                    triggerFeedback(KeySoundType.STANDARD)
                                    onTypeChar(ch)
                                },
                                onBackspaceTap = {
                                    triggerFeedback(KeySoundType.DELETE)
                                    onBackspace()
                                },
                                onAlphaTap = {
                                    triggerFeedback(KeySoundType.STANDARD)
                                    onSetDeckMode(KeyboardDeckMode.QWERTY)
                                },
                                onNumpadTap = {
                                    triggerFeedback(KeySoundType.STANDARD)
                                    onSetDeckMode(KeyboardDeckMode.NUMPAD)
                                },
                                onSpaceTap = {
                                    triggerFeedback(KeySoundType.SPACE)
                                    onSpace()
                                },
                                onEnterTap = {
                                    triggerFeedback(KeySoundType.RETURN)
                                    onEnter()
                                }
                            )

                            KeyboardDeckMode.NUMPAD -> NumpadKeysDeck(
                                theme = theme,
                                showNumberRow = prefs.showNumberRow,
                                heightScale = prefs.keyboardHeightScale,
                                fontScale = prefs.keyFontScale,
                                keyShape = keyShape,
                                keyAlpha = effectiveKeyAlpha,
                                keyTextColor = effectiveKeyText,
                                accentColor = effectiveAccent,
                                onKeyTap = { ch ->
                                    triggerFeedback(KeySoundType.STANDARD)
                                    onTypeChar(ch)
                                },
                                onBackspaceTap = {
                                    triggerFeedback(KeySoundType.DELETE)
                                    onBackspace()
                                },
                                onAlphaTap = {
                                    triggerFeedback(KeySoundType.STANDARD)
                                    onSetDeckMode(KeyboardDeckMode.QWERTY)
                                },
                                onSpaceTap = {
                                    triggerFeedback(KeySoundType.SPACE)
                                    onSpace()
                                },
                                onEnterTap = {
                                    triggerFeedback(KeySoundType.RETURN)
                                    onEnter()
                                }
                            )

                            KeyboardDeckMode.EMOJI -> EmojiDeck(
                                theme = theme,
                                showNumberRow = prefs.showNumberRow,
                                heightScale = prefs.keyboardHeightScale,
                                keyShape = keyShape,
                                accentColor = effectiveAccent,
                                keyTextColor = effectiveKeyText,
                                onEmojiTap = { emoji ->
                                    triggerFeedback(KeySoundType.STANDARD)
                                    onInsertText(emoji)
                                },
                                onSpaceTap = {
                                    triggerFeedback(KeySoundType.SPACE)
                                    onSpace()
                                },
                                onBackspaceTap = {
                                    triggerFeedback(KeySoundType.DELETE)
                                    onBackspace()
                                },
                                onBackToKeys = {
                                    triggerFeedback()
                                    onSetDeckMode(KeyboardDeckMode.QWERTY)
                                }
                            )

                            KeyboardDeckMode.SNIPPETS -> SnippetsDeck(
                                theme = theme,
                                snippets = savedSnippets,
                                onSelectSnippet = { text ->
                                    triggerFeedback()
                                    onInsertText(text)
                                },
                                onBackToKeys = { onSetDeckMode(KeyboardDeckMode.QWERTY) }
                            )

                            KeyboardDeckMode.AI_MENU -> AiActionMenuDeck(
                                theme = theme,
                                onSelectAction = { action ->
                                    triggerFeedback()
                                    onTriggerAiAction(action)
                                },
                                onBackToKeys = { onSetDeckMode(KeyboardDeckMode.QWERTY) }
                            )

                            KeyboardDeckMode.TONE_PICKER -> ToneChangerDeck(
                                theme = theme,
                                tones = allTones,
                                onSelectTone = { tone ->
                                    triggerFeedback()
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
                                    triggerFeedback()
                                    onToggleTargetLanguage(code)
                                },
                                onTogglePin = onTogglePinLanguage,
                                onTranslateNow = { langs ->
                                    triggerFeedback()
                                    onRunMultiTranslate(langs)
                                },
                                onBackToAiMenu = { onSetDeckMode(KeyboardDeckMode.AI_MENU) }
                            )

                            KeyboardDeckMode.ASK_AI -> AskAiDeck(
                                theme = theme,
                                query = uiState.askAiQuery,
                                onQueryChange = onAskAiQueryChange,
                                onSubmit = { q ->
                                    triggerFeedback()
                                    onRunAskAi(q)
                                },
                                onBackToAiMenu = { onSetDeckMode(KeyboardDeckMode.AI_MENU) }
                            )
                        }
                    }
                }

                if (oneHanded == "left") {
                    OneHandedSideRail(
                        isDockedRight = false,
                        accent = effectiveAccent,
                        iconTint = effectiveKeyText,
                        onExpand = {
                            triggerFeedback()
                            onSetOneHandedMode("off")
                        },
                        onFlipSide = {
                            triggerFeedback()
                            onSetOneHandedMode("right")
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun OneHandedSideRail(
    isDockedRight: Boolean,
    accent: Color,
    iconTint: Color,
    onExpand: () -> Unit,
    onFlipSide: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(54.dp)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            onClick = onExpand,
            shape = CircleShape,
            color = accent.copy(alpha = 0.22f),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.6f)),
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Default.OpenInFull,
                    contentDescription = "Expand keyboard to full width",
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Surface(
            onClick = onFlipSide,
            shape = CircleShape,
            color = Color.White.copy(alpha = 0.12f),
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isDockedRight) Icons.AutoMirrored.Filled.KeyboardArrowLeft else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Switch one-handed side",
                    tint = iconTint,
                    modifier = Modifier.size(22.dp)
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
    hasPhotoBg: Boolean = false,
    accentOverride: Color = theme.aiAccentStart,
    onUndo: () -> Unit,
    onSetDeckMode: (KeyboardDeckMode) -> Unit,
    onQuickAction: (AiAction) -> Unit,
    onToggleAiDeck: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (hasPhotoBg) theme.toolbarBg.copy(alpha = 0.62f) else theme.toolbarBg)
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
        val aiBrush = Brush.horizontalGradient(listOf(accentOverride, theme.aiAccentEnd))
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
    heightScale: Float,
    fontScale: Float,
    keyShape: KeyShapeStyle,
    keyAlpha: Float,
    keyTextColor: Color,
    accentColor: Color,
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
    val keyH = (43f * heightScale).roundToInt().coerceIn(32, 62)
    val numH = (36f * heightScale).roundToInt().coerceIn(28, 50)
    val letterSp = (21f * fontScale).roundToInt().coerceIn(14, 27)
    val smallSp = (13.5f * fontScale).roundToInt().coerceIn(10, 18)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 3.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (showNumberRow) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                NUMBER_ROW.forEach { digit ->
                    KeyCapButton(
                        label = digit,
                        theme = theme,
                        keyShape = keyShape,
                        keyAlpha = keyAlpha,
                        keyTextColor = keyTextColor,
                        accentColor = accentColor,
                        heightDp = numH,
                        fontSizeSp = smallSp + 1,
                        isSpecial = false,
                        modifier = Modifier.weight(1f),
                        onClick = { onKeyTap(digit) }
                    )
                }
            }
        }

        // Row 1: q w e r t y u i o p (10 × 1.0f = 10.0f)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            QWERTY_ROW_1.forEach { ch ->
                val shown = if (isShifted || isCapsLock) ch.uppercase() else ch
                KeyCapButton(
                    label = shown,
                    theme = theme,
                    keyShape = keyShape,
                    keyAlpha = keyAlpha,
                    keyTextColor = keyTextColor,
                    accentColor = accentColor,
                    heightDp = keyH,
                    fontSizeSp = letterSp,
                    modifier = Modifier.weight(1f),
                    onClick = { onKeyTap(ch) }
                )
            }
        }

        // Row 2: [0.5f] a s d f g h j k l [0.5f] = 10.0f exact Gboard stagger
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Spacer(modifier = Modifier.weight(0.5f))
            QWERTY_ROW_2.forEach { ch ->
                val shown = if (isShifted || isCapsLock) ch.uppercase() else ch
                KeyCapButton(
                    label = shown,
                    theme = theme,
                    keyShape = keyShape,
                    keyAlpha = keyAlpha,
                    keyTextColor = keyTextColor,
                    accentColor = accentColor,
                    heightDp = keyH,
                    fontSizeSp = letterSp,
                    modifier = Modifier.weight(1f),
                    onClick = { onKeyTap(ch) }
                )
            }
            Spacer(modifier = Modifier.weight(0.5f))
        }

        // Row 3: ⇧ (1.5f) + z..m (7 × 1.0f) + ⌫ (1.5f) = 10.0f
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            SpecialIconKey(
                theme = theme,
                keyShape = keyShape,
                keyAlpha = keyAlpha,
                accentColor = accentColor,
                heightDp = keyH,
                highlighted = isShifted || isCapsLock,
                modifier = Modifier.weight(1.5f),
                testTag = "key_shift",
                onClick = onShiftTap
            ) {
                Icon(
                    imageVector = if (isCapsLock) Icons.Default.KeyboardCapslock else Icons.Outlined.ArrowUpward,
                    contentDescription = "Shift",
                    tint = if (isShifted || isCapsLock) accentColor else keyTextColor,
                    modifier = Modifier.size(20.dp)
                )
            }

            QWERTY_ROW_3.forEach { ch ->
                val shown = if (isShifted || isCapsLock) ch.uppercase() else ch
                KeyCapButton(
                    label = shown,
                    theme = theme,
                    keyShape = keyShape,
                    keyAlpha = keyAlpha,
                    keyTextColor = keyTextColor,
                    accentColor = accentColor,
                    heightDp = keyH,
                    fontSizeSp = letterSp,
                    modifier = Modifier.weight(1f),
                    onClick = { onKeyTap(ch) }
                )
            }

            SpecialIconKey(
                theme = theme,
                keyShape = keyShape,
                keyAlpha = keyAlpha,
                accentColor = accentColor,
                heightDp = keyH,
                repeatOnHold = true,
                modifier = Modifier.weight(1.5f),
                testTag = "key_backspace",
                onClick = onBackspaceTap
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Backspace,
                    contentDescription = "Backspace",
                    tint = keyTextColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Row 4 (Exact Gboard bottom row): ?123 (1.5) | , (1.0) | ☺ Emoji (1.0) | Space (4.0) | . (1.0) | Pill Enter (1.5) = 10.0f
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            KeyCapButton(
                label = "?123",
                theme = theme,
                keyShape = keyShape,
                keyAlpha = keyAlpha,
                keyTextColor = keyTextColor,
                accentColor = accentColor,
                heightDp = keyH,
                isSpecial = true,
                pillStyle = true,
                fontSizeSp = smallSp,
                modifier = Modifier.weight(1.5f),
                onClick = onSymbolsTap
            )
            KeyCapButton(
                label = ",",
                theme = theme,
                keyShape = keyShape,
                keyAlpha = keyAlpha,
                keyTextColor = keyTextColor,
                accentColor = accentColor,
                heightDp = keyH,
                fontSizeSp = letterSp,
                isSpecial = true,
                modifier = Modifier.weight(1.0f),
                onClick = { onKeyTap(",") }
            )
            SpecialIconKey(
                theme = theme,
                keyShape = keyShape,
                keyAlpha = keyAlpha,
                accentColor = accentColor,
                heightDp = keyH,
                modifier = Modifier.weight(1.0f),
                testTag = "key_emoji",
                onClick = onEmojiTap
            ) {
                Icon(
                    imageVector = Icons.Default.EmojiEmotions,
                    contentDescription = "Emoji",
                    tint = keyTextColor.copy(alpha = 0.85f),
                    modifier = Modifier.size(20.dp)
                )
            }
            KeyCapButton(
                label = "English",
                theme = theme,
                keyShape = keyShape,
                keyAlpha = keyAlpha,
                keyTextColor = keyTextColor,
                accentColor = accentColor,
                heightDp = keyH,
                fontSizeSp = (13f * fontScale).roundToInt().coerceIn(10, 16),
                mutedLabel = true,
                modifier = Modifier
                    .weight(4.0f)
                    .testTag("key_space"),
                onClick = onSpaceTap
            )
            KeyCapButton(
                label = ".",
                theme = theme,
                keyShape = keyShape,
                keyAlpha = keyAlpha,
                keyTextColor = keyTextColor,
                accentColor = accentColor,
                heightDp = keyH,
                fontSizeSp = letterSp,
                isSpecial = true,
                modifier = Modifier.weight(1.0f),
                onClick = { onKeyTap(".") }
            )
            Surface(
                onClick = onEnterTap,
                shape = RoundedCornerShape(if (keyShape == KeyShapeStyle.ROUNDED) 22.dp else keyShape.cornerRadiusDp.dp),
                color = accentColor,
                modifier = Modifier
                    .weight(1.5f)
                    .height(keyH.dp)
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
    showNumberRow: Boolean,
    heightScale: Float,
    fontScale: Float,
    keyShape: KeyShapeStyle,
    keyAlpha: Float,
    keyTextColor: Color,
    accentColor: Color,
    onKeyTap: (String) -> Unit,
    onBackspaceTap: () -> Unit,
    onAlphaTap: () -> Unit,
    onNumpadTap: () -> Unit,
    onSpaceTap: () -> Unit,
    onEnterTap: () -> Unit
) {
    val keyH = (43f * heightScale).roundToInt().coerceIn(32, 62)
    val numH = (36f * heightScale).roundToInt().coerceIn(28, 50)
    val symSp = (19f * fontScale).roundToInt().coerceIn(13, 25)
    val smallSp = (13f * fontScale).roundToInt().coerceIn(10, 18)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 3.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (showNumberRow) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                listOf("~", "`", "|", "•", "√", "π", "÷", "×", "€", "₹").forEach { s ->
                    KeyCapButton(s, theme, keyShape, Modifier.weight(1f), keyAlpha, keyTextColor, accentColor, heightDp = numH, fontSizeSp = smallSp + 1) { onKeyTap(s) }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            NUMBER_ROW.forEach { d ->
                KeyCapButton(d, theme, keyShape, Modifier.weight(1f), keyAlpha, keyTextColor, accentColor, heightDp = keyH, fontSizeSp = symSp) { onKeyTap(d) }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            SYMBOLS_ROW_1.forEach { s ->
                KeyCapButton(s, theme, keyShape, Modifier.weight(1f), keyAlpha, keyTextColor, accentColor, heightDp = keyH, fontSizeSp = symSp) { onKeyTap(s) }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            KeyCapButton("=\\<", theme, keyShape, Modifier.weight(1.5f), keyAlpha, keyTextColor, accentColor, heightDp = keyH, isSpecial = true, fontSizeSp = smallSp, onClick = onNumpadTap)
            listOf("*", "\"", "'", ":", ";", "!", "?").forEach { s ->
                KeyCapButton(s, theme, keyShape, Modifier.weight(1f), keyAlpha, keyTextColor, accentColor, heightDp = keyH, fontSizeSp = symSp) { onKeyTap(s) }
            }
            SpecialIconKey(theme = theme, keyShape = keyShape, keyAlpha = keyAlpha, accentColor = accentColor, heightDp = keyH, repeatOnHold = true, modifier = Modifier.weight(1.5f), testTag = "sym_backspace", onClick = onBackspaceTap) {
                Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = "Backspace", tint = keyTextColor, modifier = Modifier.size(20.dp))
            }
        }
        // Bottom row matches Gboard: ABC (1.5) | , (1.0) | 1234 (1.0) | Space (4.0) | . (1.0) | Pill Enter (1.5)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            KeyCapButton("ABC", theme, keyShape, Modifier.weight(1.5f), keyAlpha, keyTextColor, accentColor, heightDp = keyH, isSpecial = true, pillStyle = true, fontSizeSp = smallSp, onClick = onAlphaTap)
            KeyCapButton(",", theme, keyShape, Modifier.weight(1.0f), keyAlpha, keyTextColor, accentColor, heightDp = keyH, isSpecial = true, fontSizeSp = symSp) { onKeyTap(",") }
            KeyCapButton("1234", theme, keyShape, Modifier.weight(1.0f), keyAlpha, keyTextColor, accentColor, heightDp = keyH, isSpecial = true, fontSizeSp = (smallSp - 1).coerceAtLeast(10), onClick = onNumpadTap)
            KeyCapButton("English", theme, keyShape, Modifier.weight(4.0f), keyAlpha, keyTextColor, accentColor, heightDp = keyH, fontSizeSp = smallSp, mutedLabel = true, onClick = onSpaceTap)
            KeyCapButton(".", theme, keyShape, Modifier.weight(1.0f), keyAlpha, keyTextColor, accentColor, heightDp = keyH, isSpecial = true, fontSizeSp = symSp) { onKeyTap(".") }
            Surface(
                onClick = onEnterTap,
                shape = RoundedCornerShape(if (keyShape == KeyShapeStyle.ROUNDED) 22.dp else keyShape.cornerRadiusDp.dp),
                color = accentColor,
                modifier = Modifier
                    .weight(1.5f)
                    .height(keyH.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardReturn, contentDescription = "Enter", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun NumpadKeysDeck(
    theme: KeyboardThemePreset,
    showNumberRow: Boolean,
    heightScale: Float,
    fontScale: Float,
    keyShape: KeyShapeStyle,
    keyAlpha: Float,
    keyTextColor: Color,
    accentColor: Color,
    onKeyTap: (String) -> Unit,
    onBackspaceTap: () -> Unit,
    onAlphaTap: () -> Unit,
    onSpaceTap: () -> Unit,
    onEnterTap: () -> Unit
) {
    val totalDeckH = exactComposeDeckHeightDp(showNumberRow, heightScale)
    val rowH = ((totalDeckH - 34) / 4).coerceIn(42, 66)
    val digitSp = (21f * fontScale).roundToInt().coerceIn(15, 27)
    val smallSp = (13f * fontScale).roundToInt().coerceIn(10, 18)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(totalDeckH.dp)
            .padding(horizontal = 3.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            KeyCapButton("-", theme, keyShape, Modifier.weight(1.35f), keyAlpha, keyTextColor, accentColor, heightDp = rowH, isSpecial = true, fontSizeSp = digitSp) { onKeyTap("-") }
            KeyCapButton("1", theme, keyShape, Modifier.weight(2.1f), keyAlpha, keyTextColor, accentColor, heightDp = rowH, fontSizeSp = digitSp) { onKeyTap("1") }
            KeyCapButton("2", theme, keyShape, Modifier.weight(2.1f), keyAlpha, keyTextColor, accentColor, heightDp = rowH, fontSizeSp = digitSp) { onKeyTap("2") }
            KeyCapButton("3", theme, keyShape, Modifier.weight(2.1f), keyAlpha, keyTextColor, accentColor, heightDp = rowH, fontSizeSp = digitSp) { onKeyTap("3") }
            SpecialIconKey(theme = theme, keyShape = keyShape, keyAlpha = keyAlpha, accentColor = accentColor, heightDp = rowH, repeatOnHold = true, modifier = Modifier.weight(1.35f), testTag = "numpad_backspace", onClick = onBackspaceTap) {
                Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = "Backspace", tint = keyTextColor, modifier = Modifier.size(20.dp))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            KeyCapButton("+", theme, keyShape, Modifier.weight(1.35f), keyAlpha, keyTextColor, accentColor, heightDp = rowH, isSpecial = true, fontSizeSp = digitSp) { onKeyTap("+") }
            KeyCapButton("4", theme, keyShape, Modifier.weight(2.1f), keyAlpha, keyTextColor, accentColor, heightDp = rowH, fontSizeSp = digitSp) { onKeyTap("4") }
            KeyCapButton("5", theme, keyShape, Modifier.weight(2.1f), keyAlpha, keyTextColor, accentColor, heightDp = rowH, fontSizeSp = digitSp) { onKeyTap("5") }
            KeyCapButton("6", theme, keyShape, Modifier.weight(2.1f), keyAlpha, keyTextColor, accentColor, heightDp = rowH, fontSizeSp = digitSp) { onKeyTap("6") }
            KeyCapButton("␣", theme, keyShape, Modifier.weight(1.35f), keyAlpha, keyTextColor, accentColor, heightDp = rowH, isSpecial = true, fontSizeSp = digitSp, onClick = onSpaceTap)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            KeyCapButton("*", theme, keyShape, Modifier.weight(1.35f), keyAlpha, keyTextColor, accentColor, heightDp = rowH, isSpecial = true, fontSizeSp = digitSp) { onKeyTap("*") }
            KeyCapButton("7", theme, keyShape, Modifier.weight(2.1f), keyAlpha, keyTextColor, accentColor, heightDp = rowH, fontSizeSp = digitSp) { onKeyTap("7") }
            KeyCapButton("8", theme, keyShape, Modifier.weight(2.1f), keyAlpha, keyTextColor, accentColor, heightDp = rowH, fontSizeSp = digitSp) { onKeyTap("8") }
            KeyCapButton("9", theme, keyShape, Modifier.weight(2.1f), keyAlpha, keyTextColor, accentColor, heightDp = rowH, fontSizeSp = digitSp) { onKeyTap("9") }
            KeyCapButton("#", theme, keyShape, Modifier.weight(1.35f), keyAlpha, keyTextColor, accentColor, heightDp = rowH, isSpecial = true, fontSizeSp = digitSp) { onKeyTap("#") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            KeyCapButton("ABC", theme, keyShape, Modifier.weight(1.35f), keyAlpha, keyTextColor, accentColor, heightDp = rowH, isSpecial = true, pillStyle = true, fontSizeSp = smallSp, onClick = onAlphaTap)
            KeyCapButton(",", theme, keyShape, Modifier.weight(1.2f), keyAlpha, keyTextColor, accentColor, heightDp = rowH, isSpecial = true, fontSizeSp = digitSp) { onKeyTap(",") }
            KeyCapButton("0", theme, keyShape, Modifier.weight(3.9f), keyAlpha, keyTextColor, accentColor, heightDp = rowH, fontSizeSp = digitSp) { onKeyTap("0") }
            KeyCapButton(".", theme, keyShape, Modifier.weight(1.2f), keyAlpha, keyTextColor, accentColor, heightDp = rowH, isSpecial = true, fontSizeSp = digitSp) { onKeyTap(".") }
            Surface(
                onClick = onEnterTap,
                shape = RoundedCornerShape(if (keyShape == KeyShapeStyle.ROUNDED) 22.dp else keyShape.cornerRadiusDp.dp),
                color = accentColor,
                modifier = Modifier
                    .weight(1.35f)
                    .height(rowH.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardReturn, contentDescription = "Enter", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

private fun exactComposeDeckHeightDp(showNumberRow: Boolean, heightScale: Float): Int {
    val keyH = (43f * heightScale).roundToInt().coerceIn(32, 62)
    val numH = (36f * heightScale).roundToInt().coerceIn(28, 50)
    val rowsH = if (showNumberRow) {
        numH + (keyH * 4) + (8 * 4) + 10
    } else {
        (keyH * 4) + (8 * 3) + 10
    }
    return rowsH
}

@Composable
private fun EmojiDeck(
    theme: KeyboardThemePreset,
    showNumberRow: Boolean,
    heightScale: Float,
    keyShape: KeyShapeStyle,
    accentColor: Color,
    keyTextColor: Color,
    onEmojiTap: (String) -> Unit,
    onSpaceTap: () -> Unit,
    onBackspaceTap: () -> Unit,
    onBackToKeys: () -> Unit
) {
    var selectedCategoryIdx by remember { mutableIntStateOf(0) }
    val activeCategory = EmojiCatalog.categories[selectedCategoryIdx]
    val deckHeight = exactComposeDeckHeightDp(showNumberRow, heightScale)
    val bottomKeyH = (43f * heightScale).roundToInt().coerceIn(32, 62)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(deckHeight.dp)
            .padding(horizontal = 3.dp, vertical = 4.dp)
    ) {
        // Exact Gboard Full-Width 8-Tab Category Bar with active bottom indicator line
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            EmojiCatalog.categories.forEachIndexed { idx, cat ->
                val selected = idx == selectedCategoryIdx
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clickable { selectedCategoryIdx = idx }
                        .testTag("emoji_cat_${cat.id}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = cat.icon,
                            fontSize = 17.sp,
                            color = if (selected) Color.Unspecified else Color.Unspecified
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(if (selected) accentColor else Color.Transparent)
                    )
                }
            }
        }

        Text(
            text = "${activeCategory.title} (${activeCategory.emojis.size})",
            style = MaterialTheme.typography.labelSmall,
            color = keyTextColor.copy(alpha = 0.68f),
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )

        LazyVerticalGrid(
            columns = GridCells.Fixed(8),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(activeCategory.emojis) { emoji ->
                Box(
                    modifier = Modifier
                        .height(38.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onEmojiTap(emoji) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = emoji, fontSize = 23.sp)
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        // Bottom row identically aligned to QWERTY Row 4: ABC (1.5) | Space (7.0) | Backspace (1.5)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            KeyCapButton(
                label = "ABC",
                theme = theme,
                keyShape = keyShape,
                keyTextColor = keyTextColor,
                accentColor = accentColor,
                heightDp = bottomKeyH,
                isSpecial = true,
                pillStyle = true,
                fontSizeSp = 13,
                modifier = Modifier.weight(1.5f),
                onClick = onBackToKeys
            )
            KeyCapButton(
                label = "English",
                theme = theme,
                keyShape = keyShape,
                keyTextColor = keyTextColor,
                accentColor = accentColor,
                heightDp = bottomKeyH,
                mutedLabel = true,
                fontSizeSp = 13,
                modifier = Modifier.weight(7.0f),
                onClick = onSpaceTap
            )
            SpecialIconKey(
                theme = theme,
                keyShape = keyShape,
                accentColor = accentColor,
                heightDp = bottomKeyH,
                repeatOnHold = true,
                modifier = Modifier.weight(1.5f),
                testTag = "emoji_backspace",
                onClick = onBackspaceTap
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Backspace,
                    contentDescription = "Delete emoji",
                    tint = keyTextColor,
                    modifier = Modifier.size(20.dp)
                )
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
    keyShape: KeyShapeStyle,
    modifier: Modifier = Modifier,
    keyAlpha: Float = 1f,
    keyTextColor: Color = theme.keyText,
    accentColor: Color = theme.aiAccentStart,
    heightDp: Int = 43,
    isSpecial: Boolean = false,
    pillStyle: Boolean = false,
    fontSizeSp: Int = 20,
    mutedLabel: Boolean = false,
    onClick: () -> Unit
) {
    val bgColor = when {
        keyShape.isBorderless -> Color.Transparent
        keyShape.isOutlineOnly -> Color.Transparent
        isSpecial -> theme.keySpecialBg.copy(alpha = keyAlpha)
        else -> theme.keyBg.copy(alpha = keyAlpha)
    }
    val borderStroke = when {
        keyShape.isBorderless -> null
        keyShape.isOutlineOnly -> BorderStroke(1.2.dp, accentColor.copy(alpha = 0.7f))
        keyAlpha < 0.25f -> BorderStroke(0.6.dp, keyTextColor.copy(alpha = 0.25f))
        else -> BorderStroke(0.5.dp, theme.keyBorder.copy(alpha = 0.45f * keyAlpha.coerceAtLeast(0.4f)))
    }
    val cornerRadius = when {
        pillStyle && keyShape == KeyShapeStyle.ROUNDED -> 22.dp
        keyShape == KeyShapeStyle.ROUNDED -> 6.dp
        else -> keyShape.cornerRadiusDp.dp
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(cornerRadius),
        color = bgColor,
        border = borderStroke,
        modifier = modifier.height(heightDp.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontSize = fontSizeSp.sp,
                fontWeight = if (isSpecial && label.length > 1) FontWeight.SemiBold else FontWeight.Normal,
                color = if (mutedLabel) keyTextColor.copy(alpha = 0.62f) else keyTextColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SpecialIconKey(
    theme: KeyboardThemePreset,
    keyShape: KeyShapeStyle,
    keyAlpha: Float = 1f,
    accentColor: Color = theme.aiAccentStart,
    heightDp: Int = 43,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    repeatOnHold: Boolean = false,
    testTag: String,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    val latestOnClick by rememberUpdatedState(onClick)
    val scope = rememberCoroutineScope()

    val bgColor = when {
        highlighted -> accentColor.copy(alpha = 0.26f)
        pressed -> accentColor.copy(alpha = 0.22f)
        keyShape.isBorderless -> Color.Transparent
        keyShape.isOutlineOnly -> Color.Transparent
        else -> theme.keySpecialBg.copy(alpha = keyAlpha)
    }
    val borderStroke = when {
        highlighted || pressed -> BorderStroke(1.dp, accentColor.copy(alpha = 0.8f))
        keyShape.isBorderless -> null
        keyShape.isOutlineOnly -> BorderStroke(1.2.dp, accentColor.copy(alpha = 0.7f))
        else -> BorderStroke(0.5.dp, theme.keyBorder.copy(alpha = 0.45f * keyAlpha.coerceAtLeast(0.4f)))
    }
    val cornerRadius = if (keyShape == KeyShapeStyle.ROUNDED) 6.dp else keyShape.cornerRadiusDp.dp

    if (repeatOnHold) {
        Surface(
            shape = RoundedCornerShape(cornerRadius),
            color = bgColor,
            border = borderStroke,
            modifier = modifier
                .height(heightDp.dp)
                .testTag(testTag)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        pressed = true
                        latestOnClick()
                        val repeatJob = scope.launch {
                            delay(300L)
                            var ticks = 0
                            while (true) {
                                latestOnClick()
                                ticks++
                                delay(if (ticks >= 10) 38L else 52L)
                            }
                        }
                        try {
                            waitForUpOrCancellation()
                        } finally {
                            repeatJob.cancel()
                            pressed = false
                        }
                    }
                }
        ) {
            Box(contentAlignment = Alignment.Center) {
                icon()
            }
        }
    } else {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(cornerRadius),
            color = bgColor,
            border = borderStroke,
            modifier = modifier
                .height(heightDp.dp)
                .testTag(testTag)
        ) {
            Box(contentAlignment = Alignment.Center) {
                icon()
            }
        }
    }
}
