package com.zoomclasstracker.app.data.local

import androidx.room.TypeConverter
import com.zoomclasstracker.app.data.model.FeeStatus
import com.zoomclasstracker.app.data.model.SessionSource

class Converters {
    @TypeConverter
    fun fromFeeStatus(value: FeeStatus): String = value.name

    @TypeConverter
    fun toFeeStatus(value: String): FeeStatus =
        runCatching { FeeStatus.valueOf(value) }.getOrDefault(FeeStatus.PENDING)

    @TypeConverter
    fun fromSessionSource(value: SessionSource): String = value.name

    @TypeConverter
    fun toSessionSource(value: String): SessionSource =
        runCatching { SessionSource.valueOf(value) }.getOrDefault(SessionSource.MANUAL)
}
