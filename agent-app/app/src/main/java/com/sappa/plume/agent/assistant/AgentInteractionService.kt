package com.sappa.plume.agent.assistant

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import com.sappa.plume.agent.ui.AgentActivity

/**
 * Present while this app is the phone's default digital assistant. Android keeps it bound, which is
 * what allows the wake phrase to work and the listening sheet to open over other apps.
 */
class AgentInteractionService : VoiceInteractionService() {
    override fun onReady() {
        super.onReady()
        instance = this
        WakeService.sync(this)
    }

    override fun onShutdown() {
        instance = null
        super.onShutdown()
    }

    companion object {
        private var instance: AgentInteractionService? = null

        fun isAssistant(c: Context) = isActiveService(c, ComponentName(c, AgentInteractionService::class.java))

        /** Opens the listening sheet over whatever is on screen. */
        fun wake(): Boolean {
            val s = instance ?: return false
            s.showSession(Bundle(), 0)
            return true
        }
    }
}

class AgentSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession = Session(this)

    /** Has no window of its own and never asks for the screen's contents: it only opens the sheet. */
    private class Session(context: Context) : VoiceInteractionSession(context) {
        override fun onPrepareShow(args: Bundle?, showFlags: Int) {
            super.onPrepareShow(args, showFlags)
            setUiEnabled(false)
        }

        override fun onShow(args: Bundle?, showFlags: Int) {
            super.onShow(args, showFlags)
            context.startActivity(AgentActivity.intent(context))
            hide()
        }
    }
}
