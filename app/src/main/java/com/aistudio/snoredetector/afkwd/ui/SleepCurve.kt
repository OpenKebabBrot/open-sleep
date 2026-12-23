package com.aistudio.snoredetector.afkwd.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.snoredetector.afkwd.data.SleepNight
import com.aistudio.snoredetector.afkwd.dsp.SleepStagingAnalyzer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun colorFor(stage: SleepStagingAnalyzer.Stage): Color = when (stage) {
    SleepStagingAnalyzer.Stage.AWAKE -> Color(0xFFE57373)
    SleepStagingAnalyzer.Stage.QUIET -> Color(0xFF3F51B5)
    SleepStagingAnalyzer.Stage.RESTLESS -> Color(0xFF64B5F6)
}

private fun labelFor(stage: SleepStagingAnalyzer.Stage): String = when (stage) {
    SleepStagingAnalyzer.Stage.AWAKE -> "Wach"
    SleepStagingAnalyzer.Stage.QUIET -> "Ruhig"
    SleepStagingAnalyzer.Stage.RESTLESS -> "Unruhig"
}

fun formatDuration(millis: Long): String {
    val minutes = millis / 60_000L
    return if (minutes < 60) "$minutes Min." else "${minutes / 60} Std. ${minutes % 60} Min."
}

fun formatNight(night: SleepNight): String {
    val time = SimpleDateFormat("HH:mm", Locale.GERMANY)
    val start = SimpleDateFormat("EEE, d. MMM yyyy, HH:mm", Locale.GERMANY).format(Date(night.startMillis))
    return "$start – ${night.endMillis?.let { time.format(Date(it)) } ?: "läuft"}"
}

/**
 * One night: a coloured band per stage segment. Time without measurements stays blank.
 * Estimated from movement only — not clinical PSG.
 *
 * @param segments null while loading.
 */
@Composable
fun SleepCurveSection(
    title: String,
    night: SleepNight?,
    segments: List<SleepStagingAnalyzer.Segment>?,
    summary: SleepStagingAnalyzer.Summary?,
    modifier: Modifier = Modifier,
    footer: @Composable () -> Unit = {}
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = MaterialTheme.shapes.large,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = "Grobe Schätzung aus Bewegung, keine Schlafphasen. Ruhiges Wachliegen zählt als Schlaf.",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (night == null) {
                Text(
                    text = "Noch keine Nacht aufgezeichnet.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 10.dp)
                )
            } else if (segments != null && segments.isEmpty()) {
                Text(
                    text = if (night.endMillis == null) "Der erste Messwert kommt nach etwa 30 Sekunden."
                    else "Keine Bewegungsdaten in dieser Nacht.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 10.dp)
                )
            } else if (segments != null && summary != null) {
                NightEstimate(night, segments, summary)
            }
            footer()
        }
    }
}

@Composable
private fun NightEstimate(
    night: SleepNight,
    segments: List<SleepStagingAnalyzer.Segment>,
    summary: SleepStagingAnalyzer.Summary
) {
    val start = night.startMillis
    val total = ((night.endMillis ?: segments.last().endMillis) - start).coerceAtLeast(1L)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .padding(top = 10.dp)
    ) {
        segments.forEach { seg ->
            val x0 = ((seg.startMillis - start).toFloat() / total) * size.width
            val x1 = ((seg.endMillis - start).toFloat() / total) * size.width
            drawRect(
                color = colorFor(seg.stage),
                topLeft = Offset(x0, 0f),
                size = Size((x1 - x0).coerceAtLeast(1f), size.height)
            )
        }
    }

    Text(
        text = "Schlaf geschätzt: ${formatDuration(summary.sleepMillis)}",
        fontSize = 14.sp,
        modifier = Modifier.padding(top = 8.dp)
    )
    val gaps = total - summary.totalMillis
    if (gaps >= 60_000L) {
        Text(
            text = "Ohne Messdaten: ${formatDuration(gaps)} (zählt nicht als Schlaf)",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(top = 8.dp)
    ) {
        SleepStagingAnalyzer.Stage.entries.forEach { stage ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(modifier = Modifier.size(10.dp)) {
                    drawCircle(color = colorFor(stage), radius = size.minDimension / 2f)
                }
                Text(
                    text = "${labelFor(stage)} ${formatDuration(summary.millisByStage[stage] ?: 0L)}",
                    fontSize = 11.sp,
                    modifier = Modifier.padding(start = 4.dp)
                )
            }
        }
    }
}
