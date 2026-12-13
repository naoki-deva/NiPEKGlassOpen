package glass.nipek.benchmark

import android.graphics.Point
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GlassFrameTiming {
    @get:Rule
    val benchmark = MacrobenchmarkRule()

    @Test fun oneSurface() = measureBackdropChanges("1")
    @Test fun fiveSurfaces() = measureBackdropChanges("5")
    @Test fun twentySurfaces() = measureBackdropChanges("20")

    private fun measureBackdropChanges(count: String) {
        benchmark.measureRepeated(
            packageName = "com.example.nipekglassopen",
            metrics = listOf(FrameTimingMetric()),
            compilationMode = CompilationMode.Full(),
            iterations = 5,
            setupBlock = {
                startActivityAndWait()
                val diagnostics = checkNotNull(device.wait(Until.findObject(By.desc("Diagnostics")), 5_000))
                diagnostics.click()
                clickText(count)
            }
        ) {
            repeat(6) {
                clickText("Swap")
                clickText("Loading")
            }
            val x = device.displayWidth / 2
            device.swipe(x, device.displayHeight * 3 / 4, x, device.displayHeight / 2, 18)
            device.swipe(x, device.displayHeight / 2, x, device.displayHeight * 3 / 4, 18)
        }
    }

    @Test
    fun dragNavigationAndChangeFlost() {
        benchmark.measureRepeated(
            packageName = "com.example.nipekglassopen",
            metrics = listOf(FrameTimingMetric()),
            compilationMode = CompilationMode.Full(),
            iterations = 5,
            setupBlock = { startActivityAndWait() }
        ) {
            val from = checkNotNull(device.wait(Until.findObject(By.desc("Spec")), 5_000)).visibleCenter
            val to = checkNotNull(device.wait(Until.findObject(By.desc("Diagnostics")), 5_000)).visibleCenter
            // The first segment holds position long enough to expand the navigation bar.
            device.swipe(arrayOf(from, Point(from), to), 120)
            val slider = checkNotNull(device.wait(
                Until.findObject(By.clazz("android.widget.SeekBar")), 5_000
            )).visibleBounds
            device.swipe(slider.left + 8, slider.centerY(), slider.right - 8, slider.centerY(), 60)
            device.waitForIdle()
        }
    }

    private fun MacrobenchmarkScope.clickText(text: String) {
        val element = checkNotNull(device.wait(Until.findObject(By.text(text)), 5_000)) {
            "Missing sample control: $text"
        }
        element.click()
    }
}
