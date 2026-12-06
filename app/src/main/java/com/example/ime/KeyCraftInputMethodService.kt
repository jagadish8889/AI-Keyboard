package com.example.ime

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.ExtractedTextRequest
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.example.api.ServerApiException
import com.example.data.KeyCraftContainer
import com.example.data.model.AiAction
import com.example.data.model.AiMultiTranslateRequestDto
import com.example.data.model.AiTransformRequestDto
import com.example.data.model.BuiltInTones
import com.example.data.model.CountryLanguage
import com.example.data.model.ToneOption
import com.example.data.model.WorldLanguages
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

private const val TAG = "KeyCraftIME"

class KeyCraftInputMethodService : InputMethodService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var aiJob: Job? = null

    private var isShifted = false
    private var aiTrayMode = AiTrayMode.NONE
    private var lastAiOutput = ""

    private lateinit var aiPanelContainer: LinearLayout
    private lateinit var resultContainer: LinearLayout
    private lateinit var resultTextView: TextView
    private lateinit var statusLabel: TextView
    private lateinit var aiToggleButton: TextView
    private val letterKeyViews = mutableListOf<Pair<TextView, String>>()

    private enum class AiTrayMode { NONE, ACTIONS, TONES, LANGUAGES }

    override fun onCreateInputView(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B1120"))
            setPadding(dp(4), dp(6), dp(4), dp(10))
        }

        // 1. Live AI Result Bar (hidden until AI produces output or status)
        resultContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            background = roundedBg("#141F38", "#38BDF8", 12)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) }
        }

        resultTextView = TextView(this).apply {
            setTextColor(Color.parseColor("#F1F5F9"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            maxLines = 4
        }
        resultContainer.addView(resultTextView)

        val resultActionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, dp(6), 0, 0)
        }
        resultActionsRow.addView(
            makePillButton("Replace", "#0EA5E9", "#FFFFFF") {
                if (lastAiOutput.isNotBlank()) replaceFocusedText(lastAiOutput)
                hideResultBar()
            }
        )
        resultActionsRow.addView(
            makePillButton("Insert", "#1E293B", "#E2E8F0") {
                if (lastAiOutput.isNotBlank()) currentInputConnection?.commitText(lastAiOutput, 1)
                hideResultBar()
            }
        )
        resultActionsRow.addView(
            makePillButton("Close", "#1E293B", "#94A3B8") {
                aiJob?.cancel()
                hideResultBar()
            }
        )
        resultContainer.addView(resultActionsRow)
        root.addView(resultContainer)

        // 2. Top Toolbar with AI button on the RIGHT side
        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#111A2E"))
            setPadding(dp(8), dp(6), dp(8), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) }
        }

        statusLabel = TextView(this).apply {
            text = "KeyCraft AI Keyboard"
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        toolbar.addView(statusLabel)

        // Prominent Top-Right AI Button
        aiToggleButton = makePillButton("✨ AI", "#0EA5E9", "#FFFFFF") {
            aiTrayMode = if (aiTrayMode == AiTrayMode.NONE) AiTrayMode.ACTIONS else AiTrayMode.NONE
            renderAiTray()
        }
        toolbar.addView(aiToggleButton)
        root.addView(toolbar)

        // 3. Collapsible AI Options / Tone / Language Tray
        aiPanelContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(6) }
        }
        root.addView(aiPanelContainer)

        // 4. Tactile QWERTY Key Rows
        letterKeyViews.clear()
        root.addView(buildKeyRow(listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"), 0))
        root.addView(buildKeyRow(listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"), 12))
        root.addView(buildThirdRow())
        root.addView(buildBottomRow())

        return root
    }

    private fun renderAiTray() {
        aiPanelContainer.removeAllViews()
        if (aiTrayMode == AiTrayMode.NONE) {
            aiPanelContainer.visibility = View.GONE
            aiToggleButton.text = "✨ AI"
            return
        }
        aiPanelContainer.visibility = View.VISIBLE
        aiToggleButton.text = "✕ Close"

        val scroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }

        when (aiTrayMode) {
            AiTrayMode.ACTIONS -> {
                statusLabel.text = "AI Tools (11)"
                AiAction.entries.forEach { action ->
                    row.addView(
                        makePillButton(action.label, "#1C2742", "#F1F5F9") {
                            handleImeAiAction(action)
                        }
                    )
                }
            }

            AiTrayMode.TONES -> {
                statusLabel.text = "Select Tone"
                row.addView(
                    makePillButton("← Back", "#141E35", "#38BDF8") {
                        aiTrayMode = AiTrayMode.ACTIONS
                        renderAiTray()
                    }
                )
                serviceScope.launch {
                    val tones = try {
                        KeyCraftContainer.getInstance(this@KeyCraftInputMethodService)
                            .repository.getAllTonesOnce()
                    } catch (_: Exception) {
                        BuiltInTones.all
                    }
                    tones.forEach { tone ->
                        row.addView(
                            makePillButton("${tone.emoji} ${tone.name}", "#1C2742", "#F1F5F9") {
                                runImeTone(tone)
                            }
                        )
                    }
                }
            }

            AiTrayMode.LANGUAGES -> {
                statusLabel.text = "Translate (Country-Wise)"
                row.addView(
                    makePillButton("← Back", "#141E35", "#38BDF8") {
                        aiTrayMode = AiTrayMode.ACTIONS
                        renderAiTray()
                    }
                )
                WorldLanguages.all.forEach { lang ->
                    row.addView(
                        makePillButton("${lang.flag} ${lang.languageName}", "#1C2742", "#F1F5F9") {
                            runImeTranslate(lang)
                        }
                    )
                }
            }

            AiTrayMode.NONE -> Unit
        }

        scroll.addView(row)
        aiPanelContainer.addView(scroll)
    }

    private fun handleImeAiAction(action: AiAction) {
        when (action) {
            AiAction.TONE_CHANGE -> {
                aiTrayMode = AiTrayMode.TONES
                renderAiTray()
            }
            AiAction.TRANSLATE -> {
                aiTrayMode = AiTrayMode.LANGUAGES
                renderAiTray()
            }
            else -> {
                val input = readFocusedText()
                if (input.isBlank()) {
                    showResult("Type some text first to run ${action.label}.", isFinal = false)
                    return
                }
                runImeTransform(AiTransformRequestDto(action = action, text = input), action.label)
            }
        }
    }

    private fun runImeTone(tone: ToneOption) {
        val input = readFocusedText()
        if (input.isBlank()) {
            showResult("Type some text first to apply ${tone.name} tone.", isFinal = false)
            return
        }
        runImeTransform(
            AiTransformRequestDto(action = AiAction.TONE_CHANGE, text = input, tone = tone),
            "${tone.emoji} ${tone.name}"
        )
    }

    private fun runImeTransform(request: AiTransformRequestDto, label: String) {
        aiJob?.cancel()
        showResult("$label...", isFinal = false)
        aiJob = serviceScope.launch {
            try {
                val gateway = KeyCraftContainer.getInstance(this@KeyCraftInputMethodService).aiGateway
                val finalOutput = gateway.streamTransform(request) { partial ->
                    showResult(partial, isFinal = false)
                }
                showResult(finalOutput, isFinal = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ServerApiException) {
                val msg = if (e.isUnauthorized) {
                    "Please open KeyCraft AI and sign in to your account first."
                } else {
                    e.message
                }
                showResult(msg, isFinal = false)
            } catch (e: Exception) {
                Log.e(TAG, "IME AI transform error", e)
                showResult(e.localizedMessage ?: "AI request failed.", isFinal = false)
            }
        }
    }

    private fun runImeTranslate(language: CountryLanguage) {
        val input = readFocusedText()
        if (input.isBlank()) {
            showResult("Type some text first to translate to ${language.languageName}.", isFinal = false)
            return
        }
        aiJob?.cancel()
        showResult("Translating to ${language.flag} ${language.languageName}...", isFinal = false)
        aiJob = serviceScope.launch {
            try {
                val gateway = KeyCraftContainer.getInstance(this@KeyCraftInputMethodService).aiGateway
                val response = gateway.multiTranslate(
                    AiMultiTranslateRequestDto(text = input, targetLanguages = listOf(language))
                )
                val translated = response.items.firstOrNull()?.translatedText.orEmpty()
                if (translated.isNotBlank()) {
                    showResult(translated, isFinal = true)
                } else {
                    showResult("No translation returned.", isFinal = false)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ServerApiException) {
                val msg = if (e.isUnauthorized) {
                    "Please open KeyCraft AI and sign in to your account first."
                } else {
                    e.message
                }
                showResult(msg, isFinal = false)
            } catch (e: Exception) {
                Log.e(TAG, "IME translation error", e)
                showResult(e.localizedMessage ?: "Translation failed.", isFinal = false)
            }
        }
    }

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

    private fun showResult(text: String, isFinal: Boolean) {
        resultContainer.visibility = View.VISIBLE
        resultTextView.text = text
        if (isFinal) {
            lastAiOutput = text
        }
    }

    private fun hideResultBar() {
        resultContainer.visibility = View.GONE
        lastAiOutput = ""
    }

    private fun buildKeyRow(keys: List<String>, sidePaddingDp: Int): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(sidePaddingDp), dp(2), dp(sidePaddingDp), dp(2))
        }
        keys.forEach { key ->
            val tv = createKeyView(key, 1f, false) {
                val out = if (isShifted) key.uppercase() else key
                currentInputConnection?.commitText(out, 1)
                if (isShifted) {
                    isShifted = false
                    refreshLetterCase()
                }
            }
            letterKeyViews.add(tv to key)
            row.addView(tv)
        }
        return row
    }

    private fun buildThirdRow(): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(2), 0, dp(2))
        }
        row.addView(
            createKeyView("⇧", 1.4f, true) {
                isShifted = !isShifted
                refreshLetterCase()
            }
        )
        listOf("z", "x", "c", "v", "b", "n", "m").forEach { key ->
            val tv = createKeyView(key, 1f, false) {
                val out = if (isShifted) key.uppercase() else key
                currentInputConnection?.commitText(out, 1)
                if (isShifted) {
                    isShifted = false
                    refreshLetterCase()
                }
            }
            letterKeyViews.add(tv to key)
            row.addView(tv)
        }
        row.addView(
            createKeyView("⌫", 1.4f, true) {
                currentInputConnection?.deleteSurroundingText(1, 0)
            }
        )
        return row
    }

    private fun buildBottomRow(): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(2), 0, dp(2))
        }
        row.addView(createKeyView(",", 1f, true) { currentInputConnection?.commitText(",", 1) })
        row.addView(createKeyView("KeyCraft AI", 4.2f, false) { currentInputConnection?.commitText(" ", 1) })
        row.addView(createKeyView(".", 1f, true) { currentInputConnection?.commitText(".", 1) })
        row.addView(
            createKeyView("↵", 1.6f, true, accentBg = "#0EA5E9") {
                currentInputConnection?.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
                currentInputConnection?.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
            }
        )
        return row
    }

    private fun refreshLetterCase() {
        letterKeyViews.forEach { (tv, base) ->
            tv.text = if (isShifted) base.uppercase() else base
        }
    }

    private fun createKeyView(
        label: String,
        weight: Float,
        isSpecial: Boolean,
        accentBg: String? = null,
        onClick: () -> Unit
    ): TextView {
        val bgHex = accentBg ?: if (isSpecial) "#141E35" else "#1C2742"
        return TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#F8FAFC"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (label.length > 2) 12.5f else 17f)
            background = roundedBg(bgHex, "#2A3B61", 8)
            layoutParams = LinearLayout.LayoutParams(0, dp(44), weight).apply {
                setMargins(dp(2), dp(2), dp(2), dp(2))
            }
            setOnClickListener { onClick() }
        }
    }

    private fun makePillButton(
        label: String,
        bgHex: String,
        textHex: String,
        onClick: () -> Unit
    ): TextView {
        return TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor(textHex))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.DEFAULT_BOLD
            background = roundedBg(bgHex, "#38BDF8", 12)
            setPadding(dp(12), dp(7), dp(12), dp(7))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(dp(3), 0, dp(3), 0)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun roundedBg(fillHex: String, strokeHex: String, radiusDp: Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(fillHex))
            setStroke(dp(1), Color.parseColor(strokeHex))
            cornerRadius = dp(radiusDp).toFloat()
        }
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }
}
