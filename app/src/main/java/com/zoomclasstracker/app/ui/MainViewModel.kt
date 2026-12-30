package com.zoomclasstracker.app.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.zoomclasstracker.app.ZoomTrackerApplication
import com.zoomclasstracker.app.data.model.ClassSession
import com.zoomclasstracker.app.data.model.FeeStatus
import com.zoomclasstracker.app.data.model.SessionSource
import com.zoomclasstracker.app.data.model.Student
import com.zoomclasstracker.app.data.prefs.ZoomAccountState
import com.zoomclasstracker.app.data.zoom.GmailZoomSyncService
import com.zoomclasstracker.app.data.zoom.ZoomApiClient
import com.zoomclasstracker.app.data.zoom.ZoomCsvImporter
import com.zoomclasstracker.app.data.zoom.ZoomOAuthHelper
import com.zoomclasstracker.app.report.PdfReportGenerator
import com.zoomclasstracker.app.report.WhatsAppShareHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as ZoomTrackerApplication
    private val studentDao = app.database.studentDao()
    private val sessionDao = app.database.classSessionDao()
    private val zoomPrefs = app.zoomPreferences
    private val syncRepo = app.zoomSyncRepository
    private val apiClient = ZoomApiClient()

    val students: StateFlow<List<Student>> = studentDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sessions: StateFlow<List<ClassSession>> = sessionDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val zoomState: StateFlow<ZoomAccountState> = zoomPrefs.stateFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ZoomAccountState())

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun addOrUpdateStudent(student: Student) {
        viewModelScope.launch {
            if (student.id == 0L) {
                studentDao.insert(student)
                _statusMessage.value = "Added student ${student.name}"
            } else {
                studentDao.update(student)
                _statusMessage.value = "Updated ${student.name}"
            }
        }
    }

    fun deleteStudent(student: Student) {
        viewModelScope.launch {
            studentDao.delete(student)
            _statusMessage.value = "Removed ${student.name}"
        }
    }

    fun updateFeeStatus(student: Student, newStatus: FeeStatus) {
        viewModelScope.launch {
            studentDao.update(student.copy(feeStatus = newStatus))
            _statusMessage.value = "${student.name}: ${newStatus.label}"
        }
    }

    fun logManualClass(
        student: Student,
        dateStr: String,
        startTime: String,
        endTime: String,
        durationMinutes: Int,
        topic: String
    ) {
        viewModelScope.launch {
            val dayName = runCatching {
                LocalDate.parse(dateStr, DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US))
                    .dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
            }.getOrDefault("Class Day")

            sessionDao.insert(
                ClassSession(
                    studentId = student.id,
                    studentName = student.name,
                    classDate = dateStr,
                    dayOfWeek = dayName,
                    startTime = startTime,
                    endTime = endTime,
                    durationMinutes = durationMinutes.coerceAtLeast(1),
                    topic = topic.ifBlank { student.subject },
                    source = SessionSource.MANUAL
                )
            )
            _statusMessage.value = "Logged class for ${student.name} on $dateStr ($dayName)"
        }
    }

    fun deleteSession(session: ClassSession) {
        viewModelScope.launch {
            sessionDao.delete(session)
            _statusMessage.value = "Deleted session on ${session.classDate}"
        }
    }

    fun saveZoomProfile(email: String, clientId: String, teacherName: String) {
        viewModelScope.launch {
            zoomPrefs.saveEmailAndClientId(email, clientId, teacherName)
            _statusMessage.value = "Saved Zoom settings for $email"
        }
    }

    fun startZoomOAuth(context: Context, email: String, clientId: String, teacherName: String) {
        if (email.isBlank() || clientId.isBlank()) {
            _statusMessage.value = "Enter both your Zoom Email ID and Zoom OAuth Client ID (or use Demo Sync)."
            return
        }
        viewModelScope.launch {
            zoomPrefs.saveEmailAndClientId(email, clientId, teacherName)
            val verifier = ZoomOAuthHelper.generateCodeVerifier()
            zoomPrefs.savePkceVerifier(verifier)
            val challenge = ZoomOAuthHelper.generateCodeChallenge(verifier)
            val authUri = ZoomOAuthHelper.buildAuthorizationUri(clientId, challenge, email)
            CustomTabsIntent.Builder().build().launchUrl(context, authUri)
        }
    }

    fun handleOAuthRedirect(uri: Uri) {
        val code = uri.getQueryParameter("code")
        val error = uri.getQueryParameter("error")
        if (!error.isNullOrBlank()) {
            _statusMessage.value = "Zoom authorization cancelled: $error"
            return
        }
        if (code.isNullOrBlank()) return

        viewModelScope.launch {
            _isSyncing.value = true
            val state = zoomPrefs.getState()
            val verifier = zoomPrefs.getPkceVerifier()
            val tokenRes = apiClient.exchangeAuthCode(state.zoomClientId, code, verifier)
            tokenRes.fold(
                onSuccess = { tok ->
                    val emailRes = apiClient.fetchCurrentUserEmail(tok.accessToken)
                    val verifiedEmail = emailRes.getOrNull()
                    zoomPrefs.saveTokens(
                        accessToken = tok.accessToken,
                        refreshToken = tok.refreshToken,
                        expiresInSeconds = tok.expiresIn,
                        verifiedEmail = verifiedEmail
                    )
                    _statusMessage.value = "Linked Zoom account: ${verifiedEmail ?: state.zoomEmail}"
                    syncFromZoom()
                },
                onFailure = { e ->
                    _statusMessage.value = "Zoom link failed: ${e.message}"
                    _isSyncing.value = false
                }
            )
        }
    }

    fun syncFromZoom() {
        viewModelScope.launch {
            _isSyncing.value = true
            val state = zoomPrefs.getState()
            when {
                state.isZoomConnected -> {
                    syncRepo.syncFromConnectedZoom().fold(
                        onSuccess = { _statusMessage.value = it.message },
                        onFailure = { _statusMessage.value = "Zoom sync error: ${it.message}" }
                    )
                }
                state.isGmailConfigured -> {
                    GmailZoomSyncService.syncFromGmailImap(
                        email = state.zoomEmail,
                        appPassword = state.gmailAppPassword,
                        studentDao = studentDao,
                        sessionDao = sessionDao
                    ).fold(
                        onSuccess = { _statusMessage.value = it.message },
                        onFailure = { _statusMessage.value = "Gmail sync error: ${it.message}" }
                    )
                }
                else -> {
                    val summary = syncRepo.syncDemoZoomClasses()
                    zoomPrefs.setDemoMode(true, state.zoomEmail.ifBlank { "teacher@zoom.demo" })
                    _statusMessage.value = summary.message
                }
            }
            _isSyncing.value = false
        }
    }

    fun syncFromGmail(email: String, appPassword: String, teacherName: String) {
        viewModelScope.launch {
            _isSyncing.value = true
            zoomPrefs.saveGmailCredentials(email, appPassword, teacherName)
            GmailZoomSyncService.syncFromGmailImap(
                email = email,
                appPassword = appPassword,
                studentDao = studentDao,
                sessionDao = sessionDao
            ).fold(
                onSuccess = { _statusMessage.value = it.message },
                onFailure = { _statusMessage.value = "Gmail sync error: ${it.message}" }
            )
            _isSyncing.value = false
        }
    }

    fun importSharedText(text: String) {
        viewModelScope.launch {
            _isSyncing.value = true
            val state = zoomPrefs.getState()
            val res = withContext(Dispatchers.IO) {
                GmailZoomSyncService.importSharedEmailText(
                    text = text,
                    studentDao = studentDao,
                    sessionDao = sessionDao,
                    hostEmail = state.zoomEmail
                )
            }
            _statusMessage.value = res.message
            _isSyncing.value = false
        }
    }

    fun runDemoSync(email: String, teacherName: String) {
        viewModelScope.launch {
            _isSyncing.value = true
            zoomPrefs.saveEmailAndClientId(
                email.ifBlank { "teacher@zoom.demo" },
                zoomPrefs.getState().zoomClientId,
                teacherName
            )
            zoomPrefs.setDemoMode(true, email.ifBlank { "teacher@zoom.demo" })
            val summary = syncRepo.syncDemoZoomClasses()
            _statusMessage.value = summary.message
            _isSyncing.value = false
        }
    }

    fun disconnectZoom() {
        viewModelScope.launch {
            zoomPrefs.disconnectZoom()
            _statusMessage.value = "Disconnected Zoom account"
        }
    }

    fun importZoomCsv(context: Context, uri: Uri) {
        viewModelScope.launch {
            _isSyncing.value = true
            val state = zoomPrefs.getState()
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        ZoomCsvImporter.importFromStream(
                            inputStream = stream,
                            studentDao = studentDao,
                            sessionDao = sessionDao,
                            hostEmail = state.zoomEmail
                        )
                    } ?: error("Could not open selected CSV file.")
                }
            }
            result.fold(
                onSuccess = { _statusMessage.value = it.message },
                onFailure = { _statusMessage.value = "CSV import error: ${it.message}" }
            )
            _isSyncing.value = false
        }
    }

    fun generateAndSharePdfOnWhatsApp(
        context: Context,
        student: Student,
        fromDate: String? = null,
        toDate: String? = null,
        customFeeNote: String = ""
    ) {
        viewModelScope.launch {
            val state = zoomPrefs.getState()
            val list = withContext(Dispatchers.IO) {
                if (!fromDate.isNullOrBlank() && !toDate.isNullOrBlank()) {
                    sessionDao.getForStudentInRange(student.id, fromDate, toDate)
                } else {
                    sessionDao.getForStudent(student.id)
                }
            }
            val pdfFile: File = withContext(Dispatchers.IO) {
                PdfReportGenerator.generateStudentReportPdf(
                    context = context,
                    student = student,
                    sessions = list,
                    teacherName = state.teacherName,
                    zoomEmail = state.zoomEmail,
                    customFeeNote = customFeeNote
                )
            }
            WhatsAppShareHelper.sharePdfOnWhatsApp(
                context = context,
                pdfFile = pdfFile,
                student = student,
                sessions = list,
                customFeeNote = customFeeNote
            )
            _statusMessage.value = "Generated PDF (${list.size} classes) for ${student.name}"
        }
    }

    fun sendQuickWhatsAppFeeReminder(context: Context, student: Student, customNote: String = "") {
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) { sessionDao.getForStudent(student.id) }
            val msg = WhatsAppShareHelper.buildParentMessage(student, list, customNote)
            WhatsAppShareHelper.openWhatsAppChat(context, student.parentWhatsApp, msg)
        }
    }
}
