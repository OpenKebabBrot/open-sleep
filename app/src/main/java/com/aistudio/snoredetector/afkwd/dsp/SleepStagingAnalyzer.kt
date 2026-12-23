package com.aistudio.snoredetector.afkwd.dsp

import com.aistudio.snoredetector.afkwd.data.MovementEpoch

/**
 * Coarse estimate of awake / quiet / restless from movement alone.
 *
 * Honesty about scope: this is NOT polysomnography and knows no sleep stages. Someone lying
 * awake without moving looks asleep. Snoring does not influence the result.
 *
 * The signal is [MovementEpoch.stdevMagnitude], which a constant sensor offset does not change.
 * It is compared with absolute thresholds, not with the night's median: in an almost motionless
 * night the median is pure sensor noise, and slightly stronger noise would count as awake.
 *
 * PROVISIONAL thresholds in m/s², not yet validated on the phone; phase 3 calibrates them.
 */
class SleepStagingAnalyzer(
    private val restlessThreshold: Float = 0.05f,
    private val awakeThreshold: Float = 0.3f
) {

    enum class Stage { AWAKE, QUIET, RESTLESS }

    data class Segment(
        val startMillis: Long,
        val endMillis: Long,
        val epochs: Int,
        val stage: Stage
    )

    data class Summary(
        val totalMillis: Long, // measured time only, without gaps
        val sleepMillis: Long,
        val awakeMillis: Long,
        val millisByStage: Map<Stage, Long>
    )

    /** Joins adjacent epochs of the same stage. A measurement gap always ends a segment. */
    fun stageEpochs(epochs: List<MovementEpoch>): List<Segment> {
        val segments = ArrayList<Segment>()
        for (epoch in epochs.sortedBy { it.timestamp }) {
            val last = segments.lastOrNull()
            val end = epoch.timestamp + epoch.durationMillis
            // Epochs overlap only after a clock change; never count the same time twice.
            val start = maxOf(epoch.timestamp, last?.endMillis ?: epoch.timestamp)
            if (end <= start) continue

            val stage = classify(epoch)
            if (last != null && last.stage == stage && start == last.endMillis) {
                segments[segments.lastIndex] = last.copy(endMillis = end, epochs = last.epochs + 1)
            } else {
                segments += Segment(start, end, 1, stage)
            }
        }
        return segments
    }

    fun summarize(segments: List<Segment>): Summary {
        val byStage = segments.groupBy { it.stage }
            .mapValues { (_, list) -> list.sumOf { it.endMillis - it.startMillis } }
        val total = byStage.values.sum()
        val awake = byStage[Stage.AWAKE] ?: 0L
        return Summary(total, total - awake, awake, byStage)
    }

    private fun classify(epoch: MovementEpoch): Stage = when {
        epoch.stdevMagnitude >= awakeThreshold -> Stage.AWAKE
        epoch.stdevMagnitude >= restlessThreshold -> Stage.RESTLESS
        else -> Stage.QUIET
    }
}
