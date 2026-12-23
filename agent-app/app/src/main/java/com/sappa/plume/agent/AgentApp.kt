package com.sappa.plume.agent

import android.app.Application
import com.sappa.plume.agent.assistant.WakeService
import com.sappa.plume.agent.data.Store

class AgentApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        WakeService.createChannel(this)
    }
}
