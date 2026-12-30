package com.zoomclasstracker.app.data.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class SessionSource(val label: String) {
    ZOOM_SYNC("Zoom Sync"),
    MANUAL("Manual Entry"),
    DEMO("Demo Sync")
}

@Entity(
    tableName = "class_sessions",
    foreignKeys = [
        ForeignKey(
            entity = Student::class,
            parentColumns = ["id"],
            childColumns = ["studentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("studentId"), Index("zoomMeetingId")]
)
data class ClassSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val studentId: Long,
    val studentName: String,
    val classDate: String,      // yyyy-MM-dd
    val dayOfWeek: String,      // e.g., Monday
    val startTime: String,      // e.g., 04:00 PM
    val endTime: String,        // e.g., 05:00 PM
    val durationMinutes: Int,
    val topic: String = "",
    val zoomMeetingId: String = "",
    val source: SessionSource = SessionSource.MANUAL,
    val createdAt: Long = System.currentTimeMillis()
)
