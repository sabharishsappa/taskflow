package com.sappa.annals.data.repo

import kotlinx.coroutines.flow.first
import com.sappa.annals.core.vault.FieldKind as K
import com.sappa.annals.data.db.ReminderEntity
import java.time.LocalDate
import java.time.ZoneId

/** Realistic example entries so a new user can explore tags, timelines and search. */
object SampleData {
    private data class S(val daysAgo: Long, val title: String, val cat: String, val tags: List<String>, val body: String, val time: Int? = null, val fields: List<CustomField> = emptyList(), val loc: String = "")

    suspend fun insert(repo: JournalRepository) {
        if (repo.entries.allIds().isNotEmpty()) return
        val today = LocalDate.now()
        val samples = listOf(
            S(1210, "Annual health check-up", "cat_health", listOf("Doctor", "Health", "Blood Test"),
                "# Full body check-up\nFasting blood work and ECG at the clinic.\n- **HbA1c**: 5.4\n- Vitamin D slightly low\n- [x] Collect report\n- [ ] Start vitamin D supplement", 540,
                listOf(CustomField("Doctor", "Dr. Meera Rao"), CustomField("Fee", "₹2,500")), "City Care Clinic"),
            S(1000, "Bought the family car", "cat_vehicle", listOf("Vehicle", "Important Documents"),
                "Took delivery of the new car. Registration, invoice and insurance papers are in the attachments.", 1020,
                listOf(CustomField("Registration", "KA-01-AB-1234"), CustomField("Odometer", "12 km"))),
            S(820, "Home loan sanctioned", "cat_finance", listOf("Property", "Investment", "Important Documents"),
                "Loan sanction letter received. **Rate**: 8.4% floating, tenure 20 years. Discussed prepayment options with the bank manager.", null,
                listOf(CustomField("Loan account", "HL-778812"))),
            S(700, "Dentist: root canal consultation", "cat_health", listOf("Doctor", "Dentist", "Health"),
                "X-ray shows decay in lower molar. Root canal advised in two sittings.\n> Avoid chewing on the left side until the crown is fitted.", 1110,
                listOf(CustomField("Doctor", "Dr. Kiran (Smile Dental)"))),
            S(540, "First car service", "cat_vehicle", listOf("Vehicle", "Service"),
                "Free first service at 1,000 km. Oil and filter changed. Next service due in 10,000 km or 12 months.", 600,
                listOf(CustomField("Odometer", "1,050 km"), CustomField("Cost", "₹0 (free)"))),
            S(420, "Family decision: school admission", "cat_family", listOf("Family", "Decision"),
                "Discussed options with the family and decided on Greenwood School. Admission form submitted; fee receipt attached.", null),
            S(365, "Car insurance renewed", "cat_insurance", listOf("Vehicle", "Insurance"),
                "Renewed comprehensive policy with zero depreciation add-on. Claim-free bonus applied (20%).", 780,
                listOf(CustomField("Policy no.", "MOT-2291-8843"), CustomField("Premium", "₹14,200"))),
            S(220, "Blood test follow-up", "cat_health", listOf("Doctor", "Blood Test", "Health"),
                "Vitamin D back to normal range after 3 months of supplements. Doctor suggested yearly tests.", 510,
                listOf(CustomField("Doctor", "Dr. Meera Rao"))),
            S(150, "Mutual fund SIP started", "cat_finance", listOf("Investment"),
                "Started a monthly SIP in an index fund. Auto-debit on the 5th of every month.", null,
                listOf(CustomField("Amount", "₹10,000 / month"))),
            S(60, "Second car service", "cat_vehicle", listOf("Vehicle", "Service"),
                "Brake pads replaced, wheel alignment done. Mechanic noted slight wear on rear tyres.", 660,
                listOf(CustomField("Odometer", "11,240 km"), CustomField("Cost", "₹6,800"))),
            S(12, "Meeting with financial planner", "cat_work", listOf("Investment", "Decision"),
                "## Decisions\n1. Increase term cover\n2. Keep emergency fund at 6 months of expenses\n3. Review portfolio every April", 1080),
            S(2, "Eye check-up", "cat_health", listOf("Doctor", "Health"),
                "Minor change in prescription. New glasses ordered; ready in a week.", 990,
                listOf(CustomField("Doctor", "Dr. Anand (Vision Centre)"))),
        )
        for (s in samples) {
            val tagIds = s.tags.mapNotNull { repo.getOrCreateTag(it)?.id }
            val id = repo.quickAdd(s.title, today.minusDays(s.daysAgo), s.time, s.cat, tagIds, s.body)
            repo.update(id) { it.copy(fieldsJson = JournalRepository.fieldsToJson(s.fields), location = s.loc) }
            repo.reindex(id)
        }
        val zone = ZoneId.systemDefault()
        val car = repo.entries.allActive().firstOrNull { it.title == "Car insurance renewed" }
        repo.saveReminder(
            ReminderEntity(
                id = JournalRepository.newId(), entryId = car?.id, title = "Renew car insurance",
                note = "Compare quotes a week before expiry", recurrence = "YEARLY",
                triggerAt = today.plusDays(9).atTime(10, 0).atZone(zone).toInstant().toEpochMilli(), createdAt = System.currentTimeMillis(),
            ),
        )
        repo.saveReminder(
            ReminderEntity(
                id = JournalRepository.newId(), title = "Car service due", note = "12 months since last service",
                triggerAt = today.plusDays(28).atTime(9, 30).atZone(zone).toInstant().toEpochMilli(), createdAt = System.currentTimeMillis(),
            ),
        )
    }

    /** Demo notes for screenshots in debug builds. Every value is made up. */
    suspend fun insertVault(vault: VaultRepository): String {
        val existing = vault.observeGroups().first().firstOrNull { it.name == "HDFC" }
        if (existing != null) return existing.id
        suspend fun group(name: String, icon: String, color: Long, note: String, vararg sections: Pair<String, List<Pair<String, String>>>): String {
            val g = vault.createGroup(name, icon, color, note)
            for ((sname, fields) in sections) {
                val sid = vault.addSection(g, sname)
                fields.forEach { (l, v) -> vault.saveField(sid, null, l, v, K.guess(l)) }
            }
            return g
        }
        val id = group("HDFC", "bank", 0xFF1F4E79, "Sample data. Home branch: MG Road.",
            "Current account" to listOf("Account number" to "001234567890", "IFSC code" to "HDFC0001234", "Customer ID" to "88812345"),
            "Net banking" to listOf("User ID" to "sample.user", "Login password" to "Demo#Pass42"),
            "Debit card" to listOf("Card number" to "4111111111111111", "Expiry" to "08/29", "CVV" to "123", "ATM PIN" to "4321"))
        group("Home Wi-Fi", "wifi", 0xFF0277BD, "", "Network" to listOf("Name" to "HomeNet-5G", "Password" to "correct-horse-battery"))
        // A single-part group: details and the policy copy sit straight in the group, no sub-group.
        val ins = vault.createGroup("Health insurance", "shield", 0xFF2E7D32, "Sample data. Renews every March.")
        val top = vault.topSection(ins)
        listOf("Insurer" to "Sample Health Co.", "Policy number" to "HP-99887766", "Sum insured" to "₹10,00,000", "Renewal date" to "15/03/2027", "Helpline" to "1800 000 0000")
            .forEach { (l, v) -> vault.saveField(top, null, l, v, K.guess(l)) }
        vault.addDocument(ins, null, samplePdf("Sample policy copy", "Policy HP-99887766").inputStream(), "Policy copy.pdf", "application/pdf")
        vault.addDocument(ins, null, samplePdf("Sample health card", "Member: Sample User").inputStream(), "Health card.pdf", "application/pdf")
        vault.setFavorite(id, true)
        vault.detail(id)?.sections?.take(2)?.forEach { vault.setExpanded(it.id, true) }
        return id
    }

    /** Id of the sample "Health insurance" group (made by [insertVault]). */
    suspend fun insuranceGroup(vault: VaultRepository): String? = vault.observeGroups().first().firstOrNull { it.name == "Health insurance" }?.id

    /** A tiny one-page PDF with two lines of text, for sample documents. */
    fun samplePdf(title: String, line: String): ByteArray {
        val stream = "BT /F1 28 Tf 60 720 Td ($title) Tj 0 -44 Td /F1 16 Tf ($line) Tj ET"
        val objs = listOf(
            "<< /Type /Catalog /Pages 2 0 R >>",
            "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
            "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Resources << /Font << /F1 5 0 R >> >> /Contents 4 0 R >>",
            "<< /Length ${stream.length} >>\nstream\n$stream\nendstream",
            "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
        )
        val sb = StringBuilder("%PDF-1.4\n")
        val offsets = ArrayList<Int>()
        objs.forEachIndexed { i, o -> offsets += sb.length; sb.append("${i + 1} 0 obj\n$o\nendobj\n") }
        val xref = sb.length
        sb.append("xref\n0 ${objs.size + 1}\n0000000000 65535 f \n")
        offsets.forEach { sb.append(String.format(java.util.Locale.US, "%010d 00000 n \n", it)) }
        sb.append("trailer\n<< /Size ${objs.size + 1} /Root 1 0 R >>\nstartxref\n$xref\n%EOF\n")
        return sb.toString().toByteArray(Charsets.ISO_8859_1)
    }

    suspend fun insertNotes(vault: VaultRepository): String {
        val existing = vault.observeNotes().first().firstOrNull { it.group.name == "Weekend plan" }
        if (existing != null) return existing.id
        val id = vault.createNote("Weekend plan", """Sample data.

## Saturday
1. **Car service** at 10 AM
2. Pick up the _dry cleaning_
3. Call the plumber

## To pack
- [x] Charger
- [ ] Water bottle
- [ ] Umbrella""", paper = "sand", labels = listOf("Home"))
        vault.setPinned(id, true)
        vault.addDocument(id, null, samplePdf("Sample train tickets", "Saturday 9:40 AM").inputStream(), "Train tickets.pdf", "application/pdf")
        vault.createNote("Groceries", "- [ ] Milk\n- [ ] Bread\n- [ ] Coffee beans\n- [x] Rice", paper = "mint", labels = listOf("Home"))
        vault.createNote("Book list", "- **The Pragmatic Programmer**\n- Atomic Habits\n- ~~Deep Work~~ (finished)", paper = "fog")
        vault.createNote("Gift ideas", "Mom: gardening book\nDad: watch strap", labels = listOf("Family"))
        vault.createNote("Diary", "Kept private.", paper = "dusk", locked = true)
        return id
    }
}
