package glass.nipek.open

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
            tint = Color.Cyan
        }
        val spec = scope.toSpec()
        assertEquals(56.dp, scope.height)
        assertEquals(180.dp, scope.width)
        assertEquals(CircleShape, scope.shape)
        assertEquals(NiPEKGlassWeight.Heavy, spec.weight, 0.001f)
        assertEquals(22f, spec.frost, 0.001f)
        assertEquals(22f, spec.flost, 0.001f)
        assertEquals(Color.Cyan, spec.tint)
    }

    @Test
    fun cornerRadiiResolveForCircleRectangleAndRtl() {
        val density = Density(2f)
        val size = Size(200f, 100f)

        val rect = NiPEKCornerRadiiPx.resolve(RectangleShape, size, density, LayoutDirection.Ltr)
        assertEquals(NiPEKCornerRadiiPx.Zero, rect)

        val circle = NiPEKCornerRadiiPx.resolve(CircleShape, Size(100f, 100f), density, LayoutDirection.Ltr)
        assertEquals(50f, circle.topLeft, 0.01f)
        assertEquals(50f, circle.bottomRight, 0.01f)

        val asymShape = RoundedCornerShape(topStart = 12.dp, topEnd = 4.dp, bottomEnd = 8.dp, bottomStart = 2.dp)
        val ltr = NiPEKCornerRadiiPx.resolve(asymShape, size, density, LayoutDirection.Ltr)
        assertEquals(24f, ltr.topLeft, 0.01f)
        assertEquals(8f, ltr.topRight, 0.01f)
        assertEquals(16f, ltr.bottomRight, 0.01f)
        assertEquals(4f, ltr.bottomLeft, 0.01f)

        val rtl = NiPEKCornerRadiiPx.resolve(asymShape, size, density, LayoutDirection.Rtl)
        assertEquals(8f, rtl.topLeft, 0.01f)
        assertEquals(24f, rtl.topRight, 0.01f)
        assertEquals(4f, rtl.bottomRight, 0.01f)
        assertEquals(16f, rtl.bottomLeft, 0.01f)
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
    fun tintResolutionRequiresNoArrayAllocationOnScalarAccessors() {
        val spec = NiPEKGlassSpec(tint = Color(0.2f, 0.4f, 0.6f, 1f), tintAlpha = 0.3f)
        assertEquals(0.2f, NiPEKGlassShaderEngine.resolveTintRed(spec, isSystemDark = false), 0.001f)
        assertEquals(0.4f, NiPEKGlassShaderEngine.resolveTintGreen(spec, isSystemDark = false), 0.001f)
        assertEquals(0.6f, NiPEKGlassShaderEngine.resolveTintBlue(spec, isSystemDark = false), 0.001f)
        assertEquals(0.3f, NiPEKGlassShaderEngine.resolveTintAlpha(spec, isSystemDark = false), 0.001f)
    }
}
