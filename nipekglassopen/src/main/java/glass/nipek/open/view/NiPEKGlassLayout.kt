package glass.nipek.open.view

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.RenderNode
import android.util.AttributeSet
import android.view.View
import android.view.ViewOutlineProvider
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import androidx.compose.ui.graphics.Color
import glass.nipek.open.NiPEKCornerRadiiPx
import glass.nipek.open.NiPEKGlassDefaults
import glass.nipek.open.NiPEKGlassScope
import glass.nipek.open.NiPEKGlassShaderEngine
import glass.nipek.open.NiPEKGlassSpec
import glass.nipek.open.R
import kotlin.math.min

/**
 * Android View container applying real-time NiPEK Glass optics (frost/flost diffusion,
 * refraction, depth bevel, chromatic dispersion, and directional specular lighting) over any
 * underlying backdrop View or root window content.
 *
 * All child Views inside [NiPEKGlassLayout] remain sharp and unblurred.
 */
open class NiPEKGlassLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    var spec: NiPEKGlassSpec = NiPEKGlassSpec.Default
        set(value) {
            field = value
            invalidate()
        }

    var frost: Float
        get() = spec.frost
        set(value) {
            spec = spec.copy(frost = value)
        }

    var flost: Float
        get() = spec.flost
        set(value) {
            spec = spec.copy(frost = value)
        }

    var weight: Float
        get() = spec.weight
        set(value) {
            spec = spec.copy(weight = value)
        }

    var cornerRadiusPx: Float = 16f * resources.displayMetrics.density
        set(value) {
            field = value.coerceAtLeast(0f)
            invalidateOutline()
            invalidate()
        }

    var pillShape: Boolean = false
        set(value) {
            field = value
            invalidateOutline()
            invalidate()
        }

    private var explicitBackdropView: View? = null
    private val backdropNode = RenderNode("NiPEKGlassBackdrop")
    private val shader = NiPEKGlassShaderEngine.createShader()
    private val selfLocation = IntArray(2)
    private val backdropLocation = IntArray(2)
    private var skipSelfForBackdropCapture = false
    private var lastRelX = Float.NaN
    private var lastRelY = Float.NaN

    private val preDrawListener = ViewTreeObserver.OnPreDrawListener {
        if (isShown && width > 0 && height > 0 && !skipSelfForBackdropCapture) {
            val targetBackdrop = explicitBackdropView ?: (parent as? View) ?: rootView
            if (targetBackdrop != null && targetBackdrop !== this) {
                getLocationInWindow(selfLocation)
                targetBackdrop.getLocationInWindow(backdropLocation)
                val relX = (selfLocation[0] - backdropLocation[0]).toFloat()
                val relY = (selfLocation[1] - backdropLocation[1]).toFloat()
                if (relX != lastRelX || relY != lastRelY || targetBackdrop.isDirty) {
                    invalidate()
                }
            }
        }
        true
    }

    private val scrollChangedListener = ViewTreeObserver.OnScrollChangedListener {
        if (isShown && width > 0 && height > 0 && !skipSelfForBackdropCapture) {
            invalidate()
        }
    }

    init {
        setWillNotDraw(false)
        clipToOutline = true

        if (attrs != null) {
            val ta = context.obtainStyledAttributes(attrs, R.styleable.NiPEKGlassLayout)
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
                spec = NiPEKGlassSpec(
                    lightAngle = angleVal,
                    lightIntensity = intensityVal,
                    refraction = refractionVal,
                    depth = depthVal,
                    dispersion = dispersionVal,
                    frost = frostVal,
                    splay = splayVal,
                    weight = weightVal,
                    tint = tintColor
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
     * Sets an explicit backdrop [View] behind this glass View. If null, captures the root decor View.
     */
    fun setBackdropView(backdropView: View?) {
        explicitBackdropView = backdropView
        invalidate()
    }

    /**
     * Updates optical properties using a DSL block.
     */
    fun updateSpec(block: NiPEKGlassScope.() -> Unit) {
        val scope = NiPEKGlassScope(initialSpec = spec).apply(block)
        spec = scope.toSpec()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnPreDrawListener(preDrawListener)
        viewTreeObserver.addOnScrollChangedListener(scrollChangedListener)
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnPreDrawListener(preDrawListener)
        viewTreeObserver.removeOnScrollChangedListener(scrollChangedListener)
        backdropNode.discardDisplayList()
        super.onDetachedFromWindow()
    }

    /**
     * Forces re-sampling of the underlying backdrop on the next frame (useful when driving custom
     * Canvas animations behind the glass).
     */
    fun invalidateGlass() {
        invalidate()
    }

    override fun draw(canvas: Canvas) {
        if (skipSelfForBackdropCapture) return
        super.draw(canvas)
    }

    override fun onDraw(canvas: Canvas) {
        if (!canvas.isHardwareAccelerated || width <= 1 || height <= 1) {
            super.onDraw(canvas)
            return
        }

        val targetBackdrop = explicitBackdropView ?: (parent as? View) ?: rootView
        if (targetBackdrop == null || targetBackdrop === this || skipSelfForBackdropCapture) {
            super.onDraw(canvas)
            return
        }

        val density = resources.displayMetrics.density
        val pad = NiPEKGlassShaderEngine.computePaddingPx(spec, density)
        val paddedW = (width + pad * 2).coerceAtLeast(4)
        val paddedH = (height + pad * 2).coerceAtLeast(4)

        getLocationInWindow(selfLocation)
        targetBackdrop.getLocationInWindow(backdropLocation)
        val relX = (selfLocation[0] - backdropLocation[0]).toFloat()
        val relY = (selfLocation[1] - backdropLocation[1]).toFloat()
        lastRelX = relX
        lastRelY = relY

        backdropNode.setPosition(0, 0, paddedW, paddedH)
        val recordingCanvas = backdropNode.beginRecording(paddedW, paddedH)
        skipSelfForBackdropCapture = true
        try {
            recordingCanvas.translate(pad - relX, pad - relY)
            targetBackdrop.draw(recordingCanvas)
        } finally {
            skipSelfForBackdropCapture = false
            backdropNode.endRecording()
        }

        val isDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val r = resolvedRadiusPx(width.toFloat(), height.toFloat())
        val cornerRadii = NiPEKCornerRadiiPx(r, r, r, r)

        val renderEffect = NiPEKGlassShaderEngine.buildRenderEffect(
            shader = shader,
            spec = spec,
            originX = pad.toFloat(),
            originY = pad.toFloat(),
            widthPx = width.toFloat(),
            heightPx = height.toFloat(),
            layerWidthPx = paddedW.toFloat(),
            layerHeightPx = paddedH.toFloat(),
            cornerRadii = cornerRadii,
            density = density,
            isSystemDark = isDark
        )
        backdropNode.setRenderEffect(renderEffect)

        canvas.save()
        canvas.translate(-pad.toFloat(), -pad.toFloat())
        canvas.drawRenderNode(backdropNode)
        canvas.restore()

        super.onDraw(canvas)
    }

    private fun resolvedRadiusPx(w: Float, h: Float): Float {
        val maxR = (min(w, h) * 0.5f).coerceAtLeast(0f)
        return if (pillShape) maxR else cornerRadiusPx.coerceIn(0f, maxR)
    }
}
