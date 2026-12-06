package glass.nipek.open

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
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

/**
 * Glass-backed text badge / label / chip that renders crisp, unblurred typography on top of a
 * customizable NiPEK Glass surface.
 *
 * Ideal for tags, status chips, captions over photography, and floating text pills.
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
    shape: Shape = RoundedCornerShape(10.dp),
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = FontWeight.Medium,
    style: TextStyle = LocalTextStyle.current,
    contrastMode: NiPEKGlassContrast = NiPEKGlassContrast.Auto,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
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
 *
 * Best suited for display headlines, large numerals, logos, and hero titles. For small body
 * text or interactive controls, prefer [NiPEKGlassTextBadge] or [NiPEKGlassSurface] so
 * foreground letterforms stay opaque and maximally legible.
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
    val spec = baseSpec.copy(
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
    val isDark = isSystemInDarkTheme()
    val elementLayer = rememberGraphicsLayer()
    val maskCompositeLayer = rememberGraphicsLayer().apply {
        blendMode = BlendMode.SrcIn
    }
    val shader = remember { NiPEKGlassShaderEngine.createShader() }
    var elementPosInWindow by remember { mutableStateOf(Offset.Zero) }

    val mergedStyle = style.merge(
        TextStyle(
            fontSize = fontSize,
            fontWeight = fontWeight,
            color = Color.White
        )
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
            .onGloballyPositioned { elementPosInWindow = it.positionInWindow() }
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawWithContent {
                if (size.width <= 1f || size.height <= 1f) {
                    drawContent()
                    return@drawWithContent
                }

                if (glassState != null && glassState.hasRecordedFrame && !glassState.isRecordingSource) {
                    glassState.frameTicket.longValue

                    val pad = NiPEKGlassShaderEngine.computePaddingPx(spec, density)
                    val paddedW = (ceil(size.width).toInt() + pad * 2).coerceAtLeast(4)
                    val paddedH = (ceil(size.height).toInt() + pad * 2).coerceAtLeast(4)
                    val relX = elementPosInWindow.x - glassState.sourcePositionInWindow.x
                    val relY = elementPosInWindow.y - glassState.sourcePositionInWindow.y

                    elementLayer.record(size = IntSize(paddedW, paddedH)) {
                        translate(left = pad - relX, top = pad - relY) {
                            drawLayer(glassState.sourceLayer)
                        }
                    }

                    // Keep a crisp optical corner radius for text bounding lens & rim.
                    val boxRadii = NiPEKCornerRadiiPx.uniform(0f, size)
                    elementLayer.renderEffect = NiPEKGlassShaderEngine.buildRenderEffect(
                        shader = shader,
                        spec = spec,
                        originX = pad.toFloat(),
                        originY = pad.toFloat(),
                        widthPx = size.width,
                        heightPx = size.height,
                        layerWidthPx = paddedW.toFloat(),
                        layerHeightPx = paddedH.toFloat(),
                        cornerRadii = boxRadii,
                        density = density,
                        isSystemDark = isDark
                    ).asComposeRenderEffect()

                    // 1) Draw glyph alpha mask into offscreen buffer.
                    drawContent()
                    // 2) Record refracted/frosted glass into SrcIn composite layer and draw inside glyphs.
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
                    drawLayer(maskCompositeLayer)
                } else {
                    drawContent()
                }
            }
    )
}
