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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zoomclasstracker.app.data.model.ClassSession
import com.zoomclasstracker.app.data.model.FeeStatus
import com.zoomclasstracker.app.data.model.Student

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudentDetailScreen(
    student: Student,
    sessions: List<ClassSession>,
    onBack: () -> Unit,
    onUpdateStudent: (Student) -> Unit,
    onDeleteStudent: (Student) -> Unit,
    onUpdateFeeStatus: (FeeStatus) -> Unit,
    onDeleteSession: (ClassSession) -> Unit,
    onGenerateAndSharePdf: (fromDate: String?, toDate: String?, customFeeNote: String) -> Unit,
    onQuickWhatsAppReminder: (customFeeNote: String) -> Unit
) {
    var showEditDialog by remember { mutableStateOf(false) }
    var fromDate by remember { mutableStateOf("") }
    var toDate by remember { mutableStateOf("") }
    var customFeeNote by remember { mutableStateOf("") }

    val filteredSessions = remember(sessions, fromDate, toDate) {
        sessions.filter { s ->
            val afterFrom = fromDate.isBlank() || s.classDate >= fromDate
            val beforeTo = toDate.isBlank() || s.classDate <= toDate
            afterFrom && beforeTo
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(student.name) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showEditDialog = true }) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit student")
                    }
                    IconButton(onClick = {
                        onDeleteStudent(student)
                        onBack()
                    }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete student")
                    }
                }
            )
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
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Student & Fee Info", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Subject: ${student.subject.ifBlank { "-" }}")
                        Text("Parent: ${student.parentName.ifBlank { "-" }} • WhatsApp: ${student.parentWhatsApp.ifBlank { "-" }}")
                        Text("Monthly Fee: ₹${student.monthlyFee.toInt()} • Due Date: ${student.feeDueDate.ifBlank { "-" }}")
                        Text("Total Classes: ${filteredSessions.size} (${filteredSessions.sumOf { it.durationMinutes }} mins)")

                        Spacer(Modifier.height(4.dp))
                        Text("Fee Status:", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FeeStatus.entries.forEach { status ->
                                FilterChip(
                                    selected = student.feeStatus == status,
                                    onClick = { onUpdateFeeStatus(status) },
                                    label = { Text(status.name) }
                                )
                            }
                        }
                    }
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Generate PDF & Share on WhatsApp", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = fromDate,
                                onValueChange = { fromDate = it },
                                label = { Text("From (yyyy-MM-dd)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = toDate,
                                onValueChange = { toDate = it },
                                label = { Text("To (yyyy-MM-dd)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedTextField(
                            value = customFeeNote,
                            onValueChange = { customFeeNote = it },
                            label = { Text("Fee / Report Note for Parent (optional)") },
                            placeholder = { Text("e.g. Please submit December fee by 5th") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    onGenerateAndSharePdf(
                                        fromDate.ifBlank { null },
                                        toDate.ifBlank { null },
                                        customFeeNote
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Share PDF on WhatsApp")
                            }
                            OutlinedButton(
                                onClick = { onQuickWhatsAppReminder(customFeeNote) }
                            ) {
                                Icon(Icons.Default.Send, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Remind")
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Class Attendance History (${filteredSessions.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            if (filteredSessions.isEmpty()) {
                item {
                    Text("No classes in this range.", style = MaterialTheme.typography.bodyMedium)
                }
            } else {
                items(filteredSessions, key = { it.id }) { session ->
                    SessionCard(session = session, onDelete = { onDeleteSession(session) })
                }
            }
        }
    }

    if (showEditDialog) {
        AddEditStudentDialog(
            initial = student,
            onDismiss = { showEditDialog = false },
            onSave = {
                onUpdateStudent(it)
                showEditDialog = false
            }
        )
    }
}
