package glass.nipek.open

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NiPEKGlassShaderInstrumentedTest {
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
}
