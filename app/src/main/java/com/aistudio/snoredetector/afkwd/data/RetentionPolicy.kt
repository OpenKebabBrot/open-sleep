package com.aistudio.snoredetector.afkwd.data

/**
 * Configurable local audio retention.
 *
 * Requirement (Cedrik, 2026-12-07): raw audio should not pile up forever, but
 * event snippets and analysis results are durable.
 *
 *  - [rawAudioRetentionDays]: raw/continuous WAV files older than this are deleted.
 *  - [keepEventSnippets]: when true (default) clips linked to a detected event are kept.
 *
 * Everything runs locally; nothing is uploaded. Pure logic, unit-testable.
 */
data class RetentionPolicy(
    val rawAudioRetentionDays: Int = DEFAULT_RAW_RETENTION_DAYS,
    val keepEventSnippets: Boolean = true
) {
    init {
        require(rawAudioRetentionDays >= 0) { "rawAudioRetentionDays must be >= 0" }
    }

    /** Epoch-millis cutoff; files strictly older than this are expired. */
    fun cutoffMillis(nowMillis: Long): Long =
        nowMillis - rawAudioRetentionDays.toLong() * MILLIS_PER_DAY

    /**
     * Files that may be deleted now.
     *
     * @param files currently stored audio files.
     * @return the subset that is expired under this policy.
     */
    fun expiredFiles(nowMillis: Long, files: List<AudioFileRef>): List<AudioFileRef> {
        val cutoff = cutoffMillis(nowMillis)
        return files.filter { file ->
            when {
                file.isEventSnippet && keepEventSnippets -> false
                else -> file.recordedAtMillis < cutoff
            }
        }
    }

    companion object {
        const val DEFAULT_RAW_RETENTION_DAYS = 7
        const val MILLIS_PER_DAY = 86_400_000L
    }
}

/** Minimal view of a stored audio file for retention decisions. */
data class AudioFileRef(
    val path: String,
    val recordedAtMillis: Long,
    val isEventSnippet: Boolean
)
