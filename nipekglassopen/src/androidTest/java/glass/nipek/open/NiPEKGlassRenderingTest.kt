package glass.nipek.open

import android.Manifest
import android.animation.ValueAnimator
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RenderNode
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.provider.Settings
import android.view.LayoutInflater
import android.view.PixelCopy
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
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
import androidx.compose.ui.geometry.Offset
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
import glass.nipek.open.test.R as TestR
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
    fun unspecifiedForegroundRetainsContrastOnAnOppositeThemeBackdrop(): Unit = launch().use { scenario ->
        val invert = mutableStateOf(false)
        lateinit var host: ComposeView
        scenario.onActivity { activity ->
            host = ComposeView(activity).apply {
                setContent {
                    val darkTheme = androidx.compose.foundation.isSystemInDarkTheme()
                    val opposite = darkTheme != invert.value
                    NiPEKGlassBackdrop(
                        modifier = Modifier.fillMaxSize(),
                        background = { Box(Modifier.matchParentSize().background(if (opposite) Color.White else Color.Black)) }
                    ) {
                        NiPEKGlassSurface(width = 120.dp, height = 100.dp) {}
                    }
                }
            }
            activity.setContentView(host)
        }
        var darkTheme = false
        scenario.onActivity { activity ->
            darkTheme = activity.resources.configuration.uiMode and 0x30 == 0x20
        }
        val foreground = if (darkTheme) 0xFFF8FAFC.toInt() else 0xFF0F172A.toInt()
        fun assertReadable(pixel: Int): Boolean {
            val textLuminance = AndroidColor.luminance(foreground)
            val backgroundLuminance = AndroidColor.luminance(pixel)
            return (maxOf(textLuminance, backgroundLuminance) + 0.05) /
                (minOf(textLuminance, backgroundLuminance) + 0.05) >= 4.5
        }
        assertSample(scenario, host, 60, 50, "Surface must be readable over the opposite theme") {
            assertReadable(it) && it != AndroidColor.WHITE && it != AndroidColor.BLACK
        }
        scenario.onActivity { invert.value = true }
        assertSample(scenario, host, 60, 50, "Matching background must remain readable", ::assertReadable)
    }

    @Test
    fun composeSamplesScaledAndRotatedBackdrops(): Unit = launch().use { scenario ->
        val scale = mutableStateOf(1f)
        val rotation = mutableStateOf(0f)
        lateinit var host: ComposeView
        scenario.onActivity { activity ->
            host = ComposeView(activity).apply {
                setContent {
                    val state = rememberNiPEKGlassState()
                    Box(Modifier.fillMaxSize()) {
                        Box(
                            Modifier.size(120.dp).graphicsLayer {
                                scaleX = scale.value
                                rotationZ = rotation.value
                                transformOrigin = if (rotationZ == 0f) {
                                    androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                                } else {
                                    androidx.compose.ui.graphics.TransformOrigin.Center
                                }
                            }.nipekGlassSource(state).drawBehind {
                                drawRect(Color.Red)
                                drawRect(Color.Blue, topLeft = Offset(size.width / 2f, 0f))
                            }
                        )
                        Box(Modifier.size(220.dp, 100.dp).background(Color.Yellow))
                        Box(Modifier.size(220.dp, 100.dp).nipekGlass(clearSpec, state = state))
                    }
                }
            }
            activity.setContentView(host)
        }
        assertPixel(scenario, host, 90, 50, AndroidColor.BLUE)
        scenario.onActivity { scale.value = 2f }
        assertPixel(scenario, host, 90, 50, AndroidColor.RED)
        assertPixel(scenario, host, 150, 50, AndroidColor.BLUE)
        scenario.onActivity {
            scale.value = 1f
            rotation.value = 180f
        }
        assertPixel(scenario, host, 90, 50, AndroidColor.RED)
        assertPixel(scenario, host, 30, 50, AndroidColor.BLUE)
    }

    @Test
    fun viewDrawsTintWhenUsingASoftwareCanvas(): Unit = launch().use { scenario ->
        scenario.onActivity { activity ->
            val glass = NiPEKGlassLayout(activity).apply {
                spec = NiPEKGlassSpec(baseColor = NiPEKGlassBaseColor.Tinted(Color.Red))
                layout(0, 0, 100, 100)
            }
            val bitmap = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
            glass.draw(android.graphics.Canvas(bitmap))
            val pixel = bitmap.getPixel(50, 50)
            assertTrue(AndroidColor.alpha(pixel) > 0)
            assertTrue(AndroidColor.red(pixel) > AndroidColor.green(pixel))
            bitmap.recycle()
        }
    }

    @Test
    fun outlinedTextReplacesTheRefractiveGlyphOnAndroid16(): Unit = launch().use { scenario ->
        org.junit.Assume.assumeTrue(android.os.Build.VERSION.SDK_INT >= 36)
        val key = "high_text_contrast_enabled"
        val resolver = instrumentation.targetContext.contentResolver
        val original = Settings.Secure.getString(resolver, key)
        lateinit var host: ComposeView
        try {
            writeSystemSetting { Settings.Secure.putString(resolver, key, "0") }
            scenario.onActivity { activity ->
                host = ComposeView(activity).apply {
                    setContent {
                        NiPEKGlassBackdrop(
                            modifier = Modifier.fillMaxSize(),
                            background = { Box(Modifier.matchParentSize().background(Color.Red)) }
                        ) {
                            Box(Modifier.size(80.dp).background(Color.Yellow))
                            NiPEKGlassText("█", clearSpec, width = 80.dp, height = 80.dp, fontSize = 52.sp)
                        }
                    }
                }
                activity.setContentView(host)
            }
            assertPixel(scenario, host, 10, 30, AndroidColor.RED)
            writeSystemSetting { Settings.Secure.putString(resolver, key, "1") }
            assertSample(scenario, host, 10, 30, "Text outline must use the platform text path") {
                val red = AndroidColor.red(it)
                val green = AndroidColor.green(it)
                val blue = AndroidColor.blue(it)
                maxOf(red, green, blue) - minOf(red, green, blue) <= 6
            }
        } finally {
            writeSystemSetting { Settings.Secure.putString(resolver, key, original) }
        }
    }

    @Test
    fun systemContrastUpdatesAttachedComposeAndViewSurfaces(): Unit = launch().use { scenario ->
        val resolver = instrumentation.targetContext.contentResolver
        val key = "contrast_level" // Android's color contrast setting. Production uses UiModeManager.
        val original = ParcelFileDescriptor.AutoCloseInputStream(
            instrumentation.uiAutomation.executeShellCommand("settings get secure $key")
        ).bufferedReader().use { it.readText().trim().takeUnless { value -> value == "null" } }
        lateinit var compose: ComposeView
        lateinit var glass: NiPEKGlassLayout
        fun setContrast(value: String?) = writeSystemSetting { Settings.Secure.putString(resolver, key, value) }
        try {
            setContrast("0.0")
            scenario.onActivity { activity ->
                val root = FrameLayout(activity).apply { setBackgroundColor(AndroidColor.RED) }
                compose = ComposeView(activity).apply {
                    setContent {
                        NiPEKGlassBackdrop(
                            modifier = Modifier.fillMaxSize(),
                            background = { Box(Modifier.matchParentSize().background(Color.Red)) }
                        ) {
                            NiPEKGlassSurface(spec = clearSpec, width = 86.dp, height = 86.dp, contentColor = Color.White) {}
                            Box(Modifier.offset(x = 96.dp).size(86.dp).nipekGlass(clearSpec))
                        }
                    }
                }
                root.addView(compose, FrameLayout.LayoutParams(-1, 250))
                glass = NiPEKGlassLayout(activity).apply {
                    spec = clearSpec
                    addView(TextView(activity).apply {
                        text = "Glass label"
                        setTextColor(AndroidColor.WHITE)
                    })
                }
                root.addView(glass, FrameLayout.LayoutParams(250, 250).apply { topMargin = 250 })
                activity.setContentView(root)
            }
            assertPixel(scenario, compose, 38, 42, AndroidColor.RED)
            assertPixel(scenario, compose, 134, 42, AndroidColor.RED)
            assertPixel(scenario, glass, 38, 42, AndroidColor.RED)

            setContrast("1.0")
            assertPixel(scenario, compose, 38, 42, AndroidColor.BLACK)
            assertPixel(scenario, compose, 134, 42, 0xFF757575.toInt())
            assertPixel(scenario, glass, 38, 42, AndroidColor.BLACK)

            setContrast("0.0")
            assertPixel(scenario, compose, 38, 42, AndroidColor.RED)
            assertPixel(scenario, compose, 134, 42, AndroidColor.RED)
            assertPixel(scenario, glass, 38, 42, AndroidColor.RED)
        } finally {
            setContrast(original)
        }
    }

    @Test
    fun disablingSystemAnimationsRestoresButtonScaleDuringPress(): Unit = withAnimationsEnabled { scenario, setScale ->
        lateinit var button: NiPEKGlassButtonView
        scenario.onActivity { activity ->
            button = NiPEKGlassButtonView(activity).apply { scaleX = 0.8f }
            activity.setContentView(button)
            button.isPressed = true
        }
        assertEventually {
            var expanded = false
            scenario.onActivity { expanded = button.scaleX > 0.8f }
            expanded
        }
        setScale(0f)
        assertEventually {
            var staticPress = false
            scenario.onActivity {
                staticPress = button.scaleX == 0.8f && button.renderingSpec.lightIntensity > button.spec.lightIntensity
            }
            staticPress
        }
        scenario.onActivity {
            button.isPressed = false
            assertEquals(0.8f, button.scaleX, 0f)
            assertEquals(button.spec, button.renderingSpec)
        }
    }

    @Test
    fun composeAdaptsEachGlassToItsLiveBackdropAndHonorsExplicitTint(): Unit = launch().use { scenario ->
        val swapped = mutableStateOf(false)
        val rightBaseColor = mutableStateOf<NiPEKGlassBaseColor>(NiPEKGlassBaseColor.System)
        val adaptiveSpec = NiPEKGlassSpec(frost = 0f, refraction = 0f, dispersion = 0f, lightIntensity = 0f)
        val glassDraws = AtomicInteger()
        lateinit var compose: ComposeView
        scenario.onActivity { activity ->
            compose = ComposeView(activity).apply {
                setContent {
                    NiPEKGlassBackdrop(modifier = Modifier.fillMaxSize(), background = {
                        Box(Modifier.matchParentSize().graphicsLayer().drawBehind {
                            drawRect(if (swapped.value) Color.White else Color.Black)
                            drawRect(
                                if (swapped.value) Color.Black else Color.White,
                                topLeft = Offset(104.dp.toPx(), 0f)
                            )
                            // Both center pixels are identical, so their tint must come from the
                            // surrounding area under each control.
                            for (x in listOf(42.dp, 154.dp)) {
                                drawRect(
                                    Color(0xFF808080),
                                    topLeft = Offset(x.toPx(), 42.dp.toPx()),
                                    size = Size(12.dp.toPx(), 12.dp.toPx())
                                )
                            }
                        })
                    }) {
                        Box(Modifier.size(96.dp).graphicsLayer().drawWithContent {
                            glassDraws.incrementAndGet()
                            drawContent()
                        }.nipekGlass(adaptiveSpec))
                        Box(Modifier.offset(x = 112.dp).size(96.dp).nipekGlass(
                            clearSpec.copy(tint = Color.Green, baseColor = rightBaseColor.value)
                        ))
                    }
                }
            }
            activity.setContentView(compose)
        }

        assertPixel(scenario, compose, 48, 48, 0xFF646464.toInt(), tolerance = 1)
        assertPixel(scenario, compose, 160, 48, 0xFF9C9C9C.toInt(), tolerance = 1)
        val drawsBeforeSwap = glassDraws.get()
        scenario.onActivity { swapped.value = true }
        assertPixel(scenario, compose, 48, 48, 0xFF9C9C9C.toInt(), tolerance = 1)
        assertPixel(scenario, compose, 160, 48, 0xFF646464.toInt(), tolerance = 1)
        assertEquals(drawsBeforeSwap, glassDraws.get())
        scenario.onActivity { rightBaseColor.value = NiPEKGlassBaseColor.Tinted(Color.Red) }
        assertPixel(scenario, compose, 160, 48, 0xFF9C6464.toInt(), tolerance = 1)
        scenario.onActivity { swapped.value = false }
        assertPixel(scenario, compose, 160, 48, 0xFF9C6464.toInt(), tolerance = 1)
    }

    @Test
    fun viewAdaptsToBackdropChangesWithFrostEnabled(): Unit = launch().use { scenario ->
        lateinit var source: View
        lateinit var glass: NiPEKGlassLayout
        scenario.onActivity { activity ->
            val container = FrameLayout(activity)
            source = View(activity).apply { setBackgroundColor(0xFF404040.toInt()) }
            container.addView(source, FrameLayout.LayoutParams(-1, -1))
            glass = NiPEKGlassLayout(activity).apply {
                spec = NiPEKGlassSpec(lightIntensity = 0f)
            }
            container.addView(glass, FrameLayout.LayoutParams(360, 360))
            activity.setContentView(container)
        }
        assertPixel(scenario, glass, 50, 50, 0xFF303030.toInt(), tolerance = 1)
        scenario.onActivity { source.setBackgroundColor(0xFF808080.toInt()) }
        assertPixel(scenario, glass, 50, 50, 0xFF808080.toInt(), tolerance = 2)
        scenario.onActivity { source.setBackgroundColor(0xFFBFBFBF.toInt()) }
        assertPixel(scenario, glass, 50, 50, 0xFFCFCFCF.toInt(), tolerance = 1)
    }

    @Test
    fun viewXmlAcceptsSystemAndTintedBaseColors() {
        val layout = LayoutInflater.from(instrumentation.context)
            .inflate(TestR.layout.nipek_glass_base_colors, null) as FrameLayout
        val system = layout.getChildAt(0) as NiPEKGlassLayout
        val tinted = layout.getChildAt(1) as NiPEKGlassLayout
        val button = layout.getChildAt(2) as NiPEKGlassButtonView
        assertEquals(Color.Green, button.spec.tint)
        assertEquals(0.965f, button.pressedScale, 0f)
        assertTrue(button.reduceMotion)
        assertEquals(NiPEKGlassBaseColor.System, system.spec.baseColor)
        assertEquals(NiPEKGlassBaseColor.Tinted(Color(0x803366FF)), tinted.spec.baseColor)
    }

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
    fun detachingPressedButtonRestoresScaleAndKeepsTheUpdatedSpec(): Unit = withAnimationsEnabled { scenario, _ ->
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
            var expanded = false
            scenario.onActivity { expanded = button.scaleX > 0.8f }
            expanded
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

    private fun writeSystemSetting(write: () -> Boolean) {
        val automation = instrumentation.uiAutomation
        automation.adoptShellPermissionIdentity(Manifest.permission.WRITE_SECURE_SETTINGS)
        try {
            assertTrue(write())
        } finally {
            automation.dropShellPermissionIdentity()
        }
    }

    private fun withAnimationsEnabled(block: (ActivityScenario<NiPEKGlassTestActivity>, (Float) -> Unit) -> Unit) {
        val resolver = instrumentation.targetContext.contentResolver
        val key = Settings.Global.ANIMATOR_DURATION_SCALE
        val originalSetting = Settings.Global.getString(resolver, key)
        val originalScale = originalSetting?.toFloatOrNull() ?: ValueAnimator.getDurationScale()
        fun setScale(value: Float) {
            writeSystemSetting { Settings.Global.putFloat(resolver, key, value) }
            assertEventually { ValueAnimator.getDurationScale() == value }
        }
        try {
            launch().use {
                setScale(1f)
                block(it, ::setScale)
            }
        } finally {
            // Some releases keep the last effective scale when the stored setting is removed.
            setScale(originalScale)
            writeSystemSetting { Settings.Global.putString(resolver, key, originalSetting) }
        }
    }

    private fun assertPixel(
        scenario: ActivityScenario<NiPEKGlassTestActivity>,
        view: View,
        xDp: Int,
        yDp: Int,
        expected: Int,
        tolerance: Int = 0
    ) {
        assertSample(scenario, view, xDp, yDp, "Expected ${expected.toUInt().toString(16)}") { actual ->
            (0..24 step 8).all { shift ->
                kotlin.math.abs(((actual ushr shift) and 255) - ((expected ushr shift) and 255)) <= tolerance
            }
        }
    }

    private fun assertSample(
        scenario: ActivityScenario<NiPEKGlassTestActivity>,
        view: View,
        xDp: Int,
        yDp: Int,
        message: String,
        matches: (Int) -> Boolean
    ) {
        var sampledColor: Int? = null
        assertEventually({ "$message; sampled ${sampledColor?.toUInt()?.toString(16)}" }) {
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
            sampledColor?.let(matches) == true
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
