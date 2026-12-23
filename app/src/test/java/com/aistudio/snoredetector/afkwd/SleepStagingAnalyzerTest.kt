package com.aistudio.snoredetector.afkwd

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import androidx.test.core.app.ApplicationProvider
import com.aistudio.snoredetector.afkwd.data.MovementEpoch
import com.aistudio.snoredetector.afkwd.dsp.SleepStagingAnalyzer
import com.aistudio.snoredetector.afkwd.dsp.SleepStagingAnalyzer.Stage
import com.aistudio.snoredetector.afkwd.sensor.ActigraphyCollector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSensor
import java.util.Random
import kotlin.math.sqrt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SleepStagingAnalyzerTest {

    private val analyzer = SleepStagingAnalyzer()
    private val epochMillis = MovementEpoch.EPOCH_MILLIS

    private fun epoch(index: Int, movement: Float): MovementEpoch = MovementEpoch(
        timestamp = index * epochMillis,
        durationMillis = epochMillis,
        sampleCount = 100,
        meanMagnitude = 9.8f,
        stdevMagnitude = movement,
        activityCount = movement * 100.0
    )

    private fun stageCounts(segments: List<SleepStagingAnalyzer.Segment>) =
        segments.groupBy { it.stage }.mapValues { (_, segs) -> segs.sumOf { it.epochs } }

    private fun startedCollector(epochs: MutableList<MovementEpoch>): ActigraphyCollector {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        shadowOf(sensorManager).addSensor(ShadowSensor.newInstance(Sensor.TYPE_ACCELEROMETER))
        return ActigraphyCollector(context).also { assertTrue(it.start { e -> epochs += e }) }
    }

    @Test
    fun `movement is split into quiet, restless and awake`() {
        val epochs = listOf(0.01f, 0.01f, 0.1f, 1.0f).mapIndexed { i, a -> epoch(i, a) }
        assertEquals(
            mapOf(Stage.QUIET to 2, Stage.RESTLESS to 1, Stage.AWAKE to 1),
            stageCounts(analyzer.stageEpochs(epochs))
        )
    }

    @Test
    fun `stronger noise in a motionless night is not awake`() {
        // Four times the median: a median-relative threshold would call this awake.
        val epochs = listOf(0.005f, 0.005f, 0.005f, 0.02f).mapIndexed { i, a -> epoch(i, a) }
        assertEquals(mapOf(Stage.QUIET to 4), stageCounts(analyzer.stageEpochs(epochs)))
    }

    @Test
    fun `resting phone with noise and sensor offset is quiet`() {
        val epochs = mutableListOf<MovementEpoch>()
        val collector = startedCollector(epochs)
        val random = Random(42)
        val start = System.currentTimeMillis()
        for (i in 0..1500) { // 5 minutes at 5 Hz, 0.5 m/s² offset, 0.03 m/s² noise per axis
            val x = random.nextGaussian() * 0.03
            val y = random.nextGaussian() * 0.03
            val z = 9.80665 + 0.5 + random.nextGaussian() * 0.03
            collector.addSample(sqrt(x * x + y * y + z * z), start + i * 200L)
        }
        collector.stop()

        assertTrue(epochs.size >= 10)
        assertEquals(setOf(Stage.QUIET), stageCounts(analyzer.stageEpochs(epochs)).keys)
    }

    @Test
    fun `sensor gap ends the epoch and stop flushes the last one`() {
        val epochs = mutableListOf<MovementEpoch>()
        val collector = startedCollector(epochs)
        val start = System.currentTimeMillis()
        for (i in 1..50) collector.addSample(9.8, start + i * 200L) // 10 s
        val resumed = start + 3_600_000L
        for (i in 0..50) collector.addSample(9.8, resumed + i * 200L) // 10 s after one hour
        collector.stop()

        assertEquals(2, epochs.size)
        assertTrue(epochs.all { it.durationMillis in 9_000L..11_000L })
        assertEquals(resumed, epochs[1].timestamp)
    }

    @Test
    fun `measurement gap splits segments and never counts as sleep`() {
        val epochs = listOf(epoch(0, 0.01f), epoch(1, 0.01f), epoch(100, 0.01f))
        val segments = analyzer.stageEpochs(epochs)
        assertEquals(2, segments.size)
        assertEquals(3 * epochMillis, analyzer.summarize(segments).sleepMillis)
    }

    @Test
    fun `summary separates sleep and awake`() {
        val epochs = listOf(1.0f, 0.01f, 0.1f).mapIndexed { i, a -> epoch(i, a) }
        val summary = analyzer.summarize(analyzer.stageEpochs(epochs))
        assertEquals(3 * epochMillis, summary.totalMillis)
        assertEquals(2 * epochMillis, summary.sleepMillis)
        assertEquals(epochMillis, summary.awakeMillis)
    }

    @Test
    fun `empty input yields empty result`() {
        assertEquals(0, analyzer.stageEpochs(emptyList()).size)
    }
}
