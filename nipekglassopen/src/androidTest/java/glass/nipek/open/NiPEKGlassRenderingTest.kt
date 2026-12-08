package glass.nipek.open

import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RenderNode
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import glass.nipek.open.view.NiPEKGlassButtonView
import glass.nipek.open.view.NiPEKGlassLayout
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

class NiPEKGlassTestActivity : ComponentActivity()

@RunWith(AndroidJUnit4::class)
class NiPEKGlassRenderingTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val clearSpec = NiPEKGlassSpec(
        frost = 0f, refraction = 0f, dispersion = 0f, lightIntensity = 0f, tintAlpha = 0f
    )

    @Test
    fun composeResamplesLiveAndReplacementSourcesWithAsymmetricCorners(): Unit = launch().use { scenario ->
        val color = mutableStateOf(Color.Red)
        val useAlternate = mutableStateOf(false)
        val showAlternate = mutableStateOf(true)
        val glassDraws = AtomicInteger()
        lateinit var compose: ComposeView
        scenario.onActivity { activity ->
            compose = ComposeView(activity).apply {
                setContent {
                    val primary = rememberNiPEKGlassState()
                    val alternate = rememberNiPEKGlassState()
                    Box(Modifier.fillMaxSize()) {
                        Box(Modifier.size(80.dp, 160.dp).graphicsLayer().nipekGlassSource(primary)
                            .drawBehind { drawRect(color.value) })
                        if (showAlternate.value) {
                            Box(Modifier.size(80.dp, 160.dp).graphicsLayer().nipekGlassSource(alternate)
                                .background(Color.Blue))
                        }
                        Box(Modifier.size(80.dp, 160.dp).background(Color.Yellow))
                        Box(Modifier.size(80.dp).graphicsLayer().drawWithContent {
                            glassDraws.incrementAndGet()
                            drawContent()
                        }.nipekGlass(
                            spec = clearSpec,
                            state = if (useAlternate.value) alternate else primary,
                            shape = RoundedCornerShape(topStart = 30.dp)
                        ))
                        NiPEKGlassProvider(defaultSpec = clearSpec) {
                            NiPEKGlassText(
                                text = "█",
                                modifier = Modifier.offset(y = 80.dp),
                                state = primary,
                                width = 80.dp,
                                height = 80.dp,
                                frost = 0f,
                                refraction = 0f,
                                dispersion = 0f,
                                lightIntensity = 0f,
                                fontSize = 52.sp
                            )
                        }
                    }
                }
            }
            activity.setContentView(compose)
        }

        assertPixel(scenario, compose, 40, 40, AndroidColor.RED)
        assertPixel(scenario, compose, 2, 78, AndroidColor.RED)
        assertPixel(scenario, compose, 2, 2, AndroidColor.YELLOW)
        assertPixel(scenario, compose, 10, 110, AndroidColor.RED)
        val drawsBeforeUpdate = glassDraws.get()
        scenario.onActivity { color.value = Color.Green }
        assertPixel(scenario, compose, 40, 40, AndroidColor.GREEN)
        assertPixel(scenario, compose, 10, 110, AndroidColor.GREEN)
        assertEquals(drawsBeforeUpdate, glassDraws.get())
        scenario.onActivity { color.value = Color.Transparent }
        assertPixel(scenario, compose, 40, 40, AndroidColor.YELLOW)

        scenario.onActivity { useAlternate.value = true }
        assertPixel(scenario, compose, 40, 40, AndroidColor.BLUE)
        scenario.onActivity { showAlternate.value = false }
        assertPixel(scenario, compose, 40, 40, AndroidColor.YELLOW)
    }

    @Test
    fun viewSamplesSiblingsAndReplacesAndUpdatesAnExplicitBackdrop(): Unit = launch().use { scenario ->
        lateinit var container: FrameLayout
        lateinit var source: View
        lateinit var glass: NiPEKGlassLayout
        scenario.onActivity { activity ->
            container = FrameLayout(activity)
            fun addSource(color: Int) = View(activity).apply {
                setBackgroundColor(color)
                container.addView(this, FrameLayout.LayoutParams(-1, -1))
            }
            source = addSource(AndroidColor.BLUE)
            addSource(AndroidColor.RED)
            glass = NiPEKGlassLayout(activity).apply { spec = clearSpec }
            container.addView(glass, FrameLayout.LayoutParams(-1, -1))
            activity.setContentView(container)
        }

        assertPixel(scenario, glass, 40, 40, AndroidColor.RED)
        scenario.onActivity { glass.setBackdropView(source) }
        assertPixel(scenario, glass, 40, 40, AndroidColor.BLUE)
        scenario.onActivity { source.setBackgroundColor(AndroidColor.GREEN) }
        assertPixel(scenario, glass, 40, 40, AndroidColor.GREEN)
        scenario.onActivity { container.removeView(source) }
        assertPixel(scenario, glass, 40, 40, AndroidColor.RED)
    }

    @Test
    fun changingCornerStateUpdatesOpticsAtTheSameSize(): Unit = launch().use { scenario ->
        val rounded = mutableStateOf(true)
        val shape = object : Shape {
            override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) =
                RoundedCornerShape(if (rounded.value) 32.dp else 0.dp).createOutline(size, layoutDirection, density)
        }
        lateinit var compose: ComposeView
        scenario.onActivity { activity ->
            compose = ComposeView(activity).apply {
                setContent {
                    NiPEKGlassBackdrop(background = { Box(Modifier.fillMaxSize().background(Color.Red)) }) {
                        Box(Modifier.size(80.dp).background(Color.Yellow))
                        Box(Modifier.size(80.dp).nipekGlass(clearSpec, shape = shape))
                    }
                }
            }
            activity.setContentView(compose)
        }

        assertPixel(scenario, compose, 40, 40, AndroidColor.RED)
        assertPixel(scenario, compose, 3, 3, AndroidColor.YELLOW)
        scenario.onActivity { rounded.value = false }
        assertPixel(scenario, compose, 3, 3, AndroidColor.RED)
    }

    @Test
    fun viewTracksScaledSourceWithStationaryOrigin(): Unit = launch().use { scenario ->
        lateinit var source: View
        lateinit var glass: NiPEKGlassLayout
        scenario.onActivity { activity ->
            val container = FrameLayout(activity)
            source = object : View(activity) {
                private val paint = Paint().apply { color = AndroidColor.RED }
                override fun onDraw(canvas: Canvas) {
                    canvas.drawColor(AndroidColor.BLUE)
                    canvas.drawRect(0f, 0f, 30 * resources.displayMetrics.density, height.toFloat(), paint)
                }
            }
            source.pivotX = 0f
            container.addView(source, FrameLayout.LayoutParams(-1, -1))
            val cover = View(activity).apply { setBackgroundColor(AndroidColor.YELLOW) }
            container.addView(cover, FrameLayout.LayoutParams(-1, -1))
            glass = NiPEKGlassLayout(activity).apply {
                spec = clearSpec
                setBackdropView(source)
            }
            container.addView(glass, FrameLayout.LayoutParams(250, 250))
            activity.setContentView(container)
        }
        assertPixel(scenario, glass, 45, 40, AndroidColor.BLUE)
        scenario.onActivity { source.scaleX = 2f }
        assertPixel(scenario, glass, 45, 40, AndroidColor.RED)
    }

    @Test
    fun backdropCaptureSkipsSiblingsOutsideThePaddedSample(): Unit = launch().use { scenario ->
        var outsideDraws = 0
        var insideDraws = 0
        lateinit var glass: NiPEKGlassLayout
        scenario.onActivity { activity ->
            val container = FrameLayout(activity)
            repeat(12) {
                val sibling = object : View(activity) {
                    override fun draw(canvas: Canvas) {
                        outsideDraws++
                        super.draw(canvas)
                    }
                }
                container.addView(sibling, FrameLayout.LayoutParams(40, 40).apply { leftMargin = 600 })
            }
            val inside = object : View(activity) {
                override fun draw(canvas: Canvas) {
                    insideDraws++
                    canvas.drawColor(AndroidColor.GREEN)
                }
            }
            container.addView(inside, FrameLayout.LayoutParams(250, 250))
            glass = NiPEKGlassLayout(activity).apply { spec = clearSpec }
            container.addView(glass, FrameLayout.LayoutParams(250, 250))
            activity.setContentView(container)
        }
        assertPixel(scenario, glass, 40, 40, AndroidColor.GREEN)
        scenario.onActivity {
            outsideDraws = 0
            insideDraws = 0
            glass.invalidateGlass()
            val node = RenderNode("capture")
            val canvas = node.beginRecording(glass.width, glass.height)
            try {
                glass.draw(canvas)
            } finally {
                node.endRecording()
                node.discardDisplayList()
            }
            assertEquals(1, insideDraws)
            assertEquals(0, outsideDraws)
        }
    }

    @Test
    fun detachingPressedButtonRestoresScaleAndKeepsTheUpdatedSpec(): Unit = launch().use { scenario ->
        lateinit var container: FrameLayout
        lateinit var button: NiPEKGlassButtonView
        scenario.onActivity { activity ->
            container = FrameLayout(activity)
            activity.setContentView(container)
            button = NiPEKGlassButtonView(activity).apply {
                scaleX = 0.8f
                scaleY = 0.9f
                spec = clearSpec
            }
            container.addView(button, FrameLayout.LayoutParams(200, 120))
            button.isPressed = true
        }
        assertEventually {
            var compressed = false
            scenario.onActivity { compressed = button.scaleX < 0.8f }
            compressed
        }
        scenario.onActivity {
            button.updateSpec { depth = 35f }
            assertEquals(35f, button.spec.depth, 0f)
            assertTrue(button.renderingSpec.depth < 35f)
            container.removeView(button)
            assertEquals(0.8f, button.scaleX, 0f)
            assertEquals(0.9f, button.scaleY, 0f)
            assertEquals(button.spec, button.renderingSpec)
        }
    }

    private fun launch(): ActivityScenario<NiPEKGlassTestActivity> =
        ActivityScenario.launch(Intent(instrumentation.context, NiPEKGlassTestActivity::class.java))

    private fun assertPixel(
        scenario: ActivityScenario<NiPEKGlassTestActivity>,
        view: View,
        xDp: Int,
        yDp: Int,
        expected: Int
    ) {
        var sampledColor: Int? = null
        assertEventually({ "Expected ${expected.toUInt().toString(16)}; sampled ${sampledColor?.toUInt()?.toString(16)}" }) {
            val result = AtomicInteger(-1)
            val copied = CountDownLatch(1)
            val bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
            scenario.onActivity { activity ->
                val location = IntArray(2)
                view.getLocationInWindow(location)
                val density = view.resources.displayMetrics.density
                val x = location[0] + (xDp * density).toInt()
                val y = location[1] + (yDp * density).toInt()
                PixelCopy.request(activity.window, Rect(x, y, x + 1, y + 1), bitmap, {
                    result.set(it)
                    copied.countDown()
                }, Handler(Looper.getMainLooper()))
            }
            assertTrue(copied.await(2, TimeUnit.SECONDS))
            if (result.get() == PixelCopy.SUCCESS) sampledColor = bitmap.getPixel(0, 0)
            bitmap.recycle()
            sampledColor == expected
        }
    }

    private fun assertEventually(message: () -> String = { "Condition was not met" }, condition: () -> Boolean) {
        repeat(30) {
            if (condition()) return
            Thread.sleep(30)
        }
        assertTrue(message(), condition())
    }
}
