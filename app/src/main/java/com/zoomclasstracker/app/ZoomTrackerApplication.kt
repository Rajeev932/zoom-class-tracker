package com.zoomclasstracker.app

import android.app.Application
import com.zoomclasstracker.app.data.local.AppDatabase
import com.zoomclasstracker.app.data.prefs.ZoomPreferences
import com.zoomclasstracker.app.data.zoom.ZoomSyncRepository

class ZoomTrackerApplication : Application() {
    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val zoomPreferences: ZoomPreferences by lazy { ZoomPreferences(this) }
    val zoomSyncRepository: ZoomSyncRepository by lazy {
        ZoomSyncRepository(
            studentDao = database.studentDao(),
            sessionDao = database.classSessionDao(),
            zoomPrefs = zoomPreferences
        )
    }
}
