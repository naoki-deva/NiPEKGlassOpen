package glass.nipek.open.view

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.RenderNode
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.withClip
import androidx.core.graphics.withTranslation
import androidx.core.view.isVisible
import glass.nipek.open.NiPEKCornerRadiiPx
import glass.nipek.open.NiPEKGlassAccessibility
import glass.nipek.open.NiPEKGlassBaseColor
import glass.nipek.open.NiPEKGlassDefaults
import glass.nipek.open.NiPEKGlassRenderCache
import glass.nipek.open.NiPEKGlassScope
import glass.nipek.open.NiPEKGlassShaderEngine
import glass.nipek.open.NiPEKGlassSpec
import glass.nipek.open.R
import glass.nipek.open.contrastSurfaceColor
import glass.nipek.open.forRendering
import glass.nipek.open.traceGlass
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.min

/**
 * Android View container applying real-time NiPEK Glass optics (frost/flost diffusion,
 * refraction, depth bevel, chromatic dispersion, and directional specular lighting) over any
 * underlying backdrop View or root window content.
 *
 * Uses [NiPEKGlassRenderCache] and reuses the backdrop recording while its source and sampling
 * geometry remain unchanged.
 */
open class NiPEKGlassLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    private var normalizedSpec = NiPEKGlassSpec.Default

    var spec: NiPEKGlassSpec = NiPEKGlassSpec.Default
        set(value) {
            if (field != value) {
                field = value
                normalizedSpec = value.forRendering()
                invalidate()
            }
        }

    internal open val renderingSpec: NiPEKGlassSpec
        get() = normalizedSpec

    var frost: Float
        get() = spec.frost
        set(value) {
            if (spec.frost != value) spec = spec.copy(frost = value)
        }

    var flost: Float
        get() = spec.flost
        set(value) {
            if (spec.frost != value) spec = spec.copy(frost = value)
        }

    var weight: Float
        get() = spec.weight
        set(value) {
            if (spec.weight != value) spec = spec.copy(weight = value)
        }

    var cornerRadiusPx: Float = 16f * resources.displayMetrics.density
        set(value) {
            val clamped = if (value.isFinite()) value.coerceAtLeast(0f) else 0f
            if (field != clamped) {
                field = clamped
                invalidateOutline()
                invalidate()
            }
        }

    var pillShape: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidateOutline()
                invalidate()
            }
        }

    private var explicitBackdropView: View? = null
    private val backdropNode = RenderNode("NiPEKGlassBackdrop")
    private val renderCache = NiPEKGlassRenderCache()
    private val backdropToGlass = Matrix()
    private val recordedTransform = Matrix()
    private var lastBackdrop: View? = null
    private var lastBackdropWidth = -1
    private var lastBackdropHeight = -1
    private var lastPaddedW = -1
    private var lastPaddedH = -1
    private var cornerRadii = NiPEKCornerRadiiPx.Zero
    private var backdropDirty = true
    private var lastAppliedEffect: android.graphics.RenderEffect? = null
    private var highContrast = false
    private var stopObservingAccessibility: (() -> Unit)? = null
    private val contrastPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fallbackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var fallbackKey: FallbackKey? = null
    private var fallbackFill: Shader? = null
    private var fallbackRim: Shader? = null

    private data class FallbackKey(val spec: NiPEKGlassSpec, val dark: Boolean, val w: Int, val h: Int)

    private val isDark: Boolean
        get() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    private val preDrawListener = ViewTreeObserver.OnPreDrawListener {
        if (!highContrast && canObserveBackdrop()) {
            val targetBackdrop = resolveBackdropView()
            if (targetBackdrop != null) {
                if (targetBackdrop.isDirty || backdropChanged(targetBackdrop) ||
                    updateBackdropTransform(targetBackdrop) != recordedTransform
                ) {
                    backdropDirty = true
                    if (!isDirty) invalidate()
                }
            } else if (lastBackdrop != null) {
                clearBackdrop()
                invalidate()
            }
        }
        true
    }

    private val scrollChangedListener = ViewTreeObserver.OnScrollChangedListener {
        if (!highContrast && canObserveBackdrop()) invalidateGlass()
    }

    init {
        setWillNotDraw(false)
        clipToOutline = true

        if (attrs != null || defStyleAttr != 0) {
            val ta = context.obtainStyledAttributes(attrs, R.styleable.NiPEKGlassLayout, defStyleAttr, 0)
            try {
                val frostVal = ta.getFloat(R.styleable.NiPEKGlassLayout_nipekFrost, NiPEKGlassDefaults.FROST)
                val weightVal = ta.getFloat(R.styleable.NiPEKGlassLayout_nipekWeight, NiPEKGlassDefaults.WEIGHT)
                val refractionVal = ta.getFloat(R.styleable.NiPEKGlassLayout_nipekRefraction, NiPEKGlassDefaults.REFRACTION)
                val depthVal = ta.getFloat(R.styleable.NiPEKGlassLayout_nipekDepth, NiPEKGlassDefaults.DEPTH)
                val dispersionVal = ta.getFloat(R.styleable.NiPEKGlassLayout_nipekDispersion, NiPEKGlassDefaults.DISPERSION)
                val angleVal = ta.getFloat(R.styleable.NiPEKGlassLayout_nipekLightAngle, NiPEKGlassDefaults.LIGHT_ANGLE)
                val intensityVal = ta.getFloat(R.styleable.NiPEKGlassLayout_nipekLightIntensity, NiPEKGlassDefaults.LIGHT_INTENSITY)
                val splayVal = ta.getFloat(R.styleable.NiPEKGlassLayout_nipekSplay, NiPEKGlassDefaults.SPLAY)
                cornerRadiusPx = ta.getDimension(
                    R.styleable.NiPEKGlassLayout_nipekCornerRadius,
                    16f * resources.displayMetrics.density
                )
                pillShape = ta.getBoolean(R.styleable.NiPEKGlassLayout_nipekPillShape, false)
                val tintColor = if (ta.hasValue(R.styleable.NiPEKGlassLayout_nipekTintColor)) {
                    Color(ta.getColor(R.styleable.NiPEKGlassLayout_nipekTintColor, 0))
                } else {
                    Color.Unspecified
                }
                val baseColorIndex = R.styleable.NiPEKGlassLayout_nipekBaseColor
                val baseColor = when (ta.getType(baseColorIndex)) {
                    TypedValue.TYPE_NULL -> null
                    TypedValue.TYPE_INT_DEC -> NiPEKGlassBaseColor.System
                    else -> NiPEKGlassBaseColor.Tinted(Color(ta.getColor(baseColorIndex, 0)))
                }
                spec = NiPEKGlassSpec(
                    lightAngle = angleVal,
                    lightIntensity = intensityVal,
                    refraction = refractionVal,
                    depth = depthVal,
                    dispersion = dispersionVal,
                    frost = frostVal,
                    splay = splayVal,
                    weight = weightVal,
                    tint = tintColor,
                    baseColor = baseColor
                )
            } finally {
                ta.recycle()
            }
        }

        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                val r = resolvedRadiusPx(view.width.toFloat(), view.height.toFloat())
                outline.setRoundRect(0, 0, view.width, view.height, r)
            }
        }
    }

    /**
     * Sets an explicit backdrop [View] in the same window. With no available explicit backdrop,
     * samples the parent's background and non-glass siblings drawn behind this view.
     */
    fun setBackdropView(backdropView: View?) {
        if (explicitBackdropView === backdropView) return
        explicitBackdropView = backdropView
        clearBackdrop()
        invalidate()
    }

    /**
     * Updates optical properties using a DSL block.
     */
    fun updateSpec(block: NiPEKGlassScope.() -> Unit) {
        val scope = NiPEKGlassScope(initialSpec = spec).apply(block)
        spec = scope.toSpec()
    }

    /**
     * Forces re-sampling of the underlying backdrop on the next frame (useful when driving custom
     * Canvas animations behind the glass).
     */
    fun invalidateGlass() {
        backdropDirty = true
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        stopObservingAccessibility = NiPEKGlassAccessibility.observe(context) {
            if (highContrast != it.highContrast) {
                highContrast = it.highContrast
                clearBackdrop()
                invalidate()
            }
        }
        backdropDirty = true
        viewTreeObserver.addOnPreDrawListener(preDrawListener)
        viewTreeObserver.addOnScrollChangedListener(scrollChangedListener)
    }

    override fun onDetachedFromWindow() {
        stopObservingAccessibility?.invoke()
        stopObservingAccessibility = null
        viewTreeObserver.removeOnPreDrawListener(preDrawListener)
        viewTreeObserver.removeOnScrollChangedListener(scrollChangedListener)
        clearBackdrop()
        backdropNode.setRenderEffect(null)
        lastAppliedEffect = null
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        backdropDirty = true
    }

    override fun onDraw(canvas: Canvas) {
        if (width > 0 && height > 0 && !capturingBackdrop) {
            val drawSpec = renderingSpec
            val foreground = if (this is NiPEKGlassButtonView &&
                NiPEKGlassShaderEngine.allowsAutomaticContrast(drawSpec)
            ) findLabelColor(this)?.takeIf { it.alpha == 1f } ?: Color.Unspecified else Color.Unspecified
            val backdrop = if (canvas.isHardwareAccelerated && !highContrast) resolveBackdropView() else null
            when {
                highContrast -> drawContrastSurface(canvas)
                backdrop != null && drawGlass(canvas, backdrop, drawSpec, foreground) -> Unit
                foreground != Color.Unspecified -> drawContrastSurface(canvas)
                else -> drawFallback(canvas, drawSpec)
            }
            if (!highContrast && isFocused && isEnabled && isClickable) {
                val w = width.toFloat()
                val h = height.toFloat()
                val inset = resources.displayMetrics.density.coerceAtMost(min(w, h) / 4f)
                val radius = (resolvedRadiusPx(w, h) - inset).coerceAtLeast(0f)
                contrastPaint.style = Paint.Style.STROKE
                contrastPaint.strokeWidth = inset * 2f
                contrastPaint.color = (foreground.takeUnless { it == Color.Unspecified }
                    ?: if (isDark) Color.White else Color.Black).toArgb()
                canvas.drawRoundRect(inset, inset, w - inset, h - inset, radius, radius, contrastPaint)
                contrastPaint.style = Paint.Style.FILL
            }
        }
        super.onDraw(canvas)
    }

    override fun drawableStateChanged() {
        super.drawableStateChanged()
        if (highContrast && isClickable) invalidate()
    }

    private fun drawContrastSurface(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val radius = resolvedRadiusPx(w, h)
        val textColor = findLabelColor(this) ?: Color.Unspecified
        val surface = contrastSurfaceColor(textColor)
        if (isClickable && isEnabled) {
            val rim = if (isPressed || isFocused) 3f else 1f
            val inset = rim * resources.displayMetrics.density
            contrastPaint.color = if (surface == Color.Black) Color.White.toArgb() else Color.Black.toArgb()
            canvas.drawRoundRect(0f, 0f, w, h, radius, radius, contrastPaint)
            val innerRadius = (radius - inset).coerceAtLeast(0f)
            contrastPaint.color = surface.toArgb()
            canvas.drawRoundRect(inset, inset, w - inset, h - inset, innerRadius, innerRadius, contrastPaint)
        } else {
            contrastPaint.color = surface.toArgb()
            canvas.drawRoundRect(0f, 0f, w, h, radius, radius, contrastPaint)
        }
    }

    private fun findLabelColor(parent: ViewGroup): Color? {
        for (index in 0 until parent.childCount) {
            val child = parent.getChildAt(index)
            if (!child.isVisible) continue
            when (child) {
                is TextView -> if (child.text.isNotEmpty()) return Color(child.currentTextColor)
                is NiPEKGlassLayout -> continue
                is ViewGroup -> findLabelColor(child)?.let { return it }
            }
        }
        return null
    }

    private fun drawFallback(canvas: Canvas, spec: NiPEKGlassSpec) {
        val key = FallbackKey(spec, isDark, width, height)
        val w = width.toFloat()
        val h = height.toFloat()
        if (fallbackKey != key) {
            val tint = NiPEKGlassShaderEngine.resolveBaseTintColor(spec, key.dark)
            val alpha = NiPEKGlassShaderEngine.resolveTintAlpha(spec, key.dark)
            val strength = (spec.baseColor as? NiPEKGlassBaseColor.Tinted)?.color?.alpha ?: 1f
            val light = (spec.lightIntensity / 100f).coerceIn(0f, 2f)
            val direction = (spec.lightAngle % 360f) * (Math.PI.toFloat() / 180f)
            val span = maxOf(w, h) * 0.55f
            val x = sin(direction) * span
            val y = -cos(direction) * span
            fun gradient(colors: IntArray): Shader = LinearGradient(
                w / 2 + x, h / 2 + y, w / 2 - x, h / 2 - y, colors, null, Shader.TileMode.CLAMP
            )
            fallbackFill = gradient(intArrayOf(
                tint.copy(alpha = (alpha + 0.10f * light * strength).coerceIn(0f, 0.7f)).toArgb(),
                tint.copy(alpha = (alpha * 0.7f).coerceIn(0f, 0.55f)).toArgb(),
                tint.copy(alpha = (alpha + 0.04f * light * strength).coerceIn(0f, 0.65f)).toArgb()
            ))
            fallbackRim = gradient(intArrayOf(
                Color.White.copy(alpha = (0.55f * light).coerceIn(0f, 0.85f)).toArgb(),
                Color.White.copy(alpha = (0.10f * light).coerceIn(0f, 0.35f)).toArgb(),
                Color.White.copy(alpha = (0.34f * light).coerceIn(0f, 0.65f)).toArgb()
            ))
            fallbackKey = key
        }
        val radius = resolvedRadiusPx(w, h)
        fallbackPaint.style = Paint.Style.FILL
        fallbackPaint.shader = fallbackFill
        canvas.drawRoundRect(0f, 0f, w, h, radius, radius, fallbackPaint)
        fallbackPaint.style = Paint.Style.STROKE
        fallbackPaint.strokeWidth = 1.25f * spec.weight.coerceIn(0.4f, 2.2f) * resources.displayMetrics.density
        fallbackPaint.shader = fallbackRim
        canvas.drawRoundRect(0f, 0f, w, h, radius, radius, fallbackPaint)
    }

    private fun drawGlass(
        canvas: Canvas, targetBackdrop: View, spec: NiPEKGlassSpec, foreground: Color
    ): Boolean {
        val density = resources.displayMetrics.density
        val pad = NiPEKGlassShaderEngine.computePaddingPx(spec, density)
        val paddedW = (width + pad * 2).coerceAtLeast(4)
        val paddedH = (height + pad * 2).coerceAtLeast(4)

        updateBackdropTransform(targetBackdrop)

        val needsRecord = backdropDirty || backdropChanged(targetBackdrop) ||
            !backdropNode.hasDisplayList() ||
            backdropToGlass != recordedTransform ||
            paddedW != lastPaddedW ||
            paddedH != lastPaddedH

        if (needsRecord) {
            traceGlass("NiPEKGlass.recordViewSource") {
                backdropNode.setPosition(0, 0, paddedW, paddedH)
                val recordingCanvas = backdropNode.beginRecording(paddedW, paddedH)
                capturingBackdrop = true
                try {
                    recordingCanvas.translate(pad.toFloat(), pad.toFloat())
                    recordingCanvas.concat(backdropToGlass)
                    drawBackdrop(recordingCanvas, targetBackdrop, this)
                } finally {
                    capturingBackdrop = false
                    backdropNode.endRecording()
                }
            }
            lastBackdrop = targetBackdrop
            lastBackdropWidth = targetBackdrop.width
            lastBackdropHeight = targetBackdrop.height
            recordedTransform.set(backdropToGlass)
            lastPaddedW = paddedW
            lastPaddedH = paddedH
            backdropDirty = false
        }

        val r = resolvedRadiusPx(width.toFloat(), height.toFloat())
        if (cornerRadii.topRight != r) cornerRadii = NiPEKCornerRadiiPx(r, r, r, r)

        val renderEffect = renderCache.getOrBuildPlatformEffect(
            spec = spec,
            originX = pad.toFloat(),
            originY = pad.toFloat(),
            widthPx = width.toFloat(),
            heightPx = height.toFloat(),
            layerWidthPx = paddedW.toFloat(),
            layerHeightPx = paddedH.toFloat(),
            cornerRadii = cornerRadii,
            density = density,
            isSystemDark = isDark,
            automaticForeground = foreground
        ) ?: return false
        if (lastAppliedEffect !== renderEffect) {
            backdropNode.setRenderEffect(renderEffect)
            lastAppliedEffect = renderEffect
        }

        canvas.withTranslation(-pad.toFloat(), -pad.toFloat()) {
            drawRenderNode(backdropNode)
        }
        return true
    }

    private fun resolveBackdropView(): View? {
        val target = explicitBackdropView
        if (target != null && target !== this && target.isShown && target.isAttachedToWindow && target.windowToken == windowToken &&
            target.width > 0 && target.height > 0 && target.childOnPathTo(this) == null
        ) {
            return target
        }
        return (parent as? View)?.takeIf { it.width > 0 && it.height > 0 }
    }

    private fun updateBackdropTransform(target: View): Matrix {
        backdropToGlass.reset()
        target.transformMatrixToGlobal(backdropToGlass)
        transformMatrixToLocal(backdropToGlass)
        return backdropToGlass
    }

    private fun backdropChanged(target: View): Boolean =
        lastBackdrop !== target || lastBackdropWidth != target.width || lastBackdropHeight != target.height

    private fun canObserveBackdrop(): Boolean {
        if (!isHardwareAccelerated || width <= 0 || height <= 0) return false
        var view: View? = this
        while (view != null) {
            if (!view.isVisible || view.layerType == LAYER_TYPE_SOFTWARE) return false
            view = view.parent as? View
        }
        return true
    }

    private fun clearBackdrop() {
        lastBackdrop = null
        backdropDirty = true
        backdropNode.discardDisplayList()
    }

    private fun resolvedRadiusPx(w: Float, h: Float): Float {
        val maxR = (min(w, h) * 0.5f).coerceAtLeast(0f)
        return if (pillShape) maxR else cornerRadiusPx.coerceIn(0f, maxR)
    }

    private companion object {
        // Capture runs synchronously on the UI thread. A glass view in another capture skips optics.
        var capturingBackdrop = false

        fun View.childOnPathTo(ancestor: View): View? {
            var child = this
            while (child.parent is View) {
                val parent = child.parent as View
                if (parent === ancestor) return child
                child = parent
            }
            return null
        }

        fun drawBackdrop(canvas: Canvas, view: View, glass: View?) = canvas.withClip(0, 0, view.width, view.height) {
            val branch = glass?.childOnPathTo(view)
            if (view is ViewGroup && branch != null) {
                // Drawing the ancestor's full display list can include the glass being recorded.
                view.background?.draw(canvas)
                drawSiblingsBehind(canvas, view, branch)
                if (branch !== glass) drawChild(canvas, view, branch, glass)
            } else {
                canvas.translate(-view.scrollX.toFloat(), -view.scrollY.toFloat())
                view.draw(canvas)
            }
        }

        fun drawSiblingsBehind(canvas: Canvas, parent: ViewGroup, branch: View) {
            // The usual flat hierarchy already has drawing order and needs no sorted list.
            val elevated = (0 until parent.childCount).any { parent.getChildAt(it).z != 0f }
            val ordered = if (elevated) {
                List(parent.childCount) { parent.getChildAt(parent.getChildDrawingOrder(it)) }.sortedBy(View::getZ)
            } else null
            for (position in 0 until parent.childCount) {
                val child = ordered?.get(position) ?: parent.getChildAt(parent.getChildDrawingOrder(position))
                if (child === branch) break
                if (child.isVisible && child !is NiPEKGlassLayout) drawChild(canvas, parent, child, glass = null)
            }
        }

        fun drawChild(canvas: Canvas, parent: ViewGroup, child: View, glass: View?) {
            if (child.alpha <= 0f) return
            canvas.withTranslation((child.left - parent.scrollX).toFloat(), (child.top - parent.scrollY).toFloat()) {
                concat(child.matrix)
                if (quickReject(0f, 0f, child.width.toFloat(), child.height.toFloat())) return@withTranslation
                if (child.alpha < 1f) {
                    saveLayerAlpha(0f, 0f, child.width.toFloat(), child.height.toFloat(), (child.alpha * 255).toInt())
                }
                drawBackdrop(this, child, glass)
            }
        }
    }
}
