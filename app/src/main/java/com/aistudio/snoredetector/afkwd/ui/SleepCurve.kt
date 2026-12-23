package com.aistudio.snoredetector.afkwd.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.snoredetector.afkwd.dsp.SleepStagingAnalyzer

/**
 * Local-only sleep curve: draws one coloured band per stage segment.
 * Deterministic estimate from movement (+ snore events) — not clinical PSG.
 */
private fun colorFor(stage: SleepStagingAnalyzer.Stage): Color = when (stage) {
    SleepStagingAnalyzer.Stage.AWAKE -> Color(0xFFE57373)
    SleepStagingAnalyzer.Stage.LIGHT -> Color(0xFF64B5F6)
    SleepStagingAnalyzer.Stage.DEEP -> Color(0xFF3F51B5)
    SleepStagingAnalyzer.Stage.REM -> Color(0xFF81C784)
}

private fun labelFor(stage: SleepStagingAnalyzer.Stage): String = when (stage) {
    SleepStagingAnalyzer.Stage.AWAKE -> "Wach"
    SleepStagingAnalyzer.Stage.LIGHT -> "Leicht"
    SleepStagingAnalyzer.Stage.DEEP -> "Tief"
    SleepStagingAnalyzer.Stage.REM -> "REM"
}

@Composable
fun SleepCurveSection(
    segments: List<SleepStagingAnalyzer.Segment>,
    summary: SleepStagingAnalyzer.Summary?,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = MaterialTheme.shapes.large,
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "Schlafkurve (lokal geschätzt)",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = "Grobe Schätzung aus Bewegung + Audio. Keine klinische Genauigkeit.",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (segments.isEmpty()) {
                Text(
                    text = "Noch keine Bewegungsdaten — Aufnahme starten, um die Kurve zu füllen.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 10.dp)
                )
                return@Column
            }

            val total = (segments.last().endMillis - segments.first().startMillis).coerceAtLeast(1L)
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .padding(top = 10.dp)
            ) {
                val start = segments.first().startMillis
                segments.forEach { seg ->
                    val x0 = ((seg.startMillis - start).toFloat() / total) * size.width
                    val x1 = ((seg.endMillis - start).toFloat() / total) * size.width
                    drawRect(
                        color = colorFor(seg.stage),
                        topLeft = androidx.compose.ui.geometry.Offset(x0, 0f),
                        size = androidx.compose.ui.geometry.Size((x1 - x0).coerceAtLeast(1f), size.height)
                    )
                }
            }

            summary?.let { s ->
                val hours = (s.sleepMillis / 3_600_000.0)
                Text(
                    text = "Schlaf: %.1f h · Effizienz %d%%".format(hours, (s.efficiency * 100).toInt()),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(top = 8.dp)
            ) {
                SleepStagingAnalyzer.Stage.values().forEach { stage ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Canvas(modifier = Modifier.size(10.dp)) {
                            drawCircle(color = colorFor(stage), radius = size.minDimension / 2f)
                        }
                        Text(
                            text = labelFor(stage),
                            fontSize = 11.sp,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                    }
                }
            }
        }
    }
}
