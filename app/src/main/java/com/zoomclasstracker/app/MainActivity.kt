package com.zoomclasstracker.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.zoomclasstracker.app.ui.MainViewModel
import com.zoomclasstracker.app.ui.screens.DashboardScreen
import com.zoomclasstracker.app.ui.screens.StudentDetailScreen
import com.zoomclasstracker.app.ui.screens.StudentsScreen
import com.zoomclasstracker.app.ui.screens.ZoomLinkScreen
import com.zoomclasstracker.app.ui.theme.ZoomClassTrackerTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIntent(intent)
        setContent {
            ZoomClassTrackerTheme {
                ZoomTrackerRoot(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        val data = intent.data
        if (data != null && data.scheme == "zoomclasstracker" && data.host == "oauth") {
            viewModel.handleOAuthRedirect(data)
            return
        }
        if (intent.action == Intent.ACTION_SEND) {
            val streamUri = androidx.core.content.IntentCompat.getParcelableExtra(
                intent,
                Intent.EXTRA_STREAM,
                android.net.Uri::class.java
            )
            if (streamUri != null) {
                viewModel.importZoomCsv(this, streamUri)
                return
            }
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!sharedText.isNullOrBlank()) {
                viewModel.importSharedText(sharedText)
            }
        }
    }
}

private enum class AppTab(val label: String) {
    CLASSES("Classes"),
    STUDENTS("Students & PDF"),
    ZOOM("Zoom Link")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ZoomTrackerRoot(viewModel: MainViewModel) {
    val context = LocalContext.current
    val students by viewModel.students.collectAsState()
    val sessions by viewModel.sessions.collectAsState()
    val zoomState by viewModel.zoomState.collectAsState()
    val statusMessage by viewModel.statusMessage.collectAsState()
    val isSyncing by viewModel.isSyncing.collectAsState()

    var currentTab by remember { mutableStateOf(AppTab.CLASSES) }
    var selectedStudentId by remember { mutableStateOf<Long?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    val csvPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importZoomCsv(context, uri)
        }
    }
    val openCsvPicker = {
        csvPickerLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "application/csv", "*/*"))
    }

    LaunchedEffect(statusMessage) {
        val msg = statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatusMessage()
    }

    val selectedStudent = students.firstOrNull { it.id == selectedStudentId }
    if (selectedStudent != null) {
        val studentSessions = sessions.filter { it.studentId == selectedStudent.id }
        StudentDetailScreen(
            student = selectedStudent,
            sessions = studentSessions,
            onBack = { selectedStudentId = null },
            onUpdateStudent = { viewModel.addOrUpdateStudent(it) },
            onDeleteStudent = { viewModel.deleteStudent(it) },
            onUpdateFeeStatus = { viewModel.updateFeeStatus(selectedStudent, it) },
            onDeleteSession = { viewModel.deleteSession(it) },
            onGenerateAndSharePdf = { from, to, note ->
                viewModel.generateAndSharePdfOnWhatsApp(context, selectedStudent, from, to, note)
            },
            onQuickWhatsAppReminder = { note ->
                viewModel.sendQuickWhatsAppFeeReminder(context, selectedStudent, note)
            }
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Zoom Class Tracker") }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = currentTab == AppTab.CLASSES,
                    onClick = { currentTab = AppTab.CLASSES },
                    icon = { Icon(Icons.Default.Home, contentDescription = null) },
                    label = { Text(AppTab.CLASSES.label) }
                )
                NavigationBarItem(
                    selected = currentTab == AppTab.STUDENTS,
                    onClick = { currentTab = AppTab.STUDENTS },
                    icon = { Icon(Icons.Default.Groups, contentDescription = null) },
                    label = { Text(AppTab.STUDENTS.label) }
                )
                NavigationBarItem(
                    selected = currentTab == AppTab.ZOOM,
                    onClick = { currentTab = AppTab.ZOOM },
                    icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                    label = { Text(AppTab.ZOOM.label) }
                )
            }
        }
    ) { padding ->
        androidx.compose.foundation.layout.Box(modifier = Modifier.padding(padding)) {
            when (currentTab) {
                AppTab.CLASSES -> DashboardScreen(
                    zoomState = zoomState,
                    students = students,
                    sessions = sessions,
                    isSyncing = isSyncing,
                    onSyncClick = { viewModel.syncFromZoom() },
                    onImportCsvClick = openCsvPicker,
                    onGoToZoomLink = { currentTab = AppTab.ZOOM },
                    onLogManualClass = { st, d, start, end, mins, topic ->
                        viewModel.logManualClass(st, d, start, end, mins, topic)
                    },
                    onDeleteSession = { viewModel.deleteSession(it) }
                )

                AppTab.STUDENTS -> StudentsScreen(
                    students = students,
                    sessions = sessions,
                    onStudentClick = { selectedStudentId = it.id },
                    onAddStudent = { viewModel.addOrUpdateStudent(it) },
                    onSharePdfWhatsApp = { st ->
                        viewModel.generateAndSharePdfOnWhatsApp(context, st)
                    }
                )

                AppTab.ZOOM -> ZoomLinkScreen(
                    zoomState = zoomState,
                    onSaveProfile = { email, clientId, teacher ->
                        viewModel.saveZoomProfile(email, clientId, teacher)
                    },
                    onStartZoomOAuth = { email, clientId, teacher ->
                        viewModel.startZoomOAuth(context, email, clientId, teacher)
                    },
                    onSyncGmail = { email, appPass, teacher ->
                        viewModel.syncFromGmail(email, appPass, teacher)
                    },
                    onImportCsvClick = openCsvPicker,
                    onRunDemoSync = { email, teacher ->
                        viewModel.runDemoSync(email, teacher)
                    },
                    onDisconnect = { viewModel.disconnectZoom() }
                )
            }
        }
    }
}
