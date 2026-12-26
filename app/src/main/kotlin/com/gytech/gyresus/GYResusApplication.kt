package com.gytech.gyresus

import android.app.Application
import com.gytech.gyresus.audio.ResusRuntime

class GYResusApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Construct the application-scoped graph before any Activity/Service uses it.
        ResusRuntime.get(this)
    }
}

