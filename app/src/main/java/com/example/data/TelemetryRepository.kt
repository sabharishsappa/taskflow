package com.example.data

import android.content.Context
import android.os.Build
import android.os.SystemClock
import com.example.data.local.BootEventEntity
import com.example.data.local.RamLensDatabase
import com.example.data.local.TelemetrySnapshotEntity
import com.example.data.local.UserPreferencesRepository
import com.example.model.BatterySnapshot
import com.example.model.CpuThermalSnapshot
import com.example.model.DeviceInfoSnapshot
import com.example.model.NetworkSnapshot
import com.example.model.PermissionMatrixItem
import com.example.model.RamSnapshot
import com.example.model.ScreenTimeSnapshot
import com.example.model.StorageSnapshot
import com.example.model.UsageDateFilter
import com.example.system.BatteryCollector
import com.example.system.CpuThermalCollector
import com.example.system.DeviceSystemCollector
import com.example.system.NetworkCollector
import com.example.system.PermissionHelper
import com.example.system.RamCollector
import com.example.system.StorageCollector
import com.example.system.UsageCollector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

data class LiveTelemetryBundle(
    val ram: RamSnapshot,
    val battery: BatterySnapshot,
    val network: NetworkSnapshot,
    val storage: StorageSnapshot,
    val cpuThermal: CpuThermalSnapshot,
    val timestampMillis: Long = System.currentTimeMillis()
)

class TelemetryRepository(private val context: Context) {

    private val database = RamLensDatabase.getInstance(context)
    private val dao = database.telemetryDao()
    val preferencesRepository = UserPreferencesRepository(context)

    private val ramCollector = RamCollector(context)
    private val batteryCollector = BatteryCollector(context)
    private val networkCollector = NetworkCollector(context)
    private val storageCollector = StorageCollector(context)
    private val usageCollector = UsageCollector(context)
    private val cpuThermalCollector = CpuThermalCollector(context)
    private val deviceSystemCollector = DeviceSystemCollector(context)

    private var lastPersistedMillis: Long = 0L

    fun observeRecentSnapshots(hoursBack: Int = 24): Flow<List<TelemetrySnapshotEntity>> {
        val since = System.currentTimeMillis() - hoursBack * 3_600_000L
        return dao.observeSnapshotsSince(since)
    }

    fun observeLatestSnapshots(limit: Int = 120): Flow<List<TelemetrySnapshotEntity>> =
        dao.observeLatestSnapshots(limit)

    fun observeSnapshotCount(): Flow<Int> = dao.observeSnapshotCount()

    fun observeBootEvents(): Flow<List<BootEventEntity>> = dao.observeBootEvents()

    suspend fun recordCurrentBootSession() = withContext(Dispatchers.IO) {
        // Round boot timestamp to nearest 60s to prevent duplicate entries from millisecond drift
        val rawBoot = System.currentTimeMillis() - SystemClock.elapsedRealtime()
        val normalizedBoot = (rawBoot / 60_000L) * 60_000L
        val event = BootEventEntity(
            bootTimestampMillis = normalizedBoot,
            recordedAtMillis = System.currentTimeMillis(),
            androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            securityPatch = Build.VERSION.SECURITY_PATCH.ifBlank { "N/A" },
            kernelVersion = System.getProperty("os.version") ?: "Unknown"
        )
        dao.insertBootEvent(event)
    }

    suspend fun sampleLiveTelemetry(
        persistIfDue: Boolean = true,
        minPersistIntervalMs: Long = 15_000L,
        historyForBatteryRate: List<TelemetrySnapshotEntity> = emptyList()
    ): LiveTelemetryBundle = withContext(Dispatchers.IO) {
        val ram = ramCollector.collect()
        val battery = batteryCollector.collect(historyForBatteryRate)
        val network = networkCollector.collect(includePerAppStats = false)
        val storage = storageCollector.collect(includeAppBreakdown = false)
        val cpuThermal = cpuThermalCollector.collect(batteryTempCelsius = battery.temperatureCelsius)
        val now = System.currentTimeMillis()

        if (persistIfDue && (now - lastPersistedMillis >= minPersistIntervalMs || lastPersistedMillis == 0L)) {
            lastPersistedMillis = now
            dao.insertSnapshot(
                TelemetrySnapshotEntity(
                    timestampMillis = now,
                    ramUsedBytes = ram.usedBytes,
                    ramTotalBytes = ram.totalBytes,
                    ramPercent = ram.utilizationPercent,
                    batteryPercent = battery.percentage,
                    batteryTempCelsius = battery.temperatureCelsius,
                    batteryVoltageMv = battery.voltageMv,
                    batteryCurrentMa = battery.currentMa,
                    isCharging = battery.isCharging,
                    downloadBytesPerSec = network.downloadBytesPerSec,
                    uploadBytesPerSec = network.uploadBytesPerSec,
                    storageUsedBytes = storage.usedBytes,
                    storageTotalBytes = storage.totalBytes,
                    cpuPercent = cpuThermal.cpuUtilizationPercent,
                    thermalStatus = cpuThermal.thermalStatusCode
                )
            )
            // Retain 7 days of local telemetry to keep SQLite database compact
            dao.pruneSnapshotsBefore(now - 7L * 86_400_000L)
        }

        LiveTelemetryBundle(
            ram = ram,
            battery = battery,
            network = network,
            storage = storage,
            cpuThermal = cpuThermal,
            timestampMillis = now
        )
    }

    suspend fun collectDetailedNetwork(): NetworkSnapshot = withContext(Dispatchers.IO) {
        networkCollector.collect(includePerAppStats = true)
    }

    suspend fun collectDetailedStorage(): StorageSnapshot = withContext(Dispatchers.IO) {
        val safUri = preferencesRepository.preferences.first().inspectedFolderUri
        storageCollector.collect(includeAppBreakdown = true, inspectedFolderUriString = safUri)
    }

    suspend fun collectScreenTime(
        filter: UsageDateFilter,
        customStartMillis: Long? = null,
        customEndMillis: Long? = null
    ): ScreenTimeSnapshot = withContext(Dispatchers.IO) {
        usageCollector.collect(filter, customStartMillis, customEndMillis)
    }

    suspend fun collectDeviceInfo(
        socInfo: String,
        batteryTech: String
    ): DeviceInfoSnapshot = withContext(Dispatchers.IO) {
        deviceSystemCollector.collect(socInfo = socInfo, batteryTech = batteryTech)
    }

    suspend fun buildPermissionMatrix(): List<PermissionMatrixItem> = withContext(Dispatchers.IO) {
        val hasSaf = preferencesRepository.preferences.first().inspectedFolderUri != null
        PermissionHelper.buildPermissionMatrix(context, hasSafFolder = hasSaf)
    }

    suspend fun clearTelemetryHistory() = withContext(Dispatchers.IO) {
        dao.clearSnapshots()
    }
}
