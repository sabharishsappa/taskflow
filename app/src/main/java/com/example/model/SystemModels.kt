package com.example.model

enum class DataProvenance(val badge: String, val explanation: String) {
    MEASURED("MEASURED", "Directly read from Android kernel or hardware sensor APIs."),
    OS_STATS("OS STATS", "Reported by Android system aggregation services."),
    ESTIMATED("ESTIMATED", "Derived locally from measured hardware deltas or history."),
    RESTRICTED("RESTRICTED", "Restricted by Android SELinux or OEM firmware; never fabricated.")
}

data class MemorySegment(
    val id: String,
    val label: String,
    val packageName: String?,
    val bytes: Long,
    val colorIndex: Int,
    val isSystemOrKernel: Boolean = false
)

data class RamSnapshot(
    val totalBytes: Long = 0L,
    val availableBytes: Long = 0L,
    val usedBytes: Long = 0L,
    val utilizationPercent: Float = 0f,
    val lowMemory: Boolean = false,
    val lowMemoryThresholdBytes: Long = 0L,
    val cachedBytes: Long? = null,
    val buffersBytes: Long? = null,
    val swapTotalBytes: Long? = null,
    val swapUsedBytes: Long? = null,
    val kernelSlabBytes: Long? = null,
    val appProcessSegments: List<MemorySegment> = emptyList(),
    val systemMemoryBytes: Long = 0L,
    val processVisibilityNote: String = ""
)

data class BatterySnapshot(
    val percentage: Int = 0,
    val isCharging: Boolean = false,
    val statusLabel: String = "Unknown",
    val chargingSource: String = "Battery",
    val temperatureCelsius: Float = 0f,
    val voltageMv: Int = 0,
    val currentMa: Float? = null,
    val averageCurrentMa: Float? = null,
    val powerWatts: Float? = null,
    val chargeCounterMah: Float? = null,
    val technology: String = "Unknown",
    val osHealthLabel: String = "Unknown",
    val cycleCount: Int? = null,
    val estimatedRatePercentPerHour: Float? = null,
    val healthTransparencyNote: String = ""
)

data class AppNetworkUsage(
    val appName: String,
    val packageName: String,
    val wifiBytes: Long,
    val mobileBytes: Long
) {
    val totalBytes: Long get() = wifiBytes + mobileBytes
}

data class NetworkSnapshot(
    val downloadBytesPerSec: Long = 0L,
    val uploadBytesPerSec: Long = 0L,
    val connectionType: String = "Offline",
    val isConnected: Boolean = false,
    val isMetered: Boolean = false,
    val totalRxBytesSinceBoot: Long = 0L,
    val totalTxBytesSinceBoot: Long = 0L,
    val mobileRxBytesSinceBoot: Long = 0L,
    val mobileTxBytesSinceBoot: Long = 0L,
    val wifiLinkSpeedMbps: Int? = null,
    val wifiFrequencyMhz: Int? = null,
    val wifiRssiDbm: Int? = null,
    val osLinkDownstreamKbps: Int? = null,
    val osLinkUpstreamKbps: Int? = null,
    val perAppUsage: List<AppNetworkUsage> = emptyList(),
    val hasUsagePermission: Boolean = false
)

data class StorageCategoryItem(
    val name: String,
    val bytes: Long,
    val colorIndex: Int,
    val provenance: DataProvenance,
    val detail: String = ""
)

data class AppStorageItem(
    val appName: String,
    val packageName: String,
    val appBytes: Long,
    val dataBytes: Long,
    val cacheBytes: Long
) {
    val totalBytes: Long get() = appBytes + dataBytes + cacheBytes
}

data class InspectedFileItem(
    val name: String,
    val sizeBytes: Long,
    val mimeType: String,
    val category: String
)

data class StorageSnapshot(
    val totalBytes: Long = 0L,
    val availableBytes: Long = 0L,
    val usedBytes: Long = 0L,
    val utilizationPercent: Float = 0f,
    val categories: List<StorageCategoryItem> = emptyList(),
    val largestApps: List<AppStorageItem> = emptyList(),
    val inspectedFolderLabel: String? = null,
    val inspectedFiles: List<InspectedFileItem> = emptyList(),
    val inspectedCategoryBytes: Map<String, Long> = emptyMap(),
    val hasUsagePermission: Boolean = false,
    val scopedStorageNote: String = ""
)

enum class UsageDateFilter(val label: String) {
    TODAY("Today"),
    YESTERDAY("Yesterday"),
    LAST_7_DAYS("7 Days"),
    LAST_30_DAYS("30 Days"),
    CUSTOM("Custom")
}

data class AppUsageItem(
    val appName: String,
    val packageName: String,
    val foregroundTimeMillis: Long,
    val launchCount: Int,
    val lastTimeUsedMillis: Long
)

data class DailyUsageBar(
    val label: String,
    val totalMillis: Long
)

data class ScreenTimeSnapshot(
    val hasPermission: Boolean = false,
    val filter: UsageDateFilter = UsageDateFilter.TODAY,
    val customStartMillis: Long? = null,
    val customEndMillis: Long? = null,
    val totalScreenTimeMillis: Long = 0L,
    val totalLaunches: Int = 0,
    val screenUnlockCount: Int? = null,
    val topApps: List<AppUsageItem> = emptyList(),
    val dailyTrend: List<DailyUsageBar> = emptyList()
)

data class CpuCoreInfo(
    val coreIndex: Int,
    val currentFreqKhz: Long?,
    val minFreqKhz: Long?,
    val maxFreqKhz: Long?
)

data class ThermalSensorReading(
    val name: String,
    val valueText: String,
    val provenance: DataProvenance
)

data class CpuThermalSnapshot(
    val socName: String = "Unknown",
    val architecture: String = "Unknown",
    val supportedAbis: String = "",
    val coreCount: Int = 0,
    val cpuUtilizationPercent: Float? = null,
    val cpuUtilizationNote: String = "",
    val cores: List<CpuCoreInfo> = emptyList(),
    val coresFrequencyRestricted: Boolean = false,
    val thermalStatusCode: Int = 0,
    val thermalStatusLabel: String = "Nominal",
    val thermalHeadroom: Float? = null,
    val temperatureReadings: List<ThermalSensorReading> = emptyList()
)

data class SensorSummary(
    val name: String,
    val vendor: String,
    val typeLabel: String,
    val powerMa: Float
)

data class DeviceInfoSnapshot(
    val manufacturer: String = "",
    val model: String = "",
    val deviceCode: String = "",
    val androidVersion: String = "",
    val apiLevel: Int = 0,
    val securityPatch: String = "",
    val buildId: String = "",
    val kernelVersion: String = "",
    val socInfo: String = "",
    val ramCapacityBytes: Long = 0L,
    val displayResolution: String = "",
    val displayDensityDpi: Int = 0,
    val refreshRateHz: Float = 60f,
    val brightnessPercent: Int? = null,
    val batteryTech: String = "",
    val uptimeMillis: Long = 0L,
    val awakeMillis: Long = 0L,
    val bootTimestampMillis: Long = 0L,
    val wifiStateLabel: String = "",
    val bluetoothStateLabel: String = "",
    val sensors: List<SensorSummary> = emptyList()
)

data class PermissionMatrixItem(
    val title: String,
    val permissionKey: String,
    val isGranted: Boolean,
    val isRequiredForCore: Boolean,
    val purpose: String,
    val modulesAffected: String
)
