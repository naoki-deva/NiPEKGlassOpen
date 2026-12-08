package glass.nipek.open

import android.graphics.Matrix
import android.graphics.RadialGradient
import android.graphics.RuntimeShader
import android.graphics.Shader
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * Color at the start and end of the rim, in layout direction. [edgeOpacity] multiplies each
 * color's alpha. [fadeFraction] is the distance over which the tint fades, as a fraction of the
 * shorter half-axis. The glass remains visible beneath the rim and through the center.
 */
@Immutable
data class NiPEKGlassButtonGradient(
    val startColor: Color = Color(0xFF6E95FB),
    val endColor: Color = startColor,
    val edgeOpacity: Float = 0.55f,
    val fadeFraction: Float = 0.85f
)

/** A primary glass action with a colored rim that fades toward the center. */
@Composable
fun NiPEKGlassGradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    gradient: NiPEKGlassButtonGradient = NiPEKGlassButtonGradient(),
    enabled: Boolean = true,
    loading: Boolean = false,
    spec: NiPEKGlassSpec = LocalNiPEKGlassSpec.current,
    state: NiPEKGlassState? = null,
    height: Dp = 48.dp,
    width: Dp = Dp.Unspecified,
    shape: Shape = CircleShape,
    contentColor: Color = Color.Unspecified,
    contentPadding: PaddingValues = DefaultButtonPadding,
    pressedScale: Float = 1.2f,
    reduceMotion: Boolean = false,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    NiPEKGlassGradientButton(
        onClick = onClick,
        modifier = modifier,
        gradient = gradient,
        enabled = enabled,
        loading = loading,
        spec = spec,
        state = state,
        height = height,
        width = width,
        shape = shape,
        contentColor = contentColor,
        contentPadding = contentPadding,
        pressedScale = pressedScale,
        reduceMotion = reduceMotion
    ) {
        if (!loading) leadingIcon?.invoke()
        Text(text)
    }
}

/** Gradient button with a custom content slot and optional hoisted press interactions. */
@Composable
fun NiPEKGlassGradientButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    gradient: NiPEKGlassButtonGradient = NiPEKGlassButtonGradient(),
    enabled: Boolean = true,
    loading: Boolean = false,
    spec: NiPEKGlassSpec = LocalNiPEKGlassSpec.current,
    state: NiPEKGlassState? = null,
    height: Dp = 48.dp,
    width: Dp = Dp.Unspecified,
    shape: Shape = CircleShape,
    contentColor: Color = Color.Unspecified,
    contentPadding: PaddingValues = DefaultButtonPadding,
    pressedScale: Float = 1.2f,
    reduceMotion: Boolean = false,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit
) {
    val overlay = remember(gradient, shape, enabled) {
        Modifier.glassButtonRim(gradient, shape, enabled)
    }
    NiPEKGlassActionButton(
        spec = spec,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        loading = loading,
        state = state,
        height = height,
        width = width,
        shape = shape,
        contentColor = contentColor,
        contentPadding = contentPadding,
        pressedScale = pressedScale,
        reduceMotion = reduceMotion,
        interactionSource = interactionSource,
        overlay = overlay,
        content = content
    )
}

private fun Modifier.glassButtonRim(
    gradient: NiPEKGlassButtonGradient,
    shape: Shape,
    enabled: Boolean
): Modifier = drawWithCache {
    val opacity = (gradient.edgeOpacity.takeIf(Float::isFinite) ?: 0.55f).coerceIn(0f, 1f) *
        if (enabled) 1f else 0.5f
    if (size.minDimension <= 0f || opacity == 0f) return@drawWithCache onDrawWithContent { drawContent() }

    val fade = (gradient.fadeFraction.takeIf(Float::isFinite) ?: 0.85f).coerceIn(0.01f, 1f)
    val start = gradient.startColor.takeUnless { it == Color.Unspecified } ?: Color.Transparent
    val end = gradient.endColor.takeUnless { it == Color.Unspecified } ?: start
    val radii = NiPEKCornerRadiiPx.resolve(shape, size, this, layoutDirection)
    val rtl = layoutDirection == LayoutDirection.Rtl

    val hardwareBrush by lazy(LazyThreadSafetyMode.NONE) {
        ShaderBrush(RuntimeShader(RIM_SHADER).apply {
            setFloatUniform("uSize", size.width, size.height)
            setFloatUniform("uRadii", radii.topRight, radii.bottomRight, radii.topLeft, radii.bottomLeft)
            setFloatUniform("uFade", size.minDimension * 0.5f * fade)
            setColorUniform("uLeft", (if (rtl) end else start).toArgb())
            setColorUniform("uRight", (if (rtl) start else end).toArgb())
        })
    }
    val softwareBrush by lazy(LazyThreadSafetyMode.NONE) {
        val edge = lerp(start, end, 0.5f)
        ShaderBrush(
            RadialGradient(
                0f, 0f, 1f,
                intArrayOf(edge.copy(alpha = 0f).toArgb(), edge.copy(alpha = 0f).toArgb(), edge.toArgb()),
                floatArrayOf(0f, 1f - fade, 1f),
                Shader.TileMode.CLAMP
            ).apply {
                setLocalMatrix(Matrix().apply {
                    setScale(size.width * 0.5f, size.height * 0.5f)
                    postTranslate(size.width * 0.5f, size.height * 0.5f)
                })
            }
        )
    }
    onDrawWithContent {
        val brush = if (drawContext.canvas.nativeCanvas.isHardwareAccelerated) hardwareBrush else softwareBrush
        drawRect(brush = brush, alpha = opacity)
        drawContent()
    }
}

private const val RIM_SHADER = """
    uniform float2 uSize;
    uniform float4 uRadii;
    uniform float uFade;
    layout(color) uniform half4 uLeft;
    layout(color) uniform half4 uRight;

    half4 main(float2 pixel) {
        float2 p = pixel - uSize * 0.5;
        float2 corners = p.x >= 0.0 ? uRadii.xy : uRadii.zw;
        float radius = p.y < 0.0 ? corners.x : corners.y;
        float2 q = abs(p) - uSize * 0.5 + radius;
        float distance = length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - radius;
        half4 color = mix(uLeft, uRight, half(clamp(pixel.x / uSize.x, 0.0, 1.0)));
        half alpha = color.a * half(1.0 - smoothstep(0.0, uFade, -distance));
        return half4(color.rgb * alpha, alpha);
    }
"""
