package com.aistudio.snoredetector.afkwd.alarm

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

data class AlarmPermissionState(
    val canScheduleExact: Boolean,
    val canUseFullScreen: Boolean,
    val notificationsReady: Boolean
)

@Composable
fun rememberAlarmPermissions(): AlarmPermissionState {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var state by remember {
        mutableStateOf(
            AlarmPermissionState(
                canScheduleExact = AlarmScheduler.canScheduleExactAlarms(context),
                canUseFullScreen = AlarmScheduler.canUseFullScreenIntent(context),
                notificationsReady = AlarmScheduler.areAlarmNotificationsReady(context)
            )
        )
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                state = AlarmPermissionState(
                    canScheduleExact = AlarmScheduler.canScheduleExactAlarms(context),
                    canUseFullScreen = AlarmScheduler.canUseFullScreenIntent(context),
                    notificationsReady = AlarmScheduler.areAlarmNotificationsReady(context)
                )
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return state
}

@Composable
fun AlarmDashboardCard(
    alarmState: AlarmState,
    isRinging: Boolean,
    permissions: AlarmPermissionState,
    onSetTime: (Int, Int) -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onArmNow: () -> Unit,
    onDismissAlarm: () -> Unit,
    onOpenRingingScreen: () -> Unit
) {
    val context = LocalContext.current
    var showTimePicker by remember { mutableStateOf(false) }

    val statusText = when {
        isRinging -> "Klingelt gerade"
        alarmState.isArmed && alarmState.isSnoozed ->
            "Schlummert bis ${AlarmSettings.formatTriggerLabel(alarmState.armedTriggerAtMillis)}"
        alarmState.isArmed ->
            "Gestellt für ${AlarmSettings.formatTriggerLabel(alarmState.armedTriggerAtMillis)}"
        alarmState.enabled ->
            "Bereit · wird mit „Schlafen gehen“ gestellt"
        else -> "Wecker aus"
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(
            1.dp,
            if (alarmState.isArmed || isRinging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        ),
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("alarm_dashboard_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { showTimePicker = true }
                        .testTag("alarm_time_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Notifications,
                        contentDescription = "Wecker",
                        tint = if (alarmState.enabled || alarmState.isArmed) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(28.dp)
                    )
                    Column {
                        Text(
                            text = AlarmSettings.formatTime(alarmState.hour, alarmState.minute),
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = statusText,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Switch(
                    checked = alarmState.enabled || alarmState.isArmed || isRinging,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.primary,
                        checkedTrackColor = MaterialTheme.colorScheme.primaryContainer
                    ),
                    modifier = Modifier.testTag("alarm_enabled_switch")
                )
            }

            if (isRinging) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenRingingScreen,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Öffnen")
                    }
                    Button(
                        onClick = onDismissAlarm,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("alarm_card_dismiss_button")
                    ) {
                        Text("Ausschalten")
                    }
                }
            } else if (alarmState.isArmed && alarmState.isSnoozed) {
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = onDismissAlarm,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("alarm_card_dismiss_snooze_button")
                ) {
                    Text("Wecker ausschalten")
                }
            } else if (alarmState.enabled && !alarmState.isArmed) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onArmNow,
                    modifier = Modifier.testTag("alarm_arm_now_button")
                ) {
                    Text("Wecker jetzt stellen")
                }
            }

            if (!permissions.canScheduleExact) {
                Spacer(modifier = Modifier.height(10.dp))
                AlarmPermissionBanner(
                    text = "Berechtigung für exakte Wecker fehlt. Ohne sie kann der Wecker nicht zuverlässig klingeln.",
                    buttonLabel = "Erlauben",
                    onClick = { openExactAlarmSettings(context) }
                )
            }

            if (!permissions.notificationsReady) {
                Spacer(modifier = Modifier.height(10.dp))
                AlarmPermissionBanner(
                    text = "Benachrichtigungen oder der Kanal „Wecker“ sind deaktiviert. Ohne sie erscheinen Schlummern und Ausschalten nicht auf dem Sperrbildschirm.",
                    buttonLabel = "Benachrichtigungen öffnen",
                    onClick = { openNotificationSettings(context) }
                )
            }

            if (permissions.canScheduleExact && permissions.notificationsReady && !permissions.canUseFullScreen) {
                Spacer(modifier = Modifier.height(10.dp))
                AlarmPermissionBanner(
                    text = "Vollbild-Hinweis auf dem Sperrbildschirm ist aus. Erlauben, damit Schlummern und Ausschalten direkt erscheinen.",
                    buttonLabel = "Einstellungen öffnen",
                    onClick = { openFullScreenIntentSettings(context) }
                )
            }
        }
    }

    if (showTimePicker) {
        AlarmTimePickerDialog(
            initialHour = alarmState.hour,
            initialMinute = alarmState.minute,
            onDismiss = { showTimePicker = false },
            onConfirm = { hour, minute ->
                showTimePicker = false
                onSetTime(hour, minute)
            }
        )
    }
}

@Composable
private fun AlarmPermissionBanner(
    text: String,
    buttonLabel: String,
    onClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = text,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            OutlinedButton(onClick = onClick) {
                Text(buttonLabel, fontSize = 12.sp)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit
) {
    val pickerState = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = true
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Weckzeit wählen", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                TimePicker(state = pickerState)
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(pickerState.hour, pickerState.minute) }) {
                Text("Stellen")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Abbrechen")
            }
        }
    )
}

@Composable
fun AlarmSettingsCard(
    alarmState: AlarmState,
    isPreviewPlaying: Boolean,
    permissions: AlarmPermissionState,
    onSnoozeMinutesChange: (Int) -> Unit,
    onRingtoneChange: (String?) -> Unit,
    onTogglePreview: () -> Unit,
    onStopPreview: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentToneTitle = remember(alarmState.ringtoneUri) {
        resolveRingtoneTitle(context, alarmState.ringtoneUri)
    }

    // Stop tone preview when leaving the settings screen or backgrounding the app.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) onStopPreview()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            onStopPreview()
        }
    }

    val ringtonePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val pickedUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        }
        val normalized = if (pickedUri == null || pickedUri == Settings.System.DEFAULT_ALARM_ALERT_URI) {
            null
        } else {
            pickedUri.toString()
        }
        onRingtoneChange(normalized)
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("alarm_settings_card")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "Schlummerzeit",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "So lange pausiert der Wecker beim Schlummern. Die Nachtaufzeichnung läuft dabei weiter. (Standard: 10 Min.)",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AlarmSettings.SNOOZE_OPTIONS.forEach { minutes ->
                    FilterChip(
                        selected = alarmState.snoozeMinutes == minutes,
                        onClick = { onSnoozeMinutesChange(minutes) },
                        label = { Text("$minutes Min.", fontSize = 12.sp) },
                        modifier = Modifier.testTag("snooze_chip_$minutes")
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Weckton",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Aktuell: $currentToneTitle\nSpielt beim Wecken über den Android-Weckerkanal auf voller Lautstärke. „Testen“ nutzt deine aktuelle Weckerlautstärke.",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        onStopPreview()
                        val existingUri = alarmState.ringtoneUri?.let { Uri.parse(it) }
                            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Weckton wählen")
                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existingUri)
                        }
                        ringtonePickerLauncher.launch(intent)
                    },
                    modifier = Modifier.testTag("pick_alarm_tone_button")
                ) {
                    Text("Ton wählen", fontSize = 12.sp)
                }

                OutlinedButton(
                    onClick = onTogglePreview,
                    modifier = Modifier.testTag("preview_alarm_tone_button")
                ) {
                    Icon(
                        imageVector = if (isPreviewPlaying) Icons.Default.Close else Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    Text(if (isPreviewPlaying) "Stopp" else "Testen", fontSize = 12.sp)
                }

                if (alarmState.ringtoneUri != null) {
                    TextButton(
                        onClick = { onRingtoneChange(null) },
                        modifier = Modifier.testTag("reset_alarm_tone_button")
                    ) {
                        Text("Standard", fontSize = 12.sp)
                    }
                }
            }

            if (!permissions.canScheduleExact) {
                AlarmPermissionBanner(
                    text = "Exakte Wecker sind in den Android-Einstellungen deaktiviert.",
                    buttonLabel = "Exakte Wecker erlauben",
                    onClick = { openExactAlarmSettings(context) }
                )
            }
            if (!permissions.notificationsReady) {
                AlarmPermissionBanner(
                    text = "Benachrichtigungen oder der Kanal „Wecker“ sind deaktiviert.",
                    buttonLabel = "Benachrichtigungen öffnen",
                    onClick = { openNotificationSettings(context) }
                )
            }
            if (!permissions.canUseFullScreen) {
                AlarmPermissionBanner(
                    text = "Vollbild-Wecker auf dem Sperrbildschirm ist deaktiviert.",
                    buttonLabel = "Sperrbildschirm-Vollbild erlauben",
                    onClick = { openFullScreenIntentSettings(context) }
                )
            }
        }
    }
}

internal fun resolveRingtoneTitle(context: Context, uriString: String?): String {
    if (uriString.isNullOrBlank()) return "Standard-Weckton (sehr laut)"
    return runCatching {
        val uri = Uri.parse(uriString)
        RingtoneManager.getRingtone(context, uri)?.getTitle(context)?.takeIf { it.isNotBlank() }
    }.getOrNull() ?: "Eigener Weckton"
}

private fun openExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            data = Uri.parse("package:${context.packageName}")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { context.startActivity(intent) }
    }
}

private fun openNotificationSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
    } else {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
    }
    runCatching { context.startActivity(intent) }
}

private fun openFullScreenIntentSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        val intent = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
            data = Uri.parse("package:${context.packageName}")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { context.startActivity(intent) }
    }
}
