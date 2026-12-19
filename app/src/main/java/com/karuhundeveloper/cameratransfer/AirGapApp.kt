package com.karuhundeveloper.cameratransfer

import android.app.Application
import com.karuhundeveloper.cameratransfer.core.AppState
import com.karuhundeveloper.cameratransfer.core.Prefs

class AirGapApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppState.setProfile(Prefs.loadProfile(this))
    }
}
