package glass.nipek.open

import android.animation.ValueAnimator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

@Composable
internal fun nipekMotionEnabled(reduceMotion: Boolean): Boolean {
    if (reduceMotion) return false
    var enabled by remember { mutableStateOf(ValueAnimator.areAnimatorsEnabled()) }
    DisposableEffect(Unit) {
        val listener = ValueAnimator.DurationScaleChangeListener { scale -> enabled = scale > 0f }
        ValueAnimator.registerDurationScaleChangeListener(listener)
        enabled = ValueAnimator.areAnimatorsEnabled()
        onDispose { ValueAnimator.unregisterDurationScaleChangeListener(listener) }
    }
    return enabled
}
