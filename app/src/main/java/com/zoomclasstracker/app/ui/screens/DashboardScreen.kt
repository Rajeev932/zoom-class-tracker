package com.zoomclasstracker.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VideoCall
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zoomclasstracker.app.data.model.ClassSession
import com.zoomclasstracker.app.data.model.FeeStatus
import com.zoomclasstracker.app.data.model.Student
import com.zoomclasstracker.app.data.prefs.ZoomAccountState
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun DashboardScreen(
    zoomState: ZoomAccountState,
    students: List<Student>,
    sessions: List<ClassSession>,
    isSyncing: Boolean,
    onSyncClick: () -> Unit,
    onImportCsvClick: () -> Unit,
    onGoToZoomLink: () -> Unit,
    onLogManualClass: (Student, String, String, String, Int, String) -> Unit,
    onDeleteSession: (ClassSession) -> Unit
) {
    var showLogDialog by remember { mutableStateOf(false) }

    Scaffold(
        floatingActionButton = {
            if (students.isNotEmpty()) {
                FloatingActionButton(onClick = { showLogDialog = true }) {
                    Icon(Icons.Default.Add, contentDescription = "Log Class")
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.VideoCall,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = when {
                                        zoomState.isZoomConnected -> "Zoom Linked"
                                        zoomState.isGmailConfigured -> "Gmail Sync Ready"
                                        zoomState.isDemoMode -> "Demo Sync Active"
                                        else -> "Link Your Zoom / Gmail"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.height(22.dp).width(22.dp),
                                    strokeWidth = 2.dp
                                )
                            }
                        }

                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (zoomState.zoomEmail.isNotBlank()) {
                                "Email: ${zoomState.zoomEmail}"
                            } else {
                                "Connect your Gmail or import a Zoom CSV to track classes."
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (zoomState.lastSyncTime.isNotBlank()) {
                            Text(
                                text = "Last sync: ${zoomState.lastSyncTime}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onSyncClick,
                                enabled = !isSyncing
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    when {
                                        zoomState.isZoomConnected -> "Sync Zoom"
                                        zoomState.isGmailConfigured -> "Sync Gmail"
                                        else -> "Demo Sync"
                                    }
                                )
                            }
                            Button(
                                onClick = onImportCsvClick,
                                enabled = !isSyncing
                            ) {
                                Text("Import CSV")
                            }
                            TextButton(onClick = onGoToZoomLink) {
                                Text("Settings")
                            }
                        }
                    }
                }
            }

            item {
                val pendingCount = students.count { it.feeStatus != FeeStatus.PAID }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatCard("Students", "${students.size}", Modifier.weight(1f))
                    StatCard("Classes", "${sessions.size}", Modifier.weight(1f))
                    StatCard("Fee Due", "$pendingCount", Modifier.weight(1f))
                }
            }

            item {
                Text(
                    text = "Recent Class Activity",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (sessions.isEmpty()) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                "No classes recorded yet.",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Tap 'Sync Demo Classes' above to load sample Zoom attendance, or link your Zoom email in Zoom Settings.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            } else {
                items(sessions, key = { it.id }) { session ->
                    SessionCard(session = session, onDelete = { onDeleteSession(session) })
                }
            }
        }
    }

    if (showLogDialog && students.isNotEmpty()) {
        LogClassDialog(
            students = students,
            onDismiss = { showLogDialog = false },
            onConfirm = { student, date, start, end, mins, topic ->
                onLogManualClass(student, date, start, end, mins, topic)
                showLogDialog = false
            }
        )
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun SessionCard(session: ClassSession, onDelete: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = session.studentName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${session.dayOfWeek}, ${session.classDate} • ${session.startTime} - ${session.endTime}",
                    style = MaterialTheme.typography.bodySmall
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    AssistChip(
                        onClick = {},
                        label = { Text("${session.durationMinutes} min") }
                    )
                    if (session.topic.isNotBlank()) {
                        Text(
                            text = session.topic,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1
                        )
                    }
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Delete session")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LogClassDialog(
    students: List<Student>,
    onDismiss: () -> Unit,
    onConfirm: (Student, String, String, String, Int, String) -> Unit
) {
    var selectedStudent by remember { mutableStateOf(students.first()) }
    var expanded by remember { mutableStateOf(false) }
    val todayStr = remember {
        LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US))
    }
    var dateStr by remember { mutableStateOf(todayStr) }
    var startTime by remember { mutableStateOf("04:00 PM") }
    var endTime by remember { mutableStateOf("05:00 PM") }
    var durationStr by remember { mutableStateOf("60") }
    var topic by remember { mutableStateOf(selectedStudent.subject) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log Class Attendance") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = { expanded = !expanded }
                ) {
                    OutlinedTextField(
                        value = selectedStudent.name,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Student") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false }
                    ) {
                        students.forEach { st ->
                            DropdownMenuItem(
                                text = { Text(st.name) },
                                onClick = {
                                    selectedStudent = st
                                    topic = st.subject
                                    expanded = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = dateStr,
                    onValueChange = { dateStr = it },
                    label = { Text("Date (yyyy-MM-dd)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startTime,
                        onValueChange = { startTime = it },
                        label = { Text("Start Time") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = endTime,
                        onValueChange = { endTime = it },
                        label = { Text("End Time") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = durationStr,
                    onValueChange = { durationStr = it.filter { c -> c.isDigit() } },
                    label = { Text("Duration (minutes)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = topic,
                    onValueChange = { topic = it },
                    label = { Text("Topic / Subject") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        selectedStudent,
                        dateStr,
                        startTime,
                        endTime,
                        durationStr.toIntOrNull() ?: 60,
                        topic
                    )
                }
            ) {
                Text("Save Class")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
