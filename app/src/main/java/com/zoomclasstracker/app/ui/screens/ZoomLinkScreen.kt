package com.zoomclasstracker.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.zoomclasstracker.app.data.prefs.ZoomAccountState

@Composable
fun ZoomLinkScreen(
    zoomState: ZoomAccountState,
    onSaveProfile: (email: String, clientId: String, teacherName: String) -> Unit,
    onStartZoomOAuth: (email: String, clientId: String, teacherName: String) -> Unit,
    onSyncGmail: (email: String, appPassword: String, teacherName: String) -> Unit,
    onImportCsvClick: () -> Unit,
    onRunDemoSync: (email: String, teacherName: String) -> Unit,
    onDisconnect: () -> Unit
) {
    var email by remember { mutableStateOf(zoomState.zoomEmail) }
    var teacherName by remember { mutableStateOf(zoomState.teacherName) }
    var appPassword by remember { mutableStateOf(zoomState.gmailAppPassword) }
    var clientId by remember { mutableStateOf(zoomState.zoomClientId) }

    LaunchedEffect(
        zoomState.zoomEmail,
        zoomState.teacherName,
        zoomState.gmailAppPassword,
        zoomState.zoomClientId
    ) {
        if (email.isBlank() && zoomState.zoomEmail.isNotBlank()) email = zoomState.zoomEmail
        if (teacherName.isBlank() && zoomState.teacherName.isNotBlank()) teacherName = zoomState.teacherName
        if (appPassword.isBlank() && zoomState.gmailAppPassword.isNotBlank()) appPassword = zoomState.gmailAppPassword
        if (clientId.isBlank() && zoomState.zoomClientId.isNotBlank()) clientId = zoomState.zoomClientId
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Collect Zoom Data Directly from Gmail",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "No Zoom Client ID needed. Enter your Gmail & 16-digit Google App Password to scan Zoom emails and CSV attachments, or share any Zoom email/CSV from the Gmail app directly into Zoom Class Tracker.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("Your Gmail / Zoom Email ID *") },
            placeholder = { Text("rgiri1987@gmail.com") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = teacherName,
            onValueChange = { teacherName = it },
            label = { Text("Teacher / Academy Name (shown on PDF)") },
            placeholder = { Text("e.g. Rajeev Kumar Giri (mathgiri.com)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Option 1: Sync Directly from Gmail (Recommended)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "1. Open myaccount.google.com/apppasswords (enable 2-Step Verification if needed).\n2. Create an App Password named 'Zoom Tracker' (16 letters).\n3. Paste it below and tap Sync from Gmail.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = appPassword,
                    onValueChange = { appPassword = it },
                    label = { Text("Google App Password (16 characters)") },
                    placeholder = { Text("abcd efgh ijkl mnop") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { onSyncGmail(email, appPassword, teacherName) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Save & Sync from Gmail")
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Option 2: Import Zoom CSV File",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Export Participants CSV from zoom.us (or open a CSV attachment in Gmail and tap Share -> Zoom Class Tracker).",
                    style = MaterialTheme.typography.bodySmall
                )
                Button(
                    onClick = onImportCsvClick,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Import Zoom CSV File")
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Option 3: Demo Mode (Sample Classes)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Button(
                    onClick = { onRunDemoSync(email, teacherName) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Load Demo Zoom Classes")
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Option 4: Zoom OAuth API (Optional)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = clientId,
                    onValueChange = { clientId = it },
                    label = { Text("Zoom OAuth Client ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { onStartZoomOAuth(email, clientId, teacherName) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Link with Zoom")
                    }
                    OutlinedButton(
                        onClick = { onSaveProfile(email, clientId, teacherName) }
                    ) {
                        Text("Save")
                    }
                }
            }
        }

        if (zoomState.isZoomConnected || zoomState.isDemoMode) {
            TextButton(onClick = onDisconnect) {
                Text("Disconnect Zoom OAuth")
            }
        }
    }
}
