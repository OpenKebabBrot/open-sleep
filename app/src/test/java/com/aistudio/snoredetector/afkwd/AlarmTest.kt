package com.aistudio.snoredetector.afkwd

import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.UserManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import com.aistudio.snoredetector.afkwd.alarm.AlarmBootReceiver
import com.aistudio.snoredetector.afkwd.alarm.AlarmDismissReceiver
import com.aistudio.snoredetector.afkwd.alarm.AlarmRingingScreen
import com.aistudio.snoredetector.afkwd.alarm.AlarmRingingService
import com.aistudio.snoredetector.afkwd.alarm.AlarmScheduler
import com.aistudio.snoredetector.afkwd.alarm.AlarmSettings
import com.aistudio.snoredetector.afkwd.alarm.AlarmTriggerReceiver
import com.aistudio.snoredetector.afkwd.alarm.ScheduleResult
import com.aistudio.snoredetector.afkwd.service.SnoreDetectionService
import com.aistudio.snoredetector.afkwd.ui.theme.MyApplicationTheme
import com.aistudio.snoredetector.afkwd.viewmodel.SnoreViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AlarmTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var alarmManager: AlarmManager

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        alarmManager = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        AlarmSettings.storageContext(app)
            .getSharedPreferences(AlarmSettings.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        AlarmSettings(app).refresh()
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val um = app.getSystemService(Context.USER_SERVICE) as UserManager
        shadowOf(um).setUserUnlocked(true)
        AlarmScheduler.serviceStarter = { ctx, intent ->
            ContextCompat.startForegroundService(ctx, intent)
        }
    }

    @After
    fun tearDown() {
        AlarmScheduler.serviceStarter = { ctx, intent ->
            ContextCompat.startForegroundService(ctx, intent)
        }
        AlarmTriggerReceiver.releaseHandoffWakeLock()
    }

    @Test
    fun `computeNextTriggerMillis picks today when ahead and tomorrow when past`() {
        val zone = TimeZone.getTimeZone("Europe/Berlin")
        val morning = Calendar.getInstance(zone).apply {
            set(2026, Calendar.DECEMBER, 23, 6, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val sameDay = AlarmSettings.computeNextTriggerMillis(7, 0, morning, zone)
        val sameDayCal = Calendar.getInstance(zone).apply { timeInMillis = sameDay }
        assertEquals(23, sameDayCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(7, sameDayCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, sameDayCal.get(Calendar.MINUTE))

        val evening = Calendar.getInstance(zone).apply {
            set(2026, Calendar.DECEMBER, 23, 23, 15, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val nextDay = AlarmSettings.computeNextTriggerMillis(7, 0, evening, zone)
        val nextDayCal = Calendar.getInstance(zone).apply { timeInMillis = nextDay }
        assertEquals(24, nextDayCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(7, nextDayCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, nextDayCal.get(Calendar.MINUTE))
    }

    @Test
    fun `scheduleNext registers AlarmClockInfo and cancelArmed clears it`() {
        val now = System.currentTimeMillis()
        AlarmSettings(app).update { it.copy(hour = 7, minute = 15, enabled = true) }

        val result = AlarmScheduler.scheduleNext(app, nowMillis = now)
        assertTrue(result is ScheduleResult.Scheduled)
        val triggerAt = (result as ScheduleResult.Scheduled).triggerAtMillis

        val scheduled = alarmManager.nextAlarmClock
        assertNotNull(scheduled)
        assertEquals(triggerAt, scheduled!!.triggerTime)
        assertEquals(triggerAt, AlarmSettings(app).read().armedTriggerAtMillis)
        assertTrue(AlarmSettings(app).read().isArmed)

        AlarmScheduler.cancelArmed(app, disablePreference = false)
        assertNull(alarmManager.nextAlarmClock)
        assertFalse(AlarmSettings(app).read().isArmed)
        assertTrue("Preference stays enabled for next night", AlarmSettings(app).read().enabled)

        AlarmScheduler.cancelArmed(app, disablePreference = true)
        assertFalse(AlarmSettings(app).read().enabled)
    }

    @Test
    fun `scheduleNext handles denied exact alarm permission without crashing`() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        val result = AlarmScheduler.scheduleNext(app)
        assertEquals(ScheduleResult.PermissionDenied, result)
        assertFalse(AlarmSettings(app).read().isArmed)
    }

    @Test
    fun `trigger receiver starts ringing service and service clears one-time alarm on startForeground`() {
        val future = System.currentTimeMillis() + 60_000L
        AlarmSettings(app).update {
            it.copy(enabled = true, armedTriggerAtMillis = future, isSnoozed = false)
        }

        val receiver = AlarmTriggerReceiver()
        receiver.onReceive(
            app,
            Intent(AlarmScheduler.ACTION_ALARM_TRIGGER).putExtra(AlarmScheduler.EXTRA_IS_SNOOZE, false)
        )

        val started = shadowOf(app).nextStartedService
        assertNotNull(started)
        assertEquals(AlarmRingingService::class.java.name, started.component?.className)
        assertEquals(AlarmRingingService.ACTION_START_RINGING, started.action)

        // Running the service clears the one-time trigger after startForeground succeeds.
        val controller = Robolectric.buildService(AlarmRingingService::class.java, started).create()
        controller.startCommand(0, 1)
        assertTrue(AlarmRingingService.isRinging.value)
        assertFalse("One-time alarm must clear armedTriggerAtMillis once ringing starts", AlarmSettings(app).read().isArmed)
        controller.destroy()
    }

    @Test
    fun `rejected service start reschedules retry 30s later instead of losing alarm`() {
        val future = System.currentTimeMillis() + 60_000L
        AlarmSettings(app).update {
            it.copy(enabled = true, armedTriggerAtMillis = future, isSnoozed = false)
        }
        AlarmScheduler.serviceStarter = { _, _ ->
            throw IllegalStateException("ForegroundServiceStartNotAllowedException simulated")
        }

        val before = System.currentTimeMillis()
        val receiver = AlarmTriggerReceiver()
        receiver.onReceive(
            app,
            Intent(AlarmScheduler.ACTION_ALARM_TRIGGER).putExtra(AlarmScheduler.EXTRA_IS_SNOOZE, false)
        )

        val state = AlarmSettings(app).read()
        assertTrue("Alarm must remain armed for retry after service rejection", state.isArmed)
        assertTrue(state.armedTriggerAtMillis >= before + AlarmScheduler.START_RETRY_DELAY_MS - 1_000L)
        assertNotNull("Retry must be registered in AlarmManager", alarmManager.nextAlarmClock)
    }

    @Test
    fun `boot receiver restores future alarm in direct boot and discards stale alarm`() {
        val um = app.getSystemService(Context.USER_SERVICE) as UserManager
        shadowOf(um).setUserUnlocked(false) // Direct Boot: before first unlock

        val now = System.currentTimeMillis()
        val future = now + 2 * 60 * 60 * 1000L
        AlarmSettings(app).update {
            it.copy(hour = 7, minute = 0, enabled = true, armedTriggerAtMillis = future)
        }

        val bootReceiver = AlarmBootReceiver()
        bootReceiver.onReceive(app, Intent(Intent.ACTION_LOCKED_BOOT_COMPLETED))

        val restored = alarmManager.nextAlarmClock
        assertNotNull(restored)
        assertEquals(future, restored!!.triggerTime)

        // Stale alarm (> 15 min past) must be cleared, not rung hours later
        AlarmSettings(app).update {
            it.copy(enabled = true, armedTriggerAtMillis = now - 60 * 60 * 1000L)
        }
        bootReceiver.onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        assertFalse(AlarmSettings(app).read().isArmed)
    }

    @Test
    fun `boot restore and clock jump ring immediately when alarm is within missed window`() {
        val now = System.currentTimeMillis()
        AlarmSettings(app).update {
            it.copy(enabled = true, armedTriggerAtMillis = now - 3 * 60 * 1000L, isSnoozed = false)
        }

        // Also verifies TIME_SET/TIMEZONE_CHANGED does not push an already-due alarm to tomorrow.
        AlarmScheduler.restoreAfterBootOrTimeChange(app, nowMillis = now, recomputeWallClock = true)

        val started = shadowOf(app).nextStartedService
        assertNotNull(started)
        assertEquals(AlarmRingingService.ACTION_START_RINGING, started.action)
    }

    @Test
    fun `snooze keeps active night recording running and posts lockscreen dismiss notification`() {
        // Actually start SnoreDetectionService so this test proves snooze does NOT stop it.
        val snoreController = Robolectric.buildService(
            SnoreDetectionService::class.java,
            Intent(app, SnoreDetectionService::class.java)
        ).create()
        assertTrue(SnoreDetectionService.isServiceRunning.value)

        AlarmSettings(app).update { it.copy(enabled = true, snoozeMinutes = 9) }

        val controller = Robolectric.buildService(
            AlarmRingingService::class.java,
            Intent(app, AlarmRingingService::class.java).apply {
                action = AlarmRingingService.ACTION_START_RINGING
            }
        ).create()
        controller.startCommand(0, 1)

        assertTrue(AlarmRingingService.isRinging.value)
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        assertNotNull(nm.getNotificationChannel(AlarmRingingService.ALARM_CHANNEL_ID))

        val beforeSnooze = System.currentTimeMillis()
        controller.withIntent(
            Intent(app, AlarmRingingService::class.java).apply {
                action = AlarmRingingService.ACTION_SNOOZE
            }
        ).startCommand(0, 2)

        assertFalse(AlarmRingingService.isRinging.value)
        val state = AlarmSettings(app).read()
        assertTrue(state.isArmed)
        assertTrue(state.isSnoozed)
        assertTrue(state.armedTriggerAtMillis >= beforeSnooze + 8 * 60_000L)

        // Snooze notification with Dismiss must be visible on lockscreen
        val snoozeNotif = shadowOf(nm).getNotification(AlarmRingingService.SNOOZE_NOTIFICATION_ID)
        assertNotNull("Snooze notification must exist for lockscreen dismiss", snoozeNotif)

        // Snooze must NOT stop active SnoreDetectionService
        val stopped = shadowOf(app).nextStoppedService
        assertNull("Snooze must not stop active night recording", stopped)

        // Dismissing from snooze notification cancels snooze, removes notification, stops night, keeps enabled=true
        AlarmDismissReceiver().onReceive(app, Intent(AlarmScheduler.ACTION_DISMISS_SNOOZE))
        assertFalse(AlarmSettings(app).read().isArmed)
        assertFalse(AlarmSettings(app).read().isSnoozed)
        assertTrue("Preference stays enabled for next night", AlarmSettings(app).read().enabled)
        assertNull(shadowOf(nm).getNotification(AlarmRingingService.SNOOZE_NOTIFICATION_ID))
        val stoppedAfterDismiss = shadowOf(app).nextStoppedService
        assertNotNull("Dismissing snoozed alarm must stop SnoreDetectionService", stoppedAfterDismiss)
        assertEquals(SnoreDetectionService::class.java.name, stoppedAfterDismiss.component?.className)

        controller.destroy()
        snoreController.destroy()
    }

    @Test
    fun `snooze failure keeps alarm ringing instead of dropping it silently`() {
        AlarmSettings(app).update { it.copy(enabled = true, snoozeMinutes = 10) }
        val controller = Robolectric.buildService(
            AlarmRingingService::class.java,
            Intent(app, AlarmRingingService::class.java).apply {
                action = AlarmRingingService.ACTION_START_RINGING
            }
        ).create()
        controller.startCommand(0, 1)
        assertTrue(AlarmRingingService.isRinging.value)

        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        controller.withIntent(
            Intent(app, AlarmRingingService::class.java).apply {
                action = AlarmRingingService.ACTION_SNOOZE
            }
        ).startCommand(0, 2)

        assertTrue("Alarm must keep ringing if snooze scheduling fails", AlarmRingingService.isRinging.value)
        controller.destroy()
    }

    @Test
    fun `ringing service boosts alarm volume and restores it on dismiss while stopping night`() {
        val audioManager = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM).coerceAtLeast(2)
        audioManager.setStreamVolume(AudioManager.STREAM_ALARM, 1, 0)

        val snoreController = Robolectric.buildService(
            SnoreDetectionService::class.java,
            Intent(app, SnoreDetectionService::class.java)
        ).create()
        assertTrue(SnoreDetectionService.isServiceRunning.value)

        AlarmSettings(app).update {
            it.copy(enabled = true, armedTriggerAtMillis = System.currentTimeMillis() + 60_000L)
        }

        val alarmController = Robolectric.buildService(
            AlarmRingingService::class.java,
            Intent(app, AlarmRingingService::class.java).apply {
                action = AlarmRingingService.ACTION_START_RINGING
            }
        ).create()
        alarmController.startCommand(0, 1)

        assertEquals(maxVol, audioManager.getStreamVolume(AudioManager.STREAM_ALARM))

        alarmController.withIntent(
            Intent(app, AlarmRingingService::class.java).apply {
                action = AlarmRingingService.ACTION_DISMISS
            }
        ).startCommand(0, 2)

        assertFalse(AlarmRingingService.isRinging.value)
        assertEquals(1, audioManager.getStreamVolume(AudioManager.STREAM_ALARM))
        assertFalse(AlarmSettings(app).read().isArmed)
        assertTrue("Preference stays enabled for next night", AlarmSettings(app).read().enabled)

        val stopped = shadowOf(app).nextStoppedService
        assertNotNull("Dismissing alarm must stop active SnoreDetectionService", stopped)
        assertEquals(SnoreDetectionService::class.java.name, stopped.component?.className)

        alarmController.destroy()
        snoreController.destroy()
    }

    @Test
    fun `aufgewacht cancels armed or snoozed alarm and switch off stops ringing`() {
        val vm = SnoreViewModel(app)

        // Armed (not yet triggered) alarm is also cancelled by "Aufgewacht", keeping enabled=true
        AlarmSettings(app).update { it.copy(hour = 7, minute = 0, enabled = true) }
        AlarmScheduler.scheduleNext(app)
        assertTrue(AlarmSettings(app).read().isArmed)
        assertFalse(AlarmSettings(app).read().isSnoozed)

        vm.stopSleepSession()
        assertFalse("Aufgewacht before alarm time must cancel armed alarm", AlarmSettings(app).read().isArmed)
        assertNull(alarmManager.nextAlarmClock)
        assertTrue(AlarmSettings(app).read().enabled)
        assertEquals(SnoreDetectionService::class.java.name, shadowOf(app).nextStoppedService?.component?.className)

        // Active snooze is also cancelled by "Aufgewacht"
        AlarmSettings(app).update { it.copy(enabled = true, snoozeMinutes = 10) }
        AlarmScheduler.scheduleSnooze(app)
        assertTrue(AlarmSettings(app).read().isSnoozed)

        vm.stopSleepSession()
        assertFalse(AlarmSettings(app).read().isArmed)
        assertFalse(AlarmSettings(app).read().isSnoozed)
        assertTrue(AlarmSettings(app).read().enabled)
        assertEquals(SnoreDetectionService::class.java.name, shadowOf(app).nextStoppedService?.component?.className)

        // Turning switch OFF while ringing stops AlarmRingingService too
        val alarmController = Robolectric.buildService(
            AlarmRingingService::class.java,
            Intent(app, AlarmRingingService::class.java).apply {
                action = AlarmRingingService.ACTION_START_RINGING
            }
        ).create()
        alarmController.startCommand(0, 1)
        assertTrue(AlarmRingingService.isRinging.value)

        vm.toggleAlarmEnabled(false)
        assertFalse(AlarmSettings(app).read().enabled)
        val stoppedServices = generateSequence { shadowOf(app).nextStoppedService }.map { it.component?.className }.toList()
        assertTrue("Switch off during ringing must stop AlarmRingingService", AlarmRingingService::class.java.name in stoppedServices)
        assertTrue("Switch off during ringing must stop SnoreDetectionService", SnoreDetectionService::class.java.name in stoppedServices)
        alarmController.destroy()
    }

    @Test
    fun `startSleepWithAlarm arms alarm when enabled and skips when disabled`() {
        val vm = SnoreViewModel(app)

        // Disabled by default -> no alarm scheduled when going to sleep
        vm.startSleepWithAlarm()
        assertFalse(AlarmSettings(app).read().isArmed)

        // Enable alarm (e.g. from previous night: enabled=true, armed=0) -> going to sleep arms it
        AlarmSettings(app).update { it.copy(hour = 6, minute = 45, enabled = true, armedTriggerAtMillis = 0L) }
        vm.startSleepWithAlarm()
        assertTrue(AlarmSettings(app).read().isArmed)
        assertNotNull(alarmManager.nextAlarmClock)
    }

    @Test
    fun `snooze minutes and ringtone persist and reset to defaults`() {
        val vm = SnoreViewModel(app)
        assertEquals(AlarmSettings.DEFAULT_SNOOZE_MINUTES, vm.alarmState.value.snoozeMinutes)
        assertNull(vm.alarmState.value.ringtoneUri)

        vm.updateSnoozeMinutes(15)
        vm.updateAlarmRingtone("content://media/internal/audio/media/42")
        assertEquals(15, AlarmSettings(app).read().snoozeMinutes)
        assertEquals("content://media/internal/audio/media/42", AlarmSettings(app).read().ringtoneUri)

        vm.resetAllSettingsToDefaults()
        assertEquals(AlarmSettings.DEFAULT_SNOOZE_MINUTES, AlarmSettings(app).read().snoozeMinutes)
        assertNull(AlarmSettings(app).read().ringtoneUri)
    }

    @Test
    fun `lockscreen ringing screen renders snooze and dismiss actions`() {
        var snoozed = false
        var dismissed = false

        composeTestRule.setContent {
            MyApplicationTheme {
                AlarmRingingScreen(
                    isSnoozeRing = false,
                    snoozeMinutes = 9,
                    onSnooze = { snoozed = true },
                    onDismiss = { dismissed = true }
                )
            }
        }

        composeTestRule.onNodeWithText("Wecker").assertIsDisplayed()
        composeTestRule.onNodeWithText("Schlummern (9 Min.)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Ausschalten").assertIsDisplayed()

        composeTestRule.onNodeWithTag("alarm_snooze_button").performClick()
        assertTrue(snoozed)

        composeTestRule.onNodeWithTag("alarm_dismiss_button").performClick()
        assertTrue(dismissed)
    }
}
