package glass.nipek.open

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * General-purpose NiPEK Glass container suitable for backgrounds, cards, panels, sheets,
 * overlays, and text containers.
 *
 * Shape, size, and layout belong to the caller; NiPEK Glass defines the optical surface material.
 * Foreground content inside [content] remains completely crisp and unblurred.
 * For base color, use the overload accepting [NiPEKGlassSpec]. [tint] and [contrastMode] are
 * legacy material arguments. Use [contentColor] to set the foreground color.
 */
@Composable
fun NiPEKGlassSurface(
    modifier: Modifier = Modifier,
    state: NiPEKGlassState? = null,
    height: Dp = Dp.Unspecified,
    width: Dp = Dp.Unspecified,
    weight: Float = NiPEKGlassDefaults.WEIGHT,
    frost: Float = NiPEKGlassDefaults.FROST,
    shape: Shape = NiPEKGlassDefaults.DefaultShape,
    refraction: Float = NiPEKGlassDefaults.REFRACTION,
    depth: Float = NiPEKGlassDefaults.DEPTH,
    dispersion: Float = NiPEKGlassDefaults.DISPERSION,
    lightAngle: Float = LocalNiPEKGlassSpec.current.lightAngle,
    lightIntensity: Float = NiPEKGlassDefaults.LIGHT_INTENSITY,
    splay: Float = NiPEKGlassDefaults.SPLAY,
    tint: Color = Color.Unspecified,
    contrastMode: NiPEKGlassContrast = NiPEKGlassContrast.Auto,
    contentColor: Color = Color.Unspecified,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit
) {
    NiPEKGlassSurface(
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
        modifier = modifier,
        state = state,
        height = height,
        width = width,
        shape = shape,
        contentColor = contentColor,
        contentPadding = contentPadding,
        contentAlignment = contentAlignment,
        content = content
    )
}

/**
 * Overload of [NiPEKGlassSurface] accepting a pre-built [NiPEKGlassSpec].
 */
@Composable
fun NiPEKGlassSurface(
    spec: NiPEKGlassSpec,
    modifier: Modifier = Modifier,
    state: NiPEKGlassState? = null,
    height: Dp = Dp.Unspecified,
    width: Dp = Dp.Unspecified,
    shape: Shape = NiPEKGlassDefaults.DefaultShape,
    contentColor: Color = Color.Unspecified,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit
) {
    val highContrast = contentColor == Color.Unspecified && rememberGlassAccessibility().highContrast
    val resolvedContentColor = resolveNiPEKContentColor(contentColor, spec, highContrast)
    CompositionLocalProvider(LocalContentColor provides resolvedContentColor) {
        Box(
            modifier = modifier
                .nipekGlassMaterial(
                    explicitSpec = spec,
                    explicitState = state,
                    shape = shape,
                    height = height,
                    width = width,
                    contentColor = contentColor,
                    automaticForeground = resolvedContentColor.takeIf { contentColor == Color.Unspecified }
                        ?: Color.Unspecified
                )
                .padding(contentPadding),
            contentAlignment = contentAlignment,
            content = content
        )
    }
}

/**
 * Convenience alias for [NiPEKGlassSurface] when semantically representing a box/card layout.
 */
@Composable
fun NiPEKGlassBox(
    modifier: Modifier = Modifier,
    state: NiPEKGlassState? = null,
    height: Dp = Dp.Unspecified,
    width: Dp = Dp.Unspecified,
    weight: Float = NiPEKGlassDefaults.WEIGHT,
    frost: Float = NiPEKGlassDefaults.FROST,
    shape: Shape = NiPEKGlassDefaults.DefaultShape,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit
) {
    NiPEKGlassSurface(
        modifier = modifier,
        state = state,
        height = height,
        width = width,
        weight = weight,
        frost = frost,
        shape = shape,
        contentPadding = contentPadding,
        contentAlignment = contentAlignment,
        content = content
    )
}

@Composable
internal fun inheritedBaseColor(tint: Color, contrastMode: NiPEKGlassContrast): NiPEKGlassBaseColor? =
    if (tint == Color.Unspecified && contrastMode == NiPEKGlassContrast.Auto) {
        LocalNiPEKGlassSpec.current.baseColor
    } else {
        null
    }

@Composable
@Suppress("DEPRECATION")
internal fun resolveNiPEKContentColor(explicit: Color, spec: NiPEKGlassSpec, highContrast: Boolean = false): Color =
    resolveNiPEKContentColor(explicit, spec.contrastMode, highContrast)

@Composable
internal fun resolveNiPEKContentColor(
    explicit: Color,
    contrastMode: NiPEKGlassContrast,
    highContrast: Boolean = false
): Color {
    if (explicit != Color.Unspecified) return explicit
    val lightForeground = when (contrastMode) {
        NiPEKGlassContrast.Dark -> true
        NiPEKGlassContrast.Light -> false
        NiPEKGlassContrast.Auto, NiPEKGlassContrast.Neutral -> isSystemInDarkTheme()
    }
    if (highContrast) return if (lightForeground) Color.White else Color.Black
    return if (lightForeground) Color(0xFFF8FAFC) else Color(0xFF0F172A)
}
