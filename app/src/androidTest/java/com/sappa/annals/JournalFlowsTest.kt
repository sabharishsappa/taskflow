package com.sappa.annals

import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sappa.annals.backup.BackupManager
import com.sappa.annals.core.query.EntryFilter
import com.sappa.annals.core.query.EntryQuery
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate

/** End-to-end checks of the real encrypted database, file store and backup engine on a device. */
@RunWith(AndroidJUnit4::class)
class JournalFlowsTest {
    private val app = ApplicationProvider.getApplicationContext<AnnalsApp>()
    private val c get() = app.container

    private suspend fun search(f: EntryFilter): List<String> {
        val q = EntryQuery.build(f)
        return c.repo.entries.summaries(SimpleSQLiteQuery(q.sql, q.args.toTypedArray())).map { it.id }
    }

    private fun tempFile(name: String, text: String) = File(app.cacheDir, name).apply { writeText(text) }

    @Test fun createTagSearchAndTagHistory() = runBlocking {
        val dentist = c.repo.getOrCreateTag("Dentist Flow")!!
        val again = c.repo.getOrCreateTag("  dentist   flow ")!!
        assertEquals("tag names are de-duplicated", dentist.id, again.id)
        val older = c.repo.quickAdd("Molar x-ray zebrafinch", LocalDate.of(2021, 3, 4), 600, null, listOf(dentist.id), "Backdated visit")
        val newer = c.repo.quickAdd("Crown fitted zebrafinch", LocalDate.of(2023, 8, 9), null, null, listOf(dentist.id), "Second visit")
        val hits = search(EntryFilter(text = "zebrafinch"))
        assertTrue(hits.containsAll(listOf(older, newer)))
        assertEquals(listOf(older), search(EntryFilter(text = "molar zebrafinch")))
        val history = search(EntryFilter(tagIds = setOf(dentist.id), newestFirst = false))
        assertEquals("tag history is chronological", listOf(older, newer), history)
        assertEquals(listOf(older), search(EntryFilter(tagIds = setOf(dentist.id), year = 2021)))
    }

    @Test fun attachmentsAreEncryptedAndDeduplicated() = runBlocking {
        val id = c.repo.quickAdd("Insurance papers kestrel", LocalDate.now(), null, null, emptyList(), "")
        val a1 = c.repo.addAttachmentFromFile(id, tempFile("policy.txt", "policy number 42"), "text/plain")
        val a2 = c.repo.addAttachmentFromFile(id, tempFile("policy-copy.txt", "policy number 42"), "text/plain")
        assertEquals("identical files share one stored blob", a1.blobHash, a2.blobHash)
        assertTrue(c.repo.store.verify(a1.blobHash))
        val raw = app.filesDir.walkTopDown().filter { it.isFile && it.name.startsWith(a1.blobHash) }.toList()
        assertTrue(raw.isNotEmpty())
        raw.forEach { assertTrue("blob is not stored in plain text", !it.readText(Charsets.ISO_8859_1).contains("policy number 42")) }
        assertEquals(listOf(id), search(EntryFilter(text = "policy-copy")))
    }

    @Test fun backupRejectsWrongPasswordAndTamperingThenRestores() = runBlocking {
        val id = c.repo.quickAdd("Passport renewal osprey", LocalDate.of(2020, 1, 2), null, null, emptyList(), "Applied at the office")
        c.repo.addAttachmentFromFile(id, tempFile("receipt.txt", "receipt osprey"), "text/plain")
        val out = ByteArrayOutputStream()
        val pw = "correct horse 1".toCharArray()
        val summary = c.backup.write(out, pw.copyOf())
        assertTrue(summary.entries >= 1 && summary.files >= 1)
        val bytes = out.toByteArray()

        try { c.backup.verify({ ByteArrayInputStream(bytes) }, "wrong".toCharArray()); fail("wrong password accepted") } catch (_: Exception) {}
        val tampered = bytes.copyOf().also { it[it.size / 2] = (it[it.size / 2].toInt() xor 1).toByte() }
        try { c.backup.verify({ ByteArrayInputStream(tampered) }, pw.copyOf()); fail("tampered file accepted") } catch (_: Exception) {}
        val truncated = bytes.copyOf(bytes.size - 100)
        try { c.backup.verify({ ByteArrayInputStream(truncated) }, pw.copyOf()); fail("truncated file accepted") } catch (_: Exception) {}

        assertEquals(summary.entries, c.backup.verify({ ByteArrayInputStream(bytes) }, pw.copyOf()).entries)
        c.repo.deletePermanently(listOf(id))
        assertNull(c.repo.entries.get(id))
        c.backup.restore({ ByteArrayInputStream(bytes) }, pw.copyOf(), BackupManager.Mode.MERGE)
        assertNotNull("entry restored", c.repo.entries.get(id))
        val att = c.repo.attachments.forEntry(id)
        assertEquals(1, att.size)
        assertTrue("restored file passes its checksum", c.repo.store.verify(att.first().blobHash))
        assertEquals(listOf(id), search(EntryFilter(text = "osprey passport")))
    }

    @Test fun onThisDayFindsEarlierYearsOnly() = runBlocking {
        val today = LocalDate.now()
        val old = c.repo.quickAdd("Memory heron", today.minusYears(2), null, null, emptyList(), "")
        val thisYear = c.repo.quickAdd("Today heron", today, null, null, emptyList(), "")
        val other = c.repo.quickAdd("Other day heron", today.minusYears(2).minusDays(3), null, null, emptyList(), "")
        val ids = com.sappa.annals.reminders.Memories.forDay(app, today).map { it.id }
        assertTrue(old in ids)
        assertTrue(thisYear !in ids && other !in ids)
        val r = com.sappa.annals.reminders.Anniversary.create(c, c.repo.entries.get(old)!!)
        assertEquals("YEARLY", r.recurrence)
        assertTrue(r.triggerAt > System.currentTimeMillis())
    }
}
