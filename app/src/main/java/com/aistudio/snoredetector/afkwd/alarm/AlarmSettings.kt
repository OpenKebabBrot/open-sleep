package com.aistudio.snoredetector.afkwd.alarm

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

data class AlarmState(
    val hour: Int = AlarmSettings.DEFAULT_HOUR,
    val minute: Int = AlarmSettings.DEFAULT_MINUTE,
    val enabled: Boolean = false,
    val armedTriggerAtMillis: Long = 0L,
    val isSnoozed: Boolean = false,
    val snoozeMinutes: Int = AlarmSettings.DEFAULT_SNOOZE_MINUTES,
    val ringtoneUri: String? = null
) {
    val isArmed: Boolean get() = armedTriggerAtMillis > 0L
}

/**
 * Persists one-time alarm settings in device-protected storage so alarms survive a reboot
 * even while the phone is still at the lockscreen (Direct Boot).
 */
class AlarmSettings(context: Context) {

    private val prefs: SharedPreferences = storageContext(context)
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun read(): AlarmState = AlarmState(
        hour = prefs.getInt(KEY_HOUR, DEFAULT_HOUR).coerceIn(0, 23),
        minute = prefs.getInt(KEY_MINUTE, DEFAULT_MINUTE).coerceIn(0, 59),
        enabled = prefs.getBoolean(KEY_ENABLED, false),
        armedTriggerAtMillis = prefs.getLong(KEY_ARMED_TRIGGER, 0L).coerceAtLeast(0L),
        isSnoozed = prefs.getBoolean(KEY_IS_SNOOZED, false),
        snoozeMinutes = prefs.getInt(KEY_SNOOZE_MINUTES, DEFAULT_SNOOZE_MINUTES).coerceIn(1, 60),
        ringtoneUri = prefs.getString(KEY_RINGTONE_URI, null)?.takeIf { it.isNotBlank() }
    )

    fun update(transform: (AlarmState) -> AlarmState): AlarmState {
        val next = synchronized(LOCK) {
            val updated = transform(read())
            val sanitized = updated.copy(
                hour = updated.hour.coerceIn(0, 23),
                minute = updated.minute.coerceIn(0, 59),
                armedTriggerAtMillis = updated.armedTriggerAtMillis.coerceAtLeast(0L),
                snoozeMinutes = updated.snoozeMinutes.coerceIn(1, 60),
                ringtoneUri = updated.ringtoneUri?.takeIf { it.isNotBlank() }
            )
            prefs.edit()
                .putInt(KEY_HOUR, sanitized.hour)
                .putInt(KEY_MINUTE, sanitized.minute)
                .putBoolean(KEY_ENABLED, sanitized.enabled)
                .putLong(KEY_ARMED_TRIGGER, sanitized.armedTriggerAtMillis)
                .putBoolean(KEY_IS_SNOOZED, sanitized.isSnoozed)
                .putInt(KEY_SNOOZE_MINUTES, sanitized.snoozeMinutes)
                .apply {
                    if (sanitized.ringtoneUri == null) remove(KEY_RINGTONE_URI)
                    else putString(KEY_RINGTONE_URI, sanitized.ringtoneUri)
                }
                .commit()
            sanitized
        }
        _state.value = next
        return next
    }

    fun refresh(): AlarmState {
        val current = read()
        _state.value = current
        return current
    }

    companion object {
        private val LOCK = Any()

        const val PREFS_NAME = "open_sleep_alarm_preferences"
        const val DEFAULT_HOUR = 7
        const val DEFAULT_MINUTE = 0
        const val DEFAULT_SNOOZE_MINUTES = 10
        val SNOOZE_OPTIONS = listOf(5, 9, 10, 15)

        private const val KEY_HOUR = "alarm_hour"
        private const val KEY_MINUTE = "alarm_minute"
        private const val KEY_ENABLED = "alarm_enabled"
        private const val KEY_ARMED_TRIGGER = "alarm_armed_trigger_millis"
        private const val KEY_IS_SNOOZED = "alarm_is_snoozed"
        private const val KEY_SNOOZE_MINUTES = "alarm_snooze_minutes"
        private const val KEY_RINGTONE_URI = "alarm_ringtone_uri"

        private val _state = MutableStateFlow(AlarmState())
        val state: StateFlow<AlarmState> = _state.asStateFlow()

        fun storageContext(context: Context): Context {
            val appCtx = context.applicationContext ?: context
            return appCtx.createDeviceProtectedStorageContext()
        }

        /** Next wall-clock occurrence strictly after [nowMillis] in [zone]. */
        fun computeNextTriggerMillis(
            hour: Int,
            minute: Int,
            nowMillis: Long,
            zone: TimeZone = TimeZone.getDefault()
        ): Long {
            val cal = Calendar.getInstance(zone).apply {
                timeInMillis = nowMillis
                set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
                set(Calendar.MINUTE, minute.coerceIn(0, 59))
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (cal.timeInMillis <= nowMillis) {
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }
            return cal.timeInMillis
        }

        fun formatTime(hour: Int, minute: Int): String =
            String.format(Locale.GERMANY, "%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))

        fun formatTriggerLabel(
            triggerAtMillis: Long,
            nowMillis: Long = System.currentTimeMillis(),
            zone: TimeZone = TimeZone.getDefault()
        ): String {
            val nowCal = Calendar.getInstance(zone).apply { timeInMillis = nowMillis }
            val targetCal = Calendar.getInstance(zone).apply { timeInMillis = triggerAtMillis }
            val timeStr = formatTime(
                targetCal.get(Calendar.HOUR_OF_DAY),
                targetCal.get(Calendar.MINUTE)
            )
            val sameDay = nowCal.get(Calendar.YEAR) == targetCal.get(Calendar.YEAR) &&
                nowCal.get(Calendar.DAY_OF_YEAR) == targetCal.get(Calendar.DAY_OF_YEAR)
            if (sameDay) return "heute, $timeStr"

            nowCal.add(Calendar.DAY_OF_YEAR, 1)
            val nextDay = nowCal.get(Calendar.YEAR) == targetCal.get(Calendar.YEAR) &&
                nowCal.get(Calendar.DAY_OF_YEAR) == targetCal.get(Calendar.DAY_OF_YEAR)
            if (nextDay) return "morgen, $timeStr"

            return timeStr
        }
    }
}
