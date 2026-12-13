package glass.nipek.open

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal val DefaultButtonPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)
private val ButtonPressSpring = spring<Float>(stiffness = Spring.StiffnessMedium)
private val ButtonReleaseSpring = spring<Float>(
    dampingRatio = Spring.DampingRatioLowBouncy,
    stiffness = Spring.StiffnessMedium
)

/**
 * Interactive NiPEK Glass button with tactile optical press physics.
 *
 * Uses a single spring-driven progress value to synchronize scale compression, optical depth
 * response, and specular highlight intensity with minimal animation overhead.
 * For base color, use an overload accepting [NiPEKGlassSpec]. [tint] and [contrastMode] are
 * legacy material arguments. Use [contentColor] to set the foreground color.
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
    shape: Shape = CircleShape,
    refraction: Float = NiPEKGlassDefaults.REFRACTION,
    depth: Float = NiPEKGlassDefaults.DEPTH,
    dispersion: Float = NiPEKGlassDefaults.DISPERSION,
    lightAngle: Float = LocalNiPEKGlassSpec.current.lightAngle,
    lightIntensity: Float = NiPEKGlassDefaults.LIGHT_INTENSITY,
    splay: Float = NiPEKGlassDefaults.SPLAY,
    tint: Color = Color.Unspecified,
    contrastMode: NiPEKGlassContrast = NiPEKGlassContrast.Auto,
    contentColor: Color = Color.Unspecified,
    contentPadding: PaddingValues = DefaultButtonPadding,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    content: @Composable RowScope.() -> Unit
) {
    NiPEKGlassButton(
        spec = NiPEKGlassSpec(
            lightAngle = lightAngle,
            lightIntensity = lightIntensity,
            refraction = refraction,
            depth = depth,
            dispersion = dispersion,
            frost = frost,
            splay = splay,
            weight = weight,
            tint = tint,
            contrastMode = contrastMode,
            baseColor = inheritedBaseColor(tint, contrastMode)
        ),
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        state = state,
        height = height,
        width = width,
        shape = shape,
        contentColor = contentColor,
        contentPadding = contentPadding,
        interactionSource = interactionSource,
        content = content
    )
}

/** A labelled glass button with an optional icon. Loading preserves the label and blocks clicks. */
@Composable
fun NiPEKGlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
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
    NiPEKGlassButton(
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
        reduceMotion = reduceMotion
    ) {
        leadingIcon?.invoke()
        Text(text)
    }
}

/**
 * Glass button with a custom content slot and a complete optical [spec].
 * [height] sets the minimum visual height, allowing the content to grow with the font scale.
 * [pressedScale] controls the visual enlargement while preserving the layout and touch target.
 */
@Composable
fun NiPEKGlassButton(
    spec: NiPEKGlassSpec,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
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
        content = content
    )
}

@Composable
internal fun NiPEKGlassActionButton(
    spec: NiPEKGlassSpec,
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    loading: Boolean,
    state: NiPEKGlassState?,
    height: Dp,
    width: Dp,
    shape: Shape,
    contentColor: Color,
    contentPadding: PaddingValues,
    pressedScale: Float,
    reduceMotion: Boolean,
    interactionSource: MutableInteractionSource?,
    overlay: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    val interactions = interactionSource ?: remember { MutableInteractionSource() }
    val isPressed by interactions.collectIsPressedAsState()
    val isFocused by interactions.collectIsFocusedAsState()
    val interactive = enabled && !loading
    val motion = nipekMotionEnabled(reduceMotion)
    val highContrast = rememberGlassAccessibility().highContrast
    val pressing = interactive && isPressed
    val progress by animateFloatAsState(
        targetValue = if (pressing) 1f else 0f,
        animationSpec = when {
            !motion -> snap()
            pressing -> ButtonPressSpring
            else -> ButtonReleaseSpring
        },
        label = "nipek_button_press"
    )
    val normalizedSpec = remember(spec) { spec.forRendering() }
    val staticPress = !motion && pressing
    val surfaceSpec = remember(normalizedSpec, enabled, isFocused, motion, staticPress) {
        derivedStateOf {
            val opticalPress = if (motion) progress.coerceIn(0f, 1f) else if (staticPress) 1f else 0f
            if (enabled && !isFocused && opticalPress == 0f) normalizedSpec
            else normalizedSpec.copy(
                lightIntensity = if (enabled) {
                    normalizedSpec.lightIntensity + 18f * opticalPress + if (isFocused) 12f else 0f
                } else {
                    normalizedSpec.lightIntensity * 0.55f
                },
                depth = normalizedSpec.depth * if (enabled) 1f - 0.15f * opticalPress else 0.7f
            ).forRendering()
        }
    }
    val baseContentColor = resolveNiPEKContentColor(contentColor, spec, highContrast)
    val resolvedContentColor = when {
        highContrast -> baseContentColor.copy(alpha = if (enabled) 1f else 0.65f)
        enabled -> baseContentColor
        else -> baseContentColor.copy(alpha = baseContentColor.alpha * 0.6f)
    }
    val rim = if (highContrast) {
        val width = if (pressing || isFocused) 3.dp else 1.dp
        Modifier.border(width, resolvedContentColor, shape)
    } else {
        if (isFocused) overlay.border(2.dp, baseContentColor, shape) else overlay
    }
    val loadingState = if (loading) stringResource(R.string.nipek_glass_loading) else null
    val direction = LocalLayoutDirection.current
    val startPadding = if (direction == androidx.compose.ui.unit.LayoutDirection.Ltr) {
        contentPadding.calculateLeftPadding(direction)
    } else {
        contentPadding.calculateRightPadding(direction)
    }
    val indicatorFitsInPadding = startPadding >= 20.dp

    CompositionLocalProvider(
        LocalContentColor provides resolvedContentColor,
        LocalTextStyle provides LocalTextStyle.current.copy(
            fontWeight = FontWeight.SemiBold,
            color = resolvedContentColor
        )
    ) {
        Box(
            modifier = modifier
                .minimumInteractiveComponentSize()
                .clickable(interactions, indication = null, enabled = interactive, role = Role.Button, onClick = onClick)
                .then(if (loadingState != null) Modifier.semantics { stateDescription = loadingState } else Modifier)
                .graphicsLayer {
                    val scale = if (motion && pressedScale.isFinite()) {
                        1f + (pressedScale.coerceAtLeast(0.1f) - 1f) * progress
                    } else {
                        1f
                    }
                    scaleX = scale
                    scaleY = scale
                }
                .heightIn(min = height)
                .nipekGlassMaterial(
                    explicitState = state,
                    explicitSpec = normalizedSpec,
                    shape = shape,
                    height = Dp.Unspecified,
                    width = width,
                    animatedSpec = surfaceSpec,
                    contentColor = contentColor,
                    automaticForeground = baseContentColor.takeIf { contentColor == Color.Unspecified && enabled }
                        ?: Color.Unspecified
                )
                .then(rim),
            contentAlignment = Alignment.Center,
            propagateMinConstraints = true
        ) {
            Row(
                modifier = Modifier.padding(contentPadding),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (loading && !indicatorFitsInPadding) GlassLoadingIndicator(motion, resolvedContentColor)
                content()
            }
            if (loading && indicatorFitsInPadding) {
                GlassLoadingIndicator(
                    motion, resolvedContentColor,
                    Modifier.align(Alignment.CenterStart).padding(start = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun GlassLoadingIndicator(motion: Boolean, color: Color, modifier: Modifier = Modifier) {
    val indicator = modifier.size(16.dp).clearAndSetSemantics {}
    if (motion) {
        CircularProgressIndicator(modifier = indicator, color = color, strokeWidth = 2.dp)
    } else {
        CircularProgressIndicator(progress = { 0.25f }, modifier = indicator, color = color, strokeWidth = 2.dp)
    }
}
