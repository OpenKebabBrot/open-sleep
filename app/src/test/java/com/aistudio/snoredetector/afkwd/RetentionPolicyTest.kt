package com.aistudio.snoredetector.afkwd

import com.aistudio.snoredetector.afkwd.data.AudioFileRef
import com.aistudio.snoredetector.afkwd.data.RetentionPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RetentionPolicyTest {

    private val day = RetentionPolicy.MILLIS_PER_DAY
    private val now = 1_800_000_000_000L

    @Test
    fun `default is seven days`() {
        assertEquals(7, RetentionPolicy().rawAudioRetentionDays)
    }

    @Test
    fun `raw file older than retention expires`() {
        val policy = RetentionPolicy()
        val files = listOf(AudioFileRef("/a/old.wav", now - 8 * day, isEventSnippet = false))
        assertEquals(1, policy.expiredFiles(now, files).size)
    }

    @Test
    fun `recent raw file survives`() {
        val policy = RetentionPolicy()
        val files = listOf(AudioFileRef("/a/new.wav", now - 1 * day, isEventSnippet = false))
        assertTrue(policy.expiredFiles(now, files).isEmpty())
    }

    @Test
    fun `event snippet is kept even when old`() {
        val policy = RetentionPolicy()
        val files = listOf(AudioFileRef("/a/snippet.wav", now - 100 * day, isEventSnippet = true))
        assertTrue(policy.expiredFiles(now, files).isEmpty())
    }

    @Test
    fun `turning off snippet retention expires old snippets`() {
        val policy = RetentionPolicy(keepEventSnippets = false)
        val files = listOf(AudioFileRef("/a/snippet.wav", now - 100 * day, isEventSnippet = true))
        assertEquals(1, policy.expiredFiles(now, files).size)
    }

    @Test
    fun `zero days expires everything raw immediately`() {
        val policy = RetentionPolicy(rawAudioRetentionDays = 0)
        val files = listOf(AudioFileRef("/a/x.wav", now - 1, isEventSnippet = false))
        assertEquals(1, policy.expiredFiles(now, files).size)
    }
}
