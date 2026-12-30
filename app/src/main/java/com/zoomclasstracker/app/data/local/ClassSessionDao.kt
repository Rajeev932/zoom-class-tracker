package com.zoomclasstracker.app.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.zoomclasstracker.app.data.model.ClassSession
import kotlinx.coroutines.flow.Flow

@Dao
interface ClassSessionDao {
    @Query("SELECT * FROM class_sessions ORDER BY classDate DESC, startTime DESC")
    fun observeAll(): Flow<List<ClassSession>>

    @Query("SELECT * FROM class_sessions WHERE studentId = :studentId ORDER BY classDate DESC, startTime DESC")
    fun observeForStudent(studentId: Long): Flow<List<ClassSession>>

    @Query("SELECT * FROM class_sessions WHERE studentId = :studentId ORDER BY classDate ASC, startTime ASC")
    suspend fun getForStudent(studentId: Long): List<ClassSession>

    @Query(
        "SELECT * FROM class_sessions WHERE studentId = :studentId " +
            "AND classDate >= :fromDate AND classDate <= :toDate " +
            "ORDER BY classDate ASC, startTime ASC"
    )
    suspend fun getForStudentInRange(
        studentId: Long,
        fromDate: String,
        toDate: String
    ): List<ClassSession>

    @Query("SELECT EXISTS(SELECT 1 FROM class_sessions WHERE zoomMeetingId = :meetingId AND studentId = :studentId)")
    suspend fun existsByZoomMeetingAndStudent(meetingId: String, studentId: Long): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(session: ClassSession): Long

    @Delete
    suspend fun delete(session: ClassSession)
}
