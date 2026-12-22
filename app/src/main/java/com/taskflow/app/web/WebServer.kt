package com.taskflow.app.web

import android.content.Context
import com.taskflow.app.AppContainer
import com.taskflow.app.data.repo.HabitDraft
import com.taskflow.app.data.repo.SubtaskDraft
import com.taskflow.app.data.repo.TaskDraft
import com.taskflow.app.data.repo.toDraft
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.HabitLogic
import com.taskflow.app.domain.HabitSchedule
import com.taskflow.app.domain.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.time.LocalDate
import java.time.LocalTime

/**
 * A small HTTP server on the phone so a browser on the same Wi-Fi can manage tasks and habits.
 * Every API call needs the PIN shown in the app; five wrong PINs lock the API for a minute.
 * Nothing leaves the local network and nothing runs while web access is off.
 */
class WebServer(private val context: Context, private val c: AppContainer, val port: Int, val pin: String) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var socket: ServerSocket? = null
    private var failures = 0
    private var lockedUntil = 0L
    private val json = Json { ignoreUnknownKeys = true }

    fun start() {
        val s = ServerSocket(port, 16, InetAddress.getByName("0.0.0.0"))
        socket = s
        scope.launch {
            while (isActive) {
                val client = runCatching { s.accept() }.getOrNull() ?: break
                launch { runCatching { handle(client) }; runCatching { client.close() } }
            }
        }
    }

    fun stop() {
        runCatching { socket?.close() }
        scope.cancel()
    }

    private class Request(val method: String, val path: String, val headers: Map<String, String>, val body: String)

    private fun read(client: Socket): Request? {
        client.soTimeout = 15_000
        val input = BufferedInputStream(client.getInputStream())
        val head = ByteArrayOutputStream()
        var last4 = 0
        while (true) {
            val b = input.read()
            if (b < 0) return null
            head.write(b)
            last4 = (last4 shl 8) or b
            if (last4 == 0x0D0A0D0A) break
            if (head.size() > 16_384) return null
        }
        val lines = head.toString(Charsets.UTF_8.name()).split("\r\n")
        val parts = lines.first().split(" ")
        if (parts.size < 2) return null
        val headers = lines.drop(1).filter { ':' in it }.associate { it.substringBefore(':').trim().lowercase() to it.substringAfter(':').trim() }
        val len = headers["content-length"]?.toIntOrNull() ?: 0
        if (len > 1_000_000) return null
        val body = ByteArray(len)
        var read = 0
        while (read < len) { val n = input.read(body, read, len - read); if (n < 0) break; read += n }
        return Request(parts[0], parts[1].substringBefore('?'), headers, String(body, 0, read, Charsets.UTF_8))
    }

    private fun send(out: OutputStream, code: Int, type: String, body: ByteArray) {
        val status = when (code) { 200 -> "OK"; 401 -> "Unauthorized"; 404 -> "Not Found"; 429 -> "Too Many Requests"; else -> "Error" }
        val h = "HTTP/1.1 $code $status\r\nContent-Type: $type\r\nContent-Length: ${body.size}\r\nCache-Control: no-store\r\n" +
            "X-Content-Type-Options: nosniff\r\nReferrer-Policy: no-referrer\r\nConnection: close\r\n\r\n"
        out.write(h.toByteArray()); out.write(body); out.flush()
    }

    private fun sendJson(out: OutputStream, code: Int, e: JsonElement) = send(out, code, "application/json; charset=utf-8", e.toString().toByteArray())

    private fun handle(client: Socket) {
        val req = try { read(client) } catch (_: SocketTimeoutException) { null } ?: return
        val out = client.getOutputStream()
        if (req.method == "GET" && (req.path == "/" || req.path == "/index.html")) {
            val html = context.assets.open("web/index.html").use { it.readBytes() }
            send(out, 200, "text/html; charset=utf-8", html); return
        }
        if (!req.path.startsWith("/api/")) { send(out, 404, "text/plain", "Not found".toByteArray()); return }
        val now = System.currentTimeMillis()
        if (now < lockedUntil) { sendJson(out, 429, buildJsonObject { put("error", "Too many wrong PINs. Try again in a minute.") }); return }
        if (req.headers["x-pin"] != pin) {
            if (++failures >= 5) { lockedUntil = now + 60_000; failures = 0 }
            sendJson(out, 401, buildJsonObject { put("error", "Wrong PIN") }); return
        }
        failures = 0
        val result = runCatching { runBlocking { route(req) } }
        result.fold(
            { if (it == null) sendJson(out, 404, buildJsonObject { put("error", "Unknown request") }) else sendJson(out, 200, it) },
            { sendJson(out, 500, buildJsonObject { put("error", it.message ?: "Something went wrong") }) },
        )
    }

    private fun obj(body: String): JsonObject = if (body.isBlank()) JsonObject(emptyMap()) else json.parseToJsonElement(body).jsonObject
    private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content
    private fun date(s: String?): Long? = s?.takeIf { it.isNotBlank() }?.let { LocalDate.parse(it).toEpochDay() }
    private fun time(s: String?): Int? = s?.takeIf { it.isNotBlank() }?.let { LocalTime.parse(it).let { t -> t.hour * 60 + t.minute } }

    private suspend fun route(r: Request): JsonElement? {
        val seg = r.path.removePrefix("/api/").split("/").filter { it.isNotEmpty() }
        val id = seg.getOrNull(1)?.toLongOrNull()
        val repo = c.repository
        val ok = buildJsonObject { put("ok", true) }
        return when {
            r.method == "GET" && seg == listOf("state") -> state()
            r.method == "POST" && seg == listOf("settings") -> {
                obj(r.body)["showCompleted"]?.jsonPrimitive?.booleanOrNull?.let { c.settings.setShowCompleted(it) }; ok
            }
            r.method == "POST" && seg == listOf("tasks") -> {
                val b = obj(r.body)
                var d = draft(TaskDraft(title = b.str("title").orEmpty()), b)
                // A timed task gets the default reminder from Settings, as in the app.
                val lead = c.settings.current().reminderLead
                if (d.reminderAt == null && d.dueDate != null && d.dueTime != null && lead >= 0) {
                    d = d.copy(reminderAt = com.taskflow.app.domain.ReminderLead.at(d.dueDate!!, d.dueTime!!, lead))
                }
                repo.create(d); ok
            }
            r.method == "POST" && seg.size == 2 && seg[0] == "tasks" && id != null -> {
                val t = repo.tasks.first().firstOrNull { it.id == id } ?: return null
                val base = t.toDraft()
                var d = draft(base, obj(r.body))
                // A "N minutes before" reminder moves with the due time.
                val lead = com.taskflow.app.domain.ReminderLead.of(base.reminderAt, base.dueDate, base.dueTime)
                if (lead != null && d.dueDate != null && d.dueTime != null) {
                    d = d.copy(reminderAt = com.taskflow.app.domain.ReminderLead.at(d.dueDate!!, d.dueTime!!, lead))
                }
                repo.update(id, d, com.taskflow.app.domain.EditScope.THIS); ok
            }
            r.method == "POST" && seg.size == 3 && seg[0] == "tasks" && seg[2] == "toggle" && id != null -> {
                val t = repo.tasks.first().firstOrNull { it.id == id } ?: return null
                if (t.completed) repo.setStatus(id, com.taskflow.app.domain.TaskStatus.NOT_STARTED) else repo.complete(id); ok
            }
            r.method == "DELETE" && seg.size == 2 && seg[0] == "tasks" && id != null -> { repo.delete(id); ok }
            r.method == "POST" && seg.size == 3 && seg[0] == "subtasks" && seg[2] == "toggle" && id != null -> {
                repo.toggleSubtask(id, obj(r.body)["done"]?.jsonPrimitive?.booleanOrNull ?: true); ok
            }
            r.method == "POST" && seg == listOf("habits") -> { c.habits.create(habitDraft(obj(r.body))); ok }
            r.method == "POST" && seg.size == 2 && seg[0] == "habits" && id != null -> { c.habits.update(id, habitDraft(obj(r.body))); ok }
            r.method == "POST" && seg.size == 3 && seg[0] == "habits" && seg[2] == "tap" && id != null -> {
                c.habits.tap(id, date(obj(r.body).str("date")) ?: DateUtils.today()); ok
            }
            r.method == "DELETE" && seg.size == 2 && seg[0] == "habits" && id != null -> { c.habits.delete(id); ok }
            else -> null
        }
    }

    private fun draft(base: TaskDraft, b: JsonObject): TaskDraft {
        var d = base
        b.str("title")?.let { d = d.copy(title = it.trim().take(300)) }
        b.str("description")?.let { d = d.copy(description = it.take(5000)) }
        if ("dueDate" in b) d = d.copy(dueDate = date(b.str("dueDate")))
        if ("dueTime" in b) d = d.copy(dueTime = time(b.str("dueTime")))
        b.str("priority")?.let { p -> Priority.entries.firstOrNull { it.name == p }?.let { d = d.copy(priority = it) } }
        b["important"]?.jsonPrimitive?.booleanOrNull?.let { d = d.copy(important = it) }
        (b["categoryIds"] as? JsonArray)?.let { a -> d = d.copy(categoryIds = a.mapNotNull { it.jsonPrimitive.longOrNull }) }
        (b["subtasks"] as? JsonArray)?.let { a ->
            d = d.copy(subtasks = a.mapNotNull { e ->
                val o = e.jsonObject
                o.str("title")?.takeIf { it.isNotBlank() }?.let { SubtaskDraft(o["id"]?.jsonPrimitive?.longOrNull, it, o["done"]?.jsonPrimitive?.booleanOrNull ?: false) }
            })
        }
        require(d.title.isNotBlank()) { "A title is required" }
        return d
    }

    private fun habitDraft(b: JsonObject): HabitDraft {
        val name = b.str("name")?.trim().orEmpty()
        require(name.isNotBlank()) { "A name is required" }
        return HabitDraft(
            name = name.take(60), icon = b.str("icon") ?: "✅", color = b["color"]?.jsonPrimitive?.longOrNull ?: 0xFF4F5BD5,
            schedule = HabitSchedule.decode(b.str("schedule") ?: "DAILY"), target = b["target"]?.jsonPrimitive?.intOrNull ?: 1,
            reminderMinutes = time(b.str("reminder")),
        )
    }

    private suspend fun state(): JsonElement {
        val prefs = c.settings.current()
        val tasks = c.repository.tasks.first()
        val cats = c.repository.categories.first()
        val habits = c.habits.current()
        val today = DateUtils.today()
        fun d(day: Long?) = day?.let { JsonPrimitive(LocalDate.ofEpochDay(it).toString()) } ?: JsonNull
        fun t(m: Int?) = m?.let { JsonPrimitive("%02d:%02d".format(it / 60, it % 60)) } ?: JsonNull
        return buildJsonObject {
            put("today", LocalDate.ofEpochDay(today).toString())
            put("tasksEnabled", prefs.tasksEnabled); put("habitsEnabled", prefs.habitsEnabled); put("use24Hour", prefs.use24Hour)
            put("showCompleted", prefs.showCompleted)
            put("accent", "#%06X".format(prefs.accent.light and 0xFFFFFF)); put("compact", prefs.compact); put("accentDark", "#%06X".format(prefs.accent.dark and 0xFFFFFF))
            put("categories", buildJsonArray {
                cats.forEach { cat -> add(buildJsonObject { put("id", cat.id); put("name", cat.name); put("color", "#%06X".format(cat.color and 0xFFFFFF)) }) }
            })
            put("tasks", buildJsonArray {
                tasks.filter { !it.archived }.forEach { x ->
                    add(buildJsonObject {
                        put("id", x.id); put("title", x.title); put("description", x.description)
                        put("dueDate", d(x.dueDate)); put("dueTime", t(x.dueTime)); put("priority", x.priority.name)
                        put("completed", x.completed); put("important", x.important); put("repeats", x.repeats)
                        put("overdue", !x.completed && DateUtils.isOverdue(x))
                        put("categoryIds", buildJsonArray { x.categories.forEach { add(JsonPrimitive(it.id)) } })
                        put("subtasks", buildJsonArray { x.subtasks.forEach { s -> add(buildJsonObject { put("id", s.id); put("title", s.title); put("done", s.done) }) } })
                        x.completedAt?.let { put("completedAt", it) }
                    })
                }
            })
            put("habits", buildJsonArray {
                habits.forEach { h ->
                    val st = HabitLogic.stats(h, today, 30)
                    add(buildJsonObject {
                        put("id", h.id); put("name", h.name); put("icon", h.icon); put("color", "#%06X".format(h.color and 0xFFFFFF))
                        put("schedule", h.schedule.encode()); put("scheduleLabel", h.schedule.label()); put("target", h.target)
                        put("reminder", t(h.reminderMinutes)); put("archived", h.archived)
                        put("streak", st.currentStreak); put("rate30", (st.rate * 100).toInt())
                        put("openToday", HabitLogic.isOpenToday(h, today))
                        put("dueDays", buildJsonArray { (today - 6..today + 13).filter { HabitLogic.isDue(h, it) && h.schedule !is HabitSchedule.TimesPerWeek }.forEach { add(d(it)) } })
                        put("log", buildJsonObject { (today - 30..today).forEach { day -> h.countOn(day).takeIf { it > 0 }?.let { put(LocalDate.ofEpochDay(day).toString(), it) } } })
                    })
                }
            })
        }
    }

    companion object {
        /** The phone's Wi-Fi address, for the link shown in the app. */
        fun localAddress(): String? = runCatching {
            NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }
                .sortedBy { if (it.name.startsWith("wlan")) 0 else 1 }
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { it is java.net.Inet4Address && !it.isLoopbackAddress }?.hostAddress
        }.getOrNull()
    }
}
