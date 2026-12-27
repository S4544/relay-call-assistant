package com.relay.assistant

import android.app.Application
import com.relay.assistant.util.Notifications
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class RelayApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Notifications.ensureChannels(this)
    }
}
