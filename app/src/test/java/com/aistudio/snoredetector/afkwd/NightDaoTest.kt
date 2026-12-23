package com.aistudio.snoredetector.afkwd

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aistudio.snoredetector.afkwd.data.AppDatabase
import com.aistudio.snoredetector.afkwd.data.MovementEpoch
import com.aistudio.snoredetector.afkwd.data.SleepNight
import com.aistudio.snoredetector.afkwd.data.SnoreEvent
import com.aistudio.snoredetector.afkwd.data.SnoreRepository
import com.aistudio.snoredetector.afkwd.dsp.SleepStagingAnalyzer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NightDaoTest {

    private val hour = 3_600_000L
    private val epochMillis = MovementEpoch.EPOCH_MILLIS
    private lateinit var db: AppDatabase
    private lateinit var repository: SnoreRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        repository = SnoreRepository(db.snoreDao(), db.errorLogDao(), db.movementDao(), db.nightDao())
    }

    @After
    fun tearDown() = db.close()

    private suspend fun quietEpoch(at: Long) = repository.insertMovementEpoch(
        MovementEpoch(
            timestamp = at, durationMillis = epochMillis, sampleCount = 100,
            meanMagnitude = 9.8f, stdevMagnitude = 0.01f, activityCount = 1.0
        )
    )

    private suspend fun snore(at: Long, seconds: Double) = repository.insertEvent(
        SnoreEvent(
            timestamp = at, durationSeconds = seconds, maxDb = 60f, maxRms = 0.1f,
            meanZcr = 0.1f, meanBandEnergy = 0.02f, meanLowFreqRatio = 0.7f
        )
    )

    private suspend fun nights() = repository.allNights.first()

    @Test
    fun `two nights stay separate and the day between is not sleep`(): Unit = runBlocking {
        val first = 100 * hour
        val second = 124 * hour
        repository.beginNight(first)
        quietEpoch(first); quietEpoch(first + epochMillis)
        repository.endNight(first, first + 2 * epochMillis)
        quietEpoch(110 * hour) // stray measurement during the day belongs to no night
        repository.beginNight(second)
        quietEpoch(second)
        repository.endNight(second, second + epochMillis)

        assertEquals(listOf(second, first), nights().map { it.startMillis })
        val analyzer = SleepStagingAnalyzer()
        val sleep = nights().map {
            analyzer.summarize(analyzer.stageEpochs(repository.movementEpochsOf(it).first())).sleepMillis
        }
        assertEquals(listOf(epochMillis, 2 * epochMillis), sleep)
    }

    @Test
    fun `beginning the same night twice resumes it`(): Unit = runBlocking {
        repository.beginNight(hour)
        repository.endNight(hour, 2 * hour)
        repository.beginNight(hour)
        assertEquals(listOf(SleepNight(hour, null)), nights())
    }

    @Test
    fun `orphaned night ends at its last measurement`(): Unit = runBlocking {
        repository.beginNight(hour)
        quietEpoch(hour)
        snore(2 * hour, 2.5)
        repository.closeOrphanedNights(startedBefore = 9 * hour)
        assertEquals(listOf(SleepNight(hour, 2 * hour + 2_500)), nights())
    }

    @Test
    fun `orphaned night without measurements ends at its start`(): Unit = runBlocking {
        repository.beginNight(hour)
        repository.closeOrphanedNights(startedBefore = 9 * hour)
        assertEquals(listOf(SleepNight(hour, hour)), nights())
    }

    @Test
    fun `starting a new night closes the orphan but not the new one`(): Unit = runBlocking {
        repository.beginNight(hour)
        quietEpoch(hour)
        repository.beginNight(20 * hour)
        quietEpoch(20 * hour)
        assertEquals(listOf(SleepNight(20 * hour, null), SleepNight(hour, hour + epochMillis)), nights())
    }
}
