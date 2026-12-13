package glass.nipek.open

import android.content.res.Configuration
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.ObserverModifierNode
import androidx.compose.ui.node.observeReads
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.node.requireView
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Applies NiPEK Glass optics (background frost diffusion, refraction, depth bevel, chromatic
 * dispersion, directional specular lighting, and splay) to any Composable.
 *
 * Foreground content drawn inside the Composable remains completely sharp and unblurred per the
 * NiPEK Design System guidelines.
 */
@Stable
fun Modifier.nipekGlass(
    spec: NiPEKGlassSpec,
    state: NiPEKGlassState? = null,
    shape: Shape = NiPEKGlassDefaults.DefaultShape,
    height: Dp = Dp.Unspecified,
    width: Dp = Dp.Unspecified
): Modifier = nipekGlassMaterial(
    explicitState = state,
    explicitSpec = spec,
    shape = shape,
    height = height,
    width = width
)

/**
 * Applies NiPEK Glass with direct parameter overrides for concise, single-call customization.
 * For base color, use [NiPEKGlassSpec.baseColor] or [NiPEKGlassScope.baseColor].
 * [tint] and [contrastMode] are legacy material arguments.
 */
@Stable
fun Modifier.nipekGlass(
    height: Dp = Dp.Unspecified,
    width: Dp = Dp.Unspecified,
    weight: Float = NiPEKGlassDefaults.WEIGHT,
    frost: Float = NiPEKGlassDefaults.FROST,
    shape: Shape = NiPEKGlassDefaults.DefaultShape,
    state: NiPEKGlassState? = null,
    refraction: Float = NiPEKGlassDefaults.REFRACTION,
    depth: Float = NiPEKGlassDefaults.DEPTH,
    dispersion: Float = NiPEKGlassDefaults.DISPERSION,
    lightAngle: Float = NiPEKGlassDefaults.LIGHT_ANGLE,
    lightIntensity: Float = NiPEKGlassDefaults.LIGHT_INTENSITY,
    splay: Float = NiPEKGlassDefaults.SPLAY,
    tint: Color = Color.Unspecified,
    contrastMode: NiPEKGlassContrast = NiPEKGlassContrast.Auto
): Modifier = nipekGlassMaterial(
    explicitState = state,
    explicitSpec = NiPEKGlassSpec(
        lightAngle = lightAngle,
        lightIntensity = lightIntensity,
        refraction = refraction,
        depth = depth,
        dispersion = dispersion,
        frost = frost,
        splay = splay,
        weight = weight,
        tint = tint,
        contrastMode = contrastMode
    ),
    shape = shape,
    height = height,
    width = width
)

/**
 * Applies NiPEK Glass using a Kotlin DSL builder block.
 */
fun Modifier.nipekGlass(
    state: NiPEKGlassState? = null,
    block: NiPEKGlassScope.() -> Unit
): Modifier {
    val scope = NiPEKGlassScope().apply(block)
    return nipekGlassMaterial(
        explicitState = state,
        explicitSpec = scope.toSpec(),
        shape = scope.shape,
        height = scope.height,
        width = scope.width
    )
}

/**
 * Applies the current [LocalNiPEKGlassSpec], with optional local overrides.
 * A source is inherited from the nearest provider when [state] is omitted.
 */
@Composable
fun Modifier.nipekGlassFromProvider(
    state: NiPEKGlassState? = null,
    block: NiPEKGlassScope.() -> Unit = {}
): Modifier {
    val scope = NiPEKGlassScope(initialSpec = LocalNiPEKGlassSpec.current).apply(block)
    return nipekGlass(scope.toSpec(), state, scope.shape, scope.height, scope.width)
}

internal fun Modifier.nipekGlassMaterial(
    explicitState: NiPEKGlassState?,
    explicitSpec: NiPEKGlassSpec,
    shape: Shape,
    height: Dp,
    width: Dp,
    animatedSpec: State<NiPEKGlassSpec>? = null,
    contentColor: Color = Color.Unspecified,
    automaticForeground: Color = Color.Unspecified
): Modifier {
    var sized: Modifier = this
    if (width != Dp.Unspecified) sized = sized.width(width)
    if (height != Dp.Unspecified) sized = sized.height(height)
    return sized
        .clip(shape)
        .then(NiPEKGlassElement(explicitState, explicitSpec, shape, animatedSpec, contentColor, automaticForeground))
}

private data class NiPEKGlassElement(
    val explicitState: NiPEKGlassState?,
    val spec: NiPEKGlassSpec,
    val shape: Shape,
    val animatedSpec: State<NiPEKGlassSpec>?,
    val contentColor: Color,
    val automaticForeground: Color
) : ModifierNodeElement<NiPEKGlassNode>() {
    override fun create(): NiPEKGlassNode = NiPEKGlassNode(explicitState, spec, shape, animatedSpec, contentColor, automaticForeground)

    override fun update(node: NiPEKGlassNode) {
        node.updateParams(explicitState, spec, shape, animatedSpec, contentColor, automaticForeground)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "nipekGlass"
        properties["spec"] = spec
        properties["shape"] = shape
    }
}

private class NiPEKGlassNode(
    private var explicitState: NiPEKGlassState?,
    spec: NiPEKGlassSpec,
    private var shape: Shape,
    private var animatedSpec: State<NiPEKGlassSpec>?,
    private var contentColor: Color,
    private var automaticForeground: Color
) : Modifier.Node(),
    DrawModifierNode,
    GlobalPositionAwareModifierNode,
    CompositionLocalConsumerModifierNode,
    ObserverModifierNode {

    private var spec = spec.forRendering()
    private var elementLayer: GraphicsLayer? = null
    private var glassLayer: NiPEKGlassLayer? = null
    private val geometryReader = GlassGeometryReader()
    private var geometry: GlassGeometry? = null
    private var highContrast = false
    private var stopObservingAccessibility: (() -> Unit)? = null

    private var cachedShapeSize = Size.Unspecified
    private var cachedLayoutDir: LayoutDirection? = null
    private var cachedDensity = Float.NaN
    private var cachedFontScale = Float.NaN
    private var cachedRadii = NiPEKCornerRadiiPx.Zero

    private var fallbackPath: Path? = null
    private var cachedOutline: Outline? = null
    private var fallbackStyle: FallbackStyle? = null

    fun updateParams(
        newState: NiPEKGlassState?,
        newSpec: NiPEKGlassSpec,
        newShape: Shape,
        newAnimatedSpec: State<NiPEKGlassSpec>?,
        newContentColor: Color,
        newAutomaticForeground: Color
    ) {
        if (shape != newShape) {
            cachedShapeSize = Size.Unspecified
        }
        explicitState = newState
        spec = newSpec.forRendering()
        animatedSpec = newAnimatedSpec
        shape = newShape
        contentColor = newContentColor
        automaticForeground = newAutomaticForeground
    }

    override fun onAttach() {
        stopObservingAccessibility = NiPEKGlassAccessibility.observe(requireView().context) {
            if (highContrast != it.highContrast) {
                highContrast = it.highContrast
                invalidateDraw()
            }
        }
    }

    override fun onDetach() {
        stopObservingAccessibility?.invoke()
        stopObservingAccessibility = null
        elementLayer?.let { requireGraphicsContext().releaseGraphicsLayer(it) }
        elementLayer = null
        glassLayer = null
        geometry = null
        cachedShapeSize = Size.Unspecified
        cachedOutline = null
        fallbackPath = null
        fallbackStyle = null
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        val next = geometryReader.read(coordinates, requireView().windowToken, geometry)
        if (next !== geometry) {
            geometry = next
            invalidateDraw()
        }
    }

    override fun onObservedReadsChanged() {
        cachedShapeSize = Size.Unspecified
        invalidateDraw()
    }

    override fun ContentDrawScope.draw() {
        if (size.width <= 0f || size.height <= 0f) {
            drawContent()
            return
        }

        if (highContrast) {
            glassLayer?.clearSource(this)
            drawRect(contrastSurfaceColor(contentColor))
            drawContent()
            return
        }

        val config = currentValueOf(LocalConfiguration)
        val isDark = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val glassState = explicitState ?: currentValueOf(LocalNiPEKGlassState)
        if (cachedShapeSize != size || cachedLayoutDir != layoutDirection ||
            cachedDensity != density || cachedFontScale != fontScale
        ) {
            observeReads {
                val outline = shape.createOutline(size, layoutDirection, this)
                cachedOutline = outline
                cachedRadii = NiPEKCornerRadiiPx.fromOutline(outline, size)
            }
            cachedShapeSize = size
            cachedLayoutDir = layoutDirection
            cachedDensity = density
            cachedFontScale = fontScale
            fallbackPath = null
            fallbackStyle = null
        }

        val drawSpec = animatedSpec?.value ?: spec
        val source = glassState?.sourceGeometry
        val surface = geometry
        val contrastForeground = automaticForeground.takeIf {
            NiPEKGlassShaderEngine.allowsAutomaticContrast(drawSpec)
        } ?: Color.Unspecified
        val drawn = if (glassState != null && source != null && surface != null &&
            !glassState.isRecordingSource && source.window == surface.window &&
            drawContext.canvas.nativeCanvas.isHardwareAccelerated
        ) {
            val layer = glassLayer ?: NiPEKGlassLayer(requireGraphicsContext().createGraphicsLayer().also {
                elementLayer = it
            }).also { glassLayer = it }
            val pad = layer.update(this, glassState, source, surface, drawSpec, cachedRadii, isDark, contrastForeground)
            if (pad != null) layer.draw(this, pad)
            pad != null
        } else false

        if (!drawn) {
            glassLayer?.clearSource(this)
            if (contrastForeground == Color.Unspecified) drawStandaloneGlassFallback(drawSpec, isDark)
            else {
                drawRect(contrastSurfaceColor(contrastForeground))
                drawOutlineRim(drawSpec, isDark)
            }
        } else if (cachedRadii.usesPath) {
            drawOutlineRim(drawSpec, isDark)
        }

        // Foreground content is always drawn unblurred and crisp above the optical glass surface.
        drawContent()
    }

    private fun ContentDrawScope.fallbackStyle(spec: NiPEKGlassSpec, isDark: Boolean): FallbackStyle =
        fallbackStyle?.takeIf { it.isDark == isDark && it.spec == spec }
            ?: createFallbackStyle(spec, isDark).also { fallbackStyle = it }

    private fun ContentDrawScope.drawStandaloneGlassFallback(spec: NiPEKGlassSpec, isDark: Boolean) {
        drawRect(brush = fallbackStyle(spec, isDark).fill)
        drawOutlineRim(spec, isDark)
    }

    private fun ContentDrawScope.drawOutlineRim(spec: NiPEKGlassSpec, isDark: Boolean) {
        val path = fallbackPath ?: when (val outline = checkNotNull(cachedOutline)) {
            is Outline.Rectangle -> Path().apply { addRect(outline.rect) }
            is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
            is Outline.Generic -> outline.path
        }.also { fallbackPath = it }
        val style = fallbackStyle(spec, isDark)
        drawPath(path = path, brush = style.border, style = style.stroke)
    }

    private fun ContentDrawScope.createFallbackStyle(spec: NiPEKGlassSpec, isDark: Boolean): FallbackStyle {
        val baseAlpha = NiPEKGlassShaderEngine.resolveTintAlpha(spec, isDark)
        val baseTint = NiPEKGlassShaderEngine.resolveBaseTintColor(spec, isDark)
        val tintStrength = (spec.baseColor as? NiPEKGlassBaseColor.Tinted)?.color?.alpha ?: 1f
        val rad = (spec.lightAngle % 360f) * (PI.toFloat() / 180f)
        val intensity = (spec.lightIntensity / 100f).coerceIn(0f, 2f)

        val center = Offset(size.width * 0.5f, size.height * 0.5f)
        val span = maxOf(size.width, size.height) * 0.55f
        val lightOffset = Offset(sin(rad) * span, -cos(rad) * span)
        val start = center + lightOffset
        val end = center - lightOffset
        val fill = Brush.linearGradient(
            colors = listOf(
                baseTint.copy(alpha = (baseAlpha + 0.10f * intensity * tintStrength).coerceIn(0f, 0.7f)),
                baseTint.copy(alpha = (baseAlpha * 0.7f).coerceIn(0f, 0.55f)),
                baseTint.copy(alpha = (baseAlpha + 0.04f * intensity * tintStrength).coerceIn(0f, 0.65f))
            ),
            start = start,
            end = end
        )
        val border = Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = (0.55f * intensity).coerceIn(0f, 0.85f)),
                Color.White.copy(alpha = (0.10f * intensity).coerceIn(0f, 0.35f)),
                Color.White.copy(alpha = (0.34f * intensity).coerceIn(0f, 0.65f))
            ),
            start = start,
            end = end
        )
        val stroke = Stroke(width = (1.25f * spec.weight.coerceIn(0.4f, 2.2f)) * density)
        return FallbackStyle(spec, isDark, fill, border, stroke)
    }

    private data class FallbackStyle(
        val spec: NiPEKGlassSpec,
        val isDark: Boolean,
        val fill: Brush,
        val border: Brush,
        val stroke: Stroke
    )
}
