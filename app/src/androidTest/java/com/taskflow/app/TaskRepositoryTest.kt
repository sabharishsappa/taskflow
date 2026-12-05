package com.taskflow.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.taskflow.app.data.db.AppDatabase
import com.taskflow.app.data.repo.SettingsRepository
import com.taskflow.app.data.repo.SubtaskDraft
import com.taskflow.app.data.repo.TaskDraft
import com.taskflow.app.data.repo.TaskRepository
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.Priority
import com.taskflow.app.domain.SortField
import com.taskflow.app.domain.SortOption
import com.taskflow.app.domain.TaskFilter
import com.taskflow.app.domain.TaskQuery
import com.taskflow.app.domain.TaskStatus
import com.taskflow.app.domain.TimingFilter
import com.taskflow.app.notifications.ReminderScheduler
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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

    @Before fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        repo = TaskRepository(db, ReminderScheduler(ctx, db, SettingsRepository(ctx)))
        runBlocking { repo.ensureDefaultCategories() }
    }

    @After fun tearDown() = db.close()

    private suspend fun item(id: Long) = repo.tasks.first().first { it.id == id }

    @Test fun createWithSubtasksComputesProgress() = runBlocking {
        val id = repo.createTask(TaskDraft("Launch", subtasks = listOf(SubtaskDraft(title = "A", done = true), SubtaskDraft(title = "B"), SubtaskDraft(title = "C"))))
        val t = item(id)
        assertEquals(3, t.subtaskTotal)
        assertEquals(1, t.subtaskDone)
        assertEquals(1f / 3, t.progress, 0.001f)
    }

    @Test fun completingSubtaskMovesParentToInProgressAndCompletingParentCompletesAll() = runBlocking {
        val id = repo.createTask(TaskDraft("Parent", subtasks = listOf(SubtaskDraft(title = "A"), SubtaskDraft(title = "B"))))
        val kids = repo.getChildren(id)
        repo.setStatus(kids[0].id, TaskStatus.COMPLETED)
        assertEquals(TaskStatus.IN_PROGRESS, item(id).status)
        repo.setStatus(id, TaskStatus.COMPLETED)
        assertTrue(repo.getChildren(id).all { it.status == TaskStatus.COMPLETED })
        assertNotNull(item(id).completedAt)
        // Reopening a subtask reopens the parent.
        repo.setStatus(kids[1].id, TaskStatus.NOT_STARTED)
        assertEquals(TaskStatus.IN_PROGRESS, item(id).status)
    }

    @Test fun nestedSubtasks() = runBlocking {
        val root = repo.createTask(TaskDraft("Root"))
        val child = repo.addSubtask(root, "Child")!!
        val grandchild = repo.addSubtask(child, "Grandchild")!!
        assertEquals(child, item(grandchild).parentId)
        assertEquals(1, item(child).subtaskTotal)
        assertEquals(1, item(root).subtaskTotal)
    }

    @Test fun editDiffsSubtasksAndLogsActivity() = runBlocking {
        val id = repo.createTask(TaskDraft("Draft", subtasks = listOf(SubtaskDraft(title = "Keep"), SubtaskDraft(title = "Drop"))))
        val kids = repo.getChildren(id)
        repo.updateTask(id, TaskDraft("Final", priority = Priority.URGENT, dueDate = DateUtils.today(),
            subtasks = listOf(SubtaskDraft(kids[0].id, "Keep renamed", true), SubtaskDraft(title = "New"))))
        val after = repo.getChildren(id)
        assertEquals(listOf("Keep renamed", "New"), after.map { it.title })
        assertEquals(TaskStatus.COMPLETED, after[0].status)
        val t = item(id)
        assertEquals("Final", t.title)
        assertEquals(Priority.URGENT, t.priority)
        val log = repo.observeActivity(id).first().map { it.message }
        assertTrue(log.any { it.startsWith("Priority changed") })
        assertTrue(log.any { it.startsWith("Due date set") })
    }

    @Test fun deleteAndUndoRestoresWholeTree() = runBlocking {
        val id = repo.createTask(TaskDraft("Tree", subtasks = listOf(SubtaskDraft(title = "Leaf")), reminders = listOf(System.currentTimeMillis() + 3_600_000)))
        val snapshot = repo.delete(id)!!
        assertNull(repo.getTask(id))
        assertTrue(repo.getChildren(id).isEmpty())
        repo.restore(snapshot)
        assertEquals(1, item(id).subtaskTotal)
        assertEquals(1, item(id).reminderCount)
    }

    @Test fun duplicateCopiesSubtasks() = runBlocking {
        val id = repo.createTask(TaskDraft("Original", subtasks = listOf(SubtaskDraft(title = "S1"), SubtaskDraft(title = "S2"))))
        val copy = repo.duplicate(id)!!
        assertEquals("Original (copy)", item(copy).title)
        assertEquals(2, item(copy).subtaskTotal)
    }

    @Test fun archiveRescheduleAndReorder() = runBlocking {
        val id = repo.createTask(TaskDraft("Archive me", subtasks = listOf(SubtaskDraft(title = "1"), SubtaskDraft(title = "2"), SubtaskDraft(title = "3"))))
        repo.setArchived(id, true)
        assertTrue(item(id).archived)
        repo.reschedule(id, DateUtils.today() + 3, 600)
        assertEquals(DateUtils.today() + 3, item(id).dueDate)
        val kids = repo.getChildren(id)
        repo.reorderSubtasks(id, kids.map { it.id }.reversed())
        assertEquals(listOf("3", "2", "1"), repo.getChildren(id).map { it.title })
    }

    @Test fun filtersAndSortingOverRealData() = runBlocking {
        val today = DateUtils.today()
        repo.createTask(TaskDraft("Overdue", dueDate = today - 2, priority = Priority.HIGH))
        repo.createTask(TaskDraft("Today", dueDate = today, dueTime = 23 * 60 + 59))
        repo.createTask(TaskDraft("Later", dueDate = today + 4, priority = Priority.URGENT))
        val all = repo.tasks.first()
        assertEquals(listOf("Overdue"), TaskQuery.apply(all, TaskFilter(timing = TimingFilter.OVERDUE), SortOption()).map { it.title })
        assertEquals("Later", TaskQuery.apply(all, TaskFilter(), SortOption(SortField.PRIORITY, false)).first().title)
    }

    @Test fun deletingCategoryKeepsTasks() = runBlocking {
        val cat = repo.createCategory("Temp", 0xFF000000, "star")
        val id = repo.createTask(TaskDraft("Has category", categoryId = cat))
        repo.deleteCategory(cat)
        assertNull(item(id).category)
    }
}
