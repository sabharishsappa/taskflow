package com.sappa.annals

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sappa.annals.backup.BackupManager
import com.sappa.annals.core.vault.FieldKind
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/** Notes (formerly the Vault) on a real device: three levels, per-value encryption at rest, search rules, backup round trip. */
@RunWith(AndroidJUnit4::class)
class VaultFlowsTest {
    private val app = ApplicationProvider.getApplicationContext<AnnalsApp>()
    private val c get() = app.container

    @Test fun groupsSectionsFieldsEncryptedAndSearchable() = runBlocking {
        val gid = c.vault.createGroup("Quokka Bank", "bank")
        assertTrue("new groups start empty", c.vault.detail(gid)!!.sections.isEmpty())
        val savingsId = c.vault.addSection(gid, "Savings account")
        c.vault.saveField(savingsId, null, "Account number", "0099887766", FieldKind.NUMBER)
        c.vault.addSection(gid, "Net banking")
        val debitId = c.vault.addSection(gid, "Debit card")
        c.vault.saveField(debitId, null, "CVV", "739", FieldKind.SECRET)
        val debit = c.vault.detail(gid)!!.sections.first { it.name == "Debit card" }
        val pinId = c.vault.saveField(debit.id, null, "Card PIN", "zebra-secret-9142", FieldKind.SECRET)

        // Stored value is ciphertext, not the secret.
        val raw = c.db.vault().field(pinId)!!.valueEnc
        assertFalse(raw.contains("zebra"))
        assertEquals("zebra-secret-9142", c.vault.reveal(pinId)!!.value)

        // Search covers group, sub-group and label names, never values.
        assertTrue(gid in c.vault.search("quokka"))
        assertTrue(gid in c.vault.search("debit"))
        assertTrue(gid in c.vault.search("card pin"))
        assertFalse(gid in c.vault.search("zebra-secret"))
        assertFalse("percent sign is literal", gid in c.vault.search("%"))

        // Reorder, rename, duplicate, delete.
        val before = c.vault.detail(gid)!!.sections.map { it.id }
        c.vault.moveSection(before[1], -1)
        assertEquals(before[1], c.vault.detail(gid)!!.sections.first().id)
        c.vault.renameSection(debit.id, "Debit card (old)")
        val copy = c.vault.duplicateGroup(gid)!!
        val copiedPin = c.vault.detail(copy)!!.sections.flatMap { it.fields }.first { it.label == "Card PIN" }
        assertEquals("zebra-secret-9142", copiedPin.value)
        c.vault.deleteSection(debit.id)
        assertNull(c.vault.reveal(pinId))
        c.vault.deleteGroup(copy)
        assertNull(c.vault.detail(copy))
        assertTrue(c.vault.observeNotes().first().any { n -> n.id == gid && n.sections.any { it.name == "Net banking" } })

        // Clean-up removes blank fields and empty sub-groups, never filled-in values.
        c.vault.saveField(savingsId, null, "Branch", "", FieldKind.TEXT)
        assertEquals(1, c.vault.countEmpty(gid))
        val (nf, ns) = c.vault.removeEmpty(gid)
        assertEquals(1, nf); assertEquals(1, ns) // "Branch" and the empty "Net banking"
        val after = c.vault.detail(gid)!!
        assertEquals(listOf("Savings account"), after.sections.map { it.name })
        assertEquals("0099887766", after.sections.first().fields.single().value)
        c.vault.deleteGroup(gid)
    }

    @Test fun keepStyleNotes() = runBlocking {
        val id = c.vault.createNote("Shopping", "pick up after work", paper = "sand", labels = listOf("Home"))
        assertFalse("note text is encrypted", c.db.vault().group(id)!!.bodyEnc.contains("pick up"))
        assertEquals("pick up after work", c.vault.detail(id)!!.body)
        val top = c.vault.topSection(id)
        assertEquals("one top section per note", top, c.vault.topSection(id))
        val milk = c.vault.saveField(top, null, "", "Milk", FieldKind.CHECK)
        c.vault.toggleCheck(milk)
        assertEquals(FieldKind.CHECKED, c.vault.reveal(milk)!!.kind)
        val head = c.vault.addSection(id, "Current account")
        c.vault.setExpanded(head, true)
        val d = c.vault.detail(id)!!
        assertEquals(listOf("Current account"), d.headings.map { it.name })
        assertTrue(d.headings.single().expanded)
        assertEquals(top, d.top!!.id)

        val card = c.vault.observeNotes().first().first { it.id == id }
        assertTrue(c.vault.matches(card, "shopping"))
        assertTrue(c.vault.matches(card, "milk"))
        assertTrue(c.vault.matches(card, "home"))
        c.vault.setLocked(id, true)
        val locked = c.vault.observeNotes().first().first { it.id == id }
        assertTrue("locked notes show no content in the grid", locked.body.isEmpty() && locked.sections.isEmpty())
        assertFalse(c.vault.matches(locked, "milk"))
        assertTrue("title still searchable", c.vault.matches(locked, "shopping"))

        c.vault.setPinned(id, true)
        c.vault.setArchived(id, true)
        assertFalse("archiving unpins", c.db.vault().group(id)!!.isFavorite)
        c.vault.trash(id)
        c.vault.purgeTrash()
        assertNotNull("trash keeps notes for 7 days", c.vault.detail(id))
        c.vault.untrash(id)
        assertNull(c.db.vault().group(id)!!.trashedAt)
        val copy = c.vault.duplicateGroup(id)!!
        assertEquals("pick up after work", c.vault.detail(copy)!!.body)
        c.vault.deleteGroup(copy)
        c.vault.deleteGroup(id)
    }

    @Test fun vaultSurvivesBackupAndRestore() = runBlocking {
        val gid = c.vault.createGroup("Wombat Wi-Fi", "wifi")
        val netId = c.vault.addSection(gid, "Network")
        c.vault.saveField(netId, null, "Password", "lemur-pass-5521", FieldKind.SECRET)

        val bpw = "vault backup pw".toCharArray()
        val out = ByteArrayOutputStream()
        c.backup.write(out, bpw.copyOf())
        val bytes = out.toByteArray()
        assertFalse("backup file is encrypted", String(bytes, Charsets.ISO_8859_1).contains("lemur-pass"))

        c.vault.deleteGroup(gid)
        assertNull(c.vault.detail(gid))
        c.backup.restore({ ByteArrayInputStream(bytes) }, bpw.copyOf(), BackupManager.Mode.MERGE)
        val back = c.vault.detail(gid)
        assertNotNull("group restored", back)
        assertEquals("lemur-pass-5521", back!!.sections.first().fields.first { it.label == "Password" }.value)
        c.vault.deleteGroup(gid)
    }
}
