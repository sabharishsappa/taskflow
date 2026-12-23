package com.sappa.plume.agent.act

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.sappa.plume.agent.core.Text
import java.util.Locale

data class Contact(val name: String, val numbers: List<String>, val starred: Boolean)

object Contacts {
    /** Below [SURE] the user is asked who they meant; below [MAYBE] a contact isn't offered at all. */
    const val SURE = 0.74
    const val MAYBE = 0.5

    fun allowed(c: Context) = ContextCompat.checkSelfPermission(c, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    /** Every contact with a number, favourites first. */
    fun load(context: Context): List<Contact> {
        if (!allowed(context)) return emptyList()
        class Row(val number: String, val rank: Int)
        val rows = LinkedHashMap<Long, Pair<String, MutableList<Row>>>()
        val stars = HashSet<Long>()
        context.contentResolver.query(Phone.CONTENT_URI,
            arrayOf(Phone.CONTACT_ID, Phone.DISPLAY_NAME, Phone.NUMBER, Phone.TYPE, Phone.IS_SUPER_PRIMARY, Phone.STARRED), null, null, null)?.use { q ->
            while (q.moveToNext()) {
                val id = q.getLong(0)
                val name = q.getString(1) ?: continue
                val number = q.getString(2) ?: continue
                val rank = if (q.getInt(4) != 0) 0 else if (q.getInt(3) == Phone.TYPE_MOBILE) 1 else 2
                rows.getOrPut(id) { name to mutableListOf() }.second += Row(number, rank)
                if (q.getInt(5) != 0) stars += id
            }
        }
        return rows.map { (id, r) ->
            Contact(r.first, r.second.sortedBy { it.rank }.map { it.number }.distinctBy { digits(it).takeLast(10) }, id in stars)
        }.sortedWith(compareByDescending<Contact> { it.starred }.thenBy { it.name })
    }

    fun digits(s: String) = s.filter { it.isDigit() }

    /** A number said or typed instead of a name. */
    fun asNumber(who: String): String? {
        val d = who.filter { it.isDigit() || it == '+' }
        return d.takeIf { digits(it).length >= 3 && who.none { c -> c.isLetter() } }
    }

    fun find(who: String, all: List<Contact>): List<Text.Match<Contact>> = Text.rank(who, all, MAYBE) { c ->
        val relation = RELATIONS.firstOrNull { Text.norm(who) in it }
        // "mom" also finds a contact saved as "Amma".
        listOf(c.name) + if (relation != null && Text.norm(c.name) in relation) listOf(who) else emptyList()
    }.take(5)

    private val RELATIONS = listOf(
        setOf("mom", "mum", "mummy", "mother", "amma", "ammi", "maa", "my mom", "my mother"),
        setOf("dad", "daddy", "father", "nanna", "papa", "nana", "my dad", "my father"),
        setOf("wife", "my wife", "bharya"), setOf("husband", "my husband", "bharta"),
        setOf("brother", "bro", "anna", "annayya", "bhai"), setOf("sister", "sis", "akka", "didi"),
    )

    /** The number with its country code, digits only, as WhatsApp links need it. */
    fun international(context: Context, number: String): String {
        val tm = context.getSystemService(TelephonyManager::class.java)
        val country = listOf(tm?.simCountryIso, tm?.networkCountryIso, Locale.getDefault().country, "IN").first { !it.isNullOrBlank() }!!.uppercase()
        return digits(PhoneNumberUtils.formatNumberToE164(number, country) ?: number)
    }
}
