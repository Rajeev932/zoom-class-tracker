package com.zoomclasstracker.app.report

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.zoomclasstracker.app.data.model.ClassSession
import com.zoomclasstracker.app.data.model.FeeStatus
import com.zoomclasstracker.app.data.model.Student
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object PdfReportGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 36f

    fun generateStudentReportPdf(
        context: Context,
        student: Student,
        sessions: List<ClassSession>,
        teacherName: String,
        zoomEmail: String,
        customFeeNote: String = ""
    ): File {
        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val safeName = student.name.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.US))
        val outFile = File(reportsDir, "${safeName}_Report_${timestamp}.pdf")

        val document = PdfDocument()
        val generatedAt = LocalDateTime.now()
            .format(DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a", Locale.US))

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#DCE8FF")
            textSize = 10.5f
        }
        val sectionTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E3A8A")
            textSize = 12.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 10f
        }
        val tableHeaderTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val rowTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 9f
        }
        val headerBgPaint = Paint().apply { color = Color.parseColor("#1D4ED8") }
        val cardBgPaint = Paint().apply { color = Color.parseColor("#F8FAFC") }
        val cardBorderPaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val tableHeaderBgPaint = Paint().apply { color = Color.parseColor("#1E293B") }
        val altRowBgPaint = Paint().apply { color = Color.parseColor("#F1F5F9") }
        val dividerPaint = Paint().apply {
            color = Color.parseColor("#E2E8F0")
            strokeWidth = 0.8f
        }

        var pageNumber = 1
        var page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
        var canvas = page.canvas
        var y = 0f

        // Header Banner
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 84f, headerBgPaint)
        canvas.drawText("Student Attendance & Fee Report", MARGIN, 36f, titlePaint)
        val teacherLine = buildString {
            if (teacherName.isNotBlank()) append("Teacher: $teacherName  |  ")
            if (zoomEmail.isNotBlank()) append("Zoom: $zoomEmail  |  ")
            append("Generated: $generatedAt")
        }
        canvas.drawText(teacherLine, MARGIN, 60f, subtitlePaint)
        y = 102f

        // Student & Fee Summary Card
        val cardRect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 112f)
        canvas.drawRoundRect(cardRect, 8f, 8f, cardBgPaint)
        canvas.drawRoundRect(cardRect, 8f, 8f, cardBorderPaint)

        val col1X = MARGIN + 14f
        val col2X = PAGE_WIDTH / 2f + 10f
        var cy = y + 20f

        canvas.drawText("STUDENT DETAILS", col1X, cy, sectionTitlePaint)
        canvas.drawText("FEE & SUMMARY", col2X, cy, sectionTitlePaint)
        cy += 18f

        canvas.drawText("Name: ", col1X, cy, labelPaint)
        canvas.drawText(student.name, col1X + 42f, cy, valuePaint)
        canvas.drawText("Fee Status: ", col2X, cy, labelPaint)
        val feeColorPaint = Paint(valuePaint).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            color = when (student.feeStatus) {
                FeeStatus.PAID -> Color.parseColor("#15803D")
                FeeStatus.PARTIAL -> Color.parseColor("#B45309")
                FeeStatus.PENDING -> Color.parseColor("#B91C1C")
            }
        }
        canvas.drawText(student.feeStatus.label, col2X + 62f, cy, feeColorPaint)
        cy += 16f

        canvas.drawText("Subject: ", col1X, cy, labelPaint)
        canvas.drawText(student.subject.ifBlank { "-" }, col1X + 50f, cy, valuePaint)
        canvas.drawText("Monthly Fee: ", col2X, cy, labelPaint)
        val feeAmount = if (student.monthlyFee > 0) "₹${student.monthlyFee.toInt()}" else "Not set"
        canvas.drawText(feeAmount, col2X + 70f, cy, valuePaint)
        cy += 16f

        canvas.drawText("Parent: ", col1X, cy, labelPaint)
        canvas.drawText(student.parentName.ifBlank { "-" }, col1X + 45f, cy, valuePaint)
        canvas.drawText("Due Date: ", col2X, cy, labelPaint)
        canvas.drawText(student.feeDueDate.ifBlank { "-" }, col2X + 55f, cy, valuePaint)
        cy += 16f

        val totalMinutes = sessions.sumOf { it.durationMinutes }
        val totalHours = totalMinutes / 60
        val remMins = totalMinutes % 60
        canvas.drawText("WhatsApp: ", col1X, cy, labelPaint)
        canvas.drawText(student.parentWhatsApp.ifBlank { "-" }, col1X + 60f, cy, valuePaint)
        canvas.drawText("Total Classes: ", col2X, cy, labelPaint)
        canvas.drawText("${sessions.size} (${totalHours}h ${remMins}m)", col2X + 74f, cy, valuePaint)

        y += 128f

        if (customFeeNote.isNotBlank()) {
            val noteRect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + 32f)
            val noteBg = Paint().apply { color = Color.parseColor("#FEF3C7") }
            canvas.drawRoundRect(noteRect, 6f, 6f, noteBg)
            canvas.drawText("Note: $customFeeNote", MARGIN + 10f, y + 20f, valuePaint)
            y += 44f
        }

        canvas.drawText("ATTENDANCE LOG (${sessions.size} Sessions)", MARGIN, y, sectionTitlePaint)
        y += 10f

        fun drawTableHeader(c: Canvas, topY: Float): Float {
            c.drawRect(MARGIN, topY, PAGE_WIDTH - MARGIN, topY + 24f, tableHeaderBgPaint)
            val textY = topY + 16f
            c.drawText("#", MARGIN + 8f, textY, tableHeaderTextPaint)
            c.drawText("Date", MARGIN + 30f, textY, tableHeaderTextPaint)
            c.drawText("Day", MARGIN + 108f, textY, tableHeaderTextPaint)
            c.drawText("Time", MARGIN + 185f, textY, tableHeaderTextPaint)
            c.drawText("Duration", MARGIN + 310f, textY, tableHeaderTextPaint)
            c.drawText("Topic", MARGIN + 372f, textY, tableHeaderTextPaint)
            return topY + 24f
        }

        y = drawTableHeader(canvas, y)

        if (sessions.isEmpty()) {
            canvas.drawText("No class sessions recorded yet.", MARGIN + 10f, y + 22f, valuePaint)
        } else {
            sessions.forEachIndexed { idx, session ->
                if (y > PAGE_HEIGHT - 60f) {
                    document.finishPage(page)
                    pageNumber++
                    page = document.startPage(
                        PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
                    )
                    canvas = page.canvas
                    y = 36f
                    y = drawTableHeader(canvas, y)
                }

                val rowHeight = 22f
                if (idx % 2 == 1) {
                    canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + rowHeight, altRowBgPaint)
                }
                val textY = y + 15f
                canvas.drawText("${idx + 1}", MARGIN + 8f, textY, rowTextPaint)
                canvas.drawText(session.classDate, MARGIN + 30f, textY, rowTextPaint)
                canvas.drawText(session.dayOfWeek.take(9), MARGIN + 108f, textY, rowTextPaint)
                canvas.drawText("${session.startTime} - ${session.endTime}", MARGIN + 185f, textY, rowTextPaint)
                canvas.drawText("${session.durationMinutes} min", MARGIN + 310f, textY, rowTextPaint)
                val topicTrimmed = session.topic.ifBlank { session.source.label }.take(26)
                canvas.drawText(topicTrimmed, MARGIN + 372f, textY, rowTextPaint)

                y += rowHeight
                canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, dividerPaint)
            }
        }

        document.finishPage(page)

        FileOutputStream(outFile).use { fos ->
            document.writeTo(fos)
        }
        document.close()
        return outFile
    }
}
