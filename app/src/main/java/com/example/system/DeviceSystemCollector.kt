package com.example.system

import android.app.ActivityManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.Display
import com.example.model.DeviceInfoSnapshot
import com.example.model.SensorSummary
import java.io.File

class DeviceSystemCollector(private val context: Context) {

    fun collect(socInfo: String, batteryTech: String): DeviceInfoSnapshot {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)

        val metrics = context.resources.displayMetrics
        val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val defaultDisplay = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)
        val mode = defaultDisplay?.mode
        val widthPx = mode?.physicalWidth ?: metrics.widthPixels
        val heightPx = mode?.physicalHeight ?: metrics.heightPixels
        val refreshHz = mode?.refreshRate ?: defaultDisplay?.refreshRate ?: 60f

        val brightnessPct = try {
            val raw = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
            ((raw / 255f) * 100f).toInt().coerceIn(0, 100)
        } catch (_: Exception) {
            null
        }

        val kernelVersion = readKernelVersion()
        val uptimeMs = SystemClock.elapsedRealtime()
        val awakeMs = SystemClock.uptimeMillis()
        val bootTimestamp = System.currentTimeMillis() - uptimeMs

        val wifiState = try {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            when (wm?.wifiState) {
                WifiManager.WIFI_STATE_ENABLED -> "Enabled"
                WifiManager.WIFI_STATE_DISABLED -> "Disabled"
                WifiManager.WIFI_STATE_ENABLING -> "Enabling"
                WifiManager.WIFI_STATE_DISABLING -> "Disabling"
                else -> "Unavailable"
            }
        } catch (_: Exception) {
            "Restricted"
        }

        val btState = try {
            val bm = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter = bm?.adapter
            when {
                adapter == null -> "No Bluetooth Hardware"
                adapter.isEnabled -> "Enabled"
                else -> "Disabled"
            }
        } catch (_: SecurityException) {
            "Permission Not Requested"
        } catch (_: Exception) {
            "Unavailable"
        }

        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensors = sensorManager?.getSensorList(Sensor.TYPE_ALL).orEmpty().map { sensor ->
            SensorSummary(
                name = sensor.name,
                vendor = sensor.vendor,
                typeLabel = sensorTypeName(sensor.type),
                powerMa = sensor.power
            )
        }

        return DeviceInfoSnapshot(
            manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercase() },
            model = Build.MODEL,
            deviceCode = Build.DEVICE,
            androidVersion = "Android ${Build.VERSION.RELEASE}",
            apiLevel = Build.VERSION.SDK_INT,
            securityPatch = Build.VERSION.SECURITY_PATCH.ifBlank { "Unavailable" },
            buildId = Build.DISPLAY,
            kernelVersion = kernelVersion,
            socInfo = socInfo,
            ramCapacityBytes = memInfo.totalMem,
            displayResolution = "$widthPx × $heightPx px",
            displayDensityDpi = metrics.densityDpi,
            refreshRateHz = refreshHz,
            brightnessPercent = brightnessPct,
            batteryTech = batteryTech,
            uptimeMillis = uptimeMs,
            awakeMillis = awakeMs,
            bootTimestampMillis = bootTimestamp,
            wifiStateLabel = wifiState,
            bluetoothStateLabel = btState,
            sensors = sensors
        )
    }

    private fun readKernelVersion(): String {
        val osVersion = System.getProperty("os.version")
        try {
            val file = File("/proc/version")
            if (file.exists() && file.canRead()) {
                val raw = file.readText().trim()
                if (raw.isNotBlank()) return raw.substringBefore(" (").take(64)
            }
        } catch (_: Exception) {
        }
        return osVersion ?: "Restricted"
    }

    private fun sensorTypeName(type: Int): String = when (type) {
        Sensor.TYPE_ACCELEROMETER -> "Accelerometer"
        Sensor.TYPE_GYROSCOPE -> "Gyroscope"
        Sensor.TYPE_MAGNETIC_FIELD -> "Magnetometer"
        Sensor.TYPE_LIGHT -> "Ambient Light"
        Sensor.TYPE_PROXIMITY -> "Proximity"
        Sensor.TYPE_PRESSURE -> "Barometer"
        Sensor.TYPE_AMBIENT_TEMPERATURE -> "Temperature"
        Sensor.TYPE_RELATIVE_HUMIDITY -> "Humidity"
        Sensor.TYPE_GRAVITY -> "Gravity"
        Sensor.TYPE_LINEAR_ACCELERATION -> "Linear Accel"
        Sensor.TYPE_ROTATION_VECTOR -> "Rotation Vector"
        Sensor.TYPE_STEP_COUNTER -> "Step Counter"
        Sensor.TYPE_STEP_DETECTOR -> "Step Detector"
        Sensor.TYPE_HEART_RATE -> "Heart Rate"
        else -> "Hardware Sensor (#$type)"
    }
}
