package com.aistudio.snoredetector.afkwd.data

import android.util.Log
import java.io.File

/**
 * Applies a [RetentionPolicy] to locally stored audio files.
 *
 * Local only: it just unlinks files on the device. Analysis results and event
 * rows are never touched here — only raw audio ages out.
 */
object AudioRetentionManager {

    private const val TAG = "AudioRetentionManager"

    /** Returns the files that the policy would delete right now (no side effect). */
    fun planPurge(nowMillis: Long, files: List<AudioFileRef>, policy: RetentionPolicy): List<AudioFileRef> =
        policy.expiredFiles(nowMillis, files)

    /**
     * Deletes the expired files and returns the paths actually removed.
     * Missing files are treated as already removed (no error).
     */
    fun purge(nowMillis: Long, files: List<AudioFileRef>, policy: RetentionPolicy): List<String> {
        val removed = ArrayList<String>()
        for (ref in planPurge(nowMillis, files, policy)) {
            try {
                val file = File(ref.path)
                if (!file.exists() || file.delete()) {
                    removed += ref.path
                } else {
                    Log.w(TAG, "Could not delete expired audio: ${ref.path}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error deleting expired audio ${ref.path}", e)
            }
        }
        return removed
    }
}
