package com.aistudio.snoredetector.afkwd.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.snoredetector.afkwd.BuildConfig
import kotlinx.coroutines.launch

@Composable
fun GuideTab() {
    var selectedFilterIndex by remember { mutableStateOf(0) }
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    val categories = listOf(
        "Alles",
        "1–3 Start und Messwerte",
        "4 Fehlersuche",
        "5–6 Gewohnheiten",
        "7–8 Medizin und Grenzen",
        "9 Datenschutz und Lizenz"
    )

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("guide_tab"),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "guide_hero_header") {
            Spacer(modifier = Modifier.height(8.dp))
            // Hero Title Card
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "So funktioniert open-sleep",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Anleitung und Hintergrund",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "open-sleep misst nachts Bewegungen über den Beschleunigungssensor und erkennt über das Mikrofon Geräusche, die nach Schnarchen klingen. Alles wird auf dem Handy ausgewertet und bleibt dort.",
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Die App dient der eigenen Beobachtung, nicht der Diagnose von Krankheiten.",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // Quick Category Filter Row
        item(key = "guide_category_chips") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(categories.size, key = { categories[it] }) { index ->
                    FilterChip(
                        selected = selectedFilterIndex == index,
                        onClick = {
                            selectedFilterIndex = index
                            coroutineScope.launch {
                                listState.animateScrollToItem(0)
                            }
                        },
                        label = { Text(categories[index], fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    )
                }
            }
        }

            // SECTION 1: Getting Started
        if (selectedFilterIndex == 0 || selectedFilterIndex == 1) {
            item(key = "guide_section_1") {
                GuideSectionCard(
                    sectionNumber = "1",
                    title = "Erste Schritte",
                    defaultExpanded = false
                ) {
                    Text(
                        text = "Für gute Ergebnisse:",
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    BulletPoint("Lege das Handy neben dich ins Bett, das Mikrofon frei und ungefähr in Richtung Kopf.")
                    BulletPoint("Lege es jede Nacht möglichst an dieselbe Stelle.")
                    BulletPoint("Schließe es bei Bedarf an den Strom an und decke es beim Laden nicht zu.")
                    BulletPoint("Vermeide Hintergrundgeräusche, soweit es geht.")
                    BulletPoint("Tippe vor dem Einschlafen auf „Schlafen gehen“.")
                    
                    Spacer(modifier = Modifier.height(10.dp))
                    HighlightBox(
                        text = "Lege das Handy nicht unter das Kopfkissen: Das verdeckt das Mikrofon, und das Handy kann warm werden.\n\nVergleichen lassen sich Nächte nur, wenn das Handy ähnlich liegt."
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Externe Mikrofone:",
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Ein anderes Mikrofon wählst du unter Einstellungen → Allgemein → Mikrofon. Hörbücher, Podcasts oder Musik laufen dabei weiter, auch die Tasten am Kopfhörer funktionieren.",
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // SECTION 2: Record a night
            item(key = "guide_section_2") {
                GuideSectionCard(
                    sectionNumber = "2",
                    title = "Eine Nacht aufzeichnen",
                    defaultExpanded = false
                ) {
                    Text(
                        text = "Lass die App über Nacht laufen. Tippe morgens auf „Aufgewacht“, in der App oder in der Benachrichtigung. Nach 12 Stunden endet die Aufzeichnung von selbst.\n\nDanach siehst du:",
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 20.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    BulletPoint("Wann du vermutlich wach, ruhig oder unruhig warst")
                    BulletPoint("Schnarch-Ereignisse mit Zeit und Dauer")
                    BulletPoint("Lautstärke (dB)")
                    BulletPoint("Tiefton-Anteil und Frequenzenergie")
                    BulletPoint("Kurze Aufnahmen, wenn eingeschaltet")

                    Spacer(modifier = Modifier.height(10.dp))
                    HighlightBox(
                        text = "Eine einzelne Nacht sagt wenig. Aussagekräftiger sind Muster über mehrere Nächte.\n\nNotiere dir auch Schlafposition, Alkohol, verstopfte Nase, spätes Essen oder ungewöhnliche Müdigkeit.\n\nSchnarch-Clips werden nach 14 Tagen automatisch gelöscht (einstellbar). Mit „Behalten“ am Clip verhinderst du das."
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Hinweis bei Schnarchen:",
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Wenn eingeschaltet, zeigt die App sofort eine Benachrichtigung, sobald Schnarchen erkannt wurde. Verbundene Uhren oder Armbänder können sie weitergeben.",
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // SECTION 3: Understanding the results
            item(key = "guide_section_3") {
                GuideSectionCard(
                    sectionNumber = "3",
                    title = "Ergebnisse verstehen",
                    defaultExpanded = false
                ) {
                    Text(
                        text = "Wach, ruhig und unruhig sind eine grobe Schätzung aus der Bewegung. Wer ruhig wach liegt, zählt als schlafend. Die Schwellen sind vorläufig. Schnarchen hat darauf keinen Einfluss.\n\nDie Geräuschwerte beschreiben nur den Schall. Sie sind keine medizinische Messung von Schlaf oder Atmung.",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    MetricExplanationItem(
                        title = "Lautstärke (dB), immer aktiv",
                        description = "Stärke des aufgenommenen Signals in relativen Dezibel. Passe die Schwelle an dein Zimmer und die Hintergrundgeräusche an."
                    )
                    MetricExplanationItem(
                        title = "Nulldurchgangsrate (ZCR, Tonhöhe)",
                        description = "Wie oft das Signal die Nulllinie kreuzt. Schnarchen ist tief und hat wenige Nulldurchgänge, höhere Geräusche haben mehr."
                    )
                    MetricExplanationItem(
                        title = "Energie im Schnarchband",
                        description = "Energie zwischen 100 und 1000 Hz, wo Schnarchen liegt. Gleichmäßiges Rauschen wird so aussortiert."
                    )
                    MetricExplanationItem(
                        title = "Tiefton-Anteil",
                        description = "Anteil der Energie unter 500 Hz. Schnarchen liegt überwiegend in diesem Bereich."
                    )
                    MetricExplanationItem(
                        title = "Dauer",
                        description = "So viele Sekunden erfüllte das Geräusch alle aktiven Filter ohne Unterbrechung."
                    )
                }
            }
        }

        // SECTION 4: No snoring detected?
        if (selectedFilterIndex == 0 || selectedFilterIndex == 2) {
            item(key = "guide_section_4") {
                GuideSectionCard(
                    sectionNumber = "4",
                    title = "Kein Schnarchen erkannt?",
                    defaultExpanded = false
                ) {
                    Text(
                        text = "Das heißt nicht unbedingt, dass du nicht geschnarcht hast.\n\nMögliche Gründe:",
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 20.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    BulletPoint("Du hast in dieser Nacht nicht geschnarcht")
                    BulletPoint("Das Handy lag zu weit weg")
                    BulletPoint("Das Mikrofon war verdeckt")
                    BulletPoint("Das gewählte Mikrofon war nicht verbunden")
                    BulletPoint("Hintergrundgeräusche haben gestört")
                    BulletPoint("Die Schwelle war zu hoch")
                    BulletPoint("Die eingeschalteten Filter passten nicht")
                    BulletPoint("Mikrofon oder Tonverarbeitung deines Handys arbeiten anders")

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Prüfe zuerst Lage und Mikrofon des Handys.\n\nWird zu wenig erkannt, versuche Folgendes:",
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    BulletPoint("Handy etwas näher legen.")
                    BulletPoint("Mikrofon freihalten.")
                    BulletPoint("Schwelle schrittweise anpassen.")
                    BulletPoint("Immer nur einen Wert ändern.")
                    BulletPoint("Mehrere Nächte vergleichen.")

                    Spacer(modifier = Modifier.height(8.dp))
                    HighlightBox(
                        text = "⚠️ Eine niedrigere Schwelle erkennt mehr, führt aber auch zu mehr Fehlalarmen."
                    )
                }
            }
        }

        // SECTION 5: What can help with snoring?
        if (selectedFilterIndex == 0 || selectedFilterIndex == 3) {
            item(key = "guide_section_5") {
                GuideSectionCard(
                    sectionNumber = "5",
                    title = "Was kann gegen Schnarchen helfen?",
                    defaultExpanded = false,
                    badgeText = "Mit Belegen",
                    badgeColor = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "Einige Faktoren hängen mit Schnarchen und schlafbezogenen Atemstörungen zusammen. Je nach Situation kannst du Folgendes probieren:",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    MetricExplanationItem(
                        title = "Schlafposition",
                        description = "Schnarchst du auf dem Rücken mehr, probiere die Seitenlage. Lagetherapie und ein erhöhtes Kopfende helfen manchen Menschen, die Wirkung ist aber unterschiedlich."
                    )
                    MetricExplanationItem(
                        title = "Alkohol",
                        description = "Alkohol kurz vor dem Schlafen kann Schnarchen und Atemstörungen verstärken. Es kann sich lohnen, abends darauf zu verzichten."
                    )
                    MetricExplanationItem(
                        title = "Gesundes Gewicht",
                        description = "Bei Übergewicht kann gesundes, dauerhaftes Abnehmen schlafbezogene Atemstörungen verbessern. Das heißt nicht, dass jeder abnehmen muss, der schnarcht."
                    )
                    MetricExplanationItem(
                        title = "Bewegung",
                        description = "Regelmäßige Bewegung ist gut für die Gesundheit und gehört auch zur Behandlung schlafbezogener Atemstörungen."
                    )
                    MetricExplanationItem(
                        title = "Verstopfte Nase",
                        description = "Eine verstopfte Nase kann zum Schnarchen beitragen. Hält sie an, sprich in der Arztpraxis über Ursache und Behandlung."
                    )
                }
            }

            // SECTION 6: Commonly suggested lifestyle ideas — evidence is limited or unclear
            item(key = "guide_section_6") {
                GuideSectionCard(
                    sectionNumber = "6",
                    title = "Häufige Tipps mit wenig oder unklaren Belegen",
                    defaultExpanded = false,
                    badgeText = "🟡 Belege: wenig oder unklar",
                    badgeColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.8f)
                ) {
                    Text(
                        text = "Im Internet gibt es viele weitere Tipps gegen Schnarchen.\n\nManche sind harmlos, aber es ist nicht ausreichend belegt, dass sie Schnarchen verlässlich verringern oder Schlafapnoe verhindern.\n\n🟡 Die folgenden Punkte werden oft ausprobiert. Sie sind keine medizinische Empfehlung.",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    MetricExplanationItem(
                        title = "Intervallfasten",
                        description = "Wird wegen möglicher Wirkungen auf Gewicht und Stoffwechsel genannt. Als Behandlung gegen Schnarchen ist es nicht ausreichend belegt."
                    )
                    MetricExplanationItem(
                        title = "Spätes Essen vermeiden",
                        description = "Oft heißt es, man solle drei Stunden vor dem Schlafen nichts essen. Manchen hilft es, späte oder große Mahlzeiten zu meiden, eine feste Regel ist aber nicht belegt. Fällt dir ein Zusammenhang auf, probiere es aus."
                    )
                    MetricExplanationItem(
                        title = "Weniger Kohlenhydrate",
                        description = "Low-Carb wird gegen Schnarchen und Schlafapnoe beworben. Die Belege reichen für eine Empfehlung nicht aus. Verschiedene gesunde Ernährungsweisen können passen."
                    )
                    MetricExplanationItem(
                        title = "„Entzündungshemmende“ Ernährung",
                        description = "Gesunde Ernährung ist grundsätzlich gut. Dass eine bestimmte „entzündungshemmende“ Diät gegen Schnarchen hilft, ist nicht ausreichend belegt."
                    )
                    MetricExplanationItem(
                        title = "Mehr trinken",
                        description = "Genug zu trinken ist wichtig, als Mittel gegen Schnarchen aber nicht belegt. Trinke nach Bedarf und nicht absichtlich viel direkt vor dem Schlafen."
                    )
                    MetricExplanationItem(
                        title = "Natürliche Materialien im Schlafzimmer",
                        description = "Dass „natürliche“ Möbel, Vorhänge, Matratzen oder Bettwäsche Schnarchen verringern, ist nicht belegt. Bei Allergie, Staub oder Schimmel lohnt es sich trotzdem, genau dieses Problem anzugehen."
                    )
                    MetricExplanationItem(
                        title = "Luftreiniger und Raumluft",
                        description = "Ein sauberes, gut gelüftetes Schlafzimmer ist angenehm. Dass Luftreiniger Schnarchen verlässlich verringern, ist nicht ausreichend belegt."
                    )
                    MetricExplanationItem(
                        title = "Dehn- und Rachenübungen",
                        description = "Im Internet werden viele Übungen für Zunge, Rachen, Kiefer, Nacken und Atmung beworben. Einzelne wurden untersucht, für allgemeine Übungen reichen die Belege aber nicht aus."
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    HighlightBox(
                        text = "So probierst du etwas aus:\n• Immer nur eine Sache ändern\n• Handy an dieselbe Stelle legen\n• Mehrere Nächte vergleichen\n• Nicht aus einer einzelnen Nacht schließen\n\nWeniger erkanntes Schnarchen ist eine Beobachtung, kein Beweis für eine medizinische Wirkung. „Nicht belegt“ heißt auch nicht „schädlich“, sondern nur, dass verlässliche Belege fehlen."
                    )
                }
            }
        }

        // SECTION 7: When should I talk to a doctor?
        if (selectedFilterIndex == 0 || selectedFilterIndex == 4) {
            item(key = "guide_section_7") {
                GuideSectionCard(
                    sectionNumber = "7",
                    title = "Wann sollte ich ärztlichen Rat holen?",
                    defaultExpanded = false,
                    badgeText = "Wichtig",
                    badgeColor = MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = "Die Lautstärke allein sagt nicht, ob Schnarchen medizinisch wichtig ist.\n\nManche Menschen schnarchen leise und haben Schlafapnoe, andere schnarchen laut und haben keine.",
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 20.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Sprich mit einer Ärztin oder einem Arzt, wenn zum Schnarchen Folgendes dazukommt:",
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    BulletPoint("Beobachtete Atempausen")
                    BulletPoint("Würgen oder Luftschnappen im Schlaf")
                    BulletPoint("Starke Müdigkeit am Tag")
                    BulletPoint("Kopfschmerzen am Morgen")
                    BulletPoint("Bluthochdruck")
                    BulletPoint("Anhaltendes oder starkes Schnarchen")
                    BulletPoint("Unerklärliche Erschöpfung oder Konzentrationsprobleme")

                    Spacer(modifier = Modifier.height(12.dp))
                    HighlightBox(
                        text = "In der Praxis kann eine passende Schlafuntersuchung empfohlen werden.\n\nWichtig: Bessere Werte in open-sleep schließen eine Schlafapnoe nicht aus, und weiteres Schnarchen beweist keine.\n\nWird eine obstruktive Schlafapnoe festgestellt, besprich die Behandlung ärztlich. Je nach Situation kommt zum Beispiel eine Überdrucktherapie (PAP/CPAP) infrage."
                    )
                }
            }

            // SECTION 8: What Snore Detector can and cannot tell you
            item(key = "guide_section_8") {
                GuideSectionCard(
                    sectionNumber = "8",
                    title = "Was open-sleep kann und was nicht",
                    defaultExpanded = false
                ) {
                    Text(
                        text = "Die App wertet Geräusche und Bewegung aus, nicht deinen gesamten Schlaf.",
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "open-sleep hilft dir:",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            BulletPoint("Schlafdauer und unruhige Zeiten grob zu schätzen")
                            BulletPoint("Muster über mehrere Nächte zu sehen")
                            BulletPoint("Schnarchen und mögliche Einflüsse zu erkennen")
                            BulletPoint("Nächte vor und nach einer Änderung zu vergleichen")
                            BulletPoint("Schnarch-Clips anzuhören")
                            BulletPoint("Einen Verlauf nur auf dem Handy zu führen")
                            BulletPoint("Schnarch-Daten für dich oder ein Arztgespräch zu exportieren")
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "open-sleep kann nicht feststellen:",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            BulletPoint("Ob du Schlafapnoe hast")
                            BulletPoint("Deinen Apnoe-Hypopnoe-Index (AHI)")
                            BulletPoint("Deine Sauerstoffsättigung")
                            BulletPoint("Ob die Atmung wirklich ausgesetzt hat")
                            BulletPoint("Echte Schlafphasen")
                            BulletPoint("Deine Atemanstrengung")
                            BulletPoint("Wie schwer Schnarchen medizinisch ist")
                            BulletPoint("Welche Behandlung zu dir passt")
                        }
                    }
                }
            }
        }

        // SECTION 9: Privacy & FOSS
        if (selectedFilterIndex == 0 || selectedFilterIndex == 5) {
            item(key = "guide_section_9") {
                GuideSectionCard(
                    sectionNumber = "9",
                    title = "Datenschutz und Lizenz",
                    defaultExpanded = false,
                    badgeText = "Nur auf dem Gerät, Open Source",
                    badgeColor = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "Geräusche und Bewegung werden nur auf deinem Handy ausgewertet. Die App hat keine Internet-Berechtigung, und Android-Backup und Gerätetransfer sind für ihre Daten abgeschaltet.\n\nSchnarch-Daten verlassen das Handy nur, wenn du sie selbst exportierst oder teilst.\n\nopen-sleep ist ein geänderter Fork von FOSS Snore Detector (Copyright 2026 elgrande73) und steht wie das Original unter der Apache-Lizenz 2.0:\ngithub.com/elgrande73/FOSS-snore-detector-android-app",
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "open-sleep",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Version ${BuildConfig.VERSION_NAME}",
                                fontWeight = FontWeight.Medium,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        // Bottom Disclaimer Box
        item(key = "guide_disclaimer") {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "Medizinischer Hinweis",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "Wichtiger medizinischer Hinweis",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "open-sleep dient der Selbstbeobachtung. Es ist kein Medizinprodukt und kann Schlafapnoe oder andere Krankheiten weder feststellen noch ausschließen.\n\nMachst du dir Sorgen um deine Atmung im Schlaf oder hast du Beschwerden wie Atempausen, Luftschnappen, starke Müdigkeit am Tag, Kopfschmerzen am Morgen oder Bluthochdruck, sprich bitte mit einer Ärztin oder einem Arzt.",
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
fun GuideSectionCard(
    sectionNumber: String,
    title: String,
    defaultExpanded: Boolean = false,
    badgeText: String? = null,
    badgeColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    content: @Composable () -> Unit
) {
    var expanded by remember { mutableStateOf(defaultExpanded) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("guide_section_$sectionNumber")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = sectionNumber,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Column {
                        Text(
                            text = title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (badgeText != null) {
                            Surface(
                                color = badgeColor,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                Text(
                                    text = badgeText,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (expanded) "Zuklappen" else "Aufklappen",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 14.dp)) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                        thickness = 1.dp,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                    content()
                }
            }
        }
    }
}

@Composable
fun BulletPoint(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = "•",
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(end = 8.dp)
        )
        Text(
            text = text,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun HighlightBox(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(12.dp)
        )
    }
}

@Composable
fun MetricExplanationItem(title: String, description: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Text(
            text = title,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = description,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

