package com.zoomclasstracker.app

import com.zoomclasstracker.app.data.local.Converters
import com.zoomclasstracker.app.data.model.ClassSession
import com.zoomclasstracker.app.data.model.FeeStatus
import com.zoomclasstracker.app.data.model.SessionSource
import com.zoomclasstracker.app.data.model.Student
import com.zoomclasstracker.app.data.zoom.ZoomOAuthHelper
import com.zoomclasstracker.app.report.WhatsAppShareHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ZoomAndMessageTest {

    @Test
    fun pkceChallengeIsNonEmptyAndDifferentFromVerifier() {
        val verifier = ZoomOAuthHelper.generateCodeVerifier()
        val challenge = ZoomOAuthHelper.generateCodeChallenge(verifier)
        assertTrue(verifier.length >= 43)
        assertTrue(challenge.isNotBlank())
        assertTrue(verifier != challenge)
    }

    @Test
    fun parentWhatsAppMessageIncludesFeeReminderWhenPending() {
        val student = Student(
            id = 1,
            name = "Aarav Sharma",
            parentName = "Rajesh Sharma",
            parentWhatsApp = "+919876543210",
            subject = "Mathematics",
            monthlyFee = 3500.0,
            feeStatus = FeeStatus.PENDING,
            feeDueDate = "2027-01-05"
        )
        val sessions = listOf(
            ClassSession(
                id = 1,
                studentId = 1,
                studentName = "Aarav Sharma",
                classDate = "2026-12-30",
                dayOfWeek = "Wednesday",
                startTime = "04:00 PM",
                endTime = "05:00 PM",
                durationMinutes = 60,
                topic = "Algebra"
            )
        )
        val msg = WhatsAppShareHelper.buildParentMessage(student, sessions, "Kindly pay via UPI")
        assertTrue(msg.contains("Dear Rajesh Sharma,"))
        assertTrue(msg.contains("Aarav Sharma"))
        assertTrue(msg.contains("Total Classes Attended: 1"))
        assertTrue(msg.contains("₹3500"))
        assertTrue(msg.contains("2027-01-05"))
        assertTrue(msg.contains("Kindly pay via UPI"))
    }

    @Test
    fun convertersRoundTripEnums() {
        val converters = Converters()
        FeeStatus.entries.forEach { status ->
            assertEquals(status, converters.toFeeStatus(converters.fromFeeStatus(status)))
        }
        SessionSource.entries.forEach { source ->
            assertEquals(source, converters.toSessionSource(converters.fromSessionSource(source)))
        }
    }

    @Test
    fun zoomCsvImporterParsesMeetingAndStudents() {
        val sampleCsv = """
            Topic,ID,User Name,User Email,Start Time,End Time,Participants
            Class 10 Maths,81234567890,Rajeev Giri,rgiri1987@gmail.com,12/30/2026 04:00:00 PM,12/30/2026 05:00:00 PM,3

            Name (Original Name),User Email,Join Time,Leave Time,Duration (Minutes),Guest
            Rajeev Giri,rgiri1987@gmail.com,12/30/2026 03:58:00 PM,12/30/2026 05:02:00 PM,64,No
            Aarav Sharma (Aarav),aarav@example.com,12/30/2026 04:01:00 PM,12/30/2026 05:00:00 PM,59,No
            Ananya Verma,ananya@example.com,12/30/2026 04:03:00 PM,12/30/2026 04:58:00 PM,55,Yes
        """.trimIndent()

        val rows = com.zoomclasstracker.app.data.zoom.ZoomCsvImporter.parseZoomCsv(
            csvText = sampleCsv,
            hostEmail = "rgiri1987@gmail.com"
        )
        assertEquals(2, rows.size)
        assertEquals("Aarav Sharma", rows[0].name)
        assertEquals("2026-12-30", rows[0].classDate)
        assertEquals("Wednesday", rows[0].dayOfWeek)
        assertEquals(59, rows[0].durationMinutes)
        assertEquals("Class 10 Maths", rows[0].topic)
        assertEquals("Ananya Verma", rows[1].name)
        assertEquals(55, rows[1].durationMinutes)
    }

    @Test
    fun gmailEmailBodyParserExtractsStudentTopicAndDuration() {
        val body = """
            Hi Rajeev,
            Aarav Sharma has joined your Zoom meeting.
            Topic: Class 10 Trigonometry
            Meeting ID: 845 1234 5678
            Duration: 45 minutes
        """.trimIndent()
        val events = com.zoomclasstracker.app.data.zoom.GmailZoomSyncService.parseZoomEmailBody(
            subject = "Zoom Meeting Notification",
            bodyText = body,
            sentDate = java.util.Date(1767110400000L)
        )
        assertEquals(1, events.size)
        assertEquals("Aarav Sharma", events[0].studentName)
        assertEquals("Class 10 Trigonometry", events[0].topic)
        assertEquals("84512345678", events[0].meetingId)
        assertEquals(45, events[0].durationMinutes)
    }
}
