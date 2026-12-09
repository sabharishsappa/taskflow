package com.example

import android.app.Application
import com.example.data.TelemetryRepository

class RamLensApplication : Application() {
    val telemetryRepository: TelemetryRepository by lazy {
        TelemetryRepository(applicationContext)
    }
}
