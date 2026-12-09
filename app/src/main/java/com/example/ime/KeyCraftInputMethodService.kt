package com.example.ime

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.StateListDrawable
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.text.TextUtils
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
import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.R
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
 * KeyCraft AI System Keyboard (IME) — Pixel-exact Gboard layout & KeyCraft Studio visual polish:
 * - GboardKeyRowView 10.0-unit virtual grid: every letter key across Rows 1, 2, 3 has identical width
 * - Crisp Material vector drawables (no raw emojis or broken Unicode arrows on Shift/Backspace/Enter/Toolbar)
 * - Exact Gboard bottom row: ?123 (1.5) | , (1.0) | Emoji (1.0) | Space (4.0) | . (1.0) | Action (1.5)
 * - Dedicated 1234 Numpad deck + ?123 / =\< Symbols decks
 * - Zero-jump Emoji, Clipboard, Cursor Edit & Snippets panels matching exact QWERTY height
 * - Seamless IME window navigation bar color & edge-to-edge inset handling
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
    private var bottomSystemInsetPx = 0

    private var keyboardMode = KeyboardMode.QWERTY
    private var selectedTranslateRegion = "All"
    private var cachedTones: List<ToneOption> = BuiltInTones.all
    private var lastAiOutput = ""
    private var currentImeAction = EditorInfo.IME_ACTION_UNSPECIFIED
    private var isUrlField = false
    private var isEmailField = false
    private var isPasswordField = false
    private var isSameProcessInput = false
    private var isWebInput = false

    private val clipboardHistory = ArrayDeque<String>()
    private var clipboardManager: ClipboardManager? = null
    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener {
        captureCurrentClipboard()
    }

    private var rootLayout: ImeRootLayout? = null
    private lateinit var photoBgView: ImageView
    private lateinit var photoDimView: View
    private lateinit var contentColumn: LinearLayout
    private lateinit var resultContainer: LinearLayout
    private lateinit var resultHeaderLabel: TextView
    private lateinit var resultTextView: TextView
    private lateinit var toolbarRow: LinearLayout
    private lateinit var toolbarDivider: View
    private lateinit var deckWrapperRow: LinearLayout
    private lateinit var keyDeckContainer: LinearLayout

    private val letterKeyViews = mutableListOf<Pair<TextView, String>>()
    private var shiftKeyContainer: FrameLayout? = null
    private var shiftIconView: ImageView? = null

    private var isBackspaceHeld = false
    private var backspaceTickCount = 0
    private var activeBackspaceView: View? = null
    private val backspaceRepeatRunnable = object : Runnable {
        override fun run() {
            if (!isBackspaceHeld) return
            backspaceTickCount++
            if (backspaceTickCount >= 16) {
                deleteWordOrChunk()
            } else {
                deleteOneChar()
            }
            if (backspaceTickCount % 2 == 0) {
                activeBackspaceView?.let { triggerKeyFeedback(it, KeySoundType.DELETE) }
            }
            val nextDelay = when {
                backspaceTickCount >= 16 -> 85L
                backspaceTickCount >= 8 -> 38L
                else -> 52L
            }
            mainHandler.postDelayed(this, nextDelay)
        }
    }

    private fun stopBackspaceRepeat() {
        isBackspaceHeld = false
        backspaceTickCount = 0
        activeBackspaceView = null
        mainHandler.removeCallbacks(backspaceRepeatRunnable)
    }

    private enum class KeyboardMode {
        QWERTY, SYMBOLS_1, SYMBOLS_2, NUMPAD, EMOJI, CLIPBOARD, TEXT_EDIT, SNIPPETS,
        AI_TOOLS, AI_TONES, AI_LANGUAGES, AI_ASK
    }

    private fun isAiMode(): Boolean =
        keyboardMode == KeyboardMode.AI_TOOLS ||
            keyboardMode == KeyboardMode.AI_TONES ||
            keyboardMode == KeyboardMode.AI_LANGUAGES ||
            keyboardMode == KeyboardMode.AI_ASK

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
                        if (visualChanged && rootLayout != null) {
                            rebuildAllVisuals()
                        }
                    }
            } catch (e: Exception) {
                Log.w(TAG, "Unable to observe keyboard preferences", e)
            }
        }
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onFinishInputView(finishingInput: Boolean) {
        stopBackspaceRepeat()
        super.onFinishInputView(finishingInput)
    }

    override fun onWindowHidden() {
        stopBackspaceRepeat()
        super.onWindowHidden()
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        val prevMode = keyboardMode
        val prevAction = currentImeAction
        val prevUrl = isUrlField
        val prevEmail = isEmailField

        val inputType = info?.inputType ?: 0
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        val inputClass = inputType and InputType.TYPE_MASK_CLASS

        isSameProcessInput = info?.packageName == packageName
        isWebInput = variation == InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
        isUrlField = variation == InputType.TYPE_TEXT_VARIATION_URI
        isEmailField = variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
        isPasswordField = variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
            (inputClass == InputType.TYPE_CLASS_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD)

        val actionBits = (info?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
        val noEnterAction = ((info?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        currentImeAction = if (noEnterAction) EditorInfo.IME_ACTION_NONE else actionBits

        keyboardMode = when {
            restarting && isAiMode() -> keyboardMode
            inputClass == InputType.TYPE_CLASS_NUMBER || inputClass == InputType.TYPE_CLASS_PHONE -> KeyboardMode.NUMPAD
            else -> KeyboardMode.QWERTY
        }

        // Never call blocking synchronous InputConnection.getTextBeforeCursor() inside same-process
        // WebViews (such as Razorpay CheckoutActivity), as Chromium's ThreadedInputConnection waits on
        // the same UI thread and deadlocks input for several seconds.
        val initialBeforeCursor: CharSequence? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                info?.getInitialTextBeforeCursor(4, 0)
            } catch (_: Exception) {
                null
            }
        } else if (!isSameProcessInput) {
            readTextBeforeCursor(4)
        } else {
            null
        }

        isCapsLock = false
        isShifted = currentPrefs.autoCapitalize && !isUrlField && !isEmailField &&
            !isPasswordField && !isWebInput &&
            initialBeforeCursor.isNullOrEmpty()

        val layoutChanged = !restarting ||
            keyboardMode != prevMode ||
            currentImeAction != prevAction ||
            isUrlField != prevUrl ||
            isEmailField != prevEmail

        if (!restarting) {
            captureCurrentClipboard()
            applyImeWindowStyling()
        }
        if (rootLayout != null) {
            if (layoutChanged) {
                rebuildToolbar()
                renderKeyDeck()
            } else {
                refreshLetterCase()
            }
        }
    }

    override fun onCreateInputView(): View {
        val root = ImeRootLayout(this)
        rootLayout = root

        photoBgView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            visibility = View.GONE
        }
        root.backgroundLayer = photoBgView
        root.addView(photoBgView)

        photoDimView = View(this).apply {
            visibility = View.GONE
        }
        root.scrimLayer = photoDimView
        root.addView(photoDimView)

        contentColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            isMotionEventSplittingEnabled = true
            setPadding(0, 0, 0, dp(8))
        }
        root.contentLayer = contentColumn
        root.addView(contentColumn)

        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val navBottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            if (navBottom != bottomSystemInsetPx) {
                bottomSystemInsetPx = navBottom
                contentColumn.setPadding(0, 0, 0, dp(8) + bottomSystemInsetPx)
            }
            insets
        }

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

        // 2. Sleek Top Utility Strip (46dp matching in-app Studio keyboard & Pixel Gboard)
        toolbarRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(5), dp(6), dp(5))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(46)
            )
        }
        contentColumn.addView(toolbarRow)

        toolbarDivider = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1))
        }
        contentColumn.addView(toolbarDivider)

        // 3. Deck Wrapper (exact 3dp side padding like Gboard + One-Handed support)
        deckWrapperRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isMotionEventSplittingEnabled = true
            setPadding(dp(3), dp(5), dp(3), 0)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        keyDeckContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            isMotionEventSplittingEnabled = true
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        contentColumn.addView(deckWrapperRow)

        applyImeWindowStyling()
        rebuildAllVisuals()
        return root
    }

    @Suppress("DEPRECATION")
    private fun applyImeWindowStyling() {
        val imeWindow = window?.window ?: return
        try {
            imeWindow.navigationBarColor = activeTheme.boardBg.toArgb()
            val decor = imeWindow.decorView
            WindowInsetsControllerCompat(imeWindow, decor).isAppearanceLightNavigationBars = !activeTheme.isDark
        } catch (_: Exception) {
        }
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
        (baseDp * currentPrefs.keyboardHeightScale).roundToInt().coerceIn(34, 62)

    private fun scaledNumberRowHeightDp(): Int =
        (36 * currentPrefs.keyboardHeightScale).roundToInt().coerceIn(28, 50)

    private fun scaledTextSp(baseSp: Float): Float =
        (baseSp * currentPrefs.keyFontScale).coerceIn(10f, 26f)

    /**
     * Exact total height (in dp) of the QWERTY key deck so that Emoji, Clipboard,
     * Text Edit, Numpad, and Snippets decks match Gboard's exact zero-jump height.
     */
    private fun exactDeckHeightDp(): Int {
        val mainRowPitch = scaledKeyHeightDp(43) + 8 // 43dp key + 4dp top + 4dp bottom = 51dp
        val numRowPitch = if (currentPrefs.showNumberRow) scaledNumberRowHeightDp() + 6 else 0
        return numRowPitch + (mainRowPitch * 4)
    }

    private fun rebuildAllVisuals() {
        val root = rootLayout ?: return
        root.setBackgroundColor(activeTheme.boardBg.toArgb())
        applyImeWindowStyling()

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
            fillColor = applyAlpha(activeTheme.toolbarBg.toArgb(), 0.96f),
            strokeColor = accent,
            radiusDp = 14
        )
        resultHeaderLabel.setTextColor(accent)
        resultTextView.setTextColor(keyTxt)

        toolbarRow.setBackgroundColor(
            if (currentPrefs.hasActivePhotoTheme) applyAlpha(activeTheme.toolbarBg.toArgb(), 0.62f)
            else activeTheme.toolbarBg.toArgb()
        )
        toolbarDivider.setBackgroundColor(applyAlpha(activeTheme.keyBorder.toArgb(), 0.55f))

        rebuildToolbar()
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
                includeFontPadding = false
                setTextColor(txt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                background = makeCardBg(applyAlpha(accent, 0.25f), accent, 20)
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
                includeFontPadding = false
                setTextColor(txt)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                background = makeCardBg(
                    applyAlpha(activeTheme.keySpecialBg.toArgb(), 0.85f),
                    applyAlpha(activeTheme.keyBorder.toArgb(), 0.55f),
                    20
                )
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

    // ==================== CRISP MATERIAL TOP TOOLBAR ====================

    private fun rebuildToolbar() {
        toolbarRow.removeAllViews()

        val aiOpen = isAiMode()
        val toolsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
        }

        if (aiOpen) {
            // Exact screenshot-style top bar when AI Tools / Tone Change / Translate / Ask AI deck is open
            toolsRow.addView(
                makeFixedToolbarIconBtn(R.drawable.ic_ime_keyboard, "Back to Keyboard", active = false) {
                    keyboardMode = KeyboardMode.QWERTY
                    rebuildToolbar()
                    renderKeyDeck()
                }
            )
            toolsRow.addView(
                makeFixedToolbarIconBtn(R.drawable.ic_ime_snippets, "Snippets", active = false) {
                    keyboardMode = KeyboardMode.SNIPPETS
                    rebuildToolbar()
                    renderKeyDeck()
                }
            )
            toolsRow.addView(
                makeToolbarPillBtn(
                    label = "Grammar",
                    iconRes = null,
                    iconTint = AiAction.GRAMMAR.accentColor.toArgb(),
                    active = false,
                    weight = 0.88f
                ) {
                    handleImeAiAction(AiAction.GRAMMAR)
                }
            )
            toolsRow.addView(
                makeToolbarPillBtn(
                    label = "Translate",
                    iconRes = R.drawable.ic_ime_translate,
                    iconTint = AiAction.TRANSLATE.accentColor.toArgb(),
                    active = keyboardMode == KeyboardMode.AI_LANGUAGES,
                    weight = 1.12f
                ) {
                    keyboardMode = if (keyboardMode == KeyboardMode.AI_LANGUAGES) {
                        KeyboardMode.AI_TOOLS
                    } else {
                        KeyboardMode.AI_LANGUAGES
                    }
                    rebuildToolbar()
                    renderKeyDeck()
                }
            )
        } else {
            // Typing toolbar with 1-tap access to Emoji, Clipboard, Snippets, Tone Change, Translate, Cursor & Switch
            toolsRow.addView(makeToolbarIconBtn(R.drawable.ic_ime_emoji, "Emoji", keyboardMode == KeyboardMode.EMOJI) {
                keyboardMode = if (keyboardMode == KeyboardMode.EMOJI) KeyboardMode.QWERTY else KeyboardMode.EMOJI
                rebuildToolbar()
                renderKeyDeck()
            })
            toolsRow.addView(makeToolbarIconBtn(R.drawable.ic_ime_clipboard, "Clipboard", keyboardMode == KeyboardMode.CLIPBOARD) {
                captureCurrentClipboard()
                keyboardMode = if (keyboardMode == KeyboardMode.CLIPBOARD) KeyboardMode.QWERTY else KeyboardMode.CLIPBOARD
                rebuildToolbar()
                renderKeyDeck()
            })
            toolsRow.addView(makeToolbarIconBtn(R.drawable.ic_ime_snippets, "Snippets", keyboardMode == KeyboardMode.SNIPPETS) {
                keyboardMode = if (keyboardMode == KeyboardMode.SNIPPETS) KeyboardMode.QWERTY else KeyboardMode.SNIPPETS
                rebuildToolbar()
                renderKeyDeck()
            })
            toolsRow.addView(makeToolbarIconBtn(R.drawable.ic_ime_tone, "Tone Change", false) {
                keyboardMode = KeyboardMode.AI_TONES
                rebuildToolbar()
                renderKeyDeck()
            })
            toolsRow.addView(makeToolbarIconBtn(R.drawable.ic_ime_translate, "Translate", false) {
                keyboardMode = KeyboardMode.AI_LANGUAGES
                rebuildToolbar()
                renderKeyDeck()
            })
            toolsRow.addView(makeToolbarIconBtn(R.drawable.ic_ime_cursor, "Cursor edit", keyboardMode == KeyboardMode.TEXT_EDIT) {
                keyboardMode = if (keyboardMode == KeyboardMode.TEXT_EDIT) KeyboardMode.QWERTY else KeyboardMode.TEXT_EDIT
                rebuildToolbar()
                renderKeyDeck()
            })
            toolsRow.addView(makeToolbarIconBtn(R.drawable.ic_ime_globe, "Switch keyboard", false) {
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showInputMethodPicker()
            })
        }

        toolbarRow.addView(toolsRow)

        // Prominent Top-Right AI / Close Gradient Pill Button (exact screenshot look!)
        val aiToggleButton = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = makeGradientPill(
                startColor = effectiveAccentColor(),
                endColor = activeTheme.aiAccentEnd.toArgb(),
                radiusDp = 14,
                strokeColor = if (aiOpen) applyAlpha(Color.WHITE, 0.90f) else Color.TRANSPARENT
            )
            setPadding(dp(12), 0, dp(12), 0)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                dp(34)
            ).apply { leftMargin = dp(6) }
            setOnClickListener {
                triggerKeyFeedback(it)
                keyboardMode = if (isAiMode()) KeyboardMode.QWERTY else KeyboardMode.AI_TOOLS
                rebuildToolbar()
                renderKeyDeck()
            }
        }

        aiToggleButton.addView(ImageView(this).apply {
            setImageResource(if (aiOpen) R.drawable.ic_ime_close else R.drawable.ic_ime_sparkle)
            setColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN)
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(dp(16), dp(16)).apply {
                rightMargin = dp(4)
            }
        })
        aiToggleButton.addView(TextView(this).apply {
            text = if (aiOpen) "Close" else "AI"
            includeFontPadding = false
            maxLines = 1
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
        })
        toolbarRow.addView(aiToggleButton)
    }

    private fun renderKeyDeck() {
        keyDeckContainer.removeAllViews()
        letterKeyViews.clear()
        shiftKeyContainer = null
        shiftIconView = null

        when (keyboardMode) {
            KeyboardMode.QWERTY -> buildQwertyDeck()
            KeyboardMode.SYMBOLS_1 -> buildSymbols1Deck()
            KeyboardMode.SYMBOLS_2 -> buildSymbols2Deck()
            KeyboardMode.NUMPAD -> buildNumpadDeck()
            KeyboardMode.EMOJI -> buildEmojiDeck()
            KeyboardMode.CLIPBOARD -> buildClipboardDeck()
            KeyboardMode.TEXT_EDIT -> buildTextEditDeck()
            KeyboardMode.SNIPPETS -> buildSnippetsDeck()
            KeyboardMode.AI_TOOLS -> buildAiToolsGridDeck()
            KeyboardMode.AI_TONES -> buildAiTonesGridDeck()
            KeyboardMode.AI_LANGUAGES -> buildAiTranslateGridDeck()
            KeyboardMode.AI_ASK -> buildAiAskGridDeck()
        }
    }

    // ==================== PIXEL-EXACT 10-UNIT GBOARD QWERTY DECK ====================

    private fun buildQwertyDeck() {
        val mainKeyH = scaledKeyHeightDp(43)

        // Optional Dedicated Number Row (1-0) — exact Gboard 36dp height
        if (currentPrefs.showNumberRow) {
            keyDeckContainer.addView(
                buildCharacterRow(
                    keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
                    keyHeightDp = scaledNumberRowHeightDp(),
                    verticalPadDp = 3,
                    isNumberRow = true,
                    staggerHalfKey = false
                )
            )
        }

        // Row 1: q w e r t y u i o p (units 0..10)
        keyDeckContainer.addView(
            buildCharacterRow(
                keys = listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
                keyHeightDp = mainKeyH,
                verticalPadDp = 4,
                isNumberRow = false,
                staggerHalfKey = false
            )
        )

        // Row 2: a s d f g h j k l (units 0.5..9.5 — exact same key width as Row 1!)
        keyDeckContainer.addView(
            buildCharacterRow(
                keys = listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"),
                keyHeightDp = mainKeyH,
                verticalPadDp = 4,
                isNumberRow = false,
                staggerHalfKey = true
            )
        )

        // Row 3: Shift [0..1.5] + z..m [1.5..8.5] + Backspace [8.5..10.0]
        keyDeckContainer.addView(buildQwertyThirdRow(mainKeyH))

        // Row 4: ?123 [0..1.5] + , [1.5..2.5] + Emoji [2.5..3.5] + Space [3.5..7.5] + . [7.5..8.5] + Action [8.5..10.0]
        keyDeckContainer.addView(
            buildGboardBottomRow(
                leftSwitchLabel = "?123",
                leftTargetMode = KeyboardMode.SYMBOLS_1,
                middleLeftIsNumpad = false,
                keyHeightDp = mainKeyH
            )
        )
    }

    private fun buildQwertyThirdRow(keyHeightDp: Int): GboardKeyRowView {
        val row = makeKeyRow(keyHeightDp, verticalPadDp = 4)

        val (shiftContainer, shiftIcon) = createIconKeyView(
            iconRes = currentShiftIconRes(),
            isSpecial = true,
            isHighlighted = isShifted || isCapsLock,
            iconSizeDp = 20,
            verticalInsetDp = 4,
            extraRightInsetDp = 2,
            contentDesc = "Shift"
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
        shiftKeyContainer = shiftContainer
        shiftIconView = shiftIcon
        row.addKey(shiftContainer, startUnit = 0f, spanUnits = 1.5f)

        listOf("z", "x", "c", "v", "b", "n", "m").forEachIndexed { idx, key ->
            val display = if (isShifted || isCapsLock) key.uppercase() else key
            val hint = if (currentPrefs.longPressSymbols) LONG_PRESS_MAP[key] else null
            row.addKey(
                createLetterKeyWithHint(display, hint, key, verticalInsetDp = 4),
                startUnit = 1.5f + idx.toFloat(),
                spanUnits = 1.0f
            )
        }

        row.addKey(createBackspaceKey(verticalInsetDp = 4, extraLeftInsetDp = 2), startUnit = 8.5f, spanUnits = 1.5f)
        return row
    }

    // ==================== GBOARD SYMBOLS (?123, =\<) & NUMPAD (1234) ====================

    private fun buildSymbols1Deck() {
        val keyH = scaledKeyHeightDp(43)
        if (currentPrefs.showNumberRow) {
            keyDeckContainer.addView(
                buildSymbolRow(listOf("~", "`", "|", "•", "√", "π", "÷", "×", "€", "₹"), scaledNumberRowHeightDp(), 3, isSubRow = true)
            )
        }
        keyDeckContainer.addView(buildSymbolRow(listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"), keyH, 4))
        keyDeckContainer.addView(buildSymbolRow(listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/"), keyH, 4))

        val thirdRow = makeKeyRow(keyH, verticalPadDp = 4)
        thirdRow.addKey(
            createTextKeyView("=\\<", isSpecial = true, smallLabel = true, verticalInsetDp = 4, extraRightInsetDp = 2) {
                keyboardMode = KeyboardMode.SYMBOLS_2
                renderKeyDeck()
            },
            startUnit = 0f,
            spanUnits = 1.5f
        )
        listOf("*", "\"", "'", ":", ";", "!", "?").forEachIndexed { idx, sym ->
            thirdRow.addKey(
                createTextKeyView(sym, isSpecial = false, verticalInsetDp = 4) {
                    currentInputConnection?.commitText(sym, 1)
                },
                startUnit = 1.5f + idx.toFloat(),
                spanUnits = 1.0f
            )
        }
        thirdRow.addKey(createBackspaceKey(verticalInsetDp = 4, extraLeftInsetDp = 2), startUnit = 8.5f, spanUnits = 1.5f)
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

    private fun buildSymbols2Deck() {
        val keyH = scaledKeyHeightDp(43)
        if (currentPrefs.showNumberRow) {
            keyDeckContainer.addView(
                buildSymbolRow(listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"), scaledNumberRowHeightDp(), 3, isSubRow = true)
            )
        }
        keyDeckContainer.addView(buildSymbolRow(listOf("~", "`", "|", "•", "√", "π", "÷", "×", "§", "Δ"), keyH, 4))
        keyDeckContainer.addView(buildSymbolRow(listOf("£", "¢", "€", "¥", "^", "°", "=", "{", "}", "\\"), keyH, 4))

        val thirdRow = makeKeyRow(keyH, verticalPadDp = 4)
        thirdRow.addKey(
            createTextKeyView("?123", isSpecial = true, smallLabel = true, verticalInsetDp = 4, extraRightInsetDp = 2) {
                keyboardMode = KeyboardMode.SYMBOLS_1
                renderKeyDeck()
            },
            startUnit = 0f,
            spanUnits = 1.5f
        )
        listOf("%", "©", "®", "™", "✓", "[", "]").forEachIndexed { idx, sym ->
            thirdRow.addKey(
                createTextKeyView(sym, isSpecial = false, verticalInsetDp = 4) {
                    currentInputConnection?.commitText(sym, 1)
                },
                startUnit = 1.5f + idx.toFloat(),
                spanUnits = 1.0f
            )
        }
        thirdRow.addKey(createBackspaceKey(verticalInsetDp = 4, extraLeftInsetDp = 2), startUnit = 8.5f, spanUnits = 1.5f)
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
     * Exact Gboard 4-row Calculator/Phone Numpad (matches total QWERTY height cleanly).
     */
    private fun buildNumpadDeck() {
        val totalH = exactDeckHeightDp()
        val numRowH = ((totalH - 32) / 4).coerceIn(42, 66)
        val totalUnits = 9.1f

        val rows = listOf(
            listOf("-" to true, "1" to false, "2" to false, "3" to false, "BACK" to true),
            listOf("+" to true, "4" to false, "5" to false, "6" to false, "SPACE" to true),
            listOf("*" to true, "7" to false, "8" to false, "9" to false, "#" to true)
        )
        val spans = floatArrayOf(1.4f, 2.1f, 2.1f, 2.1f, 1.4f)

        rows.forEach { items ->
            val row = makeKeyRow(numRowH, verticalPadDp = 4, totalUnits = totalUnits)
            var cursor = 0f
            items.forEachIndexed { idx, (label, isSpecial) ->
                val span = spans[idx]
                val view: View = when (label) {
                    "BACK" -> createBackspaceKey()
                    "SPACE" -> createIconKeyView(
                        iconRes = R.drawable.ic_ime_spacebar,
                        isSpecial = true,
                        iconSizeDp = 20,
                        soundType = KeySoundType.SPACE,
                        contentDesc = "Space"
                    ) {
                        currentInputConnection?.commitText(" ", 1)
                    }.first
                    else -> createTextKeyView(label, isSpecial = isSpecial) {
                        currentInputConnection?.commitText(label, 1)
                    }
                }
                row.addKey(view, startUnit = cursor, spanUnits = span)
                cursor += span
            }
            keyDeckContainer.addView(row)
        }

        // Bottom row of Numpad: ABC | , | 0 | . | Action
        val bottom = makeKeyRow(numRowH, verticalPadDp = 4, totalUnits = totalUnits)
        bottom.addKey(
            createTextKeyView("ABC", isSpecial = true, smallLabel = true, pillStyle = true) {
                keyboardMode = KeyboardMode.QWERTY
                rebuildToolbar()
                renderKeyDeck()
            },
            startUnit = 0f,
            spanUnits = 1.4f
        )
        bottom.addKey(
            createTextKeyView(",", isSpecial = true) {
                currentInputConnection?.commitText(",", 1)
            },
            startUnit = 1.4f,
            spanUnits = 1.4f
        )
        bottom.addKey(
            createTextKeyView("0", isSpecial = false) {
                currentInputConnection?.commitText("0", 1)
            },
            startUnit = 2.8f,
            spanUnits = 3.5f
        )
        bottom.addKey(
            createTextKeyView(".", isSpecial = true) {
                currentInputConnection?.commitText(".", 1)
            },
            startUnit = 6.3f,
            spanUnits = 1.4f
        )
        bottom.addKey(
            createGradientActionKey { handleImeActionKey() },
            startUnit = 7.7f,
            spanUnits = 1.4f
        )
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

        // 1. Gboard-Style Full-Width 8-Tab Category Bar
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
                includeFontPadding = false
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
                layoutParams = LinearLayout.LayoutParams(dp(24), dp(2))
            })
            catRow.addView(tabCol)
        }
        wrapper.addView(catRow)

        wrapper.addView(TextView(this).apply {
            text = "${activeCategory.title} (${activeCategory.emojis.size})"
            setTextColor(mutedTextColor())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(8), dp(2), dp(8), dp(2))
        })

        // 2. Scrollable 8-Column Emoji Grid filling remaining exact height
        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val grid = GridLayout(this).apply {
            columnCount = 8
            setPadding(dp(2), dp(2), dp(2), dp(4))
        }
        activeCategory.emojis.forEach { emoji ->
            val tv = TextView(this).apply {
                text = emoji
                gravity = Gravity.CENTER
                includeFontPadding = false
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f)
                setPadding(dp(2), dp(6), dp(2), dp(6))
                background = makeKeyCapDrawable(
                    fillColor = Color.TRANSPARENT,
                    pressedColor = applyAlpha(activeTheme.keyBg.toArgb(), 0.7f),
                    borderColor = Color.TRANSPARENT,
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

        // 3. Pixel-aligned bottom row (ABC | Space | Backspace)
        wrapper.addView(buildUtilityBottomRow())
        keyDeckContainer.addView(wrapper)
    }

    // ==================== CLIPBOARD MANAGER DECK ====================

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
                    ellipsize = TextUtils.TruncateAt.END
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
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }

        val actionRow = makeKeyRow(keyH, verticalPadDp = 4, totalUnits = 4f)
        actionRow.addKey(createTextKeyView("Select All", isSpecial = true, smallLabel = true) {
            currentInputConnection?.performContextMenuAction(android.R.id.selectAll)
        }, 0f, 1f)
        actionRow.addKey(createTextKeyView("Cut", isSpecial = true, smallLabel = true) {
            currentInputConnection?.performContextMenuAction(android.R.id.cut)
        }, 1f, 1f)
        actionRow.addKey(createTextKeyView("Copy", isSpecial = true, smallLabel = true) {
            currentInputConnection?.performContextMenuAction(android.R.id.copy)
        }, 2f, 1f)
        actionRow.addKey(createTextKeyView("Paste", isSpecial = true, smallLabel = true) {
            currentInputConnection?.performContextMenuAction(android.R.id.paste)
        }, 3f, 1f)
        container.addView(actionRow)

        val navRow1 = makeKeyRow(keyH, verticalPadDp = 4, totalUnits = 3f)
        navRow1.addKey(createTextKeyView("Home", isSpecial = true, smallLabel = true) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_MOVE_HOME)
        }, 0f, 1f)
        navRow1.addKey(createTextKeyView("▲", isSpecial = false) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_UP)
        }, 1f, 1f)
        navRow1.addKey(createTextKeyView("End", isSpecial = true, smallLabel = true) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_MOVE_END)
        }, 2f, 1f)
        container.addView(navRow1)

        val navRow2 = makeKeyRow(keyH, verticalPadDp = 4, totalUnits = 3f)
        navRow2.addKey(createTextKeyView("◀", isSpecial = false) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_LEFT)
        }, 0f, 1f)
        navRow2.addKey(createTextKeyView("▼", isSpecial = false) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_DOWN)
        }, 1f, 1f)
        navRow2.addKey(createTextKeyView("▶", isSpecial = false) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_RIGHT)
        }, 2f, 1f)
        container.addView(navRow2)

        wrapper.addView(container)
        wrapper.addView(buildUtilityBottomRow())
        keyDeckContainer.addView(wrapper)
    }

    // ==================== SNIPPETS DECK ====================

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
                    text = "No saved snippets yet. Add snippets in the Vooj keyBoard Studio tab."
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
                        ellipsize = TextUtils.TruncateAt.END
                    })
                    list.addView(card)
                }
            }
        }

        wrapper.addView(buildUtilityBottomRow())
        keyDeckContainer.addView(wrapper)
    }

    private fun buildUtilityBottomRow(): GboardKeyRowView {
        val h = scaledKeyHeightDp(43)
        val row = makeKeyRow(h, verticalPadDp = 4)
        row.addKey(
            createTextKeyView("ABC", isSpecial = true, smallLabel = true, pillStyle = true) {
                keyboardMode = KeyboardMode.QWERTY
                rebuildToolbar()
                renderKeyDeck()
            },
            startUnit = 0f,
            spanUnits = 1.5f
        )
        row.addKey(createSpacebarKey(), startUnit = 1.5f, spanUnits = 7.0f)
        row.addKey(createBackspaceKey(), startUnit = 8.5f, spanUnits = 1.5f)
        return row
    }

    // ==================== EXACT GBOARD BOTTOM ROW (10.0f TOTAL GRID) ====================

    private fun buildGboardBottomRow(
        leftSwitchLabel: String,
        leftTargetMode: KeyboardMode,
        middleLeftIsNumpad: Boolean,
        keyHeightDp: Int
    ): GboardKeyRowView {
        val row = makeKeyRow(keyHeightDp, verticalPadDp = 4)

        // 1. ?123 / ABC pill button [0.0..1.5]
        row.addKey(
            createTextKeyView(leftSwitchLabel, isSpecial = true, smallLabel = true, pillStyle = true) {
                keyboardMode = leftTargetMode
                rebuildToolbar()
                renderKeyDeck()
            },
            startUnit = 0f,
            spanUnits = 1.5f
        )

        // 2. Context Comma / Slash / @ key [1.5..2.5]
        val contextChar = when {
            isUrlField -> "/"
            isEmailField -> "@"
            else -> ","
        }
        row.addKey(
            createTextKeyView(contextChar, isSpecial = true) {
                currentInputConnection?.commitText(contextChar, 1)
            },
            startUnit = 1.5f,
            spanUnits = 1.0f
        )

        // 3. Crisp Material Emoji icon in QWERTY, or Material Dialpad/Numpad icon in Symbols [2.5..3.5]
        if (middleLeftIsNumpad) {
            val (numpadBtn, _) = createIconKeyView(
                iconRes = R.drawable.ic_ime_numpad,
                isSpecial = true,
                iconSizeDp = 19,
                contentDesc = "Number pad"
            ) {
                keyboardMode = KeyboardMode.NUMPAD
                rebuildToolbar()
                renderKeyDeck()
            }
            row.addKey(numpadBtn, startUnit = 2.5f, spanUnits = 1.0f)
        } else {
            val (emojiBtn, _) = createIconKeyView(
                iconRes = R.drawable.ic_ime_emoji,
                isSpecial = true,
                iconSizeDp = 20,
                contentDesc = "Emoji"
            ) {
                keyboardMode = KeyboardMode.EMOJI
                rebuildToolbar()
                renderKeyDeck()
            }
            row.addKey(emojiBtn, startUnit = 2.5f, spanUnits = 1.0f)
        }

        // 4. Spacebar [3.5..7.5]
        row.addKey(createSpacebarKey(), startUnit = 3.5f, spanUnits = 4.0f)

        // 5. Period / .com key [7.5..8.5]
        val periodKey = createTextKeyView(
            label = if (isUrlField) ".com" else ".",
            isSpecial = true,
            compactUrlLabel = isUrlField,
            onLongPress = {
                currentInputConnection?.commitText(if (isUrlField) "." else ".com", 1)
            }
        ) {
            currentInputConnection?.commitText(if (isUrlField) ".com" else ".", 1)
        }
        row.addKey(periodKey, startUnit = 7.5f, spanUnits = 1.0f)

        // 6. Material You Stadium/Pill Vector Action Button [8.5..10.0]
        row.addKey(
            createGradientActionKey { handleImeActionKey() },
            startUnit = 8.5f,
            spanUnits = 1.5f
        )

        return row
    }

    @DrawableRes
    private fun currentActionIconRes(): Int = when (currentImeAction) {
        EditorInfo.IME_ACTION_SEARCH -> R.drawable.ic_ime_search
        EditorInfo.IME_ACTION_SEND -> R.drawable.ic_ime_send
        EditorInfo.IME_ACTION_DONE -> R.drawable.ic_ime_done
        EditorInfo.IME_ACTION_GO, EditorInfo.IME_ACTION_NEXT -> R.drawable.ic_ime_arrow_forward
        else -> R.drawable.ic_ime_enter
    }

    @DrawableRes
    private fun currentShiftIconRes(): Int = when {
        isCapsLock -> R.drawable.ic_ime_capslock
        isShifted -> R.drawable.ic_ime_shift_filled
        else -> R.drawable.ic_ime_shift
    }

    private fun createSpacebarKey(): TextView {
        val tv = createTextKeyView(
            label = "English",
            isSpecial = false,
            smallLabel = true,
            mutedLabel = true,
            soundType = KeySoundType.SPACE,
            attachDefaultTouch = false
        ) {}

        var downX = 0f
        var lastStepX = 0f
        var didSwipe = false
        val stepPx = dp(18).toFloat().coerceAtLeast(20f)

        tv.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.parent?.requestDisallowInterceptTouchEvent(true)
                    v.isPressed = true
                    triggerKeyFeedback(v, KeySoundType.SPACE)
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
                    if (!didSwipe) {
                        handleSpacePress()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    true
                }
                else -> true
            }
        }
        return tv
    }

    // ==================== FULL-DECK AI CARD GRIDS (TOOLS, TONES, TRANSLATE, ASK AI) ====================

    private fun aiGridBuilder(): ImeAiGridDeckBuilder = ImeAiGridDeckBuilder(
        context = this,
        theme = activeTheme,
        accentColor = effectiveAccentColor(),
        keyTextColor = effectiveKeyTextColor(),
        keyAlpha = effectiveKeyAlpha(),
        deckHeightDp = exactDeckHeightDp().coerceAtLeast(256),
        onFeedback = { triggerKeyFeedback(it) }
    )

    private fun buildAiToolsGridDeck() {
        keyDeckContainer.addView(
            aiGridBuilder().buildAiToolsDeck { action ->
                handleImeAiAction(action)
            }
        )
    }

    private fun buildAiTonesGridDeck() {
        keyDeckContainer.addView(
            aiGridBuilder().buildToneChangeDeck(
                tones = cachedTones,
                onSelectTone = { tone -> runImeTone(tone) },
                onBackToAiTools = {
                    keyboardMode = KeyboardMode.AI_TOOLS
                    rebuildToolbar()
                    renderKeyDeck()
                }
            )
        )
        // Refresh with any custom tones saved in DB without flickering
        serviceScope.launch {
            val loaded = try {
                KeyCraftContainer.getInstance(this@KeyCraftInputMethodService)
                    .repository.getAllTonesOnce()
            } catch (_: Exception) {
                BuiltInTones.all
            }
            if (loaded != cachedTones) {
                cachedTones = loaded
                if (keyboardMode == KeyboardMode.AI_TONES) {
                    renderKeyDeck()
                }
            }
        }
    }

    private fun buildAiTranslateGridDeck() {
        keyDeckContainer.addView(
            aiGridBuilder().buildTranslateDeck(
                selectedRegion = selectedTranslateRegion,
                pinnedCodes = currentPrefs.pinnedLanguageCodes,
                onSelectRegion = { region ->
                    selectedTranslateRegion = region
                    renderKeyDeck()
                },
                onSelectLanguage = { lang -> runImeTranslate(lang) },
                onBackToAiTools = {
                    keyboardMode = KeyboardMode.AI_TOOLS
                    rebuildToolbar()
                    renderKeyDeck()
                }
            )
        )
    }

    private fun buildAiAskGridDeck() {
        keyDeckContainer.addView(
            aiGridBuilder().buildAskAiDeck(
                onAskTypedText = {
                    val input = readFocusedText()
                    if (input.isBlank()) {
                        showResult("Ask AI", "Type a question or text first, then tap Ask AI.", isFinal = false)
                    } else {
                        runImeTransform(
                            AiTransformRequestDto(action = AiAction.ASK_AI, text = input, customPrompt = input),
                            "Ask AI"
                        )
                    }
                },
                onSelectQuickPrompt = { title, prompt ->
                    val input = readFocusedText()
                    val combinedText = if (input.isBlank()) prompt else input
                    runImeTransform(
                        AiTransformRequestDto(action = AiAction.ASK_AI, text = combinedText, customPrompt = prompt),
                        "Ask AI • $title"
                    )
                },
                onBackToAiTools = {
                    keyboardMode = KeyboardMode.AI_TOOLS
                    rebuildToolbar()
                    renderKeyDeck()
                }
            )
        )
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

        // Avoid blocking synchronous InputConnection reads inside same-process WebViews (e.g. Razorpay).
        if (isSameProcessInput) {
            currentInputConnection?.commitText(" ", 1)
            return
        }

        val before = readTextBeforeCursor(3)
        if (isDouble && before.length >= 2 &&
            before.endsWith(" ") &&
            before[before.length - 2].isLetterOrDigit() &&
            !isUrlField && !isEmailField && !isPasswordField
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
        if (currentPrefs.autoCapitalize && !isCapsLock && !isUrlField && !isEmailField && !isPasswordField) {
            val trimmed = before.trimEnd()
            if (trimmed.endsWith(".") || trimmed.endsWith("!") || trimmed.endsWith("?")) {
                isShifted = true
                refreshLetterCase()
            }
        }
    }

    private fun deleteOneChar() {
        val ic = currentInputConnection ?: return
        // Inside same-process WebViews/activities, synchronous getSelectedText/getTextBeforeCursor
        // deadlocks Chromium's ThreadedInputConnection. KEYCODE_DEL is fully asynchronous & instant.
        if (isSameProcessInput) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            return
        }
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
            return
        }
        val before = ic.getTextBeforeCursor(4, 0)?.toString().orEmpty()
        if (before.isEmpty()) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            return
        }
        val deleteCount = when {
            before.length >= 2 && Character.isLowSurrogate(before.last()) && Character.isHighSurrogate(before[before.length - 2]) -> 2
            before.length >= 2 && before.last() == '\uFE0F' -> 2
            else -> 1
        }
        val deleted = ic.deleteSurroundingText(deleteCount, 0)
        if (!deleted) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
        }
    }

    private fun deleteWordOrChunk() {
        val ic = currentInputConnection ?: return
        if (isSameProcessInput) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            return
        }
        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            ic.commitText("", 1)
            return
        }
        val before = ic.getTextBeforeCursor(32, 0)?.toString().orEmpty()
        if (before.isEmpty()) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            return
        }
        var idx = before.length
        while (idx > 0 && before[idx - 1].isWhitespace()) idx--
        while (idx > 0 && !before[idx - 1].isWhitespace()) idx--
        val deleteLen = (before.length - idx).coerceIn(1, 24)
        val deleted = ic.deleteSurroundingText(deleteLen, 0)
        if (!deleted) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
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
                keyboardMode = KeyboardMode.AI_TONES
                rebuildToolbar()
                renderKeyDeck()
            }
            AiAction.TRANSLATE -> {
                keyboardMode = KeyboardMode.AI_LANGUAGES
                rebuildToolbar()
                renderKeyDeck()
            }
            AiAction.ASK_AI -> {
                keyboardMode = KeyboardMode.AI_ASK
                rebuildToolbar()
                renderKeyDeck()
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
        showResult(label, "Working with Vooj keyBoard server...", isFinal = false)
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
                    "Please open Vooj keyBoard and sign in to your account first."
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
                    "Please open Vooj keyBoard and sign in to your account first."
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

    private fun readTextBeforeCursor(len: Int): String {
        if (isSameProcessInput) return ""
        return currentInputConnection?.getTextBeforeCursor(len, 0)?.toString().orEmpty()
    }

    private fun readFocusedText(): String {
        if (isSameProcessInput && isWebInput) return ""
        val ic = currentInputConnection ?: return ""
        val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)?.text?.toString()
        if (!extracted.isNullOrBlank()) return extracted.trim()
        val before = ic.getTextBeforeCursor(1000, 0)?.toString().orEmpty()
        val after = ic.getTextAfterCursor(1000, 0)?.toString().orEmpty()
        return (before + after).trim()
    }

    private fun replaceFocusedText(replacement: String) {
        val ic = currentInputConnection ?: return
        if (isSameProcessInput && isWebInput) {
            ic.commitText(replacement, 1)
            return
        }
        val beforeLen = ic.getTextBeforeCursor(2000, 0)?.length ?: 0
        val afterLen = ic.getTextAfterCursor(2000, 0)?.length ?: 0
        ic.deleteSurroundingText(beforeLen, afterLen)
        ic.commitText(replacement, 1)
    }

    private fun copyToClipboard(text: String) {
        clipboardManager?.setPrimaryClip(ClipData.newPlainText("Vooj keyBoard", text))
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
        val highlighted = isShifted || isCapsLock
        val accent = effectiveAccentColor()
        shiftKeyContainer?.background = makeKeyCapDrawable(
            fillColor = if (highlighted) applyAlpha(accent, 0.24f) else applyAlpha(activeTheme.keySpecialBg.toArgb(), effectiveKeyAlpha()),
            pressedColor = applyAlpha(accent, 0.35f),
            borderColor = if (highlighted) applyAlpha(accent, 0.85f) else applyAlpha(activeTheme.keyBorder.toArgb(), 0.55f),
            keyShape = activeKeyShape(),
            insetLeftPx = dp(2.5f),
            insetTopPx = dp(4),
            insetRightPx = dp(4.5f),
            insetBottomPx = dp(4)
        )
        shiftIconView?.let { iv ->
            iv.setImageResource(currentShiftIconRes())
            iv.setColorFilter(
                if (highlighted) accent else effectiveKeyTextColor(),
                PorterDuff.Mode.SRC_IN
            )
        }
    }

    // ==================== ZERO-DEAD-ZONE FAST TOUCH ENGINE ====================

    /**
     * Gboard-style responsive touch handler:
     * - Fires tactile/sound feedback immediately on ACTION_DOWN.
     * - Allows generous thumb roll (24dp slop) so slight finger movement never drops a tap.
     * - Supports clean long-press alternate symbols without swallowing fast single taps.
     */
    private fun attachFastKeyTouch(
        view: View,
        soundType: KeySoundType = KeySoundType.STANDARD,
        onLongPress: (() -> Unit)? = null,
        onTap: () -> Unit
    ) {
        val cancelSlopPx = dp(24).toFloat()
        var longPressFired = false
        var movedOut = false
        var longPressRunnable: Runnable? = null

        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.parent?.requestDisallowInterceptTouchEvent(true)
                    v.isPressed = true
                    longPressFired = false
                    movedOut = false
                    triggerKeyFeedback(v, soundType)

                    if (onLongPress != null) {
                        longPressRunnable?.let { mainHandler.removeCallbacks(it) }
                        val runnable = Runnable {
                            if (v.isPressed && !movedOut) {
                                longPressFired = true
                                v.isPressed = false
                                triggerKeyFeedback(v, soundType)
                                onLongPress()
                            }
                        }
                        longPressRunnable = runnable
                        mainHandler.postDelayed(runnable, 450L)
                    }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val outside = event.x < -cancelSlopPx ||
                        event.x > v.width + cancelSlopPx ||
                        event.y < -cancelSlopPx ||
                        event.y > v.height + cancelSlopPx
                    if (outside && !movedOut) {
                        movedOut = true
                        v.isPressed = false
                        longPressRunnable?.let { mainHandler.removeCallbacks(it) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    longPressRunnable?.let { mainHandler.removeCallbacks(it) }
                    v.isPressed = false
                    if (!longPressFired && !movedOut) {
                        onTap()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    longPressRunnable?.let { mainHandler.removeCallbacks(it) }
                    v.isPressed = false
                    true
                }
                else -> true
            }
        }
    }

    // ==================== GBOARD PIXEL-EXACT ROW & KEYCAP FACTORIES ====================

    private fun makeKeyRow(
        keyHeightDp: Int,
        verticalPadDp: Int,
        totalUnits: Float = 10.0f
    ): GboardKeyRowView {
        return GboardKeyRowView(
            context = this,
            rowHeightPx = dp(keyHeightDp),
            verticalPaddingTopPx = dp(verticalPadDp),
            verticalPaddingBottomPx = dp(verticalPadDp),
            totalUnits = totalUnits
        ).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
    }

    private fun buildCharacterRow(
        keys: List<String>,
        keyHeightDp: Int,
        verticalPadDp: Int,
        isNumberRow: Boolean,
        staggerHalfKey: Boolean
    ): GboardKeyRowView {
        val row = makeKeyRow(keyHeightDp, verticalPadDp)
        val startOffset = if (staggerHalfKey) 0.5f else 0f

        keys.forEachIndexed { idx, key ->
            val slotStart = startOffset + idx.toFloat()
            if (isNumberRow) {
                row.addKey(
                    createTextKeyView(
                        label = key,
                        isSpecial = false,
                        smallLabel = true,
                        verticalInsetDp = verticalPadDp
                    ) {
                        currentInputConnection?.commitText(key, 1)
                    },
                    startUnit = slotStart,
                    spanUnits = 1.0f
                )
            } else {
                val display = if (isShifted || isCapsLock) key.uppercase() else key
                val hint = if (currentPrefs.longPressSymbols) {
                    val alt = LONG_PRESS_MAP[key]
                    if (currentPrefs.showNumberRow && alt != null && alt.all { it.isDigit() }) null else alt
                } else null
                row.addKey(
                    createLetterKeyWithHint(display, hint, key, verticalInsetDp = verticalPadDp),
                    startUnit = slotStart,
                    spanUnits = 1.0f
                )
            }
        }
        return row
    }

    private fun buildSymbolRow(
        keys: List<String>,
        keyHeightDp: Int,
        verticalPadDp: Int,
        isSubRow: Boolean = false
    ): GboardKeyRowView {
        val row = makeKeyRow(keyHeightDp, verticalPadDp)
        keys.forEachIndexed { idx, sym ->
            row.addKey(
                createTextKeyView(sym, isSpecial = false, smallLabel = isSubRow, verticalInsetDp = verticalPadDp) {
                    currentInputConnection?.commitText(sym, 1)
                },
                startUnit = idx.toFloat(),
                spanUnits = 1.0f
            )
        }
        return row
    }

    /**
     * Exact Gboard letter keycap: edge-to-edge zero-dead-zone touch box with InsetDrawable keycap,
     * crisp 1dp border, centered sans-serif glyph, and subtle top-right long-press hint.
     */
    private fun createLetterKeyWithHint(
        displayLabel: String,
        hintLabel: String?,
        baseKey: String,
        verticalInsetDp: Int = 4
    ): FrameLayout {
        val baseFill = activeTheme.keyBg.toArgb()
        val fill = applyAlpha(baseFill, effectiveKeyAlpha())
        val pressed = if (activeTheme.isDark) lightenColor(baseFill, 0.20f) else darkenColor(baseFill, 0.10f)
        val txtColor = effectiveKeyTextColor()
        val insetH = dp(2.5f)
        val insetV = dp(verticalInsetDp)

        val container = FrameLayout(this).apply {
            setPadding(insetH, insetV, insetH, insetV)
            background = makeKeyCapDrawable(
                fillColor = fill,
                pressedColor = applyAlpha(pressed, effectiveKeyAlpha().coerceAtLeast(0.55f)),
                borderColor = applyAlpha(activeTheme.keyBorder.toArgb(), 0.72f),
                keyShape = activeKeyShape(),
                insetLeftPx = insetH,
                insetTopPx = insetV,
                insetRightPx = insetH,
                insetBottomPx = insetV
            )
        }

        val mainTv = TextView(this).apply {
            text = displayLabel
            gravity = Gravity.CENTER
            includeFontPadding = false
            maxLines = 1
            isSingleLine = true
            setPadding(0, if (!hintLabel.isNullOrBlank()) dp(3) else 0, 0, 0)
            setTextColor(txtColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, scaledTextSp(20.5f))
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
                includeFontPadding = false
                maxLines = 1
                setTextColor(applyAlpha(txtColor, 0.42f))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f)
                setPadding(0, dp(2.5f), dp(3.5f), 0)
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP or Gravity.END
                )
            }
            container.addView(hintTv)
        }

        val alt = LONG_PRESS_MAP[baseKey.lowercase()]
        val longPressAction: (() -> Unit)? = if (alt != null && currentPrefs.longPressSymbols) {
            { currentInputConnection?.commitText(alt, 1) }
        } else {
            null
        }
        attachFastKeyTouch(
            view = container,
            soundType = KeySoundType.STANDARD,
            onLongPress = longPressAction,
            onTap = { commitLetter(baseKey) }
        )

        return container
    }

    private fun createIconKeyView(
        @DrawableRes iconRes: Int,
        isSpecial: Boolean,
        isHighlighted: Boolean = false,
        iconSizeDp: Int = 20,
        pillStyle: Boolean = false,
        verticalInsetDp: Int = 4,
        extraLeftInsetDp: Int = 0,
        extraRightInsetDp: Int = 0,
        soundType: KeySoundType = KeySoundType.STANDARD,
        attachDefaultTouch: Boolean = true,
        contentDesc: String,
        onClick: () -> Unit
    ): Pair<FrameLayout, ImageView> {
        val accent = effectiveAccentColor()
        val baseFill = if (isSpecial) activeTheme.keySpecialBg.toArgb() else activeTheme.keyBg.toArgb()
        val fill = if (isHighlighted) applyAlpha(accent, 0.24f) else applyAlpha(baseFill, effectiveKeyAlpha())
        val pressed = if (isHighlighted) applyAlpha(accent, 0.36f)
        else if (activeTheme.isDark) lightenColor(baseFill, 0.20f) else darkenColor(baseFill, 0.10f)
        val border = if (isHighlighted) applyAlpha(accent, 0.85f) else applyAlpha(activeTheme.keyBorder.toArgb(), 0.58f)
        val shape = activeKeyShape()
        val radiusOverride = if (pillStyle && shape == KeyShapeStyle.ROUNDED) 22 else null
        val insetL = dp(2.5f) + dp(extraLeftInsetDp)
        val insetR = dp(2.5f) + dp(extraRightInsetDp)
        val insetV = dp(verticalInsetDp)

        val container = FrameLayout(this).apply {
            contentDescription = contentDesc
            setPadding(insetL, insetV, insetR, insetV)
            background = makeKeyCapDrawable(
                fillColor = fill,
                pressedColor = applyAlpha(pressed, effectiveKeyAlpha().coerceAtLeast(0.55f)),
                borderColor = border,
                keyShape = shape,
                radiusOverrideDp = radiusOverride,
                insetLeftPx = insetL,
                insetTopPx = insetV,
                insetRightPx = insetR,
                insetBottomPx = insetV
            )
        }

        val icon = ImageView(this).apply {
            setImageResource(iconRes)
            setColorFilter(
                if (isHighlighted) accent else effectiveKeyTextColor(),
                PorterDuff.Mode.SRC_IN
            )
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = FrameLayout.LayoutParams(dp(iconSizeDp), dp(iconSizeDp), Gravity.CENTER)
        }
        container.addView(icon)

        if (attachDefaultTouch) {
            attachFastKeyTouch(
                view = container,
                soundType = soundType,
                onTap = onClick
            )
        }
        return container to icon
    }

    private fun createBackspaceKey(
        verticalInsetDp: Int = 4,
        extraLeftInsetDp: Int = 0
    ): FrameLayout {
        val (container, _) = createIconKeyView(
            iconRes = R.drawable.ic_ime_backspace,
            isSpecial = true,
            iconSizeDp = 20,
            verticalInsetDp = verticalInsetDp,
            extraLeftInsetDp = extraLeftInsetDp,
            soundType = KeySoundType.DELETE,
            attachDefaultTouch = false,
            contentDesc = "Backspace"
        ) {}

        container.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.parent?.requestDisallowInterceptTouchEvent(true)
                    v.isPressed = true
                    stopBackspaceRepeat()
                    triggerKeyFeedback(v, KeySoundType.DELETE)
                    deleteOneChar()
                    activeBackspaceView = v
                    isBackspaceHeld = true
                    backspaceTickCount = 0
                    mainHandler.postDelayed(backspaceRepeatRunnable, 300L)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    // Always consume MOVE so slight finger movement while holding never cancels repeat!
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    stopBackspaceRepeat()
                    true
                }
                else -> true
            }
        }
        return container
    }

    private fun createTextKeyView(
        label: String,
        isSpecial: Boolean,
        isHighlighted: Boolean = false,
        smallLabel: Boolean = false,
        compactUrlLabel: Boolean = false,
        mutedLabel: Boolean = false,
        pillStyle: Boolean = false,
        verticalInsetDp: Int = 4,
        extraLeftInsetDp: Int = 0,
        extraRightInsetDp: Int = 0,
        soundType: KeySoundType = KeySoundType.STANDARD,
        attachDefaultTouch: Boolean = true,
        onLongPress: (() -> Unit)? = null,
        onClick: () -> Unit
    ): TextView {
        val accent = effectiveAccentColor()
        val baseFill = when {
            isHighlighted -> accent
            isSpecial -> activeTheme.keySpecialBg.toArgb()
            else -> activeTheme.keyBg.toArgb()
        }
        val fill = if (isHighlighted) baseFill else applyAlpha(baseFill, effectiveKeyAlpha())
        val pressed = if (activeTheme.isDark) lightenColor(baseFill, 0.20f) else darkenColor(baseFill, 0.10f)
        val rawTextColor = if (isHighlighted) Color.WHITE else effectiveKeyTextColor()
        val textColor = if (mutedLabel) applyAlpha(rawTextColor, 0.62f) else rawTextColor
        val baseSp = when {
            compactUrlLabel -> 11f
            mutedLabel -> 12.5f
            smallLabel -> 13f
            label.length > 2 -> 12.5f
            else -> 19.5f
        }
        val shape = activeKeyShape()
        val effectiveRadiusOverride = if (pillStyle && shape == KeyShapeStyle.ROUNDED) 22 else null
        val insetL = dp(2.5f) + dp(extraLeftInsetDp)
        val insetR = dp(2.5f) + dp(extraRightInsetDp)
        val insetV = dp(verticalInsetDp)

        val tv = TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            includeFontPadding = false
            maxLines = 1
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            setPadding(insetL + dp(2), insetV, insetR + dp(2), insetV)
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, scaledTextSp(baseSp))
            typeface = if (isSpecial && label.length > 1) Typeface.DEFAULT_BOLD else Typeface.SANS_SERIF
            background = makeKeyCapDrawable(
                fillColor = fill,
                pressedColor = applyAlpha(pressed, effectiveKeyAlpha().coerceAtLeast(0.55f)),
                borderColor = applyAlpha(activeTheme.keyBorder.toArgb(), if (isSpecial) 0.58f else 0.72f),
                keyShape = shape,
                radiusOverrideDp = effectiveRadiusOverride,
                insetLeftPx = insetL,
                insetTopPx = insetV,
                insetRightPx = insetR,
                insetBottomPx = insetV
            )
        }

        if (attachDefaultTouch) {
            attachFastKeyTouch(
                view = tv,
                soundType = soundType,
                onLongPress = onLongPress,
                onTap = onClick
            )
        }
        return tv
    }

    private fun createGradientActionKey(
        verticalInsetDp: Int = 4,
        onClick: () -> Unit
    ): FrameLayout {
        val shape = activeKeyShape()
        val radius = if (shape == KeyShapeStyle.ROUNDED) 22 else shape.cornerRadiusDp
        val insetH = dp(2.5f)
        val insetV = dp(verticalInsetDp)
        val normalGrad = makeGradientPill(
            startColor = effectiveAccentColor(),
            endColor = activeTheme.aiAccentEnd.toArgb(),
            radiusDp = radius
        )
        val pressedGrad = makeGradientPill(
            startColor = darkenColor(effectiveAccentColor(), 0.16f),
            endColor = darkenColor(activeTheme.aiAccentEnd.toArgb(), 0.16f),
            radiusDp = radius
        )
        val states = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), pressedGrad)
            addState(intArrayOf(), normalGrad)
        }
        val container = FrameLayout(this).apply {
            contentDescription = "Action"
            setPadding(insetH, insetV, insetH, insetV)
            background = InsetDrawable(states, insetH, insetV, insetH, insetV)
        }
        container.addView(ImageView(this).apply {
            setImageResource(currentActionIconRes())
            setColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN)
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = FrameLayout.LayoutParams(dp(21), dp(21), Gravity.CENTER)
        })
        attachFastKeyTouch(
            view = container,
            soundType = KeySoundType.RETURN,
            onTap = onClick
        )
        return container
    }

    private fun makeToolbarIconBtn(
        @DrawableRes iconRes: Int,
        contentDesc: String,
        active: Boolean,
        onClick: () -> Unit
    ): FrameLayout {
        val accent = effectiveAccentColor()
        val container = FrameLayout(this).apply {
            contentDescription = contentDesc
            background = makeCardBg(
                fillColor = if (active) applyAlpha(accent, 0.22f) else applyAlpha(activeTheme.keySpecialBg.toArgb(), 0.72f),
                strokeColor = if (active) applyAlpha(accent, 0.75f) else applyAlpha(activeTheme.keyBorder.toArgb(), 0.45f),
                radiusDp = 10
            )
            layoutParams = LinearLayout.LayoutParams(0, dp(34), 1f).apply {
                setMargins(dp(2.5f), 0, dp(2.5f), 0)
            }
            isClickable = true
            isFocusable = true
            setOnClickListener {
                triggerKeyFeedback(it)
                onClick()
            }
        }
        container.addView(ImageView(this).apply {
            setImageResource(iconRes)
            setColorFilter(
                if (active) accent else applyAlpha(effectiveKeyTextColor(), 0.84f),
                PorterDuff.Mode.SRC_IN
            )
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER)
        })
        return container
    }

    private fun makeFixedToolbarIconBtn(
        @DrawableRes iconRes: Int,
        contentDesc: String,
        active: Boolean,
        onClick: () -> Unit
    ): FrameLayout {
        val accent = effectiveAccentColor()
        val container = FrameLayout(this).apply {
            contentDescription = contentDesc
            background = makeCardBg(
                fillColor = if (active) applyAlpha(accent, 0.22f) else applyAlpha(activeTheme.keySpecialBg.toArgb(), 0.72f),
                strokeColor = if (active) applyAlpha(accent, 0.75f) else applyAlpha(activeTheme.keyBorder.toArgb(), 0.48f),
                radiusDp = 10
            )
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(34)).apply {
                rightMargin = dp(5)
            }
            isClickable = true
            isFocusable = true
            setOnClickListener {
                triggerKeyFeedback(it)
                onClick()
            }
        }
        container.addView(ImageView(this).apply {
            setImageResource(iconRes)
            setColorFilter(
                if (active) accent else applyAlpha(effectiveKeyTextColor(), 0.88f),
                PorterDuff.Mode.SRC_IN
            )
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER)
        })
        return container
    }

    private fun makeToolbarPillBtn(
        label: String,
        @DrawableRes iconRes: Int?,
        iconTint: Int,
        active: Boolean,
        weight: Float,
        onClick: () -> Unit
    ): LinearLayout {
        val accent = effectiveAccentColor()
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = makeCardBg(
                fillColor = if (active) applyAlpha(iconTint, 0.20f) else applyAlpha(activeTheme.keySpecialBg.toArgb(), 0.72f),
                strokeColor = if (active) applyAlpha(iconTint, 0.82f) else applyAlpha(activeTheme.keyBorder.toArgb(), 0.50f),
                radiusDp = 10
            )
            setPadding(dp(8), 0, dp(8), 0)
            layoutParams = LinearLayout.LayoutParams(0, dp(34), weight).apply {
                rightMargin = dp(5)
            }
            isClickable = true
            isFocusable = true
            setOnClickListener {
                triggerKeyFeedback(it)
                onClick()
            }
        }
        if (iconRes != null) {
            container.addView(ImageView(this).apply {
                setImageResource(iconRes)
                setColorFilter(iconTint, PorterDuff.Mode.SRC_IN)
                scaleType = ImageView.ScaleType.FIT_CENTER
                layoutParams = LinearLayout.LayoutParams(dp(15), dp(15)).apply {
                    rightMargin = dp(5)
                }
            })
        }
        container.addView(TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            includeFontPadding = false
            maxLines = 1
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(if (active) accent else applyAlpha(effectiveKeyTextColor(), 0.92f))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        })
        return container
    }

    private fun makeActionChip(label: String, accent: Boolean, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            includeFontPadding = false
            maxLines = 1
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

    // ==================== CRISP DRAWABLE HELPERS ====================

    private fun makeKeyCapDrawable(
        fillColor: Int,
        pressedColor: Int,
        borderColor: Int,
        keyShape: KeyShapeStyle,
        radiusOverrideDp: Int? = null,
        insetLeftPx: Int = 0,
        insetTopPx: Int = 0,
        insetRightPx: Int = 0,
        insetBottomPx: Int = 0
    ): Drawable {
        val baseRadiusDp = radiusOverrideDp ?: if (keyShape == KeyShapeStyle.ROUNDED) 6 else keyShape.cornerRadiusDp
        val radius = dp(baseRadiusDp).toFloat()
        val strokePx = dp(1).coerceAtLeast(1)

        val core: Drawable = when {
            keyShape.isBorderless -> {
                val normal = GradientDrawable().apply {
                    setColor(Color.TRANSPARENT)
                    cornerRadius = radius
                }
                val pressed = GradientDrawable().apply {
                    setColor(applyAlpha(effectiveAccentColor(), 0.24f))
                    cornerRadius = radius
                }
                StateListDrawable().apply {
                    addState(intArrayOf(android.R.attr.state_pressed), pressed)
                    addState(intArrayOf(), normal)
                }
            }
            keyShape.isOutlineOnly -> {
                val outlineColor = applyAlpha(effectiveAccentColor(), 0.80f)
                val normal = GradientDrawable().apply {
                    setColor(Color.TRANSPARENT)
                    setStroke(strokePx.coerceAtLeast(2), outlineColor)
                    cornerRadius = radius
                }
                val pressed = GradientDrawable().apply {
                    setColor(applyAlpha(effectiveAccentColor(), 0.26f))
                    setStroke(strokePx.coerceAtLeast(2), effectiveAccentColor())
                    cornerRadius = radius
                }
                StateListDrawable().apply {
                    addState(intArrayOf(android.R.attr.state_pressed), pressed)
                    addState(intArrayOf(), normal)
                }
            }
            else -> {
                val showStroke = borderColor != Color.TRANSPARENT && Color.alpha(fillColor) >= 40
                val normal = GradientDrawable().apply {
                    setColor(fillColor)
                    if (showStroke) setStroke(strokePx, borderColor)
                    cornerRadius = radius
                }
                val pressed = GradientDrawable().apply {
                    setColor(pressedColor)
                    if (showStroke) setStroke(strokePx, applyAlpha(effectiveAccentColor(), 0.85f))
                    cornerRadius = radius
                }
                StateListDrawable().apply {
                    addState(intArrayOf(android.R.attr.state_pressed), pressed)
                    addState(intArrayOf(), normal)
                }
            }
        }

        return if (insetLeftPx > 0 || insetTopPx > 0 || insetRightPx > 0 || insetBottomPx > 0) {
            InsetDrawable(core, insetLeftPx, insetTopPx, insetRightPx, insetBottomPx)
        } else {
            core
        }
    }

    private fun makeCardBg(fillColor: Int, strokeColor: Int, radiusDp: Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(fillColor)
            if (strokeColor != Color.TRANSPARENT) {
                setStroke(dp(1).coerceAtLeast(1), strokeColor)
            }
            cornerRadius = dp(radiusDp).toFloat()
        }
    }

    private fun makeGradientPill(
        startColor: Int,
        endColor: Int,
        radiusDp: Int,
        strokeColor: Int = Color.TRANSPARENT
    ): GradientDrawable {
        return GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(startColor, endColor)).apply {
            cornerRadius = dp(radiusDp).toFloat()
            if (strokeColor != Color.TRANSPARENT) {
                setStroke(dp(1.5f).coerceAtLeast(2), strokeColor)
            }
        }
    }

    private fun applyAlpha(color: Int, alphaFraction: Float): Int {
        val baseAlpha = Color.alpha(color)
        val newAlpha = (baseAlpha * alphaFraction.coerceIn(0f, 1f)).roundToInt().coerceIn(0, 255)
        return Color.argb(newAlpha, Color.red(color), Color.green(color), Color.blue(color))
    }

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
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).roundToInt()

    private fun dp(value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics).roundToInt()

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
