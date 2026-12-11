package com.example.sumoroboto.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsKabaddi
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sumoroboto.data.logging.SessionRecorderState
import com.example.sumoroboto.data.model.HistoryItemDto
import com.example.sumoroboto.data.model.SessionSummaryDto
import com.example.sumoroboto.data.model.TelemetryData
import com.example.sumoroboto.ui.HistoryFilterType
import com.example.sumoroboto.ui.HistoryUiState
import com.example.sumoroboto.ui.components.GraphMetric
import com.example.sumoroboto.ui.components.TelemetryLineChart
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelemetryScreen(
    telemetry: TelemetryData,
    sessionRecorderState: SessionRecorderState,
    historyUiState: HistoryUiState,
    defaultSessionType: String = "MATCH",
    onStartCloudSession: (String) -> Unit,
    onStopAndUploadCloudSession: (String) -> Unit,
    onCancelCloudSession: () -> Unit,
    onToggleInAppGenerator: (String, String) -> Unit,
    onFilterChange: (HistoryFilterType) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onMetricChange: (GraphMetric) -> Unit,
    onSelectSession: (Int) -> Unit,
    onClearSelectedSession: () -> Unit,
    onRefresh: () -> Unit,
    onClearDatabase: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSessionType by remember(defaultSessionType) { mutableStateOf(defaultSessionType) }
    var notesText by remember { mutableStateOf("") }
    var isSearchVisible by remember { mutableStateOf(false) }

    val isManualRecording = sessionRecorderState.isRecording && !historyUiState.isAppGenerating
    val isBusy = sessionRecorderState.isRecording || sessionRecorderState.isUploading || historyUiState.isAppGenerating

    val displayPoints = if (historyUiState.selectedSessionId != null) {
        historyUiState.selectedSessionPoints
    } else {
        historyUiState.livePoints
    }

    val isSearching = historyUiState.searchQuery.isNotBlank()

    val filteredSessions = remember(historyUiState.sessions, historyUiState.searchQuery) {
        val q = historyUiState.searchQuery.trim().lowercase()
        if (q.isEmpty()) {
            historyUiState.sessions
        } else {
            historyUiState.sessions.filter { session ->
                val idLabel = "session #${session.id}"
                idLabel.contains(q) ||
                    session.id.toString().contains(q) ||
                    session.sessionType.lowercase().contains(q) ||
                    session.sessionType.replace("_", " ").lowercase().contains(q) ||
                    session.notes.lowercase().contains(q) ||
                    session.createdAt.lowercase().contains(q) ||
                    "${session.startVbat}".contains(q) ||
                    "${session.endVbat}".contains(q)
            }
        }
    }

    val visibleSessions = remember(filteredSessions, isSearching) {
        if (isSearching) filteredSessions else filteredSessions.take(10)
    }

    val filteredLiveHistory = remember(
        historyUiState.liveHistoryItems,
        historyUiState.filterType,
        historyUiState.searchQuery
    ) {
        val q = historyUiState.searchQuery.trim().lowercase()
        historyUiState.liveHistoryItems.filter { item ->
            val matchesFilter = when (historyUiState.filterType) {
                HistoryFilterType.ALL -> true
                HistoryFilterType.COLD -> item.type.equals("COLD", ignoreCase = true) && item.ruleBroken == null
                HistoryFilterType.HOT -> item.type.equals("HOT", ignoreCase = true) || item.ruleBroken != null
                HistoryFilterType.SESSIONS -> false
            }
            if (!matchesFilter) return@filter false
            if (q.isEmpty()) return@filter true

            (item.ruleBroken ?: "").lowercase().contains(q) ||
                (item.message ?: "").lowercase().contains(q) ||
                item.timestamp.lowercase().contains(q) ||
                (item.data?.values?.any { it?.toString()?.lowercase()?.contains(q) == true } == true)
        }
    }

    val visibleHistoryItems = remember(filteredLiveHistory, historyUiState.historyItems, isSearching) {
        val combined = filteredLiveHistory + historyUiState.historyItems
        if (isSearching) combined else combined.take(10)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Egységes Munkamenet-rögzítő és Telefonos Generátor Kártya
        item {
            UnifiedSessionControlCard(
                selectedSessionType = selectedSessionType,
                onSessionTypeChange = { selectedSessionType = it },
                notesText = notesText,
                onNotesChange = { notesText = it },
                sessionRecorderState = sessionRecorderState,
                isAppGenerating = historyUiState.isAppGenerating,
                isManualRecording = isManualRecording,
                isBusy = isBusy,
                onStartRecording = { onStartCloudSession(selectedSessionType) },
                onStopAndUpload = { onStopAndUploadCloudSession(notesText) },
                onCancelRecording = onCancelCloudSession,
                onToggleGenerator = { onToggleInAppGenerator(selectedSessionType, notesText) },
                onClearDatabase = onClearDatabase
            )
        }

        // 3. Állapot / Szerver visszajelzés banner
        item {
            val feedbackMessage = historyUiState.statusMessage ?: sessionRecorderState.lastUploadMessage
            val isError = if (historyUiState.statusMessage != null) {
                historyUiState.isError
            } else {
                sessionRecorderState.lastUploadSuccess == false
            }

            AnimatedVisibility(visible = feedbackMessage != null) {
                feedbackMessage?.let { msg ->
                    val bg = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer
                    val fg = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(bg, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isError) Icons.Default.ErrorOutline else Icons.Default.CloudDownload,
                            contentDescription = null,
                            tint = fg,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = msg, color = fg, fontSize = 12.sp, maxLines = 2)
                    }
                }
            }
        }

        // 4. Grafikon vezérlő + Canvas diagram
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (historyUiState.selectedSessionId != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f), RoundedCornerShape(16.dp))
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "Session #${historyUiState.selectedSessionId}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Vissza élőre",
                                modifier = Modifier
                                    .size(14.dp)
                                    .clickable { onClearSelectedSession() },
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            historyUiState.isAppGenerating -> Color(0xFFE91E63)
                                            isManualRecording -> Color(0xFFE53935)
                                            else -> Color(0xFF00E676)
                                        }
                                    )
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = when {
                                    historyUiState.isAppGenerating -> "Élő Generálás"
                                    isManualRecording -> "Élő Felvétel"
                                    else -> "Élő Puffer"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        GraphMetric.values().forEach { metric ->
                            FilterChip(
                                selected = historyUiState.activeMetric == metric,
                                onClick = { onMetricChange(metric) },
                                label = {
                                    Text(
                                        text = when (metric) {
                                            GraphMetric.BATTERY -> "Akku"
                                            GraphMetric.DISTANCE -> "Távolság"
                                            GraphMetric.PWM -> "PWM"
                                        },
                                        fontSize = 11.sp
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                                    selectedLabelColor = MaterialTheme.colorScheme.primary
                                )
                            )
                        }
                    }
                }

                TelemetryLineChart(
                    points = displayPoints,
                    metric = historyUiState.activeMetric,
                    title = if (historyUiState.selectedSessionId != null) {
                        "Session #${historyUiState.selectedSessionId} Görbe"
                    } else {
                        "Élő Adatfolyam Görbe"
                    }
                )
            }
        }

        // 5. Adatbázis Szűrők, Keresés és Frissítés
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = historyUiState.filterType == HistoryFilterType.ALL,
                            onClick = { onFilterChange(HistoryFilterType.ALL) },
                            label = { Text("Összes", fontSize = 11.sp, maxLines = 1) }
                        )
                        FilterChip(
                            selected = historyUiState.filterType == HistoryFilterType.COLD,
                            onClick = { onFilterChange(HistoryFilterType.COLD) },
                            label = { Text("Cold Path", fontSize = 11.sp, maxLines = 1) }
                        )
                        FilterChip(
                            selected = historyUiState.filterType == HistoryFilterType.HOT,
                            onClick = { onFilterChange(HistoryFilterType.HOT) },
                            label = { Text("Hot Path", fontSize = 11.sp, maxLines = 1) }
                        )
                        FilterChip(
                            selected = historyUiState.filterType == HistoryFilterType.SESSIONS,
                            onClick = { onFilterChange(HistoryFilterType.SESSIONS) },
                            label = { Text("Menetek", fontSize = 11.sp, maxLines = 1) }
                        )
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    IconButton(
                        onClick = { isSearchVisible = !isSearchVisible },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = if (isSearchVisible) Icons.Default.Close else Icons.Default.Search,
                            contentDescription = "Keresés",
                            tint = if (isSearchVisible || historyUiState.searchQuery.isNotEmpty()) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.size(36.dp)
                    ) {
                        if (historyUiState.isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Frissítés",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = isSearchVisible || historyUiState.searchQuery.isNotEmpty()) {
                    OutlinedTextField(
                        value = historyUiState.searchQuery,
                        onValueChange = onSearchQueryChange,
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Keresés szabály, megjegyzés, típus vagy időpont alapján...", fontSize = 13.sp) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        trailingIcon = {
                            if (historyUiState.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchQueryChange("") }) {
                                    Icon(imageVector = Icons.Default.Clear, contentDescription = "Törlés")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Mentett Adatok",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

            val totalHistoryCount = filteredLiveHistory.size + historyUiState.historyItems.size
                    val countText = if (historyUiState.filterType == HistoryFilterType.SESSIONS) {
                        if (!isSearching && filteredSessions.size > 10) {
                            "Legutóbbi 10 / ${filteredSessions.size} munkamenet"
                        } else {
                            "${visibleSessions.size} munkamenet"
                        }
                    } else {
                        if (!isSearching && totalHistoryCount > 10) {
                            "Legutóbbi 10 / $totalHistoryCount bejegyzés"
                        } else {
                            "${visibleHistoryItems.size} bejegyzés"
                        }
                    }
                    Text(
                        text = countText,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 6. Adatbázis Eredmények Listája
        if (historyUiState.filterType == HistoryFilterType.SESSIONS) {
            if (visibleSessions.isEmpty()) {
                item {
                    val emptyMsg = if (isSearching && historyUiState.sessions.isNotEmpty()) {
                        "Nincs a keresésnek megfelelő munkamenet."
                    } else {
                        "Nincs mentett munkamenet. Nyomj Frissítést vagy indíts egy felvételt."
                    }
                    EmptyListPlaceholder(emptyMsg)
                }
            } else {
                items(visibleSessions, key = { "session_${it.id}" }) { session ->
                    SessionCard(
                        session = session,
                        isSelected = historyUiState.selectedSessionId == session.id,
                        onSelect = { onSelectSession(session.id) }
                    )
                }
            }
        } else {
            if (visibleHistoryItems.isEmpty()) {
                item {
                    val emptyMsg = if (isSearching) {
                        "Nincs a keresésnek megfelelő napló."
                    } else {
                        "Nincs megjeleníthető napló. Koppints a Frissítés ikonra a szerver lekérdezéséhez."
                    }
                    EmptyListPlaceholder(emptyMsg)
                }
            } else {
                items(visibleHistoryItems) { item ->
                    HistoryRecordCard(item = item)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnifiedSessionControlCard(
    selectedSessionType: String,
    onSessionTypeChange: (String) -> Unit,
    notesText: String,
    onNotesChange: (String) -> Unit,
    sessionRecorderState: SessionRecorderState,
    isAppGenerating: Boolean,
    isManualRecording: Boolean,
    isBusy: Boolean,
    onStartRecording: () -> Unit,
    onStopAndUpload: () -> Unit,
    onCancelRecording: () -> Unit,
    onToggleGenerator: () -> Unit,
    onClearDatabase: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Állapotsor és időmérő
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isAppGenerating -> Color(0xFFE91E63)
                                    isManualRecording -> Color(0xFFE53935)
                                    sessionRecorderState.isUploading -> Color(0xFFFFA000)
                                    else -> MaterialTheme.colorScheme.outline
                                }
                            )
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when {
                            isAppGenerating -> "GENERÁLÁS"
                            isManualRecording -> "RÖGZÍTÉS"
                            sessionRecorderState.isUploading -> "FELTÖLTÉS"
                            else -> "MUNKAMENET KÉSZENLÉT"
                        },
                        fontWeight = FontWeight.Bold,
                        color = when {
                            isAppGenerating -> Color(0xFFE91E63)
                            isManualRecording -> Color(0xFFE53935)
                            sessionRecorderState.isUploading -> Color(0xFFFFA000)
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        fontSize = 12.sp
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${sessionRecorderState.pointCount} pont",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Icon(
                        imageVector = Icons.Default.Timer,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    val minutes = sessionRecorderState.elapsedSeconds / 60
                    val seconds = sessionRecorderState.elapsedSeconds % 60
                    Text(
                        text = String.format(Locale.US, "%02d:%02d", minutes, seconds),
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // Mód választó (MATCH / FREE ROAM)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Mód:",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FilterChip(
                    selected = selectedSessionType == "MATCH",
                    onClick = { if (!isBusy) onSessionTypeChange("MATCH") },
                    label = { Text("MATCH", fontSize = 12.sp) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.SportsKabaddi,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    enabled = !isBusy
                )
                FilterChip(
                    selected = selectedSessionType == "FREE_ROAM",
                    onClick = { if (!isBusy) onSessionTypeChange("FREE_ROAM") },
                    label = { Text("FREE ROAM", fontSize = 12.sp) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Timeline,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    enabled = !isBusy
                )
            }

            // Megjegyzés mező
            OutlinedTextField(
                value = notesText,
                onValueChange = onNotesChange,
                label = { Text("Megjegyzés") },
                placeholder = { Text("pl. Match 1 vs Red Dragon") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                singleLine = true,
                enabled = !sessionRecorderState.isUploading
            )

            // Akciógombok (Kölcsönösen kizáró állapotok: Készenlét / Kézi felvétel / Telefonos generálás)
            when {
                isAppGenerating -> {
                    Button(
                        onClick = onToggleGenerator,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE91E63)),
                        shape = RoundedCornerShape(10.dp),
                        enabled = !sessionRecorderState.isUploading
                    ) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Generálás leállítása és mentése", fontWeight = FontWeight.Bold)
                    }
                }

                isManualRecording || sessionRecorderState.isUploading -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onStopAndUpload,
                            modifier = Modifier.weight(1.5f),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F)),
                            shape = RoundedCornerShape(10.dp),
                            enabled = !sessionRecorderState.isUploading
                        ) {
                            if (sessionRecorderState.isUploading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Mentés...")
                            } else {
                                Icon(
                                    imageVector = Icons.Default.CloudUpload,
                                    contentDescription = null
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Mentés és feltöltés")
                            }
                        }

                        OutlinedButton(
                            onClick = onCancelRecording,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            enabled = !sessionRecorderState.isUploading
                        ) {
                            Icon(
                                imageVector = Icons.Default.Cancel,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Mégse")
                        }
                    }
                }

                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onStartRecording,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary
                            ),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Felvétel", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = onToggleGenerator,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Generál", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }

                        IconButton(
                            onClick = onClearDatabase,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteSweep,
                                contentDescription = "Adatbázis törlése",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            // Feltöltési eredmény visszajelző (csak közvetlen feltöltéshez ha aktív)
            AnimatedVisibility(visible = sessionRecorderState.lastUploadMessage != null && !isManualRecording && !isAppGenerating) {
                val isSuccess = sessionRecorderState.lastUploadSuccess == true
                val isErr = sessionRecorderState.lastUploadSuccess == false
                val icon = if (isSuccess) Icons.Default.CheckCircle else if (isErr) Icons.Default.Error else Icons.Default.CloudUpload
                val tint = if (isSuccess) Color(0xFF4CAF50) else if (isErr) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = sessionRecorderState.lastUploadMessage ?: "",
                        fontSize = 11.sp,
                        color = tint,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun SessionCard(
    session: SessionSummaryDto,
    isSelected: Boolean,
    onSelect: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelect() },
        border = BorderStroke(
            1.dp,
            if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .background(
                                if (session.sessionType == "MATCH") Color(0xFFFFB300) else Color(0xFF00E5FF),
                                RoundedCornerShape(4.dp)
                            )
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = session.sessionType,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.Black
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Session #${session.id}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }

                val durationSec = String.format(Locale.US, "%.1f s", session.durationMs / 1000f)
                Text(
                    text = "$durationSec • ${session.pointCount} pont",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Idő: ${formatTimestampFull(session.createdAt)}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${session.startVbat}V ➔ ${session.endVbat}V",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (session.notes.isNotBlank()) {
                Text(
                    text = "Megjegyzés: ${session.notes}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Text(
                    text = if (isSelected) "Görbe megjelenítve ✓" else "Megjelenítés grafikonon ➔",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun HistoryRecordCard(item: HistoryItemDto) {
    val isHot = item.type.equals("HOT", ignoreCase = true) || item.ruleBroken != null

    Card(
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(
            1.dp,
            if (isHot) Color(0xFFEF5350).copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant
        ),
        colors = CardDefaults.cardColors(
            containerColor = if (isHot) Color(0xFFEF5350).copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface
        ),
        shape = RoundedCornerShape(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isHot) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = Color(0xFFEF5350),
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = item.ruleBroken ?: "HOT PATH ALERT",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFEF5350)
                        )
                    } else {
                        Text(
                            text = "COLD PATH",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF00E676)
                        )
                    }
                }

                item.message?.let {
                    Text(text = it, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
                }

                val dataMap = item.data
                if (dataMap != null) {
                    val batStr = (dataMap["bat"] as? Number)?.let { String.format(Locale.US, "%.2f", it.toDouble()) } ?: dataMap["bat"]?.toString()
                    val s1Val = (dataMap["s1"] ?: dataMap["dist_l"]).let { (it as? Number)?.toInt() ?: it }
                    val s2Val = (dataMap["s2"] ?: dataMap["dist_r"]).let { (it as? Number)?.toInt() ?: it }
                    val pwmAVal = (dataMap["pwmA"] ?: dataMap["pwm_l"]).let { (it as? Number)?.toInt() ?: it }
                    val pwmBVal = (dataMap["pwmB"] ?: dataMap["pwm_r"]).let { (it as? Number)?.toInt() ?: it }
                    val state = dataMap["state"]

                    val summary = buildString {
                        if (batStr != null) append("Bat: ${batStr}V ")
                        if (s1Val != null && s2Val != null) append("| S1: ${s1Val}cm S2: ${s2Val}cm ")
                        if (pwmAVal != null && pwmBVal != null) append("| PWM: $pwmAVal/$pwmBVal ")
                        if (state != null) append("| $state")
                    }
                    if (summary.isNotBlank()) {
                        Text(text = summary, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            Text(
                text = formatTimestampTime(item.timestamp),
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private val LOCAL_TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.US)
private val LOCAL_FULL_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.US)

private fun formatTimestampTime(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    return try {
        val instant = Instant.parse(trimmed)
        instant.atZone(ZoneId.systemDefault()).format(LOCAL_TIME_FMT)
    } catch (_: Exception) {
        val cleaned = trimmed.replace("T", " ").removeSuffix("Z").trim()
        val timePart = cleaned.substringAfter(' ', cleaned)
        if (timePart.length >= 8) timePart.take(8) else timePart
    }
}

private fun formatTimestampFull(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    return try {
        val instant = Instant.parse(trimmed)
        instant.atZone(ZoneId.systemDefault()).format(LOCAL_FULL_FMT)
    } catch (_: Exception) {
        trimmed.replace("T", " ").removeSuffix("Z").trim()
    }
}

@Composable
private fun EmptyListPlaceholder(message: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = message,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
