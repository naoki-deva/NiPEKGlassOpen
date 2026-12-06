package glass.nipek.open

import android.content.res.Configuration
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.PI
import kotlin.math.ceil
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
): Modifier = applyNiPEKGlassInternal(
    explicitState = state,
    explicitSpec = spec,
    shape = shape,
    height = height,
    width = width
)

/**
 * Applies NiPEK Glass with direct parameter overrides for concise, single-call customization.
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
): Modifier = applyNiPEKGlassInternal(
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
    return applyNiPEKGlassInternal(
        explicitState = state,
        explicitSpec = scope.toSpec(),
        shape = scope.shape,
        height = scope.height,
        width = scope.width
    )
}

private fun Modifier.applyNiPEKGlassInternal(
    explicitState: NiPEKGlassState?,
    explicitSpec: NiPEKGlassSpec,
    shape: Shape,
    height: Dp,
    width: Dp
): Modifier {
    var sized: Modifier = this
    if (width != Dp.Unspecified) sized = sized.width(width)
    if (height != Dp.Unspecified) sized = sized.height(height)
    return sized
        .clip(shape)
        .then(NiPEKGlassElement(explicitState, explicitSpec, shape))
}

private data class NiPEKGlassElement(
    val explicitState: NiPEKGlassState?,
    val spec: NiPEKGlassSpec,
    val shape: Shape
) : ModifierNodeElement<NiPEKGlassNode>() {
    override fun create(): NiPEKGlassNode = NiPEKGlassNode(explicitState, spec, shape)

    override fun update(node: NiPEKGlassNode) {
        node.updateParams(explicitState, spec, shape)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "nipekGlass"
        properties["spec"] = spec
        properties["shape"] = shape
    }
}

private class NiPEKGlassNode(
    private var explicitState: NiPEKGlassState?,
    private var spec: NiPEKGlassSpec,
    private var shape: Shape
) : Modifier.Node(),
    DrawModifierNode,
    GlobalPositionAwareModifierNode,
    CompositionLocalConsumerModifierNode {

    private var elementLayer: GraphicsLayer? = null
    private val renderCache = NiPEKGlassRenderCache()

    private var elementPosInWindow = Offset.Zero
    private var lastRecordedTicket = -1L
    private var lastRelX = Float.NaN
    private var lastRelY = Float.NaN
    private var lastRecordedSize = Size.Unspecified
    private var lastRecordedPad = -1

    private var cachedShapeSize = Size.Unspecified
    private var cachedLayoutDir: LayoutDirection? = null
    private var cachedDensity = Float.NaN
    private var cachedRadii = NiPEKCornerRadiiPx.Zero

    private var fallbackPath: Path? = null
    private var fallbackPathSize = Size.Unspecified
    private var fallbackPathRadii = NiPEKCornerRadiiPx.Zero

    fun updateParams(
        newState: NiPEKGlassState?,
        newSpec: NiPEKGlassSpec,
        newShape: Shape
    ) {
        val shapeChanged = shape != newShape
        val changed = explicitState !== newState || spec != newSpec || shapeChanged
        explicitState = newState
        spec = newSpec
        shape = newShape
        if (shapeChanged) {
            cachedShapeSize = Size.Unspecified
        }
        if (changed) {
            invalidateDraw()
        }
    }

    override fun onAttach() {
        elementLayer = requireGraphicsContext().createGraphicsLayer()
    }

    override fun onDetach() {
        elementLayer?.let { requireGraphicsContext().releaseGraphicsLayer(it) }
        elementLayer = null
        lastRecordedTicket = -1L
        lastRecordedSize = Size.Unspecified
        fallbackPath = null
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        val pos = coordinates.positionInWindow()
        if (pos != elementPosInWindow) {
            elementPosInWindow = pos
            invalidateDraw()
        }
    }

    override fun ContentDrawScope.draw() {
        if (size.width <= 1f || size.height <= 1f) {
            drawContent()
            return
        }

        val glassState = explicitState ?: currentValueOf(LocalNiPEKGlassState)
        val config = currentValueOf(LocalConfiguration)
        val isDark = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

        if (cachedShapeSize != size || cachedLayoutDir != layoutDirection || cachedDensity != density) {
            cachedRadii = NiPEKCornerRadiiPx.resolve(
                shape = shape,
                size = size,
                density = this,
                layoutDirection = layoutDirection
            )
            cachedShapeSize = size
            cachedLayoutDir = layoutDirection
            cachedDensity = density
        }

        val layer = elementLayer
        if (layer != null &&
            glassState != null &&
            glassState.hasRecordedFrame &&
            !glassState.isRecordingSource
        ) {
            val currentTicket = glassState.frameTicket.longValue
            val pad = NiPEKGlassShaderEngine.computePaddingPx(spec, density)
            val paddedW = (ceil(size.width).toInt() + pad * 2).coerceAtLeast(4)
            val paddedH = (ceil(size.height).toInt() + pad * 2).coerceAtLeast(4)
            val relX = elementPosInWindow.x - glassState.sourcePositionInWindow.x
            val relY = elementPosInWindow.y - glassState.sourcePositionInWindow.y

            val needsRecord = currentTicket != lastRecordedTicket ||
                relX != lastRelX ||
                relY != lastRelY ||
                size != lastRecordedSize ||
                pad != lastRecordedPad

            if (needsRecord) {
                layer.record(size = IntSize(paddedW, paddedH)) {
                    translate(left = pad - relX, top = pad - relY) {
                        drawLayer(glassState.sourceLayer)
                    }
                }
                lastRecordedTicket = currentTicket
                lastRelX = relX
                lastRelY = relY
                lastRecordedSize = size
                lastRecordedPad = pad
            }

            val nextEffect = renderCache.getOrBuildComposeEffect(
                spec = spec,
                originX = pad.toFloat(),
                originY = pad.toFloat(),
                widthPx = size.width,
                heightPx = size.height,
                layerWidthPx = paddedW.toFloat(),
                layerHeightPx = paddedH.toFloat(),
                cornerRadii = cachedRadii,
                density = density,
                isSystemDark = isDark,
                asCompose = { it.asComposeRenderEffect() }
            )
            if (layer.renderEffect !== nextEffect) {
                layer.renderEffect = nextEffect
            }

            translate(left = -pad.toFloat(), top = -pad.toFloat()) {
                drawLayer(layer)
            }
        } else {
            drawStandaloneGlassFallback(isDark)
        }

        // Foreground content is always drawn unblurred and crisp above the optical glass surface.
        drawContent()
    }

    private fun ContentDrawScope.drawStandaloneGlassFallback(isDark: Boolean) {
        val baseAlpha = NiPEKGlassShaderEngine.resolveTintAlpha(spec, isDark)
        val baseTint = Color(
            red = NiPEKGlassShaderEngine.resolveTintRed(spec, isDark),
            green = NiPEKGlassShaderEngine.resolveTintGreen(spec, isDark),
            blue = NiPEKGlassShaderEngine.resolveTintBlue(spec, isDark),
            alpha = baseAlpha
        )
        val rad = spec.lightAngle * (PI.toFloat() / 180f)
        val dirX = sin(rad)
        val dirY = -cos(rad)
        val intensity = (spec.lightIntensity / 100f).coerceIn(0f, 2f)

        val center = Offset(size.width * 0.5f, size.height * 0.5f)
        val span = maxOf(size.width, size.height) * 0.55f
        val start = Offset(center.x + dirX * span, center.y + dirY * span)
        val end = Offset(center.x - dirX * span, center.y - dirY * span)

        val path = if (fallbackPath != null &&
            fallbackPathSize == size &&
            fallbackPathRadii == cachedRadii
        ) {
            fallbackPath!!
        } else {
            Path().apply {
                addRoundRect(
                    RoundRect(
                        left = 0f,
                        top = 0f,
                        right = size.width,
                        bottom = size.height,
                        topLeftCornerRadius = CornerRadius(cachedRadii.topLeft, cachedRadii.topLeft),
                        topRightCornerRadius = CornerRadius(cachedRadii.topRight, cachedRadii.topRight),
                        bottomRightCornerRadius = CornerRadius(cachedRadii.bottomRight, cachedRadii.bottomRight),
                        bottomLeftCornerRadius = CornerRadius(cachedRadii.bottomLeft, cachedRadii.bottomLeft)
                    )
                )
            }.also {
                fallbackPath = it
                fallbackPathSize = size
                fallbackPathRadii = cachedRadii
            }
        }

        clipPath(path) {
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        baseTint.copy(alpha = (baseAlpha + 0.10f * intensity).coerceIn(0f, 0.7f)),
                        baseTint.copy(alpha = (baseAlpha * 0.7f).coerceIn(0f, 0.55f)),
                        baseTint.copy(alpha = (baseAlpha + 0.04f * intensity).coerceIn(0f, 0.65f))
                    ),
                    start = start,
                    end = end
                )
            )
            val strokePx = (1.25f * spec.weight.coerceIn(0.4f, 2.2f)) * density
            drawPath(
                path = path,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = (0.55f * intensity).coerceIn(0f, 0.85f)),
                        Color.White.copy(alpha = (0.10f * intensity).coerceIn(0f, 0.35f)),
                        Color.White.copy(alpha = (0.34f * intensity).coerceIn(0f, 0.65f))
                    ),
                    start = start,
                    end = end
                ),
                style = Stroke(width = strokePx)
            )
        }
    }
}
