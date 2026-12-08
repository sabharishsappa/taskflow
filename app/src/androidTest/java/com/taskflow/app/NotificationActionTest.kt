package com.taskflow.app

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.taskflow.app.data.repo.TaskDraft
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.Recurrence
import com.taskflow.app.domain.RecurrenceRule
import com.taskflow.app.domain.TaskStatus
import com.taskflow.app.notifications.NotificationActionReceiver
import com.taskflow.app.notifications.NotificationHelper
import com.taskflow.app.notifications.ReminderReceiver
import com.taskflow.app.notifications.ReminderScheduler
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Drives the real notification action receiver in the app, as tapping "Complete" or "Snooze" on a reminder does. */
@RunWith(AndroidJUnit4::class)
class NotificationActionTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val container get() = (ctx as TaskflowApp).container

    private fun send(action: String, id: Long) = ctx.sendBroadcast(
        Intent(action).setComponent(ComponentName(ctx, NotificationActionReceiver::class.java)).putExtra(ReminderReceiver.EXTRA_TASK_ID, id)
    )

    private suspend fun waitFor(check: suspend () -> Boolean) {
        repeat(200) { if (check()) return; delay(100) }
        assertTrue("Timed out waiting for the receiver", check())
    }

    @Test fun completeFromNotificationSchedulesNextOccurrence() = runBlocking<Unit> {
        val repo = container.repository
        val dao = container.database.taskDao()
        val id = repo.create(TaskDraft("Notification test", dueDate = DateUtils.today(), rule = RecurrenceRule(Recurrence.DAILY)))
        val task = dao.get(id)!!
        NotificationHelper.showTask(ctx, task, ReminderScheduler.KIND_REMINDER, false) // must not crash
        send(NotificationActionReceiver.ACTION_COMPLETE, id)
        waitFor { dao.get(id)?.status == TaskStatus.COMPLETED }
        val next = dao.forSeries(task.seriesId!!).filter { !it.status.isDone }
        assertEquals(1, next.size)
        assertEquals(DateUtils.today() + 1, next.single().dueDate)
        // Completing twice (e.g. a double tap) never creates a duplicate.
        send(NotificationActionReceiver.ACTION_COMPLETE, id)
        delay(500)
        assertEquals(2, dao.forSeries(task.seriesId).size)
        repo.delete(next.single().id, com.taskflow.app.domain.EditScope.SERIES)
        repo.delete(id)
    }

    @Test fun snoozeFromNotificationIsStored() = runBlocking<Unit> {
        val repo = container.repository
        val dao = container.database.taskDao()
        val id = repo.create(TaskDraft("Snooze test", dueDate = DateUtils.today()))
        val before = System.currentTimeMillis()
        send(NotificationActionReceiver.ACTION_SNOOZE, id)
        waitFor { dao.get(id)?.snoozeAt != null }
        val at = dao.get(id)!!.snoozeAt!!
        assertNotNull(at)
        assertTrue(at >= before + 4 * 60_000)
        repo.delete(id)
    }
}
