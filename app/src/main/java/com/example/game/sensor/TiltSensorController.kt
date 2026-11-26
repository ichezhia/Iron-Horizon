package com.example.game.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.view.Surface
import android.view.WindowManager
import kotlin.math.PI

/**
 * Tracks device tilt using SensorManager (Game Rotation Vector with Accelerometer fallback)
 * to drive the 2.5D vanishing point shift and parallax depth angle in landscape orientation.
 */
class TiltSensorController(private val context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val rotationSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
    private val accelSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private val rotationMatrix = FloatArray(9)
    private val remappedMatrix = FloatArray(9)
    private val orientation = FloatArray(3)

    private var hasCalibration = false
    private var neutralPitch = 0f
    private var neutralRoll = 0f

    @Volatile
    var enabled: Boolean = true

    @Volatile
    var tiltX: Float = 0f
        private set

    @Volatile
    var tiltY: Float = 0f
        private set

    private var registered = false

    fun start() {
        if (registered || sensorManager == null) return
        val sensor = rotationSensor ?: accelSensor ?: return
        sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
        registered = true
    }

    fun stop() {
        if (!registered || sensorManager == null) return
        sensorManager.unregisterListener(this)
        registered = false
    }

    fun recalibrate() {
        hasCalibration = false
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!enabled) {
            tiltX *= 0.85f
            tiltY *= 0.85f
            return
        }

        val displayRotation = getDisplayRotation()

        val rawX: Float
        val rawY: Float

        if (event.sensor.type == Sensor.TYPE_GAME_ROTATION_VECTOR) {
            SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
            when (displayRotation) {
                Surface.ROTATION_90 -> SensorManager.remapCoordinateSystem(
                    rotationMatrix, SensorManager.AXIS_Y, SensorManager.AXIS_MINUS_X, remappedMatrix
                )
                Surface.ROTATION_270 -> SensorManager.remapCoordinateSystem(
                    rotationMatrix, SensorManager.AXIS_MINUS_Y, SensorManager.AXIS_X, remappedMatrix
                )
                else -> System.arraycopy(rotationMatrix, 0, remappedMatrix, 0, 9)
            }
            SensorManager.getOrientation(remappedMatrix, orientation)
            // orientation[1] = pitch (forward/back), orientation[2] = roll (left/right)
            val pitch = orientation[1]
            val roll = orientation[2]

            if (!hasCalibration) {
                neutralPitch = pitch
                neutralRoll = roll
                hasCalibration = true
            }

            val maxAngle = (PI / 5.5).toFloat() // ~32 degrees full tilt range
            rawX = ((roll - neutralRoll) / maxAngle).coerceIn(-1f, 1f)
            rawY = ((pitch - neutralPitch) / maxAngle).coerceIn(-1f, 1f)
        } else {
            // Accelerometer fallback mapped to landscape screen coordinates
            val ax = event.values[0]
            val ay = event.values[1]
            val (screenX, screenY) = when (displayRotation) {
                Surface.ROTATION_90 -> Pair(ay, -ax)
                Surface.ROTATION_270 -> Pair(-ay, ax)
                else -> Pair(-ax, ay)
            }
            if (!hasCalibration) {
                neutralRoll = screenX
                neutralPitch = screenY
                hasCalibration = true
            }
            rawX = ((screenX - neutralRoll) / 4.8f).coerceIn(-1f, 1f)
            rawY = ((screenY - neutralPitch) / 4.8f).coerceIn(-1f, 1f)
        }

        // Smooth low-pass filter for silky 2.5D camera parallax
        val alpha = 0.16f
        tiltX += (rawX - tiltX) * alpha
        tiltY += (rawY - tiltY) * alpha
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    @Suppress("DEPRECATION")
    private fun getDisplayRotation(): Int {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                context.display?.rotation ?: Surface.ROTATION_90
            } else {
                val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
                wm?.defaultDisplay?.rotation ?: Surface.ROTATION_90
            }
        } catch (_: Exception) {
            Surface.ROTATION_90
        }
    }
}
