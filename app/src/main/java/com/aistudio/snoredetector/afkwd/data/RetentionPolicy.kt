package com.aistudio.snoredetector.afkwd.data

/**
 * How long snore clips stay on the device. Clips marked as kept never expire, and the
 * event data itself is never deleted. Pure logic, unit-testable.
 */
data class RetentionPolicy(val clipRetentionDays: Int = DEFAULT_RETENTION_DAYS) {
    init {
        require(clipRetentionDays >= 1) { "clipRetentionDays must be >= 1" }
    }

    /** Epoch-millis cutoff; clips strictly older than this are expired. */
    fun cutoffMillis(nowMillis: Long): Long = nowMillis - clipRetentionDays * MILLIS_PER_DAY

    companion object {
        const val DEFAULT_RETENTION_DAYS = 14
        const val MILLIS_PER_DAY = 86_400_000L
    }
}
