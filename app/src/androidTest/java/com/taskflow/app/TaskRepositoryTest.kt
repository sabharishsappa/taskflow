package com.taskflow.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.taskflow.app.data.db.AppDatabase
import com.taskflow.app.data.repo.SubtaskDraft
import com.taskflow.app.data.repo.TaskDraft
import com.taskflow.app.data.repo.TaskRepository
import com.taskflow.app.data.repo.toDraft
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.EditScope
import com.taskflow.app.domain.Priority
import com.taskflow.app.domain.Recurrence
import com.taskflow.app.domain.RecurrenceRule
import com.taskflow.app.domain.TaskItem
import com.taskflow.app.domain.TaskStatus
import com.taskflow.app.notifications.ReminderScheduler
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.DayOfWeek
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class TaskRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: TaskRepository
    private var work = 0L
    private var home = 0L
    private val today = DateUtils.today()

    @Before fun setUp() = runBlocking<Unit> {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        repo = TaskRepository(db, ReminderScheduler(ctx, db))
        work = repo.createCategory("Work", 0xFF4F6BD8, "work")
        home = repo.createCategory("Home", 0xFF2F9E7A, "home")
    }

    @After fun tearDown() = db.close()

    private suspend fun all(): List<TaskItem> = repo.tasks.first()
    private suspend fun get(id: Long) = all().first { it.id == id }
    private suspend fun seriesTasks(id: Long) = all().filter { it.series?.id == get(id).series?.id }

    @Test fun createsTaskWithEverything() = runBlocking<Unit> {
        val remind = System.currentTimeMillis() + 3_600_000
        val id = repo.create(
            TaskDraft(
                "Prepare slides", "For Monday", today + 2, 600, remind, Priority.URGENT, TaskStatus.IN_PROGRESS, important = true,
                categoryIds = listOf(work, home), subtasks = listOf(SubtaskDraft(title = "Outline"), SubtaskDraft(title = "Charts", done = true)),
            )
        )
        val t = get(id)
        assertEquals("Prepare slides", t.title)
        assertEquals(Priority.URGENT, t.priority)
        assertEquals(TaskStatus.IN_PROGRESS, t.status)
        assertTrue(t.important)
        assertEquals(listOf("Work", "Home"), t.categories.map { it.name })
        assertEquals(listOf("Outline", "Charts"), t.subtasks.map { it.title })
        assertEquals(1, t.subtaskDone)
        assertEquals(remind, t.reminderAt)
        assertEquals(36, t.uuid.length)
    }

    @Test fun completingARepeatingTaskCreatesExactlyOneNextOccurrence() = runBlocking<Unit> {
        // Weekly on Mon/Wed/Fri, starting from a Monday.
        val monday = LocalDate.now().with(java.time.temporal.TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY)).toEpochDay()
        val rule = RecurrenceRule(Recurrence.WEEKLY, weekdays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY))
        val id = repo.create(TaskDraft("Gym", dueDate = monday, rule = rule, categoryIds = listOf(home), subtasks = listOf(SubtaskDraft(title = "Stretch"))))
        val r = repo.complete(id)!!
        assertEquals(monday + 2, r.nextDate)
        val next = get(r.nextId!!)
        assertEquals("Gym", next.title)
        assertEquals(listOf("Home"), next.categories.map { it.name })
        assertEquals(listOf("Stretch"), next.subtasks.map { it.title })
        assertFalse(next.subtasks.single().done)
        // Completing the same task again does nothing, and there is never more than one pending occurrence.
        assertEquals(null, repo.complete(id)!!.nextId)
        assertEquals(1, seriesTasks(id).count { !it.completed })
        val r2 = repo.complete(next.id)!!
        assertEquals(monday + 4, r2.nextDate)
        assertEquals(3, seriesTasks(id).size)
        assertEquals(2, seriesTasks(id).count { it.completed })
    }

    @Test fun skippingKeepsTheSeriesGoing() = runBlocking<Unit> {
        val id = repo.create(TaskDraft("Standup", dueDate = today, rule = RecurrenceRule(Recurrence.DAILY)))
        val r = repo.skip(id)!!
        assertEquals(TaskStatus.CANCELLED, get(id).status)
        assertNotNull(r.nextId)
        assertEquals(today + 1, r.nextDate)
        repo.undoFinish(r)
        assertEquals(TaskStatus.NOT_STARTED, get(id).status)
        assertEquals(1, seriesTasks(id).size)
    }

    @Test fun seriesEndsAfterCount() = runBlocking<Unit> {
        val id = repo.create(TaskDraft("Course", dueDate = today, rule = RecurrenceRule(Recurrence.DAILY, maxCount = 2)))
        val r1 = repo.complete(id)!!
        assertNotNull(r1.nextId)
        val r2 = repo.complete(r1.nextId!!)!!
        assertNull(r2.nextId)
    }

    @Test fun editThisOccurrenceOrWholeSeries() = runBlocking<Unit> {
        val id = repo.create(TaskDraft("Water plants", dueDate = today, rule = RecurrenceRule(Recurrence.DAILY), priority = Priority.LOW))
        repo.update(id, get(id).toDraft().copy(title = "Water plants (balcony)"), EditScope.THIS)
        val next1 = repo.complete(id)!!.nextId!!
        assertEquals("Water plants", get(next1).title) // template unchanged

        repo.update(next1, get(next1).toDraft().copy(title = "Water all plants", priority = Priority.HIGH), EditScope.SERIES)
        val next2 = repo.complete(next1)!!.nextId!!
        assertEquals("Water all plants", get(next2).title)
        assertEquals(Priority.HIGH, get(next2).priority)

        // Changing the rule re-anchors the series on this occurrence.
        val weekly = RecurrenceRule(Recurrence.WEEKLY)
        repo.update(next2, get(next2).toDraft().copy(rule = weekly), EditScope.SERIES)
        assertEquals(weekly, get(next2).series!!.rule)
        assertEquals(get(next2).dueDate!! + 7, repo.complete(next2)!!.nextDate)
    }

    @Test fun turningRepeatOffEndsSeriesButKeepsHistory() = runBlocking<Unit> {
        val id = repo.create(TaskDraft("Report", dueDate = today, rule = RecurrenceRule(Recurrence.WEEKLY)))
        val next = repo.complete(id)!!.nextId!!
        repo.update(next, get(next).toDraft().copy(rule = RecurrenceRule.NONE), EditScope.SERIES)
        assertNull(get(next).series)
        assertNull(get(id).series)
        assertNull(repo.complete(next)!!.nextId)
        assertEquals(2, all().size)
    }

    @Test fun deleteOccurrenceOrSeriesAndUndo() = runBlocking<Unit> {
        val id = repo.create(TaskDraft("Bins", dueDate = today, rule = RecurrenceRule(Recurrence.WEEKLY)))
        val done = id
        val pending = repo.complete(done)!!.nextId!!
        // This occurrence: the series moves on to the following date.
        val snap = repo.delete(pending, EditScope.THIS)!!
        val after = all().filter { !it.completed }
        assertEquals(1, after.size)
        assertEquals(today + 14, after.single().dueDate)
        repo.restore(snap)
        assertEquals(listOf(today + 7), all().filter { !it.completed }.map { it.dueDate })

        // Entire series: pending occurrences go, completed history stays.
        val s = repo.delete(pending, EditScope.SERIES)!!
        assertEquals(listOf(done), all().map { it.id })
        assertNull(get(done).series)
        repo.restore(s)
        assertEquals(2, all().size)
        assertNotNull(get(pending).series)
        assertEquals(get(pending).series!!.id, get(done).series!!.id)
        // Deletions are recorded for a future sync.
        assertTrue(db.tombstoneDao().getAll().isEmpty())
        repo.delete(pending, EditScope.SERIES)
        assertTrue(db.tombstoneDao().getAll().any { it.entity == "series" })
    }

    @Test fun duplicateArchiveImportantReschedule() = runBlocking<Unit> {
        val remind = System.currentTimeMillis() + 86_400_000
        val id = repo.create(TaskDraft("Plan trip", dueDate = today + 1, reminderAt = remind, categoryIds = listOf(home), subtasks = listOf(SubtaskDraft(title = "Hotel", done = true))))
        val copy = repo.duplicate(id, get(id))
        assertEquals("Plan trip", get(copy).title)
        assertEquals(listOf("Hotel"), get(copy).subtasks.map { it.title })
        assertFalse(get(copy).subtasks.single().done)
        assertTrue(get(copy).uuid != get(id).uuid)

        repo.setImportant(id, true)
        assertTrue(get(id).important)
        repo.reschedule(id, today + 3)
        assertEquals(today + 3, get(id).dueDate)
        assertEquals(remind + 2 * 86_400_000, get(id).reminderAt) // reminder moves with the date
        repo.setArchived(id, true)
        assertTrue(get(id).archived)
    }

    @Test fun subtaskEditsKeepIdsAndToggle() = runBlocking<Unit> {
        val id = repo.create(TaskDraft("Move", subtasks = listOf(SubtaskDraft(title = "Boxes"), SubtaskDraft(title = "Van"))))
        val t = get(id)
        val boxes = t.subtasks.first()
        repo.toggleSubtask(boxes.id, true)
        assertTrue(get(id).subtasks.first().done)
        val d = get(id).toDraft()
        repo.update(id, d.copy(subtasks = listOf(d.subtasks[0].copy(title = "Pack boxes"), SubtaskDraft(title = "Keys"))), EditScope.THIS)
        val after = get(id).subtasks
        assertEquals(listOf("Pack boxes", "Keys"), after.map { it.title })
        assertEquals(boxes.id, after.first().id)
        assertTrue(after.first().done)
    }

    @Test fun snoozeIsStoredAndShownAsTheNextReminder() = runBlocking<Unit> {
        val id = repo.create(TaskDraft("Call bank", dueDate = today))
        val at = System.currentTimeMillis() + 600_000
        repo.snooze(id, at)
        assertEquals(at, get(id).reminderAt)
        assertEquals(at, db.taskDao().get(id)!!.snoozeAt)
    }

    @Test fun deletingACategoryKeepsTasks() = runBlocking<Unit> {
        val id = repo.create(TaskDraft("Taxes", categoryIds = listOf(work, home)))
        repo.deleteCategory(work)
        assertEquals(listOf("Home"), get(id).categories.map { it.name })
        repo.updateCategory(home, "House", 0xFF000000, "home")
        assertEquals("House", get(id).categories.single().name)
    }

    @Test fun seedsOnlyAnEmptyDatabase() = runBlocking<Unit> {
        repo.seedIfEmpty()
        assertEquals(2, repo.categories.first().size) // categories already exist, so nothing is seeded
    }
}
