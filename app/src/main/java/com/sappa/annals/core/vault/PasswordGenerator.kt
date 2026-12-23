package com.sappa.annals.core.vault

import java.security.SecureRandom

object PasswordGenerator {
    private const val LOWER = "abcdefghijkmnpqrstuvwxyz"
    private const val UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ"
    private const val DIGITS = "23456789"
    private const val SYMBOLS = "!@#\$%&*?-_=+"
    private val rnd = SecureRandom()

    data class Options(val length: Int = 16, val upper: Boolean = true, val digits: Boolean = true, val symbols: Boolean = true, val digitsOnly: Boolean = false)

    /** Unbiased random password with at least one character from every enabled set. */
    fun generate(o: Options = Options()): String {
        val len = o.length.coerceIn(4, 64)
        if (o.digitsOnly) return (1..len).map { "0123456789"[rnd.nextInt(10)] }.joinToString("")
        val sets = buildList { add(LOWER); if (o.upper) add(UPPER); if (o.digits) add(DIGITS); if (o.symbols) add(SYMBOLS) }
        val all = sets.joinToString("")
        val chars = CharArray(len) { all[rnd.nextInt(all.length)] }
        // Guarantee each set appears, at distinct random positions.
        val positions = (0 until len).shuffled(java.util.Random(rnd.nextLong())).take(sets.size)
        sets.forEachIndexed { i, s -> chars[positions[i]] = s[rnd.nextInt(s.length)] }
        return String(chars)
    }

    /** Rough strength in bits, for the meter. */
    fun entropyBits(pw: String): Double {
        if (pw.isEmpty()) return 0.0
        var pool = 0
        if (pw.any { it.isLowerCase() }) pool += 26
        if (pw.any { it.isUpperCase() }) pool += 26
        if (pw.any { it.isDigit() }) pool += 10
        if (pw.any { !it.isLetterOrDigit() }) pool += 32
        return pw.length * (Math.log(pool.toDouble()) / Math.log(2.0))
    }

    fun strengthLabel(pw: String): Pair<String, Float> {
        val b = entropyBits(pw)
        return when {
            b < 28 -> "Weak" to 0.2f
            b < 50 -> "Fair" to 0.45f
            b < 72 -> "Strong" to 0.75f
            else -> "Very strong" to 1f
        }
    }
}
