package com.zoomclasstracker.app.report

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.FileProvider
import com.zoomclasstracker.app.data.model.ClassSession
import com.zoomclasstracker.app.data.model.FeeStatus
import com.zoomclasstracker.app.data.model.Student
import java.io.File

object WhatsAppShareHelper {

    fun buildParentMessage(
        student: Student,
        sessions: List<ClassSession>,
        customFeeNote: String = ""
    ): String {
        val parentGreeting = if (student.parentName.isNotBlank()) {
            "Dear ${student.parentName},"
        } else {
            "Dear Parent,"
        }
        val feeLine = when (student.feeStatus) {
            FeeStatus.PAID -> "Fee Status: Paid"
            FeeStatus.PARTIAL -> "Fee Status: Partially Paid (Due: ${student.feeDueDate.ifBlank { "Please check" }})"
            FeeStatus.PENDING -> buildString {
                append("Fee Reminder: ")
                if (student.monthlyFee > 0) append("₹${student.monthlyFee.toInt()} ")
                append("is pending")
                if (student.feeDueDate.isNotBlank()) append(" (Due by ${student.feeDueDate})")
                append(".")
            }
        }
        return buildString {
            appendLine(parentGreeting)
            appendLine()
            appendLine("Please find attached the Zoom class attendance report (PDF) for *${student.name}*.")
            appendLine("• Total Classes Attended: ${sessions.size}")
            if (student.subject.isNotBlank()) {
                appendLine("• Subject: ${student.subject}")
            }
            appendLine("• $feeLine")
            if (customFeeNote.isNotBlank()) {
                appendLine("• Note: $customFeeNote")
            }
            appendLine()
            append("Thank you!")
        }
    }

    fun sharePdfOnWhatsApp(
        context: Context,
        pdfFile: File,
        student: Student,
        sessions: List<ClassSession>,
        customFeeNote: String = ""
    ) {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pdfFile
        )
        val message = buildParentMessage(student, sessions, customFeeNote)

        val whatsappPackage = findInstalledWhatsAppPackage(context)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, message)
            putExtra(Intent.EXTRA_SUBJECT, "${student.name} - Attendance & Fee Report")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (whatsappPackage != null) {
                setPackage(whatsappPackage)
            }
        }

        val finalIntent = if (whatsappPackage != null) {
            sendIntent
        } else {
            Intent.createChooser(sendIntent, "Share PDF Report via WhatsApp")
        }
        finalIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(finalIntent)
    }

    fun openWhatsAppChat(context: Context, phone: String, message: String) {
        val digits = phone.filter { it.isDigit() }
        val encoded = Uri.encode(message)
        val uri = if (digits.isNotBlank()) {
            Uri.parse("https://wa.me/$digits?text=$encoded")
        } else {
            Uri.parse("https://wa.me/?text=$encoded")
        }
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private fun findInstalledWhatsAppPackage(context: Context): String? {
        val pm = context.packageManager
        val candidates = listOf("com.whatsapp", "com.whatsapp.w4b")
        for (pkg in candidates) {
            val installed = runCatching {
                pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
            }.isSuccess
            if (installed) return pkg
        }
        return null
    }
}
