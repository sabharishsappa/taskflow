package com.sappa.annals

import com.sappa.annals.core.vault.FieldKind
import com.sappa.annals.core.vault.PasswordGenerator
import com.sappa.annals.core.vault.VaultCipher
import com.sappa.annals.core.vault.VaultFormat
import com.sappa.annals.core.vault.VaultTemplates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.security.SecureRandom

class VaultTest {
    private val key = ByteArray(32).also { SecureRandom().nextBytes(it) }

    @Test fun cipherRoundTripAndBinding() {
        val c = VaultCipher(key)
        val enc = c.encrypt("field-1", "Demo#Pass42 ₹")
        assertFalse(enc.contains("Demo"))
        assertEquals("Demo#Pass42 ₹", c.decrypt("field-1", enc))
        assertNotEquals(enc, c.encrypt("field-1", "Demo#Pass42 ₹")) // fresh IV each time
        assertEquals("", c.decrypt("field-1", c.encrypt("field-1", "")))
        // Bound to the field id: moving a value onto another field fails.
        try { c.decrypt("field-2", enc); fail("should not decrypt under another id") } catch (_: Exception) {}
        // Wrong key fails.
        try { VaultCipher(ByteArray(32)).decrypt("field-1", enc); fail("wrong key") } catch (_: Exception) {}
    }

    @Test fun kindGuessing() {
        assertEquals(FieldKind.SECRET, FieldKind.guess("Login password"))
        assertEquals(FieldKind.SECRET, FieldKind.guess("ATM PIN"))
        assertEquals(FieldKind.SECRET, FieldKind.guess("CVV"))
        assertEquals(FieldKind.SECRET, FieldKind.guess("MPIN"))
        assertEquals(FieldKind.CARD, FieldKind.guess("Card number"))
        assertEquals(FieldKind.DATE, FieldKind.guess("Expiry (MM/YY)"))
        assertEquals(FieldKind.NUMBER, FieldKind.guess("Account number"))
        assertEquals(FieldKind.EMAIL, FieldKind.guess("Email address"))
        assertEquals(FieldKind.TEXT, FieldKind.guess("Branch"))
        assertEquals(FieldKind.TEXT, FieldKind.guess("Opinion")) // "pin" inside a word is not a PIN
    }

    @Test fun formatting() {
        assertEquals("4111 1111 1111 1111", VaultFormat.groupCard("4111111111111111"))
        assertEquals("•••• •••• •••• 1111", VaultFormat.display(FieldKind.CARD, "4111111111111111", revealed = false))
        assertEquals("4111111111111111", VaultFormat.copyText(FieldKind.CARD, "4111 1111 1111 1111"))
        assertFalse(VaultFormat.display(FieldKind.SECRET, "1234", revealed = false).contains("1234"))
        assertEquals("1234", VaultFormat.display(FieldKind.SECRET, "1234", revealed = true))
    }

    @Test fun generator() {
        repeat(50) {
            val p = PasswordGenerator.generate(PasswordGenerator.Options(16))
            assertEquals(16, p.length)
            assertTrue(p.any { it.isUpperCase() } && p.any { it.isLowerCase() } && p.any { it.isDigit() } && p.any { !it.isLetterOrDigit() })
        }
        assertTrue(PasswordGenerator.generate(PasswordGenerator.Options(6, digitsOnly = true)).all { it.isDigit() })
        assertTrue(PasswordGenerator.entropyBits("aB3\$aB3\$aB3\$aB3\$") > 90)
    }

    @Test fun templatesMarkSecrets() {
        val bank = VaultTemplates.all.first { it.key == "bank" }
        assertTrue(bank.sections.any { it.name == "Debit card" } && bank.sections.any { it.name == "Credit card" } && bank.sections.any { it.name == "Savings account" })
        val debit = bank.sections.first { it.name == "Debit card" }
        assertEquals(FieldKind.SECRET, debit.fields.first { it.label == "CVV" }.kind)
        assertEquals(FieldKind.CARD, debit.fields.first { it.label == "Card number" }.kind)
        assertEquals(FieldKind.SECRET, bank.sections.first { it.name == "Net banking" }.fields.first { it.label == "Login password" }.kind)
    }
}
