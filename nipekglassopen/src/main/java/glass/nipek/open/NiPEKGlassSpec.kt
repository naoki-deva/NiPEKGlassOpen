@file:Suppress("DEPRECATION") // Keep the legacy constructor, copy, and DSL paths working.

package glass.nipek.open

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Official NiPEK Design System specification defaults for NiPEK Glass.
 *
 * Values correspond directly to the NiPEK Glass guidelines:
 * - Light angle: -45°
 * - Light intensity: 80%
 * - Refraction: 71
 * - Depth: 20
 * - Dispersion: 50
 * - Flost (Figma label: Frost): 12
 * - Splay: 0
 */
object NiPEKGlassDefaults {
    const val LIGHT_ANGLE: Float = -45f
    const val LIGHT_INTENSITY: Float = 80f
    const val REFRACTION: Float = 71f
    const val DEPTH: Float = 20f
    const val DISPERSION: Float = 50f
    const val FROST: Float = 12f
    const val FLOST: Float = FROST
    const val SPLAY: Float = 0f
    const val WEIGHT: Float = 1.0f

    val DefaultShape: Shape = RoundedCornerShape(16.dp)
}

/**
 * Preset optical weights (surface mass, rim thickness, and scattering presence)
 * for NiPEK Glass surfaces. Developers can use these presets or pass any custom [Float] weight.
 */
object NiPEKGlassWeight {
    const val Hairline: Float = 0.45f
    const val Light: Float = 0.7f
    const val Regular: Float = 1.0f
    const val Medium: Float = 1.25f
    const val Heavy: Float = 1.6f
}

/**
 * Foreground color presets. Legacy material APIs also use this to select the base color.
 */
enum class NiPEKGlassContrast {
    /** Uses the theme for foreground color and the local backdrop for the material. */
    Auto,
    /** Optimized for light surfaces / dark foreground text and icons. */
    Light,
    /** Optimized for dark surfaces / light foreground text and icons. */
    Dark,
    /** Uses the theme for foreground color and a light veil in legacy material APIs. */
    Neutral
}

/** Controls the base color of the glass material. */
@Immutable
sealed interface NiPEKGlassBaseColor {
    /** Uses the average brightness of the backdrop behind this surface. */
    data object System : NiPEKGlassBaseColor

    /** Applies [color] to the glass. Its alpha scales the material's tint strength. */
    @Immutable
    data class Tinted(val color: Color) : NiPEKGlassBaseColor {
        init {
            require(color != Color.Unspecified) { "A tinted glass base requires a specified color." }
        }
    }
}

/**
 * Immutable optical specification for a NiPEK Glass surface.
 *
 * @property lightAngle Direction of light hitting the glass in degrees (default `-45f`).
 *   Consistent across all glass surfaces on the same screen.
 * @property lightIntensity Strength of specular highlights and directional shading in percent (default `80f`).
 * @property refraction Strength of background optical refraction through the glass (default `71f`).
 * @property depth Apparent physical thickness and edge bevel volume (default `20f`).
 * @property dispersion Chromatic wavelength separation on refracted edges (default `50f`).
 * @property frost Background diffusion / frosted blur degree, called "Flost" in NiPEK docs and "Frost" in Figma (default `12f`).
 * @property splay Optical effect spread inside the surface boundary (default `0f`).
 * @property weight Optical glass weight scaling surface mass, specular edge weight, and scattering presence (default `1.0f`).
 * @property baseColor Base color mode. Omit it to use [NiPEKGlassBaseColor.System] with default
 *   legacy arguments. An explicit mode takes precedence over all legacy base-color settings.
 * @property specularBorderWidth Optional override for the directional specular rim width in dp; [Dp.Unspecified] derives it from [weight] and [depth].
 */
@Immutable
data class NiPEKGlassSpec(
    val lightAngle: Float = NiPEKGlassDefaults.LIGHT_ANGLE,
    val lightIntensity: Float = NiPEKGlassDefaults.LIGHT_INTENSITY,
    val refraction: Float = NiPEKGlassDefaults.REFRACTION,
    val depth: Float = NiPEKGlassDefaults.DEPTH,
    val dispersion: Float = NiPEKGlassDefaults.DISPERSION,
    val frost: Float = NiPEKGlassDefaults.FROST,
    val splay: Float = NiPEKGlassDefaults.SPLAY,
    val weight: Float = NiPEKGlassDefaults.WEIGHT,
    @Deprecated("Set baseColor to NiPEKGlassBaseColor.Tinted(color) to color the material.")
    val tint: Color = Color.Unspecified,
    @Deprecated("Use the alpha channel of NiPEKGlassBaseColor.Tinted to scale tint strength.")
    val tintAlpha: Float = Float.NaN,
    val specularBorderWidth: Dp = Dp.Unspecified,
    @Deprecated("Use baseColor for the material and contentColor for foreground color.")
    val contrastMode: NiPEKGlassContrast = NiPEKGlassContrast.Auto,
    val baseColor: NiPEKGlassBaseColor? = null
) {
    @Deprecated("Binary compatibility", level = DeprecationLevel.HIDDEN)
    constructor(
        lightAngle: Float = NiPEKGlassDefaults.LIGHT_ANGLE,
        lightIntensity: Float = NiPEKGlassDefaults.LIGHT_INTENSITY,
        refraction: Float = NiPEKGlassDefaults.REFRACTION,
        depth: Float = NiPEKGlassDefaults.DEPTH,
        dispersion: Float = NiPEKGlassDefaults.DISPERSION,
        frost: Float = NiPEKGlassDefaults.FROST,
        splay: Float = NiPEKGlassDefaults.SPLAY,
        weight: Float = NiPEKGlassDefaults.WEIGHT,
        tint: Color = Color.Unspecified,
        tintAlpha: Float = Float.NaN,
        specularBorderWidth: Dp = Dp.Unspecified,
        contrastMode: NiPEKGlassContrast = NiPEKGlassContrast.Auto
    ) : this(
        lightAngle, lightIntensity, refraction, depth, dispersion, frost, splay, weight,
        tint, tintAlpha, specularBorderWidth, contrastMode, baseColor = null
    )

    @Deprecated("Binary compatibility", level = DeprecationLevel.HIDDEN)
    fun copy(
        lightAngle: Float = this.lightAngle,
        lightIntensity: Float = this.lightIntensity,
        refraction: Float = this.refraction,
        depth: Float = this.depth,
        dispersion: Float = this.dispersion,
        frost: Float = this.frost,
        splay: Float = this.splay,
        weight: Float = this.weight,
        tint: Color = this.tint,
        tintAlpha: Float = this.tintAlpha,
        specularBorderWidth: Dp = this.specularBorderWidth,
        contrastMode: NiPEKGlassContrast = this.contrastMode
    ): NiPEKGlassSpec = copy(
        lightAngle, lightIntensity, refraction, depth, dispersion, frost, splay, weight,
        tint, tintAlpha, specularBorderWidth, contrastMode, baseColor = this.baseColor
    )

    /**
     * NiPEK Design System documentation alias for [frost].
     */
    val flost: Float
        get() = frost

    fun copyWithFlost(
        flost: Float = this.frost,
        lightAngle: Float = this.lightAngle,
        lightIntensity: Float = this.lightIntensity,
        refraction: Float = this.refraction,
        depth: Float = this.depth,
        dispersion: Float = this.dispersion,
        splay: Float = this.splay,
        weight: Float = this.weight,
        tint: Color = this.tint,
        tintAlpha: Float = this.tintAlpha,
        specularBorderWidth: Dp = this.specularBorderWidth,
        contrastMode: NiPEKGlassContrast = this.contrastMode
    ): NiPEKGlassSpec = copy(
        lightAngle = lightAngle,
        lightIntensity = lightIntensity,
        refraction = refraction,
        depth = depth,
        dispersion = dispersion,
        frost = flost,
        splay = splay,
        weight = weight,
        tint = tint,
        tintAlpha = tintAlpha,
        specularBorderWidth = specularBorderWidth,
        contrastMode = contrastMode
    )

    companion object {
        /** Exact NiPEK Glass specification (`-45°, 80%, 71, 20, 50, Frost/Flost=12, Splay=0`). */
        val Default: NiPEKGlassSpec = NiPEKGlassSpec()

        /** Lower Flost/Frost for clearer background pass-through. */
        val Clear: NiPEKGlassSpec = NiPEKGlassSpec(
            frost = 4f,
            weight = NiPEKGlassWeight.Light
        )

        /** Higher Flost/Frost for elevated active pills, overlays, and dense backgrounds. */
        val Frosted: NiPEKGlassSpec = NiPEKGlassSpec(
            frost = 26f,
            weight = NiPEKGlassWeight.Medium
        )

        /** Lightweight subtle glass surface. */
        val Subtle: NiPEKGlassSpec = NiPEKGlassSpec(
            frost = 8f,
            weight = NiPEKGlassWeight.Light
        )

        /** Prominent heavy glass surface for primary floating controls and sheets. */
        val Prominent: NiPEKGlassSpec = NiPEKGlassSpec(
            frost = 20f,
            weight = NiPEKGlassWeight.Heavy
        )

        fun fromFlost(
            flost: Float = NiPEKGlassDefaults.FLOST,
            weight: Float = NiPEKGlassDefaults.WEIGHT,
            refraction: Float = NiPEKGlassDefaults.REFRACTION,
            depth: Float = NiPEKGlassDefaults.DEPTH,
            dispersion: Float = NiPEKGlassDefaults.DISPERSION,
            lightAngle: Float = NiPEKGlassDefaults.LIGHT_ANGLE,
            lightIntensity: Float = NiPEKGlassDefaults.LIGHT_INTENSITY,
            splay: Float = NiPEKGlassDefaults.SPLAY,
            tint: Color = Color.Unspecified,
            contrastMode: NiPEKGlassContrast = NiPEKGlassContrast.Auto
        ): NiPEKGlassSpec = NiPEKGlassSpec(
            lightAngle = lightAngle,
            lightIntensity = lightIntensity,
            refraction = refraction,
            depth = depth,
            dispersion = dispersion,
            frost = flost,
            splay = splay,
            weight = weight,
            tint = tint,
            contrastMode = contrastMode
        )
    }
}

internal fun NiPEKGlassSpec.forRendering(): NiPEKGlassSpec {
    if (lightAngle.isFinite() && lightIntensity.isFinite() && refraction.isFinite() &&
        depth.isFinite() && dispersion.isFinite() && frost.isFinite() && splay.isFinite() &&
        weight.isFinite() && !tintAlpha.isInfinite() && !specularBorderWidth.value.isInfinite()
    ) {
        return this
    }
    return copy(
        lightAngle = lightAngle.takeIf(Float::isFinite) ?: NiPEKGlassDefaults.LIGHT_ANGLE,
        lightIntensity = lightIntensity.takeIf(Float::isFinite) ?: NiPEKGlassDefaults.LIGHT_INTENSITY,
        refraction = refraction.takeIf(Float::isFinite) ?: NiPEKGlassDefaults.REFRACTION,
        depth = depth.takeIf(Float::isFinite) ?: NiPEKGlassDefaults.DEPTH,
        dispersion = dispersion.takeIf(Float::isFinite) ?: NiPEKGlassDefaults.DISPERSION,
        frost = frost.takeIf(Float::isFinite) ?: NiPEKGlassDefaults.FROST,
        splay = splay.takeIf(Float::isFinite) ?: NiPEKGlassDefaults.SPLAY,
        weight = weight.takeIf(Float::isFinite) ?: NiPEKGlassDefaults.WEIGHT,
        tintAlpha = tintAlpha.takeUnless(Float::isInfinite) ?: Float.NaN,
        specularBorderWidth = specularBorderWidth.takeUnless { it.value.isInfinite() } ?: Dp.Unspecified
    )
}

/**
 * Mutable DSL scope for concise customization of NiPEK Glass layout and optical properties.
 *
 * Example:
 * ```kotlin
 * Modifier.nipekGlass {
 *     height = 56.dp
 *     weight = NiPEKGlassWeight.Medium
 *     frost = 16f
 * }
 * ```
 */
class NiPEKGlassScope internal constructor(
    initialSpec: NiPEKGlassSpec = NiPEKGlassSpec.Default,
    initialShape: Shape = NiPEKGlassDefaults.DefaultShape
) {
    var width: Dp = Dp.Unspecified
    var height: Dp = Dp.Unspecified
    var shape: Shape = initialShape
    var weight: Float = initialSpec.weight
    var frost: Float = initialSpec.frost
    var flost: Float
        get() = frost
        set(value) {
            frost = value
        }
    var lightAngle: Float = initialSpec.lightAngle
    var lightIntensity: Float = initialSpec.lightIntensity
    var refraction: Float = initialSpec.refraction
    var depth: Float = initialSpec.depth
    var dispersion: Float = initialSpec.dispersion
    var splay: Float = initialSpec.splay
    /** See [NiPEKGlassSpec.baseColor]. */
    var baseColor: NiPEKGlassBaseColor? = initialSpec.baseColor
    @Deprecated("Set baseColor to NiPEKGlassBaseColor.Tinted(color) to color the material.")
    var tint: Color = initialSpec.tint
    @Deprecated("Use the alpha channel of NiPEKGlassBaseColor.Tinted to scale tint strength.")
    var tintAlpha: Float = initialSpec.tintAlpha
    var specularBorderWidth: Dp = initialSpec.specularBorderWidth
    @Deprecated("Use baseColor for the material and contentColor for foreground color.")
    var contrastMode: NiPEKGlassContrast = initialSpec.contrastMode

    fun toSpec(): NiPEKGlassSpec = NiPEKGlassSpec(
        lightAngle = lightAngle,
        lightIntensity = lightIntensity,
        refraction = refraction,
        depth = depth,
        dispersion = dispersion,
        frost = frost,
        splay = splay,
        weight = weight,
        tint = tint,
        tintAlpha = tintAlpha,
        specularBorderWidth = specularBorderWidth,
        contrastMode = contrastMode,
        baseColor = baseColor
    )
}
