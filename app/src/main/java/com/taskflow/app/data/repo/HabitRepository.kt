package com.taskflow.app.data.repo

import com.taskflow.app.data.db.AppDatabase
import com.taskflow.app.data.db.HabitEntity
import com.taskflow.app.data.db.HabitLogEntity
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.Habit
import com.taskflow.app.domain.HabitSchedule
import com.taskflow.app.notifications.ReminderScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

data class HabitDraft(
    val name: String,
    val icon: String = "✅",
    val color: Long = 0xFF4F5BD5,
    val schedule: HabitSchedule = HabitSchedule.Daily,
    val target: Int = 1,
    val reminderMinutes: Int? = null,
)

class HabitRepository(private val db: AppDatabase, private val scheduler: ReminderScheduler) {
    private val dao = db.habitDao()

    /** Habits with their check-ins. Logs older than about 13 months aren't loaded into the list. */
    val habits: Flow<List<Habit>> = combine(dao.observeAll(), dao.observeLogs(DateUtils.today() - 400)) { hs, logs ->
        val byHabit = logs.groupBy { it.habitId }
        hs.map { e -> e.toHabit(byHabit[e.id].orEmpty().associate { it.date to it.count }) }
    }

    suspend fun current(): List<Habit> {
        val logs = dao.allLogs().groupBy { it.habitId }
        return dao.getAll().map { e -> e.toHabit(logs[e.id].orEmpty().associate { it.date to it.count }) }
    }

    suspend fun create(d: HabitDraft): Long {
        val id = dao.insert(
            HabitEntity(
                name = d.name.trim(), icon = d.icon, color = d.color, schedule = d.schedule.encode(),
                target = d.target.coerceIn(1, 99), reminderMinutes = d.reminderMinutes, position = dao.nextPosition(),
            )
        )
        scheduler.rescheduleHabit(id)
        return id
    }

    suspend fun update(id: Long, d: HabitDraft) {
        val e = dao.get(id) ?: return
        dao.update(
            e.copy(
                name = d.name.trim(), icon = d.icon, color = d.color, schedule = d.schedule.encode(),
                target = d.target.coerceIn(1, 99), reminderMinutes = d.reminderMinutes, updatedAt = System.currentTimeMillis(),
            )
        )
        scheduler.rescheduleHabit(id)
    }

    suspend fun setArchived(id: Long, archived: Boolean) {
        val e = dao.get(id) ?: return
        dao.update(e.copy(archived = archived, updatedAt = System.currentTimeMillis()))
        scheduler.rescheduleHabit(id)
    }

    suspend fun delete(id: Long) {
        scheduler.cancelHabit(id)
        dao.delete(id)
    }

    /** Sets the day's count. 0 removes the entry. */
    suspend fun setCount(id: Long, day: Long, count: Int) {
        if (count <= 0) dao.deleteLog(id, day) else dao.upsertLog(HabitLogEntity(id, day, count))
        scheduler.cancelHabitNotification(id)
    }

    /** Tap on a habit: one more check-in until the target, then back to zero. */
    suspend fun tap(id: Long, day: Long = DateUtils.today()) {
        val e = dao.get(id) ?: return
        val now = dao.log(id, day)?.count ?: 0
        setCount(id, day, if (now >= e.target) 0 else now + 1)
    }

    /** Marks the day done in one step (used by the notification). */
    suspend fun complete(id: Long, day: Long = DateUtils.today()) {
        val e = dao.get(id) ?: return
        setCount(id, day, e.target)
    }

    /** A few example habits on a first run, with some history so streaks and insights aren't empty. */
    suspend fun seedIfEmpty() {
        if (dao.count() > 0) return
        val today = DateUtils.today()
        val created = System.currentTimeMillis() - 21L * 86_400_000
        fun e(name: String, icon: String, color: Long, s: HabitSchedule, target: Int, rem: Int?, pos: Int) =
            HabitEntity(name = name, icon = icon, color = color, schedule = s.encode(), target = target, reminderMinutes = rem, position = pos, createdAt = created)
        val water = dao.insert(e("Drink water", "💧", 0xFF3E8ED0, HabitSchedule.Daily, 8, null, 0))
        val read = dao.insert(e("Read 20 minutes", "📖", 0xFF8A63D2, HabitSchedule.Daily, 1, 21 * 60, 1))
        val walk = dao.insert(e("Morning walk", "🚶", 0xFF2E9E6B, HabitSchedule.Days(HabitSchedule.WEEKDAYS), 1, 7 * 60, 2))
        val gym = dao.insert(e("Workout", "🏋️", 0xFFE0954F, HabitSchedule.TimesPerWeek(3), 1, null, 3))
        val logs = mutableListOf<HabitLogEntity>()
        for (back in 1..20) {
            val d = today - back
            val dow = java.time.LocalDate.ofEpochDay(d).dayOfWeek
            if (back % 5 != 0) logs += HabitLogEntity(water, d, if (back % 3 == 0) 6 else 8)
            if (back <= 6 || back % 4 != 0) logs += HabitLogEntity(read, d, 1)
            if (dow in HabitSchedule.WEEKDAYS && back % 6 != 0) logs += HabitLogEntity(walk, d, 1)
            if (back % 2 == 0 && back % 7 != 0) logs += HabitLogEntity(gym, d, 1)
        }
        logs += HabitLogEntity(water, today, 3)
        dao.upsertLogs(logs)
        listOf(water, read, walk, gym).forEach { scheduler.rescheduleHabit(it) }
    }

    /** Removes the example habits a first run used to add (matched on name, icon and colour together). */
    suspend fun removeSampleHabits(): Int {
        val samples = setOf(
            Triple("Drink water", "💧", 0xFF3E8ED0), Triple("Read 20 minutes", "📖", 0xFF8A63D2),
            Triple("Morning walk", "🚶", 0xFF2E9E6B), Triple("Workout", "🏋️", 0xFFE0954F),
        )
        val doomed = current().filter { Triple(it.name, it.icon, it.color) in samples }
        doomed.forEach { delete(it.id) }
        return doomed.size
    }

    companion object {
        fun HabitEntity.toHabit(log: Map<Long, Int>) = Habit(
            id, uuid, name, icon, color, HabitSchedule.decode(schedule), target, reminderMinutes, archived, position, createdAt, log,
        )
    }
}
