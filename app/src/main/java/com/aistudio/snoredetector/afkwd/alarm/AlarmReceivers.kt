package com.aistudio.snoredetector.afkwd.alarm

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.util.Log

/** Fired by [AlarmManager.setAlarmClock]; hands off to [AlarmRingingService] with wake lock and retry fallback. */
class AlarmTriggerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != AlarmScheduler.ACTION_ALARM_TRIGGER) return

        val isSnooze = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_SNOOZE, false)
        val retryCount = intent.getIntExtra(AlarmScheduler.EXTRA_RETRY_COUNT, 0)
        Log.i(TAG, "Alarm triggered (isSnooze=$isSnooze, retry=$retryCount)")

        // Hold CPU awake across the async handoff to AlarmRingingService; released by the service or the 10 s timeout.
        acquireHandoffWakeLock(context)

        // State is cleared inside AlarmRingingService after startForeground succeeds (or retried on failure).
        val started = AlarmScheduler.startRingingOrRetry(context, isSnooze = isSnooze, retryCount = retryCount)
        if (!started) {
            releaseHandoffWakeLock()
        }
    }

    companion object {
        private const val TAG = "AlarmTriggerReceiver"
        private val LOCK = Any()
        private var handoffWakeLock: PowerManager.WakeLock? = null

        private fun acquireHandoffWakeLock(context: Context) {
            synchronized(LOCK) {
                val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
                runCatching { if (handoffWakeLock?.isHeld == true) handoffWakeLock?.release() }
                handoffWakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "open-sleep::AlarmTrigger").apply {
                    setReferenceCounted(false)
                    acquire(10_000L)
                }
            }
        }

        internal fun releaseHandoffWakeLock() {
            synchronized(LOCK) {
                runCatching {
                    if (handoffWakeLock?.isHeld == true) handoffWakeLock?.release()
                }
                handoffWakeLock = null
            }
        }
    }
}

/** Handles the "Ausschalten" action on the snooze lockscreen notification without starting a background service. */
class AlarmDismissReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != AlarmScheduler.ACTION_DISMISS_SNOOZE) return
        Log.i(TAG, "Snoozed alarm dismissed from notification")
        AlarmScheduler.dismissActiveAlarm(context, disablePreference = false)
    }

    companion object {
        private const val TAG = "AlarmDismissReceiver"
    }
}

/** Restores an armed one-time alarm after reboot (including Direct Boot), app update, or clock changes. */
class AlarmBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        when (action) {
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> {
                Log.i(TAG, "Restoring alarm after $action")
                AlarmScheduler.restoreAfterBootOrTimeChange(context, recomputeWallClock = false)
            }
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                Log.i(TAG, "Recomputing wall-clock alarm after $action")
                AlarmScheduler.restoreAfterBootOrTimeChange(context, recomputeWallClock = true)
            }
        }
    }

    companion object {
        private const val TAG = "AlarmBootReceiver"
    }
}
