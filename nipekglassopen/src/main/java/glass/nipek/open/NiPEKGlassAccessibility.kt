package glass.nipek.open

import android.app.UiModeManager
import android.content.Context
import android.os.Build
import android.view.accessibility.AccessibilityManager
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext

internal data class GlassAccessibilitySettings(
    val highContrast: Boolean = false,
    val outlineText: Boolean = false
)

/** Shares the system callbacks while any glass surfaces are attached or composed. Main thread only. */
internal object NiPEKGlassAccessibility {
    private val observers = mutableSetOf<(GlassAccessibilitySettings) -> Unit>()
    private var modeManager: UiModeManager? = null
    private var stopObservingText: (() -> Unit)? = null
    private var settings = GlassAccessibilitySettings()
    private val contrastListener = UiModeManager.ContrastChangeListener {
        publish(settings.copy(highContrast = (modeManager?.contrast ?: 0f) > 0f))
    }

    fun current(context: Context): GlassAccessibilitySettings {
        if (observers.isNotEmpty()) return settings
        return GlassAccessibilitySettings(
            highContrast = (context.getSystemService(UiModeManager::class.java)?.contrast ?: 0f) > 0f,
            outlineText = Build.VERSION.SDK_INT >= 36 && outlineTextEnabled(context)
        )
    }

    fun observe(context: Context, observer: (GlassAccessibilitySettings) -> Unit): () -> Unit {
        if (observers.isEmpty()) {
            val app = context.applicationContext ?: context
            val manager = app.getSystemService(UiModeManager::class.java)
            modeManager = manager
            manager?.addContrastChangeListener(app.mainExecutor, contrastListener)
            settings = GlassAccessibilitySettings(highContrast = (manager?.contrast ?: 0f) > 0f)
            if (Build.VERSION.SDK_INT >= 36) {
                stopObservingText = observeOutlineText(app) { publish(settings.copy(outlineText = it)) }
            }
        }
        observers.add(observer)
        observer(settings)
        return {
            observers.remove(observer)
            if (observers.isEmpty()) {
                modeManager?.removeContrastChangeListener(contrastListener)
                modeManager = null
                stopObservingText?.invoke()
                stopObservingText = null
            }
        }
    }

    private fun publish(value: GlassAccessibilitySettings) {
        if (settings == value) return
        settings = value
        observers.toList().forEach { it(value) }
    }

    @RequiresApi(36)
    private fun outlineTextEnabled(context: Context): Boolean =
        context.getSystemService(AccessibilityManager::class.java)?.isHighContrastTextEnabled == true

    @RequiresApi(36)
    private fun observeOutlineText(context: Context, onChange: (Boolean) -> Unit): (() -> Unit)? {
        val manager = context.getSystemService(AccessibilityManager::class.java) ?: return null
        val listener = AccessibilityManager.HighContrastTextStateChangeListener {
            onChange(manager.isHighContrastTextEnabled)
        }
        manager.addHighContrastTextStateChangeListener(context.mainExecutor, listener)
        onChange(manager.isHighContrastTextEnabled)
        return { manager.removeHighContrastTextStateChangeListener(listener) }
    }
}

@Composable
internal fun rememberGlassAccessibility(): GlassAccessibilitySettings {
    val context = LocalContext.current
    var settings by remember(context) { mutableStateOf(NiPEKGlassAccessibility.current(context)) }
    DisposableEffect(context) {
        val stopObserving = NiPEKGlassAccessibility.observe(context) { settings = it }
        onDispose { stopObserving() }
    }
    return settings
}

// A small margin protects the threshold when half precision and 8-bit output round the result.
internal fun contrastLuminanceLimit(foreground: Color): Float {
    if (foreground == Color.Unspecified) return -1f
    val luminance = foreground.convert(ColorSpaces.Srgb).luminance()
    return if (luminance >= 0.179f) {
        ((luminance + 0.05f) / 4.55f - 0.05f).coerceIn(0f, 1f)
    } else {
        1f + (4.55f * (luminance + 0.05f) - 0.05f).coerceIn(0f, 1f)
    }
}

internal fun contrastSurfaceColor(foreground: Color): Color = when {
    // At this luminance both pure black and pure white have a contrast ratio above 4.5:1.
    foreground == Color.Unspecified -> Color(0xFF757575)
    foreground.convert(ColorSpaces.Srgb).luminance() >= 0.179f -> Color.Black
    else -> Color.White
}
