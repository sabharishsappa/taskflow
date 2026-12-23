package com.sappa.annals

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sappa.annals.web.WebAccess
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.net.URL
import java.security.cert.X509Certificate
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/** Drives the real local HTTPS server: pairing, auth checks, create/search/upload/download. */
@RunWith(AndroidJUnit4::class)
class WebAccessTest {
    private val app = ApplicationProvider.getApplicationContext<AnnalsApp>()

    // Test-only: accept the phone's self-signed certificate.
    private val ssl = SSLContext.getInstance("TLS").apply {
        init(null, arrayOf<TrustManager>(object : X509TrustManager {
            override fun checkClientTrusted(c: Array<X509Certificate>, a: String) {}
            override fun checkServerTrusted(c: Array<X509Certificate>, a: String) {}
            override fun getAcceptedIssuers() = arrayOf<X509Certificate>()
        }), null)
    }
    private var cookie: String? = null

    private data class Res(val code: Int, val body: String, val headers: Map<String, List<String>>)

    private fun call(path: String, method: String = "GET", body: String? = null, header: Boolean = true, contentType: String = "application/json", raw: ByteArray? = null): Res {
        val c = URL("https://127.0.0.1:${WebAccess.PORT}$path").openConnection() as HttpsURLConnection
        c.sslSocketFactory = ssl.socketFactory
        c.setHostnameVerifier { _, _ -> true }
        c.requestMethod = method
        if (header) c.setRequestProperty("X-Annals", "1")
        cookie?.let { c.setRequestProperty("Cookie", it) }
        val payload = raw ?: body?.toByteArray()
        if (payload != null) { c.doOutput = true; c.setRequestProperty("Content-Type", contentType); c.outputStream.use { it.write(payload) } }
        val code = c.responseCode
        val text = (if (code < 400) c.inputStream else c.errorStream)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
        return Res(code, text, c.headerFields.filterKeys { it != null })
    }

    @After fun stop() { WebAccess.stopServer() }

    private fun pair() {
        val code = (WebAccess.state.value as WebAccess.State.On).code
        cookie = call("/api/pair", "POST", """{"code":"$code"}""").headers["Set-Cookie"]!!.first().substringBefore(';')
    }

    @Test fun notesOpenAfterPairingLockedNotesNeedSwitchAndPin() {
        val lock = app.container.lock
        val hadPin = lock.hasCredential()
        if (!hadPin) lock.setCredential("246810".toCharArray(), true)
        try {
            assertTrue(WebAccess.startServer(app))
            pair()
            // An ordinary note works straight after pairing, like Keep.
            val nid = JSONObject(call("/api/vault/groups", "POST", """{"name":"HDFC","body":"Home branch"}""").body).getString("id")
            val hid = JSONObject(call("/api/vault/groups/$nid/sections", "POST", """{"name":"Current account"}""").body).getString("id")
            val accId = JSONObject(call("/api/vault/sections/$hid/fields", "POST", """{"label":"Account number","value":"5020001234"}""").body).getString("id")
            val note = JSONObject(call("/api/vault/groups/$nid").body)
            assertEquals("Home branch", note.getString("body"))
            assertTrue("new headings start open", note.getJSONArray("sections").getJSONObject(0).getBoolean("expanded"))
            assertEquals(200, call("/api/vault/sections/$hid/expand", "POST", """{"open":false}""").code)
            assertFalse(JSONObject(call("/api/vault/groups/$nid").body).getJSONArray("sections").getJSONObject(0).getBoolean("expanded"))
            val itemId = JSONObject(call("/api/vault/groups/$nid/items", "POST", """{"value":"Collect cheque book"}""").body).getString("id")
            assertEquals(200, call("/api/vault/fields/$itemId/toggle", "POST").code)
            assertEquals("CHECKED", JSONObject(call("/api/vault/groups/$nid").body).getJSONObject("top").getJSONArray("fields").getJSONObject(0).getString("kind"))
            assertTrue(call("/api/vault/groups").body.contains("HDFC"))

            if (!hadPin) {
                val cvvSec = JSONObject(call("/api/vault/groups/$nid/sections", "POST", """{"name":"Debit card"}""").body).getString("id")
                val cvvId = JSONObject(call("/api/vault/sections/$cvvSec/fields", "POST", """{"label":"CVV","value":"908","kind":"SECRET"}""").body).getString("id")
                assertFalse("secret not in the note", call("/api/vault/groups/$nid").body.contains("\"908\""))
                assertFalse("secret not in the grid", call("/api/vault/groups").body.contains("908"))
                assertEquals(200, call("/api/vault/groups/$nid", "POST", """{"locked":true}""").code)
                assertEquals("locked notes are off by default", 403, call("/api/vault/groups/$nid").code)
                assertFalse("grid hides locked content", call("/api/vault/groups").body.contains("5020001234"))
                WebAccess.setVaultAllowed(true)
                assertEquals("needs the PIN", 412, call("/api/vault/fields/$accId/reveal", "POST").code)
                assertEquals("wrong PIN", 400, call("/api/vault/unlock", "POST", """{"pin":"000000"}""").code)
                assertEquals(200, call("/api/vault/unlock", "POST", """{"pin":"246810"}""").code)
                assertEquals("908", JSONObject(call("/api/vault/fields/$cvvId/reveal", "POST").body).getString("value"))
                // Renaming without sending a value keeps the stored secret.
                call("/api/vault/sections/$cvvSec/fields", "POST", """{"id":"$cvvId","label":"CVV code"}""")
                assertEquals("908", JSONObject(call("/api/vault/fields/$cvvId/reveal", "POST").body).getString("value"))
                assertEquals(200, call("/api/vault/lock", "POST").code)
                assertEquals("locked again", 412, call("/api/vault/fields/$cvvId/reveal", "POST").code)
            }
            kotlinx.coroutines.runBlocking { app.container.vault.deleteGroup(nid) }
        } finally {
            WebAccess.setVaultAllowed(false)
            if (!hadPin) lock.clearCredential()
        }
    }

    @Test fun pairingAuthAndCrud() {
        assertTrue("server started", WebAccess.startServer(app))
        assertEquals(200, call("/", header = false).code)
        assertEquals("API needs the custom header", 403, call("/api/meta", header = false).code)
        assertEquals("API needs pairing", 401, call("/api/meta").code)
        assertEquals("wrong code rejected", 401, call("/api/pair", "POST", """{"code":"abc"}""").code)

        val code = (WebAccess.state.value as WebAccess.State.On).code
        val paired = call("/api/pair", "POST", """{"code":"$code"}""")
        assertEquals(200, paired.code)
        cookie = paired.headers["Set-Cookie"]!!.first().substringBefore(';')
        assertTrue(paired.headers["Set-Cookie"]!!.first().contains("HttpOnly"))
        assertTrue("code rotates after use", (WebAccess.state.value as WebAccess.State.On).code != code)

        assertEquals(200, call("/api/meta").code)
        val created = call("/api/entries", "POST", """{"title":"Web pelican visit","date":"2022-05-06","time":"09:15","tags":["Web Test"],"body":"Typed in a **browser**","lat":12.9716,"lng":77.5946,"location":"Bengaluru"}""")
        assertEquals(200, created.code)
        val id = JSONObject(created.body).getString("id")
        val found = JSONObject(call("/api/entries?q=pelican").body).getJSONArray("items")
        assertEquals(1, found.length())
        val e = JSONObject(call("/api/entries/$id").body)
        assertEquals("09:15", e.getString("time"))
        assertEquals(12.9716, e.getDouble("lat"), 1e-6)

        val boundary = "----annalsTest"
        val multipart = ("--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"note.txt\"\r\nContent-Type: text/plain\r\n\r\n" +
            "hello from the web\r\n--$boundary--\r\n").toByteArray()
        val up = call("/api/entries/$id/attachments", "POST", raw = multipart, contentType = "multipart/form-data; boundary=$boundary")
        assertEquals(up.body, 200, up.code)
        val attId = JSONObject(up.body).getString("id")
        assertEquals("hello from the web", call("/api/attachments/$attId").body)

        assertEquals(200, call("/api/memories").code)
        assertEquals(200, call("/api/entries/$id/anniversary", "POST").code)
        val copy = JSONObject(call("/api/entries/$id/copy", "POST").body).getString("id")
        assertTrue(copy != id)

        assertEquals(200, call("/api/logout", "POST").code)
        assertEquals("session ended", 401, call("/api/meta").code)
    }
}
