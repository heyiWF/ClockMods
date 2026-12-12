package com.clockmods.ultimate.clock

import androidx.core.graphics.withSave
import androidx.core.graphics.get
import com.clockmods.ultimate.themes.StoreThemes
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import com.clockmods.sdk.clock.ClockBackground
import com.clockmods.sdk.clock.ClockRenderContext
import com.clockmods.sdk.clock.ClockRenderer
import com.clockmods.sdk.clock.MessageMarqueeLayout
import com.clockmods.sdk.clock.ClockState
import com.clockmods.sdk.clock.ClockStyle
import com.clockmods.sdk.clock.ClockStyleCapabilities
import com.clockmods.sdk.clock.ClockStyleMetadata
import com.clockmods.sdk.clock.ClockStyleRegistry
import com.clockmods.sdk.clock.ClockThemeTokens
import com.clockmods.R
import com.clockmods.ui.ClockTimeText
import com.clockmods.ui.ClockTransitionTiming
import com.clockmods.ui.ClockScanTransition
import java.text.BreakIterator
import java.util.Calendar
import java.util.Locale

/** Kotlin entry point for the built-in Ultimate clock styles. */
object UltimateClockStyles {
    const val STYLE_PRO_CLASSIC = "pro.classic"
    const val STYLE_GLASS_ATELIER = "glass.atelier"
    const val STYLE_NOIR_INSTRUMENT = "noir.instrument"
    const val STYLE_PAPER_STATION = "paper.station"
    const val STYLE_ORBIT_NEON = "orbit.neon"
    const val STYLE_DIGITAL_GRID = "digital.grid"
    const val STYLE_TYPOGRAPHIC = "typographic.poster"
    const val STYLE_DUAL_BLOCKS = "ultimate.dual_blocks"
    const val STYLE_ORBIT = "ultimate.orbit"
    const val STYLE_BUBBLES = "ultimate.bubbles"
    const val STYLE_BLEND = "ultimate.blend"
    const val STYLE_RIBBON = "ultimate.ribbon"

    private val messageLayout = ThreadLocal<MessageMarqueeLayout?>()

    @JvmStatic
    fun renderWithMessageLayout(renderer: ClockRenderer, canvas: Canvas,
        context: ClockRenderContext, state: ClockState, theme: ClockThemeTokens,
        layout: MessageMarqueeLayout) {
        val previous = messageLayout.get()
        messageLayout.set(layout)
        try { renderer.render(canvas, context, state, theme) }
        finally { messageLayout.set(previous) }
    }

    private val sharedRegistryHolder: ClockStyleRegistry by lazy(::createRegistry)

    @JvmStatic
    fun secondProgress(second: Int, millisecond: Int, motion: ClockState.SecondHandMotion): Float {
        val normalizedSecond = second.coerceIn(0, 59)
        return if (motion == ClockState.SecondHandMotion.SWEEP) {
            normalizedSecond + millisecond.coerceIn(0, 999) / 1000f
        } else {
            normalizedSecond.toFloat()
        }
    }

    @JvmStatic
    fun worldClockStripBounds(left: Float, top: Float, right: Float, bottom: Float,
        density: Float, bottomInset: Float): RectF {
        val height = maxOf(0f, bottom - top)
        val safeInset = minOf(maxOf(0f, bottomInset), height * .08f)
        val usableBottom = bottom - safeInset - minOf(density * 12f, height * .035f)
        val preferredHeight = height * .19f
        val minimumHeight = maxOf(1f, density) * 80f
        val maximumHeight = height * .25f
        val stripHeight = minOf(maximumHeight, maxOf(preferredHeight, minOf(minimumHeight, maximumHeight)))
        return RectF().also {
            // android.jar's mock RectF constructor is a no-op in local JVM tests.
            it.left = left
            it.top = usableBottom - stripHeight
            it.right = right
            it.bottom = usableBottom
        }
    }

    @JvmStatic
    fun worldClockCardWidth(viewportWidth: Float, viewportHeight: Float, density: Float): Float {
        val unit = minOf(maxOf(0f, viewportWidth), maxOf(0f, viewportHeight))
        return maxOf(unit * .30f, maxOf(1f, density) * 145f)
    }

    @JvmStatic
    fun worldClockCardGap(viewportWidth: Float, viewportHeight: Float, density: Float): Float {
        val unit = minOf(maxOf(0f, viewportWidth), maxOf(0f, viewportHeight))
        return maxOf(maxOf(1f, density) * 10f, unit * .018f)
    }

    @JvmStatic
    fun worldClockContentInset(styleId: String?, width: Float, faceHeight: Float, density: Float): Float {
        val portrait = faceHeight > width
        return when (StoreThemes.renderer(styleId)) {
            STYLE_DUAL_BLOCKS -> width * if (portrait) .055f else .029f
            STYLE_BUBBLES -> width * if (portrait) .09f else .029f
            STYLE_BLEND -> width * if (portrait) .05f else .030f
            STYLE_RIBBON -> width * .05f
            else -> maxOf(density * 20f, width * .029f)
        }
    }

    @JvmStatic
    fun worldClockContentWidth(count: Int, width: Float, height: Float, density: Float): Float =
        if (count <= 0) 0f else count * worldClockCardWidth(width, height, density) +
            (count - 1) * worldClockCardGap(width, height, density)

    @JvmStatic
    fun statusCapsuleBounds(themeId: String?, width: Float, height: Float, density: Float,
        marginX: Float, marginY: Float, capsuleWidth: Float, capsuleHeight: Float): FloatArray {
        val styleId = StoreThemes.renderer(themeId)
        if (styleId == STYLE_DUAL_BLOCKS) {
            if (width >= height) {
                val panelRight = width - width * .029f
                val panelWidth = panelRight - (width * .5f + width * .022f * .5f)
                return capsuleInPanel(panelRight, panelWidth * .05f, height * .037f,
                    height * .926f, density, capsuleWidth, capsuleHeight)
            }
            val gap = width * .035f
            return capsuleInPanel(width - width * .055f, width * .89f * .05f, height * .037f,
                height * .463f - gap * .5f, density, capsuleWidth, capsuleHeight)
        }
        if (styleId == STYLE_BLEND) {
            if (width >= height) {
                val panelRight = width - width * .027f
                val panelWidth = panelRight - width * .550f
                return capsuleInPanel(panelRight, panelWidth * .045f, height * .046f,
                    height * .920f, density, capsuleWidth, capsuleHeight)
            }
            return capsuleInPanel(width - width * .05f, width * .90f * .045f, height * .035f,
                height * .515f, density, capsuleWidth, capsuleHeight)
        }
        if (styleId == STYLE_ORBIT) {
            val left = width * CONTEXT_ROW_INSET
            val rowTop = height * .072f - minOf(width, height) * .027f * 1.15f
            val top = maxOf(marginY, rowTop - density * 4f - capsuleHeight)
            return floatArrayOf(left, top, left + capsuleWidth, top + capsuleHeight)
        }
        val fraction = endAlignedInsetFraction(styleId, width >= height)
        val endInset = if (fraction > 0f) width * fraction else marginX
        val right = width - endInset
        val top = topMetadataTop(styleId, width, height, density, marginY)
        return floatArrayOf(right - capsuleWidth, top, right, top + capsuleHeight)
    }

    @JvmStatic
    fun drawWorldClockCards(canvas: Canvas, context: ClockRenderContext, state: ClockState,
        theme: ClockThemeTokens, height: Float, originX: Float, originY: Float) =
        MigratedRenderer.drawWorldClockCards(canvas, context, state, theme, height, originX, originY)

    @JvmStatic
    fun ribbonSecondsTextSize(timeTextSize: Float): Float = maxOf(0f, timeTextSize) * .5f

    @JvmStatic
    fun bubblesPortraitGeometry(width: Float, height: Float, density: Float): FloatArray {
        val top = height * .13f
        val bottom = height * .91f
        val gap = maxOf(maxOf(1f, density) * 14f, width * .05f)
        val span = maxOf(1f, bottom - top)
        val shapeSpace = maxOf(1f, span - gap)
        val hourHeight = minOf(width * .50f, shapeSpace * .42f)
        val minuteDiameter = minOf(width * .74f, maxOf(1f, shapeSpace - hourHeight))
        val occupied = hourHeight + gap + minuteDiameter
        val hourTop = top + maxOf(0f, span - occupied) * .25f
        val hourBottom = hourTop + hourHeight
        val minuteRadius = minuteDiameter * .5f
        return floatArrayOf(hourTop, hourBottom, hourBottom + gap + minuteRadius, minuteRadius, gap)
    }

    @JvmStatic
    fun ribbonPortraitGeometry(width: Float, height: Float): FloatArray {
        val centerY = height * .53f
        val outerHeight = minOf(height * .36f, width * .42f)
        val ribbonHeight = minOf(outerHeight * .64f, width * .27f)
        return floatArrayOf(centerY, outerHeight, ribbonHeight)
    }

    @JvmStatic
    fun splitDateAndLunar(value: String?): Array<String> {
        val clean = value?.trim().orEmpty()
        val divider = clean.lastIndexOf(" | ")
        if (divider <= 0 || divider + 3 >= clean.length) return arrayOf(clean, "")
        val lunar = clean.substring(divider + 3).trim()
        if ('年' !in lunar || '月' !in lunar) return arrayOf(clean, "")
        return arrayOf(clean.substring(0, divider).trim(), lunar)
    }

    @JvmStatic
    fun dateLines(value: String?, paint: Paint, maxWidth: Float, stackLunar: Boolean,
        locale: Locale): Array<String> {
        val clean = value?.trim().orEmpty()
        val lunar = splitDateAndLunar(clean)
        if (stackLunar && lunar[1].isNotEmpty()) return lunar
        if (paint.measureText(clean) <= maxWidth) return arrayOf(clean, "")
        if (lunar[1].isNotEmpty()) return lunar

        val breaks = BreakIterator.getLineInstance(locale)
        breaks.setText(clean)
        var split = 0
        var bestWidth = Float.MAX_VALUE
        var index = breaks.first()
        while (index != BreakIterator.DONE) {
            if (index > 0 && index < clean.length) {
                val first = clean.substring(0, index).trim()
                val second = clean.substring(index).trim()
                if (first.isNotEmpty() && second.isNotEmpty()) {
                    val width = maxOf(paint.measureText(first), paint.measureText(second))
                    if (width < bestWidth) {
                        bestWidth = width
                        split = index
                    }
                }
            }
            index = breaks.next()
        }
        return if (split == 0) arrayOf(clean, "")
        else arrayOf(clean.substring(0, split).trim(), clean.substring(split).trim())
    }

    private const val CONTEXT_ROW_INSET = .029f
    private const val TYPOGRAPHIC_SECONDS_INSET = .07f
    private const val DIGITAL_GRID_SECONDS_INSET = .07f

    private fun topMetadataTop(styleId: String?, width: Float, height: Float, density: Float,
        marginY: Float): Float = if (width < height &&
        (styleId == STYLE_BUBBLES || styleId == STYLE_RIBBON)) {
        minOf(minOf(width, height) * .045f, density * 20f)
    } else {
        marginY
    }

    private fun endAlignedInsetFraction(styleId: String?, landscape: Boolean): Float = when (styleId) {
        STYLE_RIBBON -> CONTEXT_ROW_INSET
        STYLE_BUBBLES -> if (landscape) CONTEXT_ROW_INSET else 0f
        STYLE_TYPOGRAPHIC -> TYPOGRAPHIC_SECONDS_INSET
        STYLE_DIGITAL_GRID -> if (landscape) DIGITAL_GRID_SECONDS_INSET else 0f
        else -> 0f
    }

    private fun capsuleInPanel(panelRight: Float, rowInset: Float, panelTop: Float,
        panelHeight: Float, density: Float, capsuleWidth: Float, capsuleHeight: Float): FloatArray {
        val right = panelRight - rowInset
        val top = panelTop + minOf(density * 20f, panelHeight * .05f)
        return floatArrayOf(right - capsuleWidth, top, right, top + capsuleHeight)
    }

    internal abstract class RendererBase : ClockRenderer {
        internal class PaintPool {
            internal var photoText = false
            internal var photoVeil: Int? = null
            internal var motionState: ClockState? = null
            internal var classicDateScale = false
            internal var digitTracker: ClockDigitTransitionTracker? = null
            internal var timeTextSizeObserver: ((Float) -> Unit)? = null
            private val paints = ArrayList<Paint>()
            private var nextIndex = 0
            private var frameDepth = 0

            internal fun beginFrame(): Int {
                if (frameDepth == 0) nextIndex = 0
                val marker = nextIndex
                frameDepth++
                return marker
            }

            internal fun endFrame(marker: Int) {
                nextIndex = marker
                if (frameDepth > 0) frameDepth--
                if (frameDepth == 0) nextIndex = 0
            }

            internal fun obtain(): Paint {
                if (nextIndex == paints.size) paints.add(Paint())
                return paints[nextIndex++]
            }
        }

        internal companion object {
            @JvmField
            internal val PAINT_POOL: ThreadLocal<PaintPool> = object : ThreadLocal<PaintPool>() {
                override fun initialValue() = PaintPool()
            }

            internal fun beginPaintFrame(): Int = PAINT_POOL.get().beginFrame()

            internal fun endPaintFrame(marker: Int) = PAINT_POOL.get().endFrame(marker)

            internal fun supportingTypefaceFor(theme: ClockThemeTokens, style: Int): Typeface? =
                theme.getSupportingTypeface()
                    ?: Typeface.create(theme.getSupportingFontFamily(), style)
        }

        protected fun fill(color: Int): Paint = PAINT_POOL.get().obtain().also {
            it.reset()
            it.flags = Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG
            it.style = Paint.Style.FILL
            it.color = color
        }

        protected fun stroke(color: Int, width: Float): Paint = PAINT_POOL.get().obtain().also {
            it.reset()
            it.flags = Paint.ANTI_ALIAS_FLAG
            it.style = Paint.Style.STROKE
            it.strokeWidth = width
            it.strokeCap = Paint.Cap.ROUND
            it.color = color
        }

        protected fun alpha(color: Int, value: Int): Int =
            Color.argb(value, Color.red(color), Color.green(color), Color.blue(color))

        protected fun typeface(family: String?, style: Int): Typeface? =
            Typeface.create(family ?: "sans-serif", style)

        protected fun displayTypeface(theme: ClockThemeTokens, style: Int): Typeface? =
            theme.getDisplayTypeface() ?: typeface(theme.getDisplayFontFamily(), style)

        protected fun supportingTypeface(theme: ClockThemeTokens, style: Int): Typeface? =
            theme.getSupportingTypeface() ?: typeface(theme.getSupportingFontFamily(), style)

        protected fun background(canvas: Canvas, context: ClockRenderContext,
            theme: ClockThemeTokens) = background(canvas, context, theme, true)

        protected fun background(canvas: Canvas, context: ClockRenderContext,
            theme: ClockThemeTokens, respectDimming: Boolean) {
            val hostBackground = context.getBackground()
            if (hostBackground != null && !hostBackground.usesThemeSurface()) {
                val left = context.getBackgroundLeft()
                val top = context.getBackgroundTop()
                val right = context.getBackgroundRight()
                val bottom = context.getBackgroundBottom()
                if (hostBackground.hasImage()) {
                    val bitmap: Bitmap = hostBackground.getBitmap()!!
                    val width = maxOf(1f, right - left)
                    val height = maxOf(1f, bottom - top)
                    val scale = maxOf(width / bitmap.width, height / bitmap.height)
                    val drawWidth = bitmap.width * scale
                    val drawHeight = bitmap.height * scale
                    val destination = RectF(
                        left + (width - drawWidth) * .5f,
                        top + (height - drawHeight) * .5f,
                        left + (width + drawWidth) * .5f,
                        top + (height + drawHeight) * .5f,
                    )
                    val imagePaint = fill(Color.WHITE)
                    imagePaint.isFilterBitmap = true
                    canvas.drawBitmap(bitmap, null, destination, imagePaint)
                } else {
                    canvas.drawRect(left, top, right, bottom, fill(hostBackground.getColor()))
                }
                if (hostBackground.isDimmed() && respectDimming) {
                    canvas.drawRect(left, top, right, bottom, fill(0x66000000))
                }
                clipForegroundToContent(canvas, context)
                return
            }
            val paint = fill(Color.WHITE)
            paint.shader = LinearGradient(
                context.getBackgroundLeft(), context.getBackgroundTop(),
                context.getBackgroundRight(), context.getBackgroundBottom(),
                theme.getBackgroundStartColor(), theme.getBackgroundEndColor(), Shader.TileMode.CLAMP,
            )
            canvas.drawRect(context.getBackgroundLeft(), context.getBackgroundTop(),
                context.getBackgroundRight(), context.getBackgroundBottom(), paint)
            if (hostBackground?.isDimmed() == true) {
                canvas.drawRect(context.getBackgroundLeft(), context.getBackgroundTop(),
                    context.getBackgroundRight(), context.getBackgroundBottom(), fill(0x66000000))
            }
            clipForegroundToContent(canvas, context)
        }

        private fun clipForegroundToContent(canvas: Canvas, context: ClockRenderContext) {
            if (context.getBackgroundLeft() != context.getLeft() ||
                context.getBackgroundTop() != context.getTop() ||
                context.getBackgroundRight() != context.getRight() ||
                context.getBackgroundBottom() != context.getBottom()
            ) {
                canvas.clipRect(context.getLeft(), context.getTop(),
                    context.getRight(), context.getBottom())
            }
        }

        protected fun text(canvas: Canvas, value: String?, x: Float, baseline: Float,
            size: Float, color: Int, align: Paint.Align, face: Typeface?) {
            if (value.isNullOrEmpty() || size <= 0f) return
            val divider = value.lastIndexOf(DIVIDER)
            if (divider > 0 && divider + DIVIDER.length < value.length) {
                textWithDivider(canvas, value, divider, x, baseline, size, color, align, face)
                return
            }
            val paint = fill(color)
            paint.textSize = size
            paint.textAlign = align
            paint.typeface = face
            if (PAINT_POOL.get().photoText) {
                photoTextOutline(paint, size)
                canvas.drawText(value, x, baseline, paint)
                photoTextFill(paint, color, size)
            }
            canvas.drawText(value, x, baseline, paint)
        }

        /**
         * The " | " separator the host joins two fields with is rendered as a real, centred
         * rule instead of the ASCII pipe, whose glyph is not vertical in every system font.
         * The rule is drawn between the two segments so it sits on the optical centre of the
         * line, exactly as tall as the surrounding text, and never depends on a font glyph.
         */
        private val DIVIDER = " | "

        private fun textWithDivider(canvas: Canvas, value: String, divider: Int, x: Float,
            baseline: Float, size: Float, color: Int, align: Paint.Align, face: Typeface?) {
            val measure = fill(color)
            measure.typeface = face
            measure.textSize = size
            val left = value.substring(0, divider)
            val right = value.substring(divider + DIVIDER.length)
            val leftWidth = measure.measureText(left)
            val rightWidth = measure.measureText(right)
            // One-and-a-half spaces of breathing room on each side, so the rule reads as a
            // deliberate divider instead of crowding the fields it separates.
            val gap = measure.measureText(" ") * 1.5f
            val ruleWidth = maxOf(1f, size * .06f)
            val totalWidth = leftWidth + gap * 2f + ruleWidth + rightWidth
            val startX = when (align) {
                Paint.Align.RIGHT -> x - totalWidth
                Paint.Align.CENTER -> x - totalWidth * .5f
                else -> x
            }
            val metrics = measure.fontMetrics
            val ruleHeight = -metrics.ascent * .8f
            val ruleTop = baseline + (metrics.ascent + metrics.descent) * .5f - ruleHeight * .5f
            val rightX = startX + leftWidth + gap * 2f + ruleWidth
            val photoText = PAINT_POOL.get().photoText
            drawDividerSegment(canvas, left, startX, baseline, size, color, face, photoText)
            val rule = fill(color)
            canvas.drawRect(startX + leftWidth + gap, ruleTop,
                startX + leftWidth + gap + ruleWidth, ruleTop + ruleHeight, rule)
            drawDividerSegment(canvas, right, rightX, baseline, size, color, face, photoText)
        }

        private fun drawDividerSegment(canvas: Canvas, segment: String, x: Float,
            baseline: Float, size: Float, color: Int, face: Typeface?, photoText: Boolean) {
            val p = fill(color)
            p.textSize = size
            p.textAlign = Paint.Align.LEFT
            p.typeface = face
            if (photoText) {
                photoTextOutline(p, size)
                canvas.drawText(segment, x, baseline, p)
                photoTextFill(p, color, size)
            }
            canvas.drawText(segment, x, baseline, p)
        }

        private fun photoTextOutline(paint: Paint, size: Float) {
            val inkAlpha = Color.alpha(paint.color)
            val outline = if (ClockPalette.contrast(paint.color, Color.BLACK) >
                ClockPalette.contrast(paint.color, Color.WHITE)) Color.BLACK else Color.WHITE
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = maxOf(2f, minOf(4f, size * .075f))
            paint.color = alpha(outline, inkAlpha * 230 / 255)
        }

        private fun photoTextFill(paint: Paint, color: Int, size: Float) {
            paint.style = Paint.Style.FILL
            paint.color = color
            val shadow = if (ClockPalette.contrast(color, Color.BLACK) >
                ClockPalette.contrast(color, Color.WHITE)) Color.BLACK else Color.WHITE
            paint.setShadowLayer(maxOf(2f, size * .035f), 0f, 1f,
                alpha(shadow, Color.alpha(color) * 153 / 255))
        }

        // Time uses a normalized multiplier; date and supporting text share raw percentages.
        protected fun timeOverflowAllowed(): Boolean = (PAINT_POOL.get().motionState?.getTimeScale() ?: 1f) >
            1f / com.clockmods.background.ClockPreferences.DEFAULT_TIME_FONT_SCALE

        protected fun dateOverflowAllowed(): Boolean =
            (PAINT_POOL.get().motionState?.getDateScale() ?: 1f) > 1f

        protected fun supportingOverflowAllowed(): Boolean =
            (PAINT_POOL.get().motionState?.getSupportingScale() ?: 1f) > 1f

        protected fun fitDate(value: String?, width: Float, size: Float, face: Typeface?): Float =
            if (dateOverflowAllowed()) size else fitText(value, width, size, face)

        protected fun fitSupporting(value: String?, width: Float, size: Float, face: Typeface?): Float =
            if (supportingOverflowAllowed()) size else fitText(value, width, size, face)

        protected fun readableDateSize(context: ClockRenderContext, size: Float, minimumSp: Float): Float =
            if (dateOverflowAllowed()) size else readableSize(context, size, minimumSp)

        protected fun readableSupportingSize(context: ClockRenderContext, size: Float, minimumSp: Float): Float =
            if (supportingOverflowAllowed()) size else readableSize(context, size, minimumSp)

        protected fun fitText(value: String?, maxWidth: Float, size: Float, face: Typeface?): Float {
            if (value.isNullOrEmpty()) return size
            val paint = fill(Color.WHITE)
            paint.typeface = face
            paint.textSize = size
            val measured = paint.measureText(value)
            return if (measured > maxWidth && measured > 0f) size * maxWidth / measured else size
        }

        protected fun fittedText(canvas: Canvas, value: String?, x: Float, baseline: Float,
            maxWidth: Float, preferredSize: Float, color: Int, align: Paint.Align,
            face: Typeface?) {
            if (maxWidth <= 0f) return
            text(canvas, value, x, baseline, fitText(value, maxWidth, preferredSize, face),
                color, align, face)
        }

        protected fun readableSize(context: ClockRenderContext, preferredSize: Float,
            minimumSp: Float): Float {
            val unit = minOf(context.getWidth(), context.getHeight())
            val compactFloor = unit * if (minimumSp >= 12f) .045f else .038f
            val scaledFloor = context.getScaledDensity() * minimumSp
            val limit = com.clockmods.sdk.style.ResponsiveTextPolicy.secondaryLimit(
                context.getWidth(), context.getHeight(), context.getScaledDensity(),
                PAINT_POOL.get().motionState?.getTimeScale() ?: 1f)
            return minOf(limit, maxOf(preferredSize, minOf(scaledFloor, compactFloor)))
        }

        protected fun readableText(canvas: Canvas, context: ClockRenderContext,
            value: String, x: Float, baseline: Float, maxWidth: Float, preferredSize: Float,
            minimumSp: Float, color: Int, align: Paint.Align, face: Typeface?,
            applyImageDimming: Boolean = true) {
            if (maxWidth <= 0f || value.isEmpty()) return
            val targetSize = readableSupportingSize(context, preferredSize, minimumSp)
            val floor = readableSize(context, 0f, minimumSp)
            val pool = PAINT_POOL.get()
            val state = pool.motionState
            val contextLine = state != null && value == contextText(state)
            val settled = state == null || state.getWeatherTransitionProgress() >= 1f
            if (state != null && contextLine && state.isMessageActive() && settled) {
                // The user's message is a carousel item of its own: it never shrinks or
                // ellipsizes, but marquee-scrolls when it overflows the line.
                val messageSize = maxOf(floor, targetSize)
                val imageBackground = context.getBackground()?.takeIf { it.hasImage() }
                var messageColor = color
                if (imageBackground != null) {
                    val metricsPaint = fill(Color.WHITE).apply {
                        typeface = face; textSize = messageSize
                    }
                    messageColor = adaptiveImageTextColor(context, x, baseline,
                        minOf(maxWidth, metricsPaint.measureText(value)), messageSize, align,
                        color, applyImageDimming)
                }
                val previousPhotoText = pool.photoText
                if (imageBackground != null) pool.photoText = true
                try {
                    textMessageMarquee(canvas, context, value, x, baseline, maxWidth,
                        messageSize, messageColor, align, face,
                        state.getMessageScrollElapsedMillis(), state.isMessageContinuous())
                } finally {
                    pool.photoText = previousPhotoText
                }
                return
            }
            val message = contextLine && state?.isMessageActive() == true
            val unbounded = message || supportingOverflowAllowed()
            val size = if (unbounded) targetSize
                else maxOf(floor, fitText(value, maxWidth, maxOf(floor, targetSize), face))
            val visible = if (unbounded) value else ellipsize(value, maxWidth, size, face)
            val imageBackground = context.getBackground()?.takeIf { it.hasImage() }
            val readableColor = if (imageBackground != null) {
                val metricsPaint = fill(Color.WHITE).apply { typeface = face; textSize = size }
                adaptiveImageTextColor(context, x, baseline,
                    minOf(maxWidth, metricsPaint.measureText(visible)), size, align, color,
                    applyImageDimming)
            } else color
            val previousPhotoText = pool.photoText
            if (imageBackground != null) pool.photoText = true
            try {
                val rawProgress = state?.getWeatherTransitionProgress() ?: 1f
                val progress = if (state?.getWeatherTransition() == ClockState.TimeTransition.SCAN ||
                    state?.getWeatherTransition() == ClockState.TimeTransition.SLIDE_RIGHT) rawProgress
                    else ClockTransitionTiming.easeOutCubic(rawProgress)
                val previous = state?.getPreviousWeatherText().orEmpty()
                if (state != null && progress < 1f && previous.isNotEmpty() &&
                    value == contextText(state)) {
                    val oldSize = if (state.isPreviousMessageActive() || supportingOverflowAllowed()) targetSize
                        else maxOf(floor, fitText(previous, maxWidth, maxOf(floor, targetSize), face))
                    val oldVisible = if (state.isPreviousMessageActive() || supportingOverflowAllowed()) previous
                        else ellipsize(previous, maxWidth, oldSize, face)
                    val oldColor = alpha(readableColor,
                        (Color.alpha(readableColor) * (1f - progress)).toInt())
                    val newColor = alpha(readableColor,
                        (Color.alpha(readableColor) * progress).toInt())
                    val distance = maxOf(oldSize, size) *
                        ClockTransitionTiming.SLIDE_DISTANCE_FRACTION
                    // A supporting line is a dozen glyphs wide, so a travel measured against its
                    // font (about a quarter of one glyph) reads as no motion at all; measure it
                    // against the line itself.
                    val lineInk = fill(Color.WHITE)
                    lineInk.typeface = face
                    lineInk.textSize = maxOf(oldSize, size)
                    val inkWidth = minOf(maxWidth, maxOf(lineInk.measureText(visible),
                        lineInk.measureText(oldVisible)))
                    val horizontalDistance = ClockTransitionTiming.supportingSlideDistance(
                        inkWidth, lineInk.textSize,
                    )
                    // Keep travel independent of alignment and available edge whitespace.
                    // Otherwise an edge-aligned line silently becomes a fade on some swaps.
                    val inkLeft = when (align) {
                        Paint.Align.LEFT -> x
                        Paint.Align.RIGHT -> x - inkWidth
                        else -> x - inkWidth / 2f
                    }
                    val outwardTravel = horizontalDistance
                    val inwardTravel = horizontalDistance
                    // The carousel line travels on its own setting, not the digits'.
                    val transition = state.getWeatherTransition()
                    when (transition) {
                        ClockState.TimeTransition.SLIDE_RIGHT -> {
                            val travel = ClockTransitionTiming.easeOutCubic(progress)
                            val outgoing = canvas.save()
                            canvas.translate(outwardTravel * travel, 0f)
                            drawCarouselItem(canvas, context, state, true, oldVisible, x, baseline, oldSize,
                                alpha(readableColor, (Color.alpha(readableColor) *
                                    ClockTransitionTiming.sweepAlpha(travel, true)).toInt()),
                                align, face, maxWidth)
                            canvas.restoreToCount(outgoing)
                            val incoming = canvas.save()
                            canvas.translate(-inwardTravel * (1f - travel), 0f)
                            drawCarouselItem(canvas, context, state, false, visible, x, baseline, size,
                                alpha(readableColor, (Color.alpha(readableColor) *
                                    ClockTransitionTiming.sweepAlpha(travel, false)).toInt()),
                                align, face, maxWidth)
                            canvas.restoreToCount(incoming)
                        }
                        ClockState.TimeTransition.SCAN -> {
                            // The wipe travels the line itself, the way it travels each changed
                            // glyph on the digits. A band as wide as the whole row would empty the
                            // line well before the halfway point and leave it blank for the rest
                            // of the sweep, with the edge crossing nothing but empty space.
                            val feather = size * .22f
                            val edge = ClockTransitionTiming.scanEdge(inkLeft, inkWidth,
                                feather, progress)
                            val reveal = progress >= .5f
                            ClockScanTransition.draw(canvas, inkLeft, inkLeft + inkWidth,
                                baseline - maxOf(oldSize, size) * 1.5f,
                                baseline + maxOf(oldSize, size) * .5f,
                                edge, feather, reveal) { opacity ->
                                drawCarouselItem(canvas, context, state, !reveal, if (reveal) visible else oldVisible, x, baseline,
                                    if (reveal) size else oldSize,
                                    alpha(readableColor,
                                        (Color.alpha(readableColor) * opacity).toInt()),
                                    align, face, maxWidth)
                            }
                        }
                        ClockState.TimeTransition.SLIDE_UP,
                        ClockState.TimeTransition.SLIDE_DOWN -> {
                            val direction = if (transition == ClockState.TimeTransition.SLIDE_UP) -1f else 1f
                            val oldSave = canvas.save()
                            canvas.translate(0f, direction * distance * progress)
                            drawCarouselItem(canvas, context, state, true, oldVisible, x, baseline, oldSize, oldColor, align, face, maxWidth)
                            canvas.restoreToCount(oldSave)
                            val newSave = canvas.save()
                            canvas.translate(0f, -direction * distance * (1f - progress))
                            drawCarouselItem(canvas, context, state, false, visible, x, baseline, size, newColor, align, face, maxWidth)
                            canvas.restoreToCount(newSave)
                        }
                        ClockState.TimeTransition.SCALE -> {
                            val oldSave = canvas.save()
                            canvas.scale(1f + .08f * progress, 1f + .08f * progress, x, baseline)
                            drawCarouselItem(canvas, context, state, true, oldVisible, x, baseline, oldSize, oldColor, align, face, maxWidth)
                            canvas.restoreToCount(oldSave)
                            val newSave = canvas.save()
                            val scale = .88f + .12f * progress
                            canvas.scale(scale, scale, x, baseline)
                            drawCarouselItem(canvas, context, state, false, visible, x, baseline, size, newColor, align, face, maxWidth)
                            canvas.restoreToCount(newSave)
                        }
                        ClockState.TimeTransition.FLIP -> {
                            val save = canvas.save()
                            val scale = if (progress < .5f) maxOf(.05f, 1f - progress * 2f)
                                else maxOf(.05f, (progress - .5f) * 2f)
                            canvas.scale(1f, scale, x, baseline - size / 2f)
                            if (progress < .5f) drawCarouselItem(canvas, context, state, true, oldVisible, x, baseline, oldSize,
                                readableColor, align, face, maxWidth)
                            else drawCarouselItem(canvas, context, state, false, visible, x, baseline, size, readableColor, align, face, maxWidth)
                            canvas.restoreToCount(save)
                        }
                        ClockState.TimeTransition.FADE -> {
                            drawCarouselItem(canvas, context, state, true, oldVisible, x, baseline, oldSize, oldColor, align, face, maxWidth)
                            drawCarouselItem(canvas, context, state, false, visible, x, baseline, size, newColor, align, face, maxWidth)
                        }
                    }
                } else {
                    text(canvas, visible, x, baseline, size, readableColor, align, face)
                }
            } finally {
                pool.photoText = previousPhotoText
            }
        }

        private fun drawCarouselItem(canvas: Canvas, context: ClockRenderContext,
            state: ClockState, outgoing: Boolean, value: String, x: Float, baseline: Float,
            size: Float, color: Int, align: Paint.Align, face: Typeface?, maxWidth: Float) {
            val message = if (outgoing) state.isPreviousMessageActive() else state.isMessageActive()
            if (message) textMessageMarquee(canvas, context, value, x, baseline, maxWidth, size,
                color, align, face, if (outgoing) state.getPreviousMessageScrollElapsedMillis()
                    else state.getMessageScrollElapsedMillis(), false)
            else text(canvas, value, x, baseline, size, color, align, face)
        }

        /**
         * Draws the user's message at a fixed size, marquee-scrolling as an endless belt when it is
         * wider than the line. Mirrors Pro Classic's message overflow and the 宜/忌 belt: a pause at
         * the head of each lap, then a steady leftward scroll with a feathered fade at both edges.
         */
        protected fun textMessageMarquee(canvas: Canvas, context: ClockRenderContext,
            value: String, x: Float, baseline: Float, maxWidth: Float, size: Float, color: Int,
            align: Paint.Align, face: Typeface?, elapsedMillis: Long, continuous: Boolean) {
            val measure = fill(color)
            measure.typeface = face
            measure.textSize = size
            val textWidth = measure.measureText(value)
            val measured = MessageMarqueeLayout().apply {
                update(textWidth, maxWidth, size, context.getDensity(), elapsedMillis)
            }
            val state = PAINT_POOL.get().motionState
            if (state?.isMessageActive() == true && value == contextText(state))
                messageLayout.get()?.update(textWidth, maxWidth, size, context.getDensity(), elapsedMillis)
            val left = when (align) {
                Paint.Align.LEFT -> x
                Paint.Align.RIGHT -> x - maxWidth
                else -> x - maxWidth * .5f
            }
            if (textWidth <= maxWidth) {
                text(canvas, value, x, baseline, size, color, align, face)
                return
            }
            val metrics = measure.fontMetrics
            val top = baseline + metrics.ascent - size * .12f
            val bottom = baseline + metrics.descent + size * .12f
            val layer = canvas.saveLayer(left, top, left + maxWidth, bottom, null)
            canvas.clipRect(left, top, left + maxWidth, bottom)
            val p = fill(color)
            p.textSize = size
            p.textAlign = Paint.Align.LEFT
            p.typeface = face
            if (continuous) {
                val loopWidth = textWidth + maxOf(context.getDensity() * 24f, size * 1.5f)
                val speed = MessageMarqueeLayout.SPEED_DP_PER_SECOND * context.getDensity()
                val scrollMillis = kotlin.math.ceil(loopWidth / speed * 1000f).toLong().coerceAtLeast(1L)
                val elapsed = elapsedMillis.coerceAtLeast(0L) % (1000L + scrollMillis)
                val offset = if (elapsed < 1000L) 0f else loopWidth * (elapsed - 1000L) / scrollMillis
                var drawX = left - offset
                while (drawX + textWidth < left) drawX += loopWidth
                while (drawX < left + maxWidth) {
                    canvas.drawText(value, drawX, baseline, p)
                    drawX += loopWidth
                }
            } else {
                canvas.drawText(value, left + maxWidth * MessageMarqueeLayout.EDGE_FRACTION
                    - measured.offset, baseline, p)
            }
            drawMessageEdgeFade(canvas, left, left + maxWidth, top, bottom)
            canvas.restoreToCount(layer)
        }

        /** Feathers the marquee band's two edges so the message never appears clipped. */
        private fun drawMessageEdgeFade(canvas: Canvas, left: Float, right: Float,
            top: Float, bottom: Float) {
            val edgeFraction = .08f
            val fade = fill(Color.WHITE)
            fade.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            fade.shader = LinearGradient(left, 0f, right, 0f,
                intArrayOf(0x00FFFFFF, 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0x00FFFFFF),
                floatArrayOf(0f, edgeFraction, 1f - edgeFraction, 1f),
                Shader.TileMode.CLAMP)
            canvas.drawRect(left, top, right, bottom, fade)
            fade.shader = null
            fade.xfermode = null
        }

        /** Select ink from the visible image crop directly behind a single supporting line. */
        private fun adaptiveImageTextColor(context: ClockRenderContext, x: Float,
            baseline: Float, textWidth: Float, textSize: Float, align: Paint.Align,
            original: Int, applyImageDimming: Boolean): Int {
            val background = context.getBackground() ?: return original
            val image = background.getBitmap() ?: return original
            if (textWidth <= 0f || image.width <= 0 || image.height <= 0) return original
            val scale = maxOf(context.getBackgroundWidth() / image.width,
                context.getBackgroundHeight() / image.height)
            if (scale <= 0f) return original
            val imageLeft = context.getBackgroundLeft() +
                (context.getBackgroundWidth() - image.width * scale) * .5f
            val imageTop = context.getBackgroundTop() +
                (context.getBackgroundHeight() - image.height * scale) * .5f
            val left = when (align) {
                Paint.Align.LEFT -> x
                Paint.Align.RIGHT -> x - textWidth
                else -> x - textWidth * .5f
            }
            val light = 0xFFFEFEFF.toInt()
            val dark = 0xFF010102.toInt()
            val veil = PAINT_POOL.get().photoVeil
            var lightContrast = Double.MAX_VALUE
            var darkContrast = Double.MAX_VALUE
            for (row in 0..2) for (column in 0..4) {
                val screenX = left + textWidth * (column + .5f) / 5f
                val screenY = baseline - textSize * (row + .5f) / 3f
                val bitmapX = ((screenX - imageLeft) / scale).toInt().coerceIn(0, image.width - 1)
                val bitmapY = ((screenY - imageTop) / scale).toInt().coerceIn(0, image.height - 1)
                val pixel = image[bitmapX, bitmapY]
                var surface = if (background.isDimmed() && applyImageDimming)
                    ClockPalette.mix(pixel, Color.BLACK, .4f) else pixel
                if (veil != null) {
                    surface = ClockPalette.mix(surface, veil, Color.alpha(veil) / 255f)
                }
                lightContrast = minOf(lightContrast, ClockPalette.contrast(light, surface))
                darkContrast = minOf(darkContrast, ClockPalette.contrast(dark, surface))
            }
            return if (lightContrast >= darkContrast) light else dark
        }

        protected fun readableDate(canvas: Canvas, context: ClockRenderContext,
            state: ClockState, x: Float, lowerBaseline: Float, maxWidth: Float,
            preferredSize: Float, color: Int, align: Paint.Align, face: Typeface?,
            stackLunar: Boolean, minimumTop: Float? = null) {
            if (dateOverflowAllowed()) {
                val size = preferredSize * state.getDateScale()
                val lines = if (stackLunar || state.isDateLunarDualLine()) splitDateAndLunar(state.getDateText())
                    else arrayOf(state.getDateText(), "")
                val firstBaseline = lowerBaseline - if (lines[1].isEmpty()) 0f else size * 1.45f
                val dateColor = adaptiveDateColor(context, x, lowerBaseline, maxWidth, size, color, align)
                text(canvas, lines[0], x, firstBaseline, size, dateColor, align, face)
                if (lines[1].isNotEmpty()) text(canvas, lines[1], x, lowerBaseline, size, dateColor, align, face)
                return
            }
            val dateColor = adaptiveDateColor(context, x, lowerBaseline, maxWidth,
                preferredSize, color, align)
            val inset = minOf(minOf(context.getWidth(), context.getHeight()) * .045f,
                context.getDensity() * 20f)
            val safeLeft = context.getLeft() + inset
            val safeRight = context.getRight() - inset
            val safeX = maxOf(safeLeft, minOf(safeRight, x))
            val availableWidth = when (align) {
                Paint.Align.LEFT -> safeRight - safeX
                Paint.Align.RIGHT -> safeX - safeLeft
                else -> 2f * minOf(safeX - safeLeft, safeRight - safeX)
            }
            val overlay = context.getStatusOverlay()
            fun usableSideWidth(width: Float): Float =
                width.takeIf { it >= context.getDensity() * 80f } ?: Float.MAX_VALUE
            val overlayWidth = if (overlay != null &&
                overlay.getBottom() > lowerBaseline - preferredSize * 3f &&
                overlay.getTop() < lowerBaseline + preferredSize) when (align) {
                Paint.Align.LEFT -> if (overlay.getLeft() > safeX) {
                    usableSideWidth(overlay.getLeft() - safeX - context.getDensity() * 4f)
                } else Float.MAX_VALUE
                Paint.Align.RIGHT -> if (overlay.getRight() < safeX) {
                    usableSideWidth(safeX - overlay.getRight() - context.getDensity() * 4f)
                } else Float.MAX_VALUE
                else -> Float.MAX_VALUE
            } else Float.MAX_VALUE
            val safeMaxWidth = minOf(maxWidth, availableWidth, overlayWidth)
            if (safeMaxWidth <= 0f) return
            val constrainedByOverlay = overlayWidth <= minOf(maxWidth, availableWidth)
            val fittingWidth = if (constrainedByOverlay) safeMaxWidth * .92f else safeMaxWidth
            val floor = readableSize(context, 0f, 12f)
            val minimumSize = if (constrainedByOverlay)
                minOf(floor, context.getScaledDensity() * 10f) else floor
            val requested = readableSize(context, preferredSize * state.getDateScale(), 12f)
            val growth = (state.getDateScale() - 1f).coerceAtLeast(0f)
            val raisedBaseline = if (lowerBaseline < context.getCenterY()) {
                lowerBaseline - minOf(preferredSize * growth * .38f, context.getDensity() * 14f)
            } else lowerBaseline
            val requestedPaint = fill(Color.WHITE)
            requestedPaint.typeface = face
            requestedPaint.textSize = requested
            val lines = dateLines(
                state.getDateText(), requestedPaint, safeMaxWidth,
                stackLunar || state.isDateLunarDualLine(), state.getLocale(),
            )
            fun clearStatusOverlay(firstTop: Float, lastBottom: Float, size: Float,
                textWidth: Float): Float {
                val overlay = context.getStatusOverlay() ?: return 0f
                val rowLeft = when (align) {
                    Paint.Align.RIGHT -> safeX - textWidth
                    Paint.Align.CENTER -> safeX - textWidth * .5f
                    else -> safeX
                }
                if (!overlay.spansHorizontally(rowLeft, rowLeft + textWidth) ||
                    !overlay.spansVertically(firstTop, lastBottom)
                ) return 0f
                return overlay.getBottom() + maxOf(context.getDensity() * 4f, size * .25f) - firstTop
            }
            if (lines[1].isEmpty()) {
                val size = maxOf(minimumSize, fitText(state.getDateText(), fittingWidth, requested, face))
                val metricsPaint = fill(Color.WHITE)
                metricsPaint.typeface = face
                metricsPaint.textSize = size
                val metrics = metricsPaint.fontMetrics
                val visibleText = ellipsize(state.getDateText(), safeMaxWidth, size, face)
                var safeBaseline = maxOf(raisedBaseline,
                    maxOf(context.getTop() + inset, minimumTop ?: Float.NEGATIVE_INFINITY) - metrics.ascent)
                safeBaseline = minOf(safeBaseline, context.getBottom() - inset - metrics.descent)
                safeBaseline += clearStatusOverlay(safeBaseline + metrics.ascent,
                    safeBaseline + metrics.descent, size, metricsPaint.measureText(visibleText))
                safeBaseline = minOf(safeBaseline, context.getBottom() - inset - metrics.descent)
                text(canvas, visibleText, safeX,
                    safeBaseline, size, dateColor, align, face)
                return
            }
            val size = maxOf(minimumSize, minOf(
                fitText(lines[0], fittingWidth, requested, face),
                fitText(lines[1], fittingWidth, requested, face),
            ))
            val lineGap = size * 1.45f
            val metricsPaint = fill(Color.WHITE)
            metricsPaint.typeface = face
            metricsPaint.textSize = size
            val metrics = metricsPaint.fontMetrics
            val firstText = ellipsize(lines[0], safeMaxWidth, size, face)
            val secondText = ellipsize(lines[1], safeMaxWidth, size, face)
            val textWidth = maxOf(metricsPaint.measureText(firstText), metricsPaint.measureText(secondText))
            var safeLowerBaseline = maxOf(raisedBaseline,
                maxOf(context.getTop() + inset, minimumTop ?: Float.NEGATIVE_INFINITY) + lineGap - metrics.ascent)
            safeLowerBaseline = minOf(safeLowerBaseline,
                context.getBottom() - inset - metrics.descent)
            safeLowerBaseline += clearStatusOverlay(safeLowerBaseline - lineGap + metrics.ascent,
                safeLowerBaseline + metrics.descent, size, textWidth)
            safeLowerBaseline = minOf(safeLowerBaseline,
                context.getBottom() - inset - metrics.descent)
            text(canvas, firstText, safeX,
                safeLowerBaseline - lineGap, size, dateColor, align, face)
            text(canvas, secondText, safeX,
                safeLowerBaseline, size, dateColor, align, face)
        }

        protected open fun adaptiveDateColor(context: ClockRenderContext, x: Float,
            baseline: Float, maxWidth: Float, textSize: Float, original: Int,
            align: Paint.Align): Int {
            val background = context.getBackground() ?: return original
            if (background.usesThemeSurface()) return original
            val image = background.getBitmap()
            if (!background.hasImage() || image == null) {
                val surface = if (background.isDimmed())
                    ClockPalette.mix(background.getColor(), Color.BLACK, .4f)
                else background.getColor()
                return ClockPalette.foreground(surface)
            }
            // Sample the displayed crop at the date's location, not the image-wide average.
            val scale = maxOf(context.getBackgroundWidth() / image.width,
                context.getBackgroundHeight() / image.height)
            val displayedWidth = image.width * scale
            val displayedHeight = image.height * scale
            val imageLeft = context.getBackgroundLeft() +
                (context.getBackgroundWidth() - displayedWidth) * .5f
            val imageTop = context.getBackgroundTop() +
                (context.getBackgroundHeight() - displayedHeight) * .5f
            val sampleWidth = minOf(maxWidth, context.getWidth() * .82f)
            val left = when (align) {
                Paint.Align.LEFT -> x
                Paint.Align.RIGHT -> x - sampleWidth
                else -> x - sampleWidth * .5f
            }
            val light = 0xFFFEFEFF.toInt()
            val dark = 0xFF010102.toInt()
            var lightContrast = Double.MAX_VALUE
            var darkContrast = Double.MAX_VALUE
            for (row in 0..2) for (column in 0..4) {
                val screenX = left + sampleWidth * (column + .5f) / 5f
                val screenY = baseline - textSize * (row * .85f + .35f)
                val bitmapX = ((screenX - imageLeft) / scale).toInt()
                    .coerceIn(0, image.width - 1)
                val bitmapY = ((screenY - imageTop) / scale).toInt()
                    .coerceIn(0, image.height - 1)
                val pixel = image[bitmapX, bitmapY]
                val surface = if (background.isDimmed())
                    ClockPalette.mix(pixel, Color.BLACK, .4f) else pixel
                lightContrast = minOf(lightContrast, ClockPalette.contrast(light, surface))
                darkContrast = minOf(darkContrast, ClockPalette.contrast(dark, surface))
            }
            return if (lightContrast >= darkContrast) light else dark
        }

        protected fun drawTime(canvas: Canvas, value: String?, x: Float, baseline: Float,
            size: Float, color: Int, align: Paint.Align, face: Typeface?) {
            if (value.isNullOrEmpty() || size <= 0f) return
            val paint = fill(color)
            paint.textSize = size
            paint.textAlign = align
            paint.typeface = face
            drawTimeWithPaint(canvas, value, x, baseline, paint)
        }

        protected fun drawTimeWithPaint(canvas: Canvas, value: String, x: Float,
            baseline: Float, paint: Paint) {
            val pool = PAINT_POOL.get()
            pool.timeTextSizeObserver?.invoke(paint.textSize)
            val state = pool.motionState
            val rawProgress = state?.getTimeTransitionProgress() ?: 1f
            val progress = if (state?.getTimeTransition() == ClockState.TimeTransition.SCAN ||
                state?.getTimeTransition() == ClockState.TimeTransition.SLIDE_RIGHT) rawProgress
                else ClockTransitionTiming.easeOutCubic(rawProgress)
            val previous = pool.digitTracker?.previousFor(value, progress < 1f)
            val color = paint.color
            if (pool.photoText) {
                photoTextOutline(paint, paint.textSize)
                drawTimeCharacters(canvas, previous, value, x, baseline, paint, progress,
                    state?.getTimeTransition() ?: ClockState.TimeTransition.FADE)
                photoTextFill(paint, color, paint.textSize)
            }
            drawTimeCharacters(canvas, previous, value, x, baseline, paint, progress,
                state?.getTimeTransition() ?: ClockState.TimeTransition.FADE)
        }

        private fun drawTimeCharacters(canvas: Canvas, previous: String?, current: String,
            x: Float, baseline: Float, paint: Paint, progress: Float,
            transition: ClockState.TimeTransition) {
            if (previous == null || progress >= 1f) {
                ClockTimeText.draw(canvas, current, x, baseline, paint)
                return
            }
            val changed = changedDigitPositions(previous, current).toSet()
            if (changed.isEmpty()) {
                ClockTimeText.draw(canvas, current, x, baseline, paint)
                return
            }
            val originalAlpha = paint.alpha
            val originalAlign = paint.textAlign
            val widths = current.indices.map { ClockTimeText.slotWidth(current, it, paint) }
            val totalWidth = widths.sum()
            var cursor = when (originalAlign) {
                Paint.Align.CENTER -> x - totalWidth / 2f
                Paint.Align.RIGHT -> x - totalWidth
                else -> x
            }
            var scanLeft = Float.POSITIVE_INFINITY
            var scanRight = Float.NEGATIVE_INFINITY
            if (transition == ClockState.TimeTransition.SCAN) {
                var position = cursor
                widths.forEachIndexed { index, width ->
                    if (index in changed) {
                        scanLeft = minOf(scanLeft, position)
                        scanRight = maxOf(scanRight, position + width)
                    }
                    position += width
                }
            }
            val scanEdge = if (transition == ClockState.TimeTransition.SCAN)
                ClockTransitionTiming.scanEdge(scanLeft, scanRight - scanLeft,
                    paint.textSize * .22f, progress) else 0f
            val colonOffset = if (':' in current) ClockTimeText.colonBaselineOffset(paint) else 0f
            paint.textAlign = Paint.Align.CENTER
            try {
                current.forEachIndexed { index, character ->
                    val width = widths[index]
                    val center = cursor + width / 2f
                    val y = baseline + if (character == ':') colonOffset else 0f
                    if (transition == ClockState.TimeTransition.SCAN && index in changed) {
                        val reveal = progress >= .5f
                        val glyph = if (reveal) character else previous[index]
                        ClockScanTransition.draw(canvas, cursor, cursor + width,
                            y - paint.textSize * 1.4f, y + paint.textSize * .4f,
                            scanEdge, paint.textSize * .22f, reveal) { opacity ->
                            paint.alpha = (originalAlpha * opacity).toInt().coerceIn(0, 255)
                            canvas.drawText(glyph.toString(), center, y, paint)
                        }
                    } else if (index !in changed && !(transition == ClockState.TimeTransition.SLIDE_RIGHT &&
                        ClockTransitionTiming.changedDigitPair(previous, current, index))) {
                        paint.alpha = originalAlpha
                        canvas.drawText(character.toString(), center, y, paint)
                    } else {
                        val old = previous[index].toString()
                        val new = character.toString()
                        val pivot = baseline - paint.textSize / 2f
                        fun drawGlyph(value: String, fraction: Float, scaleY: Float = 1f,
                            shiftY: Float = 0f, shiftX: Float = 0f) {
                            if (fraction <= 0f) return
                            paint.alpha = (originalAlpha * fraction).toInt().coerceIn(0, 255)
                            canvas.withSave {
                                canvas.translate(shiftX, shiftY)
                                canvas.scale(1f, scaleY, center, pivot)
                                canvas.drawText(value, center, baseline, paint)
                            }
                        }
                        when (transition) {
                            ClockState.TimeTransition.SLIDE_UP,
                            ClockState.TimeTransition.SLIDE_DOWN -> {
                                val direction = if (transition == ClockState.TimeTransition.SLIDE_UP) -1f else 1f
                                val distance = paint.textSize * .24f
                                drawGlyph(old, 1f - progress, shiftY = direction * distance * progress)
                                drawGlyph(new, progress, shiftY = -direction * distance * (1f - progress))
                            }
                            ClockState.TimeTransition.SCALE -> {
                                drawGlyph(old, 1f - progress, scaleY = 1f + .08f * progress)
                                drawGlyph(new, progress, scaleY = .88f + .12f * progress)
                            }
                            ClockState.TimeTransition.FLIP -> {
                                if (progress < .5f) drawGlyph(old, 1f,
                                    scaleY = maxOf(.05f, 1f - progress * 2f))
                                else drawGlyph(new, 1f,
                                    scaleY = maxOf(.05f, (progress - .5f) * 2f))
                            }
                            ClockState.TimeTransition.SLIDE_RIGHT -> {
                                val travel = ClockTransitionTiming.easeOutCubic(progress)
                                val distance = paint.textSize *
                                    ClockTransitionTiming.SLIDE_DISTANCE_FRACTION
                                // Translation and opacity only, and never past the canvas edge —
                                // a glyph that slid off the screen would read as a clipped one.
                                val outwardTravel = ClockTransitionTiming.outwardSweepTravel(
                                    distance, cursor, width, canvas.width.toFloat())
                                val inwardTravel = ClockTransitionTiming.inwardSweepTravel(
                                    distance, cursor)
                                drawGlyph(old, ClockTransitionTiming.sweepAlpha(travel, true),
                                    shiftX = outwardTravel * travel)
                                drawGlyph(new, ClockTransitionTiming.sweepAlpha(travel, false),
                                    shiftX = -inwardTravel * (1f - travel))
                            }
                            ClockState.TimeTransition.SCAN -> Unit
                            ClockState.TimeTransition.FADE -> {
                                drawGlyph(old, 1f - progress)
                                drawGlyph(new, progress)
                            }
                        }
                    }
                    cursor += width
                }
            } finally {
                paint.alpha = originalAlpha
                paint.textAlign = originalAlign
            }
        }

        protected fun fittedTime(canvas: Canvas, value: String?, x: Float, baseline: Float,
            maxWidth: Float, preferredSize: Float, color: Int, align: Paint.Align,
            face: Typeface?) {
            if (maxWidth <= 0f) return
            drawTime(canvas, value, x, baseline, fitTime(value, maxWidth, preferredSize, face),
                color, align, face)
        }

        protected fun fitTime(value: String?, maxWidth: Float, size: Float, face: Typeface?): Float =
            if (timeOverflowAllowed()) size else fitClockText(value, maxWidth, size, face)

        protected fun fitSupportingTime(value: String?, maxWidth: Float, size: Float, face: Typeface?): Float =
            if (supportingOverflowAllowed()) size else fitClockText(value, maxWidth, size, face)

        private fun fitClockText(value: String?, maxWidth: Float, size: Float, face: Typeface?): Float {
            if (value.isNullOrEmpty()) return size
            val paint = fill(Color.WHITE).apply { typeface = face; textSize = size }
            val measured = ClockTimeText.stableWidth(value, paint)
            return if (measured > maxWidth && measured > 0f) size * maxWidth / measured else size
        }

        protected fun contextText(state: ClockState): String = when {
            state.getWeatherText().isEmpty() -> state.getStatusText()
            state.getStatusText().isEmpty() -> state.getWeatherText()
            else -> state.getWeatherText() + "  ·  " + state.getStatusText()
        }

        protected fun fittedContext(canvas: Canvas, state: ClockState, value: String,
            x: Float, baseline: Float, maxWidth: Float, preferredSize: Float, color: Int,
            align: Paint.Align, face: Typeface?) = text(
            canvas, value, x, baseline, fitSupporting(value, maxWidth, preferredSize, face), color, align, face,
        )

        protected fun ellipsize(value: String?, maxWidth: Float, size: Float,
            face: Typeface?): String {
            if (value.isNullOrEmpty() || maxWidth <= 0f) return ""
            val paint = fill(Color.WHITE)
            paint.typeface = face
            paint.textSize = size
            if (paint.measureText(value) <= maxWidth) return value
            val suffix = "…"
            val suffixWidth = paint.measureText(suffix)
            var end = value.length
            while (end > 0 && paint.measureText(value, 0, end) + suffixWidth > maxWidth) end--
            return if (end == 0) suffix else value.substring(0, end).trim() + suffix
        }

        protected fun hasCustomBackground(context: ClockRenderContext): Boolean {
            val value: ClockBackground = context.getBackground() ?: return false
            return !value.usesThemeSurface()
        }

        /** Readable ink for text painted on a known surface, honouring the WCAG contrast floor. */
        protected fun inkOn(surface: Int): Int = ClockPalette.foreground(surface)

        protected fun customBackgroundVeil(canvas: Canvas, context: ClockRenderContext,
            color: Int) {
            if (!hasCustomBackground(context)) return
            if (context.getBackground()?.hasImage() == true) PAINT_POOL.get().photoVeil = color
            canvas.drawRect(context.getLeft(), context.getTop(), context.getRight(),
                context.getBottom(), fill(color))
        }

        protected fun lineWidth(context: ClockRenderContext, theme: ClockThemeTokens,
            dp: Float): Float = maxOf(1f, context.getDensity() * dp * theme.getStrokeScale())

        protected fun centeredBaseline(centerY: Float, size: Float, face: Typeface?): Float {
            val paint = fill(Color.WHITE)
            paint.textSize = size
            paint.typeface = face
            val metrics = paint.fontMetrics
            return centerY - (metrics.ascent + metrics.descent) * .5f
        }

        protected fun bottomOverlayShift(context: ClockRenderContext,
            preferredBottomBaseline: Float): Float {
            val safeBaseline = context.getBottom() - context.getBottomInset()
            return minOf(0f, safeBaseline - preferredBottomBaseline)
        }

        protected fun timeText(calendar: Calendar, state: ClockState, seconds: Boolean): String {
            var hour = calendar.get(Calendar.HOUR_OF_DAY)
            if (!state.isUse24Hour()) {
                hour %= 12
                if (hour == 0) hour = 12
            }
            val colon = if (state.isBlinkColon() && calendar.get(Calendar.SECOND) % 2 != 0) " " else ":"
            return if (seconds) String.format(Locale.US, "%02d%s%02d%s%02d", hour, colon,
                calendar.get(Calendar.MINUTE), colon, calendar.get(Calendar.SECOND))
            else String.format(Locale.US, "%02d%s%02d", hour, colon, calendar.get(Calendar.MINUTE))
        }

        protected fun secondValue(calendar: Calendar, state: ClockState): Float =
            secondProgress(calendar.get(Calendar.SECOND), calendar.get(Calendar.MILLISECOND),
                state.getSecondHandMotion())

        protected fun hourAngle(calendar: Calendar, state: ClockState): Float =
            (calendar.get(Calendar.HOUR) + calendar.get(Calendar.MINUTE) / 60f +
                secondValue(calendar, state) / 3600f) * 30f - 90f

        protected fun minuteAngle(calendar: Calendar, state: ClockState): Float =
            (calendar.get(Calendar.MINUTE) + secondValue(calendar, state) / 60f) * 6f - 90f

        protected fun secondAngle(calendar: Calendar, state: ClockState): Float =
            secondValue(calendar, state) * 6f - 90f

        protected fun cleanHand(canvas: Canvas, cx: Float, cy: Float, degrees: Float,
            length: Float, width: Float, color: Int, tail: Float, cap: Paint.Cap) {
            val radians = Math.toRadians(degrees.toDouble())
            val dx = Math.cos(radians).toFloat()
            val dy = Math.sin(radians).toFloat()
            val paint = stroke(color, width)
            paint.strokeCap = cap
            canvas.drawLine(cx - dx * tail, cy - dy * tail,
                cx + dx * length, cy + dy * length, paint)
        }

        protected fun arcEnd(canvas: Canvas, cx: Float, cy: Float, radius: Float,
            startDegrees: Float, sweepDegrees: Float, color: Int, width: Float) {
            val radians = Math.toRadians((startDegrees + sweepDegrees).toDouble())
            val x = cx + Math.cos(radians).toFloat() * radius
            val y = cy + Math.sin(radians).toFloat() * radius
            canvas.drawCircle(x, y, width * .52f, fill(color))
        }

        protected fun tick(canvas: Canvas, cx: Float, cy: Float, outer: Float,
            inner: Float, degrees: Float, paint: Paint) {
            val radians = Math.toRadians(degrees.toDouble())
            val dx = Math.cos(radians).toFloat()
            val dy = Math.sin(radians).toFloat()
            canvas.drawLine(cx + dx * inner, cy + dy * inner,
                cx + dx * outer, cy + dy * outer, paint)
        }

        protected fun ring(canvas: Canvas, cx: Float, cy: Float, radius: Float,
            color: Int, width: Float) = canvas.drawCircle(cx, cy, radius, stroke(color, width))
    }

    private class BuiltInStyle(
        private val metadata: ClockStyleMetadata,
        private val tokens: ClockThemeTokens,
        renderer: ClockRenderer,
    ) : ClockStyle {
        private val renderer = IsolatedRenderer(renderer, metadata.getId() == STYLE_PRO_CLASSIC)

        override fun getMetadata() = metadata
        override fun getThemeTokens() = tokens
        override fun getRenderer() = renderer
    }

    private class IsolatedRenderer(private val delegate: ClockRenderer, private val classicDateScale: Boolean) : ClockRenderer {
        private val compact = CompactClockRenderer()
        override fun render(canvas: Canvas, context: ClockRenderContext, state: ClockState,
            theme: ClockThemeTokens) {
            val marker = RendererBase.beginPaintFrame()
            val paintPool = RendererBase.PAINT_POOL.get()
            val previousPhotoText = paintPool.photoText
            val previousPhotoVeil = paintPool.photoVeil
            val previousMotionState = paintPool.motionState
            val previousClassicDateScale = paintPool.classicDateScale
            paintPool.photoText = false
            paintPool.photoVeil = null
            paintPool.motionState = state
            paintPool.classicDateScale = classicDateScale
            val saveCount = canvas.save()
            try {
                val renderer = if (com.clockmods.sdk.style.ResponsiveTextPolicy.needsCompactLayout(
                    context.getWidth(), context.getHeight(), context.getScaledDensity())) compact else delegate
                renderer.render(canvas, context, state, theme)
            } finally {
                canvas.restoreToCount(saveCount)
                RendererBase.endPaintFrame(marker)
                paintPool.photoText = previousPhotoText
                paintPool.photoVeil = previousPhotoVeil
                paintPool.motionState = previousMotionState
                paintPool.classicDateScale = previousClassicDateScale
            }
        }
    }

    @JvmStatic
    fun createRegistry(): ClockStyleRegistry = ClockStyleRegistry().also { registry ->
        builtIns().forEach(registry::register)
        registry.setFallback(STYLE_GLASS_ATELIER)
    }

    @JvmStatic
    fun sharedRegistry(): ClockStyleRegistry = sharedRegistryHolder

    /**
     * Localized display name for a built-in style, so the settings gallery follows the app language
     * instead of the English/Chinese literals stored on [ClockStyleMetadata].
     */
    @JvmStatic
    fun styleNameRes(styleId: String?): Int = when (styleId) {
        STYLE_PRO_CLASSIC -> R.string.ultimate_style_pro_classic_name
        STYLE_GLASS_ATELIER -> R.string.ultimate_style_glass_name
        STYLE_NOIR_INSTRUMENT -> R.string.ultimate_style_noir_name
        STYLE_PAPER_STATION -> R.string.ultimate_style_paper_name
        STYLE_ORBIT_NEON -> R.string.ultimate_style_orbit_name
        STYLE_DIGITAL_GRID -> R.string.ultimate_style_grid_name
        STYLE_TYPOGRAPHIC -> R.string.ultimate_style_typographic_name
        STYLE_DUAL_BLOCKS -> R.string.ultimate_style_dual_blocks_name
        STYLE_ORBIT -> R.string.ultimate_style_orbit_migrated_name
        STYLE_BUBBLES -> R.string.ultimate_style_bubbles_name
        STYLE_BLEND -> R.string.ultimate_style_blend_name
        STYLE_RIBBON -> R.string.ultimate_style_ribbon_name
        else -> R.string.ultimate_style_pro_classic_name
    }

    /** Localized one-line summary matching [styleNameRes]. */
    @JvmStatic
    fun styleSummaryRes(styleId: String?): Int = when (styleId) {
        STYLE_PRO_CLASSIC -> R.string.ultimate_style_pro_classic_summary
        STYLE_GLASS_ATELIER -> R.string.ultimate_style_glass_summary
        STYLE_NOIR_INSTRUMENT -> R.string.ultimate_style_noir_summary
        STYLE_PAPER_STATION -> R.string.ultimate_style_paper_summary
        STYLE_ORBIT_NEON -> R.string.ultimate_style_orbit_summary
        STYLE_DIGITAL_GRID -> R.string.ultimate_style_grid_summary
        STYLE_TYPOGRAPHIC -> R.string.ultimate_style_typographic_summary
        STYLE_DUAL_BLOCKS -> R.string.ultimate_style_dual_blocks_summary
        STYLE_ORBIT -> R.string.ultimate_style_orbit_migrated_summary
        STYLE_BUBBLES -> R.string.ultimate_style_bubbles_summary
        STYLE_BLEND -> R.string.ultimate_style_blend_summary
        STYLE_RIBBON -> R.string.ultimate_style_ribbon_summary
        else -> R.string.ultimate_style_pro_classic_summary
    }

    @JvmStatic
    fun builtIns(): List<ClockStyle> {
        val seconds = ClockStyleCapabilities.Capability.SECONDS
        val smoothSeconds = ClockStyleCapabilities.Capability.SMOOTH_SECONDS
        val digitTransition = ClockStyleCapabilities.Capability.DIGIT_TRANSITION
        val date = ClockStyleCapabilities.Capability.DATE
        val timeZone = ClockStyleCapabilities.Capability.TIME_ZONE
        val weather = ClockStyleCapabilities.Capability.WEATHER
        val status = ClockStyleCapabilities.Capability.STATUS
        val twentyFourHour = ClockStyleCapabilities.Capability.TWENTY_FOUR_HOUR
        val worldClock = ClockStyleCapabilities.Capability.WORLD_CLOCK
        val styles = ArrayList<ClockStyle>(12)
        styles += style(STYLE_PRO_CLASSIC, "Pro Classic",
            "The original ClockMods Pro face with its full set of display customizations.",
            ClockStyleMetadata.Kind.DIGITAL, proClassicTokens(),
            arrayOf(seconds, digitTransition, date, timeZone, weather, status, twentyFourHour),
            ProClassicRenderer())
        styles += style(STYLE_GLASS_ATELIER, "Glass Atelier",
            "A luminous metal and glass watch face inspired by premium industrial design.",
            ClockStyleMetadata.Kind.ANALOG, glassTokens(),
            arrayOf(seconds, smoothSeconds, digitTransition, date, timeZone, weather, status, twentyFourHour),
            GlassAtelierRenderer())
        styles += style(STYLE_NOIR_INSTRUMENT, "Noir Instrument",
            "A calibrated black instrument panel with a secondary seconds gauge.",
            ClockStyleMetadata.Kind.ANALOG, noirTokens(),
            arrayOf(seconds, smoothSeconds, digitTransition, date, timeZone, weather, status, twentyFourHour),
            NoirInstrumentRenderer())
        styles += style(STYLE_PAPER_STATION, "Paper Station",
            "A quiet paper planner face with ink marks, calendar rules, and a red index hand.",
            ClockStyleMetadata.Kind.ANALOG, paperTokens(),
            arrayOf(seconds, smoothSeconds, digitTransition, date, timeZone, weather), PaperStationRenderer())
        styles += style(STYLE_ORBIT_NEON, "Orbit Neon",
            "Concentric orbital progress rings turn time into a living instrument.",
            ClockStyleMetadata.Kind.HYBRID, orbitTokens(),
            arrayOf(seconds, smoothSeconds, digitTransition, date, timeZone, weather, status, twentyFourHour),
            OrbitNeonRenderer())
        styles += style(STYLE_DIGITAL_GRID, "Digital Grid",
            "A modular seven-segment display laid over a precise technical grid.",
            ClockStyleMetadata.Kind.DIGITAL, digitalTokens(),
            arrayOf(seconds, date, timeZone, weather, status, twentyFourHour),
            DigitalGridRenderer())
        styles += style(STYLE_TYPOGRAPHIC, "Typographic",
            "A bold editorial layout where time, date, and context form a measured poster.",
            ClockStyleMetadata.Kind.DIGITAL, typeTokens(),
            arrayOf(seconds, digitTransition, date, timeZone, weather, status, twentyFourHour),
            TypographicRenderer())

        val migrated = arrayOf(seconds, digitTransition, date, timeZone, weather, status,
            twentyFourHour, worldClock)
        val migratedSmooth = arrayOf(
            seconds, smoothSeconds, digitTransition, date, timeZone, weather, status,
            twentyFourHour, worldClock,
        )
        styles += style(
            STYLE_DUAL_BLOCKS, "双块", "小时与分钟的双块布局。",
            ClockStyleMetadata.Kind.DIGITAL, dualBlocksTokens(), migrated, DualBlocksRenderer(),
        )
        styles += style(
            STYLE_ORBIT, "轨道", "环形轨道与连续秒点。",
            ClockStyleMetadata.Kind.HYBRID, orbitMigratedTokens(), migratedSmooth, OrbitRenderer(),
        )
        styles += style(
            STYLE_BUBBLES, "气泡", "同心气泡与动态秒点。",
            ClockStyleMetadata.Kind.DIGITAL, bubblesTokens(), migrated, BubblesRenderer(),
        )
        styles += style(
            STYLE_BLEND, "混合", "几何块面与圆泡混合布局。",
            ClockStyleMetadata.Kind.HYBRID, blendTokens(), migratedSmooth, BlendRenderer(),
        )
        styles += style(
            STYLE_RIBBON, "丝带", "横向丝带承载时间信息。",
            ClockStyleMetadata.Kind.DIGITAL, ribbonTokens(), migrated, RibbonRenderer(),
        )
        return styles
    }

    private fun style(id: String, name: String, description: String,
        kind: ClockStyleMetadata.Kind, tokens: ClockThemeTokens,
        capabilities: Array<ClockStyleCapabilities.Capability>, renderer: ClockRenderer): ClockStyle =
        BuiltInStyle(
            ClockStyleMetadata(id, name, description, kind,
                ClockStyleCapabilities.of(*capabilities), 1, 14),
            tokens,
            renderer,
        )

    private fun glassTokens(): ClockThemeTokens = ClockThemeTokens.builder()
        .background(0xFFF0F4F7.toInt(), 0xFFC9D3DC.toInt())
        .surfaceColor(0xF2F8FAFC.toInt()).primaryTextColor(0xFF14202B.toInt())
        .secondaryTextColor(0xFF556573.toInt()).accentColor(0xFFD9423A.toInt())
        .lineColor(0xFF8796A3.toInt()).fonts("sans-serif", "sans-serif")
        .strokeScale(1.05f).build()

    private fun proClassicTokens(): ClockThemeTokens = ClockThemeTokens.builder()
        .background(0xFF000000.toInt(), 0xFF000000.toInt())
        .surfaceColor(0xFF000000.toInt()).primaryTextColor(0xFFFFFFFF.toInt())
        .secondaryTextColor(0xD9FFFFFF.toInt()).accentColor(0xFFFFFFFF.toInt())
        .lineColor(0x66FFFFFF).fonts("sans-serif", "sans-serif").strokeScale(1f).build()

    private fun noirTokens(): ClockThemeTokens = ClockThemeTokens.builder()
        .background(0xFF111417.toInt(), 0xFF050607.toInt())
        .surfaceColor(0xFF15191C.toInt()).primaryTextColor(0xFFF0ECE2.toInt())
        .secondaryTextColor(0xFF8D969B.toInt()).accentColor(0xFFD7A247.toInt())
        .lineColor(0xFF424B50.toInt()).fonts("sans-serif-condensed", "monospace")
        .strokeScale(1.08f).build()

    private fun paperTokens(): ClockThemeTokens = ClockThemeTokens.builder()
        .background(0xFFF4F1E9.toInt(), 0xFFE2D9C9.toInt())
        .surfaceColor(0xFFFAF7F0.toInt()).primaryTextColor(0xFF24211D.toInt())
        .secondaryTextColor(0xFF696159.toInt()).accentColor(0xFFB54740.toInt())
        .lineColor(0xFFB5A88F.toInt()).fonts("serif", "sans-serif").strokeScale(1f).build()

    private fun orbitTokens(): ClockThemeTokens = ClockThemeTokens.builder()
        .background(0xFF10171A.toInt(), 0xFF050809.toInt())
        .surfaceColor(0xFF122126.toInt()).primaryTextColor(0xFFEAFBFF.toInt())
        .secondaryTextColor(0xFF8EABB2.toInt()).accentColor(0xFF2ED9C7.toInt())
        .lineColor(0xFF28535D.toInt()).fonts("sans-serif-light", "monospace")
        .strokeScale(1.1f).build()

    private fun digitalTokens(): ClockThemeTokens = ClockThemeTokens.builder()
        .background(0xFF071110.toInt(), 0xFF020505.toInt())
        .surfaceColor(0xFF0A1C1A.toInt()).primaryTextColor(0xFFA8F7CF.toInt())
        .secondaryTextColor(0xFF69A88E.toInt()).accentColor(0xFFFFC95C.toInt())
        .lineColor(0xFF245246.toInt()).fonts("monospace", "monospace")
        .strokeScale(1.08f).build()

    private fun typeTokens(): ClockThemeTokens = ClockThemeTokens.builder()
        .background(0xFFF1F0EB.toInt(), 0xFFDDE3E4.toInt())
        .surfaceColor(0xFF17191C.toInt()).primaryTextColor(0xFF181A1C.toInt())
        .secondaryTextColor(0xFF62686C.toInt()).accentColor(0xFFDF4B38.toInt())
        .lineColor(0xFFABB3B5.toInt()).fonts("sans-serif", "sans-serif")
        .strokeScale(1.08f).build()

    private fun dualBlocksTokens(): ClockThemeTokens = migratedTokens()

    private fun orbitMigratedTokens(): ClockThemeTokens = migratedTokens()

    private fun bubblesTokens(): ClockThemeTokens = migratedTokens()

    private fun blendTokens(): ClockThemeTokens = migratedTokens()

    private fun ribbonTokens(): ClockThemeTokens = migratedTokens()

    /** Palette sampled from the five reference compositions. */
    private fun migratedTokens(): ClockThemeTokens = ClockThemeTokens.builder()
        .background(0xFF154974.toInt(), 0xFF154974.toInt())
        .surfaceColor(0xFF9ECAFC.toInt()).primaryTextColor(0xFF003256.toInt())
        .secondaryTextColor(0xFFD0E4FF.toInt()).accentColor(0xFF8DBAE2.toInt())
        .lineColor(0xFF23557F.toInt()).fonts("sans-serif", "sans-serif")
        .strokeScale(1f).build()
}
