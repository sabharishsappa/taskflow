package com.sappa.annals.reminders

import com.sappa.annals.AppContainer
import com.sappa.annals.data.db.EntryEntity
import com.sappa.annals.data.db.ReminderEntity
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID

/** "Remind me every year": a yearly reminder on the anniversary of an entry's date. */
object Anniversary {
    fun nextAnniversary(eventDate: LocalDate, now: java.time.LocalDateTime = java.time.LocalDateTime.now(), at: LocalTime = LocalTime.of(9, 0)): java.time.LocalDateTime {
        var year = now.year
        while (true) {
            val d = runCatching { eventDate.withYear(year) }.getOrElse { LocalDate.of(year, 2, 28) }
            val t = d.atTime(at)
            if (t.isAfter(now) && d.isAfter(eventDate)) return t
            year++
        }
    }

    suspend fun create(c: AppContainer, e: EntryEntity): ReminderEntity {
        val date = LocalDate.ofEpochDay(e.eventDate)
        val next = nextAnniversary(date)
        val existing = c.repo.reminders.all().firstOrNull { it.entryId == e.id && it.recurrence == "YEARLY" && it.status == "ACTIVE" }
        val r = (existing ?: ReminderEntity(id = UUID.randomUUID().toString(), entryId = e.id, title = "", triggerAt = 0, createdAt = System.currentTimeMillis())).copy(
            title = "Anniversary: " + e.title.ifBlank { "Untitled entry" },
            note = "Recorded on $date",
            triggerAt = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
            recurrence = "YEARLY",
            status = "ACTIVE",
        )
        c.repo.saveReminder(r)
        c.reminders.schedule(r)
        return r
    }
}
