package com.example.ime

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.compose.ui.graphics.toArgb
import com.example.api.ServerApiException
import com.example.data.KeyCraftContainer
import com.example.data.local.KeyboardPreferences
import com.example.data.model.AiAction
import com.example.data.model.AiMultiTranslateRequestDto
import com.example.data.model.AiTransformRequestDto
import com.example.data.model.BuiltInTones
import com.example.data.model.CountryLanguage
import com.example.data.model.EmojiCatalog
import com.example.data.model.KeyShapeStyle
import com.example.data.model.ToneOption
import com.example.data.model.WorldLanguages
import com.example.ui.keyboard.KeySoundType
import com.example.ui.keyboard.KeyboardFeedbackHelper
import com.example.ui.theme.KeyboardPhotoStorage
import com.example.ui.theme.KeyboardThemePreset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private const val TAG = "KeyCraftIME"

private val LONG_PRESS_MAP: Map<String, String> = mapOf(
    "q" to "1", "w" to "2", "e" to "3", "r" to "4", "t" to "5",
    "y" to "6", "u" to "7", "i" to "8", "o" to "9", "p" to "0",
    "a" to "@", "s" to "#", "d" to "$", "f" to "_", "g" to "&",
    "h" to "-", "j" to "+", "k" to "(", "l" to ")",
    "z" to "*", "x" to "\"", "c" to "'", "v" to ":", "b" to ";",
    "n" to "!", "m" to "?"
)

class KeyCraftInputMethodService : InputMethodService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var aiJob: Job? = null
    private var prefsJob: Job? = null

    private var currentPrefs = KeyboardPreferences()
    private var activeTheme = KeyboardThemePreset.OBSIDIAN_CYAN
    private var activePhotoBitmap: Bitmap? = null
    private var loadedPhotoStamp: Long = -1L

    private var isShifted = false
    private var isCapsLock = false
    private var lastShiftTapTime = 0L
    private var lastSpaceTapTime = 0L
    private var selectedEmojiCategoryIdx = 0

    private var keyboardMode = KeyboardMode.QWERTY
    private var aiTrayMode = AiTrayMode.NONE
    private var lastAiOutput = ""
    private var currentImeAction = EditorInfo.IME_ACTION_UNSPECIFIED
    private var isUrlField = false
    private var isEmailField = false

    private val clipboardHistory = ArrayDeque<String>()
    private var clipboardManager: ClipboardManager? = null
    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        captureCurrentClipboard()
    }

    private var rootFrame: FrameLayout? = null
    private lateinit var photoBgView: ImageView
    private lateinit var photoDimView: View
    private lateinit var contentColumn: LinearLayout
    private lateinit var resultContainer: LinearLayout
    private lateinit var resultHeaderLabel: TextView
    private lateinit var resultTextView: TextView
    private lateinit var toolbarRow: LinearLayout
    private lateinit var aiPanelContainer: LinearLayout
    private lateinit var deckWrapperRow: LinearLayout
    private lateinit var keyDeckContainer: LinearLayout

    private val letterKeyViews = mutableListOf<Pair<TextView, String>>()
    private var shiftKeyView: TextView? = null

    private var isBackspaceHeld = false
    private val backspaceRepeatRunnable = object : Runnable {
        override fun run() {
            if (isBackspaceHeld) {
                deleteOneChar()
                mainHandler.postDelayed(this, 55L)
            }
        }
    }

    private enum class KeyboardMode { QWERTY, SYMBOLS_1, SYMBOLS_2, EMOJI, CLIPBOARD, TEXT_EDIT, SNIPPETS }
    private enum class AiTrayMode { NONE, ACTIONS, TONES, LANGUAGES }

    override fun onCreate() {
        super.onCreate()
        clipboardManager = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboardManager?.addPrimaryClipChangedListener(clipListener)
        captureCurrentClipboard()

        prefsJob = serviceScope.launch {
            try {
                KeyCraftContainer.getInstance(this@KeyCraftInputMethodService)
                    .preferences
                    .preferencesFlow
                    .collectLatest { prefs ->
                        val visualChanged = prefs.themeId != currentPrefs.themeId ||
                            prefs.showNumberRow != currentPrefs.showNumberRow ||
                            prefs.keyboardHeightScale != currentPrefs.keyboardHeightScale ||
                            prefs.keyFontScale != currentPrefs.keyFontScale ||
                            prefs.keyShapeStyle != currentPrefs.keyShapeStyle ||
                            prefs.oneHandedMode != currentPrefs.oneHandedMode ||
                            prefs.photoBackgroundPath != currentPrefs.photoBackgroundPath ||
                            prefs.photoBackgroundUpdatedAt != currentPrefs.photoBackgroundUpdatedAt ||
                            prefs.photoBackgroundDim != currentPrefs.photoBackgroundDim ||
                            prefs.keyOpacity != currentPrefs.keyOpacity ||
                            prefs.customKeyTextColorHex != currentPrefs.customKeyTextColorHex ||
                            prefs.customAccentColorHex != currentPrefs.customAccentColorHex ||
                            prefs.themeEditorUnlockedCache != currentPrefs.themeEditorUnlockedCache

                        currentPrefs = prefs
                        activeTheme = KeyboardThemePreset.fromId(prefs.themeId)
                        if (visualChanged && rootFrame != null) {
                            rebuildAllVisuals()
                        }
                    }
            } catch (e: Exception) {
                Log.w(TAG, "Unable to observe keyboard preferences", e)
            }
        }
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        val inputType = info?.inputType ?: 0
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        val inputClass = inputType and InputType.TYPE_MASK_CLASS

        isUrlField = variation == InputType.TYPE_TEXT_VARIATION_URI
        isEmailField = variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS

        val actionBits = (info?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
        val noEnterAction = ((info?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        currentImeAction = if (noEnterAction) EditorInfo.IME_ACTION_NONE else actionBits

        keyboardMode = if (inputClass == InputType.TYPE_CLASS_NUMBER || inputClass == InputType.TYPE_CLASS_PHONE) {
            KeyboardMode.SYMBOLS_1
        } else {
            KeyboardMode.QWERTY
        }

        isCapsLock = false
        isShifted = currentPrefs.autoCapitalize && !isUrlField && !isEmailField &&
            readTextBeforeCursor(4).isEmpty()

        captureCurrentClipboard()
        if (rootFrame != null) {
            rebuildToolbar()
            renderKeyDeck()
        }
    }

    override fun onCreateInputView(): View {
        val frame = FrameLayout(this)
        rootFrame = frame

        photoBgView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        frame.addView(photoBgView)

        photoDimView = View(this).apply {
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        frame.addView(photoDimView)

        contentColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(14))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        }
        frame.addView(contentColumn)

        // 1. Live AI Result Preview Card
        resultContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(dp(4), dp(2), dp(4), dp(6))
            }
        }

        resultHeaderLabel = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(4))
        }
        resultContainer.addView(resultHeaderLabel)

        resultTextView = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setLineSpacing(dp(2).toFloat(), 1f)
            maxLines = 5
        }
        resultContainer.addView(resultTextView)

        val resultActionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, dp(8), 0, 0)
        }
        resultActionsRow.addView(makeActionChip("Replace", accent = true) {
            if (lastAiOutput.isNotBlank()) replaceFocusedText(lastAiOutput)
            hideResultBar()
        })
        resultActionsRow.addView(makeActionChip("Insert", accent = false) {
            if (lastAiOutput.isNotBlank()) currentInputConnection?.commitText(lastAiOutput, 1)
            hideResultBar()
        })
        resultActionsRow.addView(makeActionChip("Copy", accent = false) {
            if (lastAiOutput.isNotBlank()) copyToClipboard(lastAiOutput)
        })
        resultActionsRow.addView(makeActionChip("Close", accent = false) {
            aiJob?.cancel()
            hideResultBar()
        })
        resultContainer.addView(resultActionsRow)
        contentColumn.addView(resultContainer)

        // 2. Top Studio Toolbar
        toolbarRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(5), dp(5), dp(5), dp(5))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(dp(2), 0, dp(2), dp(4))
            }
        }
        contentColumn.addView(toolbarRow)

        // 3. Collapsible AI Tray
        aiPanelContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(dp(2), 0, dp(2), dp(6))
            }
        }
        contentColumn.addView(aiPanelContainer)

        // 4. Deck Wrapper (supports One-Handed Mode Left/Right rail)
        deckWrapperRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        keyDeckContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        contentColumn.addView(deckWrapperRow)

        rebuildAllVisuals()
        return frame
    }

    // ==================== VISUAL STYLING & PHOTO BACKGROUND ====================

    private fun effectiveAccentColor(): Int {
        if (currentPrefs.themeEditorUnlockedCache && currentPrefs.customAccentColorHex != 0L) {
            return currentPrefs.customAccentColorHex.toInt()
        }
        return activeTheme.aiAccentStart.toArgb()
    }

    private fun effectiveKeyTextColor(): Int {
        if (currentPrefs.themeEditorUnlockedCache && currentPrefs.customKeyTextColorHex != 0L) {
            return currentPrefs.customKeyTextColorHex.toInt()
        }
        return activeTheme.keyText.toArgb()
    }

    private fun effectiveKeyAlpha(): Float {
        if (!currentPrefs.themeEditorUnlockedCache) return 1.0f
        return if (currentPrefs.hasActivePhotoTheme) {
            currentPrefs.keyOpacity
        } else {
            currentPrefs.keyOpacity.coerceAtLeast(0.45f)
        }
    }

    private fun activeKeyShape(): KeyShapeStyle = KeyShapeStyle.fromId(currentPrefs.keyShapeStyle)

    private fun scaledHeight(baseDp: Int): Int =
        (baseDp * currentPrefs.keyboardHeightScale).roundToInt().coerceIn(28, 66)

    private fun scaledTextSp(baseSp: Float): Float =
        (baseSp * currentPrefs.keyFontScale).coerceIn(10f, 26f)

    private fun rebuildAllVisuals() {
        val root = rootFrame ?: return
        root.setBackgroundColor(activeTheme.boardBg.toArgb())

        // Apply custom photo background if unlocked & set
        if (currentPrefs.hasActivePhotoTheme) {
            if (loadedPhotoStamp != currentPrefs.photoBackgroundUpdatedAt || activePhotoBitmap == null) {
                activePhotoBitmap?.let { if (!it.isRecycled) it.recycle() }
                activePhotoBitmap = KeyboardPhotoStorage.loadBitmap(currentPrefs.photoBackgroundPath)
                loadedPhotoStamp = currentPrefs.photoBackgroundUpdatedAt
            }
            val bmp = activePhotoBitmap
            if (bmp != null) {
                photoBgView.setImageBitmap(bmp)
                photoBgView.visibility = View.VISIBLE
                val dimAlpha = (currentPrefs.photoBackgroundDim * 255f).roundToInt().coerceIn(0, 225)
                photoDimView.setBackgroundColor(Color.argb(dimAlpha, 0, 0, 0))
                photoDimView.visibility = View.VISIBLE
            } else {
                photoBgView.visibility = View.GONE
                photoDimView.visibility = View.GONE
            }
        } else {
            photoBgView.visibility = View.GONE
            photoDimView.visibility = View.GONE
        }

        val accent = effectiveAccentColor()
        val keyTxt = effectiveKeyTextColor()
        val toolbarAlpha = if (currentPrefs.hasActivePhotoTheme) 0.65f else 1.0f

        resultContainer.background = makeCardBg(
            fillColor = applyAlpha(activeTheme.toolbarBg.toArgb(), 0.94f),
            strokeColor = accent,
            radiusDp = 14
        )
        resultHeaderLabel.setTextColor(accent)
        resultTextView.setTextColor(keyTxt)

        toolbarRow.background = makeCardBg(
            fillColor = applyAlpha(activeTheme.toolbarBg.toArgb(), toolbarAlpha),
            strokeColor = applyAlpha(activeTheme.keyBorder.toArgb(), 0.65f),
            radiusDp = 12
        )

        rebuildToolbar()
        renderAiTray()
        renderDeckWrapper()
        renderKeyDeck()
    }

    private fun renderDeckWrapper() {
        deckWrapperRow.removeAllViews()
        val mode = currentPrefs.oneHandedMode
        if (mode == "right") {
            deckWrapperRow.addView(buildOneHandedRail(isDockedRight = true))
        }
        deckWrapperRow.addView(keyDeckContainer)
        if (mode == "left") {
            deckWrapperRow.addView(buildOneHandedRail(isDockedRight = false))
        }
    }

    private fun buildOneHandedRail(isDockedRight: Boolean): LinearLayout {
        val accent = effectiveAccentColor()
        val txt = effectiveKeyTextColor()
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(3), dp(6), dp(3), dp(6))
            layoutParams = LinearLayout.LayoutParams(dp(48), LinearLayout.LayoutParams.WRAP_CONTENT)

            addView(TextView(this@KeyCraftInputMethodService).apply {
                text = "⤢"
                gravity = Gravity.CENTER
                setTextColor(txt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                background = makeCardBg(applyAlpha(accent, 0.28f), accent, 20)
                layoutParams = LinearLayout.LayoutParams(dp(38), dp(38)).apply { bottomMargin = dp(10) }
                setOnClickListener {
                    triggerKeyFeedback(it)
                    serviceScope.launch {
                        KeyCraftContainer.getInstance(this@KeyCraftInputMethodService)
                            .preferences.setOneHandedMode("off")
                    }
                }
            })

            addView(TextView(this@KeyCraftInputMethodService).apply {
                text = if (isDockedRight) "◀" else "▶"
                gravity = Gravity.CENTER
                setTextColor(txt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                background = makeCardBg(applyAlpha(activeTheme.keySpecialBg.toArgb(), 0.75f), Color.TRANSPARENT, 20)
                layoutParams = LinearLayout.LayoutParams(dp(38), dp(38))
                setOnClickListener {
                    triggerKeyFeedback(it)
                    val target = if (isDockedRight) "left" else "right"
                    serviceScope.launch {
                        KeyCraftContainer.getInstance(this@KeyCraftInputMethodService)
                            .preferences.setOneHandedMode(target)
                    }
                }
            })
        }
    }

    private fun rebuildToolbar() {
        toolbarRow.removeAllViews()

        val toolsScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val toolsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        toolsRow.addView(makeToolbarIconBtn("😀", active = keyboardMode == KeyboardMode.EMOJI) {
            keyboardMode = if (keyboardMode == KeyboardMode.EMOJI) KeyboardMode.QWERTY else KeyboardMode.EMOJI
            rebuildToolbar()
            renderKeyDeck()
        })
        toolsRow.addView(makeToolbarIconBtn("📋", active = keyboardMode == KeyboardMode.CLIPBOARD) {
            captureCurrentClipboard()
            keyboardMode = if (keyboardMode == KeyboardMode.CLIPBOARD) KeyboardMode.QWERTY else KeyboardMode.CLIPBOARD
            rebuildToolbar()
            renderKeyDeck()
        })
        toolsRow.addView(makeToolbarIconBtn("↔", active = keyboardMode == KeyboardMode.TEXT_EDIT) {
            keyboardMode = if (keyboardMode == KeyboardMode.TEXT_EDIT) KeyboardMode.QWERTY else KeyboardMode.TEXT_EDIT
            rebuildToolbar()
            renderKeyDeck()
        })
        toolsRow.addView(makeToolbarIconBtn("🔖", active = keyboardMode == KeyboardMode.SNIPPETS) {
            keyboardMode = if (keyboardMode == KeyboardMode.SNIPPETS) KeyboardMode.QWERTY else KeyboardMode.SNIPPETS
            rebuildToolbar()
            renderKeyDeck()
        })
        toolsRow.addView(makeToolbarIconBtn("✋", active = currentPrefs.oneHandedMode != "off") {
            val next = when (currentPrefs.oneHandedMode) {
                "off" -> "right"
                "right" -> "left"
                else -> "off"
            }
            serviceScope.launch {
                KeyCraftContainer.getInstance(this@KeyCraftInputMethodService)
                    .preferences.setOneHandedMode(next)
            }
        })
        toolsRow.addView(makeToolbarIconBtn("🌐", active = false) {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showInputMethodPicker()
        })

        toolsScroll.addView(toolsRow)
        toolbarRow.addView(toolsScroll)

        // Prominent Top-Right AI Button
        val aiToggleButton = TextView(this).apply {
            text = if (aiTrayMode == AiTrayMode.NONE) "✨ AI" else "✕ AI"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            background = makeGradientPill(
                startColor = effectiveAccentColor(),
                endColor = activeTheme.aiAccentEnd.toArgb(),
                radiusDp = 12
            )
            setPadding(dp(13), dp(7), dp(13), dp(7))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { leftMargin = dp(6) }
            setOnClickListener {
                triggerKeyFeedback(it)
                aiTrayMode = if (aiTrayMode == AiTrayMode.NONE) AiTrayMode.ACTIONS else AiTrayMode.NONE
                rebuildToolbar()
                renderAiTray()
            }
        }
        toolbarRow.addView(aiToggleButton)
    }

    private fun renderKeyDeck() {
        keyDeckContainer.removeAllViews()
        letterKeyViews.clear()
        shiftKeyView = null

        when (keyboardMode) {
            KeyboardMode.QWERTY -> buildQwertyDeck()
            KeyboardMode.SYMBOLS_1 -> buildSymbols1Deck()
            KeyboardMode.SYMBOLS_2 -> buildSymbols2Deck()
            KeyboardMode.EMOJI -> buildEmojiDeck()
            KeyboardMode.CLIPBOARD -> buildClipboardDeck()
            KeyboardMode.TEXT_EDIT -> buildTextEditDeck()
            KeyboardMode.SNIPPETS -> buildSnippetsDeck()
        }
    }

    // ==================== QWERTY DECK ====================

    private fun buildQwertyDeck() {
        if (currentPrefs.showNumberRow) {
            keyDeckContainer.addView(
                buildCharacterRow(
                    keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
                    sidePaddingDp = 1,
                    keyHeightDp = scaledHeight(35),
                    isNumberRow = true
                )
            )
        }

        val keyH = scaledHeight(46)
        keyDeckContainer.addView(
            buildCharacterRow(listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"), sidePaddingDp = 1, keyHeightDp = keyH)
        )
        keyDeckContainer.addView(
            buildCharacterRow(listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"), sidePaddingDp = 12, keyHeightDp = keyH)
        )
        keyDeckContainer.addView(buildQwertyThirdRow(keyH))
        keyDeckContainer.addView(buildBottomRow(leftSwitchLabel = "?123", targetMode = KeyboardMode.SYMBOLS_1, keyHeightDp = keyH))
    }

    private fun buildQwertyThirdRow(keyHeightDp: Int): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(1), dp(2), dp(1), dp(2))
        }

        val shiftLabel = when {
            isCapsLock -> "⇪"
            isShifted -> "⬆"
            else -> "⇧"
        }
        val shiftBtn = createKeyView(
            label = shiftLabel,
            weight = 1.45f,
            keyHeightDp = keyHeightDp,
            isSpecial = true,
            isHighlighted = isShifted || isCapsLock
        ) {
            val now = System.currentTimeMillis()
            if (isCapsLock) {
                isCapsLock = false
                isShifted = false
            } else if (isShifted && (now - lastShiftTapTime) < 420L) {
                isCapsLock = true
                isShifted = true
            } else {
                isShifted = !isShifted
            }
            lastShiftTapTime = now
            refreshLetterCase()
        }
        shiftKeyView = shiftBtn
        row.addView(shiftBtn)

        listOf("z", "x", "c", "v", "b", "n", "m").forEach { key ->
            val display = if (isShifted || isCapsLock) key.uppercase() else key
            val tv = createKeyView(display, weight = 1f, keyHeightDp = keyHeightDp, isSpecial = false) {
                commitLetter(key)
            }
            attachLongPressAlt(tv, key)
            letterKeyViews.add(tv to key)
            row.addView(tv)
        }

        row.addView(createBackspaceKey(weight = 1.45f, keyHeightDp = keyHeightDp))
        return row
    }

    // ==================== SYMBOLS & NUMBERS DECKS (?123 & =\<) ====================

    private fun buildSymbols1Deck() {
        val keyH = scaledHeight(45)
        keyDeckContainer.addView(buildSymbolRow(listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"), keyH))
        keyDeckContainer.addView(buildSymbolRow(listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/"), keyH))

        val thirdRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(1), dp(2), dp(1), dp(2))
        }
        thirdRow.addView(createKeyView("=\\<", weight = 1.45f, keyHeightDp = keyH, isSpecial = true) {
            keyboardMode = KeyboardMode.SYMBOLS_2
            renderKeyDeck()
        })
        listOf("*", "\"", "'", ":", ";", "!", "?").forEach { sym ->
            thirdRow.addView(createKeyView(sym, weight = 1f, keyHeightDp = keyH, isSpecial = false) {
                currentInputConnection?.commitText(sym, 1)
            })
        }
        thirdRow.addView(createBackspaceKey(weight = 1.45f, keyHeightDp = keyH))
        keyDeckContainer.addView(thirdRow)

        keyDeckContainer.addView(buildBottomRow(leftSwitchLabel = "ABC", targetMode = KeyboardMode.QWERTY, keyHeightDp = keyH))
    }

    private fun buildSymbols2Deck() {
        val keyH = scaledHeight(45)
        keyDeckContainer.addView(buildSymbolRow(listOf("~", "`", "|", "•", "√", "π", "÷", "×", "§", "Δ"), keyH))
        keyDeckContainer.addView(buildSymbolRow(listOf("£", "¢", "€", "¥", "^", "°", "=", "{", "}", "\\"), keyH))

        val thirdRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(1), dp(2), dp(1), dp(2))
        }
        thirdRow.addView(createKeyView("?123", weight = 1.45f, keyHeightDp = keyH, isSpecial = true) {
            keyboardMode = KeyboardMode.SYMBOLS_1
            renderKeyDeck()
        })
        listOf("%", "©", "®", "™", "✓", "[", "]").forEach { sym ->
            thirdRow.addView(createKeyView(sym, weight = 1f, keyHeightDp = keyH, isSpecial = false) {
                currentInputConnection?.commitText(sym, 1)
            })
        }
        thirdRow.addView(createBackspaceKey(weight = 1.45f, keyHeightDp = keyH))
        keyDeckContainer.addView(thirdRow)

        keyDeckContainer.addView(buildBottomRow(leftSwitchLabel = "ABC", targetMode = KeyboardMode.QWERTY, keyHeightDp = keyH))
    }

    // ==================== GBOARD-STYLE CATEGORIZED EMOJI DECK (500+ EMOJIS) ====================

    private fun buildEmojiDeck() {
        val categories = EmojiCatalog.categories
        val safeIdx = selectedEmojiCategoryIdx.coerceIn(0, categories.lastIndex)
        val activeCategory = categories[safeIdx]
        val accent = effectiveAccentColor()

        // Horizontal 8-Category Icon Tab Strip
        val catScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(dp(2), dp(2), dp(2), dp(4))
        }
        val catRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        categories.forEachIndexed { idx, cat ->
            val selected = idx == safeIdx
            catRow.addView(TextView(this).apply {
                text = cat.icon
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                setPadding(dp(11), dp(5), dp(11), dp(5))
                background = makeCardBg(
                    fillColor = if (selected) applyAlpha(accent, 0.28f) else applyAlpha(activeTheme.keySpecialBg.toArgb(), effectiveKeyAlpha()),
                    strokeColor = if (selected) accent else Color.TRANSPARENT,
                    radiusDp = 10
                )
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { rightMargin = dp(5) }
                setOnClickListener {
                    triggerKeyFeedback(it)
                    selectedEmojiCategoryIdx = idx
                    renderKeyDeck()
                }
            })
        }
        catScroll.addView(catRow)
        keyDeckContainer.addView(catScroll)

        // Category Title & Count
        keyDeckContainer.addView(TextView(this).apply {
            text = "${activeCategory.title} (${activeCategory.emojis.size})"
            setTextColor(mutedTextColor())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(6), dp(1), dp(6), dp(3))
        })

        // Scrollable 8-column Emoji Grid
        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(scaledHeight(168))
            )
        }
        val grid = GridLayout(this).apply {
            columnCount = 8
            setPadding(dp(2), dp(2), dp(2), dp(4))
        }
        activeCategory.emojis.forEach { emoji ->
            val tv = TextView(this).apply {
                text = emoji
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
                setPadding(dp(2), dp(7), dp(2), dp(7))
                background = makeKeyCapDrawable(
                    fillColor = Color.TRANSPARENT,
                    pressedColor = applyAlpha(activeTheme.keyBg.toArgb(), 0.7f),
                    shadowColor = Color.TRANSPARENT,
                    keyShape = KeyShapeStyle.ROUNDED
                )
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    height = GridLayout.LayoutParams.WRAP_CONTENT
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                }
                setOnClickListener {
                    triggerKeyFeedback(it)
                    currentInputConnection?.commitText(emoji, 1)
                }
            }
            grid.addView(tv)
        }
        scroll.addView(grid)
        keyDeckContainer.addView(scroll)

        keyDeckContainer.addView(buildUtilityBottomRow())
    }

    // ==================== CLIPBOARD MANAGER DECK ====================

    private fun buildClipboardDeck() {
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(2), dp(6), dp(4))
        }
        header.addView(TextView(this).apply {
            text = "Clipboard History (${clipboardHistory.size})"
            setTextColor(effectiveAccentColor())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        if (clipboardHistory.isNotEmpty()) {
            header.addView(TextView(this).apply {
                text = "Clear"
                setTextColor(mutedTextColor())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setPadding(dp(8), dp(4), dp(8), dp(4))
                setOnClickListener {
                    triggerKeyFeedback(it)
                    clipboardHistory.clear()
                    renderKeyDeck()
                }
            })
        }
        keyDeckContainer.addView(header)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(scaledHeight(168))
            )
        }
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(2), dp(4), dp(4))
        }

        if (clipboardHistory.isEmpty()) {
            list.addView(TextView(this).apply {
                text = "Nothing copied yet. Copy any text from Chrome, WhatsApp, or any app and it will appear here for 1-tap paste."
                setTextColor(mutedTextColor())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                setPadding(dp(8), dp(14), dp(8), dp(14))
            })
        } else {
            clipboardHistory.forEach { clipText ->
                list.addView(TextView(this).apply {
                    text = clipText
                    setTextColor(effectiveKeyTextColor())
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    maxLines = 2
                    background = makeCardBg(
                        fillColor = applyAlpha(activeTheme.keyBg.toArgb(), effectiveKeyAlpha().coerceAtLeast(0.55f)),
                        strokeColor = applyAlpha(activeTheme.keyBorder.toArgb(), 0.7f),
                        radiusDp = 10
                    )
                    setPadding(dp(11), dp(9), dp(11), dp(9))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(6) }
                    setOnClickListener {
                        triggerKeyFeedback(it)
                        currentInputConnection?.commitText(clipText, 1)
                    }
                })
            }
        }
        scroll.addView(list)
        keyDeckContainer.addView(scroll)
        keyDeckContainer.addView(buildUtilityBottomRow())
    }

    // ==================== GBOARD-STYLE TEXT EDITING / CURSOR DECK ====================

    private fun buildTextEditDeck() {
        val keyH = scaledHeight(46)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }

        // Row 1: Select All, Cut, Copy, Paste
        val actionRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actionRow.addView(createKeyView("Select All", 1f, keyH, isSpecial = true, smallLabel = true) {
            currentInputConnection?.performContextMenuAction(android.R.id.selectAll)
        })
        actionRow.addView(createKeyView("Cut", 1f, keyH, isSpecial = true, smallLabel = true) {
            currentInputConnection?.performContextMenuAction(android.R.id.cut)
        })
        actionRow.addView(createKeyView("Copy", 1f, keyH, isSpecial = true, smallLabel = true) {
            currentInputConnection?.performContextMenuAction(android.R.id.copy)
        })
        actionRow.addView(createKeyView("Paste", 1f, keyH, isSpecial = true, smallLabel = true) {
            currentInputConnection?.performContextMenuAction(android.R.id.paste)
        })
        container.addView(actionRow)

        // Row 2: Home, ▲ Up, End
        val navRow1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        navRow1.addView(createKeyView("⇤ Home", 1.2f, keyH, isSpecial = true, smallLabel = true) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_MOVE_HOME)
        })
        navRow1.addView(createKeyView("▲", 1.2f, keyH, isSpecial = false) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_UP)
        })
        navRow1.addView(createKeyView("End ⇥", 1.2f, keyH, isSpecial = true, smallLabel = true) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_MOVE_END)
        })
        container.addView(navRow1)

        // Row 3: ◀ Left, ▼ Down, ▶ Right
        val navRow2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        navRow2.addView(createKeyView("◀", 1.2f, keyH, isSpecial = false) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_LEFT)
        })
        navRow2.addView(createKeyView("▼", 1.2f, keyH, isSpecial = false) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_DOWN)
        })
        navRow2.addView(createKeyView("▶", 1.2f, keyH, isSpecial = false) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_RIGHT)
        })
        container.addView(navRow2)

        keyDeckContainer.addView(container)
        keyDeckContainer.addView(buildUtilityBottomRow())
    }

    // ==================== SNIPPETS DECK ====================

    private fun buildSnippetsDeck() {
        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(scaledHeight(175))
            )
        }
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(6), dp(4), dp(6), dp(4))
        }
        list.addView(TextView(this).apply {
            text = "Loading saved quick snippets..."
            setTextColor(mutedTextColor())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(dp(8), dp(12), dp(8), dp(12))
        })
        scroll.addView(list)
        keyDeckContainer.addView(scroll)

        serviceScope.launch {
            val snippets = try {
                KeyCraftContainer.getInstance(this@KeyCraftInputMethodService)
                    .repository.getAllSnippetsOnce()
            } catch (_: Exception) {
                emptyList()
            }
            list.removeAllViews()
            if (snippets.isEmpty()) {
                list.addView(TextView(this@KeyCraftInputMethodService).apply {
                    text = "No saved snippets yet. Add snippets in the KeyCraft AI Studio tab."
                    setTextColor(mutedTextColor())
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    setPadding(dp(8), dp(16), dp(8), dp(16))
                })
            } else {
                snippets.forEach { snippet ->
                    val card = LinearLayout(this@KeyCraftInputMethodService).apply {
                        orientation = LinearLayout.VERTICAL
                        background = makeCardBg(
                            fillColor = applyAlpha(activeTheme.keyBg.toArgb(), effectiveKeyAlpha().coerceAtLeast(0.55f)),
                            strokeColor = activeTheme.keyBorder.toArgb(),
                            radiusDp = 10
                        )
                        setPadding(dp(10), dp(8), dp(10), dp(8))
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { bottomMargin = dp(6) }
                        setOnClickListener {
                            triggerKeyFeedback(it)
                            currentInputConnection?.commitText(snippet.content, 1)
                        }
                    }
                    card.addView(TextView(this@KeyCraftInputMethodService).apply {
                        text = snippet.title
                        setTextColor(effectiveAccentColor())
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        typeface = Typeface.DEFAULT_BOLD
                    })
                    card.addView(TextView(this@KeyCraftInputMethodService).apply {
                        text = snippet.content
                        setTextColor(effectiveKeyTextColor())
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                        maxLines = 2
                    })
                    list.addView(card)
                }
            }
        }

        keyDeckContainer.addView(buildUtilityBottomRow())
    }

    private fun buildUtilityBottomRow(): LinearLayout {
        val h = scaledHeight(44)
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(1), dp(2), dp(1), dp(2))
            addView(createKeyView("ABC", weight = 1.6f, keyHeightDp = h, isSpecial = true) {
                keyboardMode = KeyboardMode.QWERTY
                rebuildToolbar()
                renderKeyDeck()
            })
            addView(createSpacebarKey(weight = 4.2f, keyHeightDp = h))
            addView(createBackspaceKey(weight = 1.6f, keyHeightDp = h))
        }
    }

    // ==================== BOTTOM ROW ====================

    private fun buildBottomRow(leftSwitchLabel: String, targetMode: KeyboardMode, keyHeightDp: Int): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(1), dp(2), dp(1), dp(2))
        }

        row.addView(createKeyView(leftSwitchLabel, weight = 1.45f, keyHeightDp = keyHeightDp, isSpecial = true) {
            keyboardMode = targetMode
            rebuildToolbar()
            renderKeyDeck()
        })

        val contextChar = when {
            isUrlField -> "/"
            isEmailField -> "@"
            else -> ","
        }
        row.addView(createKeyView(contextChar, weight = 1f, keyHeightDp = keyHeightDp, isSpecial = true) {
            currentInputConnection?.commitText(contextChar, 1)
        })

        row.addView(createSpacebarKey(weight = 4.1f, keyHeightDp = keyHeightDp))

        val periodKey = createKeyView(
            label = if (isUrlField) ".com" else ".",
            weight = if (isUrlField) 1.25f else 1f,
            keyHeightDp = keyHeightDp,
            isSpecial = true,
            smallLabel = isUrlField
        ) {
            currentInputConnection?.commitText(if (isUrlField) ".com" else ".", 1)
        }
        periodKey.setOnLongClickListener {
            triggerKeyFeedback(it)
            currentInputConnection?.commitText(if (isUrlField) "." else ".com", 1)
            true
        }
        row.addView(periodKey)

        val actionLabel = when (currentImeAction) {
            EditorInfo.IME_ACTION_GO -> "Go"
            EditorInfo.IME_ACTION_SEARCH -> "Search"
            EditorInfo.IME_ACTION_SEND -> "Send"
            EditorInfo.IME_ACTION_NEXT -> "Next"
            EditorInfo.IME_ACTION_DONE -> "Done"
            else -> "↵"
        }
        row.addView(createGradientActionKey(label = actionLabel, weight = 1.65f, keyHeightDp = keyHeightDp) {
            handleImeActionKey()
        })

        return row
    }

    /**
     * Spacebar supporting tap (with Double-Space Period) AND horizontal finger swipe to move cursor!
     */
    private fun createSpacebarKey(weight: Float, keyHeightDp: Int): TextView {
        val tv = createKeyView(
            label = if (currentPrefs.spacebarCursorSwipe) "◄  KeyCraft AI  ►" else "English • KeyCraft AI",
            weight = weight,
            keyHeightDp = keyHeightDp,
            isSpecial = false,
            smallLabel = true,
            soundType = KeySoundType.SPACE
        ) {}

        var downX = 0f
        var lastStepX = 0f
        var didSwipe = false
        val stepPx = dp(16).toFloat().coerceAtLeast(18f)

        tv.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    downX = event.x
                    lastStepX = event.x
                    didSwipe = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (currentPrefs.spacebarCursorSwipe) {
                        val dx = event.x - lastStepX
                        if (abs(dx) >= stepPx) {
                            didSwipe = true
                            val keyCode = if (dx > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
                            sendDownUpKeyEvents(keyCode)
                            triggerKeyFeedback(v, KeySoundType.SPACE)
                            lastStepX = event.x
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    v.isPressed = false
                    if (!didSwipe && abs(event.x - downX) < stepPx) {
                        triggerKeyFeedback(v, KeySoundType.SPACE)
                        handleSpacePress()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    true
                }
                else -> false
            }
        }
        return tv
    }

    // ==================== AI TRAY (11 ACTIONS, TONES, 37 COUNTRY LANGUAGES) ====================

    private fun renderAiTray() {
        aiPanelContainer.removeAllViews()
        if (aiTrayMode == AiTrayMode.NONE) {
            aiPanelContainer.visibility = View.GONE
            return
        }
        aiPanelContainer.visibility = View.VISIBLE

        val scroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(2), dp(3), dp(2), dp(3))
        }

        when (aiTrayMode) {
            AiTrayMode.ACTIONS -> {
                AiAction.entries.forEach { action ->
                    row.addView(makeTrayChip(action.label, isBack = false) {
                        handleImeAiAction(action)
                    })
                }
            }

            AiTrayMode.TONES -> {
                row.addView(makeTrayChip("← Tools", isBack = true) {
                    aiTrayMode = AiTrayMode.ACTIONS
                    rebuildToolbar()
                    renderAiTray()
                })
                serviceScope.launch {
                    val tones = try {
                        KeyCraftContainer.getInstance(this@KeyCraftInputMethodService)
                            .repository.getAllTonesOnce()
                    } catch (_: Exception) {
                        BuiltInTones.all
                    }
                    tones.forEach { tone ->
                        row.addView(makeTrayChip("${tone.emoji} ${tone.name}", isBack = false) {
                            runImeTone(tone)
                        })
                    }
                }
            }

            AiTrayMode.LANGUAGES -> {
                row.addView(makeTrayChip("← Tools", isBack = true) {
                    aiTrayMode = AiTrayMode.ACTIONS
                    rebuildToolbar()
                    renderAiTray()
                })
                WorldLanguages.all.forEach { lang ->
                    row.addView(makeTrayChip("${lang.flag} ${lang.languageName}", isBack = false) {
                        runImeTranslate(lang)
                    })
                }
            }

            AiTrayMode.NONE -> Unit
        }

        scroll.addView(row)
        aiPanelContainer.addView(scroll)
    }

    // ==================== INPUT, CLIPBOARD & AI LOGIC ====================

    private fun captureCurrentClipboard() {
        try {
            val clip = clipboardManager?.primaryClip ?: return
            if (clip.itemCount <= 0) return
            val text = clip.getItemAt(0).coerceToText(this)?.toString()?.trim().orEmpty()
            if (text.isNotBlank()) {
                clipboardHistory.remove(text)
                clipboardHistory.addFirst(text)
                while (clipboardHistory.size > 20) {
                    clipboardHistory.removeLast()
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun commitLetter(base: String) {
        val out = if (isShifted || isCapsLock) base.uppercase() else base
        currentInputConnection?.commitText(out, 1)
        if (isShifted && !isCapsLock) {
            isShifted = false
            refreshLetterCase()
        }
    }

    private fun attachLongPressAlt(view: TextView, baseKey: String) {
        val alt = LONG_PRESS_MAP[baseKey.lowercase()] ?: return
        view.setOnLongClickListener {
            if (!currentPrefs.longPressSymbols) return@setOnLongClickListener false
            triggerKeyFeedback(it, KeySoundType.STANDARD)
            currentInputConnection?.commitText(alt, 1)
            true
        }
    }

    private fun handleSpacePress() {
        val now = System.currentTimeMillis()
        val isDouble = currentPrefs.doubleSpacePeriod && (now - lastSpaceTapTime) in 1L..450L
        lastSpaceTapTime = if (isDouble) 0L else now

        val before = readTextBeforeCursor(3)
        if (isDouble && before.length >= 2 &&
            before.endsWith(" ") &&
            before[before.length - 2].isLetterOrDigit() &&
            !isUrlField && !isEmailField
        ) {
            currentInputConnection?.deleteSurroundingText(1, 0)
            currentInputConnection?.commitText(". ", 1)
            if (currentPrefs.autoCapitalize && !isCapsLock) {
                isShifted = true
                refreshLetterCase()
            }
            return
        }

        currentInputConnection?.commitText(" ", 1)
        if (currentPrefs.autoCapitalize && !isCapsLock && !isUrlField && !isEmailField) {
            val trimmed = before.trimEnd()
            if (trimmed.endsWith(".") || trimmed.endsWith("!") || trimmed.endsWith("?")) {
                isShifted = true
                refreshLetterCase()
            }
        }
    }

    private fun deleteOneChar() {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
        } else {
            ic.deleteSurroundingText(1, 0)
        }
    }

    private fun handleImeActionKey() {
        val ic = currentInputConnection ?: return
        when (currentImeAction) {
            EditorInfo.IME_ACTION_GO,
            EditorInfo.IME_ACTION_SEARCH,
            EditorInfo.IME_ACTION_SEND,
            EditorInfo.IME_ACTION_NEXT,
            EditorInfo.IME_ACTION_DONE -> {
                val handled = ic.performEditorAction(currentImeAction)
                if (!handled) sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
            }
            else -> sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        }
    }

    private fun handleImeAiAction(action: AiAction) {
        when (action) {
            AiAction.TONE_CHANGE -> {
                aiTrayMode = AiTrayMode.TONES
                rebuildToolbar()
                renderAiTray()
            }
            AiAction.TRANSLATE -> {
                aiTrayMode = AiTrayMode.LANGUAGES
                rebuildToolbar()
                renderAiTray()
            }
            else -> {
                val input = readFocusedText()
                if (input.isBlank()) {
                    showResult(action.label, "Type some text first to run ${action.label}.", isFinal = false)
                    return
                }
                runImeTransform(AiTransformRequestDto(action = action, text = input), action.label)
            }
        }
    }

    private fun runImeTone(tone: ToneOption) {
        val input = readFocusedText()
        if (input.isBlank()) {
            showResult("${tone.emoji} ${tone.name}", "Type some text first to apply ${tone.name} tone.", isFinal = false)
            return
        }
        runImeTransform(
            AiTransformRequestDto(action = AiAction.TONE_CHANGE, text = input, tone = tone),
            "${tone.emoji} ${tone.name} Tone"
        )
    }

    private fun runImeTransform(request: AiTransformRequestDto, label: String) {
        aiJob?.cancel()
        showResult(label, "Working with KeyCraft AI server...", isFinal = false)
        aiJob = serviceScope.launch {
            try {
                val gateway = KeyCraftContainer.getInstance(this@KeyCraftInputMethodService).aiGateway
                val finalOutput = gateway.streamTransform(request) { partial ->
                    showResult(label, partial, isFinal = false)
                }
                showResult(label, finalOutput, isFinal = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ServerApiException) {
                val msg = if (e.isUnauthorized) {
                    "Please open KeyCraft AI and sign in to your account first."
                } else {
                    e.message
                }
                showResult(label, msg, isFinal = false)
            } catch (e: Exception) {
                Log.e(TAG, "IME AI transform error", e)
                showResult(label, e.localizedMessage ?: "AI request failed.", isFinal = false)
            }
        }
    }

    private fun runImeTranslate(language: CountryLanguage) {
        val input = readFocusedText()
        val label = "${language.flag} ${language.languageName}"
        if (input.isBlank()) {
            showResult(label, "Type some text first to translate to ${language.languageName}.", isFinal = false)
            return
        }
        aiJob?.cancel()
        showResult(label, "Translating to ${language.languageName}...", isFinal = false)
        aiJob = serviceScope.launch {
            try {
                val gateway = KeyCraftContainer.getInstance(this@KeyCraftInputMethodService).aiGateway
                val response = gateway.multiTranslate(
                    AiMultiTranslateRequestDto(text = input, targetLanguages = listOf(language))
                )
                val translated = response.items.firstOrNull()?.translatedText.orEmpty()
                if (translated.isNotBlank()) {
                    showResult(label, translated, isFinal = true)
                } else {
                    showResult(label, "No translation returned.", isFinal = false)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ServerApiException) {
                val msg = if (e.isUnauthorized) {
                    "Please open KeyCraft AI and sign in to your account first."
                } else {
                    e.message
                }
                showResult(label, msg, isFinal = false)
            } catch (e: Exception) {
                Log.e(TAG, "IME translation error", e)
                showResult(label, e.localizedMessage ?: "Translation failed.", isFinal = false)
            }
        }
    }

    private fun readTextBeforeCursor(len: Int): String =
        currentInputConnection?.getTextBeforeCursor(len, 0)?.toString().orEmpty()

    private fun readFocusedText(): String {
        val ic = currentInputConnection ?: return ""
        val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)?.text?.toString()
        if (!extracted.isNullOrBlank()) return extracted.trim()
        val before = ic.getTextBeforeCursor(1000, 0)?.toString().orEmpty()
        val after = ic.getTextAfterCursor(1000, 0)?.toString().orEmpty()
        return (before + after).trim()
    }

    private fun replaceFocusedText(replacement: String) {
        val ic = currentInputConnection ?: return
        val beforeLen = ic.getTextBeforeCursor(2000, 0)?.length ?: 0
        val afterLen = ic.getTextAfterCursor(2000, 0)?.length ?: 0
        ic.deleteSurroundingText(beforeLen, afterLen)
        ic.commitText(replacement, 1)
    }

    private fun copyToClipboard(text: String) {
        clipboardManager?.setPrimaryClip(ClipData.newPlainText("KeyCraft AI", text))
        Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show()
    }

    private fun showResult(title: String, text: String, isFinal: Boolean) {
        resultContainer.visibility = View.VISIBLE
        resultHeaderLabel.text = title
        resultTextView.text = text
        if (isFinal) lastAiOutput = text
    }

    private fun hideResultBar() {
        resultContainer.visibility = View.GONE
        lastAiOutput = ""
    }

    private fun refreshLetterCase() {
        letterKeyViews.forEach { (tv, base) ->
            tv.text = if (isShifted || isCapsLock) base.uppercase() else base
        }
        shiftKeyView?.let { btn ->
            btn.text = when {
                isCapsLock -> "⇪"
                isShifted -> "⬆"
                else -> "⇧"
            }
            val highlighted = isShifted || isCapsLock
            val fill = if (highlighted) effectiveAccentColor()
            else applyAlpha(activeTheme.keySpecialBg.toArgb(), effectiveKeyAlpha())
            btn.background = makeKeyCapDrawable(
                fillColor = fill,
                pressedColor = activeTheme.aiAccentEnd.toArgb(),
                shadowColor = shadowColor(),
                keyShape = activeKeyShape()
            )
            btn.setTextColor(if (highlighted) Color.WHITE else effectiveKeyTextColor())
        }
    }

    // ==================== KEYCAP VIEW FACTORIES ====================

    private fun buildCharacterRow(
        keys: List<String>,
        sidePaddingDp: Int,
        keyHeightDp: Int,
        isNumberRow: Boolean = false
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(sidePaddingDp), dp(2), dp(sidePaddingDp), dp(2))
        }
        keys.forEach { key ->
            val display = if (!isNumberRow && (isShifted || isCapsLock)) key.uppercase() else key
            val tv = createKeyView(
                label = display,
                weight = 1f,
                keyHeightDp = keyHeightDp,
                isSpecial = isNumberRow,
                smallLabel = isNumberRow
            ) {
                if (isNumberRow) {
                    currentInputConnection?.commitText(key, 1)
                } else {
                    commitLetter(key)
                }
            }
            if (!isNumberRow) {
                attachLongPressAlt(tv, key)
                letterKeyViews.add(tv to key)
            }
            row.addView(tv)
        }
        return row
    }

    private fun buildSymbolRow(keys: List<String>, keyHeightDp: Int): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(1), dp(2), dp(1), dp(2))
        }
        keys.forEach { sym ->
            row.addView(createKeyView(sym, weight = 1f, keyHeightDp = keyHeightDp, isSpecial = false) {
                currentInputConnection?.commitText(sym, 1)
            })
        }
        return row
    }

    private fun createBackspaceKey(weight: Float, keyHeightDp: Int): TextView {
        val tv = createKeyView("⌫", weight = weight, keyHeightDp = keyHeightDp, isSpecial = true, soundType = KeySoundType.DELETE) {}
        tv.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    triggerKeyFeedback(v, KeySoundType.DELETE)
                    deleteOneChar()
                    isBackspaceHeld = true
                    mainHandler.postDelayed(backspaceRepeatRunnable, 380L)
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    isBackspaceHeld = false
                    mainHandler.removeCallbacks(backspaceRepeatRunnable)
                    true
                }
                else -> false
            }
        }
        return tv
    }

    private fun createKeyView(
        label: String,
        weight: Float,
        keyHeightDp: Int,
        isSpecial: Boolean,
        isHighlighted: Boolean = false,
        smallLabel: Boolean = false,
        soundType: KeySoundType = KeySoundType.STANDARD,
        onClick: () -> Unit
    ): TextView {
        val baseFill = when {
            isHighlighted -> effectiveAccentColor()
            isSpecial -> activeTheme.keySpecialBg.toArgb()
            else -> activeTheme.keyBg.toArgb()
        }
        val fill = if (isHighlighted) baseFill else applyAlpha(baseFill, effectiveKeyAlpha())
        val pressed = if (activeTheme.isDark) lightenColor(baseFill, 0.22f) else darkenColor(baseFill, 0.12f)
        val textColor = if (isHighlighted) Color.WHITE else effectiveKeyTextColor()
        val baseSp = when {
            smallLabel -> 12.5f
            label.length > 2 -> 12.5f
            else -> 18.5f
        }

        return TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, scaledTextSp(baseSp))
            typeface = if (isSpecial || smallLabel) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            background = makeKeyCapDrawable(
                fillColor = fill,
                pressedColor = applyAlpha(pressed, effectiveKeyAlpha().coerceAtLeast(0.45f)),
                shadowColor = shadowColor(),
                keyShape = activeKeyShape()
            )
            layoutParams = LinearLayout.LayoutParams(0, dp(keyHeightDp), weight).apply {
                setMargins(dp(2), dp(2), dp(2), dp(2))
            }
            setOnClickListener {
                triggerKeyFeedback(it, soundType)
                onClick()
            }
        }
    }

    private fun createGradientActionKey(
        label: String,
        weight: Float,
        keyHeightDp: Int,
        onClick: () -> Unit
    ): TextView {
        val shape = activeKeyShape()
        return TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, scaledTextSp(if (label.length > 2) 13f else 18f))
            typeface = Typeface.DEFAULT_BOLD
            background = makeGradientPill(
                startColor = effectiveAccentColor(),
                endColor = activeTheme.aiAccentEnd.toArgb(),
                radiusDp = shape.cornerRadiusDp
            )
            layoutParams = LinearLayout.LayoutParams(0, dp(keyHeightDp), weight).apply {
                setMargins(dp(2), dp(2), dp(2), dp(2))
            }
            setOnClickListener {
                triggerKeyFeedback(it, KeySoundType.RETURN)
                onClick()
            }
        }
    }

    private fun makeToolbarIconBtn(emoji: String, active: Boolean, onClick: () -> Unit): TextView {
        val accent = effectiveAccentColor()
        return TextView(this).apply {
            text = emoji
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            setTextColor(if (active) Color.WHITE else effectiveKeyTextColor())
            background = makeCardBg(
                fillColor = if (active) accent else applyAlpha(activeTheme.keySpecialBg.toArgb(), effectiveKeyAlpha().coerceAtLeast(0.45f)),
                strokeColor = if (active) accent else Color.TRANSPARENT,
                radiusDp = 9
            )
            setPadding(dp(8), dp(5), dp(8), dp(5))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { rightMargin = dp(4) }
            setOnClickListener {
                triggerKeyFeedback(it)
                onClick()
            }
        }
    }

    private fun makeTrayChip(label: String, isBack: Boolean, onClick: () -> Unit): TextView {
        val accent = effectiveAccentColor()
        val fill = if (isBack) activeTheme.keySpecialBg.toArgb() else activeTheme.keyBg.toArgb()
        val stroke = if (isBack) accent else activeTheme.keyBorder.toArgb()
        val txt = if (isBack) accent else effectiveKeyTextColor()
        return TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(txt)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            background = makeCardBg(applyAlpha(fill, 0.9f), stroke, 11)
            setPadding(dp(12), dp(7), dp(12), dp(7))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(dp(3), 0, dp(3), 0) }
            setOnClickListener {
                triggerKeyFeedback(it)
                onClick()
            }
        }
    }

    private fun makeActionChip(label: String, accent: Boolean, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(if (accent) Color.WHITE else effectiveKeyTextColor())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            background = if (accent) {
                makeGradientPill(effectiveAccentColor(), activeTheme.aiAccentEnd.toArgb(), 9)
            } else {
                makeCardBg(activeTheme.keyBg.toArgb(), activeTheme.keyBorder.toArgb(), 9)
            }
            setPadding(dp(11), dp(6), dp(11), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { leftMargin = dp(6) }
            setOnClickListener {
                triggerKeyFeedback(it)
                onClick()
            }
        }
    }

    // ==================== DRAWABLE HELPERS (SHAPE STYLES + TRANSPARENCY) ====================

    private fun makeKeyCapDrawable(
        fillColor: Int,
        pressedColor: Int,
        shadowColor: Int,
        keyShape: KeyShapeStyle
    ): Drawable {
        val radius = dp(keyShape.cornerRadiusDp).toFloat()

        if (keyShape.isBorderless) {
            val normal = GradientDrawable().apply {
                setColor(Color.TRANSPARENT)
                cornerRadius = radius
            }
            val pressed = GradientDrawable().apply {
                setColor(applyAlpha(effectiveAccentColor(), 0.24f))
                cornerRadius = radius
            }
            return StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_pressed), pressed)
                addState(intArrayOf(), normal)
            }
        }

        if (keyShape.isOutlineOnly) {
            val outlineColor = applyAlpha(effectiveAccentColor(), 0.78f)
            val normal = GradientDrawable().apply {
                setColor(Color.TRANSPARENT)
                setStroke(dp(1).coerceAtLeast(2), outlineColor)
                cornerRadius = radius
            }
            val pressed = GradientDrawable().apply {
                setColor(applyAlpha(effectiveAccentColor(), 0.26f))
                setStroke(dp(1).coerceAtLeast(2), effectiveAccentColor())
                cornerRadius = radius
            }
            return StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_pressed), pressed)
                addState(intArrayOf(), normal)
            }
        }

        val effectiveShadow = if (Color.alpha(fillColor) < 70) Color.TRANSPARENT else shadowColor
        val normalLayer = makeShadowedKeyLayer(fillColor, effectiveShadow, keyShape.cornerRadiusDp)
        val pressedLayer = makeShadowedKeyLayer(pressedColor, Color.TRANSPARENT, keyShape.cornerRadiusDp)
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), pressedLayer)
            addState(intArrayOf(), normalLayer)
        }
    }

    private fun makeShadowedKeyLayer(fillColor: Int, shadowColor: Int, radiusDp: Int): Drawable {
        val radius = dp(radiusDp).toFloat()
        val shadow = GradientDrawable().apply {
            setColor(shadowColor)
            cornerRadius = radius
        }
        val face = GradientDrawable().apply {
            setColor(fillColor)
            cornerRadius = radius
        }
        return LayerDrawable(arrayOf(shadow, face)).apply {
            setLayerInset(0, 0, dp(2), 0, 0)
            setLayerInset(1, 0, 0, 0, dp(2))
        }
    }

    private fun makeCardBg(fillColor: Int, strokeColor: Int, radiusDp: Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(fillColor)
            if (strokeColor != Color.TRANSPARENT) {
                setStroke(dp(1), strokeColor)
            }
            cornerRadius = dp(radiusDp).toFloat()
        }
    }

    private fun makeGradientPill(startColor: Int, endColor: Int, radiusDp: Int): GradientDrawable {
        return GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(startColor, endColor)).apply {
            cornerRadius = dp(radiusDp).toFloat()
        }
    }

    private fun applyAlpha(color: Int, alphaFraction: Float): Int {
        val baseAlpha = Color.alpha(color)
        val newAlpha = (baseAlpha * alphaFraction.coerceIn(0f, 1f)).roundToInt().coerceIn(0, 255)
        return Color.argb(newAlpha, Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun shadowColor(): Int = if (activeTheme.isDark) Color.parseColor("#66000000") else Color.parseColor("#3364748B")

    private fun mutedTextColor(): Int = if (activeTheme.isDark) Color.parseColor("#CBD5E1") else Color.parseColor("#475569")

    private fun lightenColor(color: Int, factor: Float): Int {
        val r = (Color.red(color) + (255 - Color.red(color)) * factor).toInt().coerceIn(0, 255)
        val g = (Color.green(color) + (255 - Color.green(color)) * factor).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) + (255 - Color.blue(color)) * factor).toInt().coerceIn(0, 255)
        return Color.argb(Color.alpha(color), r, g, b)
    }

    private fun darkenColor(color: Int, factor: Float): Int {
        val r = (Color.red(color) * (1f - factor)).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * (1f - factor)).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * (1f - factor)).toInt().coerceIn(0, 255)
        return Color.argb(Color.alpha(color), r, g, b)
    }

    private fun triggerKeyFeedback(view: View, soundType: KeySoundType = KeySoundType.STANDARD) {
        KeyboardFeedbackHelper.triggerKeyFeedback(
            context = this,
            view = view,
            hapticEnabled = currentPrefs.hapticFeedback,
            vibrationIntensity = currentPrefs.vibrationIntensity,
            soundEnabled = currentPrefs.soundEnabled,
            soundVolume = currentPrefs.soundVolume,
            soundType = soundType
        )
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

    override fun onDestroy() {
        super.onDestroy()
        clipboardManager?.removePrimaryClipChangedListener(clipListener)
        activePhotoBitmap?.let { if (!it.isRecycled) it.recycle() }
        activePhotoBitmap = null
        mainHandler.removeCallbacksAndMessages(null)
        prefsJob?.cancel()
        serviceScope.cancel()
    }
}
