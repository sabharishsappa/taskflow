package com.taskflow.app.data.repo

import com.taskflow.app.data.db.CategoryEntity
import com.taskflow.app.domain.DateUtils
import com.taskflow.app.domain.Priority
import com.taskflow.app.domain.TaskStatus
import java.time.LocalDate

object SampleData {

    fun defaultCategories(): List<CategoryEntity> = listOf(
        CategoryEntity(name = "Work", color = 0xFF4F5BD5, icon = "work", position = 0),
        CategoryEntity(name = "Personal", color = 0xFF8B5CF6, icon = "person", position = 1),
        CategoryEntity(name = "Finance", color = 0xFF10B981, icon = "wallet", position = 2),
        CategoryEntity(name = "Family", color = 0xFFF97316, icon = "family", position = 3),
        CategoryEntity(name = "Health", color = 0xFFEF4444, icon = "health", position = 4),
        CategoryEntity(name = "Shopping", color = 0xFFEC4899, icon = "shopping", position = 5),
        CategoryEntity(name = "Learning", color = 0xFF0EA5E9, icon = "school", position = 6),
        CategoryEntity(name = "Others", color = 0xFF64748B, icon = "category", position = 7),
    )

    private data class Seed(
        val title: String,
        val notes: String,
        val category: String,
        val dayOffset: Long?,
        val time: Int?,
        val priority: Priority,
        val status: TaskStatus,
        val subtasks: List<Pair<String, Boolean>> = emptyList(),
        val reminderMinutesBefore: Int? = null,
    )

    suspend fun seed(repo: TaskRepository, cats: Map<String, CategoryEntity>) {
        val today = LocalDate.now()
        val seeds = listOf(
            Seed("Finalize Q1 product roadmap", "Align priorities with design and engineering leads before the planning review.",
                "Work", 0, 16 * 60, Priority.URGENT, TaskStatus.IN_PROGRESS,
                listOf("Collect feature requests" to true, "Score initiatives by impact" to true, "Draft roadmap slides" to true,
                    "Review with engineering" to false, "Share with leadership" to false), 30),
            Seed("Prepare client presentation", "Northwind account renewal. Highlight adoption metrics and new integrations.",
                "Work", 1, 10 * 60 + 30, Priority.HIGH, TaskStatus.NOT_STARTED,
                listOf("Pull usage analytics" to false, "Design deck outline" to false, "Rehearse talking points" to false), 60),
            Seed("Pay credit card bill", "Statement balance due. Check for the annual fee waiver.",
                "Finance", -1, 18 * 60, Priority.HIGH, TaskStatus.NOT_STARTED),
            Seed("File quarterly tax estimate", "Use last quarter's figures and the updated deductions sheet.",
                "Finance", 9, null, Priority.MEDIUM, TaskStatus.NOT_STARTED,
                listOf("Gather invoices" to true, "Update income spreadsheet" to false, "Submit payment" to false)),
            Seed("Morning run, 5 km", "Easy pace, keep heart rate in zone 2.", "Health", 0, 7 * 60, Priority.MEDIUM, TaskStatus.COMPLETED),
            Seed("Book annual health check-up", "Ask about blood work and the eye exam.", "Health", 3, 11 * 60, Priority.MEDIUM, TaskStatus.NOT_STARTED, reminderMinutesBefore = 1440),
            Seed("Plan Mom's birthday dinner", "Reserve a table for 8 and order the cake.",
                "Family", 6, 19 * 60, Priority.HIGH, TaskStatus.IN_PROGRESS,
                listOf("Shortlist restaurants" to true, "Confirm guest list" to false, "Order cake" to false, "Buy gift" to false)),
            Seed("Weekly grocery run", "", "Shopping", 0, 18 * 60 + 30, Priority.LOW, TaskStatus.NOT_STARTED,
                listOf("Vegetables and fruit" to false, "Oat milk" to false, "Coffee beans" to false, "Olive oil" to false)),
            Seed("Complete Kotlin coroutines course", "Modules 4 to 6: flows, channels and structured concurrency.",
                "Learning", 14, null, Priority.MEDIUM, TaskStatus.IN_PROGRESS,
                listOf("Module 4: Flows" to true, "Module 5: Channels" to false, "Module 6: Testing" to false)),
            Seed("Read \"Deep Work\" chapters 3-4", "", "Learning", 2, 21 * 60, Priority.LOW, TaskStatus.NOT_STARTED),
            Seed("Renew passport", "Photos are ready. Fill in the online form.", "Personal", -3, null, Priority.URGENT, TaskStatus.ON_HOLD),
            Seed("Organize home office", "Cable management and a new shelf.", "Personal", 5, null, Priority.LOW, TaskStatus.NOT_STARTED),
            Seed("Code review: payments refactor", "Focus on error handling and idempotency keys.", "Work", -1, 15 * 60, Priority.HIGH, TaskStatus.COMPLETED),
            Seed("Team 1:1s", "Career growth conversations this cycle.", "Work", 2, 14 * 60, Priority.MEDIUM, TaskStatus.NOT_STARTED,
                listOf("Priya" to false, "Marcus" to false, "Elena" to false)),
            Seed("Cancel unused streaming subscription", "", "Finance", -2, null, Priority.LOW, TaskStatus.COMPLETED),
            Seed("Call the plumber", "Kitchen sink leaking slowly.", "Others", 1, 9 * 60, Priority.MEDIUM, TaskStatus.NOT_STARTED),
            Seed("Research summer vacation options", "Portugal or Japan. Compare flights and budget.", "Personal", 21, null, Priority.LOW, TaskStatus.NOT_STARTED),
            Seed("Update portfolio website", "", "Personal", null, null, Priority.LOW, TaskStatus.NOT_STARTED),
            Seed("Yoga session", "", "Health", -4, 7 * 60, Priority.LOW, TaskStatus.COMPLETED),
            Seed("Submit expense report", "November travel receipts.", "Work", -5, null, Priority.MEDIUM, TaskStatus.COMPLETED),
        )
        val now = System.currentTimeMillis()
        seeds.forEach { s ->
            val date = s.dayOffset?.let { today.plusDays(it).toEpochDay() }
            val reminders = if (date != null && s.reminderMinutesBefore != null) {
                val at = DateUtils.dueNotifyInstant(date, s.time, 9 * 60) - s.reminderMinutesBefore * 60_000L
                if (at > now) listOf(at) else emptyList()
            } else emptyList()
            repo.createTask(
                TaskDraft(
                    title = s.title, description = s.notes, categoryId = cats[s.category]?.id,
                    dueDate = date, dueTime = s.time, priority = s.priority, status = s.status, reminders = reminders,
                    subtasks = s.subtasks.map { SubtaskDraft(title = it.first, done = it.second) },
                    completedAt = if (s.status == TaskStatus.COMPLETED && date != null) minOf(now, DateUtils.dueNotifyInstant(date, s.time, 12 * 60)) else null,
                )
            )
        }
    }
}
