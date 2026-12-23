package com.aistudio.snoredetector.afkwd.data

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Room model for one actigraphy epoch (movement aggregation window).
 *
 * The accelerometer is sampled continuously; every [EPOCH_MILLIS] the collector
 * aggregates the samples into a single epoch row. Movement is the primary signal
 * for sleep/wake detection; audio (snore events) adds respiratory detail.
 *
 * All values stay on the device. No upload, no telemetry.
 */
@Immutable
@Entity(tableName = "movement_epochs")
data class MovementEpoch(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val timestamp: Long,          // Start of the epoch (epoch millis)
    val durationMillis: Long,     // Actual covered window (usually EPOCH_MILLIS)
    val sampleCount: Int,         // Number of accelerometer samples aggregated
    val meanMagnitude: Float,     // Mean of sqrt(x^2+y^2+z^2), in m/s^2
    val stdevMagnitude: Float,    // Standard deviation of the magnitude; the movement signal
    val activityCount: Double     // stdevMagnitude * 100, kept for schema compatibility
) {
    companion object {
        const val EPOCH_MILLIS = 30_000L
    }
}
