package com.aistudio.snoredetector.afkwd

import com.aistudio.snoredetector.afkwd.data.MovementEpoch
import com.aistudio.snoredetector.afkwd.data.SnoreEvent
import com.aistudio.snoredetector.afkwd.dsp.SleepStagingAnalyzer
import com.aistudio.snoredetector.afkwd.dsp.SleepStagingAnalyzer.Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM tests for the deterministic sleep stager (no Android framework needed).
 *
 * Note on the algorithm: the baseline is the median activity, so only epochs
 * *below* the median can ever be DEEP (ratio <= 0.35) and only clearly higher
 * epochs become AWAKE (ratio >= 1.8).
 */
class SleepStagingAnalyzerTest {

    private val analyzer = SleepStagingAnalyzer()
    private val epochMillis = MovementEpoch.EPOCH_MILLIS

    private fun epoch(index: Int, activity: Double): MovementEpoch = MovementEpoch(
        timestamp = index * epochMillis,
        durationMillis = epochMillis,
        sampleCount = 100,
        meanMagnitude = 9.8f,
        stdevMagnitude = 0.01f,
        activityCount = activity
    )

    private fun snore(atMillis: Long): SnoreEvent = SnoreEvent(
        timestamp = atMillis,
        durationSeconds = 2.0,
        maxDb = 60f,
        maxRms = 0.2f,
        meanZcr = 0.2f,
        meanBandEnergy = 0.02f,
        meanLowFreqRatio = 0.7f
    )

    private fun stageCounts(segments: List<SleepStagingAnalyzer.Segment>) =
        segments.groupBy { it.stage }.mapValues { (_, segs) -> segs.sumOf { it.epochs } }

    @Test
    fun `quiet epochs below median are classified as deep`() {
        // sorted [2,2,2,10,10,10] -> median 6; 2/6 = 0.33 <= 0.35 -> DEEP
        val activities = listOf(10.0, 10.0, 10.0, 2.0, 2.0, 2.0)
        val epochs = activities.mapIndexed { i, a -> epoch(i, a) }
        val counts = stageCounts(analyzer.stageEpochs(epochs, emptyList()))
        assertEquals(3, counts[Stage.DEEP])
    }

    @Test
    fun `high activity epoch is awake`() {
        val activities = listOf(1.0, 1.0, 1.0, 20.0) // median 1 -> 20/1 -> AWAKE
        val epochs = activities.mapIndexed { i, a -> epoch(i, a) }
        val counts = stageCounts(analyzer.stageEpochs(epochs, emptyList()))
        assertEquals(1, counts[Stage.AWAKE])
    }

    @Test
    fun `snore proximity lifts quiet epoch to REM`() {
        val activities = listOf(2.0, 2.0, 2.0, 10.0, 10.0, 10.0) // median 6
        val epochs = activities.mapIndexed { i, a -> epoch(i, a) }
        // Put a snore event next to the first quiet epoch.
        val snore = snore(epochMillis * 0 + 60_000)
        val counts = stageCounts(analyzer.stageEpochs(epochs, listOf(snore)))
        assertTrue((counts[Stage.REM] ?: 0) >= 1)
    }

    @Test
    fun `summary efficiency is sleep over total`() {
        val activities = listOf(30.0, 5.0, 5.0)
        val epochs = activities.mapIndexed { i, a -> epoch(i, a) }
        val summary = analyzer.summarize(analyzer.stageEpochs(epochs, emptyList()))
        assertTrue(summary.efficiency in 0.0..1.0)
        assertEquals(summary.totalMillis, summary.sleepMillis + summary.awakeMillis)
    }

    @Test
    fun `empty input yields empty result`() {
        assertEquals(0, analyzer.stageEpochs(emptyList(), emptyList()).size)
    }
}
