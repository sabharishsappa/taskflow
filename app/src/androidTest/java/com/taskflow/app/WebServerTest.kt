package com.taskflow.app

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.taskflow.app.web.WebServer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.net.HttpURLConnection
import java.net.URL

/** The phone-hosted web app: PIN is enforced and the API reads and changes the same data as the app. */
@RunWith(AndroidJUnit4::class)
class WebServerTest {
    private fun call(method: String, path: String, pin: String?, body: String? = null): Pair<Int, String> {
        val c = URL("http://127.0.0.1:8799$path").openConnection() as HttpURLConnection
        c.requestMethod = method
        pin?.let { c.setRequestProperty("X-Pin", it) }
        if (body != null) { c.doOutput = true; c.setRequestProperty("Content-Type", "application/json"); c.outputStream.use { it.write(body.toByteArray()) } }
        val code = c.responseCode
        val text = (if (code < 400) c.inputStream else c.errorStream)?.use { it.readBytes().decodeToString() } ?: ""
        c.disconnect()
        return code to text
    }

    @Test fun pinIsRequiredAndApiWorks() = runBlocking<Unit> {
        val app = ApplicationProvider.getApplicationContext<TaskflowApp>()
        val server = WebServer(app, app.container, 8799, "424242")
        server.start()
        try {
            val (pageCode, page) = call("GET", "/", null)
            assertEquals(200, pageCode)
            assertTrue(page.contains("Taskflow"))
            assertEquals(401, call("GET", "/api/state", null).first)
            assertEquals(401, call("GET", "/api/state", "000000").first)
            val (code, state) = call("GET", "/api/state", "424242")
            assertEquals(200, code)
            assertTrue(state.contains("\"tasks\""))
            val title = "From the browser ${System.nanoTime()}"
            assertEquals(200, call("POST", "/api/tasks", "424242", """{"title":"$title","dueDate":"2030-01-02","dueTime":"09:15","priority":"HIGH"}""").first)
            val t = app.container.repository.tasks.first().single { it.title == title }
            assertEquals(9 * 60 + 15, t.dueTime)
            assertEquals(200, call("POST", "/api/tasks/${t.id}/toggle", "424242").first)
            assertTrue(app.container.repository.tasks.first().single { it.id == t.id }.completed)
            assertEquals(200, call("DELETE", "/api/tasks/${t.id}", "424242").first)
        } finally {
            server.stop()
        }
    }
}
