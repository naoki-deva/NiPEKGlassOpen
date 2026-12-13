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
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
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
 * Set [NiPEKGlassSpec.baseColor] through [LocalNiPEKGlassSpec] to control the base color.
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
 * Set [NiPEKGlassSpec.baseColor] through [LocalNiPEKGlassSpec] to control the base color.
 * [tint] is a legacy material argument.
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
    val accessibility = rememberGlassAccessibility()
    val usePlainText = accessibility.highContrast || accessibility.outlineText
    val isDark = isSystemInDarkTheme()
    val mergedStyle = style.merge(
        if (usePlainText) {
            val color = style.color.takeUnless { it == Color.Unspecified }
                ?: if (isDark) Color.White else Color.Black
            TextStyle(
                fontSize = fontSize,
                fontWeight = fontWeight,
                color = color.copy(alpha = 1f),
                background = if (accessibility.highContrast) contrastSurfaceColor(color) else Color.Unspecified
            )
        } else if (glassState != null) {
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
        modifier = if (usePlainText) sizedModifier else if (glassState == null) sizedModifier.then(GlassTextOffscreen) else {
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
                ).forRendering()
            }
            sizedModifier.glassTextMask(glassState, spec)
        }
    )
}

private val GlassTextOffscreen = Modifier.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)

@Composable
private fun Modifier.glassTextMask(glassState: NiPEKGlassState, spec: NiPEKGlassSpec): Modifier {
    val isDark = isSystemInDarkTheme()
    val elementLayer = rememberGraphicsLayer()
    val glassLayer = remember(elementLayer) { NiPEKGlassLayer(elementLayer) }
    val maskCompositeLayer = rememberGraphicsLayer().apply { blendMode = BlendMode.SrcIn }
    var positionInWindow by remember { mutableStateOf(Offset.Unspecified) }
    val maskGeometry = remember(maskCompositeLayer) { TextMaskGeometry() }

    return this
        .onGloballyPositioned { positionInWindow = it.localToWindow(Offset.Zero) }
        .then(GlassTextOffscreen)
        .drawWithContent {
            val sourcePosition = glassState.sourcePositionInWindow
            if (sourcePosition != null &&
                !glassState.isRecordingSource && positionInWindow.isSpecified &&
                size.width > 0f && size.height > 0f &&
                drawContext.canvas.nativeCanvas.isHardwareAccelerated
            ) {
                val pad = glassLayer.update(
                    this, glassState, positionInWindow - sourcePosition, spec, NiPEKCornerRadiiPx.Zero, isDark
                )
                val maskSize = IntSize(ceil(size.width).toInt(), ceil(size.height).toInt())
                if (maskGeometry.size != maskSize || maskGeometry.padding != pad) {
                    maskCompositeLayer.record(size = maskSize) {
                        glassLayer.draw(this, pad)
                    }
                    maskGeometry.size = maskSize
                    maskGeometry.padding = pad
                }

                drawContent()
                drawLayer(maskCompositeLayer)
            } else {
                if (sourcePosition == null) glassLayer.clearSource(this)
                drawContent()
            }
        }
}

private class TextMaskGeometry {
    var size = IntSize.Zero
    var padding = -1
}
