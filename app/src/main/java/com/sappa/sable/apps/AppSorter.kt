package com.sappa.sable.apps

import com.sappa.sable.model.AppEntry
import com.sappa.sable.model.AppKey
import com.sappa.sable.model.DrawerSort
import com.sappa.sable.model.Usage
import java.text.Collator

object AppSorter {

    /** Alphabetical in the phone's language, so that accented letters land where people expect. */
    fun byName(apps: List<AppEntry>): List<AppEntry> {
        val collator = Collator.getInstance().apply { strength = Collator.SECONDARY }
        return apps.map { it to collator.getCollationKey(it.label) }
            .sortedWith(compareBy({ it.second }, { it.first.isOtherProfile }))
            .map { it.first }
    }

    /** Applies the drawer's order to [apps], which must already be sorted by name. */
    fun sort(
        apps: List<AppEntry>,
        sort: DrawerSort,
        order: List<AppKey>,
        usage: Map<AppKey, Usage>,
        now: Long,
    ): List<AppEntry> = when (sort) {
        DrawerSort.NAME -> apps
        DrawerSort.NAME_REVERSED -> apps.asReversed().toList()
        DrawerSort.MOST_USED -> apps.sortedByDescending { usage[it.key]?.decayed(now) ?: 0f }
        DrawerSort.NEWEST -> apps.sortedByDescending { it.installedAt }
        DrawerSort.CUSTOM -> {
            // Apps installed after the order was saved go to the end, by name.
            val position = order.withIndex().associate { it.value to it.index }
            apps.sortedBy { position[it.key] ?: Int.MAX_VALUE }
        }
    }

    fun recent(apps: List<AppEntry>, usage: Map<AppKey, Usage>, count: Int): List<AppEntry> =
        apps.filter { it.key in usage }.sortedByDescending { usage.getValue(it.key).lastUsed }.take(count)

    fun frequent(apps: List<AppEntry>, usage: Map<AppKey, Usage>, now: Long, count: Int): List<AppEntry> =
        apps.filter { it.key in usage }.sortedByDescending { usage.getValue(it.key).decayed(now) }.take(count)

    /** The index letter for [label]. Everything that isn't a letter shares '#'. */
    fun indexLetter(label: String): String {
        val first = SearchText.normalise(label).firstOrNull() ?: return "#"
        return if (first.isLetter()) first.uppercase() else "#"
    }
}
