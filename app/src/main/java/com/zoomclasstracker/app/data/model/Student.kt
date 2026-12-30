package com.zoomclasstracker.app.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class FeeStatus(val label: String) {
    PENDING("Fee Pending"),
    PARTIAL("Partially Paid"),
    PAID("Paid")
}

@Entity(tableName = "students")
data class Student(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val zoomDisplayName: String = name,
    val parentName: String = "",
    val parentWhatsApp: String = "",
    val subject: String = "",
    val monthlyFee: Double = 0.0,
    val feeStatus: FeeStatus = FeeStatus.PENDING,
    val feeDueDate: String = "",
    val notes: String = ""
)
