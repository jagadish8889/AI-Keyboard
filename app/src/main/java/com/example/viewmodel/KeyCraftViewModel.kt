package com.example.viewmodel

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.KeyCraftContainer
import com.example.ui.theme.KeyboardPhotoStorage
import com.example.data.local.AiHistoryEntity
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatThreadEntity
import com.example.data.local.KeyboardPreferences
import com.example.data.local.SavedSnippetEntity
import com.example.data.model.AiAction
import com.example.data.model.AiMultiTranslateRequestDto
import com.example.data.model.AiTransformRequestDto
import com.example.data.model.BuiltInTones
import com.example.data.model.ChatPersona
import com.example.data.model.ComposerMode
import com.example.data.model.CountryLanguage
import com.example.data.model.KeyboardAiResult
import com.example.data.model.ServerAssistant
import com.example.data.model.ToneOption
import com.example.data.model.WorldLanguages
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "KeyCraftViewModel"

enum class KeyboardDeckMode {
    QWERTY,
    SYMBOLS,
    NUMPAD,
    EMOJI,
    SNIPPETS,
    AI_MENU,
    TONE_PICKER,
    TRANSLATE_PICKER,
    ASK_AI
}

data class DemoSentMessage(
    val id: Long,
    val text: String,
    val isOutgoing: Boolean,
    val badge: String = ""
)

data class KeyboardUiState(
    val composerMode: ComposerMode = ComposerMode.CHAT_REPLY,
    val incomingMessage: String = ComposerMode.CHAT_REPLY.sampleIncomingMessage,
    val draftText: String = ComposerMode.CHAT_REPLY.sampleDraft,
    val undoStack: List<String> = emptyList(),
    val demoMessages: List<DemoSentMessage> = listOf(
        DemoSentMessage(
            id = 1L,
            text = ComposerMode.CHAT_REPLY.sampleIncomingMessage,
            isOutgoing = false,
            badge = "Alex"
        )
    ),
    val deckMode: KeyboardDeckMode = KeyboardDeckMode.QWERTY,
    val isShifted: Boolean = false,
    val isCapsLock: Boolean = false,
    val askAiQuery: String = "",
    val aiResult: KeyboardAiResult = KeyboardAiResult.Idle,
    val lastAction: AiAction? = null,
    val lastTone: ToneOption? = null,
    val statusBanner: String? = null
)

data class ChatUiState(
    val activeThreadId: Long? = null,
    val activePersona: ChatPersona = ChatPersona.ASSISTANT,
    val activeServerAssistant: ServerAssistant? = null,
    val inputText: String = "",
    val isStreaming: Boolean = false,
    val streamingText: String = "",
    val errorMessage: String? = null,
    val lastFailedPrompt: String? = null,
    val showThreadDrawer: Boolean = false
)

class KeyCraftViewModel(application: Application) : AndroidViewModel(application) {
    private val container = KeyCraftContainer.getInstance(application)
    private val repository = container.repository
    private val prefsRepo = container.preferences
    private val aiGateway = container.aiGateway

    private val _keyboardState = MutableStateFlow(KeyboardUiState())
    val keyboardState: StateFlow<KeyboardUiState> = _keyboardState.asStateFlow()

    private val _chatState = MutableStateFlow(ChatUiState())
    val chatState: StateFlow<ChatUiState> = _chatState.asStateFlow()

    private val _aiUsageEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val aiUsageEvents: SharedFlow<Unit> = _aiUsageEvents.asSharedFlow()

    val preferences: StateFlow<KeyboardPreferences> = prefsRepo.preferencesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = KeyboardPreferences()
    )

    val allTones: StateFlow<List<ToneOption>> = repository.allTones.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = BuiltInTones.all
    )

    val savedSnippets: StateFlow<List<SavedSnippetEntity>> = repository.savedSnippets.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val aiHistory: StateFlow<List<AiHistoryEntity>> = repository.recentAiHistory.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val chatThreads: StateFlow<List<ChatThreadEntity>> = repository.chatThreads.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _selectedThreadId = MutableStateFlow<Long?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeChatMessages: StateFlow<List<ChatMessageEntity>> = _selectedThreadId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else repository.observeMessages(id)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private var activeKeyboardAiJob: Job? = null
    private var activeChatJob: Job? = null
    private var lastSpaceTapMs: Long = 0L

    init {
        viewModelScope.launch {
            repository.seedStarterSnippetsIfEmpty()
        }
        viewModelScope.launch {
            chatThreads.collect { threads ->
                if (_selectedThreadId.value == null && threads.isNotEmpty()) {
                    selectChatThread(threads.first())
                }
            }
        }
    }

    // --- Composer & Tactile Keyboard Operations ---

    fun switchComposerMode(mode: ComposerMode) {
        _keyboardState.update { state ->
            state.copy(
                composerMode = mode,
                incomingMessage = mode.sampleIncomingMessage,
                draftText = mode.sampleDraft,
                undoStack = emptyList(),
                aiResult = KeyboardAiResult.Idle,
                demoMessages = if (mode == ComposerMode.CHAT_REPLY) {
                    listOf(
                        DemoSentMessage(
                            id = 1L,
                            text = mode.sampleIncomingMessage,
                            isOutgoing = false,
                            badge = "Alex"
                        )
                    )
                } else {
                    emptyList()
                }
            )
        }
    }

    fun updateIncomingMessage(newIncoming: String) {
        _keyboardState.update { state ->
            val updatedMessages = if (state.demoMessages.isEmpty()) {
                listOf(DemoSentMessage(1L, newIncoming, false, "Incoming"))
            } else {
                state.demoMessages.mapIndexed { index, msg ->
                    if (index == 0 && !msg.isOutgoing) msg.copy(text = newIncoming) else msg
                }
            }
            state.copy(incomingMessage = newIncoming, demoMessages = updatedMessages)
        }
    }

    fun updateDraftText(newText: String) {
        _keyboardState.update { it.copy(draftText = newText) }
    }

    fun typeCharacter(char: String) {
        _keyboardState.update { state ->
            val outputChar = if (state.isShifted || state.isCapsLock) char.uppercase() else char
            val nextShift = if (state.isCapsLock) {
                true
            } else if (preferences.value.autoCapitalize && (outputChar == "." || outputChar == "!" || outputChar == "?")) {
                false
            } else {
                false
            }
            state.copy(
                draftText = state.draftText + outputChar,
                isShifted = nextShift
            )
        }
    }

    fun typeSpace() {
        val now = System.currentTimeMillis()
        val isDoubleSpace = preferences.value.doubleSpacePeriod && (now - lastSpaceTapMs) in 1L..450L
        lastSpaceTapMs = if (isDoubleSpace) 0L else now

        _keyboardState.update { state ->
            val currentText = state.draftText
            if (isDoubleSpace && currentText.length >= 2 &&
                currentText.endsWith(" ") &&
                currentText[currentText.length - 2].isLetterOrDigit()
            ) {
                val updated = currentText.dropLast(1) + ". "
                state.copy(
                    draftText = updated,
                    isShifted = if (state.isCapsLock) true else preferences.value.autoCapitalize
                )
            } else {
                val shouldCap = preferences.value.autoCapitalize &&
                    (currentText.endsWith(".") || currentText.endsWith("!") || currentText.endsWith("?"))
                state.copy(
                    draftText = currentText + " ",
                    isShifted = if (state.isCapsLock) true else shouldCap
                )
            }
        }
    }

    fun backspace() {
        _keyboardState.update { state ->
            if (state.draftText.isEmpty()) state
            else state.copy(draftText = state.draftText.dropLast(1))
        }
    }

    fun clearDraft() {
        _keyboardState.update { state ->
            if (state.draftText.isBlank()) state
            else state.copy(
                undoStack = (state.undoStack + state.draftText).takeLast(12),
                draftText = ""
            )
        }
    }

    fun undoDraft() {
        _keyboardState.update { state ->
            val previous = state.undoStack.lastOrNull() ?: return@update state
            state.copy(
                draftText = previous,
                undoStack = state.undoStack.dropLast(1)
            )
        }
    }

    fun toggleShift() {
        _keyboardState.update { state ->
            when {
                state.isCapsLock -> state.copy(isShifted = false, isCapsLock = false)
                state.isShifted -> state.copy(isShifted = true, isCapsLock = true)
                else -> state.copy(isShifted = true, isCapsLock = false)
            }
        }
    }

    fun sendDemoMessage() {
        val current = _keyboardState.value
        val trimmed = current.draftText.trim()
        if (trimmed.isEmpty()) return
        if (current.composerMode == ComposerMode.CHAT_REPLY) {
            _keyboardState.update { state ->
                state.copy(
                    demoMessages = state.demoMessages + DemoSentMessage(
                        id = System.currentTimeMillis(),
                        text = trimmed,
                        isOutgoing = true,
                        badge = "You"
                    ),
                    undoStack = (state.undoStack + state.draftText).takeLast(12),
                    draftText = "",
                    aiResult = KeyboardAiResult.Idle
                )
            }
        } else {
            _keyboardState.update { state ->
                state.copy(draftText = state.draftText + "\n")
            }
        }
    }

    fun setDeckMode(mode: KeyboardDeckMode) {
        _keyboardState.update { it.copy(deckMode = mode) }
    }

    fun toggleAiDeck() {
        _keyboardState.update { state ->
            val next = if (state.deckMode in listOf(
                    KeyboardDeckMode.AI_MENU,
                    KeyboardDeckMode.TONE_PICKER,
                    KeyboardDeckMode.TRANSLATE_PICKER,
                    KeyboardDeckMode.ASK_AI
                )
            ) {
                KeyboardDeckMode.QWERTY
            } else {
                KeyboardDeckMode.AI_MENU
            }
            state.copy(deckMode = next)
        }
    }

    fun updateAskAiQuery(query: String) {
        _keyboardState.update { it.copy(askAiQuery = query) }
    }

    fun dismissAiResult() {
        activeKeyboardAiJob?.cancel()
        _keyboardState.update { it.copy(aiResult = KeyboardAiResult.Idle) }
    }

    fun applyAiTextReplace(newText: String) {
        _keyboardState.update { state ->
            state.copy(
                undoStack = if (state.draftText.isNotBlank()) {
                    (state.undoStack + state.draftText).takeLast(12)
                } else {
                    state.undoStack
                },
                draftText = newText,
                aiResult = KeyboardAiResult.Idle,
                deckMode = KeyboardDeckMode.QWERTY,
                statusBanner = "Replaced draft with AI text"
            )
        }
    }

    fun applyAiTextInsert(insertText: String) {
        _keyboardState.update { state ->
            val separator = if (state.draftText.isBlank() || state.draftText.endsWith(" ") || state.draftText.endsWith("\n")) "" else " "
            state.copy(
                undoStack = if (state.draftText.isNotBlank()) {
                    (state.undoStack + state.draftText).takeLast(12)
                } else {
                    state.undoStack
                },
                draftText = state.draftText + separator + insertText,
                aiResult = KeyboardAiResult.Idle,
                deckMode = KeyboardDeckMode.QWERTY,
                statusBanner = "Inserted into composer"
            )
        }
    }

    fun clearStatusBanner() {
        _keyboardState.update { it.copy(statusBanner = null) }
    }

    // --- AI Keyboard Actions (All 11 Options) ---

    fun triggerAiAction(action: AiAction) {
        when (action) {
            AiAction.TONE_CHANGE -> {
                _keyboardState.update { it.copy(deckMode = KeyboardDeckMode.TONE_PICKER, lastAction = action) }
            }
            AiAction.TRANSLATE -> {
                _keyboardState.update { it.copy(deckMode = KeyboardDeckMode.TRANSLATE_PICKER, lastAction = action) }
            }
            AiAction.ASK_AI -> {
                _keyboardState.update { it.copy(deckMode = KeyboardDeckMode.ASK_AI, lastAction = action) }
            }
            AiAction.REPLY -> {
                runSmartReplies()
            }
            else -> {
                runTextTransform(action = action)
            }
        }
    }

    fun runToneTransform(tone: ToneOption) {
        runTextTransform(action = AiAction.TONE_CHANGE, tone = tone)
    }

    fun runAskAi(customQuestion: String? = null) {
        val question = (customQuestion ?: _keyboardState.value.askAiQuery).trim()
        if (question.isEmpty()) {
            _keyboardState.update {
                it.copy(aiResult = KeyboardAiResult.Error("Enter a question or prompt for Ask AI first."))
            }
            return
        }
        _keyboardState.update { it.copy(askAiQuery = question) }
        runTextTransform(action = AiAction.ASK_AI, customPrompt = question)
    }

    private fun runTextTransform(
        action: AiAction,
        tone: ToneOption? = null,
        customPrompt: String? = null
    ) {
        val state = _keyboardState.value
        val sourceText = state.draftText.trim()
        if (action != AiAction.ASK_AI && sourceText.isEmpty()) {
            _keyboardState.update {
                it.copy(
                    aiResult = KeyboardAiResult.Error(
                        "Type or paste some text in the composer before running ${action.label}."
                    )
                )
            }
            return
        }

        activeKeyboardAiJob?.cancel()
        val displayLabel = if (action == AiAction.TONE_CHANGE && tone != null) {
            "${tone.emoji} ${tone.name} Tone"
        } else {
            action.label
        }

        _keyboardState.update {
            it.copy(
                lastAction = action,
                lastTone = tone,
                aiResult = KeyboardAiResult.Loading(displayLabel)
            )
        }

        activeKeyboardAiJob = viewModelScope.launch {
            try {
                val request = AiTransformRequestDto(
                    action = action,
                    text = sourceText,
                    tone = tone,
                    customPrompt = customPrompt,
                    incomingContext = state.incomingMessage
                )
                val finalOutput = aiGateway.streamTransform(request) { partial ->
                    _keyboardState.update { current ->
                        current.copy(aiResult = KeyboardAiResult.StreamingText(displayLabel, partial))
                    }
                }
                _keyboardState.update { current ->
                    current.copy(
                        aiResult = KeyboardAiResult.TextResult(
                            actionLabel = displayLabel,
                            resultText = finalOutput,
                            metaLabel = tone?.name ?: action.apiActionCode
                        )
                    )
                }
                repository.logAiHistory(
                    actionLabel = displayLabel,
                    inputText = customPrompt ?: sourceText,
                    outputText = finalOutput,
                    metaLabel = tone?.name ?: action.label
                )
                _aiUsageEvents.tryEmit(Unit)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Keyboard AI transform timed out", e)
                _keyboardState.update {
                    it.copy(aiResult = KeyboardAiResult.Error("AI request timed out. Tap retry to try again."))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Keyboard AI transform failed", e)
                _keyboardState.update {
                    it.copy(
                        aiResult = KeyboardAiResult.Error(
                            e.localizedMessage ?: "AI transformation failed. Please try again."
                        )
                    )
                }
            }
        }
    }

    fun runSmartReplies() {
        val state = _keyboardState.value
        val incoming = state.incomingMessage.trim()
        val draft = state.draftText.trim()
        if (incoming.isEmpty() && draft.isEmpty()) {
            _keyboardState.update {
                it.copy(
                    aiResult = KeyboardAiResult.Error("Enter an incoming message or rough text to generate replies.")
                )
            }
            return
        }

        activeKeyboardAiJob?.cancel()
        _keyboardState.update {
            it.copy(
                lastAction = AiAction.REPLY,
                aiResult = KeyboardAiResult.Loading("Smart Replies")
            )
        }

        activeKeyboardAiJob = viewModelScope.launch {
            try {
                val replies = aiGateway.generateSmartReplies(
                    incomingMessage = incoming.ifEmpty { draft },
                    draftHint = if (incoming.isNotEmpty()) draft else ""
                )
                _keyboardState.update {
                    it.copy(aiResult = KeyboardAiResult.SmartRepliesResult(replies))
                }
                if (replies.isNotEmpty()) {
                    repository.logAiHistory(
                        actionLabel = "Smart Reply",
                        inputText = incoming.ifEmpty { draft },
                        outputText = replies.first().replyText,
                        metaLabel = "${replies.size} options"
                    )
                    _aiUsageEvents.tryEmit(Unit)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Smart replies timed out", e)
                _keyboardState.update {
                    it.copy(aiResult = KeyboardAiResult.Error("Smart replies timed out. Please try again."))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Smart replies failed", e)
                _keyboardState.update {
                    it.copy(aiResult = KeyboardAiResult.Error(e.localizedMessage ?: "Failed to generate replies."))
                }
            }
        }
    }

    fun runMultiTranslate(targetLanguages: List<CountryLanguage>) {
        val sourceText = _keyboardState.value.draftText.trim()
        if (sourceText.isEmpty()) {
            _keyboardState.update {
                it.copy(aiResult = KeyboardAiResult.Error("Type or paste text in the composer to translate."))
            }
            return
        }
        val targets = targetLanguages.ifEmpty { listOfNotNull(WorldLanguages.byCode("ar")) }

        activeKeyboardAiJob?.cancel()
        val label = if (targets.size == 1) {
            "Translating to ${targets.first().languageName}"
        } else {
            "Translating to ${targets.size} languages"
        }
        _keyboardState.update {
            it.copy(
                lastAction = AiAction.TRANSLATE,
                aiResult = KeyboardAiResult.Loading(label)
            )
        }

        activeKeyboardAiJob = viewModelScope.launch {
            try {
                val response = aiGateway.multiTranslate(
                    AiMultiTranslateRequestDto(
                        text = sourceText,
                        targetLanguages = targets
                    )
                )
                _keyboardState.update {
                    it.copy(
                        aiResult = KeyboardAiResult.MultiTranslationResult(
                            detectedSource = response.detectedSourceLanguage,
                            translations = response.items
                        )
                    )
                }
                val summaryOut = response.items.joinToString(" | ") { "${it.flag} ${it.translatedText}" }
                repository.logAiHistory(
                    actionLabel = "Multi-Translate (${response.items.size})",
                    inputText = sourceText,
                    outputText = summaryOut,
                    metaLabel = response.items.joinToString(", ") { it.languageName }
                )
                _aiUsageEvents.tryEmit(Unit)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Multi-translate timed out", e)
                _keyboardState.update {
                    it.copy(aiResult = KeyboardAiResult.Error("Translation timed out. Try fewer languages or retry."))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Multi-translate failed", e)
                _keyboardState.update {
                    it.copy(aiResult = KeyboardAiResult.Error(e.localizedMessage ?: "Translation failed."))
                }
            }
        }
    }

    fun regenerateLastKeyboardAction() {
        val state = _keyboardState.value
        when (val action = state.lastAction) {
            AiAction.TONE_CHANGE -> runToneTransform(state.lastTone ?: BuiltInTones.all.first())
            AiAction.REPLY -> runSmartReplies()
            AiAction.TRANSLATE -> {
                val selected = preferences.value.selectedTranslateCodes.mapNotNull { WorldLanguages.byCode(it) }
                runMultiTranslate(selected)
            }
            AiAction.ASK_AI -> runAskAi()
            null -> Unit
            else -> runTextTransform(action)
        }
    }

    // --- Custom Tones & Snippets Management ---

    fun addCustomTone(name: String, emoji: String, description: String, instruction: String) {
        if (name.isBlank() || instruction.isBlank()) return
        viewModelScope.launch {
            repository.addCustomTone(name, emoji, description, instruction)
        }
    }

    fun deleteCustomTone(dbId: Long) {
        viewModelScope.launch {
            repository.deleteCustomTone(dbId)
        }
    }

    fun saveSnippet(title: String, content: String, category: String) {
        if (title.isBlank() || content.isBlank()) return
        viewModelScope.launch {
            repository.saveSnippet(title, content, category)
        }
    }

    fun deleteSnippet(id: Long) {
        viewModelScope.launch {
            repository.deleteSnippet(id)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearAiHistory()
        }
    }

    // --- Language & Preferences ---

    fun toggleSelectedTargetLanguage(code: String) {
        viewModelScope.launch {
            val current = preferences.value.selectedTranslateCodes.toMutableList()
            if (current.contains(code)) {
                if (current.size > 1) current.remove(code)
            } else {
                if (current.size < 8) current.add(code)
            }
            prefsRepo.setSelectedTranslateCodes(current)
        }
    }

    fun setSingleTargetLanguage(code: String) {
        viewModelScope.launch {
            prefsRepo.setSelectedTranslateCodes(listOf(code))
        }
    }

    fun togglePinnedLanguage(code: String) {
        viewModelScope.launch {
            prefsRepo.togglePinnedLanguage(code)
        }
    }

    fun setKeyboardTheme(themeId: String) {
        viewModelScope.launch { prefsRepo.setThemeId(themeId) }
    }

    fun setAppDarkMode(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setAppDarkMode(enabled) }
    }

    fun setHapticFeedback(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setHapticFeedback(enabled) }
    }

    fun setVibrationIntensity(intensity: Float) {
        viewModelScope.launch { prefsRepo.setVibrationIntensity(intensity) }
    }

    fun setSoundEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setSoundEnabled(enabled) }
    }

    fun setSoundVolume(volume: Float) {
        viewModelScope.launch { prefsRepo.setSoundVolume(volume) }
    }

    fun setKeyboardHeightScale(scale: Float) {
        viewModelScope.launch { prefsRepo.setKeyboardHeightScale(scale) }
    }

    fun setKeyFontScale(scale: Float) {
        viewModelScope.launch { prefsRepo.setKeyFontScale(scale) }
    }

    fun setKeyShapeStyle(styleId: String) {
        viewModelScope.launch { prefsRepo.setKeyShapeStyle(styleId) }
    }

    fun setShowNumberRow(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setShowNumberRow(enabled) }
    }

    fun setAutoCapitalize(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setAutoCapitalize(enabled) }
    }

    fun setDoubleSpacePeriod(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setDoubleSpacePeriod(enabled) }
    }

    fun setOneHandedMode(mode: String) {
        viewModelScope.launch { prefsRepo.setOneHandedMode(mode) }
    }

    fun setSpacebarCursorSwipe(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setSpacebarCursorSwipe(enabled) }
    }

    fun setLongPressSymbols(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setLongPressSymbols(enabled) }
    }

    fun applyPickedPhotoTheme(uri: Uri) {
        viewModelScope.launch {
            val savedPath = KeyboardPhotoStorage.savePickedPhoto(getApplication(), uri)
            if (!savedPath.isNullOrBlank()) {
                prefsRepo.setPhotoBackground(savedPath)
            }
        }
    }

    fun clearPhotoBackground() {
        viewModelScope.launch {
            KeyboardPhotoStorage.deletePhoto(getApplication())
            prefsRepo.setPhotoBackground("")
        }
    }

    fun setPhotoBackgroundDim(dim: Float) {
        viewModelScope.launch { prefsRepo.setPhotoBackgroundDim(dim) }
    }

    fun setKeyOpacity(opacity: Float) {
        viewModelScope.launch { prefsRepo.setKeyOpacity(opacity) }
    }

    fun setCustomKeyTextColorHex(argbHex: Long) {
        viewModelScope.launch { prefsRepo.setCustomKeyTextColorHex(argbHex) }
    }

    fun setCustomAccentColorHex(argbHex: Long) {
        viewModelScope.launch { prefsRepo.setCustomAccentColorHex(argbHex) }
    }

    fun setThemeEditorUnlockedCache(unlocked: Boolean) {
        viewModelScope.launch { prefsRepo.setThemeEditorUnlockedCache(unlocked) }
    }

    fun setCustomBackendBaseUrl(url: String) {
        viewModelScope.launch { prefsRepo.setCustomBackendBaseUrl(url) }
    }

    // --- Multi-Thread AI Chat Operations ---

    fun updateChatInput(text: String) {
        _chatState.update { it.copy(inputText = text) }
    }

    fun toggleThreadDrawer(show: Boolean) {
        _chatState.update { it.copy(showThreadDrawer = show) }
    }

    fun selectChatPersona(persona: ChatPersona) {
        _chatState.update { it.copy(activePersona = persona, activeServerAssistant = null, errorMessage = null) }
        val threadId = _selectedThreadId.value
        if (threadId != null) {
            viewModelScope.launch {
                repository.updateThreadPersona(threadId, persona)
            }
        }
    }

    fun selectServerAssistant(assistant: ServerAssistant?) {
        _chatState.update { it.copy(activeServerAssistant = assistant, errorMessage = null) }
    }

    fun createNewChatThread(persona: ChatPersona = _chatState.value.activePersona) {
        activeChatJob?.cancel()
        viewModelScope.launch {
            val id = repository.createChatThread(persona)
            _selectedThreadId.value = id
            _chatState.update {
                it.copy(
                    activeThreadId = id,
                    activePersona = persona,
                    isStreaming = false,
                    streamingText = "",
                    errorMessage = null,
                    showThreadDrawer = false
                )
            }
        }
    }

    fun selectChatThread(thread: ChatThreadEntity) {
        activeChatJob?.cancel()
        _selectedThreadId.value = thread.id
        _chatState.update {
            it.copy(
                activeThreadId = thread.id,
                activePersona = ChatPersona.fromId(thread.personaId),
                isStreaming = false,
                streamingText = "",
                errorMessage = null,
                showThreadDrawer = false
            )
        }
    }

    fun deleteChatThread(threadId: Long) {
        viewModelScope.launch {
            repository.deleteChatThread(threadId)
            if (_selectedThreadId.value == threadId) {
                val next = chatThreads.value.firstOrNull { it.id != threadId }
                _selectedThreadId.value = next?.id
                _chatState.update {
                    it.copy(
                        activeThreadId = next?.id,
                        activePersona = next?.let { t -> ChatPersona.fromId(t.personaId) } ?: ChatPersona.ASSISTANT
                    )
                }
            }
        }
    }

    fun retryLastChatMessage() {
        val failed = _chatState.value.lastFailedPrompt ?: return
        sendChatMessage(overridePrompt = failed, isRetry = true)
    }

    fun sendChatMessage(overridePrompt: String? = null, actionTag: String = "", isRetry: Boolean = false) {
        val raw = (overridePrompt ?: _chatState.value.inputText).trim()
        if (raw.isEmpty() || _chatState.value.isStreaming) return

        val (resolvedTag, expandedPrompt) = expandSlashCommand(raw, actionTag)
        _chatState.update {
            it.copy(
                inputText = if (overridePrompt == null) "" else it.inputText,
                isStreaming = true,
                streamingText = "",
                errorMessage = null,
                lastFailedPrompt = null
            )
        }

        activeChatJob?.cancel()
        activeChatJob = viewModelScope.launch {
            try {
                val persona = _chatState.value.activePersona
                val threadId = _selectedThreadId.value ?: repository.createChatThread(persona).also { newId ->
                    _selectedThreadId.value = newId
                    _chatState.update { it.copy(activeThreadId = newId) }
                }

                val existingHistory = repository.getMessagesOnce(threadId)
                    .map { it.isUser to it.content }

                if (!isRetry) {
                    repository.addChatMessage(
                        threadId = threadId,
                        isUser = true,
                        content = raw,
                        actionTag = resolvedTag
                    )
                }

                val serverAssistant = _chatState.value.activeServerAssistant
                val reply = if (serverAssistant != null) {
                    aiGateway.sendServerAssistantChat(
                        assistantId = serverAssistant.id,
                        systemPrompt = serverAssistant.systemPrompt,
                        history = existingHistory,
                        userMessage = expandedPrompt
                    )
                } else {
                    aiGateway.streamChat(
                        persona = persona,
                        history = existingHistory,
                        userMessage = expandedPrompt
                    ) { partial ->
                        _chatState.update { it.copy(streamingText = partial) }
                    }
                }

                repository.addChatMessage(
                    threadId = threadId,
                    isUser = false,
                    content = reply,
                    actionTag = serverAssistant?.name ?: persona.title
                )
                _aiUsageEvents.tryEmit(Unit)

                _chatState.update {
                    it.copy(isStreaming = false, streamingText = "", errorMessage = null, lastFailedPrompt = null)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI chat timed out", e)
                _chatState.update {
                    it.copy(
                        isStreaming = false,
                        streamingText = "",
                        errorMessage = "Response timed out. Please tap Retry.",
                        lastFailedPrompt = raw
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI chat failed", e)
                _chatState.update {
                    it.copy(
                        isStreaming = false,
                        streamingText = "",
                        errorMessage = e.localizedMessage ?: "AI chat failed. Please tap Retry.",
                        lastFailedPrompt = raw
                    )
                }
            }
        }
    }

    fun sendChatReplyToComposer(text: String) {
        _keyboardState.update { state ->
            state.copy(
                undoStack = if (state.draftText.isNotBlank()) {
                    (state.undoStack + state.draftText).takeLast(12)
                } else {
                    state.undoStack
                },
                draftText = text,
                statusBanner = "Loaded from AI Chat into Keyboard"
            )
        }
    }

    private fun expandSlashCommand(raw: String, fallbackTag: String): Pair<String, String> {
        return when {
            raw.startsWith("/email ", ignoreCase = true) ->
                "Email" to "Draft a polished, complete email with Subject line based on: ${raw.removePrefix("/email ").trim()}"
            raw.startsWith("/grammar ", ignoreCase = true) ->
                "Grammar" to "Fix grammar, spelling, and flow cleanly, and briefly list key fixes: ${raw.removePrefix("/grammar ").trim()}"
            raw.startsWith("/translate ", ignoreCase = true) ->
                "Translate" to "Translate accurately and provide natural phrasing: ${raw.removePrefix("/translate ").trim()}"
            raw.startsWith("/summarize ", ignoreCase = true) ->
                "Summarize" to "Summarize concisely with clear bullet points: ${raw.removePrefix("/summarize ").trim()}"
            raw.startsWith("/reply ", ignoreCase = true) ->
                "Reply" to "Give me 3 ready-to-send reply options (Warm, Professional, Witty) for: ${raw.removePrefix("/reply ").trim()}"
            else -> fallbackTag to raw
        }
    }
}
