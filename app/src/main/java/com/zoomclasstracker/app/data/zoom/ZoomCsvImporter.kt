package com.zoomclasstracker.app.data.zoom

import com.zoomclasstracker.app.data.local.ClassSessionDao
import com.zoomclasstracker.app.data.local.StudentDao
import com.zoomclasstracker.app.data.model.ClassSession
import com.zoomclasstracker.app.data.model.FeeStatus
import com.zoomclasstracker.app.data.model.SessionSource
import com.zoomclasstracker.app.data.model.Student
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

data class CsvImportResult(
    val importedSessions: Int,
    val newStudents: Int,
    val skippedRows: Int,
    val message: String
)

object ZoomCsvImporter {

    private val outDateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)
    private val outTimeFormatter = DateTimeFormatter.ofPattern("hh:mm a", Locale.US)

    private val zoomDateTimePatterns = listOf(
        DateTimeFormatter.ofPattern("MM/dd/yyyy hh:mm:ss a", Locale.US),
        DateTimeFormatter.ofPattern("MM/dd/yyyy h:mm:ss a", Locale.US),
        DateTimeFormatter.ofPattern("dd/MM/yyyy hh:mm:ss a", Locale.US),
        DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss", Locale.US),
        DateTimeFormatter.ofPattern("MM/dd/yyyy HH:mm:ss", Locale.US),
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.US),
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US),
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
    )

    data class ParsedCsvRow(
        val name: String,
        val email: String,
        val classDate: String,
        val dayOfWeek: String,
        val startTime: String,
        val endTime: String,
        val durationMinutes: Int,
        val topic: String,
        val meetingId: String
    )

    fun parseZoomCsv(
        csvText: String,
        hostEmail: String = ""
    ): List<ParsedCsvRow> {
        val lines = csvText.lines().filter { it.isNotBlank() }
        if (lines.isEmpty()) return emptyList()

        var meetingTopic = "Zoom Class"
        var meetingId = ""
        var headerIndex = -1
        var headers = emptyList<String>()

        for (i in lines.indices) {
            val cols = parseCsvLine(lines[i])
            val lowerCols = cols.map { it.lowercase(Locale.US).trim() }

            // Check for Zoom's meeting metadata header row (Topic, Meeting ID, etc.)
            if (lowerCols.contains("topic") && (lowerCols.contains("id") || lowerCols.contains("meeting id"))) {
                if (i + 1 < lines.size) {
                    val metaValues = parseCsvLine(lines[i + 1])
                    val topicIdx = lowerCols.indexOf("topic")
                    val idIdx = lowerCols.indexOfFirst { it == "id" || it == "meeting id" }
                    if (topicIdx in metaValues.indices && metaValues[topicIdx].isNotBlank()) {
                        meetingTopic = metaValues[topicIdx].trim()
                    }
                    if (idIdx in metaValues.indices && metaValues[idIdx].isNotBlank()) {
                        meetingId = metaValues[idIdx].trim()
                    }
                }
            }

            // Detect participant table header
            if (lowerCols.any { it.contains("name") } &&
                (lowerCols.any { it.contains("join time") } || lowerCols.any { it.contains("duration") })
            ) {
                headerIndex = i
                headers = lowerCols
                break
            }
        }

        if (headerIndex == -1 || headerIndex + 1 >= lines.size) {
            return emptyList()
        }

        val nameIdx = headers.indexOfFirst { it.contains("name") }
        val emailIdx = headers.indexOfFirst { it.contains("email") }
        val joinIdx = headers.indexOfFirst { it.contains("join time") }
        val leaveIdx = headers.indexOfFirst { it.contains("leave time") }
        val durationIdx = headers.indexOfFirst { it.contains("duration") }
        val topicIdx = headers.indexOfFirst { it == "topic" }

        val normalizedHostEmail = hostEmail.trim().lowercase(Locale.US)
        val rows = mutableListOf<ParsedCsvRow>()

        for (i in (headerIndex + 1) until lines.size) {
            val cols = parseCsvLine(lines[i])
            if (cols.isEmpty()) continue

            val rawName = cols.getOrNull(nameIdx)?.trim().orEmpty()
            if (rawName.isBlank()) continue
            // Clean Zoom's "(Original Name)" suffix if any or keep clean name
            val cleanName = rawName.replace(Regex("\\s*\\([^)]*\\)$"), "").ifBlank { rawName }

            val email = cols.getOrNull(emailIdx)?.trim().orEmpty()
            if (normalizedHostEmail.isNotBlank() && email.lowercase(Locale.US) == normalizedHostEmail) {
                continue
            }

            val joinStr = cols.getOrNull(joinIdx)?.trim().orEmpty()
            val leaveStr = cols.getOrNull(leaveIdx)?.trim().orEmpty()
            val durationVal = cols.getOrNull(durationIdx)?.trim()?.filter { it.isDigit() }?.toIntOrNull() ?: 0

            val joinDt = parseDateTime(joinStr) ?: LocalDateTime.now()
            val leaveDt = parseDateTime(leaveStr) ?: joinDt.plusMinutes(durationVal.toLong().coerceAtLeast(1L))
            val computedMinutes = durationVal.takeIf { it > 0 }
                ?: java.time.Duration.between(joinDt, leaveDt).toMinutes().toInt().coerceAtLeast(1)

            val rowTopic = cols.getOrNull(topicIdx)?.trim()?.takeIf { it.isNotBlank() } ?: meetingTopic
            val dateStr = joinDt.toLocalDate().format(outDateFormatter)
            val dayName = joinDt.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)

            rows.add(
                ParsedCsvRow(
                    name = cleanName,
                    email = email,
                    classDate = dateStr,
                    dayOfWeek = dayName,
                    startTime = joinDt.format(outTimeFormatter),
                    endTime = leaveDt.format(outTimeFormatter),
                    durationMinutes = computedMinutes,
                    topic = rowTopic,
                    meetingId = meetingId.ifBlank { "csv-$dateStr-$rowTopic" }
                )
            )
        }

        return rows
    }

    suspend fun importFromStream(
        inputStream: InputStream,
        studentDao: StudentDao,
        sessionDao: ClassSessionDao,
        hostEmail: String
    ): CsvImportResult {
        val csvText = BufferedReader(InputStreamReader(inputStream)).use { it.readText() }
        val parsedRows = parseZoomCsv(csvText, hostEmail)
        if (parsedRows.isEmpty()) {
            return CsvImportResult(
                importedSessions = 0,
                newStudents = 0,
                skippedRows = 0,
                message = "No Zoom participant rows found in this CSV. Export 'Participants' CSV from zoom.us."
            )
        }

        var imported = 0
        var newStudents = 0
        var skipped = 0

        for (row in parsedRows) {
            var student = studentDao.findByNameOrZoomName(row.name)
            if (student == null) {
                val newId = studentDao.insert(
                    Student(
                        name = row.name,
                        zoomDisplayName = row.name,
                        subject = row.topic,
                        feeStatus = FeeStatus.PENDING
                    )
                )
                student = studentDao.getById(newId)
                newStudents++
            }
            if (student == null) {
                skipped++
                continue
            }

            val dedupKey = "${row.meetingId}-${row.classDate}-${row.startTime}"
            if (sessionDao.existsByZoomMeetingAndStudent(dedupKey, student.id)) {
                skipped++
                continue
            }

            sessionDao.insert(
                ClassSession(
                    studentId = student.id,
                    studentName = student.name,
                    classDate = row.classDate,
                    dayOfWeek = row.dayOfWeek,
                    startTime = row.startTime,
                    endTime = row.endTime,
                    durationMinutes = row.durationMinutes,
                    topic = row.topic,
                    zoomMeetingId = dedupKey,
                    source = SessionSource.ZOOM_SYNC
                )
            )
            imported++
        }

        return CsvImportResult(
            importedSessions = imported,
            newStudents = newStudents,
            skippedRows = skipped,
            message = "Imported $imported classes ($newStudents new students). Skipped $skipped duplicates."
        )
    }

    private fun parseDateTime(raw: String): LocalDateTime? {
        if (raw.isBlank()) return null
        val cleaned = raw.trim()
        for (fmt in zoomDateTimePatterns) {
            val parsed = runCatching { LocalDateTime.parse(cleaned, fmt) }.getOrNull()
            if (parsed != null) return parsed
        }
        val dateOnly = runCatching { LocalDate.parse(cleaned, outDateFormatter) }.getOrNull()
        return dateOnly?.atTime(16, 0)
    }

    fun parseCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    result.add(current.toString().trim())
                    current.clear()
                }
                else -> current.append(ch)
            }
        }
        result.add(current.toString().trim())
        return result
    }
}
