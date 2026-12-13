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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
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
    val inheritedSpec = LocalNiPEKGlassSpec.current
    NiPEKGlassTextBadge(
        text = text,
        spec = NiPEKGlassSpec(
            lightAngle = inheritedSpec.lightAngle, weight = weight, frost = frost,
            contrastMode = contrastMode, baseColor = inheritedBaseColor(Color.Unspecified, contrastMode)
        ),
        modifier = modifier, state = state, height = height, width = width, shape = shape,
        color = color, fontSize = fontSize, fontWeight = fontWeight, style = style,
        contentPadding = contentPadding, maxLines = maxLines, overflow = overflow
    )
}

/** Displays unblurred text over a glass surface configured with [spec]. */
@Composable
fun NiPEKGlassTextBadge(
    text: String,
    spec: NiPEKGlassSpec,
    modifier: Modifier = Modifier,
    state: NiPEKGlassState? = null,
    height: Dp = Dp.Unspecified,
    width: Dp = Dp.Unspecified,
    shape: Shape = DefaultBadgeShape,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = FontWeight.Medium,
    style: TextStyle = LocalTextStyle.current,
    contentPadding: PaddingValues = DefaultBadgePadding,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip
) {
    val resolvedColor = resolveNiPEKContentColor(color, spec, rememberGlassAccessibility().highContrast)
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
        spec = spec,
        shape = shape,
        contentColor = color,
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
    val baseSpec = LocalNiPEKGlassSpec.current
    val spec = remember(baseSpec, lightAngle, lightIntensity, refraction, depth, dispersion, frost, splay, weight, tint) {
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
    NiPEKGlassText(text, spec, modifier, state, height, width, fontSize, fontWeight, style, maxLines, overflow, onTextLayout)
}

/** Uses a complete optical specification for the shape of each text glyph. */
@Composable
fun NiPEKGlassText(
    text: String,
    spec: NiPEKGlassSpec,
    modifier: Modifier = Modifier,
    state: NiPEKGlassState? = null,
    height: Dp = Dp.Unspecified,
    width: Dp = Dp.Unspecified,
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
        } else {
            TextStyle(
                fontSize = fontSize,
                fontWeight = fontWeight,
                color = style.color.takeUnless { it == Color.Unspecified }
                    ?: if (isDark) Color.White else Color.Black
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
        modifier = if (usePlainText) sizedModifier else if (glassState == null) sizedModifier else {
            sizedModifier.glassTextMask(glassState, remember(spec) { spec.forRendering() })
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
    val view = LocalView.current
    val geometryReader = remember { GlassGeometryReader() }
    var geometry by remember { mutableStateOf<GlassGeometry?>(null) }
    val maskGeometry = remember(maskCompositeLayer) { TextMaskGeometry() }

    return this
        .onGloballyPositioned { geometry = geometryReader.read(it, view.windowToken, geometry) }
        .then(GlassTextOffscreen)
        .drawWithContent {
            val source = glassState.sourceGeometry
            val surface = geometry
            val pad = if (source != null && surface != null && source.window == surface.window &&
                !glassState.isRecordingSource && size.width > 0f && size.height > 0f &&
                drawContext.canvas.nativeCanvas.isHardwareAccelerated
            ) {
                glassLayer.update(this, glassState, source, surface, spec, NiPEKCornerRadiiPx.Zero, isDark)
            } else null

            if (pad != null) {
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
                glassLayer.clearSource(this)
                drawContent()
            }
        }
}

private class TextMaskGeometry {
    var size = IntSize.Zero
    var padding = -1
}
