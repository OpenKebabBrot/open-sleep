package com.aistudio.snoredetector.afkwd.dsp

import com.aistudio.snoredetector.afkwd.data.MovementEpoch
import com.aistudio.snoredetector.afkwd.data.SnoreEvent

/**
 * Coarse sleep stage estimation from local-only signals.
 *
 * Honesty about scope: this is NOT clinical polysomnography. Movement
 * (actigraphy) yields reliable sleep/wake transitions and coarse light/deep
 * structure; audio adds respiratory/snore detail. No EEG, no heart rate here.
 *
 * Approach (deterministic, no cloud, no ML weights):
 *  - Normalise each epoch's activity against the session median (robust baseline).
 *  - High relative activity            -> AWAKE
 *  - Very low activity, no snore nearby -> DEEP
 *  - Snore/breathing activity nearby    -> REM  (irregular breathing hint)
 *  - Everything else                    -> LIGHT
 *
 * The thresholds are deliberately conservative and configurable.
 */
class SleepStagingAnalyzer(
    private val wakeRatioThreshold: Double = 1.8,
    private val deepRatioThreshold: Double = 0.35,
    private val remSnoreProximityMillis: Long = 5 * 60_000L
) {

    enum class Stage { AWAKE, LIGHT, DEEP, REM }

    data class Segment(
        val startMillis: Long,
        val endMillis: Long,
        val epochs: Int,
        val stage: Stage
    )

    data class Summary(
        val totalMillis: Long,
        val sleepMillis: Long,
        val awakeMillis: Long,
        val millisByStage: Map<Stage, Long>
    ) {
        val efficiency: Double
            get() = if (totalMillis <= 0L) 0.0 else sleepMillis.toDouble() / totalMillis
    }

    fun stageEpochs(epochs: List<MovementEpoch>, snoreEvents: List<SnoreEvent>): List<Segment> {
        if (epochs.isEmpty()) return emptyList()

        val baseline = robustBaseline(epochs)
        val snoreTimes = snoreEvents.map { it.timestamp }.sorted()

        val segments = ArrayList<Segment>()
        var currentStage: Stage? = null
        var segStart = 0L
        var segEnd = 0L
        var segCount = 0

        for (epoch in epochs.sortedBy { it.timestamp }) {
            val stage = classify(epoch, baseline, snoreTimes)
            val epochEnd = epoch.timestamp + epoch.durationMillis

            if (currentStage == null) {
                currentStage = stage; segStart = epoch.timestamp; segEnd = epochEnd; segCount = 1
            } else if (stage == currentStage) {
                segEnd = epochEnd; segCount++
            } else {
                segments += Segment(segStart, segEnd, segCount, currentStage)
                currentStage = stage; segStart = epoch.timestamp; segEnd = epochEnd; segCount = 1
            }
        }
        currentStage?.let { segments += Segment(segStart, segEnd, segCount, it) }
        return segments
    }

    fun summarize(segments: List<Segment>): Summary {
        val byStage = HashMap<Stage, Long>()
        var sleep = 0L
        var awake = 0L
        var total = 0L
        for (s in segments) {
            val dur = (s.endMillis - s.startMillis).coerceAtLeast(0L)
            total += dur
            byStage[s.stage] = (byStage[s.stage] ?: 0L) + dur
            if (s.stage == Stage.AWAKE) awake += dur else sleep += dur
        }
        return Summary(total, sleep, awake, byStage)
    }

    private fun classify(epoch: MovementEpoch, baseline: Double, snoreTimes: List<Long>): Stage {
        val activity = epoch.activityCount
        val ratio = if (baseline > 0.0) activity / baseline else 0.0
        if (ratio >= wakeRatioThreshold) return Stage.AWAKE

        val nearSnore = isNearSnore(epoch, snoreTimes)
        return when {
            ratio <= deepRatioThreshold && !nearSnore -> Stage.DEEP
            nearSnore -> Stage.REM
            else -> Stage.LIGHT
        }
    }

    private fun isNearSnore(epoch: MovementEpoch, snoreTimes: List<Long>): Boolean {
        // Snore events sorted; check for any event inside the proximity window.
        val windowStart = epoch.timestamp - remSnoreProximityMillis
        val windowEnd = epoch.timestamp + epoch.durationMillis + remSnoreProximityMillis
        return snoreTimes.any { it in windowStart..windowEnd }
    }

    private fun robustBaseline(epochs: List<MovementEpoch>): Double {
        val values = epochs.map { it.activityCount }.sorted()
        if (values.isEmpty()) return 0.0
        val median = if (values.size % 2 == 1) values[values.size / 2]
        else (values[values.size / 2 - 1] + values[values.size / 2]) / 2.0
        return if (median > 0.0) median else values.lastOrNull() ?: 0.0
    }
}
