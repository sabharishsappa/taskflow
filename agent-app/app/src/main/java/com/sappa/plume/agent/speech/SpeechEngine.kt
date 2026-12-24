package com.sappa.plume.agent.speech

/** One spoken sentence to text, entirely on the phone. Callbacks arrive on the main thread. */
interface SpeechEngine {
    interface Listener {
        fun onReady() {}
        /** 0 to 1. */
        fun onLevel(level: Float) {}
        fun onPartial(text: String) {}
        /** Called once per [start], unless it was cancelled or [onError] was called. */
        fun onFinal(text: String)
        /** Like [onFinal], with every hearing of the sentence when there is more than one, the likeliest first. */
        fun onHeard(texts: List<String>) = onFinal(texts.first())
        fun onError(problem: Problem)
    }

    enum class Problem { NOTHING_HEARD, MIC_BUSY, NO_PERMISSION, LANGUAGE_MISSING, FAILED }

    val name: String
    fun start(listener: Listener)
    /** Stop recording and use what was heard so far. */
    fun finish()
    /** Stop at once and drop what was heard. */
    fun cancel()
    /** Free the memory. The engine can't be used after this. */
    fun release()
}
