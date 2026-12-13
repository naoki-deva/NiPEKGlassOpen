package glass.nipek.open

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.onNodeWithText
import glass.nipek.compat.PublishedGlassConsumer
import glass.nipek.compat.publishedGlassSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.math.abs

class NiPEKGlassComponentsTest {
    @get:Rule
    val compose = createAndroidComposeRule<NiPEKGlassTestActivity>()

    @Test
    fun appCompiledAgainstPublishedArtifactRunsWithTheCandidate() {
        var clicks = 0
        compose.setContent { PublishedGlassConsumer { clicks++ } }
        compose.onNodeWithText("Published consumer").performClick()
        compose.runOnIdle {
            assertEquals(1, clicks)
            assertEquals(20f, publishedGlassSpec().frost, 0f)
            assertEquals(0.125f, publishedGlassSpec().tintAlpha, 0f)
        }
    }

    @Test
    fun buttonsExposeTheirRoleAndBlockRepeatActionsWhileLoading() {
        var loading by mutableStateOf(false)
        var clicks = 0
        compose.setContent {
            Column {
                NiPEKGlassButton(
                    text = "Reset",
                    onClick = { clicks++ },
                    modifier = Modifier.testTag("reset")
                )
                NiPEKGlassGradientButton(
                    text = "Save",
                    onClick = { clicks++ },
                    modifier = Modifier.testTag("save"),
                    loading = loading,
                    reduceMotion = true
                )
            }
        }

        val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
        compose.onNodeWithTag("reset").assert(isButton).assertIsEnabled().performClick()
        val save = compose.onNodeWithTag("save")
        save.assert(isButton).assertIsEnabled().performClick()
        val restingBounds = save.fetchSemanticsNode().boundsInRoot
        compose.runOnIdle { loading = true }
        assertEquals(restingBounds, save.fetchSemanticsNode().boundsInRoot)
        save.assertIsNotEnabled().assert(
            SemanticsMatcher.expectValue(
                SemanticsProperties.StateDescription,
                compose.activity.getString(R.string.nipek_glass_loading)
            )
        )
        save.performTouchInput {
            down(center)
            up()
        }
        compose.runOnIdle {
            assertEquals(2, clicks)
            loading = false
        }
        save.assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(3, clicks) }
    }

    @Test
    fun buttonScalesOnPressWithoutChangingItsLayoutAndRespectsReducedMotion() {
        var reduceMotion by mutableStateOf(false)
        lateinit var content: LayoutCoordinates
        compose.setContent {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                NiPEKGlassButton(
                    spec = NiPEKGlassSpec.Default,
                    onClick = {},
                    modifier = Modifier.testTag("button"),
                    reduceMotion = reduceMotion
                ) {
                    Box(Modifier.size(24.dp).onGloballyPositioned { content = it })
                }
            }
        }
        fun scale() = compose.runOnIdle {
            val left = content.localToRoot(Offset.Zero).x
            val right = content.localToRoot(Offset(content.size.width.toFloat(), 0f)).x
            (right - left) / content.size.width
        }

        val button = compose.onNodeWithTag("button")
        val restingBounds = button.fetchSemanticsNode().boundsInRoot
        button.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(1.2f, scale(), 0.02f)
        assertEquals(restingBounds, button.fetchSemanticsNode().boundsInRoot)
        button.performTouchInput { up() }
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(1f, scale(), 0.02f)
        compose.runOnIdle { reduceMotion = true }
        button.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(1f, scale(), 0.02f)
        button.performTouchInput { up() }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun navigationRemainsKeyboardOperableWithLargeLabelsInANarrowContainer() {
        var selected by mutableIntStateOf(0)
        lateinit var inputMode: InputModeManager
        compose.setContent {
            inputMode = LocalInputModeManager.current
            val largeText = Density(LocalDensity.current.density, fontScale = 2f)
            CompositionLocalProvider(LocalDensity provides largeText) {
                NiPEKGlassNavigationBar(
                    items = listOf("Home", "Saved", "Search", "Settings", "About").map { label ->
                        NiPEKGlassNavItem(label) {}
                    },
                    selectedIndex = selected,
                    onSelect = { selected = it },
                    modifier = Modifier.width(260.dp),
                    style = NiPEKGlassNavigationBarStyle(showLabels = true, reduceMotion = true)
                )
            }
        }
        compose.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }
        val saved = compose.onNodeWithContentDescription("Saved")
        saved.performSemanticsAction(SemanticsActions.RequestFocus)
        saved.assertIsFocused().performKeyInput { pressKey(Key.Enter) }
        saved.assertIsSelected()
    }

    @Test
    fun navigationExpandsOnHoldAndCommitsTheRtlDestinationOnlyOnRelease() {
        var selected by mutableIntStateOf(0)
        var selections = 0
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    NiPEKGlassNavigationBar(
                        items = listOf(
                            NiPEKGlassNavItem("Home") {},
                            NiPEKGlassNavItem("Search") {},
                            NiPEKGlassNavItem("Settings") {}
                        ),
                        selectedIndex = selected,
                        onSelect = {
                            selected = it
                            selections++
                        },
                        modifier = Modifier.testTag("navigation").width(IntrinsicSize.Min).height(IntrinsicSize.Max),
                        style = NiPEKGlassNavigationBarStyle(reduceMotion = true)
                    )
                }
            }
        }

        compose.onNodeWithContentDescription("Home").assertIsSelected()
        compose.onNodeWithContentDescription("Search").performTouchInput {
            down(center)
            up()
        }
        compose.onNodeWithContentDescription("Search").assertIsSelected()

        val bar = compose.onNodeWithTag("navigation")
        val collapsed = bar.fetchSemanticsNode().boundsInRoot
        bar.performTouchInput { down(center) }
        compose.waitUntil(timeoutMillis = 4_000) {
            val expanded = bar.fetchSemanticsNode().boundsInRoot
            expanded.width > collapsed.width && expanded.height > collapsed.height
        }

        bar.performTouchInput { moveTo(Offset(center.x / 4f, center.y)) }
        compose.runOnIdle {
            assertEquals(1, selected)
            assertEquals(1, selections)
        }
        bar.performTouchInput { up() }
        compose.onNodeWithContentDescription("Settings").assertIsSelected()
        compose.runOnIdle { assertEquals(2, selections) }
        compose.waitUntil(timeoutMillis = 4_000) {
            bar.fetchSemanticsNode().boundsInRoot.width == collapsed.width
        }

        bar.performTouchInput { down(center) }
        compose.waitUntil(timeoutMillis = 4_000) { bar.fetchSemanticsNode().boundsInRoot.width > collapsed.width }
        bar.performTouchInput {
            moveTo(Offset(center.x * 1.7f, center.y))
            cancel()
        }
        compose.waitUntil(timeoutMillis = 4_000) { bar.fetchSemanticsNode().boundsInRoot.width == collapsed.width }
        compose.onNodeWithContentDescription("Settings").assertIsSelected()
        compose.runOnIdle { assertEquals(2, selections) }
    }

    @Test
    fun navigationIndicatorTracksTheFingerAndSettlesFromTheReleasePosition() {
        var selected by mutableIntStateOf(0)
        val clear = NiPEKGlassSpec(lightIntensity = 0f, tintAlpha = 0f)
        compose.setContent {
            Box(
                Modifier.fillMaxSize().background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                NiPEKGlassNavigationBar(
                    items = listOf(
                        NiPEKGlassNavItem("Home") {},
                        NiPEKGlassNavItem("Search") {},
                        NiPEKGlassNavItem("Settings") {}
                    ),
                    selectedIndex = selected,
                    onSelect = { selected = it },
                    modifier = Modifier.testTag("navigation"),
                    style = NiPEKGlassNavigationBarStyle(
                        baseSpec = clear,
                        selectedSpec = clear.copy(tint = Color.Red, tintAlpha = 0.65f)
                    )
                )
            }
        }

        val bar = compose.onNodeWithTag("navigation")
        fun indicatorCenterX(): Float {
            val bounds = bar.fetchSemanticsNode().boundsInRoot
            val pixels = bar.captureToImage().toPixelMap()
            val middle = pixels.height / 2
            val tinted = (0 until pixels.width).filter { x ->
                val color = pixels[x, middle]
                color.red - color.green > 0.25f
            }
            assertTrue("The indicator should be visible", tinted.isNotEmpty())
            return bounds.left + (tinted.first() + tinted.last()) / 2f
        }

        val compactWidth = bar.fetchSemanticsNode().boundsInRoot.width
        bar.performTouchInput { down(center) }
        compose.waitUntil(timeoutMillis = 4_000) {
            bar.fetchSemanticsNode().boundsInRoot.width > compactWidth
        }
        compose.mainClock.advanceTimeBy(1_000)
        val expanded = bar.fetchSemanticsNode().boundsInRoot
        val fingerX = expanded.width * 0.74f
        bar.performTouchInput { moveTo(Offset(fingerX, center.y)) }
        val draggedCenter = indicatorCenterX()
        assertEquals(expanded.left + fingerX, draggedCenter, 2f)
        compose.onNodeWithContentDescription("Home").assertIsSelected()

        compose.mainClock.autoAdvance = false
        try {
            bar.performTouchInput { up() }
            repeat(2) {
                compose.mainClock.advanceTimeByFrame()
                val center = indicatorCenterX()
                assertTrue(
                    "The indicator jumped away from the release position: $center",
                    abs(center - draggedCenter) < expanded.width * 0.08f
                )
            }
        } finally {
            compose.mainClock.autoAdvance = true
        }
        compose.onNodeWithContentDescription("Settings").assertIsSelected()
    }

    @Test
    fun gradientColorsTheRimAndLeavesTheGlassCenterClear() {
        compose.setContent {
            val clear = NiPEKGlassSpec(
                frost = 0f, refraction = 0f, dispersion = 0f, lightIntensity = 0f, tintAlpha = 0f
            )
            NiPEKGlassBackdrop(background = { Box(Modifier.fillMaxSize().background(Color.White)) }) {
                NiPEKGlassGradientButton(
                    onClick = {},
                    modifier = Modifier.testTag("gradient"),
                    gradient = NiPEKGlassButtonGradient(Color.Red, Color.Blue, edgeOpacity = 0.85f),
                    spec = clear,
                    width = 160.dp,
                    height = 56.dp
                ) {}
            }
        }
        val pixels = compose.onNodeWithTag("gradient").captureToImage().toPixelMap()
        val halfWidth = pixels.width / 2
        val halfHeight = pixels.height / 2
        val inset = (pixels.height * 0.08f).toInt().coerceAtLeast(1)
        val start = pixels[inset, halfHeight]
        val end = pixels[pixels.width - 1 - inset, halfHeight]
        val center = pixels[halfWidth, halfHeight]

        assertTrue("Start rim should be red: $start", start.red - start.blue > 0.25f)
        assertTrue("End rim should be blue: $end", end.blue - end.red > 0.25f)
        assertTrue("The center should remain white: $center", minOf(center.red, center.green, center.blue) > 0.97f)
    }
}
