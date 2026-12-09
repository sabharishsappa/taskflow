package com.example

import com.example.model.BatterySnapshot
import com.example.model.CpuThermalSnapshot
import com.example.model.HealthInsights
import com.example.model.RamSnapshot
import com.example.model.StorageSnapshot
import com.example.model.TipSeverity
import com.example.model.TipTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HealthInsightsTest {
    private val gb = 1024L * 1024L * 1024L

    @Test
    fun healthyDeviceScoresExcellent() {
        val s = HealthInsights.summarize(
            ram = RamSnapshot(totalBytes = 8 * gb, usedBytes = 4 * gb, utilizationPercent = 50f),
            storage = StorageSnapshot(totalBytes = 128 * gb, usedBytes = 60 * gb, utilizationPercent = 47f),
            battery = BatterySnapshot(percentage = 80, temperatureCelsius = 31f),
            cpu = CpuThermalSnapshot(thermalStatusCode = 0),
            hasUsageAccess = true
        )
        assertEquals("Excellent", s.label)
        assertTrue(s.score >= 95)
        assertEquals(TipSeverity.GOOD, s.tips.single().severity)
    }

    @Test
    fun fullStorageIsFlaggedFirstAndPullsScoreDown() {
        val s = HealthInsights.summarize(
            ram = RamSnapshot(totalBytes = 8 * gb, utilizationPercent = 60f),
            storage = StorageSnapshot(totalBytes = 64 * gb, availableBytes = 2 * gb, utilizationPercent = 97f),
            battery = BatterySnapshot(percentage = 70, temperatureCelsius = 33f),
            cpu = CpuThermalSnapshot(),
            hasUsageAccess = false
        )
        assertEquals(TipTarget.STORAGE, s.tips.first().target)
        assertEquals(TipSeverity.CRITICAL, s.tips.first().severity)
        assertTrue("score was ${s.score}", s.score < 50)
        assertTrue(s.tips.any { it.target == TipTarget.SCREEN_TIME })
        assertTrue(s.tips.none { it.severity == TipSeverity.GOOD })
    }

    @Test
    fun unknownReadingsDoNotPenalise() {
        val s = HealthInsights.summarize(RamSnapshot(), StorageSnapshot(), BatterySnapshot(), CpuThermalSnapshot(), true)
        assertEquals(100, s.score)
    }

    @Test
    fun hotPhoneProducesThermalTip() {
        val s = HealthInsights.summarize(
            ram = RamSnapshot(totalBytes = 8 * gb, utilizationPercent = 40f),
            storage = StorageSnapshot(totalBytes = 64 * gb, utilizationPercent = 40f),
            battery = BatterySnapshot(percentage = 60, temperatureCelsius = 46f, isCharging = true),
            cpu = CpuThermalSnapshot(),
            hasUsageAccess = true
        )
        assertEquals(TipTarget.CPU_THERMAL, s.tips.first().target)
        assertTrue(s.score < 70)
    }
}
