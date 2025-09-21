package co.com.devda.controldron

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.util.Log
import android.view.MotionEvent
import android.view.View
import kotlin.math.atan2
import kotlin.math.sqrt

enum class Direction {
    CENTER, UP, DOWN, LEFT, RIGHT, UP_LEFT, UP_RIGHT, DOWN_LEFT, DOWN_RIGHT
}

data class NormalizedValues(val x: Float, val y: Float)

class JoystickView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {
    private val baseRadius: Float
    private val hatRadius: Float
    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val hatPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    var directionListener: ((Direction) -> Unit)? = null
    var movementListener: ((NormalizedValues) -> Unit)? = null

    private var centerX = 0f
    private var centerY = 0f
    private var joystickX = 0f
    private var joystickY = 0f

    init {
        // Valores default y override con XML attrs si existen
        val ta = context.obtainStyledAttributes(attrs, R.styleable.JoystickView, defStyleAttr, 0)
        baseRadius = ta.getDimension(R.styleable.JoystickView_baseRadius, 200f)
        hatRadius = ta.getDimension(R.styleable.JoystickView_hatRadius, 100f)
        basePaint.color = ta.getColor(R.styleable.JoystickView_baseColor, Color.argb(100, 100, 100, 100))
        hatPaint.color = ta.getColor(R.styleable.JoystickView_hatColor, Color.argb(180, 50, 50, 50))
        ta.recycle()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        centerX = w / 2f
        centerY = h / 2f
        resetJoystick()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawCircle(centerX, centerY, baseRadius, basePaint)
        canvas.drawCircle(joystickX, joystickY, hatRadius, hatPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val pointerIndex = event.actionIndex
        val action = event.actionMasked

        when (action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN,
            MotionEvent.ACTION_MOVE -> {

                val x = event.getX(pointerIndex)
                val y = event.getY(pointerIndex)

                updateJoystickPosition(x, y)

                // Emitir dirección y valores normalizados
                val angle = calculateAngle()
                directionListener?.invoke(getDirectionFromAngle(angle))
                movementListener?.invoke(getNormalizedValues())
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> {
                resetJoystick()
                directionListener?.invoke(Direction.CENTER)
                movementListener?.invoke(NormalizedValues(0f, 0f))
            }
        }
        invalidate()
        return true
    }

    private fun updateJoystickPosition(x: Float, y: Float) {
        val dx = x - centerX
        val dy = y - centerY
        val distance = sqrt(dx * dx + dy * dy)
        if (distance < baseRadius) {
            joystickX = x
            joystickY = y
        } else {
            val ratio = baseRadius / distance
            joystickX = centerX + dx * ratio
            joystickY = centerY + dy * ratio
        }
    }

    private fun resetJoystick() {
        joystickX = centerX
        joystickY = centerY
    }

    private fun calculateAngle(): Double {
        val dx = joystickX - centerX
        val dy = centerY - joystickY // Invertido porque Y crece hacia abajo en pantalla
        return Math.toDegrees(atan2(dy.toDouble(), dx.toDouble()))
    }

    private fun getDirectionFromAngle(angle: Double): Direction = when {
        angle in -22.5..22.5 -> Direction.RIGHT
        angle in 22.5..67.5 -> Direction.UP_RIGHT
        angle in 67.5..112.5 -> Direction.UP
        angle in 112.5..157.5 -> Direction.UP_LEFT
        angle > 157.5 || angle < -157.5 -> Direction.LEFT
        angle in -67.5..-22.5 -> Direction.DOWN_RIGHT
        angle in -112.5..-67.5 -> Direction.DOWN
        angle in -157.5..-112.5 -> Direction.DOWN_LEFT
        else -> Direction.CENTER
    }

    private fun getNormalizedValues(): NormalizedValues {
        val normX = ((joystickX - centerX) / baseRadius).coerceIn(-1f, 1f)
        val normY = ((centerY - joystickY) / baseRadius).coerceIn(-1f, 1f)
        return NormalizedValues(normX, normY)
    }
}