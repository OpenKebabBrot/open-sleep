package com.aistudio.snoredetector.afkwd

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorManager
import androidx.test.core.app.ApplicationProvider
import com.aistudio.snoredetector.afkwd.data.AppDatabase
import com.aistudio.snoredetector.afkwd.service.SnoreDetectionService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.SensorEventBuilder
import org.robolectric.shadows.ShadowSensor

/** Runs the real service: repeated start commands, stopping, and resuming after a process kill. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NightRecordingTest {

    @Test
    fun `one night per start time and the last epoch survives stopping`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        val sensorManager = app.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = ShadowSensor.newInstance(Sensor.TYPE_ACCELEROMETER)
        shadowOf(sensorManager).addSensor(sensor)

        val nightStart = System.currentTimeMillis() - 60_000L
        fun intent(start: Long) = Intent(app, SnoreDetectionService::class.java)
            .putExtra(SnoreDetectionService.EXTRA_NIGHT_START, start)

        fun recordOnce(startId: Int) {
            val service = Robolectric.buildService(SnoreDetectionService::class.java, intent(nightStart)).create()
            service.startCommand(0, startId)
            // Reconfiguration or a second tap: must not begin another night
            service.withIntent(intent(nightStart + 5_000L)).startCommand(0, startId + 1)
            assertEquals(nightStart, SnoreDetectionService.sessionStartTime.value)
            shadowOf(sensorManager).sendSensorEventToListeners(
                SensorEventBuilder.newBuilder().setSensor(sensor).setValues(floatArrayOf(0f, 0f, 9.8f)).build()
            )
            service.destroy()
        }

        val db = AppDatabase.getDatabase(app)
        fun nights() = runBlocking { db.nightDao().getAllNights().first() }.filter { it.startMillis >= nightStart }
        fun epochs() = runBlocking {
            db.movementDao().getEpochsBetween(nightStart, Long.MAX_VALUE).first()
        }

        recordOnce(1)
        assertEquals(1, nights().size)
        assertNotNull(nights().single().endMillis)
        assertEquals(1, epochs().size)

        // A new service instance with the redelivered intent resumes the same night
        recordOnce(3)
        assertEquals(1, nights().size)
        assertEquals(2, epochs().size)
        assertTrue(epochs().all { it.timestamp in nights().single() })
    }
}
