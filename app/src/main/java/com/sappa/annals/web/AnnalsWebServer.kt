package com.sappa.annals.web

import androidx.sqlite.db.SimpleSQLiteQuery
import com.sappa.annals.AnnalsApp
import com.sappa.annals.core.query.EntryFilter
import com.sappa.annals.core.query.EntryQuery
import com.sappa.annals.data.db.EntryEntity
import com.sappa.annals.data.files.AttachmentStore
import com.sappa.annals.data.repo.JournalRepository
import fi.iki.elonen.NanoHTTPD
import fi.iki.elonen.NanoHTTPD.IHTTPSession
import fi.iki.elonen.NanoHTTPD.Method
import fi.iki.elonen.NanoHTTPD.Response
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.util.UUID

/** HTTPS server for local Wi-Fi web access. All routes except the login page need a paired session. */
class AnnalsWebServer(private val app: AnnalsApp, port: Int) : NanoHTTPD(port) {
    private val c get() = app.container
    private val repo: JournalRepository get() = c.repo

    override fun serve(session: IHTTPSession): Response {
        val ip = session.remoteIpAddress ?: ""
        if (!WebAccess.isAllowedClient(ip)) return secure(text(Response.Status.FORBIDDEN, "Only devices on the same Wi-Fi can connect."))
        WebAccess.touch()
        val uri = session.uri.trimEnd('/').ifEmpty { "/" }
        return secure(
            try {
                route(session, uri, ip)
            } catch (e: HttpError) {
                json(e.status, JSONObject().put("error", e.message))
            } catch (t: Throwable) {
                json(Response.Status.INTERNAL_ERROR, JSONObject().put("error", t.message ?: "Server error"))
            },
        )
    }

    private class HttpError(val status: Response.Status, message: String) : Exception(message)

    private fun route(s: IHTTPSession, uri: String, ip: String): Response {
        // Static single-page app.
        if (s.method == Method.GET && !uri.startsWith("/api/")) {
            val name = when (uri) { "/", "/index.html" -> "index.html"; "/app.js" -> "app.js"; "/notes.js" -> "notes.js"; "/vault.js" -> "vault.js"; "/app.css" -> "app.css"; "/icon.svg" -> "icon.svg"; "/fonts/lora.ttf" -> "lora.ttf"; "/fonts/inter.ttf" -> "inter.ttf"; "/fonts/inter600.ttf" -> "inter600.ttf"; "/fonts/inter700.ttf" -> "inter700.ttf"; "/fonts/lora600.ttf" -> "lora600.ttf"; else -> null }
                ?: return text(Response.Status.NOT_FOUND, "Not found")
            val mime = when { name.endsWith(".ttf") -> "font/ttf"; name.endsWith(".js") -> "text/javascript"; name.endsWith(".css") -> "text/css"; name.endsWith(".svg") -> "image/svg+xml"; else -> "text/html" }
            val bytes = app.assets.open("web/$name").use { it.readBytes() }
            return newFixedLengthResponse(Response.Status.OK, "$mime; charset=utf-8", bytes.inputStream(), bytes.size.toLong())
        }

        // Every API call must carry this header. Browsers cannot add it cross-site without a CORS
        // preflight, which this server never approves, so other websites can't drive the API.
        if (s.headers["x-annals"] != "1") throw HttpError(Response.Status.FORBIDDEN, "Missing request header")

        if (uri == "/api/pair" && s.method == Method.POST) {
            val body = jsonBody(s)
            return when (val r = WebAccess.pair(ip, body.optString("code"))) {
                is WebAccess.PairResult.Ok -> json(Response.Status.OK, JSONObject().put("ok", true)).also {
                    it.addHeader("Set-Cookie", "$COOKIE=${r.token}; Path=/; HttpOnly; Secure; SameSite=Strict")
                }
                WebAccess.PairResult.Wrong -> throw HttpError(Response.Status.UNAUTHORIZED, "That code is not right. Check the code shown in the app.")
                is WebAccess.PairResult.LockedOut -> throw HttpError(Response.Status.TOO_MANY_REQUESTS, "Too many tries. A new code is shown in the app; try again in ${r.seconds} s.")
            }
        }
        val token = s.cookies.read(COOKIE)
        if (!WebAccess.validSession(token)) throw HttpError(Response.Status.UNAUTHORIZED, "Not paired")

        val parts = uri.removePrefix("/api/").split('/')
        return runBlocking {
            when {
                uri == "/api/logout" && s.method == Method.POST -> {
                    WebAccess.endSession(token)
                    json(Response.Status.OK, JSONObject().put("ok", true)).also { it.addHeader("Set-Cookie", "$COOKIE=; Path=/; Max-Age=0; HttpOnly; Secure; SameSite=Strict") }
                }
                uri == "/api/meta" -> json(Response.Status.OK, meta())
                uri == "/api/memories" -> {
                    val day = s.parameters["date"]?.firstOrNull()?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now()
                    val arr = JSONArray()
                    com.sappa.annals.reminders.Memories.forDay(app, day).forEach { e ->
                        arr.put(JSONObject().put("id", e.id).put("title", if (e.isSensitive) "Private entry" else e.title).put("date", LocalDate.ofEpochDay(e.eventDate).toString())
                            .put("years", day.year - LocalDate.ofEpochDay(e.eventDate).year).put("category", e.categoryId ?: JSONObject.NULL))
                    }
                    json(Response.Status.OK, JSONObject().put("date", day.toString()).put("items", arr))
                }
                parts[0] == "entries" && parts.size == 1 && s.method == Method.GET -> json(Response.Status.OK, list(s))
                parts[0] == "entries" && parts.size == 1 && s.method == Method.POST -> {
                    val id = repo.newDraft()
                    applyEntry(id, jsonBody(s), finish = true)
                    json(Response.Status.OK, JSONObject().put("id", id))
                }
                parts[0] == "entries" && parts.size == 2 && s.method == Method.GET -> json(Response.Status.OK, entry(parts[1]))
                parts[0] == "entries" && parts.size == 2 && s.method == Method.POST -> {
                    applyEntry(parts[1], jsonBody(s), finish = true)
                    json(Response.Status.OK, JSONObject().put("id", parts[1]))
                }
                parts[0] == "entries" && parts.size == 3 && parts[2] == "delete" && s.method == Method.POST -> {
                    repo.moveToTrash(listOf(parts[1]))
                    json(Response.Status.OK, JSONObject().put("ok", true))
                }
                parts[0] == "entries" && parts.size == 3 && parts[2] == "anniversary" && s.method == Method.POST -> {
                    val e = repo.entries.get(parts[1]) ?: throw HttpError(Response.Status.NOT_FOUND, "Entry not found")
                    val r = com.sappa.annals.reminders.Anniversary.create(c, e)
                    json(Response.Status.OK, JSONObject().put("at", r.triggerAt))
                }
                parts[0] == "entries" && parts.size == 3 && parts[2] == "copy" && s.method == Method.POST -> {
                    val copy = repo.duplicate(parts[1]) ?: throw HttpError(Response.Status.NOT_FOUND, "Entry not found")
                    json(Response.Status.OK, JSONObject().put("id", copy))
                }
                parts[0] == "entries" && parts.size == 3 && parts[2] == "attachments" && s.method == Method.POST -> upload(s, parts[1])
                parts[0] == "attachments" && parts.size == 2 && s.method == Method.GET -> download(parts[1], s.parameters["inline"]?.firstOrNull() == "1")
                parts[0] == "attachments" && parts.size == 3 && parts[2] == "thumb" -> thumb(parts[1])
                parts[0] == "attachments" && parts.size == 3 && parts[2] == "delete" && s.method == Method.POST -> {
                    repo.removeAttachment(parts[1])
                    json(Response.Status.OK, JSONObject().put("ok", true))
                }
                parts[0] == "vault" -> vault(s, parts, token!!)
                parts[0] == "notes" -> notes(s, parts, token!!)
                else -> throw HttpError(Response.Status.NOT_FOUND, "Unknown request")
            }
        }
    }

    // ------------------------------------------------------------------ Vault

    /**
     * Vault API. Needs Vault-on-web switched on in the app for this run, plus a separate unlock with
     * the app PIN that expires after 5 idle minutes. Secret values and card numbers are never sent in
     * listings; each one is fetched on its own through /reveal when the user asks to see or copy it.
     */
    private suspend fun vault(s: IHTTPSession, parts: List<String>, token: String): Response {
        val v = c.vault
        val post = s.method == Method.POST
        fun ok(o: JSONObject = JSONObject().put("ok", true)) = json(Response.Status.OK, o)
        if (parts.size == 2 && parts[1] == "status") {
            return ok(JSONObject().put("allowed", WebAccess.vaultAllowed).put("hasPin", c.lock.hasCredential())
                .put("numeric", c.lock.credentialIsNumeric()).put("unlocked", WebAccess.vaultUnlocked(token)).put("remaining", WebAccess.vaultRemainingMs(token)))
        }
        if (parts.size == 2 && parts[1] == "unlock" && post) {
            val pin = jsonBody(s).optString("pin")
            return when (val r = WebAccess.unlockVault(app, token, pin)) {
                WebAccess.VaultUnlock.Ok -> ok(JSONObject().put("ok", true).put("remaining", WebAccess.VAULT_IDLE_MS))
                WebAccess.VaultUnlock.Wrong -> throw HttpError(Response.Status.BAD_REQUEST, "Wrong PIN or password.")
                WebAccess.VaultUnlock.NoPin -> throw HttpError(Response.Status.CONFLICT, "Set an app lock PIN on the phone first (Settings → Security).")
                WebAccess.VaultUnlock.NotAllowed -> throw HttpError(Response.Status.FORBIDDEN, "Vault on the web is turned off in the app.")
                is WebAccess.VaultUnlock.LockedOut -> throw HttpError(Response.Status.TOO_MANY_REQUESTS, "Too many tries. Try again in ${r.seconds} s.")
            }
        }
        if (parts.size == 2 && parts[1] == "lock" && post) { WebAccess.endVault(token); return ok() }
        if (!WebAccess.vaultAllowed) throw HttpError(Response.Status.FORBIDDEN, "Vault on the web is turned off in the app.")
        if (!WebAccess.vaultUnlocked(token)) throw HttpError(Response.Status.PRECONDITION_FAILED, "Vault locked")
        val dao = c.db.vault()
        // Only Vault groups are reachable here; notes have their own API.
        suspend fun own(groupId: String?) { if (groupId == null || dao.group(groupId)?.space != "vault") throw HttpError(Response.Status.NOT_FOUND, "Not found") }
        when {
            parts.size >= 3 && parts[1] == "groups" -> own(parts[2])
            parts.size >= 3 && parts[1] == "sections" -> own(dao.section(parts[2])?.groupId)
            parts.size >= 3 && parts[1] == "fields" -> own(dao.field(parts[2])?.groupId)
        }

        return when {
            parts.size == 2 && parts[1] == "templates" -> ok(JSONObject()
                .put("kinds", JSONArray().apply { com.sappa.annals.core.vault.FieldKind.entries.filter { it.pickable }.forEach { k -> put(JSONObject().put("key", k.name).put("label", k.label)) } }))
            parts.size == 2 && parts[1] == "cleanup" && post -> {
                val gid = jsonBody(s).optString("group").ifBlank { null }
                if (gid != null) own(gid)
                val (nf, ns) = v.removeEmpty(gid)
                ok(JSONObject().put("fields", nf).put("sections", ns))
            }
            parts.size == 2 && parts[1] == "empty" -> ok(JSONObject().put("count", v.countEmpty()))
            parts.size == 2 && parts[1] == "groups" && !post -> {
                val q = s.parameters["q"]?.firstOrNull().orEmpty()
                val hits = if (q.isBlank()) null else v.search(q)
                val arr = JSONArray()
                v.observeGroups().first().filter { hits == null || it.id in hits }.forEach { g ->
                    arr.put(JSONObject().put("id", g.id).put("name", g.name).put("icon", g.icon).put("color", color(g.color)).put("note", g.note)
                        .put("favorite", g.isFavorite).put("sections", JSONArray(g.sections)).put("fields", g.fieldCount).put("modified", g.modifiedAt))
                }
                ok(JSONObject().put("groups", arr))
            }
            parts.size == 2 && parts[1] == "groups" && post -> {
                val b = jsonBody(s)
                ok(JSONObject().put("id", v.createGroup(b.optString("name"), b.optString("icon", "folder").ifBlank { "folder" }, note = b.optString("note"))))
            }
            parts.size == 3 && parts[1] == "groups" && !post -> {
                val d = v.detail(parts[2]) ?: throw HttpError(Response.Status.NOT_FOUND, "Not found")
                v.touch(d.group.id)
                ok(groupJson(d))
            }
            parts.size == 3 && parts[1] == "groups" && post -> {
                val g = c.db.vault().group(parts[2]) ?: throw HttpError(Response.Status.NOT_FOUND, "Not found")
                val b = jsonBody(s)
                v.updateGroup(g.id, b.optString("name", g.name), b.optString("icon", g.icon), g.color, b.optString("note", v.bodyOf(g)))
                if (b.has("favorite")) v.setFavorite(g.id, b.getBoolean("favorite"))
                ok()
            }
            parts.size == 4 && parts[1] == "groups" && parts[3] == "delete" && post -> { v.deleteGroup(parts[2]); ok() }
            parts.size == 4 && parts[1] == "groups" && parts[3] == "copy" && post -> ok(JSONObject().put("id", v.duplicateGroup(parts[2]) ?: throw HttpError(Response.Status.NOT_FOUND, "Not found")))
            parts.size == 4 && parts[1] == "groups" && parts[3] == "sections" && post -> {
                val b = jsonBody(s)
                ok(JSONObject().put("id", v.addSection(parts[2], b.optString("name"))))
            }
            parts.size == 3 && parts[1] == "sections" && post -> { v.renameSection(parts[2], jsonBody(s).optString("name")); ok() }
            parts.size == 4 && parts[1] == "sections" && parts[3] == "delete" && post -> { v.deleteSection(parts[2]); ok() }
            parts.size == 4 && parts[1] == "sections" && parts[3] == "move" && post -> { v.moveSection(parts[2], jsonBody(s).optInt("delta")); ok() }
            parts.size == 4 && parts[1] == "sections" && parts[3] == "fields" && post -> {
                val b = jsonBody(s)
                val id = b.optString("id").ifBlank { null }
                val existing = id?.let { v.reveal(it) }
                val label = b.optString("label", existing?.label ?: "Field")
                val kind = if (b.has("kind")) com.sappa.annals.core.vault.FieldKind.of(b.getString("kind")) else existing?.kind ?: com.sappa.annals.core.vault.FieldKind.guess(label)
                // A missing "value" keeps the stored one, so the browser never needs the secret to rename a field.
                val value = if (b.has("value")) b.getString("value") else existing?.value.orEmpty()
                ok(JSONObject().put("id", v.saveField(parts[2], id, label, value, kind)))
            }
            parts.size == 4 && parts[1] == "fields" && parts[3] == "reveal" && post -> {
                val f = v.reveal(parts[2]) ?: throw HttpError(Response.Status.NOT_FOUND, "Not found")
                ok(JSONObject().put("value", f.value).put("copy", com.sappa.annals.core.vault.VaultFormat.copyText(f.kind, f.value)))
            }
            parts.size == 4 && parts[1] == "fields" && parts[3] == "delete" && post -> { v.deleteField(parts[2]); ok() }
            parts.size == 4 && parts[1] == "fields" && parts[3] == "file" && !post -> sendDoc(v.reveal(parts[2]) ?: throw HttpError(Response.Status.NOT_FOUND, "Not found"), s.parameters["inline"]?.firstOrNull() == "1")
            parts.size == 4 && parts[1] == "fields" && parts[3] == "rename" && post -> { v.renameDocument(parts[2], jsonBody(s).optString("name")); ok() }
            // Fields and documents can sit straight in a group: they go in its unnamed top section.
            parts.size == 4 && parts[1] == "groups" && parts[3] == "top" && post -> ok(JSONObject().put("id", v.topSection(parts[2])))
            parts.size == 4 && parts[1] == "groups" && parts[3] == "upload" && post -> {
                val sec = s.parameters["section"]?.firstOrNull()?.takeIf { it.isNotBlank() }
                if (sec != null && dao.section(sec)?.groupId != parts[2]) throw HttpError(Response.Status.NOT_FOUND, "Not found")
                ok(JSONObject().put("id", receiveFile(s) { input, name, mime -> v.addDocument(parts[2], sec, input, name, mime) }))
            }
            parts.size == 4 && parts[1] == "fields" && parts[3] == "move" && post -> { v.moveField(parts[2], jsonBody(s).optInt("delta")); ok() }
            else -> throw HttpError(Response.Status.NOT_FOUND, "Unknown request")
        }
    }

    private fun groupJson(d: com.sappa.annals.data.repo.VaultGroupDetail): JSONObject {
        val g = d.group
        return JSONObject().put("id", g.id).put("name", g.name).put("icon", g.icon).put("color", color(g.color)).put("note", d.body)
            .put("favorite", g.isFavorite).put("modified", g.modifiedAt).put("created", g.createdAt)
            .put("sections", JSONArray().apply {
                d.sections.forEach { sec ->
                    put(JSONObject().put("id", sec.id).put("name", sec.name).put("icon", sec.icon).put("fields", JSONArray().apply {
                        sec.fields.forEach { f ->
                            if (f.kind.isAttachment) { put(docJson(f).put("kind", "FILE").put("label", f.doc!!.name).put("doc", true)); return@forEach }
                            val masked = com.sappa.annals.core.vault.VaultFormat.maskedByDefault(f.kind)
                            val o = JSONObject().put("id", f.id).put("label", f.label).put("kind", f.kind.name).put("masked", masked).put("empty", f.value.isEmpty())
                            if (masked) o.put("preview", com.sappa.annals.core.vault.VaultFormat.display(f.kind, f.value, revealed = false)) else o.put("value", f.value)
                            put(o)
                        }
                    }))
                }
            })
    }

    // ------------------------------------------------------------------ Notes

    /**
     * Notes API. Ordinary notes need only the paired browser. Locked notes also need the
     * "Allow Vault and locked notes in the browser" switch and the same PIN unlock as the Vault.
     * Vault groups are never reachable here.
     */
    private suspend fun notes(s: IHTTPSession, parts: List<String>, token: String): Response {
        val v = c.vault
        val dao = c.db.vault()
        val post = s.method == Method.POST
        fun ok(o: JSONObject = JSONObject().put("ok", true)) = json(Response.Status.OK, o)
        suspend fun note(id: String?): com.sappa.annals.data.db.VaultGroupEntity {
            val g = id?.let { dao.group(it) }?.takeIf { it.space == "note" } ?: throw HttpError(Response.Status.NOT_FOUND, "Note not found")
            if (g.isLocked) {
                if (!WebAccess.vaultAllowed) throw HttpError(Response.Status.FORBIDDEN, "Locked notes are turned off for browsers in the app.")
                if (!WebAccess.vaultUnlocked(token)) throw HttpError(Response.Status.PRECONDITION_FAILED, "Vault locked")
            }
            return g
        }
        return when {
            parts.size == 1 && !post -> {
                v.purgeTrash()
                val arr = JSONArray()
                v.observeNotes().first().sortedByDescending { it.group.modifiedAt }.forEach { n -> arr.put(noteJson(n.group, n.body, n.images.firstOrNull()?.id)) }
                ok(JSONObject().put("notes", arr))
            }
            parts.size == 1 && post -> {
                val b = jsonBody(s)
                val labels = b.optJSONArray("labels")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
                ok(JSONObject().put("id", v.createNote(b.optString("name"), b.optString("body"), b.optString("paper", "default"), labels = labels)))
            }
            parts.size == 2 && !post -> {
                val g = note(parts[1])
                val d = v.detail(g.id) ?: throw HttpError(Response.Status.NOT_FOUND, "Not found")
                v.touch(g.id)
                val all = d.sections.flatMap { it.fields }
                ok(noteJson(g, d.body, null)
                    .put("images", JSONArray().apply { all.filter { it.kind == com.sappa.annals.core.vault.FieldKind.IMAGE }.forEach { put(it.id) } })
                    .put("docs", JSONArray().apply { all.filter { it.kind == com.sappa.annals.core.vault.FieldKind.FILE }.forEach { put(docJson(it)) } }))
            }
            parts.size == 2 && post -> {
                val id = note(parts[1]).id
                val b = jsonBody(s)
                if (b.has("name")) v.setTitle(id, b.getString("name"))
                if (b.has("body")) v.setBody(id, b.getString("body"))
                if (b.has("paper")) v.setPaper(id, b.getString("paper"))
                if (b.has("favorite")) v.setPinned(id, b.getBoolean("favorite"))
                if (b.has("archived")) v.setArchived(id, b.getBoolean("archived"))
                if (b.has("labels")) b.getJSONArray("labels").let { a -> v.setLabels(id, (0 until a.length()).map { a.getString(it) }) }
                if (b.has("trashed")) { if (b.getBoolean("trashed")) v.trash(id) else v.untrash(id) }
                if (b.has("locked")) {
                    if (b.getBoolean("locked") && !c.lock.hasCredential()) throw HttpError(Response.Status.CONFLICT, "Set an app PIN on the phone first.")
                    v.setLocked(id, b.getBoolean("locked"))
                }
                ok()
            }
            parts.size == 3 && parts[2] == "check" && post -> { val id = note(parts[1]).id; v.toggleNoteCheck(id, jsonBody(s).optInt("line", -1)); ok() }
            parts.size == 3 && parts[2] == "delete" && post -> { note(parts[1]); v.deleteGroup(parts[1]); ok() }
            parts.size == 3 && parts[2] == "copy" && post -> { note(parts[1]); ok(JSONObject().put("id", v.duplicateGroup(parts[1]) ?: throw HttpError(Response.Status.NOT_FOUND, "Not found"))) }
            parts.size == 3 && parts[2] == "upload" && post -> {
                val id = note(parts[1]).id
                ok(JSONObject().put("id", receiveFile(s) { input, name, mime ->
                    if (mime.startsWith("image/")) v.addImage(id, null, input, name, mime) else v.addDocument(id, null, input, name, mime)
                }))
            }
            parts.size == 3 && parts[1] == "files" && !post -> {
                val f = dao.field(parts[2])?.takeIf { com.sappa.annals.core.vault.FieldKind.of(it.kind).isAttachment } ?: throw HttpError(Response.Status.NOT_FOUND, "Not found")
                note(f.groupId)
                sendDoc(v.reveal(f.id)!!, s.parameters["inline"]?.firstOrNull() == "1")
            }
            parts.size == 3 && parts[1] == "fields" && post -> {
                // Removes an image or document from a note.
                val f = dao.field(parts[2])?.takeIf { com.sappa.annals.core.vault.FieldKind.of(it.kind).isAttachment } ?: throw HttpError(Response.Status.NOT_FOUND, "Not found")
                note(f.groupId); v.deleteField(f.id); ok()
            }
            parts.size == 3 && parts[1] == "images" && !post -> {
                val f = dao.field(parts[2])?.takeIf { it.kind == "IMAGE" } ?: throw HttpError(Response.Status.NOT_FOUND, "Not found")
                note(f.groupId)
                val mime = v.reveal(f.id)?.value?.takeIf { it.startsWith("image/") } ?: "image/jpeg"
                val bytes = c.store.open(f.label).use { it.readBytes() }
                newFixedLengthResponse(Response.Status.OK, mime, bytes.inputStream(), bytes.size.toLong())
            }
            else -> throw HttpError(Response.Status.NOT_FOUND, "Unknown request")
        }
    }

    private fun noteJson(g: com.sappa.annals.data.db.VaultGroupEntity, body: String, image: String?): JSONObject =
        JSONObject().put("id", g.id).put("name", g.name).put("body", if (g.isLocked && body.isEmpty()) "" else body).put("paper", g.paper)
            .put("favorite", g.isFavorite).put("archived", g.isArchived).put("trashed", g.trashedAt != null).put("locked", g.isLocked)
            .put("labels", JSONArray(g.labelList)).put("reminder", g.reminderId != null).put("modified", g.modifiedAt).put("created", g.createdAt)
            .put("image", image ?: JSONObject.NULL)

    // ------------------------------------------------------------------ handlers

    private suspend fun meta(): JSONObject = metaBase().put("vault", JSONObject().put("allowed", WebAccess.vaultAllowed))

    private suspend fun metaBase(): JSONObject {
        val cats = JSONArray().apply { repo.categories.all().forEach { put(JSONObject().put("id", it.id).put("name", it.name).put("icon", it.icon).put("color", color(it.color))) } }
        val counts = repo.tags.withCounts().first().associate { it.id to it.entryCount }
        val tags = JSONArray().apply {
            repo.tags.all().sortedBy { it.name.lowercase() }.forEach { put(JSONObject().put("id", it.id).put("name", it.name).put("color", color(it.color)).put("count", counts[it.id] ?: 0)) }
        }
        val years = JSONArray().apply { repo.entries.countsByYear().first().forEach { put(JSONObject().put("year", it.year).put("count", it.count)) } }
        val now = System.currentTimeMillis()
        val upcoming = JSONArray().apply {
            repo.reminders.active().filter { (it.snoozedUntil ?: it.triggerAt) >= now - 86_400_000L }.sortedBy { it.snoozedUntil ?: it.triggerAt }.take(6).forEach {
                put(JSONObject().put("id", it.id).put("title", it.title).put("at", it.snoozedUntil ?: it.triggerAt).put("recurrence", it.recurrence).put("entry", it.entryId ?: JSONObject.NULL))
            }
        }
        return JSONObject().put("categories", cats).put("tags", tags).put("entries", repo.entries.allIds().size)
            .put("years", years).put("reminders", upcoming).put("today", LocalDate.now().toString())
    }

    private suspend fun list(s: IHTTPSession): JSONObject {
        val p = s.parameters
        fun one(k: String) = p[k]?.firstOrNull()?.takeIf { it.isNotBlank() }
        val f = EntryFilter(
            text = one("q") ?: "",
            year = one("year")?.toIntOrNull(),
            month = one("month")?.toIntOrNull(),
            fromEpochDay = one("from")?.let { runCatching { LocalDate.parse(it).toEpochDay() }.getOrNull() },
            toEpochDay = one("to")?.let { runCatching { LocalDate.parse(it).toEpochDay() }.getOrNull() },
            categoryIds = p["cat"].orEmpty().filter { it.isNotBlank() }.toSet(),
            tagIds = p["tag"].orEmpty().filter { it.isNotBlank() }.toSet(),
            withAttachments = one("att") == "1",
            favoritesOnly = one("fav") == "1",
            newestFirst = one("order") != "asc",
        )
        val limit = one("limit")?.toIntOrNull()?.coerceIn(1, 500) ?: 100
        val offset = one("offset")?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        val q = EntryQuery.build(f, limit = offset + limit + 1)
        val rows = repo.entries.summaries(SimpleSQLiteQuery(q.sql, q.args.toTypedArray()))
        val page = rows.drop(offset).take(limit)
        val arr = JSONArray()
        page.forEach { e ->
            arr.put(
                JSONObject().put("id", e.id).put("title", e.title).put("date", LocalDate.ofEpochDay(e.eventDate).toString())
                    .put("time", e.eventTime?.let { hhmm(it) } ?: JSONObject.NULL).put("category", e.categoryId ?: JSONObject.NULL)
                    .put("snippet", if (e.isSensitive) "" else (e.snippet ?: "")).put("sensitive", e.isSensitive)
                    .put("location", e.location).put("attachments", e.attachmentCount).put("favorite", e.isFavorite).put("draft", e.isDraft)
                    .put("tags", JSONArray(e.tagIds?.split(',')?.filter { it.isNotBlank() } ?: emptyList<String>())),
            )
        }
        return JSONObject().put("items", arr).put("more", rows.size > offset + limit).put("terms", JSONArray(EntryQuery.terms(f.text)))
    }

    private suspend fun entry(id: String): JSONObject {
        val e = repo.entries.get(id)?.takeIf { it.deletedAt == null } ?: throw HttpError(Response.Status.NOT_FOUND, "Entry not found")
        val tags = repo.tags.forEntry(id).map { it.name }
        val atts = JSONArray().apply {
            repo.attachments.forEntry(id).forEach { a ->
                put(JSONObject().put("id", a.id).put("name", a.name).put("mime", a.mime).put("size", a.size).put("thumb", c.store.hasThumb(a.blobHash)))
            }
        }
        val fields = JSONArray().apply { JournalRepository.parseFields(e.fieldsJson).forEach { put(JSONObject().put("label", it.label).put("value", it.value)) } }
        return JSONObject().put("id", e.id).put("title", e.title).put("date", LocalDate.ofEpochDay(e.eventDate).toString())
            .put("time", e.eventTime?.let { hhmm(it) } ?: JSONObject.NULL).put("category", e.categoryId ?: JSONObject.NULL)
            .put("body", e.body).put("notes", e.notes).put("location", e.location)
            .put("lat", e.latitude ?: JSONObject.NULL).put("lng", e.longitude ?: JSONObject.NULL)
            .put("tags", JSONArray(tags)).put("fields", fields).put("attachments", atts)
            .put("favorite", e.isFavorite).put("draft", e.isDraft).put("created", e.createdAt).put("modified", e.modifiedAt)
    }

    private suspend fun applyEntry(id: String, o: JSONObject, finish: Boolean) {
        val base = repo.entries.get(id) ?: throw HttpError(Response.Status.NOT_FOUND, "Entry not found")
        val date = o.optString("date").takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: LocalDate.ofEpochDay(base.eventDate)
        val time = if (o.has("time")) o.optString("time").takeIf { it.isNotBlank() && it != "null" }?.let(::parseTime) else base.eventTime
        val cat = if (o.has("category")) o.optString("category").takeIf { it.isNotBlank() && it != "null" } else base.categoryId
        val lat = if (o.has("lat")) o.optDouble("lat").takeIf { !it.isNaN() && it in -90.0..90.0 } else base.latitude
        val lng = if (o.has("lng")) o.optDouble("lng").takeIf { !it.isNaN() && it in -180.0..180.0 } else base.longitude
        val fields = o.optJSONArray("fields")?.let { a ->
            (0 until a.length()).map { a.getJSONObject(it) }.map { com.sappa.annals.data.repo.CustomField(it.optString("label"), it.optString("value")) }
                .filter { it.label.isNotBlank() || it.value.isNotBlank() }
        }
        val tagIds = o.optJSONArray("tags")?.let { a -> (0 until a.length()).mapNotNull { repo.getOrCreateTag(a.getString(it))?.id } }
            ?: repo.tags.forEntry(id).map { it.id }
        val updated: EntryEntity = base.copy(
            title = o.optString("title", base.title).trim().take(500),
            body = o.optString("body", base.body),
            notes = o.optString("notes", base.notes),
            location = o.optString("location", base.location).trim(),
            eventDate = date.toEpochDay(), eventTime = time, categoryId = cat,
            latitude = if (lat != null && lng != null) lat else null,
            longitude = if (lat != null && lng != null) lng else null,
            fieldsJson = fields?.let { JournalRepository.fieldsToJson(it) } ?: base.fieldsJson,
            isDraft = if (finish) false else base.isDraft,
        )
        repo.save(updated, tagIds)
    }

    private suspend fun upload(s: IHTTPSession, entryId: String): Response {
        repo.entries.get(entryId) ?: throw HttpError(Response.Status.NOT_FOUND, "Entry not found")
        val files = HashMap<String, String>()
        s.parseBody(files)
        val tmpPath = files["file"] ?: throw HttpError(Response.Status.BAD_REQUEST, "No file")
        val original = s.parameters["file"]?.firstOrNull()?.takeIf { it.isNotBlank() } ?: "upload"
        val dir = File(app.cacheDir, "web-up/" + UUID.randomUUID()).apply { mkdirs() }
        val named = File(dir, AttachmentStore.safeFileName(original))
        try {
            File(tmpPath).inputStream().use { input -> named.outputStream().use { input.copyTo(it) } }
            File(tmpPath).delete()
            val a = repo.addAttachmentFromFile(entryId, named, AttachmentStore.mimeFromName(original))
            return json(Response.Status.OK, JSONObject().put("id", a.id).put("name", a.name))
        } finally {
            dir.deleteRecursively()
        }
    }

    /** Reads a multipart upload ("file" part) and hands its stream, name and type to [store]. */
    private suspend fun <T> receiveFile(s: IHTTPSession, store: suspend (java.io.InputStream, String, String) -> T): T {
        val files = HashMap<String, String>()
        s.parseBody(files)
        val tmpPath = files["file"] ?: throw HttpError(Response.Status.BAD_REQUEST, "No file")
        val original = s.parameters["file"]?.firstOrNull()?.takeIf { it.isNotBlank() } ?: "upload"
        try {
            return File(tmpPath).inputStream().use { store(it, original, AttachmentStore.mimeFromName(original)) }
        } finally { File(tmpPath).delete() }
    }

    /** Sends a document attached in the Vault or a note. */
    private suspend fun sendDoc(f: com.sappa.annals.data.repo.VaultField, inline: Boolean): Response {
        val d = f.doc ?: throw HttpError(Response.Status.NOT_FOUND, "Not found")
        val bytes = c.store.open(f.label).use { it.readBytes() }
        val r = newFixedLengthResponse(Response.Status.OK, d.mime, bytes.inputStream(), bytes.size.toLong())
        val name = if (f.kind == com.sappa.annals.core.vault.FieldKind.IMAGE) "image" else d.name
        r.addHeader("Content-Disposition", (if (inline) "inline" else "attachment") + "; filename=\"" + name.replace(Regex("[\\r\\n\"]"), "_") + "\"; filename*=UTF-8''" + java.net.URLEncoder.encode(name, "UTF-8").replace("+", "%20"))
        return r
    }

    private fun docJson(f: com.sappa.annals.data.repo.VaultField): JSONObject {
        val d = f.doc!!
        return JSONObject().put("id", f.id).put("name", d.name).put("mime", d.mime).put("size", d.size)
    }

    private suspend fun download(id: String, inline: Boolean): Response {
        val a = repo.attachments.get(id) ?: throw HttpError(Response.Status.NOT_FOUND, "File not found")
        val r = newFixedLengthResponse(Response.Status.OK, a.mime.ifBlank { "application/octet-stream" }, c.store.open(a.blobHash), a.size)
        val safe = a.name.replace(Regex("[\\r\\n\"]"), "_")
        r.addHeader("Content-Disposition", (if (inline) "inline" else "attachment") + "; filename=\"" + safe + "\"; filename*=UTF-8''" + java.net.URLEncoder.encode(a.name, "UTF-8").replace("+", "%20"))
        return r
    }

    private suspend fun thumb(id: String): Response {
        val a = repo.attachments.get(id) ?: throw HttpError(Response.Status.NOT_FOUND, "File not found")
        val bmp = c.store.thumbnail(a.blobHash) ?: throw HttpError(Response.Status.NOT_FOUND, "No preview")
        val out = ByteArrayOutputStream()
        bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, out)
        val bytes = out.toByteArray()
        return newFixedLengthResponse(Response.Status.OK, "image/jpeg", bytes.inputStream(), bytes.size.toLong())
    }

    // ------------------------------------------------------------------ helpers

    private fun jsonBody(s: IHTTPSession): JSONObject {
        val files = HashMap<String, String>()
        s.parseBody(files)
        val raw = files["postData"] ?: return JSONObject()
        return runCatching { JSONObject(raw) }.getOrElse { throw HttpError(Response.Status.BAD_REQUEST, "Invalid JSON") }
    }

    private fun parseTime(t: String): Int? {
        val m = Regex("""^(\d{1,2}):(\d{2})""").find(t) ?: return null
        val h = m.groupValues[1].toInt(); val mi = m.groupValues[2].toInt()
        return if (h in 0..23 && mi in 0..59) h * 60 + mi else null
    }

    private fun hhmm(m: Int) = String.format("%02d:%02d", m / 60, m % 60)
    private fun color(c: Long) = String.format("#%06X", c and 0xFFFFFF)

    private fun json(status: Response.Status, o: JSONObject) = newFixedLengthResponse(status, "application/json; charset=utf-8", o.toString())
    private fun text(status: Response.Status, t: String) = newFixedLengthResponse(status, "text/plain; charset=utf-8", t)

    private fun secure(r: Response): Response = r.apply {
        addHeader("Cache-Control", "no-store")
        addHeader("X-Content-Type-Options", "nosniff")
        addHeader("X-Frame-Options", "DENY")
        addHeader("Referrer-Policy", "no-referrer")
        addHeader("Strict-Transport-Security", "max-age=600")
        addHeader("Content-Security-Policy", "default-src 'self'; img-src 'self' blob: data:; frame-src 'self' blob:; object-src 'self' blob:; style-src 'self'; script-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'")
    }

    companion object {
        const val COOKIE = "annals_s"
    }
}
