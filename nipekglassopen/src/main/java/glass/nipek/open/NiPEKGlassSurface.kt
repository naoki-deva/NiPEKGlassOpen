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
    val resolvedContentColor = resolveNiPEKContentColor(contentColor, contrastMode)
    CompositionLocalProvider(LocalContentColor provides resolvedContentColor) {
        Box(
            modifier = modifier
                .nipekGlass(
                    height = height,
                    width = width,
                    weight = weight,
                    frost = frost,
                    shape = shape,
                    state = state,
                    refraction = refraction,
                    depth = depth,
                    dispersion = dispersion,
                    lightAngle = lightAngle,
                    lightIntensity = lightIntensity,
                    splay = splay,
                    tint = tint,
                    contrastMode = contrastMode
                )
                .padding(contentPadding),
            contentAlignment = contentAlignment,
            content = content
        )
    }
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
    val resolvedContentColor = resolveNiPEKContentColor(contentColor, spec.contrastMode)
    CompositionLocalProvider(LocalContentColor provides resolvedContentColor) {
        Box(
            modifier = modifier
                .nipekGlass(
                    spec = spec,
                    state = state,
                    shape = shape,
                    height = height,
                    width = width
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
internal fun resolveNiPEKContentColor(
    explicit: Color,
    contrastMode: NiPEKGlassContrast
): Color {
    if (explicit != Color.Unspecified) return explicit
    val isDark = isSystemInDarkTheme()
    return when (contrastMode) {
        NiPEKGlassContrast.Dark -> Color(0xFFF8FAFC)
        NiPEKGlassContrast.Light -> Color(0xFF0F172A)
        NiPEKGlassContrast.Auto, NiPEKGlassContrast.Neutral -> {
            if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
        }
    }
}
