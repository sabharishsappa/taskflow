package com.sappa.annals.core.vault

/** What a Vault value is. Drives masking, keyboard, formatting and copy behaviour. */
enum class FieldKind(val label: String, val secret: Boolean) {
    TEXT("Text", false),
    SECRET("Password / PIN", true),
    NUMBER("Number", false),
    CARD("Card number", false),
    URL("Website", false),
    EMAIL("Email", false),
    PHONE("Phone", false),
    DATE("Date / expiry", false),
    NOTE("Note", false),
    CHECK("Checklist item", false),
    CHECKED("Checklist item (done)", false),
    IMAGE("Image", false),
    /** An attached document or photo. The label holds the blob hash; the value is [VaultDoc.encode]. */
    FILE("Document", false);

    /** Kinds offered in the field editor. */
    val pickable: Boolean get() = this != CHECK && this != CHECKED && this != IMAGE && this != FILE
    val isAttachment: Boolean get() = this == IMAGE || this == FILE

    companion object {
        fun of(s: String?): FieldKind = entries.firstOrNull { it.name == s } ?: TEXT

        private val secretWords = Regex(
            "(pass(word|code|phrase)?|\\bpin\\b|m-?pin|t-?pin|cvv|cvc|\\botp\\b|secret|security (answer|code)|recovery|puk|private key|seed)",
            RegexOption.IGNORE_CASE,
        )

        /** Best guess of a kind from a label, so new fields are masked when they should be. */
        fun guess(label: String): FieldKind {
            val l = label.lowercase()
            return when {
                l.isBlank() -> TEXT
                secretWords.containsMatchIn(l) -> SECRET
                "card number" in l || l == "card no" || l == "card no." -> CARD
                "expiry" in l || "valid thru" in l || "valid till" in l || "date" in l || "dob" in l -> DATE
                "email" in l || "e-mail" in l -> EMAIL
                "website" in l || l == "url" || "link" in l || "login page" in l -> URL
                "phone" in l || "mobile" in l || "contact" in l || "helpline" in l -> PHONE
                "note" in l || "address" in l -> NOTE
                "account number" in l || "a/c" in l || "ifsc" in l || "number" in l -> NUMBER
                else -> TEXT
            }
        }
    }
}

object VaultFormat {
    /** Shows a value with secrets fully masked and long numbers grouped for reading. */
    fun display(kind: FieldKind, value: String, revealed: Boolean): String = when {
        value.isEmpty() -> ""
        kind.secret && !revealed -> "•".repeat(value.length.coerceIn(6, 12))
        kind == FieldKind.CARD -> groupCard(value, revealed)
        else -> value
    }

    /** "4111111111111111" → "4111 1111 1111 1111", or "•••• •••• •••• 1111" when hidden. */
    fun groupCard(value: String, revealed: Boolean = true): String {
        val digits = value.filter { it.isDigit() }
        if (digits.length < 12) return value
        val shown = if (revealed) digits else "•".repeat(digits.length - 4) + digits.takeLast(4)
        return shown.chunked(4).joinToString(" ")
    }

    /** The text to put on the clipboard: card numbers without spaces, everything else as typed. */
    fun copyText(kind: FieldKind, value: String): String =
        if (kind == FieldKind.CARD) value.filter { it.isDigit() }.ifEmpty { value } else value

    /** Card numbers are partly hidden in lists even though they are not marked secret. */
    fun maskedByDefault(kind: FieldKind) = kind.secret || kind == FieldKind.CARD
}

/** What is stored (encrypted) in the value of a [FieldKind.FILE] field. */
data class VaultDoc(val mime: String, val name: String, val size: Long) {
    fun encode(): String = listOf(mime, name.replace('\u001F', ' '), size.toString()).joinToString("\u001F")
    val isImage get() = mime.startsWith("image/")
    val isPdf get() = mime == "application/pdf"
    val extension get() = name.substringAfterLast('.', "").uppercase().take(4)

    companion object {
        fun decode(value: String): VaultDoc {
            val p = value.split('\u001F')
            return VaultDoc(p.getOrNull(0).orEmpty().ifEmpty { "application/octet-stream" }, p.getOrNull(1).orEmpty().ifEmpty { "Document" }, p.getOrNull(2)?.toLongOrNull() ?: 0L)
        }

        fun sizeText(bytes: Long): String = when {
            bytes <= 0 -> ""
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> "${(bytes + 512) / 1024} KB"
            else -> String.format(java.util.Locale.US, "%.1f MB", bytes / 1048576.0)
        }
    }
}
