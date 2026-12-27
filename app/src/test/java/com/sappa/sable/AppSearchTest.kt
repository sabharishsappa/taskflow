package com.sappa.sable

import com.sappa.sable.apps.AppSearch
import com.sappa.sable.apps.AppSorter
import com.sappa.sable.model.Usage
import com.sappa.sable.model.DrawerSort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSearchTest {
    private val apps = AppSorter.byName(
        listOf("Google Maps", "Gmail", "YouTube", "Calendar", "Camera", "Écran", "WhatsApp", "తెలుగు", "2048")
            .map { app(it) },
    )

    private fun find(query: String) = AppSearch.filter(apps, query).map { it.label }

    @Test fun `ignores case and surrounding spaces`() = assertEquals(listOf("Gmail"), find("  GMAIL "))

    @Test fun `finds part of a name`() = assertEquals(listOf("WhatsApp"), find("sapp"))

    @Test fun `finds a later word`() = assertEquals(listOf("Google Maps"), find("map"))

    @Test fun `names that start with the text come before names that contain it`() =
        assertEquals(listOf("Calendar", "Camera"), find("ca").take(2))

    @Test fun `finds initials`() = assertEquals("Google Maps", find("gm").last())

    @Test fun `ignores accents`() = assertEquals(listOf("Écran"), find("ecran"))

    @Test fun `ignores missing or extra spaces`() {
        assertEquals(listOf("YouTube"), find("you tube"))
        assertEquals(listOf("Google Maps"), find("googlemaps"))
    }

    @Test fun `finds other scripts`() = assertEquals(listOf("తెలుగు"), find("తెలు"))

    @Test fun `blank text keeps every app`() = assertEquals(apps.size, find("  ").size)

    @Test fun `symbols alone match nothing by accident`() = assertTrue(find("&&").isEmpty())

    @Test fun `a renamed app is found by both names`() {
        val renamed = listOf(app("Chat", original = "WhatsApp"))
        assertEquals(1, AppSearch.filter(renamed, "chat").size)
        assertEquals(1, AppSearch.filter(renamed, "whats").size)
    }

    @Test fun `sorting by name puts accents with their letter`() {
        val names = apps.map { it.label }
        assertTrue(names.indexOf("Écran") in names.indexOf("Camera")..names.indexOf("Gmail"))
    }

    @Test fun `index letters group digits and accents`() {
        assertEquals("#", AppSorter.indexLetter("2048"))
        assertEquals("E", AppSorter.indexLetter("Écran"))
        assertEquals("త", AppSorter.indexLetter("తెలుగు"))
    }

    @Test fun `custom order puts new apps last`() {
        val order = listOf(apps[3].key, apps[1].key)
        val sorted = AppSorter.sort(apps, DrawerSort.CUSTOM, order, emptyMap(), 0L)
        assertEquals(order, sorted.take(2).map { it.key })
        assertEquals(apps.size, sorted.size)
    }

    @Test fun `old habits fade`() {
        val week = 7 * 24 * 60 * 60 * 1000L
        val old = Usage(4f, 0L)
        assertEquals(2f, old.decayed(week), 0.001f)
        assertEquals(3f, old.launchedAt(week).score, 0.001f)
        // A clock set backwards must not inflate the count.
        assertEquals(4f, old.decayed(-week), 0.001f)
    }
}
