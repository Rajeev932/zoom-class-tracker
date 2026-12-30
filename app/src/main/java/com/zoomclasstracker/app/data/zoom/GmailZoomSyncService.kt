package com.zoomclasstracker.app.data.zoom

import com.zoomclasstracker.app.data.local.ClassSessionDao
import com.zoomclasstracker.app.data.local.StudentDao
import com.zoomclasstracker.app.data.model.ClassSession
import com.zoomclasstracker.app.data.model.FeeStatus
import com.zoomclasstracker.app.data.model.SessionSource
import com.zoomclasstracker.app.data.model.Student
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Date
import java.util.Locale
import java.util.Properties
import javax.mail.Folder
import javax.mail.Message
import javax.mail.Multipart
import javax.mail.Part
import javax.mail.Session
import javax.mail.search.ComparisonTerm
import javax.mail.search.ReceivedDateTerm

data class GmailSyncResult(
    val emailsScanned: Int,
    val sessionsAdded: Int,
    val newStudents: Int,
    val message: String
)

object GmailZoomSyncService {

    private val dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)
    private val timeFormatter = DateTimeFormatter.ofPattern("hh:mm a", Locale.US)

    data class ParsedZoomEmailEvent(
        val studentName: String,
        val topic: String,
        val meetingId: String,
        val classDate: String,
        val dayOfWeek: String,
        val startTime: String,
        val endTime: String,
        val durationMinutes: Int
    )

    suspend fun syncFromGmailImap(
        email: String,
        appPassword: String,
        studentDao: StudentDao,
        sessionDao: ClassSessionDao
    ): Result<GmailSyncResult> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanEmail = email.trim()
            val cleanPass = appPassword.replace(" ", "").trim()
            require(cleanEmail.isNotBlank() && cleanPass.isNotBlank()) {
                "Enter your Gmail address and 16-digit Google App Password."
            }

            val props = Properties().apply {
                put("mail.store.protocol", "imaps")
                put("mail.imaps.host", "imap.gmail.com")
                put("mail.imaps.port", "993")
                put("mail.imaps.ssl.enable", "true")
                put("mail.imaps.connectiontimeout", "15000")
                put("mail.imaps.timeout", "20000")
            }

            val session = Session.getInstance(props)
            val store = session.getStore("imaps")
            store.connect("imap.gmail.com", cleanEmail, cleanPass)

            var scanned = 0
            var addedSessions = 0
            var addedStudents = 0

            try {
                val inbox = store.getFolder("INBOX")
                inbox.open(Folder.READ_ONLY)

                val thirtyDaysAgo = Date(System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000)
                val recentMessages = inbox.search(ReceivedDateTerm(ComparisonTerm.GE, thirtyDaysAgo))

                // Scan newest first, cap at 100 recent emails for speed
                val toScan = recentMessages.reversed().take(100)
                for (msg in toScan) {
                    val subject = msg.subject.orEmpty()
                    val fromStr = msg.from?.joinToString(",") { it.toString() }.orEmpty()
                    val isZoomRelated = subject.contains("zoom", ignoreCase = true) ||
                        fromStr.contains("zoom", ignoreCase = true) ||
                        subject.contains("meeting", ignoreCase = true) ||
                        subject.contains("participant", ignoreCase = true)
                    if (!isZoomRelated) continue

                    scanned++
                    val sentDate = msg.sentDate ?: msg.receivedDate ?: Date()
                    val extracted = extractTextAndCsvParts(msg)

                    // 1) Import any CSV attachments directly
                    for (csvBytes in extracted.csvAttachments) {
                        val res = ZoomCsvImporter.importFromStream(
                            inputStream = ByteArrayInputStream(csvBytes),
                            studentDao = studentDao,
                            sessionDao = sessionDao,
                            hostEmail = cleanEmail
                        )
                        addedSessions += res.importedSessions
                        addedStudents += res.newStudents
                    }

                    // 2) Parse Zoom email body notifications (e.g., "<Name> has joined your meeting")
                    val bodyText = extracted.plainText
                    if (bodyText.isNotBlank()) {
                        val parsedEvents = parseZoomEmailBody(subject, bodyText, sentDate)
                        for (ev in parsedEvents) {
                            val outcome = saveParsedEvent(ev, studentDao, sessionDao)
                            if (outcome.first) addedStudents++
                            if (outcome.second) addedSessions++
                        }
                    }
                }

                inbox.close(false)
            } finally {
                store.close()
            }

            GmailSyncResult(
                emailsScanned = scanned,
                sessionsAdded = addedSessions,
                newStudents = addedStudents,
                message = "Gmail sync checked $scanned Zoom emails: added $addedSessions classes ($addedStudents new students)."
            )
        }
    }

    suspend fun importSharedEmailText(
        text: String,
        studentDao: StudentDao,
        sessionDao: ClassSessionDao,
        hostEmail: String
    ): GmailSyncResult {
        // Check if shared text is actually CSV content
        val csvRows = ZoomCsvImporter.parseZoomCsv(text, hostEmail)
        if (csvRows.isNotEmpty()) {
            val res = ZoomCsvImporter.importFromStream(
                inputStream = ByteArrayInputStream(text.toByteArray(Charsets.UTF_8)),
                studentDao = studentDao,
                sessionDao = sessionDao,
                hostEmail = hostEmail
            )
            return GmailSyncResult(
                emailsScanned = 1,
                sessionsAdded = res.importedSessions,
                newStudents = res.newStudents,
                message = res.message
            )
        }

        val events = parseZoomEmailBody("Shared Zoom Email", text, Date())
        var addedStudents = 0
        var addedSessions = 0
        for (ev in events) {
            val outcome = saveParsedEvent(ev, studentDao, sessionDao)
            if (outcome.first) addedStudents++
            if (outcome.second) addedSessions++
        }
        return GmailSyncResult(
            emailsScanned = 1,
            sessionsAdded = addedSessions,
            newStudents = addedStudents,
            message = if (addedSessions > 0) {
                "Imported $addedSessions classes ($addedStudents new students) from shared email."
            } else {
                "No new Zoom student attendance found in shared text."
            }
        )
    }

    private suspend fun saveParsedEvent(
        ev: ParsedZoomEmailEvent,
        studentDao: StudentDao,
        sessionDao: ClassSessionDao
    ): Pair<Boolean, Boolean> {
        var createdStudent = false
        var student = studentDao.findByNameOrZoomName(ev.studentName)
        if (student == null) {
            val id = studentDao.insert(
                Student(
                    name = ev.studentName,
                    zoomDisplayName = ev.studentName,
                    subject = ev.topic,
                    feeStatus = FeeStatus.PENDING
                )
            )
            student = studentDao.getById(id)
            createdStudent = true
        }
        if (student == null) return createdStudent to false

        val dedupKey = "gmail-${ev.meetingId}-${ev.classDate}-${ev.startTime}"
        if (sessionDao.existsByZoomMeetingAndStudent(dedupKey, student.id)) {
            return createdStudent to false
        }

        sessionDao.insert(
            ClassSession(
                studentId = student.id,
                studentName = student.name,
                classDate = ev.classDate,
                dayOfWeek = ev.dayOfWeek,
                startTime = ev.startTime,
                endTime = ev.endTime,
                durationMinutes = ev.durationMinutes,
                topic = ev.topic,
                zoomMeetingId = dedupKey,
                source = SessionSource.ZOOM_SYNC
            )
        )
        return createdStudent to true
    }

    fun parseZoomEmailBody(
        subject: String,
        bodyText: String,
        sentDate: Date
    ): List<ParsedZoomEmailEvent> {
        val zdt = Instant.ofEpochMilli(sentDate.time).atZone(ZoneId.systemDefault())
        val dateStr = zdt.toLocalDate().format(dateFormatter)
        val dayName = zdt.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
        val startStr = zdt.format(timeFormatter)

        val topicRegex = Regex("""Topic\s*:\s*(.+)""", RegexOption.IGNORE_CASE)
        val meetingIdRegex = Regex("""Meeting ID\s*:\s*([\d\s-]+)""", RegexOption.IGNORE_CASE)
        val durationRegex = Regex("""Duration\s*:\s*(\d+)\s*(?:min|minute|minutes)?""", RegexOption.IGNORE_CASE)

        val topic = topicRegex.find(bodyText)?.groupValues?.get(1)?.trim()?.take(60)
            ?: subject.ifBlank { "Zoom Class" }
        val meetingId = meetingIdRegex.find(bodyText)?.groupValues?.get(1)
            ?.replace(Regex("\\s+"), "")
            ?.trim()
            ?: "email-${dateStr}"
        val duration = durationRegex.find(bodyText)?.groupValues?.get(1)?.toIntOrNull()
            ?.coerceAtLeast(1) ?: 60
        val endStr = zdt.plusMinutes(duration.toLong()).format(timeFormatter)

        val events = mutableListOf<ParsedZoomEmailEvent>()

        // Pattern 1: "<Name> has joined your meeting" or "<Name> joined your Zoom meeting"
        val joinedPattern = Regex(
            """([A-Za-z][A-Za-z0-9 ._-]{1,50}?)\s+(?:has\s+)?joined\s+(?:your|the)\s+(?:Zoom\s+)?meeting""",
            RegexOption.IGNORE_CASE
        )
        for (match in joinedPattern.findAll(bodyText)) {
            val name = match.groupValues[1].trim()
            if (name.isNotBlank() && events.none { it.studentName.equals(name, ignoreCase = true) }) {
                events.add(
                    ParsedZoomEmailEvent(
                        studentName = name,
                        topic = topic,
                        meetingId = meetingId,
                        classDate = dateStr,
                        dayOfWeek = dayName,
                        startTime = startStr,
                        endTime = endStr,
                        durationMinutes = duration
                    )
                )
            }
        }

        // Pattern 2: "Student: <Name>" or "Participant: <Name>"
        val participantPattern = Regex(
            """(?:Student|Participant|Attendee)\s*:\s*([A-Za-z][A-Za-z0-9 ._-]{1,50})""",
            RegexOption.IGNORE_CASE
        )
        for (match in participantPattern.findAll(bodyText)) {
            val name = match.groupValues[1].trim()
            if (name.isNotBlank() && events.none { it.studentName.equals(name, ignoreCase = true) }) {
                events.add(
                    ParsedZoomEmailEvent(
                        studentName = name,
                        topic = topic,
                        meetingId = meetingId,
                        classDate = dateStr,
                        dayOfWeek = dayName,
                        startTime = startStr,
                        endTime = endStr,
                        durationMinutes = duration
                    )
                )
            }
        }

        return events
    }

    private data class ExtractedEmailContent(
        val plainText: String,
        val csvAttachments: List<ByteArray>
    )

    private fun extractTextAndCsvParts(message: Message): ExtractedEmailContent {
        val textBuilder = StringBuilder()
        val csvList = mutableListOf<ByteArray>()

        fun processPart(part: Part) {
            val fileName = part.fileName.orEmpty()
            val disposition = part.disposition.orEmpty()
            if ((disposition.equals(Part.ATTACHMENT, ignoreCase = true) || fileName.isNotBlank()) &&
                fileName.endsWith(".csv", ignoreCase = true)
            ) {
                part.inputStream.use { csvList.add(it.readBytes()) }
                return
            }

            when {
                part.isMimeType("text/plain") -> {
                    val content = part.content?.toString().orEmpty()
                    if (content.isNotBlank()) textBuilder.appendLine(content)
                }
                part.isMimeType("text/html") && textBuilder.isEmpty() -> {
                    val html = part.content?.toString().orEmpty()
                    val stripped = html.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ")
                    textBuilder.appendLine(stripped)
                }
                part.isMimeType("multipart/*") -> {
                    val mp = part.content as? Multipart ?: return
                    for (i in 0 until mp.count) {
                        processPart(mp.getBodyPart(i))
                    }
                }
            }
        }

        processPart(message)
        return ExtractedEmailContent(textBuilder.toString(), csvList)
    }
}
