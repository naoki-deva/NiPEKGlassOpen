package glass.nipek.open.view

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.animation.DecelerateInterpolator

/**
 * Interactive NiPEK Glass button container for Android View / XML layouts.
 * Provides smooth physical scale compression and specular intensity feedback on touch without
 * resting-value drift across rapid repeated taps.
 */
class NiPEKGlassButtonView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : NiPEKGlassLayout(context, attrs, defStyleAttr) {

    private var restingIntensity: Float = spec.lightIntensity
    private var restingDepth: Float = spec.depth
    private var isPressAnimating: Boolean = false
    private var pressAnimator: ValueAnimator? = null

    init {
        isClickable = true
        isFocusable = true
        restingIntensity = spec.lightIntensity
        restingDepth = spec.depth
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled) return super.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!isPressAnimating) {
                    restingIntensity = spec.lightIntensity
                    restingDepth = spec.depth
                }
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
        isPressAnimating = true
        var wasCancelled = false
        val startProgress = ((1f - scaleX) / 0.035f).coerceIn(0f, 1f)
        val targetProgress = if (pressed) 1f else 0f
        pressAnimator = ValueAnimator.ofFloat(startProgress, targetProgress).apply {
            duration = if (pressed) 110L else 180L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                val p = anim.animatedValue as Float
                val s = 1f - 0.035f * p
                scaleX = s
                scaleY = s
                spec = spec.copy(
                    lightIntensity = restingIntensity + 18f * p,
                    depth = (restingDepth * (1f - 0.15f * p)).coerceAtLeast(0f)
                )
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationCancel(animation: Animator) {
                    wasCancelled = true
                }

                override fun onAnimationEnd(animation: Animator) {
                    if (!wasCancelled && !pressed) {
                        isPressAnimating = false
                    }
                }
            })
            start()
        }
    }

    override fun onDetachedFromWindow() {
        pressAnimator?.cancel()
        isPressAnimating = false
        super.onDetachedFromWindow()
    }
}
