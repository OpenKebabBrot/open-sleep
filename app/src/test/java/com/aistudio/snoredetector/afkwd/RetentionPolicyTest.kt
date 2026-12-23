package com.aistudio.snoredetector.afkwd

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.aistudio.snoredetector.afkwd.data.AppDatabase
import com.aistudio.snoredetector.afkwd.data.AudioRetentionManager
import com.aistudio.snoredetector.afkwd.data.RetentionPolicy
import com.aistudio.snoredetector.afkwd.data.SnoreEvent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RetentionPolicyTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val day = RetentionPolicy.MILLIS_PER_DAY
    private val now = 1_800_000_000_000L
    private lateinit var db: AppDatabase
    private lateinit var clipDir: File

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        clipDir = temp.newFolder("snore_clips")
    }

    @After
    fun tearDown() = db.close()

    private fun file(dir: File, name: String, ageDays: Int) = File(dir, name).apply {
        writeText("wav")
        setLastModified(now - ageDays * day)
    }

    private suspend fun event(clip: File, ageDays: Int, keep: Boolean = false) = db.snoreDao().insertEvent(
        SnoreEvent(
            timestamp = now - ageDays * day, durationSeconds = 2.0, maxDb = 60f, maxRms = 0.1f, meanZcr = 0.1f,
            meanBandEnergy = 0.02f, meanLowFreqRatio = 0.7f, audioFilePath = clip.absolutePath, keepClip = keep
        )
    ).toInt()

    private suspend fun purge(policy: RetentionPolicy = RetentionPolicy()) =
        AudioRetentionManager.purge(now, clipDir, db.snoreDao(), policy)

    private suspend fun eventById(id: Int) = db.snoreDao().getAllEvents().first().single { it.id == id }

    @Test
    fun `default is fourteen days`() {
        assertEquals(14, RetentionPolicy().clipRetentionDays)
    }

    @Test
    fun `expired clip is deleted but its event stays`(): Unit = runBlocking {
        val clip = file(clipDir, "old.wav", 15)
        val id = event(clip, 15)
        assertEquals(1, purge())
        assertFalse(clip.exists())
        assertNull(eventById(id).audioFilePath)
        assertEquals(2.0, eventById(id).durationSeconds, 0.0)
    }

    @Test
    fun `recent clip survives`(): Unit = runBlocking {
        val clip = file(clipDir, "new.wav", 13)
        val id = event(clip, 13)
        assertEquals(0, purge())
        assertTrue(clip.exists())
        assertEquals(clip.absolutePath, eventById(id).audioFilePath)
    }

    @Test
    fun `kept clip survives until the mark is removed`(): Unit = runBlocking {
        val clip = file(clipDir, "kept.wav", 100)
        val id = event(clip, 100, keep = true)
        assertEquals(0, purge())
        assertTrue(clip.exists())

        db.snoreDao().setKeepClip(id, false)
        assertEquals(1, purge())
        assertFalse(clip.exists())
    }

    @Test
    fun `shorter period expires earlier`(): Unit = runBlocking {
        event(file(clipDir, "week.wav", 8), 8)
        assertEquals(1, purge(RetentionPolicy(7)))
    }

    @Test
    fun `clip without event is only deleted when expired`(): Unit = runBlocking {
        val beingWritten = file(clipDir, "current.wav", 0)
        val leftover = file(clipDir, "leftover.wav", 15)
        assertEquals(1, purge())
        assertTrue(beingWritten.exists())
        assertFalse(leftover.exists())
    }

    @Test
    fun `file outside the clip folder is never touched`(): Unit = runBlocking {
        val outside = file(temp.root, "outside.wav", 100)
        event(File(clipDir, "../outside.wav"), 100)
        assertEquals(0, purge())
        assertTrue(outside.exists())
    }
}
