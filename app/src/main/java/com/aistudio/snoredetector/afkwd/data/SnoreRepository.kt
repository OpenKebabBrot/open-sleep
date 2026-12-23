package com.aistudio.snoredetector.afkwd.data

import android.util.Log
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/**
 * Repository Pattern separating data layers from VM & Service logic.
 */
class SnoreRepository(
    private val snoreDao: SnoreDao,
    private val errorLogDao: ErrorLogDao? = null,
    private val movementDao: MovementDao? = null,
    private val nightDao: NightDao? = null
) {

    val allEvents: Flow<List<SnoreEvent>> = snoreDao.getAllEvents()
    val allErrorLogs: Flow<List<ErrorLog>> = errorLogDao?.getAllLogs() ?: emptyFlow()
    val allNights: Flow<List<SleepNight>> = nightDao?.getAllNights() ?: emptyFlow()

    /** Movement of exactly this night; measurements between nights belong to none. */
    fun movementEpochsOf(night: SleepNight): Flow<List<MovementEpoch>> =
        movementDao?.getEpochsBetween(night.startMillis, night.endMillis ?: Long.MAX_VALUE) ?: emptyFlow()

    suspend fun beginNight(startMillis: Long) {
        nightDao?.beginNight(startMillis)
    }

    suspend fun endNight(startMillis: Long, endMillis: Long) {
        nightDao?.setEnd(startMillis, endMillis)
    }

    suspend fun closeOrphanedNights(startedBefore: Long) {
        nightDao?.closeOrphanedNights(startedBefore)
    }

    suspend fun insertMovementEpoch(epoch: MovementEpoch): Long {
        return movementDao?.insertEpoch(epoch) ?: -1L
    }

    suspend fun insertEvent(event: SnoreEvent): Long {
        return snoreDao.insertEvent(event)
    }

    suspend fun setKeepClip(id: Int, keep: Boolean) {
        snoreDao.setKeepClip(id, keep)
    }

    suspend fun deleteEventById(id: Int) {
        snoreDao.deleteEventById(id)
    }

    suspend fun clearHistory() {
        snoreDao.deleteAllEvents()
        movementDao?.deleteAllEpochs()
        nightDao?.deleteAllNights()
    }

    suspend fun insertErrorLog(log: ErrorLog): Long {
        return try {
            errorLogDao?.insertLog(log) ?: -1L
        } catch (e: Exception) {
            Log.e("SnoreRepository", "Failed to insert error log", e)
            -1L
        }
    }

    suspend fun deleteErrorLogById(id: Int) {
        try {
            errorLogDao?.deleteLogById(id)
        } catch (e: Exception) {
            Log.e("SnoreRepository", "Failed to delete error log", e)
        }
    }

    suspend fun clearErrorLogs() {
        try {
            errorLogDao?.deleteAllLogs()
        } catch (e: Exception) {
            Log.e("SnoreRepository", "Failed to clear error logs", e)
        }
    }
}

