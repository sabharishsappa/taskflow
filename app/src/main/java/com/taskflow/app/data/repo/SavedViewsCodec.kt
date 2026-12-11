package com.taskflow.app.data.repo

import com.taskflow.app.domain.Grouping
import com.taskflow.app.domain.Priority
import com.taskflow.app.domain.SavedView
import com.taskflow.app.domain.SortField
import com.taskflow.app.domain.TaskFilter
import com.taskflow.app.domain.TaskQuery
import com.taskflow.app.domain.TaskStatus
import com.taskflow.app.domain.TaskView
import com.taskflow.app.domain.Timing
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Stores saved views as JSON in preferences. Unknown enum values are dropped rather than failing. */
object SavedViewsCodec {
    @Serializable
    private data class Dto(
        val id: String, val name: String, val view: String, val search: String = "", val sort: String, val grouping: String,
        val categoryIds: List<Long> = emptyList(), val dateFrom: Long? = null, val dateTo: Long? = null,
        val priorities: List<String> = emptyList(), val statuses: List<String> = emptyList(),
        val recurring: Boolean? = null, val timings: List<String> = emptyList(), val scheduled: Boolean? = null,
    )

    private val json = Json { ignoreUnknownKeys = true }

    private inline fun <reified E : Enum<E>> parse(s: String): E? = runCatching { enumValueOf<E>(s) }.getOrNull()

    fun encode(views: List<SavedView>): String = json.encodeToString(
        kotlinx.serialization.builtins.ListSerializer(Dto.serializer()),
        views.map { v ->
            val q = v.query; val f = q.filter
            Dto(
                v.id, v.name, q.view.name, q.search, q.sort.name, q.grouping.name, f.categoryIds.toList(), f.dateFrom, f.dateTo,
                f.priorities.map { it.name }, f.statuses.map { it.name }, f.recurring, f.timings.map { it.name }, f.scheduled,
            )
        },
    )

    fun decode(s: String): List<SavedView> = runCatching {
        json.decodeFromString(kotlinx.serialization.builtins.ListSerializer(Dto.serializer()), s).map { d ->
            SavedView(
                d.id, d.name,
                TaskQuery(
                    view = parse<TaskView>(d.view) ?: TaskView.ALL, search = d.search,
                    sort = parse<SortField>(d.sort) ?: SortField.DUE, grouping = parse<Grouping>(d.grouping) ?: Grouping.DATE,
                    filter = TaskFilter(
                        d.categoryIds.toSet(), d.dateFrom, d.dateTo,
                        d.priorities.mapNotNull { parse<Priority>(it) }.toSet(), d.statuses.mapNotNull { parse<TaskStatus>(it) }.toSet(),
                        d.recurring, d.timings.mapNotNull { parse<Timing>(it) }.toSet(), d.scheduled,
                    ),
                ),
            )
        }
    }.getOrDefault(emptyList())
}
