package com.aistudio.snoredetector.afkwd.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for recorded nights.
 */
@Dao
interface NightDao {

    @Query("SELECT * FROM sleep_nights ORDER BY startMillis DESC")
    fun getAllNights(): Flow<List<SleepNight>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertNight(night: SleepNight)

    @Query("UPDATE sleep_nights SET endMillis = :endMillis WHERE startMillis = :startMillis")
    suspend fun setEnd(startMillis: Long, endMillis: Long?)

    @Query("SELECT * FROM sleep_nights WHERE endMillis IS NULL")
    suspend fun getOpenNights(): List<SleepNight>

    @Query("SELECT MIN(startMillis) FROM sleep_nights WHERE startMillis > :startMillis")
    suspend fun getNextStart(startMillis: Long): Long?

    /** End of the last movement epoch or snore event recorded in the given range. */
    @Query(
        "SELECT MAX(measuredUntil) FROM (" +
            "SELECT MAX(timestamp + durationMillis) AS measuredUntil FROM movement_epochs " +
            "WHERE timestamp >= :fromMillis AND timestamp < :beforeMillis " +
            "UNION ALL " +
            "SELECT MAX(timestamp + CAST(durationSeconds * 1000 AS INTEGER)) FROM snore_events " +
            "WHERE timestamp >= :fromMillis AND timestamp < :beforeMillis)"
    )
    suspend fun getLastMeasurement(fromMillis: Long, beforeMillis: Long): Long?

    /** Starts a night, or resumes it if it already exists. Any other open night was orphaned. */
    @Transaction
    suspend fun beginNight(startMillis: Long) {
        insertNight(SleepNight(startMillis))
        setEnd(startMillis, null)
        getOpenNights().filter { it.startMillis != startMillis }.forEach { closeAtLastMeasurement(it) }
    }

    /** Closes nights left open by a crash or process kill. */
    @Transaction
    suspend fun closeOrphanedNights(startedBefore: Long) {
        getOpenNights().filter { it.startMillis < startedBefore }.forEach { closeAtLastMeasurement(it) }
    }

    @Transaction
    suspend fun closeAtLastMeasurement(night: SleepNight) {
        val before = getNextStart(night.startMillis) ?: Long.MAX_VALUE
        setEnd(night.startMillis, getLastMeasurement(night.startMillis, before) ?: night.startMillis)
    }

    @Query("DELETE FROM sleep_nights")
    suspend fun deleteAllNights()
}
