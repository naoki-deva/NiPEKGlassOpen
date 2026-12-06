package glass.nipek.open.view

import android.animation.ValueAnimator
import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.animation.DecelerateInterpolator

/**
 * Interactive NiPEK Glass button container for Android View / XML layouts.
 * Provides smooth physical scale compression and specular intensity feedback on touch.
 */
class NiPEKGlassButtonView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : NiPEKGlassLayout(context, attrs, defStyleAttr) {

    private var baseIntensity: Float = spec.lightIntensity
    private var baseDepth: Float = spec.depth
    private var pressAnimator: ValueAnimator? = null

    init {
        isClickable = true
        isFocusable = true
        baseIntensity = spec.lightIntensity
        baseDepth = spec.depth
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled) return super.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                baseIntensity = spec.lightIntensity
                baseDepth = spec.depth
                animatePress(pressed = true)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                animatePress(pressed = false)
            }
        }
        return super.onTouchEvent(event)
    }

    private fun animatePress(pressed: Boolean) {
        pressAnimator?.cancel()
        val startProgress = (1f - scaleX) / 0.035f
        val targetProgress = if (pressed) 1f else 0f
        pressAnimator = ValueAnimator.ofFloat(startProgress.coerceIn(0f, 1f), targetProgress).apply {
            duration = if (pressed) 110L else 180L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                val p = anim.animatedValue as Float
                val s = 1f - 0.035f * p
                scaleX = s
                scaleY = s
                spec = spec.copy(
                    lightIntensity = baseIntensity + 18f * p,
                    depth = (baseDepth * (1f - 0.15f * p)).coerceAtLeast(0f)
                )
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        pressAnimator?.cancel()
        super.onDetachedFromWindow()
    }
}
