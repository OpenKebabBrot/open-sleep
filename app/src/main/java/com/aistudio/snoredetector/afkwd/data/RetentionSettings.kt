package com.aistudio.snoredetector.afkwd.data

import android.content.SharedPreferences

/**
 * Persists the user's local audio-retention choice.
 *
 * Default (Cedrik, 2026-12-07): raw WAVs are deleted after 7 days; event
 * snippets and analysis results are kept. Stored locally in SharedPreferences,
 * never uploaded.
 */
class RetentionSettings(private val prefs: SharedPreferences) {

    var retentionDays: Int
        get() = prefs.getInt(KEY_DAYS, RetentionPolicy.DEFAULT_RAW_RETENTION_DAYS).coerceAtLeast(0)
        set(value) = prefs.edit().putInt(KEY_DAYS, value.coerceAtLeast(0)).apply()

    var keepEventSnippets: Boolean
        get() = prefs.getBoolean(KEY_KEEP_SNIPPETS, true)
        set(value) = prefs.edit().putBoolean(KEY_KEEP_SNIPPETS, value).apply()

    fun policy(): RetentionPolicy = RetentionPolicy(
        rawAudioRetentionDays = retentionDays,
        keepEventSnippets = keepEventSnippets
    )

    companion object {
        const val KEY_DAYS = "rawAudioRetentionDays"
        const val KEY_KEEP_SNIPPETS = "keepEventSnippets"
    }
}
