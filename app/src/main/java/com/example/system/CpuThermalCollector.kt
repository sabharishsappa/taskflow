package com.example.system

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Build
import android.os.PowerManager
import com.example.model.CpuCoreInfo
import com.example.model.CpuThermalSnapshot
import com.example.model.DataProvenance
import com.example.model.ThermalSensorReading
import java.io.File

class CpuThermalCollector(private val context: Context) {

    private var prevCpuTotal: Long = -1L
    private var prevCpuIdle: Long = -1L

    fun collect(batteryTempCelsius: Float? = null): CpuThermalSnapshot {
        val coreCount = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val abis = Build.SUPPORTED_ABIS.joinToString(", ")
        val architecture = System.getProperty("os.arch") ?: Build.SUPPORTED_ABIS.firstOrNull() ?: "Unknown"

        val socName = resolveSocName()
        val cpuUtil = tryReadCpuUtilization()
        val cpuUtilNote = if (cpuUtil != null) {
            "Measured directly from kernel /proc/stat CPU jiffy delta."
        } else {
            "Restricted by Android SELinux (API 26+ blocks third-party reads of /proc/stat). DevicePulse never fabricates CPU utilization percentages."
        }

        val cores = (0 until coreCount).map { idx ->
            CpuCoreInfo(
                coreIndex = idx,
                currentFreqKhz = readLongFile("/sys/devices/system/cpu/cpu$idx/cpufreq/scaling_cur_freq"),
                minFreqKhz = readLongFile("/sys/devices/system/cpu/cpu$idx/cpufreq/cpuinfo_min_freq"),
                maxFreqKhz = readLongFile("/sys/devices/system/cpu/cpu$idx/cpufreq/cpuinfo_max_freq")
            )
        }
        val freqRestricted = cores.all { it.currentFreqKhz == null }

        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val thermalStatus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pm != null) {
            pm.currentThermalStatus
        } else {
            0
        }
        val thermalLabel = mapThermalStatus(thermalStatus)
        val thermalHeadroom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && pm != null) {
            try {
                val hr = pm.getThermalHeadroom(10)
                if (!hr.isNaN() && hr >= 0f) hr else null
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }

        val tempReadings = mutableListOf<ThermalSensorReading>()
        if (batteryTempCelsius != null && batteryTempCelsius > 0f) {
            tempReadings.add(
                ThermalSensorReading(
                    name = "Battery Thermistor",
                    valueText = String.format("%.1f°C", batteryTempCelsius),
                    provenance = DataProvenance.MEASURED
                )
            )
        }

        // Check permitted thermal zones (read-only where kernel exposes them)
        val thermalDir = File("/sys/class/thermal")
        if (thermalDir.exists() && thermalDir.canRead()) {
            thermalDir.listFiles { f -> f.name.startsWith("thermal_zone") }
                ?.sortedBy { it.name }
                ?.take(8)
                ?.forEach { zone ->
                    val type = readStringFile("${zone.absolutePath}/type")
                    val rawTemp = readLongFile("${zone.absolutePath}/temp")
                    if (!type.isNullOrBlank() && rawTemp != null && rawTemp in 1000L..120000L) {
                        val c = rawTemp / 1000f
                        tempReadings.add(
                            ThermalSensorReading(
                                name = type.replace('_', ' ').replaceFirstChar { it.uppercase() },
                                valueText = String.format("%.1f°C", c),
                                provenance = DataProvenance.MEASURED
                            )
                        )
                    }
                }
        }

        // Check SensorManager ambient temperature sensors
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val ambientSensors = sensorManager?.getSensorList(Sensor.TYPE_AMBIENT_TEMPERATURE).orEmpty()
        if (ambientSensors.isEmpty() && tempReadings.size <= 1) {
            tempReadings.add(
                ThermalSensorReading(
                    name = "SoC Thermal Zones",
                    valueText = "OS / SELinux Restricted",
                    provenance = DataProvenance.RESTRICTED
                )
            )
        }

        return CpuThermalSnapshot(
            socName = socName,
            architecture = architecture,
            supportedAbis = abis,
            coreCount = coreCount,
            cpuUtilizationPercent = cpuUtil,
            cpuUtilizationNote = cpuUtilNote,
            cores = cores,
            coresFrequencyRestricted = freqRestricted,
            thermalStatusCode = thermalStatus,
            thermalStatusLabel = thermalLabel,
            thermalHeadroom = thermalHeadroom,
            temperatureReadings = tempReadings
        )
    }

    private fun resolveSocName(): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val mfg = Build.SOC_MANUFACTURER.takeIf { it.isNotBlank() && it != Build.UNKNOWN }
            val model = Build.SOC_MODEL.takeIf { it.isNotBlank() && it != Build.UNKNOWN }
            if (model != null) {
                return if (mfg != null && !model.startsWith(mfg, ignoreCase = true)) {
                    "$mfg $model"
                } else {
                    model
                }
            }
        }
        val cpuInfoHardware = readCpuInfoField("Hardware")
            ?: readCpuInfoField("model name")
        if (!cpuInfoHardware.isNullOrBlank()) return cpuInfoHardware
        return "${Build.HARDWARE} (${Build.BOARD})"
    }

    private fun readCpuInfoField(prefix: String): String? {
        return try {
            val file = File("/proc/cpuinfo")
            if (!file.exists() || !file.canRead()) return null
            file.useLines { lines ->
                lines.firstOrNull { it.startsWith(prefix, ignoreCase = true) }
                    ?.substringAfter(':')
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun tryReadCpuUtilization(): Float? {
        return try {
            val file = File("/proc/stat")
            if (!file.exists() || !file.canRead()) return null
            val firstLine = file.useLines { it.firstOrNull() } ?: return null
            if (!firstLine.startsWith("cpu ")) return null
            val parts = firstLine.trim().split(Regex("\\s+")).drop(1).mapNotNull { it.toLongOrNull() }
            if (parts.size < 4) return null
            val idle = parts[3] + (parts.getOrNull(4) ?: 0L)
            val total = parts.sum()
            val result = if (prevCpuTotal > 0L && total > prevCpuTotal) {
                val deltaTotal = (total - prevCpuTotal).toFloat()
                val deltaIdle = (idle - prevCpuIdle).coerceAtLeast(0L).toFloat()
                ((deltaTotal - deltaIdle) / deltaTotal * 100f).coerceIn(0f, 100f)
            } else {
                null
            }
            prevCpuTotal = total
            prevCpuIdle = idle
            result
        } catch (_: Exception) {
            null
        }
    }

    private fun readLongFile(path: String): Long? {
        return try {
            val file = File(path)
            if (!file.exists() || !file.canRead()) return null
            file.readText().trim().toLongOrNull()
        } catch (_: Exception) {
            null
        }
    }

    private fun readStringFile(path: String): String? {
        return try {
            val file = File(path)
            if (!file.exists() || !file.canRead()) return null
            file.readText().trim().takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    private fun mapThermalStatus(status: Int): String = when (status) {
        PowerManager.THERMAL_STATUS_NONE -> "Nominal"
        PowerManager.THERMAL_STATUS_LIGHT -> "Warm (Light)"
        PowerManager.THERMAL_STATUS_MODERATE -> "Moderate"
        PowerManager.THERMAL_STATUS_SEVERE -> "Severe"
        PowerManager.THERMAL_STATUS_CRITICAL -> "Critical"
        PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergency"
        PowerManager.THERMAL_STATUS_SHUTDOWN -> "Shutdown"
        else -> "Nominal"
    }
}
