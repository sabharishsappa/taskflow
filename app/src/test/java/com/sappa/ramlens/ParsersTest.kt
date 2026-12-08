package com.sappa.ramlens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ParsersTest {

    @Test fun sizeValues() {
        assertEquals(46080L, SystemParsers.parseSizeKb("45MB"))
        assertEquals(1258291L, SystemParsers.parseSizeKb("1.2GB"))
        assertEquals(900L, SystemParsers.parseSizeKb("900KB"))
        assertEquals(0L, SystemParsers.parseSizeKb("0.00"))
        assertEquals(1258291L, SystemParsers.parseSizeKb("1,2GB")) // comma decimal locales
        assertNull(SystemParsers.parseSizeKb("n/a"))
    }

    private val sample = """
ACTIVITY MANAGER RUNNING PROCESSES (dumpsys activity processes)
  All known processes:
  *PERS* UID 1000 ProcessRecord{d2b1c3 612:system/1000}
    user #0 uid=1000 gids={1001, 1002}
    packageList={android, com.android.providers.settings}
    pid=612 lastActivityTime=-1h2m
    lastPss=210MB lastSwapPss=12MB lastCachedPss=0.00 lastCachedSwapPss=0.00 lastRss=380MB
    oom adj: max=-900 curRaw=-900 setRaw=-900 cur=-900 set=-900
  *APP* UID 10142 ProcessRecord{a1b2c3 4211:com.example.chat/u0a142}
    user #0 uid=10142 gids={50142, 20142, 9997}
    packageList={com.example.chat}
    lastPss=312MB lastSwapPss=4.1MB lastCachedPss=0.00 lastCachedSwapPss=0.00 lastRss=520MB
    oom adj: max=1001 curRaw=0 setRaw=0 cur=0 set=0
  *APP* UID 10142 ProcessRecord{a1b2c4 4300:com.example.chat:push/u0a142}
    packageList={com.example.chat}
    lastPss=40MB lastSwapPss=0.00 lastRss=90MB
    oom adj: max=1001 curRaw=500 setRaw=500 cur=500 set=500
  *APP* UID 10150 ProcessRecord{a1b2c5 5000:com.example.new/u0a150}
    packageList={com.example.new}
    oom adj: max=1001 curRaw=900 setRaw=900 cur=900 set=900

  Process LRU list (sorted by oom_adj, 3 total, non-act at 0, non-svc at 0):
    PERS #2: sys    F/ /PER  LCMNFUA  t: 0 612:system/1000 (fixed)
""".trimIndent()

    @Test fun activityProcesses() {
        val recs = SystemParsers.parseActivityProcesses(sample.lineSequence())
        assertEquals(4, recs.size)
        val sys = recs[0]
        assertEquals("system", sys.processName)
        assertEquals(210L * 1024, sys.pssKb)
        assertEquals(-900, sys.oomAdj)
        assertTrue(sys.persistent)
        assertEquals(listOf("android", "com.android.providers.settings"), sys.packages)
        val chat = recs[1]
        assertEquals(4211, chat.pid)
        assertEquals(10142, chat.uid)
        assertEquals(312L * 1024, chat.pssKb)
        assertEquals(520L * 1024, chat.rssKb)
        assertEquals(0, chat.oomAdj)
        assertEquals("com.example.chat:push", recs[2].processName)
        assertEquals(500, recs[2].oomAdj)
        assertEquals(-1L, recs[3].pssKb) // not yet measured: must not be invented
        assertEquals("com.example.chat", AppCatalogPure.packageOf("com.example.chat:push", emptyList()))
    }

    @Test fun states() {
        assertEquals("System", SystemParsers.stateFor(-900, false))
        assertEquals("Foreground", SystemParsers.stateFor(0, false))
        assertEquals("Visible", SystemParsers.stateFor(100, false))
        assertEquals("Service", SystemParsers.stateFor(500, false))
        assertEquals("Cached", SystemParsers.stateFor(955, false))
    }

    @Test fun batteryStats() {
        val text = """
Statistics since last charge:
  System starts: 0, currently on battery: true
  Estimated power use (mAh):
    Capacity: 4500, Computed drain: 812, actual drain: 790-830
    Global
      screen: 250 apps: 250 duration: 3h 1m
    UID u0a142: 120.5 fg: 100.1 bg: 20.4 ( cpu=80.2 wifi=12.1 )
    UID 1000: 95.2 ( cpu=60.1 )
    UID u0a150: 3.25 ( cpu=3.25 )
    UID u0i12: 1.0 ( cpu=1.0 )

  All kernel wake locks:
""".trimIndent()
        val r = SystemParsers.parseBatteryStats(text.lineSequence())
        assertEquals(4500.0, r.capacityMah!!, 0.01)
        assertEquals(812.0, r.computedDrainMah!!, 0.01)
        assertEquals(3, r.entries.size)
        assertEquals(10142, r.entries[0].uid)
        assertEquals(120.5, r.entries[0].mah, 0.001)
        assertEquals(1000, r.entries[1].uid)
    }

    @Test fun uids() {
        assertEquals(10123, SystemParsers.parseUid("u0a123"))
        assertEquals(1010005, SystemParsers.parseUid("u10a5"))
        assertEquals(1000, SystemParsers.parseUid("1000"))
        assertNull(SystemParsers.parseUid("u0i5"))
    }

    @Test fun meminfo() {
        val m = MemoryReader.parseMeminfo("MemTotal:        7812345 kB\nMemFree:          123456 kB\nMemAvailable:    3000000 kB\n")
        assertEquals(7812345L, m["MemTotal"])
        assertEquals(123456L, m["MemFree"])
    }

    @Test fun marketedSize() {
        val gib = 1024L * 1024 * 1024
        assertEquals(8 * gib, MemoryReader.roundToMarketedSize((7.4 * gib).toLong()))
        assertEquals(12 * gib, MemoryReader.roundToMarketedSize((11.2 * gib).toLong()))
    }

    @Test fun hourSplit() {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.clear(); cal.set(2026, 0, 1, 9, 40, 0)
        val start = cal.timeInMillis
        val end = start + 50 * 60_000L // 9:40 -> 10:30
        val b = LongArray(24)
        UsageInsights.splitIntoHours(start, end, b, Calendar.getInstance(TimeZone.getTimeZone("UTC")))
        assertEquals(20 * 60_000L, b[9])
        assertEquals(30 * 60_000L, b[10])
    }
}

/** Mirror of AppCatalog.packageOf without Android dependencies. */
object AppCatalogPure {
    fun packageOf(processName: String, packages: List<String>): String =
        packages.firstOrNull() ?: processName.substringBefore(':')
}
