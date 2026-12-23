package com.aistudio.snoredetector.afkwd.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.util.Log
import com.aistudio.snoredetector.afkwd.data.MovementEpoch
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Collects accelerometer data and aggregates it into [MovementEpoch] rows.
 *
 * Privacy: the raw sensor stream never leaves the process. Only the aggregated
 * epoch (a few numbers per 30 s) is persisted locally.
 *
 * Usage:
 * ```
 * val collector = ActigraphyCollector(context)
 * collector.start { epoch -> repository.insertEpoch(epoch) }
 * ...
 * collector.stop()
 * ```
 */
class ActigraphyCollector(context: Context) : SensorEventListener {

    private val sensorManager =
        context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accelerometer: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    @Volatile
    private var running = false

    private var windowStartMillis = 0L
    private var sampleCount = 0
    private var sumMagnitude = 0.0
    private var sumSquaredMagnitude = 0.0
    private var sumAbsDeviation = 0.0
    private var onEpoch: ((MovementEpoch) -> Unit)? = null

    val isAvailable: Boolean get() = accelerometer != null
    val isRunning: Boolean get() = running

    /** Starts sampling. Returns false if no accelerometer is present. */
    fun start(onEpoch: (MovementEpoch) -> Unit): Boolean {
        if (running) return true
        val sensor = accelerometer ?: run {
            Log.w(TAG, "No accelerometer available; actigraphy disabled")
            return false
        }
        this.onEpoch = onEpoch
        resetWindow(System.currentTimeMillis())
        val ok = sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        running = ok
        if (ok) Log.d(TAG, "Actigraphy collector started") else Log.w(TAG, "Failed to register listener")
        return ok
    }

    fun stop() {
        if (!running) return
        running = false
        sensorManager.unregisterListener(this)
        // Flush a partial window so a short session is not lost.
        flushWindow(System.currentTimeMillis())
        onEpoch = null
        Log.d(TAG, "Actigraphy collector stopped")
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!running || event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        val x = event.values[0].toDouble()
        val y = event.values[1].toDouble()
        val z = event.values[2].toDouble()
        val magnitude = sqrt(x * x + y * y + z * z)

        sampleCount++
        sumMagnitude += magnitude
        sumSquaredMagnitude += magnitude * magnitude
        sumAbsDeviation += abs(magnitude - GRAVITY)

        val now = System.currentTimeMillis()
        if (now - windowStartMillis >= MovementEpoch.EPOCH_MILLIS) {
            flushWindow(now)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun resetWindow(startMillis: Long) {
        windowStartMillis = startMillis
        sampleCount = 0
        sumMagnitude = 0.0
        sumSquaredMagnitude = 0.0
        sumAbsDeviation = 0.0
    }

    private fun flushWindow(nowMillis: Long) {
        if (sampleCount <= 0) {
            resetWindow(nowMillis)
            return
        }
        val n = sampleCount.toDouble()
        val mean = sumMagnitude / n
        val variance = (sumSquaredMagnitude / n) - (mean * mean)
        val stdev = if (variance > 0.0) sqrt(variance) else 0.0
        val meanDeviation = sumAbsDeviation / n

        val epoch = MovementEpoch(
            timestamp = windowStartMillis,
            durationMillis = nowMillis - windowStartMillis,
            sampleCount = sampleCount,
            meanMagnitude = mean.toFloat(),
            stdevMagnitude = stdev.toFloat(),
            // Scale the mean deviation from gravity into a stable activity score.
            activityCount = meanDeviation * ACTIVITY_SCALE
        )
        onEpoch?.invoke(epoch)
        resetWindow(nowMillis)
    }

    companion object {
        private const val TAG = "ActigraphyCollector"
        private const val GRAVITY = 9.80665
        private const val ACTIVITY_SCALE = 100.0
    }
}
