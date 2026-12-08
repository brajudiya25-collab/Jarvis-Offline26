package com.example.jarvisoffline.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.core.content.ContextCompat
import com.example.jarvisoffline.R

/**
 * A sci-fi "arc reactor" style HUD indicator with four animated states:
 * IDLE (slow pulse), LISTENING (fast pulse + outer sweep), THINKING
 * (rotating segmented ring), SPEAKING (rapid core flicker synced to a
 * simulated amplitude wave).
 */
class ArcReactorView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    enum class State { IDLE, LISTENING, THINKING, SPEAKING }

    private var currentState: State = State.IDLE

    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 6f
    }
    private val sweepPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 10f
        strokeCap = Paint.Cap.ROUND
    }

    private val colorIdle = ContextCompat.getColor(context, R.color.arc_core_idle)
    private val colorListening = ContextCompat.getColor(context, R.color.arc_core_listening)
    private val colorThinking = ContextCompat.getColor(context, R.color.arc_core_thinking)
    private val colorSpeaking = ContextCompat.getColor(context, R.color.arc_core_speaking)
    private val colorRing = ContextCompat.getColor(context, R.color.arc_ring)

    private var pulsePhase = 0f
    private var rotationPhase = 0f
    private var speakFlicker = 0f

    private var pulseAnimator: ValueAnimator? = null
    private var rotationAnimator: ValueAnimator? = null
    private var speakAnimator: ValueAnimator? = null

    init {
        startPulseAnimator(durationMillis = 2200L)
    }

    fun setState(newState: State) {
        if (currentState == newState) return
        currentState = newState

        rotationAnimator?.cancel()
        speakAnimator?.cancel()
        pulseAnimator?.cancel()

        when (newState) {
            State.IDLE -> startPulseAnimator(durationMillis = 2200L)
            State.LISTENING -> {
                startPulseAnimator(durationMillis = 700L)
                startRotationAnimator(durationMillis = 1600L)
            }
            State.THINKING -> startRotationAnimator(durationMillis = 900L)
            State.SPEAKING -> startSpeakAnimator()
        }
        invalidate()
    }

    fun getState(): State = currentState

    private fun startPulseAnimator(durationMillis: Long) {
        pulseAnimator?.cancel()
        pulseAnimator = ValueAnimator.ofFloat(0f, 1f, 0f).apply {
            duration = durationMillis
            interpolator = LinearInterpolator()
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener {
                pulsePhase = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun startRotationAnimator(durationMillis: Long) {
        rotationAnimator?.cancel()
        rotationAnimator = ValueAnimator.ofFloat(0f, 360f).apply {
            duration = durationMillis
            interpolator = LinearInterpolator()
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener {
                rotationPhase = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun startSpeakAnimator() {
        speakAnimator?.cancel()
        speakAnimator = ValueAnimator.ofFloat(0.3f, 1f, 0.5f, 0.9f, 0.4f, 1f, 0.3f).apply {
            duration = 650L
            interpolator = LinearInterpolator()
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener {
                speakFlicker = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        pulseAnimator?.cancel()
        rotationAnimator?.cancel()
        speakAnimator?.cancel()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val maxRadius = minOf(width, height) / 2f * 0.92f

        val stateColor = when (currentState) {
            State.IDLE -> colorIdle
            State.LISTENING -> colorListening
            State.THINKING -> colorThinking
            State.SPEAKING -> colorSpeaking
        }

        // Outer static ring
        ringPaint.color = colorRing
        canvas.drawCircle(cx, cy, maxRadius, ringPaint)

        when (currentState) {
            State.IDLE, State.LISTENING -> drawPulsingCore(canvas, cx, cy, maxRadius, stateColor)
            State.THINKING -> drawThinkingRing(canvas, cx, cy, maxRadius, stateColor)
            State.SPEAKING -> drawSpeakingCore(canvas, cx, cy, maxRadius, stateColor)
        }

        if (currentState == State.LISTENING) {
            drawSweepArc(canvas, cx, cy, maxRadius, stateColor)
        }
    }

    private fun drawPulsingCore(canvas: Canvas, cx: Float, cy: Float, maxRadius: Float, color: Int) {
        val coreRadius = maxRadius * (0.35f + 0.08f * pulsePhase)
        corePaint.shader = RadialGradient(
            cx, cy, coreRadius * 1.6f,
            intArrayOf(color, Color.argb(60, Color.red(color), Color.green(color), Color.blue(color)), Color.TRANSPARENT),
            floatArrayOf(0f, 0.6f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, coreRadius * 1.6f, corePaint)

        corePaint.shader = null
        corePaint.color = color
        canvas.drawCircle(cx, cy, coreRadius, corePaint)
    }

    private fun drawSpeakingCore(canvas: Canvas, cx: Float, cy: Float, maxRadius: Float, color: Int) {
        val coreRadius = maxRadius * (0.3f + 0.25f * speakFlicker)
        corePaint.shader = RadialGradient(
            cx, cy, coreRadius * 1.8f,
            intArrayOf(color, Color.argb(80, Color.red(color), Color.green(color), Color.blue(color)), Color.TRANSPARENT),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, coreRadius * 1.8f, corePaint)

        corePaint.shader = null
        corePaint.color = color
        canvas.drawCircle(cx, cy, coreRadius, corePaint)
    }

    private fun drawThinkingRing(canvas: Canvas, cx: Float, cy: Float, maxRadius: Float, color: Int) {
        corePaint.shader = null
        corePaint.color = color
        canvas.drawCircle(cx, cy, maxRadius * 0.28f, corePaint)

        val segmentCount = 10
        val sweepPerSegment = 360f / segmentCount
        val gap = sweepPerSegment * 0.35f
        val ringRadius = maxRadius * 0.7f
        val rectLeft = cx - ringRadius
        val rectTop = cy - ringRadius
        val rectRight = cx + ringRadius
        val rectBottom = cy + ringRadius

        sweepPaint.color = color
        for (i in 0 until segmentCount) {
            val startAngle = rotationPhase + i * sweepPerSegment
            canvas.drawArc(
                rectLeft, rectTop, rectRight, rectBottom,
                startAngle, sweepPerSegment - gap, false, sweepPaint
            )
        }
    }

    private fun drawSweepArc(canvas: Canvas, cx: Float, cy: Float, maxRadius: Float, color: Int) {
        val ringRadius = maxRadius * 0.85f
        val rectLeft = cx - ringRadius
        val rectTop = cy - ringRadius
        val rectRight = cx + ringRadius
        val rectBottom = cy + ringRadius

        sweepPaint.color = color
        canvas.drawArc(rectLeft, rectTop, rectRight, rectBottom, rotationPhase, 70f, false, sweepPaint)
    }
}
