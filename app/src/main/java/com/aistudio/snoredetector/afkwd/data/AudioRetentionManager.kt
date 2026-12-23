package com.aistudio.snoredetector.afkwd.data

import android.content.Context
import android.util.Log
import java.io.File

/**
 * Deletes expired snore clips from the clip folder. Event rows stay; only their
 * audioFilePath is cleared.
 */
object AudioRetentionManager {

    private const val TAG = "AudioRetentionManager"

    fun clipDir(context: Context): File = File(context.filesDir, "snore_clips")

    /** Purges with the user's settings. Never throws, so it cannot disturb a starting night. */
    suspend fun purge(context: Context, snoreDao: SnoreDao): Int = try {
        val prefs = context.getSharedPreferences(RetentionSettings.PREFS_NAME, Context.MODE_PRIVATE)
        purge(System.currentTimeMillis(), clipDir(context), snoreDao, RetentionSettings(prefs).policy())
    } catch (e: Exception) {
        Log.e(TAG, "Clip retention failed", e)
        0
    }

    /**
     * Returns the number of deleted files. A clip that is still being written is safe: it has
     * no event row yet and its file is far younger than any cutoff.
     */
    suspend fun purge(nowMillis: Long, clipDir: File, snoreDao: SnoreDao, policy: RetentionPolicy): Int {
        val dir = clipDir.canonicalFile
        val cutoff = policy.cutoffMillis(nowMillis)
        var removed = 0

        for (event in snoreDao.getExpiredClips(cutoff)) {
            val file = File(event.audioFilePath ?: continue).canonicalFile
            if (file.parentFile != dir) {
                Log.w(TAG, "Clip of event ${event.id} is outside the clip folder; not touched")
                continue
            }
            // Clear first and only if still not kept: the user may tap "Behalten" right now.
            if (snoreDao.clearExpiredClip(event.id) == 1 && file.delete()) removed++
        }

        // Files without an event row, e.g. after a crash between writing the clip and the row.
        val referenced = snoreDao.getClipPaths().map { File(it).canonicalFile }.toSet()
        dir.listFiles()
            ?.filter { it.isFile && it.canonicalFile !in referenced && it.lastModified() < cutoff }
            ?.forEach { if (it.delete()) removed++ }
        return removed
    }
}
