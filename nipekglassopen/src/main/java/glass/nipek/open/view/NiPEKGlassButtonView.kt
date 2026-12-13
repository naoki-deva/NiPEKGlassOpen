package glass.nipek.open.view

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.animation.TimeInterpolator
import android.content.Context
import android.util.AttributeSet
import android.widget.Button
import android.view.animation.DecelerateInterpolator
import glass.nipek.open.GlassMotionSettings
import glass.nipek.open.R
import glass.nipek.open.NiPEKGlassSpec
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

private val PressInterpolator = DecelerateInterpolator()
private val ReleaseSpring = TimeInterpolator { fraction ->
    if (fraction >= 1f) 1f else {
        val angle = 10.5f * fraction
        1f - exp(-5.5f * fraction) * (cos(angle) + (5.5f / 10.5f) * sin(angle))
    }
}

/**
 * Interactive NiPEK Glass button container for Android View / XML layouts.
 * Provides elastic scale feedback and specular intensity feedback on touch without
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
    private var systemMotionEnabled = true
    private var stopObservingMotion: (() -> Unit)? = null
    private val motionEnabled: Boolean get() = systemMotionEnabled && !reduceMotion

    /** Visual scale at full press. Set to 0.965 to restore the 1.0.0 appearance. */
    var pressedScale: Float = 1.2f
        set(value) {
            val next = if (value.isFinite()) value.coerceIn(0.1f, 2f) else 1.2f
            if (field == next) return
            field = next
            if (pressProgress != 0f) applyPressProgress(pressProgress)
        }

    /** Keeps resting dimensions during press while preserving optical feedback. */
    var reduceMotion: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            if (isAttachedToWindow) synchronizeMotion()
        }

    init {
        isClickable = true
        isFocusable = true
        val minimumTarget = (48f * resources.displayMetrics.density + 0.5f).toInt()
        minimumWidth = maxOf(minimumWidth, minimumTarget)
        minimumHeight = maxOf(minimumHeight, minimumTarget)
        if (attrs != null || defStyleAttr != 0) {
            val values = context.obtainStyledAttributes(attrs, R.styleable.NiPEKGlassButtonView, defStyleAttr, 0)
            try {
                pressedScale = values.getFloat(R.styleable.NiPEKGlassButtonView_nipekPressedScale, 1.2f)
                reduceMotion = values.getBoolean(R.styleable.NiPEKGlassButtonView_nipekReduceMotion, false)
            } finally {
                values.recycle()
            }
        }
    }

    private fun synchronizeMotion() {
        if (motionEnabled && pressProgress != 0f) applyPressProgress(pressProgress)
        animatePress(isEnabled && isPressed)
    }

    override fun getAccessibilityClassName(): CharSequence = Button::class.java.name

    override val renderingSpec: NiPEKGlassSpec
        get() {
            val base = super.renderingSpec
            val opticalPress = pressProgress.coerceIn(0f, 1f)
            if (!isEnabled) return base.copy(lightIntensity = base.lightIntensity * 0.55f, depth = base.depth * 0.7f)
            return if (opticalPress == 0f && !isFocused) base else base.copy(
                lightIntensity = base.lightIntensity + 18f * opticalPress + if (isFocused) 12f else 0f,
                depth = (base.depth * (1f - 0.15f * opticalPress)).coerceAtLeast(0f)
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
        stopObservingMotion = GlassMotionSettings.observe { enabled ->
            systemMotionEnabled = enabled
            synchronizeMotion()
        }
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
            duration = if (pressed) 140L else 280L
            interpolator = if (pressed) PressInterpolator else ReleaseSpring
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
        val scale = if (motionEnabled) 1f + (pressedScale - 1f) * progress else 1f
        scaleX = restingScaleX * scale
        scaleY = restingScaleY * scale
        invalidate()
    }

    override fun onDetachedFromWindow() {
        stopObservingMotion?.invoke()
        stopObservingMotion = null
        pressAnimator?.cancel()
        if (pressProgress != 0f) applyPressProgress(0f)
        super.onDetachedFromWindow()
    }
}
