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

/** Vault on a real device: three levels, per-value encryption at rest, search rules, backup round trip. */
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
        assertTrue(c.vault.observeGroups().first().any { it.id == gid && it.sectionNames!!.contains("Net banking") })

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
