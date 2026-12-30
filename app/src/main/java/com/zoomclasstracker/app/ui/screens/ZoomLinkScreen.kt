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
import androidx.compose.ui.unit.dp
import com.zoomclasstracker.app.data.prefs.ZoomAccountState

@Composable
fun ZoomLinkScreen(
    zoomState: ZoomAccountState,
    onSaveProfile: (email: String, clientId: String, teacherName: String) -> Unit,
    onStartZoomOAuth: (email: String, clientId: String, teacherName: String) -> Unit,
    onImportCsvClick: () -> Unit,
    onRunDemoSync: (email: String, teacherName: String) -> Unit,
    onDisconnect: () -> Unit
) {
    var email by remember { mutableStateOf(zoomState.zoomEmail) }
    var teacherName by remember { mutableStateOf(zoomState.teacherName) }
    var clientId by remember { mutableStateOf(zoomState.zoomClientId) }

    LaunchedEffect(zoomState.zoomEmail, zoomState.teacherName, zoomState.zoomClientId) {
        if (email.isBlank() && zoomState.zoomEmail.isNotBlank()) email = zoomState.zoomEmail
        if (teacherName.isBlank() && zoomState.teacherName.isNotBlank()) teacherName = zoomState.teacherName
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
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (zoomState.isZoomConnected) "Connected to Zoom" else "Link Zoom Account",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (zoomState.isZoomConnected) {
                        "Linked Email: ${zoomState.zoomEmail}"
                    } else {
                        "Enter your Zoom email ID to link your account via Zoom OAuth, or try Demo Sync to test PDF & WhatsApp reports immediately."
                    },
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("Your Zoom Email ID *") },
            placeholder = { Text("teacher@example.com") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = teacherName,
            onValueChange = { teacherName = it },
            label = { Text("Teacher / Academy Name (shown on PDF)") },
            placeholder = { Text("e.g. Sharma Tuition Classes") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = clientId,
            onValueChange = { clientId = it },
            label = { Text("Zoom OAuth Client ID (for live Zoom API)") },
            placeholder = { Text("From marketplace.zoom.us") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Text(
            text = "Note: Zoom requires OAuth consent to read meeting participant logs. In your Zoom Marketplace General App, set Redirect URI to: zoomclasstracker://oauth/callback",
            style = MaterialTheme.typography.bodySmall
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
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

        Spacer(Modifier.height(4.dp))

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Import Zoom CSV Report (No Client ID Needed)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "1. Open zoom.us -> Account Management -> Reports -> Usage -> Participants.\n2. Export the CSV file.\n3. Tap below to import students, dates, days, and join/leave times automatically.",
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
                    "Instant Demo Mode (No Zoom App Needed)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Loads sample students and Zoom class attendance (date, day, time, duration) so you can test PDF generation and WhatsApp sharing right away.",
                    style = MaterialTheme.typography.bodySmall
                )
                Button(
                    onClick = { onRunDemoSync(email, teacherName) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Load Demo Zoom Classes")
                }
            }
        }

        if (zoomState.isZoomConnected || zoomState.isDemoMode) {
            TextButton(onClick = onDisconnect) {
                Text("Disconnect Zoom Account")
            }
        }
    }
}
