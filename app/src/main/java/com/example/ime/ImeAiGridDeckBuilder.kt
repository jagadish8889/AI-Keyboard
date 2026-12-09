package com.example.ime

import android.content.Context
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.toArgb
import com.example.R
import com.example.data.model.AiAction
import com.example.data.model.CountryLanguage
import com.example.data.model.ToneOption
import com.example.data.model.WorldLanguages
import com.example.ui.theme.KeyboardThemePreset
import kotlin.math.roundToInt

/**
 * Full-deck card-grid panels for Vooj keyBoard System IME:
 * - AI Writing Tools (3-column colored-border card grid with circular vector icon badges)
 * - Tone Change (3-column colored-border card grid with circular emoji badges)
 * - Translate (non-scrolling region tabs + 3-column country/language card grid)
 * - Ask AI (instant prompt card grid + typed-text query card)
 *
 * Replaces the old single-row horizontal side-scroll strip so Chrome and all Android apps
 * display the exact polished card-grid keyboard experience.
 */
internal class ImeAiGridDeckBuilder(
    private val context: Context,
    private val theme: KeyboardThemePreset,
    private val accentColor: Int,
    private val keyTextColor: Int,
    private val keyAlpha: Float,
    private val deckHeightDp: Int,
    private val onFeedback: (View) -> Unit
) {

    private val tonePalette = intArrayOf(
        Color.parseColor("#34D399"), // Polite - Emerald
        Color.parseColor("#818CF8"), // Professional - Indigo
        Color.parseColor("#38BDF8"), // Business - Sky
        Color.parseColor("#60A5FA"), // Academic - Blue
        Color.parseColor("#FBBF24"), // Confident - Amber
        Color.parseColor("#2DD4BF"), // Friendly - Teal
        Color.parseColor("#FACC15"), // Happy - Gold
        Color.parseColor("#F472B6"), // Flirt - Pink
        Color.parseColor("#FB7185"), // Romantic - Rose
        Color.parseColor("#94A3B8"), // Sad - Slate
        Color.parseColor("#FB923C"), // Angry - Orange
        Color.parseColor("#A78BFA"), // Sarcastic - Violet
        Color.parseColor("#22D3EE")  // Witty - Cyan
    )

    // ==================== 1. AI WRITING TOOLS (3-COLUMN CARD GRID) ====================

    fun buildAiToolsDeck(
        onSelectAction: (AiAction) -> Unit
    ): LinearLayout {
        val wrapper = makeDeckWrapper()

        // Header: ✨ AI Writing Tools        11 Actions
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(4), dp(8), dp(8))
        }
        header.addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_ime_sparkle)
            setColorFilter(accentColor, PorterDuff.Mode.SRC_IN)
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(dp(16), dp(16)).apply {
                rightMargin = dp(6)
            }
        })
        header.addView(TextView(context).apply {
            text = "AI Writing Tools"
            setTextColor(keyTextColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        header.addView(TextView(context).apply {
            text = "${AiAction.entries.size} Actions"
            setTextColor(applyAlpha(keyTextColor, 0.58f))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
        })
        wrapper.addView(header)

        // Vertically scrollable 3-column grid
        val scroll = makeVerticalScroll()
        val gridContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), 0, dp(4), dp(8))
        }

        AiAction.entries.chunked(3).forEach { rowActions ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(7) }
            }
            for (col in 0 until 3) {
                val action = rowActions.getOrNull(col)
                if (action != null) {
                    row.addView(buildAiToolCard(action, col) { onSelectAction(action) })
                } else {
                    row.addView(makeEmptyGridSpacer(col))
                }
            }
            gridContainer.addView(row)
        }

        scroll.addView(gridContainer)
        wrapper.addView(scroll)
        return wrapper
    }

    private fun buildAiToolCard(
        action: AiAction,
        colIndex: Int,
        onClick: () -> Unit
    ): LinearLayout {
        val actionColor = action.accentColor.toArgb()
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            background = makeGridCardDrawable(actionColor)
            setPadding(dp(10), dp(9), dp(8), dp(9))
            layoutParams = makeGridCellParams(colIndex, heightDp = 68)
            isClickable = true
            isFocusable = true
            contentDescription = action.label
            setOnClickListener {
                onFeedback(it)
                onClick()
            }
        }

        // Top-left circular tinted icon badge
        val iconCircle = FrameLayout(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(applyAlpha(actionColor, 0.18f))
            }
            layoutParams = LinearLayout.LayoutParams(dp(26), dp(26))
        }
        iconCircle.addView(ImageView(context).apply {
            setImageResource(actionIconRes(action))
            setColorFilter(actionColor, PorterDuff.Mode.SRC_IN)
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = FrameLayout.LayoutParams(dp(15), dp(15), Gravity.CENTER)
        })
        card.addView(iconCircle)

        // Spacer pushes title cleanly toward bottom-left
        card.addView(View(context).apply {
            layoutParams = LinearLayout.LayoutParams(1, 0, 1f)
        })

        // Crisp card title
        card.addView(TextView(context).apply {
            text = action.label
            setTextColor(keyTextColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            maxLines = 1
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            includeFontPadding = false
        })

        return card
    }

    // ==================== 2. TONE CHANGE (3-COLUMN CARD GRID) ====================

    fun buildToneChangeDeck(
        tones: List<ToneOption>,
        onSelectTone: (ToneOption) -> Unit,
        onBackToAiTools: () -> Unit
    ): LinearLayout {
        val wrapper = makeDeckWrapper()

        val header = makeSubDeckHeader(
            title = "Tone Change",
            subtitle = "Tap any tone to rewrite instantly",
            countLabel = "${tones.size} Tones",
            iconRes = R.drawable.ic_ime_tone,
            iconTint = AiAction.TONE_CHANGE.accentColor.toArgb(),
            onBack = onBackToAiTools
        )
        wrapper.addView(header)

        val scroll = makeVerticalScroll()
        val gridContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), 0, dp(4), dp(8))
        }

        tones.chunked(3).forEachIndexed { rowIdx, rowTones ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(7) }
            }
            for (col in 0 until 3) {
                val tone = rowTones.getOrNull(col)
                if (tone != null) {
                    val flatIdx = rowIdx * 3 + col
                    row.addView(buildToneCard(tone, flatIdx, col) { onSelectTone(tone) })
                } else {
                    row.addView(makeEmptyGridSpacer(col))
                }
            }
            gridContainer.addView(row)
        }

        scroll.addView(gridContainer)
        wrapper.addView(scroll)
        return wrapper
    }

    private fun buildToneCard(
        tone: ToneOption,
        index: Int,
        colIndex: Int,
        onClick: () -> Unit
    ): LinearLayout {
        val toneColor = if (tone.isCustom) {
            theme.aiAccentEnd.toArgb()
        } else {
            tonePalette[index % tonePalette.size]
        }

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = makeGridCardDrawable(toneColor, emphasize = tone.isCustom)
            setPadding(dp(9), dp(8), dp(8), dp(8))
            layoutParams = makeGridCellParams(colIndex, heightDp = 64)
            isClickable = true
            isFocusable = true
            contentDescription = "${tone.name} tone"
            setOnClickListener {
                onFeedback(it)
                onClick()
            }
        }

        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val emojiBadge = FrameLayout(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(applyAlpha(toneColor, 0.20f))
            }
            layoutParams = LinearLayout.LayoutParams(dp(26), dp(26))
        }
        emojiBadge.addView(TextView(context).apply {
            text = tone.emoji
            gravity = Gravity.CENTER
            includeFontPadding = false
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        })
        topRow.addView(emojiBadge)

        if (tone.isCustom) {
            topRow.addView(View(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
            })
            topRow.addView(TextView(context).apply {
                text = "PRO"
                setTextColor(toneColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f)
                typeface = Typeface.DEFAULT_BOLD
                includeFontPadding = false
            })
        }
        card.addView(topRow)

        card.addView(View(context).apply {
            layoutParams = LinearLayout.LayoutParams(1, 0, 1f)
        })

        card.addView(TextView(context).apply {
            text = tone.name
            setTextColor(keyTextColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            maxLines = 1
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            includeFontPadding = false
        })

        return card
    }

    // ==================== 3. TRANSLATE (NO SIDE-SCROLL — 3-COLUMN CARD GRID) ====================

    fun buildTranslateDeck(
        selectedRegion: String,
        pinnedCodes: List<String>,
        onSelectRegion: (String) -> Unit,
        onSelectLanguage: (CountryLanguage) -> Unit,
        onBackToAiTools: () -> Unit
    ): LinearLayout {
        val wrapper = makeDeckWrapper()
        val translateAccent = AiAction.TRANSLATE.accentColor.toArgb()

        val filtered = filterLanguages(selectedRegion, pinnedCodes)

        val header = makeSubDeckHeader(
            title = "Translate",
            subtitle = "Tap any language to translate instantly",
            countLabel = "${filtered.size} Langs",
            iconRes = R.drawable.ic_ime_translate,
            iconTint = translateAccent,
            onBack = onBackToAiTools
        )
        wrapper.addView(header)

        // Fixed 5-tab non-scrolling region filter bar (fits 100% across width — zero side scroll)
        val regionTabs = listOf(
            "All" to "All",
            "Pinned" to "★ Pinned",
            "Asia" to "Asia",
            "Europe" to "Europe",
            "More" to "Global"
        )
        val tabRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(4), 0, dp(4), dp(7))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        regionTabs.forEachIndexed { idx, (key, label) ->
            val active = selectedRegion == key
            tabRow.addView(TextView(context).apply {
                text = label
                gravity = Gravity.CENTER
                includeFontPadding = false
                maxLines = 1
                isSingleLine = true
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.SANS_SERIF
                setTextColor(if (active) translateAccent else applyAlpha(keyTextColor, 0.72f))
                background = GradientDrawable().apply {
                    setColor(
                        if (active) applyAlpha(translateAccent, 0.20f)
                        else applyAlpha(theme.keySpecialBg.toArgb(), keyAlpha.coerceAtLeast(0.75f))
                    )
                    setStroke(
                        dp(1).coerceAtLeast(1),
                        if (active) applyAlpha(translateAccent, 0.85f)
                        else applyAlpha(theme.keyBorder.toArgb(), 0.45f)
                    )
                    cornerRadius = dp(10).toFloat()
                }
                setPadding(dp(4), dp(6), dp(4), dp(6))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) leftMargin = dp(4)
                }
                setOnClickListener {
                    onFeedback(it)
                    onSelectRegion(key)
                }
            })
        }
        wrapper.addView(tabRow)

        // Vertically scrollable 3-column language card grid
        val scroll = makeVerticalScroll()
        val gridContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), 0, dp(4), dp(8))
        }

        if (filtered.isEmpty()) {
            gridContainer.addView(TextView(context).apply {
                text = "No pinned languages yet. Switch to All to browse all ${WorldLanguages.all.size} languages."
                setTextColor(applyAlpha(keyTextColor, 0.65f))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(28), dp(12), dp(28))
            })
        } else {
            filtered.chunked(3).forEach { rowLangs ->
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(7) }
                }
                for (col in 0 until 3) {
                    val lang = rowLangs.getOrNull(col)
                    if (lang != null) {
                        val isPinned = pinnedCodes.contains(lang.code)
                        row.addView(buildLanguageCard(lang, isPinned, col) { onSelectLanguage(lang) })
                    } else {
                        row.addView(makeEmptyGridSpacer(col))
                    }
                }
                gridContainer.addView(row)
            }
        }

        scroll.addView(gridContainer)
        wrapper.addView(scroll)
        return wrapper
    }

    private fun buildLanguageCard(
        lang: CountryLanguage,
        isPinned: Boolean,
        colIndex: Int,
        onClick: () -> Unit
    ): LinearLayout {
        val regionColor = when (lang.region) {
            "Asia" -> Color.parseColor("#22D3EE")        // Cyan
            "Europe" -> Color.parseColor("#60A5FA")      // Sky Blue
            "Middle East" -> Color.parseColor("#34D399") // Emerald
            "Americas" -> Color.parseColor("#A78BFA")    // Violet
            else -> AiAction.TRANSLATE.accentColor.toArgb()
        }

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = makeGridCardDrawable(regionColor, emphasize = isPinned)
            setPadding(dp(9), dp(8), dp(8), dp(8))
            layoutParams = makeGridCellParams(colIndex, heightDp = 68)
            isClickable = true
            isFocusable = true
            contentDescription = "Translate to ${lang.languageName}"
            setOnClickListener {
                onFeedback(it)
                onClick()
            }
        }

        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val flagCircle = FrameLayout(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(applyAlpha(regionColor, 0.18f))
            }
            layoutParams = LinearLayout.LayoutParams(dp(26), dp(26))
        }
        flagCircle.addView(TextView(context).apply {
            text = lang.flag
            gravity = Gravity.CENTER
            includeFontPadding = false
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        })
        topRow.addView(flagCircle)

        topRow.addView(View(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        })

        topRow.addView(TextView(context).apply {
            text = if (isPinned) "★" else lang.code.substringBefore("-").uppercase()
            setTextColor(if (isPinned) Color.parseColor("#FBBF24") else applyAlpha(regionColor, 0.85f))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isPinned) 11f else 9f)
            typeface = Typeface.DEFAULT_BOLD
            includeFontPadding = false
        })
        card.addView(topRow)

        card.addView(View(context).apply {
            layoutParams = LinearLayout.LayoutParams(1, 0, 1f)
        })

        card.addView(TextView(context).apply {
            text = lang.languageName
            setTextColor(keyTextColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.8f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            maxLines = 1
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            includeFontPadding = false
        })

        card.addView(TextView(context).apply {
            text = lang.nativeName
            setTextColor(applyAlpha(keyTextColor, 0.56f))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            maxLines = 1
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            includeFontPadding = false
        })

        return card
    }

    private fun filterLanguages(region: String, pinnedCodes: List<String>): List<CountryLanguage> {
        val list = when (region) {
            "Pinned" -> WorldLanguages.all.filter { pinnedCodes.contains(it.code) }
            "Asia" -> WorldLanguages.all.filter { it.region == "Asia" }
            "Europe" -> WorldLanguages.all.filter { it.region == "Europe" }
            "More" -> WorldLanguages.all.filter { it.region == "Middle East" || it.region == "Americas" }
            else -> WorldLanguages.all
        }
        return list.sortedByDescending { pinnedCodes.contains(it.code) }
    }

    // ==================== 4. ASK AI (CARD GRID) ====================

    fun buildAskAiDeck(
        onAskTypedText: () -> Unit,
        onSelectQuickPrompt: (title: String, prompt: String) -> Unit,
        onBackToAiTools: () -> Unit
    ): LinearLayout {
        val wrapper = makeDeckWrapper()
        val askColor = AiAction.ASK_AI.accentColor.toArgb()

        wrapper.addView(
            makeSubDeckHeader(
                title = "Ask AI",
                subtitle = "Runs on your typed text or quick prompts",
                countLabel = "6 Prompts",
                iconRes = R.drawable.ic_ime_ask_ai,
                iconTint = askColor,
                onBack = onBackToAiTools
            )
        )

        val scroll = makeVerticalScroll()
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), 0, dp(4), dp(8))
        }

        // Primary full-width card: Ask AI directly on typed text
        val primaryCard = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = makeGridCardDrawable(askColor, emphasize = true)
            setPadding(dp(12), dp(11), dp(12), dp(11))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
            isClickable = true
            isFocusable = true
            setOnClickListener {
                onFeedback(it)
                onAskTypedText()
            }
        }
        val primaryBadge = FrameLayout(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(applyAlpha(askColor, 0.24f))
            }
            layoutParams = LinearLayout.LayoutParams(dp(30), dp(30)).apply { rightMargin = dp(10) }
        }
        primaryBadge.addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_ime_sparkle)
            setColorFilter(askColor, PorterDuff.Mode.SRC_IN)
            layoutParams = FrameLayout.LayoutParams(dp(16), dp(16), Gravity.CENTER)
        })
        primaryCard.addView(primaryBadge)
        primaryCard.addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(TextView(context).apply {
                text = "Ask AI on My Typed Text"
                setTextColor(keyTextColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                typeface = Typeface.DEFAULT_BOLD
            })
            addView(TextView(context).apply {
                text = "Answer or expand whatever you typed in this app"
                setTextColor(applyAlpha(keyTextColor, 0.62f))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
        })
        container.addView(primaryCard)

        val quickPrompts = listOf(
            Triple("Polite Follow-Up", "Write a short, polite human-typed follow-up.", Color.parseColor("#34D399")),
            Triple("Quick Opener", "Write one natural human-typed opening line.", Color.parseColor("#38BDF8")),
            Triple("Bullet Points", "Turn this into brief human-typed bullet points.", Color.parseColor("#F472B6")),
            Triple("Warm Thank-You", "Write a short, warm human-typed thank-you.", Color.parseColor("#FBBF24")),
            Triple("Explain Simply", "Explain briefly like a human typing.", Color.parseColor("#2DD4BF")),
            Triple("Clear Polish", "Polish clearly like a real human typing.", Color.parseColor("#818CF8"))
        )

        quickPrompts.chunked(2).forEach { pair ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(7) }
            }
            pair.forEachIndexed { col, (title, prompt, color) ->
                val card = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    background = makeGridCardDrawable(color)
                    setPadding(dp(10), dp(9), dp(10), dp(9))
                    layoutParams = LinearLayout.LayoutParams(0, dp(62), 1f).apply {
                        if (col > 0) leftMargin = dp(7)
                    }
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        onFeedback(it)
                        onSelectQuickPrompt(title, prompt)
                    }
                }
                card.addView(TextView(context).apply {
                    text = title
                    setTextColor(keyTextColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    typeface = Typeface.DEFAULT_BOLD
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                })
                card.addView(TextView(context).apply {
                    text = prompt
                    setTextColor(applyAlpha(keyTextColor, 0.62f))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                    setPadding(0, dp(2), 0, 0)
                })
                row.addView(card)
            }
            container.addView(row)
        }

        scroll.addView(container)
        wrapper.addView(scroll)
        return wrapper
    }

    // ==================== SHARED DECK & CARD HELPERS ====================

    private fun makeDeckWrapper(): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(deckHeightDp)
            )
        }
    }

    private fun makeVerticalScroll(): ScrollView {
        return ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            isFillViewport = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
    }

    private fun makeSubDeckHeader(
        title: String,
        subtitle: String,
        countLabel: String,
        @DrawableRes iconRes: Int,
        iconTint: Int,
        onBack: () -> Unit
    ): LinearLayout {
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(2), dp(8), dp(7))
        }

        // Crisp Back button to AI Tools grid
        val backBtn = FrameLayout(context).apply {
            contentDescription = "Back to AI Writing Tools"
            background = GradientDrawable().apply {
                setColor(applyAlpha(theme.keySpecialBg.toArgb(), keyAlpha.coerceAtLeast(0.75f)))
                setStroke(dp(1).coerceAtLeast(1), applyAlpha(theme.keyBorder.toArgb(), 0.55f))
                cornerRadius = dp(10).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(dp(32), dp(32)).apply {
                rightMargin = dp(8)
            }
            isClickable = true
            isFocusable = true
            setOnClickListener {
                onFeedback(it)
                onBack()
            }
        }
        backBtn.addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_ime_arrow_back)
            setColorFilter(keyTextColor, PorterDuff.Mode.SRC_IN)
            layoutParams = FrameLayout.LayoutParams(dp(17), dp(17), Gravity.CENTER)
        })
        header.addView(backBtn)

        header.addView(ImageView(context).apply {
            setImageResource(iconRes)
            setColorFilter(iconTint, PorterDuff.Mode.SRC_IN)
            layoutParams = LinearLayout.LayoutParams(dp(16), dp(16)).apply {
                rightMargin = dp(6)
            }
        })

        header.addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(TextView(context).apply {
                text = title
                setTextColor(keyTextColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                typeface = Typeface.DEFAULT_BOLD
                includeFontPadding = false
            })
            addView(TextView(context).apply {
                text = subtitle
                setTextColor(applyAlpha(keyTextColor, 0.58f))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                includeFontPadding = false
            })
        })

        header.addView(TextView(context).apply {
            text = countLabel
            setTextColor(applyAlpha(iconTint, 0.92f))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                setColor(applyAlpha(iconTint, 0.14f))
                cornerRadius = dp(8).toFloat()
            }
            setPadding(dp(7), dp(3), dp(7), dp(3))
        })

        return header
    }

    private fun makeGridCellParams(colIndex: Int, heightDp: Int): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(0, dp(heightDp), 1f).apply {
            if (colIndex > 0) leftMargin = dp(7)
        }
    }

    private fun makeEmptyGridSpacer(colIndex: Int): View {
        return View(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(1), 1f).apply {
                if (colIndex > 0) leftMargin = dp(7)
            }
        }
    }

    private fun makeGridCardDrawable(
        cardAccent: Int,
        emphasize: Boolean = false
    ): StateListDrawable {
        val baseFill = theme.keyBg.toArgb()
        val fillAlpha = keyAlpha.coerceAtLeast(0.84f)
        val normalFill = if (emphasize) {
            blendColors(applyAlpha(baseFill, fillAlpha), cardAccent, 0.12f)
        } else {
            applyAlpha(baseFill, fillAlpha)
        }
        val pressedFill = blendColors(applyAlpha(baseFill, 0.96f), cardAccent, 0.24f)

        val strokePx = dp(1).coerceAtLeast(1)
        val radiusPx = dp(13).toFloat()

        val normal = GradientDrawable().apply {
            setColor(normalFill)
            setStroke(strokePx, applyAlpha(cardAccent, if (emphasize) 0.68f else 0.42f))
            cornerRadius = radiusPx
        }
        val pressed = GradientDrawable().apply {
            setColor(pressedFill)
            setStroke(strokePx.coerceAtLeast(2), applyAlpha(cardAccent, 0.95f))
            cornerRadius = radiusPx
        }
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), pressed)
            addState(intArrayOf(), normal)
        }
    }

    @DrawableRes
    private fun actionIconRes(action: AiAction): Int = when (action) {
        AiAction.GRAMMAR -> R.drawable.ic_ime_grammar
        AiAction.TONE_CHANGE -> R.drawable.ic_ime_tone
        AiAction.REPLY -> R.drawable.ic_ime_reply
        AiAction.TRANSLATE -> R.drawable.ic_ime_translate
        AiAction.ENHANCE_WORD -> R.drawable.ic_ime_enhance
        AiAction.ASK_AI -> R.drawable.ic_ime_ask_ai
        AiAction.CONTINUE_WRITING -> R.drawable.ic_ime_continue
        AiAction.MAKE_LONGER -> R.drawable.ic_ime_longer
        AiAction.SUMMARIZE -> R.drawable.ic_ime_summarize
        AiAction.EMAIL_WRITING -> R.drawable.ic_ime_email
        AiAction.MAKE_SHORTER -> R.drawable.ic_ime_shorter
    }

    private fun applyAlpha(color: Int, alphaFraction: Float): Int {
        val baseAlpha = Color.alpha(color)
        val newAlpha = (baseAlpha * alphaFraction.coerceIn(0f, 1f)).roundToInt().coerceIn(0, 255)
        return Color.argb(newAlpha, Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun blendColors(base: Int, tint: Int, ratio: Float): Int {
        val r = (Color.red(base) * (1f - ratio) + Color.red(tint) * ratio).roundToInt().coerceIn(0, 255)
        val g = (Color.green(base) * (1f - ratio) + Color.green(tint) * ratio).roundToInt().coerceIn(0, 255)
        val b = (Color.blue(base) * (1f - ratio) + Color.blue(tint) * ratio).roundToInt().coerceIn(0, 255)
        return Color.argb(Color.alpha(base), r, g, b)
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), context.resources.displayMetrics).roundToInt()
}
