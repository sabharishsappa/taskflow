package com.sappa.ramlens

import android.app.Application

class RamLensApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NotificationFactory.createChannels(this)
    }
}
