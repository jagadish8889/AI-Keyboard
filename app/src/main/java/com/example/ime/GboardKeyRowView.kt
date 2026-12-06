package com.example.ime

import android.content.Context
import android.view.View
import android.view.ViewGroup
import kotlin.math.roundToInt

/**
 * Pixel-exact Gboard-style keyboard row container.
 *
 * Unlike LinearLayout (where per-child margins distort weighted widths across rows),
 * this ViewGroup divides the full row width into [totalUnits] equal slots (10.0f for QWERTY)
 * and places every key inside `[startUnit * u + halfGap, endUnit * u - halfGap]`.
 * Result:
 * - Every letter key across Row 1, Row 2, and Row 3 has the EXACT same pixel width.
 * - Row 2 (a..l) sits centered in the exact half-key valleys of Row 1.
 * - Shift/?123 and Backspace/Enter align pixel-for-pixel vertically.
 */
class GboardKeyRowView(
    context: Context,
    private val rowHeightPx: Int,
    private val horizontalGapPx: Int,
    private val verticalPaddingTopPx: Int,
    private val verticalPaddingBottomPx: Int,
    private val totalUnits: Float = 10.0f
) : ViewGroup(context) {

    class KeySlotParams(
        val startUnit: Float,
        val spanUnits: Float,
        val extraLeftInsetPx: Int = 0,
        val extraRightInsetPx: Int = 0
    ) : LayoutParams(MATCH_PARENT, MATCH_PARENT)

    fun addKey(
        view: View,
        startUnit: Float,
        spanUnits: Float,
        extraLeftInsetPx: Int = 0,
        extraRightInsetPx: Int = 0
    ) {
        addView(
            view,
            KeySlotParams(
                startUnit = startUnit,
                spanUnits = spanUnits,
                extraLeftInsetPx = extraLeftInsetPx,
                extraRightInsetPx = extraRightInsetPx
            )
        )
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val totalWidth = MeasureSpec.getSize(widthMeasureSpec)
        val availableWidth = (totalWidth - paddingLeft - paddingRight).coerceAtLeast(1)
        val unitPx = availableWidth.toFloat() / totalUnits.coerceAtLeast(0.1f)
        val halfGap = horizontalGapPx / 2f
        val childHeightSpec = MeasureSpec.makeMeasureSpec(rowHeightPx, MeasureSpec.EXACTLY)

        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child.visibility == View.GONE) continue
            val lp = child.layoutParams as? KeySlotParams ?: continue
            val left = (lp.startUnit * unitPx + halfGap + lp.extraLeftInsetPx).roundToInt()
            val right = ((lp.startUnit + lp.spanUnits) * unitPx - halfGap - lp.extraRightInsetPx).roundToInt()
            val childWidth = (right - left).coerceAtLeast(1)
            child.measure(
                MeasureSpec.makeMeasureSpec(childWidth, MeasureSpec.EXACTLY),
                childHeightSpec
            )
        }

        setMeasuredDimension(
            totalWidth,
            rowHeightPx + verticalPaddingTopPx + verticalPaddingBottomPx
        )
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val availableWidth = (r - l - paddingLeft - paddingRight).coerceAtLeast(1)
        val unitPx = availableWidth.toFloat() / totalUnits.coerceAtLeast(0.1f)
        val halfGap = horizontalGapPx / 2f
        val top = verticalPaddingTopPx
        val bottom = top + rowHeightPx

        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child.visibility == View.GONE) continue
            val lp = child.layoutParams as? KeySlotParams ?: continue
            val left = paddingLeft + (lp.startUnit * unitPx + halfGap + lp.extraLeftInsetPx).roundToInt()
            val right = paddingLeft + ((lp.startUnit + lp.spanUnits) * unitPx - halfGap - lp.extraRightInsetPx).roundToInt()
            child.layout(left, top, right.coerceAtLeast(left + 1), bottom)
        }
    }
}

/**
 * Root IME container where the foreground [contentView] dictates the exact keyboard height
 * and background layers (photo + dim scrim) match its exact bounds without stretching the IME.
 */
class ImeRootLayout(context: Context) : ViewGroup(context) {

    var backgroundLayer: View? = null
    var scrimLayer: View? = null
    var contentLayer: View? = null

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val content = contentLayer
        var measuredHeight = 0
        if (content != null && content.visibility != View.GONE) {
            content.measure(
                MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
            )
            measuredHeight = content.measuredHeight
        }

        val exactW = MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY)
        val exactH = MeasureSpec.makeMeasureSpec(measuredHeight, MeasureSpec.EXACTLY)
        backgroundLayer?.takeIf { it.visibility != View.GONE }?.measure(exactW, exactH)
        scrimLayer?.takeIf { it.visibility != View.GONE }?.measure(exactW, exactH)

        setMeasuredDimension(width, measuredHeight)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val w = r - l
        val h = b - t
        backgroundLayer?.takeIf { it.visibility != View.GONE }?.layout(0, 0, w, h)
        scrimLayer?.takeIf { it.visibility != View.GONE }?.layout(0, 0, w, h)
        contentLayer?.takeIf { it.visibility != View.GONE }?.layout(0, 0, w, h)
    }
}
