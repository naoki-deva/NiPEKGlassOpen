package glass.nipek.open

import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NiPEKGlassShaderInstrumentedTest {
    @Test
    fun ellipticalCornersRetainBothAxes() {
        val rounded = androidx.compose.ui.geometry.RoundRect(
            rect = androidx.compose.ui.geometry.Rect(0f, 0f, 200f, 100f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(50f, 25f)
        )
        val radii = NiPEKCornerRadiiPx.fromOutline(
            androidx.compose.ui.graphics.Outline.Rounded(rounded), Size(200f, 100f)
        )
        assertEquals(50f, radii.topLeft, 0f)
        assertEquals(25f, radii.topLeftY, 0f)
    }

    @Test
    fun agslShaderCompilesAndBuildsRenderEffect() {
        val shader = NiPEKGlassShaderEngine.createShader()
        val effect = NiPEKGlassShaderEngine.buildRenderEffect(
            shader = shader,
            spec = NiPEKGlassSpec.Default,
            originX = 48f,
            originY = 48f,
            widthPx = 300f,
            heightPx = 300f,
            layerWidthPx = 396f,
            layerHeightPx = 396f,
            cornerRadii = NiPEKCornerRadiiPx(150f, 150f, 150f, 150f),
            density = 3f,
            isSystemDark = false
        )
        assertNotNull(effect)
    }

    @Test
    fun shaderAcceptsOnePixelGlass() {
        val effect = NiPEKGlassShaderEngine.buildRenderEffect(
            shader = NiPEKGlassShaderEngine.createShader(),
            spec = NiPEKGlassSpec.Default,
            originX = 24f,
            originY = 24f,
            widthPx = 1f,
            heightPx = 2f,
            layerWidthPx = 49f,
            layerHeightPx = 50f,
            cornerRadii = NiPEKCornerRadiiPx.Zero,
            density = 1f,
            isSystemDark = false
        )
        assertNotNull(effect)
    }

    @Test
    fun asymmetricOpticalCornersMatchComposeOutline() {
        val size = Size(200f, 100f)
        val density = Density(2f)
        val shape = RoundedCornerShape(topStart = 12.dp, topEnd = 4.dp, bottomEnd = 8.dp, bottomStart = 2.dp)
        val absolute = AbsoluteRoundedCornerShape(topLeft = 12.dp, topRight = 4.dp, bottomRight = 8.dp, bottomLeft = 2.dp)
        val leftToRight = NiPEKCornerRadiiPx(8f, 16f, 24f, 4f)
        val rightToLeft = NiPEKCornerRadiiPx(24f, 4f, 8f, 16f)

        assertEquals(leftToRight, NiPEKCornerRadiiPx.resolve(shape, size, density, LayoutDirection.Ltr))
        assertEquals(rightToLeft, NiPEKCornerRadiiPx.resolve(shape, size, density, LayoutDirection.Rtl))
        assertEquals(leftToRight, NiPEKCornerRadiiPx.resolve(absolute, size, density, LayoutDirection.Rtl))
    }
}
