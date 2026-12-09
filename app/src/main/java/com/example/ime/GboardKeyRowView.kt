package com.example.ime

import android.content.Context
import android.view.View
import android.view.ViewGroup
import kotlin.math.roundToInt

/**
 * Pixel-exact, ZERO-DEAD-ZONE Gboard-style keyboard row container.
 *
 * Every key child fills 100% of its virtual cell `[startUnit * u, endUnit * u]` edge-to-edge
 * AND 100% of the full row height (including vertical spacing) so there are ZERO dead touch pixels
 * between adjacent keys or between rows. The visual gaps (2.5dp horizontal, 4dp vertical) are
 * drawn via InsetDrawable + inner padding on each keycap.
 *
 * Motion event splitting is enabled so fast two-thumb typing registers simultaneous overlapping
 * finger presses without dropping keys.
 */
class GboardKeyRowView(
    context: Context,
    private val rowHeightPx: Int,
    private val verticalPaddingTopPx: Int,
    private val verticalPaddingBottomPx: Int,
    private val totalUnits: Float = 10.0f
) : ViewGroup(context) {

    init {
        isMotionEventSplittingEnabled = true
        clipChildren = false
        clipToPadding = false
    }

    class KeySlotParams(
        val startUnit: Float,
        val spanUnits: Float
    ) : LayoutParams(MATCH_PARENT, MATCH_PARENT)

    fun addKey(
        view: View,
        startUnit: Float,
        spanUnits: Float
    ) {
        addView(
            view,
            KeySlotParams(
                startUnit = startUnit,
                spanUnits = spanUnits
            )
        )
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val totalWidth = MeasureSpec.getSize(widthMeasureSpec)
        val availableWidth = (totalWidth - paddingLeft - paddingRight).coerceAtLeast(1)
        val unitPx = availableWidth.toFloat() / totalUnits.coerceAtLeast(0.1f)
        val fullRowHeight = rowHeightPx + verticalPaddingTopPx + verticalPaddingBottomPx
        val childHeightSpec = MeasureSpec.makeMeasureSpec(fullRowHeight, MeasureSpec.EXACTLY)

        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child.visibility == View.GONE) continue
            val lp = child.layoutParams as? KeySlotParams ?: continue
            val left = (lp.startUnit * unitPx).roundToInt()
            val right = ((lp.startUnit + lp.spanUnits) * unitPx).roundToInt()
            val childWidth = (right - left).coerceAtLeast(1)
            child.measure(
                MeasureSpec.makeMeasureSpec(childWidth, MeasureSpec.EXACTLY),
                childHeightSpec
            )
        }

        setMeasuredDimension(totalWidth, fullRowHeight)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val availableWidth = (r - l - paddingLeft - paddingRight).coerceAtLeast(1)
        val unitPx = availableWidth.toFloat() / totalUnits.coerceAtLeast(0.1f)
        val fullRowHeight = rowHeightPx + verticalPaddingTopPx + verticalPaddingBottomPx

        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child.visibility == View.GONE) continue
            val lp = child.layoutParams as? KeySlotParams ?: continue
            val left = paddingLeft + (lp.startUnit * unitPx).roundToInt()
            val right = paddingLeft + ((lp.startUnit + lp.spanUnits) * unitPx).roundToInt()
            child.layout(left, 0, right.coerceAtLeast(left + 1), fullRowHeight)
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

    init {
        isMotionEventSplittingEnabled = true
    }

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
