package glass.nipek.open.view

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.util.AttributeSet
import android.widget.Button
import android.view.animation.DecelerateInterpolator
import glass.nipek.open.NiPEKGlassSpec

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

    private var pressAnimator: ValueAnimator? = null
    private var pressProgress = 0f
    private var pressTarget = 0f
    private var restingScaleX = 1f
    private var restingScaleY = 1f
    private var motionEnabled = true
    private val durationListener = ValueAnimator.DurationScaleChangeListener { scale ->
        val enabled = scale > 0f
        if (motionEnabled != enabled) {
            motionEnabled = enabled
            if (enabled) {
                if (pressProgress != 0f) applyPressProgress(pressProgress)
            } else {
                animatePress(isEnabled && isPressed)
            }
        }
    }

    init {
        isClickable = true
        isFocusable = true
    }

    override fun getAccessibilityClassName(): CharSequence = Button::class.java.name

    override val renderingSpec: NiPEKGlassSpec
        get() {
            val base = super.renderingSpec
            return if (pressProgress == 0f) base else base.copy(
                lightIntensity = base.lightIntensity + 18f * pressProgress,
                depth = (base.depth * (1f - 0.15f * pressProgress)).coerceAtLeast(0f)
            )
        }

    override fun drawableStateChanged() {
        super.drawableStateChanged()
        if (isAttachedToWindow) {
            animatePress(isEnabled && isPressed)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        ValueAnimator.registerDurationScaleChangeListener(durationListener)
        motionEnabled = ValueAnimator.areAnimatorsEnabled()
        animatePress(isEnabled && isPressed)
    }

    private fun animatePress(pressed: Boolean) {
        val target = if (pressed) 1f else 0f
        if (motionEnabled && pressAnimator != null && pressTarget == target) return
        pressAnimator?.cancel()
        if (pressProgress == target) {
            if (!motionEnabled && target != 0f) applyPressProgress(target)
            return
        }

        if (pressProgress == 0f) {
            restingScaleX = scaleX
            restingScaleY = scaleY
        }
        if (!motionEnabled) {
            applyPressProgress(target)
            return
        }
        pressTarget = target
        pressAnimator = ValueAnimator.ofFloat(pressProgress, target).apply {
            duration = if (pressed) 110L else 180L
            interpolator = DecelerateInterpolator()
            addUpdateListener { animator -> applyPressProgress(animator.animatedValue as Float) }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    pressAnimator = null
                }
            })
        }
        pressAnimator?.start()
    }

    private fun applyPressProgress(progress: Float) {
        pressProgress = progress
        val scale = if (motionEnabled) 1f - 0.035f * progress else 1f
        scaleX = restingScaleX * scale
        scaleY = restingScaleY * scale
        invalidate()
    }

    override fun onDetachedFromWindow() {
        ValueAnimator.unregisterDurationScaleChangeListener(durationListener)
        pressAnimator?.cancel()
        if (pressProgress != 0f) applyPressProgress(0f)
        super.onDetachedFromWindow()
    }
}
