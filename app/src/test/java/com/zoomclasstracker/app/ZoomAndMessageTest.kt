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
}
