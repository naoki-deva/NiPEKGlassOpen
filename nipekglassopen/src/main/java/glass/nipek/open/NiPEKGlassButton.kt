package glass.nipek.open

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Interactive NiPEK Glass button with tactile optical press physics.
 *
 * Pressing the button gently compresses the glass scale and dynamically modulates its optical
 * depth and specular light intensity while keeping button labels and icons crisp and legible.
 */
@Composable
fun NiPEKGlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    state: NiPEKGlassState? = null,
    height: Dp = 48.dp,
    width: Dp = Dp.Unspecified,
    weight: Float = NiPEKGlassDefaults.WEIGHT,
    frost: Float = NiPEKGlassDefaults.FROST,
    shape: Shape = RoundedCornerShape(14.dp),
    refraction: Float = NiPEKGlassDefaults.REFRACTION,
    depth: Float = NiPEKGlassDefaults.DEPTH,
    dispersion: Float = NiPEKGlassDefaults.DISPERSION,
    lightAngle: Float = LocalNiPEKGlassSpec.current.lightAngle,
    lightIntensity: Float = NiPEKGlassDefaults.LIGHT_INTENSITY,
    splay: Float = NiPEKGlassDefaults.SPLAY,
    tint: Color = Color.Unspecified,
    contrastMode: NiPEKGlassContrast = NiPEKGlassContrast.Auto,
    contentColor: Color = Color.Unspecified,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    content: @Composable RowScope.() -> Unit
) {
    val isPressed by interactionSource.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.965f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "nipek_button_scale"
    )
    val pressProgress by animateFloatAsState(
        targetValue = if (isPressed && enabled) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "nipek_button_optics"
    )

    val dynamicIntensity = if (enabled) {
        lightIntensity + 18f * pressProgress
    } else {
        lightIntensity * 0.55f
    }
    val dynamicDepth = if (enabled) {
        depth * (1f - 0.15f * pressProgress)
    } else {
        depth * 0.7f
    }

    val baseContentColor = resolveNiPEKContentColor(contentColor, contrastMode)
    val resolvedContentColor = if (enabled) baseContentColor else baseContentColor.copy(alpha = 0.5f)
    val mergedTextStyle = LocalTextStyle.current.copy(
        fontWeight = FontWeight.SemiBold,
        color = resolvedContentColor
    )

    CompositionLocalProvider(
        LocalContentColor provides resolvedContentColor,
        LocalTextStyle provides mergedTextStyle
    ) {
        Row(
            modifier = modifier
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .defaultMinSize(minHeight = 44.dp)
                .nipekGlass(
                    height = height,
                    width = width,
                    weight = weight,
                    frost = frost,
                    shape = shape,
                    state = state,
                    refraction = refraction,
                    depth = dynamicDepth,
                    dispersion = dispersion,
                    lightAngle = lightAngle,
                    lightIntensity = dynamicIntensity,
                    splay = splay,
                    tint = tint,
                    contrastMode = contrastMode
                )
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick
                )
                .padding(contentPadding),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}
