package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.RamLensApplication
import com.example.data.local.AppThemeMode
import com.example.data.local.BootEventEntity
import com.example.data.local.NotificationLayoutStyle
import com.example.data.local.TelemetrySnapshotEntity
import com.example.data.local.UserPreferences
import com.example.model.BatterySnapshot
import com.example.model.CpuThermalSnapshot
import com.example.model.DeviceInfoSnapshot
import com.example.model.NetworkSnapshot
import com.example.model.PermissionMatrixItem
import com.example.model.RamSnapshot
import com.example.model.ScreenTimeSnapshot
import com.example.model.StorageSnapshot
import com.example.model.UsageDateFilter
import com.example.service.SystemMonitorService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class SystemUiState(
    val isLoadingInitial: Boolean = true,
    val ram: RamSnapshot = RamSnapshot(),
    val battery: BatterySnapshot = BatterySnapshot(),
    val network: NetworkSnapshot = NetworkSnapshot(),
    val storage: StorageSnapshot = StorageSnapshot(),
    val cpuThermal: CpuThermalSnapshot = CpuThermalSnapshot(),
    val todayScreenTime: ScreenTimeSnapshot = ScreenTimeSnapshot(),
    val filteredScreenTime: ScreenTimeSnapshot = ScreenTimeSnapshot(),
    val deviceInfo: DeviceInfoSnapshot = DeviceInfoSnapshot(),
    val permissionMatrix: List<PermissionMatrixItem> = emptyList(),
    val isRefreshingDetails: Boolean = false,
    val lastUpdatedMillis: Long = 0L
)

class SystemMonitorViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = (application as RamLensApplication).telemetryRepository

    private val _uiState = MutableStateFlow(SystemUiState())
    val uiState: StateFlow<SystemUiState> = _uiState.asStateFlow()

    val preferences: StateFlow<UserPreferences> = repository.preferencesRepository.preferences
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = UserPreferences()
        )

    val telemetryHistory: StateFlow<List<TelemetrySnapshotEntity>> = repository
        .observeLatestSnapshots(limit = 240)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val snapshotCount: StateFlow<Int> = repository.observeSnapshotCount()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = 0
        )

    val bootHistory: StateFlow<List<BootEventEntity>> = repository.observeBootEvents()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private var pollingJob: Job? = null
    private var currentUsageFilter: UsageDateFilter = UsageDateFilter.TODAY
    private var customUsageStart: Long? = null
    private var customUsageEnd: Long? = null

    init {
        viewModelScope.launch {
            repository.recordCurrentBootSession()
            refreshAllModules()
        }
        startLivePolling()
    }

    fun setForegroundActive(active: Boolean) {
        if (active) {
            if (pollingJob?.isActive != true) {
                startLivePolling()
            }
        } else {
            pollingJob?.cancel()
            pollingJob = null
        }
    }

    private fun startLivePolling() {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            while (isActive) {
                val intervalSec = preferences.value.refreshIntervalSeconds.coerceIn(2, 30)
                val historyChrono = telemetryHistory.value.reversed()
                val live = repository.sampleLiveTelemetry(
                    persistIfDue = true,
                    minPersistIntervalMs = 15_000L,
                    historyForBatteryRate = historyChrono
                )
                _uiState.update { prev ->
                    prev.copy(
                        isLoadingInitial = false,
                        ram = live.ram,
                        battery = live.battery,
                        network = prev.network.copy(
                            downloadBytesPerSec = live.network.downloadBytesPerSec,
                            uploadBytesPerSec = live.network.uploadBytesPerSec,
                            connectionType = live.network.connectionType,
                            isConnected = live.network.isConnected,
                            isMetered = live.network.isMetered,
                            totalRxBytesSinceBoot = live.network.totalRxBytesSinceBoot,
                            totalTxBytesSinceBoot = live.network.totalTxBytesSinceBoot,
                            mobileRxBytesSinceBoot = live.network.mobileRxBytesSinceBoot,
                            mobileTxBytesSinceBoot = live.network.mobileTxBytesSinceBoot,
                            wifiLinkSpeedMbps = live.network.wifiLinkSpeedMbps,
                            wifiFrequencyMhz = live.network.wifiFrequencyMhz,
                            wifiRssiDbm = live.network.wifiRssiDbm,
                            osLinkDownstreamKbps = live.network.osLinkDownstreamKbps,
                            osLinkUpstreamKbps = live.network.osLinkUpstreamKbps,
                            hasUsagePermission = live.network.hasUsagePermission
                        ),
                        storage = prev.storage.copy(
                            totalBytes = live.storage.totalBytes,
                            availableBytes = live.storage.availableBytes,
                            usedBytes = live.storage.usedBytes,
                            utilizationPercent = live.storage.utilizationPercent,
                            hasUsagePermission = live.storage.hasUsagePermission
                        ),
                        cpuThermal = live.cpuThermal,
                        lastUpdatedMillis = live.timestampMillis
                    )
                }
                delay(intervalSec * 1000L)
            }
        }
    }

    fun refreshAllModules() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingDetails = true) }
            val historyChrono = telemetryHistory.value.reversed()
            val live = repository.sampleLiveTelemetry(
                persistIfDue = false,
                historyForBatteryRate = historyChrono
            )
            val detailedNet = repository.collectDetailedNetwork()
            val detailedStorage = repository.collectDetailedStorage()
            val todayUsage = repository.collectScreenTime(UsageDateFilter.TODAY)
            val filteredUsage = if (currentUsageFilter == UsageDateFilter.TODAY) {
                todayUsage
            } else {
                repository.collectScreenTime(currentUsageFilter, customUsageStart, customUsageEnd)
            }
            val deviceInfo = repository.collectDeviceInfo(
                socInfo = live.cpuThermal.socName,
                batteryTech = live.battery.technology
            )
            val permMatrix = repository.buildPermissionMatrix()

            _uiState.update {
                it.copy(
                    isLoadingInitial = false,
                    isRefreshingDetails = false,
                    ram = live.ram,
                    battery = live.battery,
                    network = detailedNet,
                    storage = detailedStorage,
                    cpuThermal = live.cpuThermal,
                    todayScreenTime = todayUsage,
                    filteredScreenTime = filteredUsage,
                    deviceInfo = deviceInfo,
                    permissionMatrix = permMatrix,
                    lastUpdatedMillis = live.timestampMillis
                )
            }
        }
    }

    fun refreshNetworkDetails() {
        viewModelScope.launch {
            val detailedNet = repository.collectDetailedNetwork()
            _uiState.update { it.copy(network = detailedNet) }
        }
    }

    fun refreshStorageDetails() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingDetails = true) }
            val detailedStorage = repository.collectDetailedStorage()
            val permMatrix = repository.buildPermissionMatrix()
            _uiState.update {
                it.copy(
                    storage = detailedStorage,
                    permissionMatrix = permMatrix,
                    isRefreshingDetails = false
                )
            }
        }
    }

    fun selectUsageFilter(
        filter: UsageDateFilter,
        customStart: Long? = null,
        customEnd: Long? = null
    ) {
        currentUsageFilter = filter
        if (filter == UsageDateFilter.CUSTOM) {
            customUsageStart = customStart
            customUsageEnd = customEnd
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingDetails = true) }
            val snap = repository.collectScreenTime(filter, customUsageStart, customUsageEnd)
            _uiState.update {
                it.copy(
                    filteredScreenTime = snap,
                    todayScreenTime = if (filter == UsageDateFilter.TODAY) snap else it.todayScreenTime,
                    isRefreshingDetails = false
                )
            }
        }
    }

    fun onSafFolderSelected(uri: Uri?) {
        if (uri == null) return
        val app = getApplication<Application>()
        try {
            app.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: SecurityException) {
            // Proceed even if provider did not support persistable grants
        }
        viewModelScope.launch {
            repository.preferencesRepository.setInspectedFolderUri(uri.toString())
            refreshStorageDetails()
        }
    }

    fun clearInspectedFolder() {
        viewModelScope.launch {
            repository.preferencesRepository.setInspectedFolderUri(null)
            refreshStorageDetails()
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { repository.preferencesRepository.setThemeMode(mode) }
    }

    fun setRefreshIntervalSeconds(seconds: Int) {
        viewModelScope.launch {
            repository.preferencesRepository.setRefreshIntervalSeconds(seconds)
            if (preferences.value.persistentNotificationEnabled) {
                SystemMonitorService.startOrUpdate(getApplication())
            }
        }
    }

    fun setPersistentNotificationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.preferencesRepository.setNotificationEnabled(enabled)
            if (enabled) {
                SystemMonitorService.startOrUpdate(getApplication())
            } else {
                SystemMonitorService.stop(getApplication())
            }
        }
    }

    fun setNotificationLayoutStyle(style: NotificationLayoutStyle) {
        viewModelScope.launch {
            repository.preferencesRepository.setNotificationLayoutStyle(style)
            if (preferences.value.persistentNotificationEnabled) {
                SystemMonitorService.startOrUpdate(getApplication())
            }
        }
    }

    fun setNotificationMetric(metric: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.preferencesRepository.setNotificationMetric(metric, enabled)
            if (preferences.value.persistentNotificationEnabled) {
                SystemMonitorService.startOrUpdate(getApplication())
            }
        }
    }

    fun clearLocalHistory() {
        viewModelScope.launch { repository.clearTelemetryHistory() }
    }

    fun refreshPermissions() {
        viewModelScope.launch {
            val matrix = repository.buildPermissionMatrix()
            val todayUsage = repository.collectScreenTime(UsageDateFilter.TODAY)
            val filtered = repository.collectScreenTime(currentUsageFilter, customUsageStart, customUsageEnd)
            val storage = repository.collectDetailedStorage()
            val net = repository.collectDetailedNetwork()
            _uiState.update {
                it.copy(
                    permissionMatrix = matrix,
                    todayScreenTime = todayUsage,
                    filteredScreenTime = filtered,
                    storage = storage,
                    network = net
                )
            }
        }
    }
}
