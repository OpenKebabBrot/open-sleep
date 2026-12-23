package com.aistudio.snoredetector.afkwd

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.aistudio.snoredetector.afkwd.data.ErrorLog
import com.aistudio.snoredetector.afkwd.data.ErrorLogger
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.snoredetector.afkwd.alarm.AlarmDashboardCard
import com.aistudio.snoredetector.afkwd.alarm.AlarmRingingActivity
import com.aistudio.snoredetector.afkwd.alarm.AlarmRingingService
import com.aistudio.snoredetector.afkwd.alarm.AlarmSettingsCard
import com.aistudio.snoredetector.afkwd.alarm.rememberAlarmPermissions
import com.aistudio.snoredetector.afkwd.audio.AudioInputDevice
import com.aistudio.snoredetector.afkwd.audio.AudioInputManager
import com.aistudio.snoredetector.afkwd.data.AudioExportManager
import com.aistudio.snoredetector.afkwd.data.ExportSummary
import com.aistudio.snoredetector.afkwd.data.SleepNight
import com.aistudio.snoredetector.afkwd.data.SnoreEvent
import com.aistudio.snoredetector.afkwd.dsp.AmplitudePoint
import androidx.core.content.ContextCompat
import com.aistudio.snoredetector.afkwd.service.SnoreDetectionService
import com.aistudio.snoredetector.afkwd.ui.GuideTab
import com.aistudio.snoredetector.afkwd.ui.SleepCurveSection
import com.aistudio.snoredetector.afkwd.ui.formatNight
import com.aistudio.snoredetector.afkwd.ui.theme.MyApplicationTheme
import com.aistudio.snoredetector.afkwd.ui.theme.ThemeMode
import com.aistudio.snoredetector.afkwd.viewmodel.SnoreViewModel
import kotlinx.coroutines.flow.flowOf
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val viewModel: SnoreViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val themeMode by viewModel.themeMode.collectAsState()
            val dynamicColor by viewModel.dynamicColor.collectAsState()

            MyApplicationTheme(
                themeMode = themeMode,
                dynamicColor = dynamicColor
            ) {
                var selectedTab by rememberSaveable { mutableStateOf(0) } // survives rotation (#11)
                val context = LocalContext.current
                
                // Permission Request Logic
                var hasMicPermission by remember {
                    mutableStateOf(
                        ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                    )
                }

                var hasNotificationPermission by remember {
                    mutableStateOf(
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS
                            ) == PackageManager.PERMISSION_GRANTED
                        } else true
                    )
                }

                var hasBluetoothPermission by remember {
                    mutableStateOf(
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.BLUETOOTH_CONNECT
                            ) == PackageManager.PERMISSION_GRANTED
                        } else true
                    )
                }

                val permissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions()
                ) { permissions ->
                    hasMicPermission = permissions[Manifest.permission.RECORD_AUDIO] == true
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        hasNotificationPermission = permissions[Manifest.permission.POST_NOTIFICATIONS] == true
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        hasBluetoothPermission = permissions[Manifest.permission.BLUETOOTH_CONNECT] == true
                    }
                    viewModel.refreshAvailableInputDevices()
                }

                // Auto request on launch
                LaunchedEffect(Unit) {
                    val list = mutableListOf<String>()
                    if (!hasMicPermission) list.add(Manifest.permission.RECORD_AUDIO)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
                        list.add(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !hasBluetoothPermission) {
                        list.add(Manifest.permission.BLUETOOTH_CONNECT)
                    }
                    if (list.isNotEmpty()) {
                        permissionLauncher.launch(list.toTypedArray())
                    }
                }

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    bottomBar = {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 8.dp,
                            modifier = Modifier.testTag("app_bottom_bar")
                        ) {
                            NavigationBarItem(
                                selected = selectedTab == 0,
                                onClick = { selectedTab = 0 },
                                label = { Text("Start", fontWeight = FontWeight.SemiBold) },
                                icon = {
                                    Icon(
                                        imageVector = Icons.Default.Home,
                                        contentDescription = "Start"
                                    )
                                }
                            )
                            NavigationBarItem(
                                selected = selectedTab == 1,
                                onClick = { selectedTab = 1 },
                                label = { Text("Verlauf", fontWeight = FontWeight.SemiBold) },
                                icon = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.List,
                                        contentDescription = "Verlauf"
                                    )
                                }
                            )
                            NavigationBarItem(
                                selected = selectedTab == 2,
                                onClick = { selectedTab = 2 },
                                label = { Text("Einstellungen", fontWeight = FontWeight.SemiBold) },
                                icon = {
                                    Icon(
                                        imageVector = Icons.Default.Settings,
                                        contentDescription = "Einstellungen"
                                    )
                                }
                            )
                            NavigationBarItem(
                                selected = selectedTab == 3,
                                onClick = { selectedTab = 3 },
                                label = { Text("Anleitung", fontWeight = FontWeight.SemiBold) },
                                icon = {
                                    Icon(
                                        imageVector = Icons.Default.Info,
                                        contentDescription = "Anleitung"
                                    )
                                },
                                modifier = Modifier.testTag("nav_guide_tab")
                            )
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            .padding(innerPadding)
                    ) {
                        if (!hasMicPermission) {
                            PermissionExplanationScreen {
                                permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                            }
                        } else {
                            when (selectedTab) {
                                0 -> DashboardTab(viewModel)
                                1 -> HistoryTab(viewModel)
                                2 -> SettingsTab(viewModel)
                                3 -> GuideTab()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PermissionExplanationScreen(onTriggerRequest: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Default.Warning,
            contentDescription = "Hinweis zum Mikrofonzugriff",
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(72.dp)
        )
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = "Mikrofonzugriff nötig",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Um Schnarchen zu erkennen, braucht die App Zugriff auf das Mikrofon.\n\nAlles wird nur auf diesem Gerät ausgewertet. Es werden keine Daten verschickt.",
            fontSize = 15.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            lineHeight = 22.sp
        )
        Spacer(modifier = Modifier.height(32.dp))
        Button(
            onClick = onTriggerRequest,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("request_permission_button")
        ) {
            Text("Mikrofonzugriff erlauben", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun DashboardTab(viewModel: SnoreViewModel) {
    val isRunning by SnoreDetectionService.isServiceRunning.collectAsState()
    val isCurrentlySnoring by SnoreDetectionService.isCurrentlySnoring.collectAsState()
    val alarmState by viewModel.alarmState.collectAsState()
    val isAlarmRinging by AlarmRingingService.isRinging.collectAsState()
    val alarmNotice by viewModel.alarmNotice.collectAsState()
    val alarmPermissions = rememberAlarmPermissions()
    val timelineData by viewModel.timelineDisplayState.collectAsState()
    val errorMsg by SnoreDetectionService.serviceError.collectAsState()
    val configuredInputDeviceName by SnoreDetectionService.configuredInputDeviceName.collectAsState()
    val activeInputDeviceName by SnoreDetectionService.activeInputDeviceName.collectAsState()
    val isFallbackActive by SnoreDetectionService.isFallbackActive.collectAsState()
    val selectedAudioInputName by viewModel.selectedAudioInputName.collectAsState()
    
    val sessionStartTime by SnoreDetectionService.sessionStartTime.collectAsState()
    val sessionEventCount by SnoreDetectionService.sessionEventCount.collectAsState()
    val nights by viewModel.nights.collectAsState()
    val isDetectionSuspendedForMedia by SnoreDetectionService.isDetectionSuspendedForMedia.collectAsState()
    val isMediaPlaying by SnoreDetectionService.isMediaPlaying.collectAsState()
    
    val rmsDbThreshold by viewModel.rmsDbThreshold.collectAsState()
    val zcrThreshold by viewModel.zcrThreshold.collectAsState()
    val bandEnergyThreshold by viewModel.bandEnergyThreshold.collectAsState()
    val lowFreqRatioThreshold by viewModel.lowFreqRatioThreshold.collectAsState()
    val useRms by viewModel.useRms.collectAsState()
    val useZcr by viewModel.useZcr.collectAsState()
    val useBandEnergy by viewModel.useBandEnergy.collectAsState()
    val useLowFreqRatio by viewModel.useLowFreqRatio.collectAsState()
    
    val context = LocalContext.current

    LaunchedEffect(errorMsg) {
        errorMsg?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
        }
    }

    LaunchedEffect(alarmNotice) {
        alarmNotice?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            viewModel.clearAlarmNotice()
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // App Title Header
        item(key = "dashboard_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "open-sleep",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Normal,
                            color = MaterialTheme.colorScheme.onBackground,
                            fontFamily = FontFamily.SansSerif
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "FOSS",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Text(
                        text = "Lokaler Schlaf-Tracker",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                
                // Status Indicator
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(32.dp))
                        .background(
                            if (isRunning) {
                                if (isCurrentlySnoring) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else if (isDetectionSuspendedForMedia) {
                                    MaterialTheme.colorScheme.tertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer
                                }
                            } else MaterialTheme.colorScheme.surfaceVariant
                        )
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isRunning) {
                                        if (isCurrentlySnoring) {
                                            MaterialTheme.colorScheme.error
                                        } else if (isDetectionSuspendedForMedia) {
                                            MaterialTheme.colorScheme.tertiary
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        }
                                     } else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isRunning) {
                                if (isCurrentlySnoring) {
                                    "SCHNARCHEN"
                                } else if (isDetectionSuspendedForMedia) {
                                    "PAUSIERT"
                                } else {
                                    "LÄUFT"
                                }
                            } else "AUS",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isRunning) {
                                if (isCurrentlySnoring) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else if (isDetectionSuspendedForMedia) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                }
                            } else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Master Control Start/Stop button
        item(key = "dashboard_control_button") {
            if (isRunning) {
                Button(
                    onClick = { viewModel.stopSleepSession() },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(72.dp)
                        .testTag("dashboard_stop_button"),
                    shape = RoundedCornerShape(36.dp)
                ) {
                    Text("Aufgewacht", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
            } else {
                Button(
                    onClick = { viewModel.startSleepWithAlarm() },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(72.dp)
                        .testTag("dashboard_start_button"),
                    shape = RoundedCornerShape(36.dp)
                ) {
                    Text("Schlafen gehen", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // One-time alarm control right below Start/Stop
        item(key = "dashboard_alarm_card") {
            AlarmDashboardCard(
                alarmState = alarmState,
                isRinging = isAlarmRinging,
                permissions = alarmPermissions,
                onSetTime = { hour, minute -> viewModel.setAlarmTime(hour, minute) },
                onToggleEnabled = { enabled -> viewModel.toggleAlarmEnabled(enabled) },
                onArmNow = { viewModel.armAlarmNow() },
                onDismissAlarm = { viewModel.dismissAlarm() },
                onOpenRingingScreen = {
                    val intent = Intent(context, AlarmRingingActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    }
                    context.startActivity(intent)
                }
            )
        }

        // Circular dynamic meter (isolated so 50ms audio ticks only recompose the meter canvas)
        item(key = "dashboard_meter") {
            DecibelMeterSection(isRunning = isRunning, isCurrentlySnoring = isCurrentlySnoring)
        }

        item(key = "dashboard_sleep_curve") {
            NightCard(viewModel, title = if (isRunning) "Diese Nacht" else "Letzte Nacht", night = nights.firstOrNull())
        }

        // Running session stats cards (isolated so 1s timer ticks only recompose this card)
        if (isRunning) {
            item(key = "dashboard_session_stats") {
                ActiveSessionStatsSection(
                    sessionStartTime = sessionStartTime,
                    sessionEventCount = sessionEventCount
                )
            }
        }

        // Real-time parameters inspection list (visible when running, isolated live spectrum observer)
        if (isRunning) {
            item(key = "dashboard_diagnostics") {
                LiveSpectrumDiagnosticsSection(
                    rmsDbThreshold = rmsDbThreshold,
                    zcrThreshold = zcrThreshold,
                    bandEnergyThreshold = bandEnergyThreshold,
                    lowFreqRatioThreshold = lowFreqRatioThreshold,
                    useRms = useRms,
                    useZcr = useZcr,
                    useBandEnergy = useBandEnergy,
                    useLowFreqRatio = useLowFreqRatio
                )
            }
        }

        // Flashing Alert banner when snoring detected (isolated animation loop)
        if (isCurrentlySnoring) {
            item(key = "dashboard_snore_alert") {
                ActiveSnoreAlertBanner()
            }
        }

        // Media Playback Standby Banner when podcasts/music are playing
        if (isRunning && isDetectionSuspendedForMedia) {
            item(key = "dashboard_media_playback_standby") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("media_playback_standby_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Column {
                            Text(
                                text = "Medienwiedergabe läuft – Schnarcherkennung pausiert",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = "Musik oder Podcast erkannt. Solange pausiert die Schnarcherkennung, um Fehlalarme zu vermeiden. Danach läuft sie automatisch weiter. Die Bewegung wird durchgehend gemessen.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }
        }

        // Amplitude Graph of sessions
        item(key = "dashboard_amplitude_graph") {
            Column {
                Text(
                    text = if (isRunning) "Lautstärke dieser Nacht" else "Lautstärke der letzten Aufzeichnung",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                AmplitudeGraph(points = timelineData)
                Text(
                    text = "Waagerecht: Zeitverlauf, senkrecht: Lautstärke in relativen Dezibel. Rot: Schnarchen erkannt.",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        // Audio Input Routing Information (at very bottom below Session Profile)
        item(key = "dashboard_audio_input_routing_card") {
            val configuredDisplay = if (isRunning) {
                configuredInputDeviceName
            } else {
                if (selectedAudioInputName.isNotBlank()) selectedAudioInputName else AudioInputDevice.PHONE_MIC.name
            }
            val activeDisplay = if (isRunning) {
                activeInputDeviceName
            } else {
                configuredDisplay
            }
            val isFallback = isRunning && isFallbackActive

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, if (isFallback) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_audio_input_routing_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Mikrofon",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            letterSpacing = 0.5.sp
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    when {
                                        !isRunning -> MaterialTheme.colorScheme.surface
                                        isFallback -> MaterialTheme.colorScheme.errorContainer
                                        else -> MaterialTheme.colorScheme.primaryContainer
                                    }
                                )
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = when {
                                    !isRunning -> "Bereit"
                                    isFallback -> "Ersatz aktiv"
                                    else -> "Aktiv"
                                },
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    !isRunning -> MaterialTheme.colorScheme.onSurfaceVariant
                                    isFallback -> MaterialTheme.colorScheme.onErrorContainer
                                    else -> MaterialTheme.colorScheme.onPrimaryContainer
                                }
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Gewählt:",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = configuredDisplay,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Verwendet:",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = activeDisplay,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isFallback) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DecibelMeterSection(isRunning: Boolean, isCurrentlySnoring: Boolean) {
    val rawAnalysisResult by SnoreDetectionService.liveAnalysis.collectAsState()
    val currentDb = rawAnalysisResult?.db ?: 30.0f

    val arcTrackColor = MaterialTheme.colorScheme.surfaceVariant
    val arcPrimaryColor = MaterialTheme.colorScheme.primary
    val arcErrorColor = MaterialTheme.colorScheme.error

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier.size(240.dp),
            shape = CircleShape,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                Canvas(modifier = Modifier.size(190.dp)) {
                    // Track Arc background
                    drawArc(
                        color = arcTrackColor,
                        startAngle = 135f,
                        sweepAngle = 270f,
                        useCenter = false,
                        style = Stroke(width = 10.dp.toPx(), cap = StrokeCap.Round)
                    )
                    // Dynamic active sweep mapping from 30dB (silent) to 110dB (loud)
                    val normalizedRatio = ((currentDb - 30f).coerceAtLeast(0f) / 80f)
                    val sweepAngle = (normalizedRatio * 270f).coerceIn(0f, 270f)
                    
                    drawArc(
                        color = if (isCurrentlySnoring) arcErrorColor else arcPrimaryColor,
                        startAngle = 135f,
                        sweepAngle = sweepAngle,
                        useCenter = false,
                        style = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // Center decibel label text
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "${currentDb.toInt()}",
                        fontSize = 48.sp,
                        fontWeight = FontWeight.Black,
                        color = if (isCurrentlySnoring) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "DEZIBEL (dB)",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 1.sp
                    )
                }
            }
        }
    }
}

@Composable
fun ActiveSessionStatsSection(
    sessionStartTime: Long,
    sessionEventCount: Int
) {
    var sessionDurationStr by remember { mutableStateOf("00:00:00") }
    LaunchedEffect(sessionStartTime) {
        if (sessionStartTime > 0L) {
            while (true) {
                val elapsedMs = System.currentTimeMillis() - sessionStartTime
                val elapsedSec = elapsedMs / 1000
                val totalMin = elapsedSec / 60
                val h = totalMin / 60
                val m = totalMin % 60
                val s = elapsedSec % 60
                sessionDurationStr = String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
                kotlinx.coroutines.delay(1000)
            }
        } else {
            sessionDurationStr = "00:00:00"
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Active duration
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.weight(1f)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "DAUER",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 1.sp
                )
                Text(
                    text = sessionDurationStr,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        // Snores logged
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.weight(1f)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "SCHNARCHEN",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 1.sp
                )
                Text(
                    text = if (sessionEventCount == 1) "1 Ereignis" else "$sessionEventCount Ereignisse",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
fun LiveSpectrumDiagnosticsSection(
    rmsDbThreshold: Float,
    zcrThreshold: Float,
    bandEnergyThreshold: Float,
    lowFreqRatioThreshold: Float,
    useRms: Boolean,
    useZcr: Boolean,
    useBandEnergy: Boolean,
    useLowFreqRatio: Boolean
) {
    val rawAnalysisResult by SnoreDetectionService.liveAnalysis.collectAsState()
    val analysis = rawAnalysisResult ?: return

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(28.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Live-Messwerte",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 0.5.sp
            )
            
            // RMS / dB Row (Mandatory & Always Active)
            MetricRow(
                label = "Lautstärke (immer aktiv)",
                value = "${String.format(Locale.US, "%.1f", analysis.db)} dB",
                thresholdStr = ">= ${String.format(Locale.US, "%.1f", rmsDbThreshold)} dB",
                isMet = analysis.rmsThresholdMet,
                isActive = true
            )

            // ZCR Row
            MetricRow(
                label = "Nulldurchgangsrate",
                value = String.format(Locale.US, "%.3f", analysis.zcr),
                thresholdStr = "<= ${String.format(Locale.US, "%.2f", zcrThreshold)}",
                isMet = analysis.zcrThresholdMet,
                isActive = useZcr
            )

            // Band-Energy
            MetricRow(
                label = "Schnarchband-Energie (100–1000 Hz)",
                value = String.format(Locale.US, "%.4f", analysis.bandEnergy),
                thresholdStr = ">= ${String.format(Locale.US, "%.3f", bandEnergyThreshold)}",
                isMet = analysis.bandThresholdMet,
                isActive = useBandEnergy
            )

            // Low-Frequency ratio
            MetricRow(
                label = "Tiefton-Anteil (<500 Hz)",
                value = "${(analysis.lowFreqEnergyRatio * 100).toInt()}%",
                thresholdStr = ">= ${(lowFreqRatioThreshold * 100).toInt()}%",
                isMet = analysis.lowFreqThresholdMet,
                isActive = useLowFreqRatio
            )
        }
    }
}

@Composable
fun ActiveSnoreAlertBanner() {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val alphaAnim by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(600),
            repeatMode = RepeatMode.Reverse
        ),
        label = "alpha"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.error)
            .padding(12.dp)
            .alpha(alphaAnim),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "⚠️ SCHNARCHEN ERKANNT",
            color = MaterialTheme.colorScheme.onError,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            letterSpacing = 0.5.sp
        )
    }
}

@Composable
fun MetricRow(
    label: String,
    value: String,
    thresholdStr: String,
    isMet: Boolean,
    isActive: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
            Text(
                text = if (isActive) "Schwelle: $thresholdStr" else "Filter aus",
                fontSize = 11.sp,
                color = if (isActive) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFF888888)
            )
        }
        
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = value,
                fontSize = 13.sp,
                color = if (!isActive) MaterialTheme.colorScheme.outline else if (isMet) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(end = 6.dp)
            )
            
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(
                        if (!isActive) MaterialTheme.colorScheme.outline
                        else if (isMet) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.primary
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isActive) {
                    Icon(
                        imageVector = if (isMet) Icons.Default.Warning else Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(11.dp),
                        tint = Color.White
                    )
                }
            }
        }
    }
}

@Composable
fun AmplitudeGraph(points: List<AmplitudePoint>, modifier: Modifier = Modifier) {
    if (points.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(180.dp)
                .background(MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(28.dp))
                .border(1.dp, MaterialTheme.colorScheme.outline, shape = RoundedCornerShape(28.dp)),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(16.dp)) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(36.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Noch keine Messwerte.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
            }
        }
        return
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(180.dp)
            .background(MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(28.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline, shape = RoundedCornerShape(28.dp))
            .padding(14.dp)
    ) {
        val outlineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
        val primaryColor = MaterialTheme.colorScheme.primary
        val errorColor = MaterialTheme.colorScheme.error

        Canvas(modifier = Modifier.fillMaxSize()) {
            val width = size.width
            val height = size.height

            val minDb = 40f
            val maxDb = (points.maxOfOrNull { it.dbValue } ?: 90f).coerceAtLeast(80f)
            val dbRange = (maxDb - minDb).coerceAtLeast(15f)

            val pointCount = points.size
            if (pointCount < 2) {
                drawCircle(color = primaryColor, radius = 6f, center = Offset(width / 2, height / 2))
                return@Canvas
            }

            // Draw grid baselines
            val gridLines = 4
            for (i in 0..gridLines) {
                val yGrid = height * i / gridLines
                drawLine(
                    color = outlineColor,
                    start = Offset(0f, yGrid),
                    end = Offset(width, yGrid),
                    strokeWidth = 1f
                )
            }

            // Render high density vertical bars
            val spacingWidth = width / pointCount
            val barWidth = spacingWidth.coerceAtLeast(1.5f)

            for (idx in 0 until pointCount) {
                val pt = points[idx]
                val x = idx.toFloat() / (pointCount - 1) * width
                val yRatio = ((pt.dbValue - minDb) / dbRange).coerceIn(0f, 1f)
                val y = height - (yRatio * height)

                // Snoring detections highlighted in Red, quiet breathing zones in Soft Primary tint
                val barColor = if (pt.isSnore) errorColor else primaryColor.copy(alpha = 0.3f)
                
                drawLine(
                    color = barColor,
                    start = Offset(x, height),
                    end = Offset(x, y.coerceAtMost(height - 1f)),
                    strokeWidth = barWidth
                )
            }
        }
    }
}

/** One night with its own curve and totals; loads only this night's movement data. */
@Composable
fun NightCard(
    viewModel: SnoreViewModel,
    title: String,
    night: SleepNight?,
    footer: @Composable () -> Unit = {}
) {
    val segments by remember(night) {
        night?.let { viewModel.sleepSegmentsOf(it) } ?: flowOf(emptyList())
    }.collectAsState(initial = null)
    val summary = remember(segments) { segments?.let { viewModel.summarize(it) } }
    val subtitle = night?.let { formatNight(it) }
    SleepCurveSection(
        title = listOf(title, subtitle).filterNot { it.isNullOrEmpty() }.joinToString(": "),
        night = night,
        segments = segments,
        summary = summary,
        footer = footer
    )
}

@Composable
fun HistoryTab(viewModel: SnoreViewModel) {
    val nights by viewModel.nights.collectAsState()
    val isRunning by SnoreDetectionService.isServiceRunning.collectAsState()
    val events by viewModel.hLogs.collectAsState()
    val errorLogs by viewModel.errorLogs.collectAsState()
    val playingEventId by viewModel.playingEventId.collectAsState()
    val isMultiSelectMode by viewModel.isMultiSelectMode.collectAsState()
    val selectedEventIds by viewModel.selectedEventIds.collectAsState()
    val exportInProgress by viewModel.exportInProgress.collectAsState()
    val exportProgressText by viewModel.exportProgressText.collectAsState()
    val exportSummary by viewModel.exportSummary.collectAsState()

    // Both lists are sorted newest first
    val eventsByNight = remember(nights, events) {
        events.groupBy { event -> nights.firstOrNull { event.timestamp in it } }
    }
    var expandedNights by rememberSaveable { mutableStateOf(emptyList<Long>()) }

    val context = LocalContext.current
    val dateSdf = remember { SimpleDateFormat("EEE, d. MMM, HH:mm:ss", Locale.GERMANY) }

    var historyTabFilter by rememberSaveable { mutableStateOf(0) } // 0 = Episodes, 1 = Error Logs
    var showExportDialog by remember { mutableStateOf(false) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var showClearErrorsDialog by remember { mutableStateOf(false) }
    var pendingSingleExportEvent by remember { mutableStateOf<SnoreEvent?>(null) }
    var pendingExportErrorLog by remember { mutableStateOf<ErrorLog?>(null) }
    var selectedErrorLogForDetails by remember { mutableStateOf<ErrorLog?>(null) }

    // Active subset for export (either selected items or all items)
    val activeExportEvents = remember(events, isMultiSelectMode, selectedEventIds) {
        if (isMultiSelectMode && selectedEventIds.isNotEmpty()) {
            events.filter { selectedEventIds.contains(it.id) }
        } else {
            events
        }
    }

    // SAF Document Creation Launchers
    val singleAudioExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/wav")
    ) { uri ->
        if (uri != null && pendingSingleExportEvent != null) {
            val path = pendingSingleExportEvent?.audioFilePath
            if (path != null) {
                viewModel.exportSingleAudio(path, uri) { success ->
                    if (success) {
                        Toast.makeText(context, "Aufnahme gespeichert", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Aufnahme konnte nicht gespeichert werden", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        pendingSingleExportEvent = null
    }

    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            viewModel.exportCsv(activeExportEvents, uri) { success ->
                if (success) {
                    Toast.makeText(context, "CSV gespeichert", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "CSV konnte nicht gespeichert werden", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val zipBundleExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            viewModel.exportZipBundle(
                events = activeExportEvents,
                targetUri = uri,
                includeCsv = true,
                includeAudio = true,
                onComplete = { /* summary handled via StateFlow */ }
            )
        }
    }

    val zipAudioOnlyExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            viewModel.exportZipBundle(
                events = activeExportEvents,
                targetUri = uri,
                includeCsv = false,
                includeAudio = true,
                onComplete = { /* summary handled via StateFlow */ }
            )
        }
    }

    // SAF Plain Text (.txt) Error Log Export Launcher
    val txtErrorLogExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null && pendingExportErrorLog != null) {
            viewModel.exportErrorLogToUri(pendingExportErrorLog!!, uri) { success ->
                if (success) {
                    Toast.makeText(context, "Fehlerprotokoll als Text gespeichert", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Fehlerprotokoll konnte nicht gespeichert werden", Toast.LENGTH_SHORT).show()
                }
            }
        }
        pendingExportErrorLog = null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Category switch chips (only displayed if error logs exist in database)
        if (errorLogs.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = historyTabFilter == 0,
                    onClick = { historyTabFilter = 0 },
                    label = { Text("Nächte (${nights.size})") },
                    modifier = Modifier.testTag("filter_episodes_tab")
                )
                FilterChip(
                    selected = historyTabFilter == 1,
                    onClick = { historyTabFilter = 1 },
                    label = { Text("⚠️ Fehler (${errorLogs.size})") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onErrorContainer
                    ),
                    modifier = Modifier.testTag("filter_errors_tab")
                )
            }
        }

        // Show Error Logs View if chosen
        if (historyTabFilter == 1 && errorLogs.isNotEmpty()) {
            // Error logs top action bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Fehlerprotokolle (${errorLogs.size})",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )

                IconButton(
                    onClick = { showClearErrorsDialog = true },
                    modifier = Modifier.testTag("clear_errors_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Alle Fehlerprotokolle löschen",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(errorLogs, key = { it.id }) { logItem ->
                    ErrorLogCard(
                        log = logItem,
                        onExportTxtClick = {
                            pendingExportErrorLog = logItem
                            val fileName = "open-sleep_Fehler_${logItem.id}_${logItem.timestamp}.txt"
                            txtErrorLogExportLauncher.launch(fileName)
                        },
                        onShareTxtClick = {
                            val shareIntent = viewModel.getShareErrorLogIntent(logItem)
                            context.startActivity(shareIntent)
                        },
                        onViewDetailsClick = {
                            selectedErrorLogForDetails = logItem
                        },
                        onDeleteClick = {
                            viewModel.deleteErrorLog(logItem)
                        },
                        dateFormatter = dateSdf
                    )
                }
            }
        } else {
            // Standard Snoring Episodes View
            // Top Action Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isMultiSelectMode) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { viewModel.clearSelection() },
                            modifier = Modifier.size(36.dp).testTag("exit_selection_button")
                        ) {
                            Icon(imageVector = Icons.Default.Close, contentDescription = "Auswahl beenden")
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${selectedEventIds.size} ausgewählt",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = {
                                if (selectedEventIds.size == events.size) {
                                    viewModel.clearSelection()
                                } else {
                                    viewModel.selectAllEvents(events)
                                }
                            },
                            modifier = Modifier.testTag("select_all_button")
                        ) {
                            Text(
                                text = if (selectedEventIds.size == events.size) "Auswahl aufheben" else "Alle auswählen",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        // Export Selected
                        IconButton(
                            onClick = { showExportDialog = true },
                            enabled = selectedEventIds.isNotEmpty(),
                            modifier = Modifier.testTag("export_selected_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Auswahl exportieren",
                                tint = if (selectedEventIds.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            )
                        }
                    }
                } else {
                    Text(
                        text = "Nächte (${nights.size})",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )

                    if (events.isNotEmpty() || nights.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (events.isNotEmpty()) {
                            // Multi-selection mode toggle
                            IconButton(
                                onClick = { viewModel.toggleMultiSelectMode(true) },
                                modifier = Modifier.testTag("multi_select_toggle_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.List,
                                    contentDescription = "Ereignisse auswählen",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            // Export Data & Audio Dialog
                            IconButton(
                                onClick = { showExportDialog = true },
                                modifier = Modifier.testTag("export_csv_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = "Daten und Aufnahmen exportieren",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }

                            }

                            // Clear Database (not while the current night is being written)
                            IconButton(
                                onClick = { showClearHistoryDialog = true },
                                enabled = !isRunning,
                                modifier = Modifier.testTag("clear_history_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Verlauf löschen",
                                    tint = if (isRunning) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (events.isEmpty() && nights.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.List,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(64.dp)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Noch keine Nacht aufgezeichnet.",
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Tippe auf der Startseite auf „Schlafen gehen“. Jede Nacht erscheint hier einzeln.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    fun LazyListScope.eventCards(list: List<SnoreEvent>) = items(list, key = { it.id }) { item ->
                        val isSelected = selectedEventIds.contains(item.id)
                        SnoreEventCard(
                            event = item,
                            isPlaying = playingEventId == item.id,
                            isMultiSelectMode = isMultiSelectMode,
                            isSelected = isSelected,
                            onSelectionToggle = { viewModel.toggleEventSelection(item.id) },
                            onPlayClick = { viewModel.togglePlayback(item) },
                            onShareAudioClick = {
                                val shareIntent = viewModel.getShareSingleAudioIntent(item)
                                if (shareIntent != null) {
                                    context.startActivity(shareIntent)
                                } else {
                                    Toast.makeText(context, "Für dieses Ereignis gibt es keine Aufnahme", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onExportAudioClick = {
                                val path = item.audioFilePath
                                if (!path.isNullOrEmpty()) {
                                    pendingSingleExportEvent = item
                                    val defaultName = AudioExportManager.formatAudioFileName(item.timestamp, item.id)
                                    singleAudioExportLauncher.launch(defaultName)
                                } else {
                                    Toast.makeText(context, "Die Aufnahme ist nicht mehr vorhanden", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onKeepChange = { viewModel.updateKeepClip(item, it) },
                            onDeleteClick = { viewModel.deleteEvent(item) },
                            dateFormatter = dateSdf
                        )
                    }

                    nights.forEach { night ->
                        val nightEvents = eventsByNight[night].orEmpty()
                        // Selecting needs the events visible
                        val expanded = isMultiSelectMode || night.startMillis in expandedNights
                        item(key = "night_${night.startMillis}") {
                            NightCard(viewModel, title = "", night = night) {
                                if (nightEvents.isEmpty()) {
                                    Text(
                                        text = "Kein Schnarchen erkannt",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 8.dp)
                                    )
                                } else {
                                    TextButton(
                                        onClick = {
                                            expandedNights = if (expanded) expandedNights - night.startMillis
                                            else expandedNights + night.startMillis
                                        },
                                        enabled = !isMultiSelectMode
                                    ) {
                                        Text(
                                            "Schnarch-Ereignisse (${nightEvents.size}) " +
                                                if (expanded) "ausblenden" else "anzeigen"
                                        )
                                    }
                                }
                            }
                        }
                        if (expanded) eventCards(nightEvents)
                    }

                    val withoutNight = eventsByNight[null].orEmpty()
                    if (withoutNight.isNotEmpty()) {
                        item(key = "events_without_night") {
                            Text(
                                text = "Ereignisse ohne Nacht (${withoutNight.size})",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        eventCards(withoutNight)
                    }
                }
            }
        }
    }

    // Export Options Dialog
    if (showExportDialog) {
        val todayStr = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
        val targetCount = activeExportEvents.size

        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = {
                Text(
                    text = if (isMultiSelectMode) "$targetCount ausgewählte Ereignisse exportieren" else "Aufnahmen und Daten exportieren",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Format für die eigene Auswertung oder ein Gespräch in der Arztpraxis wählen:",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Option 1: Complete Bundle (.zip)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showExportDialog = false
                                zipBundleExportLauncher.launch("open-sleep_Export_${todayStr}.zip")
                            }
                            .testTag("export_bundle_option"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = "📦", fontSize = 24.sp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Alles zusammen (.zip)",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "Schnarch-Ereignisse als CSV und die WAV-Aufnahmen im Ordner /audio",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }

                    // Option 2: Audio Only (.zip)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showExportDialog = false
                                zipAudioOnlyExportLauncher.launch("open-sleep_Audio_${todayStr}.zip")
                            }
                            .testTag("export_audio_only_option"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = "🎵", fontSize = 24.sp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Nur Aufnahmen (.zip)",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Nur die unveränderten WAV-Dateien",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }

                    // Option 3: CSV Logs (.csv)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showExportDialog = false
                                csvExportLauncher.launch("open-sleep_Logs_${todayStr}.csv")
                            }
                            .testTag("export_csv_file_option"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = "📄", fontSize = 24.sp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Schnarch-Protokoll (.csv)",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Tabelle mit Zeitpunkt, dB, RMS, ZCR und Dateinamen der Aufnahmen",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }

                    // Option 4: Quick Share CSV
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showExportDialog = false
                                val shareIntent = viewModel.getCsvShareIntent(activeExportEvents)
                                if (shareIntent != null) {
                                    context.startActivity(shareIntent)
                                }
                            }
                            .testTag("quick_share_csv_option"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = "📤", fontSize = 24.sp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "CSV direkt teilen",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "CSV-Text über das Android-Teilen-Menü senden",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                    // Privacy & Medical Notice
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(10.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "🔒 Datenschutz und Gesundheit",
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "• Aufnahmen liegen nur auf diesem Gerät und werden nie hochgeladen.\n• Sie dienen der eigenen Information. open-sleep ist kein Medizinprodukt und stellt keine Diagnosen.",
                                fontSize = 10.sp,
                                lineHeight = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showExportDialog = false }) {
                    Text("Abbrechen")
                }
            }
        )
    }

    // Export Progress Dialog
    if (exportInProgress) {
        AlertDialog(
            onDismissRequest = { /* non-cancellable during write */ },
            title = {
                Text(text = "Export läuft", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            },
            text = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(36.dp))
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(
                        text = exportProgressText ?: "Dateien werden geschrieben …",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            },
            confirmButton = {}
        )
    }

    // Export Summary Dialog
    if (exportSummary != null) {
        val summary = exportSummary!!
        AlertDialog(
            onDismissRequest = { viewModel.dismissExportSummary() },
            title = {
                Text(
                    text = if (summary.success) "Export fertig" else "Export fehlgeschlagen",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (summary.success) {
                        Text(
                            text = "✅ Export abgeschlossen.",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "• Exportierte Aufnahmen: ${summary.exportedAudioCount}",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (summary.missingAudioCount > 0) {
                            Text(
                                text = "• Ereignisse ohne vorhandene Aufnahme: ${summary.missingAudioCount}",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        Text(
                            text = "❌ Beim Export ist ein Fehler aufgetreten:",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = summary.errorMessage ?: "Unbekannter Speicherfehler.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = { viewModel.dismissExportSummary() }) {
                    Text("Fertig")
                }
            }
        )
    }

    // Confirmation Dialog for Clearing History Logs
    if (showClearHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showClearHistoryDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = {
                Text(
                    text = "Gesamten Verlauf löschen?",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = {
                Text(
                    text = "Alle Nächte, Bewegungsdaten, Schnarch-Ereignisse und Aufnahmen werden gelöscht, auch die mit „Behalten“ markierten. Das lässt sich nicht rückgängig machen.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAllHistory()
                        showClearHistoryDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Alles löschen")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryDialog = false }) {
                    Text("Abbrechen")
                }
            }
        )
    }

    // Confirmation Dialog for Clearing Error Logs
    if (showClearErrorsDialog) {
        AlertDialog(
            onDismissRequest = { showClearErrorsDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = {
                Text(
                    text = "Alle Fehlerprotokolle löschen?",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = {
                Text(
                    text = "Alle Fehlereinträge werden gelöscht. Deine Nächte bleiben erhalten.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAllErrorLogs()
                        showClearErrorsDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Fehlerprotokolle löschen")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearErrorsDialog = false }) {
                    Text("Abbrechen")
                }
            }
        )
    }

    // Error Log Details Dialog
    if (selectedErrorLogForDetails != null) {
        val log = selectedErrorLogForDetails!!
        ErrorLogDetailsDialog(
            log = log,
            onDismiss = { selectedErrorLogForDetails = null },
            onExportTxt = {
                pendingExportErrorLog = log
                selectedErrorLogForDetails = null
                val fileName = "open-sleep_Fehler_${log.id}_${log.timestamp}.txt"
                txtErrorLogExportLauncher.launch(fileName)
            },
            onShareTxt = {
                val shareIntent = viewModel.getShareErrorLogIntent(log)
                context.startActivity(shareIntent)
            },
            dateFormatter = dateSdf
        )
    }
}

@Composable
fun ErrorLogCard(
    log: ErrorLog,
    onExportTxtClick: () -> Unit,
    onShareTxtClick: () -> Unit,
    onViewDetailsClick: () -> Unit,
    onDeleteClick: () -> Unit,
    dateFormatter: SimpleDateFormat
) {
    val formattedDate = remember(log.timestamp) { dateFormatter.format(Date(log.timestamp)) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("error_log_card_${log.id}"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
        ),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header: Error Type Badge + Timestamp + Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.error)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = log.errorType,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onError
                            )
                        }
                        if (log.component.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = log.component,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = formattedDate,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Export to .txt
                    IconButton(
                        onClick = onExportTxtClick,
                        modifier = Modifier.size(32.dp).testTag("export_error_log_${log.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Fehlerprotokoll als Textdatei speichern",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    // Share .txt
                    IconButton(
                        onClick = onShareTxtClick,
                        modifier = Modifier.size(32.dp).testTag("share_error_log_${log.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = "Fehlerprotokoll teilen",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Delete error log
                    IconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier.size(32.dp).testTag("delete_error_log_${log.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Fehlerprotokoll löschen",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Error Message
            Text(
                text = log.message,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                lineHeight = 18.sp
            )

            // Diagnostic summary
            if (log.diagnosticDetails.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                val firstLine = log.diagnosticDetails.lines().firstOrNull { it.isNotBlank() } ?: ""
                Text(
                    text = firstLine,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    maxLines = 2
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Action row to view full details
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = onViewDetailsClick,
                    modifier = Modifier.testTag("details_error_btn_${log.id}")
                ) {
                    Text(
                        text = "Alle Details anzeigen",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
fun ErrorLogDetailsDialog(
    log: ErrorLog,
    onDismiss: () -> Unit,
    onExportTxt: () -> Unit,
    onShareTxt: () -> Unit,
    dateFormatter: SimpleDateFormat
) {
    val formattedDate = remember(log.timestamp) { dateFormatter.format(Date(log.timestamp)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
                Text(
                    text = "Fehlerdetails #${log.id}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Type & Timestamp
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Fehlertyp: ${log.errorType}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = "Zeitpunkt: $formattedDate",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (log.component.isNotEmpty()) {
                            Text(
                                text = "Komponente: ${log.component}",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Message
                Text(
                    text = "Meldung:",
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .padding(10.dp)
                ) {
                    Text(
                        text = log.message,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                // Diagnostics Details
                if (log.diagnosticDetails.isNotBlank()) {
                    Text(
                        text = "Technische Details:",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                            .padding(10.dp)
                    ) {
                        Text(
                            text = log.diagnosticDetails,
                            fontSize = 11.sp,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onShareTxt) {
                    Text("Text teilen")
                }
                Button(onClick = onExportTxt) {
                    Text("Als .txt speichern")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Schließen")
            }
        }
    )
}

@Composable
fun SnoreEventCard(
    event: SnoreEvent,
    isPlaying: Boolean,
    isMultiSelectMode: Boolean = false,
    isSelected: Boolean = false,
    onSelectionToggle: () -> Unit = {},
    onPlayClick: () -> Unit,
    onShareAudioClick: () -> Unit = {},
    onExportAudioClick: () -> Unit = {},
    onKeepChange: (Boolean) -> Unit = {},
    onDeleteClick: () -> Unit,
    dateFormatter: SimpleDateFormat
) {
    val hasAudio = !event.audioFilePath.isNullOrEmpty()
    val formattedDate = remember(event.timestamp) { dateFormatter.format(Date(event.timestamp)) }
    val durationText = remember(event.durationSeconds) { "Dauer: ${String.format(Locale.GERMANY, "%.1f", event.durationSeconds)} s" }
    val peakDbText = remember(event.maxDb) { "Pegel: ${event.maxDb.toInt()} dB" }
    val maxRmsText = remember(event.maxRms) { String.format(Locale.US, "%.4f", event.maxRms) }
    val meanZcrText = remember(event.meanZcr) { String.format(Locale.US, "%.3f", event.meanZcr) }
    val bandEnergyText = remember(event.meanBandEnergy) { String.format(Locale.US, "%.4f", event.meanBandEnergy) }
    val lowFreqRatioText = remember(event.meanLowFreqRatio) { "${(event.meanLowFreqRatio * 100).toInt()}%" }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("snore_event_card_${event.id}")
            .clickable(enabled = isMultiSelectMode) { onSelectionToggle() },
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surfaceVariant
        ),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(
            1.dp,
            if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header: Selection Checkbox / Time and Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isMultiSelectMode) {
                        Checkbox(
                            checked = isSelected,
                            onCheckedChange = { onSelectionToggle() },
                            modifier = Modifier.size(32.dp).testTag("event_checkbox_${event.id}"),
                            colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }

                    Column {
                        Text(
                            text = formattedDate,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = durationText,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.15f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = peakDbText,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Audio snippet player button
                    if (hasAudio) {
                        IconButton(
                            onClick = onPlayClick,
                            modifier = Modifier.size(32.dp).testTag("play_button_${event.id}")
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Warning else Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) "Wiedergabe stoppen" else "Aufnahme abspielen",
                                tint = if (isPlaying) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Share single audio
                        IconButton(
                            onClick = onShareAudioClick,
                            modifier = Modifier.size(32.dp).testTag("share_audio_button_${event.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Aufnahme teilen",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        // Direct save/export single audio
                        IconButton(
                            onClick = onExportAudioClick,
                            modifier = Modifier.size(32.dp).testTag("export_audio_button_${event.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Aufnahme als Datei speichern",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier.size(32.dp).testTag("delete_button_${event.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Ereignis löschen",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (hasAudio) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(value = event.keepClip, role = Role.Switch, onValueChange = onKeepChange)
                        .testTag("keep_clip_${event.id}"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "Behalten", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                    Switch(checked = event.keepClip, onCheckedChange = null)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Sub details metrics breakdown grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                AcousticLabel(
                    title = "Max. RMS",
                    value = maxRmsText
                )
                AcousticLabel(
                    title = "Mittl. ZCR",
                    value = meanZcrText
                )
                AcousticLabel(
                    title = "Bandenergie",
                    value = bandEnergyText
                )
                AcousticLabel(
                    title = "Tiefton",
                    value = lowFreqRatioText
                )
            }
        }
    }
}

// Wrapper for custom borders to avoid complex XML imports
@Composable
fun BorderStroke(width: androidx.compose.ui.unit.Dp, color: Color) = 
    remember(width, color) { androidx.compose.foundation.BorderStroke(width, color) }

@Composable
fun AcousticLabel(title: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = title, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
        Text(
            text = value,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 1.dp)
        )
    }
}

@Composable
fun SettingsSectionHeader(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    expanded: Boolean,
    onToggle: () -> Unit,
    badgeText: String? = null,
    testTag: String
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (expanded) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surfaceVariant
        ),
        border = BorderStroke(
            1.dp,
            if (expanded) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline
        ),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle() }
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            if (expanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (expanded) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = title,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (badgeText != null) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = badgeText,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                    Text(
                        text = subtitle,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
            Icon(
                imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = if (expanded) "$title zuklappen" else "$title aufklappen",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun SettingsTab(viewModel: SnoreViewModel) {
    // Collect Configuration states
    val useRms by viewModel.useRms.collectAsState()
    val rmsDbThreshold by viewModel.rmsDbThreshold.collectAsState()

    val useZcr by viewModel.useZcr.collectAsState()
    val zcrThreshold by viewModel.zcrThreshold.collectAsState()

    val useBandEnergy by viewModel.useBandEnergy.collectAsState()
    val bandEnergyThreshold by viewModel.bandEnergyThreshold.collectAsState()

    val useLowFreqRatio by viewModel.useLowFreqRatio.collectAsState()
    val lowFreqRatioThreshold by viewModel.lowFreqRatioThreshold.collectAsState()

    val minDurationSeconds by viewModel.minDurationSeconds.collectAsState()
    val ignoreDuringMediaPlayback by viewModel.ignoreDuringMediaPlayback.collectAsState()
    val saveAudioClips by viewModel.saveAudioClips.collectAsState()
    val notifyOnSnore by viewModel.notifyOnSnore.collectAsState()

    val availableInputDevices by viewModel.availableInputDevices.collectAsState()
    val selectedAudioInputId by viewModel.selectedAudioInputId.collectAsState()
    val selectedAudioInputName by viewModel.selectedAudioInputName.collectAsState()
    val isRunning by SnoreDetectionService.isServiceRunning.collectAsState()
    val activeInputDeviceName by SnoreDetectionService.activeInputDeviceName.collectAsState()

    val themeMode by viewModel.themeMode.collectAsState()
    val dynamicColor by viewModel.dynamicColor.collectAsState()
    val retentionDays by viewModel.retentionDays.collectAsState()
    val lastPurgeRemoved by viewModel.lastPurgeRemoved.collectAsState()
    val alarmState by viewModel.alarmState.collectAsState()
    val isAlarmPreviewPlaying by viewModel.isAlarmPreviewPlaying.collectAsState()
    val alarmPermissions = rememberAlarmPermissions()

    val context = LocalContext.current
    var showResetSettingsDialog by remember { mutableStateOf(false) }

    var isAlarmExpanded by rememberSaveable { mutableStateOf(true) }
    var isDspExpanded by rememberSaveable { mutableStateOf(true) }
    var isGeneralExpanded by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // =========================================================================
        // SECTION 0: Alarm Settings (Expandable Drop-Down)
        // =========================================================================
        item(key = "section_alarm_header") {
            SettingsSectionHeader(
                title = "Wecker",
                subtitle = "Schlummerzeit, Weckton, Berechtigungen",
                icon = Icons.Default.Notifications,
                expanded = isAlarmExpanded,
                onToggle = { isAlarmExpanded = !isAlarmExpanded },
                badgeText = null,
                testTag = "alarm_section_header"
            )
        }

        if (isAlarmExpanded) {
            item(key = "settings_alarm_card") {
                AlarmSettingsCard(
                    alarmState = alarmState,
                    isPreviewPlaying = isAlarmPreviewPlaying,
                    permissions = alarmPermissions,
                    onSnoozeMinutesChange = { viewModel.updateSnoozeMinutes(it) },
                    onRingtoneChange = { viewModel.updateAlarmRingtone(it) },
                    onTogglePreview = { viewModel.toggleAlarmPreview() },
                    onStopPreview = { viewModel.stopAlarmPreview() }
                )
            }
        }
        // =========================================================================
        // SECTION 1: DSP Acoustics & Detection Settings (Expandable Drop-Down)
        // =========================================================================
        item(key = "section_dsp_header") {
            SettingsSectionHeader(
                title = "Schnarcherkennung",
                subtitle = "Filter, Schwellen und Mindestdauer",
                icon = Icons.AutoMirrored.Filled.List,
                expanded = isDspExpanded,
                onToggle = { isDspExpanded = !isDspExpanded },
                badgeText = null,
                testTag = "dsp_section_header"
            )
        }

        if (isDspExpanded) {
            item(key = "settings_dsp_header") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Erkennungsfilter",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Vier akustische Filter und eine Mindestdauer bestimmen, was als Schnarchen gilt. Die Lautstärke wird immer geprüft. Ein Ereignis wird gespeichert, wenn alle aktiven Filter gleichzeitig und lange genug erfüllt sind.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            }

            // Method 1: Sound Volume (Amplitude dB) - Mandatory / Always Active
            item(key = "settings_rms_method") {
                ConfigureMethodCard(
                    title = "1. Lautstärke (dB)",
                    thresholdType = "Mindestwert",
                    comparisonSymbol = "≥",
                    description = "Geräusche müssen mindestens so laut sein, um als Schnarchen zu gelten. Dieser Filter ist immer aktiv. Ruhiger Schlaf liegt meist unter 45 dB.",
                    isActive = true,
                    onActiveChange = { /* Always active */ },
                    value = rmsDbThreshold,
                    onValueChange = { viewModel.updateRmsDbThreshold(it) },
                    valueRange = 40.0f..85.0f,
                    labelFormatter = { "${it.toInt()} dB" },
                    defaultValueLabel = "55 dB",
                    isToggleable = false,
                    testTag = "rms_method"
                )
            }

            // Method 2: Zero crossing rate
            item(key = "settings_zcr_method") {
                ConfigureMethodCard(
                    title = "2. Nulldurchgangsrate (Tonhöhe)",
                    thresholdType = "Höchstwert",
                    comparisonSymbol = "≤",
                    description = "Schnarchen ist ein tiefes Brummen mit wenigen Nulldurchgängen. Höhere Geräusche wie Sprache, Flüstern oder Zischen liegen über der Grenze und werden aussortiert.",
                    isActive = useZcr,
                    onActiveChange = { viewModel.updateUseZcr(it) },
                    value = zcrThreshold,
                    onValueChange = { viewModel.updateZcrThreshold(it) },
                    valueRange = 0.05f..0.35f,
                    labelFormatter = { String.format("%.3f", it) },
                    defaultValueLabel = "0,150 (an)",
                    testTag = "zcr_method"
                )
            }

            // Method 3: Core Snoring Band frequency energy
            item(key = "settings_band_method") {
                ConfigureMethodCard(
                    title = "3. Energie im Schnarchband",
                    thresholdType = "Mindestwert",
                    comparisonSymbol = "≥",
                    description = "Misst die Energie zwischen 100 und 1000 Hz, wo Schnarchen liegt. Gleichmäßiges Hintergrundrauschen wird aussortiert.",
                    isActive = useBandEnergy,
                    onActiveChange = { viewModel.updateUseBandEnergy(it) },
                    value = bandEnergyThreshold,
                    onValueChange = { viewModel.updateBandEnergyThreshold(it) },
                    valueRange = 0.005f..0.04f,
                    labelFormatter = { String.format("%.4f", it) },
                    defaultValueLabel = "0,0150 (an)",
                    testTag = "band_method"
                )
            }

            // Method 4: Low-Frequency Energy ratio
            item(key = "settings_low_freq_method") {
                ConfigureMethodCard(
                    title = "4. Tiefton-Anteil",
                    thresholdType = "Mindestwert",
                    comparisonSymbol = "≥",
                    description = "Anteil der Schallenergie unter 500 Hz. Schnarchen liegt überwiegend in diesem Bereich.",
                    isActive = useLowFreqRatio,
                    onActiveChange = { viewModel.updateUseLowFreqRatio(it) },
                    value = lowFreqRatioThreshold,
                    onValueChange = { viewModel.updateLowFreqRatioThreshold(it) },
                    valueRange = 0.40f..0.90f,
                    labelFormatter = { "${(it * 100).toInt()}%" },
                    defaultValueLabel = "65% (an)",
                    testTag = "low_freq_method"
                )
            }

            // Condition 5: Minimum Event Duration (Time Filter)
            item(key = "settings_duration_method") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.testTag("duration_method")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "5. Mindestdauer",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "Zeit",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Ununterbrochene Dauer",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Standard: 1,0 s",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Text(
                            text = "So lange müssen alle aktiven Filter ununterbrochen erfüllt sein. Kurze Geräusche wie Husten, Räuspern oder ein knarrendes Bett werden aussortiert.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 6.dp)
                        )

                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Dauer ≥ ${String.format("%.1f", minDurationSeconds)} s",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.width(140.dp)
                            )
                            Slider(
                                value = minDurationSeconds,
                                onValueChange = { viewModel.updateMinDurationSeconds(it) },
                                valueRange = 0.5f..3.0f,
                                steps = 24, // 0.1s increments between 0.5s and 3.0s
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("duration_slider"),
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.primary,
                                    activeTrackColor = MaterialTheme.colorScheme.primary,
                                    inactiveTrackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                                )
                            )
                        }
                    }
                }
            }

            // Media Playback Suppression toggle
            item(key = "settings_media_playback_coexistence") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("media_coexistence_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Bei Medienwiedergabe pausieren",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "(Standard: an)",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "Solange auf dem Handy Podcasts, Hörbücher oder Musik laufen, wird kein Schnarchen erkannt. Danach läuft die Erkennung automatisch weiter.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                        Switch(
                            checked = ignoreDuringMediaPlayback,
                            onCheckedChange = { viewModel.updateIgnoreDuringMediaPlayback(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.primary,
                                checkedTrackColor = MaterialTheme.colorScheme.primaryContainer
                            ),
                            modifier = Modifier.testTag("ignore_during_media_playback_switch")
                        )
                    }
                }
            }

            // Simplified Formula Card directly below the DSP settings
            item(key = "settings_dsp_formula") {
                DspFormulaCard(
                    useRms = useRms,
                    rmsDbThreshold = rmsDbThreshold,
                    useZcr = useZcr,
                    zcrThreshold = zcrThreshold,
                    useBandEnergy = useBandEnergy,
                    bandEnergyThreshold = bandEnergyThreshold,
                    useLowFreqRatio = useLowFreqRatio,
                    lowFreqRatioThreshold = lowFreqRatioThreshold,
                    minDurationSeconds = minDurationSeconds
                )
            }
        }

        // =========================================================================
        // SECTION 2: General & Additional Settings (Expandable Drop-Down)
        // =========================================================================
        item(key = "section_general_header") {
            SettingsSectionHeader(
                title = "Allgemein",
                subtitle = "Mikrofon, Aufnahmen, Hinweise, Aussehen, Zurücksetzen",
                icon = Icons.Default.Settings,
                expanded = isGeneralExpanded,
                onToggle = { isGeneralExpanded = !isGeneralExpanded },
                badgeText = null,
                testTag = "general_section_header"
            )
        }

        if (isGeneralExpanded) {
            // Audio Input Source Microphone Selection Card (Bluetooth Sleep Masks / External Microphones)
            item(key = "settings_audio_input_source_card") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth().testTag("audio_input_source_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Mikrofon",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Gewählt: ${selectedAudioInputName.ifBlank { AudioInputDevice.PHONE_MIC.name }}",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = {
                                    viewModel.refreshAvailableInputDevices()
                                    Toast.makeText(context, "Mikrofone werden gesucht …", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.testTag("refresh_audio_inputs_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Nach verbundenen Mikrofonen suchen",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        Text(
                            text = "Mit diesem Mikrofon wird Schnarchen erkannt. Möglich sind auch Kabel-, USB- und Bluetooth-Mikrofone. Medienwiedergabe und Kopfhörertasten funktionieren weiter.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
                        )

                        // Active Service Routing status
                        if (isRunning) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f))
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary)
                                    )
                                    Text(
                                        text = "Gerade verwendet: $activeInputDeviceName",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                        }

                        // Disconnected device fallback notice
                        val isSelectedDeviceDisconnected = selectedAudioInputId != -1 &&
                            availableInputDevices.none { it.id == selectedAudioInputId }
                        if (isSelectedDeviceDisconnected) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f))
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Warning,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "„$selectedAudioInputName“ ist nicht verbunden. Bis dahin wird das Handy-Mikrofon verwendet.",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                        }

                        // List of available audio input devices
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                        ) {
                            availableInputDevices.forEachIndexed { index, device ->
                                val isSelected = (selectedAudioInputId == device.id) ||
                                    (selectedAudioInputId == -1 && device.id == -1)

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            viewModel.updateSelectedAudioInput(device)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                        .testTag("audio_input_device_${device.id}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        RadioButton(
                                            selected = isSelected,
                                            onClick = { viewModel.updateSelectedAudioInput(device) },
                                            colors = RadioButtonDefaults.colors(
                                                selectedColor = MaterialTheme.colorScheme.primary
                                            )
                                        )
                                        Column {
                                            Text(
                                                text = device.name,
                                                fontSize = 13.sp,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = device.typeDescription,
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(
                                                when {
                                                    device.isBluetooth -> MaterialTheme.colorScheme.primaryContainer
                                                    device.isUsb -> MaterialTheme.colorScheme.tertiaryContainer
                                                    device.isWired -> MaterialTheme.colorScheme.secondaryContainer
                                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                                }
                                            )
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = when {
                                                device.isBluetooth -> "Bluetooth"
                                                device.isUsb -> "USB"
                                                device.isWired -> "Kabel"
                                                else -> "Eingebaut"
                                            },
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = when {
                                                device.isBluetooth -> MaterialTheme.colorScheme.onPrimaryContainer
                                                device.isUsb -> MaterialTheme.colorScheme.onTertiaryContainer
                                                device.isWired -> MaterialTheme.colorScheme.onSecondaryContainer
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                }

                                if (index < availableInputDevices.size - 1) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                        thickness = 0.5.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant
                                    )
                                }
                            }
                        }

                        if (availableInputDevices.size == 1) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "💡 Tipp: Für ein Bluetooth-Mikrofon das Headset zuerst in den Android-Einstellungen verbinden und dann oben auf Aktualisieren tippen.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // WAV Audio Clip recorder toggle
            item(key = "settings_save_audio") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Schnarch-Clips speichern",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "(Standard: an)",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "Speichert kurze Aufnahmen erkannter Schnarch-Ereignisse nur auf diesem Gerät, zum Anhören im Verlauf.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = saveAudioClips,
                            onCheckedChange = { viewModel.updateSaveAudioClips(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.primary,
                                checkedTrackColor = MaterialTheme.colorScheme.primaryContainer
                            ),
                            modifier = Modifier.testTag("save_audio_clips_switch")
                        )
                    }
                }
            }

            // Clip retention: clips age out unless kept, events stay
            item(key = "settings_audio_retention") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth().testTag("audio_retention_card")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Clips automatisch löschen",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Schnarch-Clips werden nach dieser Frist automatisch gelöscht, außer sie sind im Verlauf mit „Behalten“ markiert. Zeiten und Auswertungen bleiben. (Standard: 14 Tage)",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 10.dp)
                        ) {
                            listOf(7, 14, 30).forEach { days ->
                                FilterChip(
                                    selected = retentionDays == days,
                                    onClick = { viewModel.updateRetentionDays(days) },
                                    label = { Text("$days Tage", fontSize = 12.sp) }
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = { viewModel.purgeExpiredAudio() },
                            modifier = Modifier.padding(top = 10.dp).testTag("purge_audio_button")
                        ) {
                            Text("Jetzt aufräumen")
                        }
                        if (lastPurgeRemoved > 0) {
                            Text(
                                text = "Gelöschte Clips: $lastPurgeRemoved",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }
                }
            }

            // Real-Time Snoring Event Notifications toggle (for smartwatches / Gadgetbridge / companion devices)
            item(key = "settings_notify_on_snore") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth().testTag("notify_on_snore_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Hinweis bei Schnarchen",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "(Standard: aus)",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "Zeigt sofort eine Benachrichtigung, wenn Schnarchen erkannt wurde. Verbundene Uhren oder Armbänder können sie weitergeben.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                        Switch(
                            checked = notifyOnSnore,
                            onCheckedChange = { viewModel.updateNotifyOnSnore(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.primary,
                                checkedTrackColor = MaterialTheme.colorScheme.primaryContainer
                            ),
                            modifier = Modifier.testTag("notify_on_snore_switch")
                        )
                    }
                }
            }

            // Material You / Material 3 Theme Appearance Card
            item(key = "settings_theme_card") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth().testTag("theme_settings_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Aussehen",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Standard: System",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "Hell, dunkel oder wie das System, auf Wunsch mit den Farben deines Hintergrundbilds.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp, bottom = 12.dp)
                        )

                        // Theme Mode Selector Chips
                        Text(
                            text = "Design",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ThemeMode.entries.forEach { mode ->
                                val isSelected = themeMode == mode
                                val label = when (mode) {
                                    ThemeMode.SYSTEM -> "System"
                                    ThemeMode.LIGHT -> "Hell"
                                    ThemeMode.DARK -> "Dunkel"
                                }
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { viewModel.updateThemeMode(mode) },
                                    label = { Text(label, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal) },
                                    leadingIcon = if (isSelected) {
                                        {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    } else null,
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    modifier = Modifier.testTag("theme_chip_${mode.name.lowercase()}")
                                )
                            }
                        }

                        // Dynamic Color Switch (Android 12+)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Dynamische Farben (Material You)",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Übernimmt die Farben deines Hintergrundbilds. (Standard: an)",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = dynamicColor,
                                    onCheckedChange = { viewModel.updateDynamicColor(it) },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = MaterialTheme.colorScheme.primary,
                                        checkedTrackColor = MaterialTheme.colorScheme.primaryContainer
                                    ),
                                    modifier = Modifier.testTag("dynamic_color_switch")
                                )
                            }
                        }
                    }
                }
            }

            // Restore / Reset All Settings and Parameters Card
            item(key = "settings_reset_defaults_card") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reset_settings_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Einstellungen zurücksetzen",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "Setzt Wecker-Standardwerte (Schlummerzeit, Weckton), Filter, Schwellen, Mindestdauer, Clip-Speicherung, Löschfrist, Mikrofon, Hinweise und Aussehen auf den Standard zurück.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = { showResetSettingsDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("restore_defaults_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = "Auf Standard zurücksetzen",
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // About & Version Information
            item(key = "settings_about_card") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("about_app_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Über open-sleep",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Version ${BuildConfig.VERSION_NAME}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Open Source, alle Daten bleiben auf dem Gerät.\nGeänderter Fork von FOSS Snore Detector, Copyright 2026 elgrande73, Apache-Lizenz 2.0.\ngithub.com/elgrande73/FOSS-snore-detector-android-app",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Confirmation Dialog for Resetting Settings & Parameters
    if (showResetSettingsDialog) {
        AlertDialog(
            onDismissRequest = { showResetSettingsDialog = false },
            title = {
                Text(
                    text = "Einstellungen zurücksetzen?",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            },
            text = {
                Text(
                    text = "Alle Einstellungen werden auf den Standard gesetzt, auch die Löschfrist für Clips (14 Tage). Deine Nächte bleiben erhalten.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.resetAllSettingsToDefaults()
                        showResetSettingsDialog = false
                        Toast.makeText(context, "Einstellungen zurückgesetzt", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("Zurücksetzen")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetSettingsDialog = false }) {
                    Text("Abbrechen")
                }
            }
        )
    }
}

@Composable
fun DspFormulaCard(
    useRms: Boolean = true,
    rmsDbThreshold: Float,
    useZcr: Boolean,
    zcrThreshold: Float,
    useBandEnergy: Boolean,
    bandEnergyThreshold: Float,
    useLowFreqRatio: Boolean,
    lowFreqRatioThreshold: Float,
    minDurationSeconds: Float
) {
    val optionalFiltersCount = (if (useZcr) 1 else 0) +
            (if (useBandEnergy) 1 else 0) +
            (if (useLowFreqRatio) 1 else 0)

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dsp_formula_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Aktive Erkennungsregel",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "Lautstärke + $optionalFiltersCount von 3 Filtern",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Text(
                text = "So wird ein Schnarch-Ereignis erkannt:",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 10.dp)
            )

            // Formula Box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                    .padding(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "SCHNARCHEN =",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.primary,
                        letterSpacing = 0.5.sp
                    )

                    // 1. Mandatory RMS dB Volume Condition (Always present)
                    FormulaConditionRow(
                        isFirst = true,
                        label = "Lautstärke",
                        condition = "≥ ${rmsDbThreshold.toInt()} dB",
                        direction = "Immer aktiv"
                    )

                    // 2. ZCR Condition
                    if (useZcr) {
                        FormulaConditionRow(
                            isFirst = false,
                            label = "Nulldurchgangsrate",
                            condition = "≤ ${String.format("%.3f", zcrThreshold)}",
                            direction = "Höchstwert"
                        )
                    }

                    // 3. Band Energy Condition
                    if (useBandEnergy) {
                        FormulaConditionRow(
                            isFirst = false,
                            label = "Schnarchband-Energie",
                            condition = "≥ ${String.format("%.4f", bandEnergyThreshold)}",
                            direction = "Mindestwert"
                        )
                    }

                    // 4. Low Freq Ratio Condition
                    if (useLowFreqRatio) {
                        FormulaConditionRow(
                            isFirst = false,
                            label = "Tiefton-Anteil (<500 Hz)",
                            condition = "≥ ${(lowFreqRatioThreshold * 100).toInt()}%",
                            direction = "Mindestwert"
                        )
                    }

                    // 5. Time Condition
                    FormulaConditionRow(
                        isFirst = false,
                        label = "Dauer am Stück",
                        condition = "≥ ${String.format("%.1f", minDurationSeconds)} s",
                        direction = "Zeit"
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "Lautstärke und alle eingeschalteten Filter müssen gleichzeitig erfüllt sein, und zwar mindestens so lange wie die eingestellte Dauer.",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 15.sp
            )
        }
    }
}

@Composable
fun FormulaConditionRow(
    isFirst: Boolean,
    label: String,
    condition: String,
    direction: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (!isFirst) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            ) {
                Text(
                    text = "UND",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
        } else {
            Spacer(modifier = Modifier.width(36.dp))
        }

        Text(
            text = "( $label ",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = condition,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = " )",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = direction,
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun ConfigureMethodCard(
    title: String,
    thresholdType: String,
    comparisonSymbol: String,
    description: String,
    isActive: Boolean,
    onActiveChange: (Boolean) -> Unit,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    labelFormatter: (Float) -> String,
    defaultValueLabel: String? = null,
    isToggleable: Boolean = true,
    testTag: String
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.testTag(testTag)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Title takes the remaining width and wraps; the switch/badge keeps its natural size (#10)
                Text(
                    text = title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isActive) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )
                if (isToggleable) {
                    Switch(
                        checked = isActive,
                        onCheckedChange = onActiveChange,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.primary,
                            checkedTrackColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Immer aktiv",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Immer aktiv",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            // Direction and type badge + Default value badge
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            if (isActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (!isToggleable) "Pflicht ($thresholdType: Wert $comparisonSymbol Schwelle)"
                               else "$thresholdType (Wert $comparisonSymbol Schwelle)",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                    )
                }

                if (defaultValueLabel != null) {
                    Text(
                        text = "Standard: $defaultValueLabel",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }
            
            Text(
                text = description,
                fontSize = 11.sp,
                color = if (isActive) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(vertical = 6.dp)
            )

            if (isActive) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Min: $comparisonSymbol ${labelFormatter(value)}".let {
                            if (comparisonSymbol == "≤") "Max: $comparisonSymbol ${labelFormatter(value)}" else it
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.width(125.dp)
                    )
                    Slider(
                        value = value,
                        onValueChange = onValueChange,
                        valueRange = valueRange,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                        )
                    )
                }
            }
        }
    }
}

