package glass.nipek.open

import android.animation.ValueAnimator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/** Shares one platform listener while glass controls are in use. Main thread only. */
internal object GlassMotionSettings {
    private val observers = mutableSetOf<(Boolean) -> Unit>()
    private val listener = ValueAnimator.DurationScaleChangeListener { scale ->
        observers.toList().forEach { it(scale > 0f) }
    }

    fun observe(observer: (Boolean) -> Unit): () -> Unit {
        if (observers.isEmpty()) ValueAnimator.registerDurationScaleChangeListener(listener)
        observers.add(observer)
        observer(ValueAnimator.areAnimatorsEnabled())
        return {
            if (observers.remove(observer) && observers.isEmpty()) {
                ValueAnimator.unregisterDurationScaleChangeListener(listener)
            }
        }
    }
}

@Composable
internal fun nipekMotionEnabled(reduceMotion: Boolean): Boolean {
    if (reduceMotion) return false
    var enabled by remember { mutableStateOf(ValueAnimator.areAnimatorsEnabled()) }
    DisposableEffect(Unit) {
        val stopObserving = GlassMotionSettings.observe { enabled = it }
        onDispose { stopObserving() }
    }
    return enabled
}
