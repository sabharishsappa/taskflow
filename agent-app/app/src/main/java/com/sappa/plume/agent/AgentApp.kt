package com.sappa.plume.agent

import android.app.Application
import com.sappa.plume.agent.assistant.LiveService
import com.sappa.plume.agent.assistant.WakeService
import com.sappa.plume.agent.brain.Brain
import com.sappa.plume.agent.data.Store
import com.sappa.plume.agent.speech.TestAudio

class AgentApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        Brain.init(this)
        TestAudio.init(this)
        WakeService.createChannel(this)
        LiveService.createChannel(this)
    }

    override fun onTrimMemory(level: Int) { super.onTrimMemory(level); if (level == TRIM_MEMORY_RUNNING_CRITICAL || level >= TRIM_MEMORY_MODERATE) Brain.trim() }
}
