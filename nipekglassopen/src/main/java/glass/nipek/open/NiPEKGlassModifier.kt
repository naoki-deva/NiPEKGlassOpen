package glass.nipek.open

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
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
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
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
fun Modifier.nipekGlass(
    spec: NiPEKGlassSpec,
    state: NiPEKGlassState? = null,
    shape: Shape = NiPEKGlassDefaults.DefaultShape,
    height: Dp = Dp.Unspecified,
    width: Dp = Dp.Unspecified
): Modifier = applyNiPEKGlassInternal(
    explicitState = state,
    spec = spec,
    shape = shape,
    height = height,
    width = width
)

/**
 * Applies NiPEK Glass with direct parameter overrides for concise, single-call customization.
 *
 * Example:
 * ```kotlin
 * Box(
 *     modifier = Modifier.nipekGlass(
 *         height = 56.dp,
 *         weight = NiPEKGlassWeight.Medium,
 *         frost = 16f
 *     )
 * ) {
 *     Text("Glass Card")
 * }
 * ```
 */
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
): Modifier = composed {
    val base = LocalNiPEKGlassSpec.current
    val resolvedSpec = base.copy(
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
    )
    applyNiPEKGlassInternal(
        explicitState = state,
        spec = resolvedSpec,
        shape = shape,
        height = height,
        width = width
    )
}

/**
 * Applies NiPEK Glass using a Kotlin DSL builder block.
 *
 * Example:
 * ```kotlin
 * Box(
 *     modifier = Modifier.nipekGlass {
 *         height = 60.dp
 *         weight = 1.25f
 *         flost = 18f
 *         shape = RoundedCornerShape(20.dp)
 *     }
 * )
 * ```
 */
fun Modifier.nipekGlass(
    state: NiPEKGlassState? = null,
    block: NiPEKGlassScope.() -> Unit
): Modifier = composed {
    val base = LocalNiPEKGlassSpec.current
    val scope = NiPEKGlassScope(initialSpec = base).apply(block)
    applyNiPEKGlassInternal(
        explicitState = state,
        spec = scope.toSpec(),
        shape = scope.shape,
        height = scope.height,
        width = scope.width
    )
}

private fun Modifier.applyNiPEKGlassInternal(
    explicitState: NiPEKGlassState?,
    spec: NiPEKGlassSpec,
    shape: Shape,
    height: Dp,
    width: Dp
): Modifier = composed {
    val glassState = explicitState ?: LocalNiPEKGlassState.current
    val isDark = isSystemInDarkTheme()
    val elementLayer = rememberGraphicsLayer()
    val shader = remember { NiPEKGlassShaderEngine.createShader() }
    var elementPosInWindow by remember { mutableStateOf(Offset.Zero) }

    var sizedModifier: Modifier = this
    if (width != Dp.Unspecified) {
        sizedModifier = sizedModifier.width(width)
    }
    if (height != Dp.Unspecified) {
        sizedModifier = sizedModifier.height(height)
    }

    sizedModifier
        .onGloballyPositioned { coords ->
            elementPosInWindow = coords.positionInWindow()
        }
        .clip(shape)
        .drawWithContent {
            if (size.width <= 1f || size.height <= 1f) {
                drawContent()
                return@drawWithContent
            }

            val cornerRadii = NiPEKCornerRadiiPx.resolve(
                shape = shape,
                size = size,
                density = this,
                layoutDirection = layoutDirection
            )

            if (glassState != null && glassState.hasRecordedFrame && !glassState.isRecordingSource) {
                // Subscribe to source redraws cleanly without triggering source invalidation.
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

                elementLayer.renderEffect = NiPEKGlassShaderEngine.buildRenderEffect(
                    shader = shader,
                    spec = spec,
                    originX = pad.toFloat(),
                    originY = pad.toFloat(),
                    widthPx = size.width,
                    heightPx = size.height,
                    layerWidthPx = paddedW.toFloat(),
                    layerHeightPx = paddedH.toFloat(),
                    cornerRadii = cornerRadii,
                    density = density,
                    isSystemDark = isDark
                ).asComposeRenderEffect()

                translate(left = -pad.toFloat(), top = -pad.toFloat()) {
                    drawLayer(elementLayer)
                }
            } else {
                drawStandaloneGlassFallback(
                    spec = spec,
                    cornerRadii = cornerRadii,
                    isDark = isDark
                )
            }

            // Foreground content is always drawn unblurred and crisp above the optical glass surface.
            drawContent()
        }
}

private fun ContentDrawScope.drawStandaloneGlassFallback(
    spec: NiPEKGlassSpec,
    cornerRadii: NiPEKCornerRadiiPx,
    isDark: Boolean
) {
    val tintRgba = NiPEKGlassShaderEngine.resolveTintAndAlpha(spec, isDark)
    val baseTint = Color(tintRgba[0], tintRgba[1], tintRgba[2], tintRgba[3])
    val rad = spec.lightAngle * (PI.toFloat() / 180f)
    val dirX = sin(rad)
    val dirY = -cos(rad)
    val intensity = (spec.lightIntensity / 100f).coerceIn(0f, 2f)

    val center = Offset(size.width * 0.5f, size.height * 0.5f)
    val span = maxOf(size.width, size.height) * 0.55f
    val start = Offset(center.x + dirX * span, center.y + dirY * span)
    val end = Offset(center.x - dirX * span, center.y - dirY * span)

    val path = Path().apply {
        addRoundRect(
            RoundRect(
                left = 0f,
                top = 0f,
                right = size.width,
                bottom = size.height,
                topLeftCornerRadius = CornerRadius(cornerRadii.topLeft, cornerRadii.topLeft),
                topRightCornerRadius = CornerRadius(cornerRadii.topRight, cornerRadii.topRight),
                bottomRightCornerRadius = CornerRadius(cornerRadii.bottomRight, cornerRadii.bottomRight),
                bottomLeftCornerRadius = CornerRadius(cornerRadii.bottomLeft, cornerRadii.bottomLeft)
            )
        )
    }

    clipPath(path) {
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    baseTint.copy(alpha = (tintRgba[3] + 0.10f * intensity).coerceIn(0f, 0.7f)),
                    baseTint.copy(alpha = (tintRgba[3] * 0.7f).coerceIn(0f, 0.55f)),
                    baseTint.copy(alpha = (tintRgba[3] + 0.04f * intensity).coerceIn(0f, 0.65f))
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
