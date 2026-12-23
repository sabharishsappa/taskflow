package com.sappa.plume.agent

import android.app.Application
import com.sappa.plume.agent.assistant.WakeService
import com.sappa.plume.agent.data.Store
import com.sappa.plume.agent.speech.TestAudio

class AgentApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        TestAudio.init(this)
        WakeService.createChannel(this)
    }
}
