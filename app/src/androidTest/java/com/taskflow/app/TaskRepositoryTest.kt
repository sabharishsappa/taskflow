package com.taskflow.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.taskflow.app.data.db.AppDatabase
import com.taskflow.app.data.repo.ActivityDraft
import com.taskflow.app.data.repo.TaskRepository
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.Recurrence
import com.taskflow.app.domain.RecurrenceUnit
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

@RunWith(AndroidJUnit4::class)
class TaskRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: TaskRepository
    private var work = 0L
    private var home = 0L

    @Before fun setUp() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        repo = TaskRepository(db, ReminderScheduler(ctx, db))
        work = repo.createCategory("Work", 0xFF0000FF)
        home = repo.createCategory("Home", 0xFF00FF00)
    }

    @After fun tearDown() = db.close()

    private suspend fun all() = repo.activities.first()
    private suspend fun get(id: Long) = all().first { it.id == id }

    @Test fun saveWithSeveralCategoriesAndReminder() = runBlocking {
        val remind = System.currentTimeMillis() + 3_600_000
        val id = repo.save(null, ActivityDraft("Plan trip", "Book flights", DateUtils.today(), 600, remind, categoryIds = listOf(work, home)))
        val a = get(id)
        assertEquals(listOf("Work", "Home"), a.categories.map { it.name })
        assertEquals(remind, a.reminderAt)
        assertEquals(600, a.dueTime)

        repo.save(id, ActivityDraft("Plan trip", categoryIds = listOf(home), reminderAt = null))
        val edited = get(id)
        assertEquals(listOf("Home"), edited.categories.map { it.name })
        assertNull(edited.reminderAt)
        assertNull(edited.dueDate)
    }

    @Test fun completingRepeatingActivityCreatesNextOne() = runBlocking {
        val today = DateUtils.today()
        val remind = System.currentTimeMillis() + 3_600_000
        val id = repo.save(null, ActivityDraft("Water plants", dueDate = today, reminderAt = remind, recurrence = Recurrence.WEEKLY, categoryIds = listOf(home)))
        val before = get(id)
        val result = repo.setCompleted(id, true)!!
        assertNotNull(result.nextId)
        assertEquals(today + 7, result.nextDate)

        val next = get(result.nextId!!)
        assertFalse(next.completed)
        assertEquals(today + 7, next.dueDate)
        assertEquals(Recurrence.WEEKLY, next.recurrence)
        assertEquals(listOf("Home"), next.categories.map { it.name })
        assertEquals(remind + 7 * 86_400_000L, next.reminderAt)
        assertTrue(get(id).completed)
        assertEquals(Recurrence.NONE, get(id).recurrence)

        // Undo puts everything back the way it was.
        repo.undoCompletion(result, before)
        assertEquals(listOf(id), all().map { it.id })
        assertFalse(get(id).completed)
        assertEquals(Recurrence.WEEKLY, get(id).recurrence)
    }

    @Test fun customRecurrence() = runBlocking {
        val today = DateUtils.today()
        val id = repo.save(null, ActivityDraft("Backup", dueDate = today, recurrence = Recurrence.CUSTOM, interval = 3, unit = RecurrenceUnit.DAY))
        val r = repo.setCompleted(id, true)!!
        assertEquals(today + 3, r.nextDate)
    }

    @Test fun completingOneOffJustCompletes() = runBlocking {
        val id = repo.save(null, ActivityDraft("Call bank"))
        val r = repo.setCompleted(id, true)!!
        assertNull(r.nextId)
        assertTrue(get(id).completed)
        assertNotNull(get(id).completedAt)
        repo.setCompleted(id, false)
        assertFalse(get(id).completed)
        assertNull(get(id).completedAt)
    }

    @Test fun deleteAndRestoreKeepsLinks() = runBlocking {
        val id = repo.save(null, ActivityDraft("Dentist", reminderAt = System.currentTimeMillis() + 60_000, categoryIds = listOf(work, home)))
        val snapshot = repo.delete(id)!!
        assertTrue(all().none { it.id == id })
        repo.restore(snapshot)
        val a = get(id)
        assertEquals(2, a.categories.size)
        assertNotNull(a.reminderAt)
    }

    @Test fun deletingCategoryKeepsActivities() = runBlocking {
        val id = repo.save(null, ActivityDraft("Taxes", categoryIds = listOf(work, home)))
        repo.deleteCategory(work)
        assertEquals(listOf("Home"), get(id).categories.map { it.name })
        repo.updateCategory(home, "House", 0xFF123456)
        assertEquals("House", get(id).categories.single().name)
    }

    @Test fun seedOnlyOnEmptyDatabase() = runBlocking {
        repo.seedIfEmpty() // categories exist already
        assertTrue(all().isEmpty())
    }
}
