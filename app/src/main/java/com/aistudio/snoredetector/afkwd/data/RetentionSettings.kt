package com.aistudio.snoredetector.afkwd.data

import android.content.SharedPreferences

/** Persists the clip retention period locally. */
class RetentionSettings(private val prefs: SharedPreferences) {

    var retentionDays: Int
        get() = prefs.getInt(KEY_DAYS, RetentionPolicy.DEFAULT_RETENTION_DAYS).coerceAtLeast(1)
        set(value) = prefs.edit().putInt(KEY_DAYS, value.coerceAtLeast(1)).apply()

    fun policy(): RetentionPolicy = RetentionPolicy(retentionDays)

    companion object {
        const val PREFS_NAME = "snore_detector_preferences"
        const val KEY_DAYS = "clipRetentionDays"
    }
}
