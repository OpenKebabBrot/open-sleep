package com.aistudio.snoredetector.afkwd.data

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * One recorded night. Movement epochs and snore events belong to it by time range.
 *
 * The start time is the identity: a redelivered start intent carries the same start and
 * therefore resumes the same night instead of creating a second one.
 */
@Immutable
@Entity(tableName = "sleep_nights")
data class SleepNight(
    @PrimaryKey val startMillis: Long,
    val endMillis: Long? = null // null while the night is still being recorded
) {
    operator fun contains(timestamp: Long): Boolean =
        timestamp >= startMillis && (endMillis == null || timestamp <= endMillis)
}
