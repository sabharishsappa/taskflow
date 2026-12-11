package com.taskflow.app.voice

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.taskflow.app.TaskflowApp
import com.taskflow.app.data.repo.TaskDraft
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Listens once and saves what was said as a new task with no date, so it lands under "Unscheduled".
 * Opened from the home-screen widget, the quick settings tile, the app shortcut, or as the phone's assist app
 * (which is what a long press of the power button opens on phones set up that way).
 * Uses the phone's own speech recogniser through an intent, so the app needs no microphone permission.
 */
class VoiceCaptureActivity : ComponentActivity() {

    private val listen = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val text = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim().orEmpty()
        if (r.resultCode == Activity.RESULT_OK && text.isNotEmpty()) save(text) else finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Say your task")
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        try {
            listen.launch(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "This phone has no voice input app", Toast.LENGTH_LONG).show()
            finish()
        }
    }

    private fun save(raw: String) {
        val title = titleFrom(raw)
        val container = (application as TaskflowApp).container
        container.appScope.launch { container.repository.create(TaskDraft(title = title)) }
        Toast.makeText(this, "Added to Unscheduled: $title", Toast.LENGTH_LONG).show()
        finish()
    }

    companion object {
        const val ACTION = "com.taskflow.app.action.VOICE_TASK"

        /** Capitalises the first letter and trims a trailing full stop the recogniser sometimes adds. */
        fun titleFrom(raw: String): String =
            raw.trim().trimEnd('.').replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }.take(200)
    }
}
