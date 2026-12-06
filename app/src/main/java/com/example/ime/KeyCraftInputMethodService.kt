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

/**
 * KeyCraft AI System Keyboard (IME) — Matched to Pixel Emulator Gboard geometry:
 * - Seamless 42dp top utility bar (Clipboard, Cursor D-Pad, Snippets, One-Handed, Switcher, AI)
 * - Exact 10-unit key grid: 43dp key height + 9dp vertical gap (52dp row pitch)
 * - Exact 0.5-key stagger on Row 2 (a..l) and 1.5f Shift / 7×1.0f / 1.5f Backspace on Row 3
 * - Gboard bottom row: ?123 (1.5) | , (1.0) | ☺ Emoji (1.0) | Space (4.0) | . (1.0) | Pill Action (1.5)
 * - Dedicated 1234 Numpad deck + ?123 / =\< Symbols decks
 * - Zero-jump Emoji, Clipboard, Cursor Edit & Snippets panels matching exact QWERTY height
 */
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
    private lateinit var toolbarDivider: View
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

    private enum class KeyboardMode { QWERTY, SYMBOLS_1, SYMBOLS_2, NUMPAD, EMOJI, CLIPBOARD, TEXT_EDIT, SNIPPETS }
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
                            prefs.longPressSymbols != currentPrefs.longPressSymbols ||
                            prefs.spacebarCursorSwipe != currentPrefs.spacebarCursorSwipe ||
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
            KeyboardMode.NUMPAD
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
            setPadding(0, 0, 0, dp(8))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        }
        frame.addView(contentColumn)

        // 1. Live AI Result Preview Card (collapsible above toolbar)
        resultContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(12), dp(9), dp(12), dp(9))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(dp(6), dp(4), dp(6), dp(4))
            }
        }

        resultHeaderLabel = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(3))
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
            setPadding(0, dp(7), 0, 0)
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

        // 2. Seamless Gboard-height (42dp) Top Utility Strip
        toolbarRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), 0, dp(6), 0)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(42)
            )
        }
        contentColumn.addView(toolbarRow)

        toolbarDivider = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1))
        }
        contentColumn.addView(toolbarDivider)

        // 3. Collapsible AI Tray
        aiPanelContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(dp(3), dp(3), dp(3), dp(2))
            }
        }
        contentColumn.addView(aiPanelContainer)

        // 4. Deck Wrapper (exact 3dp side padding like Gboard + One-Handed support)
        deckWrapperRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(3), dp(4), dp(3), 0)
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

    // ==================== GBOARD GEOMETRY & STYLING HELPERS ====================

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

    private fun scaledKeyHeightDp(baseDp: Int = 43): Int =
        (baseDp * currentPrefs.keyboardHeightScale).roundToInt().coerceIn(32, 62)

    private fun scaledNumberRowHeightDp(): Int =
        (36 * currentPrefs.keyboardHeightScale).roundToInt().coerceIn(28, 50)

    private fun scaledTextSp(baseSp: Float): Float =
        (baseSp * currentPrefs.keyFontScale).coerceIn(10f, 27f)

    /**
     * Exact total height (in dp) of the QWERTY key deck so that Emoji, Clipboard,
     * Text Edit, and Snippets decks match Gboard's exact zero-jump height!
     */
    private fun exactDeckHeightDp(): Int {
        val mainRowPitch = scaledKeyHeightDp(43) + 9 // 43dp key + 4.5dp top + 4.5dp bottom = 52dp
        val numRowPitch = if (currentPrefs.showNumberRow) scaledNumberRowHeightDp() + 6 else 0
        return numRowPitch + (mainRowPitch * 4)
    }

    private fun rebuildAllVisuals() {
        val root = rootFrame ?: return
        root.setBackgroundColor(activeTheme.boardBg.toArgb())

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

        resultContainer.background = makeCardBg(
            fillColor = applyAlpha(activeTheme.toolbarBg.toArgb(), 0.94f),
            strokeColor = accent,
            radiusDp = 14
        )
        resultHeaderLabel.setTextColor(accent)
        resultTextView.setTextColor(keyTxt)

        toolbarRow.setBackgroundColor(
            if (currentPrefs.hasActivePhotoTheme) applyAlpha(activeTheme.toolbarBg.toArgb(), 0.55f)
            else activeTheme.boardBg.toArgb()
        )
        toolbarDivider.setBackgroundColor(applyAlpha(activeTheme.keyBorder.toArgb(), 0.35f))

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

        val toolsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
        }

        // Gboard-style clean evenly distributed toolbar icons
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

        toolbarRow.addView(toolsRow)

        // Prominent Top-Right AI Pill Button
        val aiToggleButton = TextView(this).apply {
            text = if (aiTrayMode == AiTrayMode.NONE) "✨ AI" else "✕ AI"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            background = makeGradientPill(
                startColor = effectiveAccentColor(),
                endColor = activeTheme.aiAccentEnd.toArgb(),
                radiusDp = 16
            )
            setPadding(dp(13), dp(6), dp(13), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                dp(32)
            ).apply { leftMargin = dp(4) }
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
            KeyboardMode.NUMPAD -> buildNumpadDeck()
            KeyboardMode.EMOJI -> buildEmojiDeck()
            KeyboardMode.CLIPBOARD -> buildClipboardDeck()
            KeyboardMode.TEXT_EDIT -> buildTextEditDeck()
            KeyboardMode.SNIPPETS -> buildSnippetsDeck()
        }
    }

    // ==================== EXACT GBOARD QWERTY DECK ====================

    private fun buildQwertyDeck() {
        val mainKeyH = scaledKeyHeightDp(43)

        // Optional Dedicated Number Row (1-0) — exact Gboard 36dp height
        if (currentPrefs.showNumberRow) {
            keyDeckContainer.addView(
                buildCharacterRow(
                    keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
                    keyHeightDp = scaledNumberRowHeightDp(),
                    rowVerticalMarginDp = 3,
                    isNumberRow = true,
                    staggerHalfKey = false
                )
            )
        }

        // Row 1: q w e r t y u i o p (10 × 1.0f = 10.0f)
        keyDeckContainer.addView(
            buildCharacterRow(
                keys = listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
                keyHeightDp = mainKeyH,
                rowVerticalMarginDp = 4,
                isNumberRow = false,
                staggerHalfKey = false
            )
        )

        // Row 2: [0.5f spacer] a s d f g h j k l [0.5f spacer] = 10.0f exact Gboard stagger
        keyDeckContainer.addView(
            buildCharacterRow(
                keys = listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"),
                keyHeightDp = mainKeyH,
                rowVerticalMarginDp = 4,
                isNumberRow = false,
                staggerHalfKey = true
            )
        )

        // Row 3: ⇧ (1.5f) + z..m (7 × 1.0f) + ⌫ (1.5f) = 10.0f
        keyDeckContainer.addView(buildQwertyThirdRow(mainKeyH))

        // Row 4: ?123 (1.5f) + , (1.0f) + ☺ (1.0f) + Space (4.0f) + . (1.0f) + Action (1.5f) = 10.0f
        keyDeckContainer.addView(
            buildGboardBottomRow(
                leftSwitchLabel = "?123",
                leftTargetMode = KeyboardMode.SYMBOLS_1,
                middleLeftIsNumpad = false,
                keyHeightDp = mainKeyH
            )
        )
    }

    private fun buildQwertyThirdRow(keyHeightDp: Int): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, dp(4))
        }

        val shiftLabel = when {
            isCapsLock -> "⇪"
            isShifted -> "⬆"
            else -> "⇧"
        }
        val shiftBtn = createKeyView(
            label = shiftLabel,
            weight = 1.5f,
            keyHeightDp = keyHeightDp,
            isSpecial = true,
            isHighlighted = isShifted || isCapsLock,
            extraRightMarginDp = 3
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
            val hint = if (currentPrefs.longPressSymbols) LONG_PRESS_MAP[key] else null
            val keyFrame = createLetterKeyWithHint(
                displayLabel = display,
                hintLabel = hint,
                weight = 1f,
                keyHeightDp = keyHeightDp,
                baseKey = key
            )
            row.addView(keyFrame)
        }

        row.addView(createBackspaceKey(weight = 1.5f, keyHeightDp = keyHeightDp, extraLeftMarginDp = 3))
        return row
    }

    // ==================== GBOARD SYMBOLS (?123, =\<) & NUMPAD (1234) ====================

    private fun buildSymbols1Deck() {
        val keyH = scaledKeyHeightDp(43)
        // Keep vertical alignment consistent if Number Row was active
        if (currentPrefs.showNumberRow) {
            keyDeckContainer.addView(
                buildSymbolRow(listOf("~", "`", "|", "•", "√", "π", "÷", "×", "€", "₹"), scaledNumberRowHeightDp(), 3, isSubRow = true)
            )
        }
        keyDeckContainer.addView(buildSymbolRow(listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"), keyH, 4))
        keyDeckContainer.addView(buildSymbolRow(listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/"), keyH, 4))

        val thirdRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(4), 0, dp(4))
        }
        thirdRow.addView(createKeyView("=\\<", weight = 1.5f, keyHeightDp = keyH, isSpecial = true, extraRightMarginDp = 3) {
            keyboardMode = KeyboardMode.SYMBOLS_2
            renderKeyDeck()
        })
        listOf("*", "\"", "'", ":", ";", "!", "?").forEach { sym ->
            thirdRow.addView(createKeyView(sym, weight = 1f, keyHeightDp = keyH, isSpecial = false) {
                currentInputConnection?.commitText(sym, 1)
            })
        }
        thirdRow.addView(createBackspaceKey(weight = 1.5f, keyHeightDp = keyH, extraLeftMarginDp = 3))
        keyDeckContainer.addView(thirdRow)

        // Bottom row matches Gboard: ABC | , | 1234 (Numpad!) | Space | . | Action
        keyDeckContainer.addView(
            buildGboardBottomRow(
                leftSwitchLabel = "ABC",
                leftTargetMode = KeyboardMode.QWERTY,
                middleLeftIsNumpad = true,
                keyHeightDp = keyH
            )
        )
    }

    private fun buildSymbols2Deck() {
        val keyH = scaledKeyHeightDp(43)
        if (currentPrefs.showNumberRow) {
            keyDeckContainer.addView(
                buildSymbolRow(listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"), scaledNumberRowHeightDp(), 3, isSubRow = true)
            )
        }
        keyDeckContainer.addView(buildSymbolRow(listOf("~", "`", "|", "•", "√", "π", "÷", "×", "§", "Δ"), keyH, 4))
        keyDeckContainer.addView(buildSymbolRow(listOf("£", "¢", "€", "¥", "^", "°", "=", "{", "}", "\\"), keyH, 4))

        val thirdRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(4), 0, dp(4))
        }
        thirdRow.addView(createKeyView("?123", weight = 1.5f, keyHeightDp = keyH, isSpecial = true, extraRightMarginDp = 3) {
            keyboardMode = KeyboardMode.SYMBOLS_1
            renderKeyDeck()
        })
        listOf("%", "©", "®", "™", "✓", "[", "]").forEach { sym ->
            thirdRow.addView(createKeyView(sym, weight = 1f, keyHeightDp = keyH, isSpecial = false) {
                currentInputConnection?.commitText(sym, 1)
            })
        }
        thirdRow.addView(createBackspaceKey(weight = 1.5f, keyHeightDp = keyH, extraLeftMarginDp = 3))
        keyDeckContainer.addView(thirdRow)

        keyDeckContainer.addView(
            buildGboardBottomRow(
                leftSwitchLabel = "ABC",
                leftTargetMode = KeyboardMode.QWERTY,
                middleLeftIsNumpad = true,
                keyHeightDp = keyH
            )
        )
    }

    /**
     * Exact Gboard 4-row Calculator/Phone Numpad (1234 button on ?123 or numeric input fields).
     */
    private fun buildNumpadDeck() {
        val totalH = exactDeckHeightDp()
        val numRowH = ((totalH - 32) / 4).coerceIn(42, 66)

        val rows = listOf(
            listOf("-" to true, "1" to false, "2" to false, "3" to false, "BACK" to true),
            listOf("+" to true, "4" to false, "5" to false, "6" to false, "SPACE" to true),
            listOf("*" to true, "7" to false, "8" to false, "9" to false, "#" to true)
        )
        rows.forEach { items ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(4), 0, dp(4))
            }
            items.forEachIndexed { idx, (label, isSpecial) ->
                val weight = if (idx == 0 || idx == 4) 1.35f else 2.1f
                when (label) {
                    "BACK" -> row.addView(createBackspaceKey(weight = weight, keyHeightDp = numRowH))
                    "SPACE" -> row.addView(createKeyView("␣", weight = weight, keyHeightDp = numRowH, isSpecial = true, soundType = KeySoundType.SPACE) {
                        currentInputConnection?.commitText(" ", 1)
                    })
                    else -> row.addView(createKeyView(label, weight = weight, keyHeightDp = numRowH, isSpecial = isSpecial) {
                        currentInputConnection?.commitText(label, 1)
                    })
                }
            }
            keyDeckContainer.addView(row)
        }

        // Bottom row of Numpad: ABC | , | 0 | . | Action
        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(4), 0, dp(4))
        }
        bottom.addView(createKeyView("ABC", weight = 1.35f, keyHeightDp = numRowH, isSpecial = true, pillStyle = true) {
            keyboardMode = KeyboardMode.QWERTY
            rebuildToolbar()
            renderKeyDeck()
        })
        bottom.addView(createKeyView(",", weight = 1.2f, keyHeightDp = numRowH, isSpecial = true) {
            currentInputConnection?.commitText(",", 1)
        })
        bottom.addView(createKeyView("0", weight = 3.9f, keyHeightDp = numRowH, isSpecial = false) {
            currentInputConnection?.commitText("0", 1)
        })
        bottom.addView(createKeyView(".", weight = 1.2f, keyHeightDp = numRowH, isSpecial = true) {
            currentInputConnection?.commitText(".", 1)
        })
        bottom.addView(createGradientActionKey(label = currentActionLabel(), weight = 1.35f, keyHeightDp = numRowH) {
            handleImeActionKey()
        })
        keyDeckContainer.addView(bottom)
    }

    // ==================== GBOARD-EXACT ZERO-JUMP EMOJI PANEL ====================

    private fun buildEmojiDeck() {
        val totalDeckH = exactDeckHeightDp()
        val categories = EmojiCatalog.categories
        val safeIdx = selectedEmojiCategoryIdx.coerceIn(0, categories.lastIndex)
        val activeCategory = categories[safeIdx]
        val accent = effectiveAccentColor()

        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(totalDeckH)
            )
        }

        // 1. Gboard-Style Full-Width 8-Tab Category Bar (all 8 icons visible at once with bottom underline)
        val catRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(38)
            )
        }
        categories.forEachIndexed { idx, cat ->
            val selected = idx == safeIdx
            val tabCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
                setOnClickListener {
                    triggerKeyFeedback(it)
                    selectedEmojiCategoryIdx = idx
                    renderKeyDeck()
                }
            }
            tabCol.addView(TextView(this).apply {
                text = cat.icon
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                alpha = if (selected) 1.0f else 0.55f
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    0,
                    1f
                )
            })
            tabCol.addView(View(this).apply {
                setBackgroundColor(if (selected) accent else Color.TRANSPARENT)
                layoutParams = LinearLayout.LayoutParams(
                    dp(24),
                    dp(2)
                )
            })
            catRow.addView(tabCol)
        }
        wrapper.addView(catRow)

        // Category label
        wrapper.addView(TextView(this).apply {
            text = "${activeCategory.title} (${activeCategory.emojis.size})"
            setTextColor(mutedTextColor())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(8), dp(2), dp(8), dp(2))
        })

        // 2. Scrollable 8-Column Emoji Grid filling remaining exact height
        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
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
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f)
                setPadding(dp(2), dp(6), dp(2), dp(6))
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
        wrapper.addView(scroll)

        // 3. Bottom Bar aligned identically to QWERTY Row 4 (ABC | Space | ⌫)
        wrapper.addView(buildUtilityBottomRow())
        keyDeckContainer.addView(wrapper)
    }

    // ==================== CLIPBOARD MANAGER DECK (EXACT DECK HEIGHT) ====================

    private fun buildClipboardDeck() {
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(exactDeckHeightDp())
            )
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(2), dp(8), dp(4))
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
        wrapper.addView(header)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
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
        wrapper.addView(scroll)
        wrapper.addView(buildUtilityBottomRow())
        keyDeckContainer.addView(wrapper)
    }

    // ==================== GBOARD-STYLE TEXT EDITING / CURSOR DECK ====================

    private fun buildTextEditDeck() {
        val totalH = exactDeckHeightDp()
        val keyH = scaledKeyHeightDp(43)
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(totalH))
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(2), dp(4), dp(2))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }

        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(3), 0, dp(3))
        }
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

        val navRow1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(3), 0, dp(3))
        }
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

        val navRow2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(3), 0, dp(3))
        }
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

        wrapper.addView(container)
        wrapper.addView(buildUtilityBottomRow())
        keyDeckContainer.addView(wrapper)
    }

    // ==================== SNIPPETS DECK (EXACT DECK HEIGHT) ====================

    private fun buildSnippetsDeck() {
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(exactDeckHeightDp())
            )
        }

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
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
        wrapper.addView(scroll)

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

        wrapper.addView(buildUtilityBottomRow())
        keyDeckContainer.addView(wrapper)
    }

    private fun buildUtilityBottomRow(): LinearLayout {
        val h = scaledKeyHeightDp(43)
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(4), 0, dp(4))
            addView(createKeyView("ABC", weight = 1.5f, keyHeightDp = h, isSpecial = true, pillStyle = true) {
                keyboardMode = KeyboardMode.QWERTY
                rebuildToolbar()
                renderKeyDeck()
            })
            addView(createSpacebarKey(weight = 7.0f, keyHeightDp = h))
            addView(createBackspaceKey(weight = 1.5f, keyHeightDp = h))
        }
    }

    // ==================== EXACT GBOARD BOTTOM ROW (10.0f TOTAL GRID) ====================

    private fun buildGboardBottomRow(
        leftSwitchLabel: String,
        leftTargetMode: KeyboardMode,
        middleLeftIsNumpad: Boolean,
        keyHeightDp: Int
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, dp(4))
        }

        // 1. ?123 / ABC pill button (1.5f)
        row.addView(
            createKeyView(leftSwitchLabel, weight = 1.5f, keyHeightDp = keyHeightDp, isSpecial = true, pillStyle = true) {
                keyboardMode = leftTargetMode
                rebuildToolbar()
                renderKeyDeck()
            }
        )

        // 2. Context Comma / Slash / @ key (1.0f)
        val contextChar = when {
            isUrlField -> "/"
            isEmailField -> "@"
            else -> ","
        }
        row.addView(createKeyView(contextChar, weight = 1.0f, keyHeightDp = keyHeightDp, isSpecial = true) {
            currentInputConnection?.commitText(contextChar, 1)
        })

        // 3. Gboard Bottom-Row Emoji Button (☺) in QWERTY, or 1234 Numpad Switcher in Symbols (1.0f)
        if (middleLeftIsNumpad) {
            row.addView(createKeyView("1234", weight = 1.0f, keyHeightDp = keyHeightDp, isSpecial = true, smallLabel = true) {
                keyboardMode = KeyboardMode.NUMPAD
                rebuildToolbar()
                renderKeyDeck()
            })
        } else {
            row.addView(createKeyView("☺", weight = 1.0f, keyHeightDp = keyHeightDp, isSpecial = true) {
                keyboardMode = KeyboardMode.EMOJI
                rebuildToolbar()
                renderKeyDeck()
            })
        }

        // 4. Spacebar (4.0f)
        row.addView(createSpacebarKey(weight = 4.0f, keyHeightDp = keyHeightDp))

        // 5. Period / .com key (1.0f)
        val periodKey = createKeyView(
            label = if (isUrlField) ".com" else ".",
            weight = 1.0f,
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

        // 6. Material You Stadium / Pill Action Button (1.5f)
        row.addView(createGradientActionKey(label = currentActionLabel(), weight = 1.5f, keyHeightDp = keyHeightDp) {
            handleImeActionKey()
        })

        return row
    }

    private fun currentActionLabel(): String = when (currentImeAction) {
        EditorInfo.IME_ACTION_GO -> "Go"
        EditorInfo.IME_ACTION_SEARCH -> "Search"
        EditorInfo.IME_ACTION_SEND -> "Send"
        EditorInfo.IME_ACTION_NEXT -> "Next"
        EditorInfo.IME_ACTION_DONE -> "Done"
        else -> "↵"
    }

    private fun createSpacebarKey(weight: Float, keyHeightDp: Int): TextView {
        val tv = createKeyView(
            label = "English",
            weight = weight,
            keyHeightDp = keyHeightDp,
            isSpecial = false,
            smallLabel = true,
            mutedLabel = true,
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

    // ==================== AI TRAY ====================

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
            setPadding(dp(2), dp(2), dp(2), dp(2))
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
                while (clipboardHistory.size > 20) clipboardHistory.removeLast()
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

    // ==================== GBOARD KEYCAP VIEW FACTORIES ====================

    private fun buildCharacterRow(
        keys: List<String>,
        keyHeightDp: Int,
        rowVerticalMarginDp: Int,
        isNumberRow: Boolean,
        staggerHalfKey: Boolean
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(rowVerticalMarginDp), 0, dp(rowVerticalMarginDp))
        }
        if (staggerHalfKey) {
            row.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 0.5f) })
        }

        keys.forEach { key ->
            if (isNumberRow) {
                row.addView(
                    createKeyView(
                        label = key,
                        weight = 1f,
                        keyHeightDp = keyHeightDp,
                        isSpecial = false,
                        smallLabel = true
                    ) {
                        currentInputConnection?.commitText(key, 1)
                    }
                )
            } else {
                val display = if (isShifted || isCapsLock) key.uppercase() else key
                // Show tiny Gboard-style top-right hint digit/symbol when long-press symbols enabled
                val hint = if (currentPrefs.longPressSymbols) {
                    val alt = LONG_PRESS_MAP[key]
                    if (currentPrefs.showNumberRow && alt != null && alt.all { it.isDigit() }) null else alt
                } else null
                row.addView(
                    createLetterKeyWithHint(
                        displayLabel = display,
                        hintLabel = hint,
                        weight = 1f,
                        keyHeightDp = keyHeightDp,
                        baseKey = key
                    )
                )
            }
        }

        if (staggerHalfKey) {
            row.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 0.5f) })
        }
        return row
    }

    /**
     * Exact Gboard letter keycap with centered sans-serif glyph + subtle top-right long-press hint!
     */
    private fun createLetterKeyWithHint(
        displayLabel: String,
        hintLabel: String?,
        weight: Float,
        keyHeightDp: Int,
        baseKey: String
    ): FrameLayout {
        val baseFill = activeTheme.keyBg.toArgb()
        val fill = applyAlpha(baseFill, effectiveKeyAlpha())
        val pressed = if (activeTheme.isDark) lightenColor(baseFill, 0.22f) else darkenColor(baseFill, 0.12f)
        val txtColor = effectiveKeyTextColor()

        val container = FrameLayout(this).apply {
            background = makeKeyCapDrawable(
                fillColor = fill,
                pressedColor = applyAlpha(pressed, effectiveKeyAlpha().coerceAtLeast(0.45f)),
                shadowColor = shadowColor(),
                keyShape = activeKeyShape()
            )
            layoutParams = LinearLayout.LayoutParams(0, dp(keyHeightDp), weight).apply {
                setMargins(dp(2.5f), 0, dp(2.5f), 0)
            }
            isClickable = true
            isFocusable = true
            setOnClickListener {
                triggerKeyFeedback(it, KeySoundType.STANDARD)
                commitLetter(baseKey)
            }
        }

        val mainTv = TextView(this).apply {
            text = displayLabel
            gravity = Gravity.CENTER
            setTextColor(txtColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, scaledTextSp(21f))
            typeface = Typeface.SANS_SERIF
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        container.addView(mainTv)
        letterKeyViews.add(mainTv to baseKey)

        if (!hintLabel.isNullOrBlank()) {
            val hintTv = TextView(this).apply {
                text = hintLabel
                setTextColor(applyAlpha(txtColor, 0.45f))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f)
                setPadding(0, dp(2), dp(3.5f), 0)
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP or Gravity.END
                )
            }
            container.addView(hintTv)
        }

        val alt = LONG_PRESS_MAP[baseKey.lowercase()]
        if (alt != null) {
            container.setOnLongClickListener {
                if (!currentPrefs.longPressSymbols) return@setOnLongClickListener false
                triggerKeyFeedback(it, KeySoundType.STANDARD)
                currentInputConnection?.commitText(alt, 1)
                true
            }
        }

        return container
    }

    private fun buildSymbolRow(
        keys: List<String>,
        keyHeightDp: Int,
        rowVerticalMarginDp: Int,
        isSubRow: Boolean = false
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(rowVerticalMarginDp), 0, dp(rowVerticalMarginDp))
        }
        keys.forEach { sym ->
            row.addView(
                createKeyView(sym, weight = 1f, keyHeightDp = keyHeightDp, isSpecial = false, smallLabel = isSubRow) {
                    currentInputConnection?.commitText(sym, 1)
                }
            )
        }
        return row
    }

    private fun createBackspaceKey(weight: Float, keyHeightDp: Int, extraLeftMarginDp: Int = 0): TextView {
        val tv = createKeyView(
            label = "⌫",
            weight = weight,
            keyHeightDp = keyHeightDp,
            isSpecial = true,
            extraLeftMarginDp = extraLeftMarginDp,
            soundType = KeySoundType.DELETE
        ) {}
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
        mutedLabel: Boolean = false,
        pillStyle: Boolean = false,
        extraLeftMarginDp: Int = 0,
        extraRightMarginDp: Int = 0,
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
        val rawTextColor = if (isHighlighted) Color.WHITE else effectiveKeyTextColor()
        val textColor = if (mutedLabel) applyAlpha(rawTextColor, 0.60f) else rawTextColor
        val baseSp = when {
            mutedLabel -> 13f
            smallLabel -> 13.5f
            label.length > 2 -> 13.5f
            else -> 20f
        }
        val shape = activeKeyShape()
        val effectiveRadiusOverride = if (pillStyle && shape == KeyShapeStyle.ROUNDED) 22 else null

        return TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, scaledTextSp(baseSp))
            typeface = if (isSpecial && label.length > 1) Typeface.DEFAULT_BOLD else Typeface.SANS_SERIF
            background = makeKeyCapDrawable(
                fillColor = fill,
                pressedColor = applyAlpha(pressed, effectiveKeyAlpha().coerceAtLeast(0.45f)),
                shadowColor = shadowColor(),
                keyShape = shape,
                radiusOverrideDp = effectiveRadiusOverride
            )
            layoutParams = LinearLayout.LayoutParams(0, dp(keyHeightDp), weight).apply {
                setMargins(
                    dp(2.5f) + dp(extraLeftMarginDp),
                    0,
                    dp(2.5f) + dp(extraRightMarginDp),
                    0
                )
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
        val radius = if (shape == KeyShapeStyle.ROUNDED) 22 else shape.cornerRadiusDp
        return TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, scaledTextSp(if (label.length > 2) 13.5f else 20f))
            typeface = Typeface.DEFAULT_BOLD
            background = makeGradientPill(
                startColor = effectiveAccentColor(),
                endColor = activeTheme.aiAccentEnd.toArgb(),
                radiusDp = radius
            )
            layoutParams = LinearLayout.LayoutParams(0, dp(keyHeightDp), weight).apply {
                setMargins(dp(2.5f), 0, dp(2.5f), 0)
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
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f)
            setTextColor(if (active) Color.WHITE else effectiveKeyTextColor())
            background = makeCardBg(
                fillColor = if (active) applyAlpha(accent, 0.28f) else Color.TRANSPARENT,
                strokeColor = if (active) accent else Color.TRANSPARENT,
                radiusDp = 16
            )
            layoutParams = LinearLayout.LayoutParams(0, dp(34), 1f).apply {
                setMargins(dp(2), 0, dp(2), 0)
            }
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
            background = makeCardBg(applyAlpha(fill, 0.92f), stroke, 12)
            setPadding(dp(12), dp(6), dp(12), dp(6))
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
                makeGradientPill(effectiveAccentColor(), activeTheme.aiAccentEnd.toArgb(), 10)
            } else {
                makeCardBg(activeTheme.keyBg.toArgb(), activeTheme.keyBorder.toArgb(), 10)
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

    // ==================== DRAWABLE HELPERS ====================

    private fun makeKeyCapDrawable(
        fillColor: Int,
        pressedColor: Int,
        shadowColor: Int,
        keyShape: KeyShapeStyle,
        radiusOverrideDp: Int? = null
    ): Drawable {
        val baseRadiusDp = radiusOverrideDp ?: if (keyShape == KeyShapeStyle.ROUNDED) 6 else keyShape.cornerRadiusDp
        val radius = dp(baseRadiusDp).toFloat()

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
        val normalLayer = makeShadowedKeyLayer(fillColor, effectiveShadow, baseRadiusDp)
        val pressedLayer = makeShadowedKeyLayer(pressedColor, Color.TRANSPARENT, baseRadiusDp)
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
            setLayerInset(0, 0, dp(1.2f), 0, 0)
            setLayerInset(1, 0, 0, 0, dp(1.2f))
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

    private fun shadowColor(): Int = if (activeTheme.isDark) Color.parseColor("#55000000") else Color.parseColor("#2A64748B")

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

    private fun dp(value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics).toInt()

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
