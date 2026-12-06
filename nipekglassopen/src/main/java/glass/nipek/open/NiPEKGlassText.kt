package glass.nipek.open

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import kotlin.math.ceil

private val DefaultBadgeShape = RoundedCornerShape(10.dp)
private val DefaultBadgePadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
private val StandaloneGlassTextBrush = Brush.verticalGradient(
    colors = listOf(Color(0xF5FFFFFF), Color(0x99E8EEF5))
)

/**
 * Glass-backed text badge / label / chip that renders crisp, unblurred typography on top of a
 * customizable NiPEK Glass surface.
 */
@Composable
fun NiPEKGlassTextBadge(
    text: String,
    modifier: Modifier = Modifier,
    state: NiPEKGlassState? = null,
    height: Dp = Dp.Unspecified,
    width: Dp = Dp.Unspecified,
    weight: Float = NiPEKGlassDefaults.WEIGHT,
    frost: Float = NiPEKGlassDefaults.FROST,
    shape: Shape = DefaultBadgeShape,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = FontWeight.Medium,
    style: TextStyle = LocalTextStyle.current,
    contrastMode: NiPEKGlassContrast = NiPEKGlassContrast.Auto,
    contentPadding: PaddingValues = DefaultBadgePadding,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip
) {
    val resolvedColor = resolveNiPEKContentColor(color, contrastMode)
    val mergedStyle = style.merge(
        TextStyle(
            color = resolvedColor,
            fontSize = fontSize,
            fontWeight = fontWeight
        )
    )

    NiPEKGlassSurface(
        modifier = modifier,
        state = state,
        height = height,
        width = width,
        weight = weight,
        frost = frost,
        shape = shape,
        contrastMode = contrastMode,
        contentColor = resolvedColor,
        contentPadding = contentPadding,
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text = text,
            style = mergedStyle,
            maxLines = maxLines,
            overflow = overflow
        )
    }
}

/**
 * Optical NiPEK Glass typography where the **text glyphs themselves** act as refractive,
 * frosted glass over the live background, complete with directional specular edge highlights.
 */
@Composable
fun NiPEKGlassText(
    text: String,
    modifier: Modifier = Modifier,
    state: NiPEKGlassState? = null,
    height: Dp = Dp.Unspecified,
    width: Dp = Dp.Unspecified,
    weight: Float = NiPEKGlassDefaults.WEIGHT,
    frost: Float = 6f,
    refraction: Float = NiPEKGlassDefaults.REFRACTION,
    depth: Float = NiPEKGlassDefaults.DEPTH,
    dispersion: Float = NiPEKGlassDefaults.DISPERSION,
    lightAngle: Float = LocalNiPEKGlassSpec.current.lightAngle,
    lightIntensity: Float = NiPEKGlassDefaults.LIGHT_INTENSITY,
    splay: Float = NiPEKGlassDefaults.SPLAY,
    tint: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = FontWeight.Bold,
    style: TextStyle = LocalTextStyle.current,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    onTextLayout: (TextLayoutResult) -> Unit = {}
) {
    val glassState = state ?: LocalNiPEKGlassState.current
    val baseSpec = LocalNiPEKGlassSpec.current
    val spec = remember(
        baseSpec, lightAngle, lightIntensity, refraction, depth, dispersion, frost, splay, weight, tint
    ) {
        baseSpec.copy(
            lightAngle = lightAngle,
            lightIntensity = lightIntensity,
            refraction = refraction,
            depth = depth,
            dispersion = dispersion,
            frost = frost,
            splay = splay,
            weight = weight,
            tint = tint
        )
    }
    val isDark = isSystemInDarkTheme()
    val elementLayer = rememberGraphicsLayer()
    val rawCompositeLayer = rememberGraphicsLayer()
    val maskCompositeLayer = remember(rawCompositeLayer) {
        rawCompositeLayer.apply { blendMode = BlendMode.SrcIn }
    }
    val renderCache = remember { NiPEKGlassRenderCache() }
    val drawTracker = remember { GlassTextDrawTracker() }

    val mergedStyle = style.merge(
        if (glassState != null) {
            TextStyle(
                fontSize = fontSize,
                fontWeight = fontWeight,
                color = Color.White
            )
        } else {
            TextStyle(
                fontSize = fontSize,
                fontWeight = fontWeight,
                brush = StandaloneGlassTextBrush
            )
        }
    )

    var sizedModifier = modifier
    if (width != Dp.Unspecified) sizedModifier = sizedModifier.width(width)
    if (height != Dp.Unspecified) sizedModifier = sizedModifier.height(height)

    BasicText(
        text = text,
        style = mergedStyle,
        maxLines = maxLines,
        overflow = overflow,
        onTextLayout = onTextLayout,
        modifier = sizedModifier
            .onGloballyPositioned { drawTracker.posInWindow = it.positionInWindow() }
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawWithContent {
                if (size.width <= 1f || size.height <= 1f) {
                    drawContent()
                    return@drawWithContent
                }

                if (glassState != null && glassState.hasRecordedFrame && !glassState.isRecordingSource) {
                    val ticket = glassState.frameTicket.longValue
                    val pad = NiPEKGlassShaderEngine.computePaddingPx(spec, density)
                    val paddedW = (ceil(size.width).toInt() + pad * 2).coerceAtLeast(4)
                    val paddedH = (ceil(size.height).toInt() + pad * 2).coerceAtLeast(4)
                    val relX = drawTracker.posInWindow.x - glassState.sourcePositionInWindow.x
                    val relY = drawTracker.posInWindow.y - glassState.sourcePositionInWindow.y

                    val needsReRecord = drawTracker.needsReRecord(ticket, relX, relY, size, pad, spec)
                    if (needsReRecord) {
                        elementLayer.record(size = IntSize(paddedW, paddedH)) {
                            translate(left = pad - relX, top = pad - relY) {
                                drawLayer(glassState.sourceLayer)
                            }
                        }

                        val boxRadii = NiPEKCornerRadiiPx.Zero
                        elementLayer.renderEffect = renderCache.getOrBuildComposeEffect(
                            spec = spec,
                            originX = pad.toFloat(),
                            originY = pad.toFloat(),
                            widthPx = size.width,
                            heightPx = size.height,
                            layerWidthPx = paddedW.toFloat(),
                            layerHeightPx = paddedH.toFloat(),
                            cornerRadii = boxRadii,
                            density = density,
                            isSystemDark = isDark,
                            asCompose = { it.asComposeRenderEffect() }
                        )

                        maskCompositeLayer.record(
                            size = IntSize(
                                ceil(size.width).toInt().coerceAtLeast(1),
                                ceil(size.height).toInt().coerceAtLeast(1)
                            )
                        ) {
                            translate(left = -pad.toFloat(), top = -pad.toFloat()) {
                                drawLayer(elementLayer)
                            }
                        }

                        drawTracker.markRecorded(ticket, relX, relY, size, pad, spec)
                    }

                    drawContent()
                    drawLayer(maskCompositeLayer)
                } else {
                    drawContent()
                }
            }
    )
}

private class GlassTextDrawTracker {
    var posInWindow: Offset = Offset.Zero
    private var lastTicket = -1L
    private var lastRelX = Float.NaN
    private var lastRelY = Float.NaN
    private var lastSize = Size.Unspecified
    private var lastPad = -1
    private var lastSpec: NiPEKGlassSpec? = null

    fun needsReRecord(
        ticket: Long,
        relX: Float,
        relY: Float,
        size: Size,
        pad: Int,
        spec: NiPEKGlassSpec
    ): Boolean = ticket != lastTicket ||
        relX != lastRelX ||
        relY != lastRelY ||
        size != lastSize ||
        pad != lastPad ||
        spec != lastSpec

    fun markRecorded(
        ticket: Long,
        relX: Float,
        relY: Float,
        size: Size,
        pad: Int,
        spec: NiPEKGlassSpec
    ) {
        lastTicket = ticket
        lastRelX = relX
        lastRelY = relY
        lastSize = size
        lastPad = pad
        lastSpec = spec
    }
}
