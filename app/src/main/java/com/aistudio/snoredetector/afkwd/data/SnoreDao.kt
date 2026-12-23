package com.aistudio.snoredetector.afkwd.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for handling Database operations on snoring events.
 */
@Dao
interface SnoreDao {

    @Query("SELECT * FROM snore_events ORDER BY timestamp DESC")
    fun getAllEvents(): Flow<List<SnoreEvent>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(event: SnoreEvent): Long

    @Query("UPDATE snore_events SET keepClip = :keep WHERE id = :id")
    suspend fun setKeepClip(id: Int, keep: Boolean)

    @Query("SELECT * FROM snore_events WHERE audioFilePath IS NOT NULL AND keepClip = 0 AND timestamp < :cutoffMillis")
    suspend fun getExpiredClips(cutoffMillis: Long): List<SnoreEvent>

    /** Returns 1 if the path was cleared, 0 if the clip has been marked as kept meanwhile. */
    @Query("UPDATE snore_events SET audioFilePath = NULL WHERE id = :id AND keepClip = 0")
    suspend fun clearExpiredClip(id: Int): Int

    @Query("SELECT audioFilePath FROM snore_events WHERE audioFilePath IS NOT NULL")
    suspend fun getClipPaths(): List<String>

    @Query("DELETE FROM snore_events WHERE id = :id")
    suspend fun deleteEventById(id: Int)

    @Query("DELETE FROM snore_events")
    suspend fun deleteAllEvents()
}
