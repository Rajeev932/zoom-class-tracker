package com.zoomclasstracker.app.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zoomclasstracker.app.data.model.ClassSession
import com.zoomclasstracker.app.data.model.FeeStatus
import com.zoomclasstracker.app.data.model.Student

@Composable
fun StudentsScreen(
    students: List<Student>,
    sessions: List<ClassSession>,
    onStudentClick: (Student) -> Unit,
    onAddStudent: (Student) -> Unit,
    onSharePdfWhatsApp: (Student) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf<FeeStatus?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val filtered = remember(students, searchQuery, selectedFilter) {
        students.filter { st ->
            val matchesQuery = searchQuery.isBlank() ||
                st.name.contains(searchQuery, ignoreCase = true) ||
                st.subject.contains(searchQuery, ignoreCase = true) ||
                st.parentName.contains(searchQuery, ignoreCase = true)
            val matchesFilter = selectedFilter == null || st.feeStatus == selectedFilter
            matchesQuery && matchesFilter
        }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = "Add Student")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Search student, subject, or parent") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(8.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedFilter == null,
                        onClick = { selectedFilter = null },
                        label = { Text("All (${students.size})") }
                    )
                }
                items(FeeStatus.entries) { status ->
                    FilterChip(
                        selected = selectedFilter == status,
                        onClick = {
                            selectedFilter = if (selectedFilter == status) null else status
                        },
                        label = { Text(status.label) }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (filtered.isEmpty()) {
                    item {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    "No students found",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Tap + to add a student with their parent's WhatsApp number and fee details.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                } else {
                    items(filtered, key = { it.id }) { student ->
                        val count = sessions.count { it.studentId == student.id }
                        StudentCard(
                            student = student,
                            classCount = count,
                            onClick = { onStudentClick(student) },
                            onSharePdf = { onSharePdfWhatsApp(student) }
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddEditStudentDialog(
            initial = null,
            onDismiss = { showAddDialog = false },
            onSave = {
                onAddStudent(it)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun StudentCard(
    student: Student,
    classCount: Int,
    onClick: () -> Unit,
    onSharePdf: () -> Unit
) {
    val feeColor = when (student.feeStatus) {
        FeeStatus.PAID -> Color(0xFF15803D)
        FeeStatus.PARTIAL -> Color(0xFFB45309)
        FeeStatus.PENDING -> Color(0xFFB91C1C)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = student.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (student.subject.isNotBlank()) {
                        Text(
                            text = student.subject,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                SuggestionChip(
                    onClick = onClick,
                    label = {
                        Text(
                            student.feeStatus.label,
                            color = feeColor,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    colors = SuggestionChipDefaults.suggestionChipColors(
                        containerColor = feeColor.copy(alpha = 0.1f)
                    )
                )
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = "Classes: $classCount  •  Parent: ${student.parentName.ifBlank { "-" }} (${student.parentWhatsApp.ifBlank { "No WhatsApp" }})",
                style = MaterialTheme.typography.bodySmall
            )
            if (student.monthlyFee > 0) {
                Text(
                    text = "Fee: ₹${student.monthlyFee.toInt()}  •  Due: ${student.feeDueDate.ifBlank { "-" }}",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onSharePdf,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("PDF -> WhatsApp")
                }
                OutlinedButton(onClick = onClick) {
                    Icon(Icons.Default.Share, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("Details")
                }
            }
        }
    }
}

@Composable
fun AddEditStudentDialog(
    initial: Student?,
    onDismiss: () -> Unit,
    onSave: (Student) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var zoomName by remember { mutableStateOf(initial?.zoomDisplayName ?: "") }
    var parentName by remember { mutableStateOf(initial?.parentName ?: "") }
    var parentWhatsApp by remember { mutableStateOf(initial?.parentWhatsApp ?: "+91") }
    var subject by remember { mutableStateOf(initial?.subject ?: "") }
    var monthlyFee by remember {
        mutableStateOf(if ((initial?.monthlyFee ?: 0.0) > 0) initial!!.monthlyFee.toInt().toString() else "")
    }
    var feeDueDate by remember { mutableStateOf(initial?.feeDueDate ?: "") }
    var feeStatus by remember { mutableStateOf(initial?.feeStatus ?: FeeStatus.PENDING) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add Student" else "Edit Student") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Student Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = zoomName,
                    onValueChange = { zoomName = it },
                    label = { Text("Zoom Display Name (if different)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text("Subject / Class") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = parentName,
                    onValueChange = { parentName = it },
                    label = { Text("Parent Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = parentWhatsApp,
                    onValueChange = { parentWhatsApp = it },
                    label = { Text("Parent WhatsApp (+91...)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = monthlyFee,
                        onValueChange = { monthlyFee = it.filter { c -> c.isDigit() } },
                        label = { Text("Fee (₹)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = feeDueDate,
                        onValueChange = { feeDueDate = it },
                        label = { Text("Due Date") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FeeStatus.entries.forEach { st ->
                        FilterChip(
                            selected = feeStatus == st,
                            onClick = { feeStatus = st },
                            label = { Text(st.name) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    val saved = (initial ?: Student(name = name.trim())).copy(
                        name = name.trim(),
                        zoomDisplayName = zoomName.trim().ifBlank { name.trim() },
                        parentName = parentName.trim(),
                        parentWhatsApp = parentWhatsApp.trim(),
                        subject = subject.trim(),
                        monthlyFee = monthlyFee.toDoubleOrNull() ?: 0.0,
                        feeDueDate = feeDueDate.trim(),
                        feeStatus = feeStatus
                    )
                    onSave(saved)
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
