package glass.nipek.open

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NiPEKGlassSpecTest {

    @Test
    fun officialDefaultsMatchNiPEKGuidelines() {
        val spec = NiPEKGlassSpec.Default
        assertEquals(-45f, spec.lightAngle, 0.001f)
        assertEquals(80f, spec.lightIntensity, 0.001f)
        assertEquals(71f, spec.refraction, 0.001f)
        assertEquals(20f, spec.depth, 0.001f)
        assertEquals(50f, spec.dispersion, 0.001f)
        assertEquals(12f, spec.frost, 0.001f)
        assertEquals(12f, spec.flost, 0.001f)
        assertEquals(0f, spec.splay, 0.001f)
        assertEquals(1.0f, spec.weight, 0.001f)
    }

    @Test
    fun dslScopeUpdatesFrostFlostHeightAndWeight() {
        val scope = NiPEKGlassScope().apply {
            height = 56.dp
            width = 180.dp
            weight = NiPEKGlassWeight.Heavy
            flost = 22f
            shape = CircleShape
            baseColor = NiPEKGlassBaseColor.Tinted(Color.Cyan)
        }
        val spec = scope.toSpec()
        assertEquals(56.dp, scope.height)
        assertEquals(180.dp, scope.width)
        assertEquals(CircleShape, scope.shape)
        assertEquals(NiPEKGlassWeight.Heavy, spec.weight, 0.001f)
        assertEquals(22f, spec.frost, 0.001f)
        assertEquals(22f, spec.flost, 0.001f)
        assertEquals(NiPEKGlassBaseColor.Tinted(Color.Cyan), spec.baseColor)
    }

    @Test
    fun cornerRadiiResolveForCircleAndRectangle() {
        val density = Density(2f)
        val size = Size(200f, 100f)

        val rect = NiPEKCornerRadiiPx.resolve(RectangleShape, size, density, LayoutDirection.Ltr)
        assertEquals(NiPEKCornerRadiiPx.Zero, rect)

        val circle = NiPEKCornerRadiiPx.resolve(CircleShape, Size(100f, 100f), density, LayoutDirection.Ltr)
        assertEquals(50f, circle.topLeft, 0.01f)
        assertEquals(50f, circle.bottomRight, 0.01f)
    }

    @Test
    fun automaticContrastPreservesLegacyAndExplicitMaterialChoices() {
        assertTrue(NiPEKGlassShaderEngine.allowsAutomaticContrast(NiPEKGlassSpec.Default))
        assertTrue(!NiPEKGlassShaderEngine.allowsAutomaticContrast(NiPEKGlassSpec(tintAlpha = 0f)))
        assertTrue(!NiPEKGlassShaderEngine.allowsAutomaticContrast(
            NiPEKGlassSpec(baseColor = NiPEKGlassBaseColor.Tinted(Color.Red))
        ))
        assertTrue(contrastLuminanceLimit(Color.Black) > 1f)
        assertTrue(contrastLuminanceLimit(Color.White) in 0f..1f)
    }

    @Test
    fun invalidNumbersUseDefaultsWithoutChangingOtherOptics() {
        val expected = NiPEKGlassSpec(weight = NiPEKGlassWeight.Heavy, tint = Color.Cyan)
        val spec = expected.copy(
            lightAngle = Float.NaN,
            lightIntensity = Float.POSITIVE_INFINITY,
            refraction = Float.NEGATIVE_INFINITY,
            depth = Float.NaN,
            dispersion = Float.NaN,
            frost = Float.POSITIVE_INFINITY,
            splay = Float.NEGATIVE_INFINITY,
            tintAlpha = Float.POSITIVE_INFINITY,
            specularBorderWidth = Float.POSITIVE_INFINITY.dp
        )
        assertEquals(expected, spec.forRendering())
    }

    @Test
    fun shaderEngineScalesBlurAndTightPaddingSafely() {
        val density = 3f
        assertEquals(0f, NiPEKGlassShaderEngine.frostToBlurRadiusPx(0f, density), 0.001f)
        assertTrue(NiPEKGlassShaderEngine.frostToBlurRadiusPx(12f, density) > 20f)

        val padDefault = NiPEKGlassShaderEngine.computePaddingPx(NiPEKGlassSpec.Default, density)
        assertTrue(padDefault in 16..160)

        val padExtreme = NiPEKGlassShaderEngine.computePaddingPx(
            NiPEKGlassSpec(frost = 200f, refraction = 200f, depth = 80f, splay = 50f),
            density
        )
        assertEquals(160, padExtreme)
    }

    @Test
    @Suppress("DEPRECATION")
    fun tintResolutionUsesExplicitColorAndAlpha() {
        val spec = NiPEKGlassSpec(tint = Color(0.2f, 0.4f, 0.6f, 1f), tintAlpha = 0.3f)
        assertEquals(spec.tint, NiPEKGlassShaderEngine.resolveBaseTintColor(spec, isSystemDark = false))
        assertEquals(0.3f, NiPEKGlassShaderEngine.resolveTintAlpha(spec, isSystemDark = false), 0.001f)
    }

    @Test
    fun explicitBaseColorTakesPrecedenceOverLegacySettings() {
        val legacy = NiPEKGlassSpec(tint = Color.Green, tintAlpha = 0f, contrastMode = NiPEKGlassContrast.Dark)
        val system = legacy.copy(baseColor = NiPEKGlassBaseColor.System)
        val color = Color.Blue.copy(alpha = 0.5f)
        val tinted = legacy.copy(baseColor = NiPEKGlassBaseColor.Tinted(color))

        assertTrue(NiPEKGlassShaderEngine.usesAdaptiveBase(NiPEKGlassSpec.Default))
        assertTrue(NiPEKGlassShaderEngine.usesAdaptiveBase(system))
        assertTrue(!NiPEKGlassShaderEngine.usesAdaptiveBase(tinted))
        assertEquals(color, NiPEKGlassShaderEngine.resolveBaseTintColor(tinted, isSystemDark = true))
        val systemAlpha = NiPEKGlassShaderEngine.resolveTintAlpha(system, isSystemDark = false)
        assertTrue(systemAlpha > 0f)
        assertEquals(systemAlpha * 0.5f, NiPEKGlassShaderEngine.resolveTintAlpha(tinted, isSystemDark = true), 0.001f)
    }
}
