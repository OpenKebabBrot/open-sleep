package com.aistudio.snoredetector.afkwd.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for actigraphy (movement) epochs.
 */
@Dao
interface MovementDao {

    @Query("SELECT * FROM movement_epochs ORDER BY timestamp ASC")
    fun getAllEpochs(): Flow<List<MovementEpoch>>

    @Query("SELECT * FROM movement_epochs WHERE timestamp >= :fromMillis ORDER BY timestamp ASC")
    suspend fun getEpochsSince(fromMillis: Long): List<MovementEpoch>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEpoch(epoch: MovementEpoch): Long

    @Query("DELETE FROM movement_epochs WHERE timestamp < :beforeMillis")
    suspend fun deleteEpochsBefore(beforeMillis: Long)

    @Query("DELETE FROM movement_epochs")
    suspend fun deleteAllEpochs()
}
