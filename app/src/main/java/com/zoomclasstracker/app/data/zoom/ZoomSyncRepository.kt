package com.zoomclasstracker.app.data.zoom

import com.zoomclasstracker.app.data.local.ClassSessionDao
import com.zoomclasstracker.app.data.local.StudentDao
import com.zoomclasstracker.app.data.model.ClassSession
import com.zoomclasstracker.app.data.model.FeeStatus
import com.zoomclasstracker.app.data.model.SessionSource
import com.zoomclasstracker.app.data.model.Student
import com.zoomclasstracker.app.data.prefs.ZoomPreferences
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

data class SyncSummary(
    val syncedSessionsCount: Int,
    val newStudentsCount: Int,
    val message: String
)

class ZoomSyncRepository(
    private val studentDao: StudentDao,
    private val sessionDao: ClassSessionDao,
    private val zoomPrefs: ZoomPreferences,
    private val apiClient: ZoomApiClient = ZoomApiClient()
) {
    private val dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)
    private val timeFormatter = DateTimeFormatter.ofPattern("hh:mm a", Locale.US)
    private val syncStampFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a", Locale.US)

    suspend fun syncFromConnectedZoom(): Result<SyncSummary> {
        var state = zoomPrefs.getState()
        if (!state.isZoomConnected) {
            return Result.failure(IllegalStateException("Zoom account is not linked yet."))
        }

        // Refresh token if expired or expiring within 2 minutes
        if (System.currentTimeMillis() > state.tokenExpiryMillis - 120_000L &&
            state.refreshToken.isNotBlank() &&
            state.zoomClientId.isNotBlank()
        ) {
            val refreshed = apiClient.refreshAccessToken(state.zoomClientId, state.refreshToken)
            if (refreshed.isSuccess) {
                val tok = refreshed.getOrThrow()
                zoomPrefs.saveTokens(tok.accessToken, tok.refreshToken, tok.expiresIn)
                state = zoomPrefs.getState()
            }
        }

        val toDate = LocalDate.now()
        val fromDate = toDate.minusDays(30)

        val meetingsResult = apiClient.fetchRecentMeetingsWithParticipants(
            accessToken = state.accessToken,
            fromDate = fromDate.format(dateFormatter),
            toDate = toDate.format(dateFormatter)
        )

        return meetingsResult.map { meetings ->
            var addedSessions = 0
            var addedStudents = 0
            val hostEmail = state.zoomEmail.lowercase(Locale.US)

            for (meeting in meetings) {
                for (participant in meeting.participants) {
                    // Skip the teacher/host themselves if email matches
                    if (participant.email.isNotBlank() &&
                        participant.email.lowercase(Locale.US) == hostEmail
                    ) {
                        continue
                    }

                    var student = studentDao.findByNameOrZoomName(participant.name)
                    if (student == null) {
                        val newId = studentDao.insert(
                            Student(
                                name = participant.name,
                                zoomDisplayName = participant.name,
                                subject = meeting.topic,
                                feeStatus = FeeStatus.PENDING
                            )
                        )
                        student = studentDao.getById(newId)
                        addedStudents++
                    }
                    if (student == null) continue

                    val alreadyLogged = sessionDao.existsByZoomMeetingAndStudent(
                        meetingId = meeting.uuid,
                        studentId = student.id
                    )
                    if (alreadyLogged) continue

                    val parsed = parseZoomJoinLeave(
                        joinIso = participant.joinTimeIso,
                        leaveIso = participant.leaveTimeIso,
                        fallbackMinutes = participant.durationMinutes
                    )

                    sessionDao.insert(
                        ClassSession(
                            studentId = student.id,
                            studentName = student.name,
                            classDate = parsed.dateStr,
                            dayOfWeek = parsed.dayOfWeek,
                            startTime = parsed.startTime,
                            endTime = parsed.endTime,
                            durationMinutes = parsed.durationMinutes,
                            topic = meeting.topic,
                            zoomMeetingId = meeting.uuid,
                            source = SessionSource.ZOOM_SYNC
                        )
                    )
                    addedSessions++
                }
            }

            zoomPrefs.updateLastSyncTime(LocalDateTime.now().format(syncStampFormatter))
            SyncSummary(
                syncedSessionsCount = addedSessions,
                newStudentsCount = addedStudents,
                message = "Synced $addedSessions new class sessions ($addedStudents new students) from Zoom."
            )
        }
    }

    suspend fun syncDemoZoomClasses(): SyncSummary {
        val today = LocalDate.now()
        val demoStudents = listOf(
            Student(
                name = "Aarav Sharma",
                zoomDisplayName = "Aarav Sharma",
                parentName = "Rajesh Sharma",
                parentWhatsApp = "+919876543210",
                subject = "Mathematics",
                monthlyFee = 3500.0,
                feeStatus = FeeStatus.PENDING,
                feeDueDate = today.plusDays(5).format(dateFormatter),
                notes = "Class 10 CBSE"
            ),
            Student(
                name = "Ananya Verma",
                zoomDisplayName = "Ananya V.",
                parentName = "Priya Verma",
                parentWhatsApp = "+919811223344",
                subject = "Science & Physics",
                monthlyFee = 4000.0,
                feeStatus = FeeStatus.PAID,
                feeDueDate = today.plusMonths(1).withDayOfMonth(5).format(dateFormatter),
                notes = "Class 9 ICSE"
            ),
            Student(
                name = "Rohan Patel",
                zoomDisplayName = "Rohan Patel",
                parentName = "Amit Patel",
                parentWhatsApp = "+919900112233",
                subject = "English & Grammar",
                monthlyFee = 3000.0,
                feeStatus = FeeStatus.PARTIAL,
                feeDueDate = today.plusDays(2).format(dateFormatter),
                notes = "Class 8 CBSE"
            )
        )

        var addedStudents = 0
        var addedSessions = 0

        for ((index, template) in demoStudents.withIndex()) {
            var existing = studentDao.findByNameOrZoomName(template.name)
            if (existing == null) {
                val id = studentDao.insert(template)
                existing = studentDao.getById(id)
                addedStudents++
            }
            val student = existing ?: continue

            val offsets = listOf(6L, 4L, 2L, 0L)
            for (dayOffset in offsets) {
                val date = today.minusDays(dayOffset)
                val meetingKey = "demo-${student.id}-${date.format(dateFormatter)}"
                if (sessionDao.existsByZoomMeetingAndStudent(meetingKey, student.id)) continue

                val startHour = 16 + index
                val startFormatted = String.format(Locale.US, "%02d:00 PM", startHour - 12)
                val endFormatted = String.format(Locale.US, "%02d:00 PM", startHour - 11)
                val dayName = date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)

                sessionDao.insert(
                    ClassSession(
                        studentId = student.id,
                        studentName = student.name,
                        classDate = date.format(dateFormatter),
                        dayOfWeek = dayName,
                        startTime = startFormatted,
                        endTime = endFormatted,
                        durationMinutes = 60,
                        topic = "${student.subject} - Live Zoom Class",
                        zoomMeetingId = meetingKey,
                        source = SessionSource.DEMO
                    )
                )
                addedSessions++
            }
        }

        zoomPrefs.updateLastSyncTime(LocalDateTime.now().format(syncStampFormatter))
        return SyncSummary(
            syncedSessionsCount = addedSessions,
            newStudentsCount = addedStudents,
            message = "Demo sync complete: $addedSessions sessions and $addedStudents students added."
        )
    }

    data class ParsedSessionTime(
        val dateStr: String,
        val dayOfWeek: String,
        val startTime: String,
        val endTime: String,
        val durationMinutes: Int
    )

    fun parseZoomJoinLeave(
        joinIso: String,
        leaveIso: String,
        fallbackMinutes: Int
    ): ParsedSessionTime {
        val zone = ZoneId.systemDefault()
        val joinZdt = runCatching { Instant.parse(joinIso).atZone(zone) }
            .getOrElse { LocalDateTime.now().atZone(zone) }
        val leaveZdt = runCatching { Instant.parse(leaveIso).atZone(zone) }
            .getOrElse { joinZdt.plusMinutes(fallbackMinutes.toLong().coerceAtLeast(1L)) }

        val duration = java.time.Duration.between(joinZdt, leaveZdt).toMinutes().toInt()
            .takeIf { it > 0 } ?: fallbackMinutes.coerceAtLeast(1)

        return ParsedSessionTime(
            dateStr = joinZdt.toLocalDate().format(dateFormatter),
            dayOfWeek = joinZdt.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH),
            startTime = joinZdt.format(timeFormatter),
            endTime = leaveZdt.format(timeFormatter),
            durationMinutes = duration
        )
    }
}
