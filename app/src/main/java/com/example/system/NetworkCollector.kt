package com.example.system

import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.net.wifi.WifiManager
import android.os.Build
import android.os.SystemClock
import com.example.model.AppNetworkUsage
import com.example.model.NetworkSnapshot
import java.util.Calendar

class NetworkCollector(private val context: Context) {

    private var lastSampleElapsedMs: Long = 0L
    private var lastTotalRxBytes: Long = -1L
    private var lastTotalTxBytes: Long = -1L

    fun collect(includePerAppStats: Boolean = false): NetworkSnapshot {
        val nowElapsed = SystemClock.elapsedRealtime()
        val rawRx = TrafficStats.getTotalRxBytes().let { if (it == TrafficStats.UNSUPPORTED.toLong()) 0L else it }
        val rawTx = TrafficStats.getTotalTxBytes().let { if (it == TrafficStats.UNSUPPORTED.toLong()) 0L else it }
        val mobileRx = TrafficStats.getMobileRxBytes().let { if (it == TrafficStats.UNSUPPORTED.toLong()) 0L else it }
        val mobileTx = TrafficStats.getMobileTxBytes().let { if (it == TrafficStats.UNSUPPORTED.toLong()) 0L else it }

        var downSpeed = 0L
        var upSpeed = 0L
        if (lastSampleElapsedMs > 0L && lastTotalRxBytes >= 0L && lastTotalTxBytes >= 0L) {
            val deltaMs = (nowElapsed - lastSampleElapsedMs).coerceAtLeast(1L)
            val deltaRx = (rawRx - lastTotalRxBytes).coerceAtLeast(0L)
            val deltaTx = (rawTx - lastTotalTxBytes).coerceAtLeast(0L)
            downSpeed = (deltaRx * 1000L) / deltaMs
            upSpeed = (deltaTx * 1000L) / deltaMs
        }
        lastSampleElapsedMs = nowElapsed
        lastTotalRxBytes = rawRx
        lastTotalTxBytes = rawTx

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = cm?.activeNetwork
        val caps = cm?.getNetworkCapabilities(activeNetwork)

        val isConnected = caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val isMetered = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == false
        val connectionType = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN Tunnel"
            else -> "Connected"
        }

        val osDownKbps = caps?.linkDownstreamBandwidthKbps?.takeIf { it > 0 }
        val osUpKbps = caps?.linkUpstreamBandwidthKbps?.takeIf { it > 0 }

        var wifiLinkMbps: Int? = null
        var wifiFreqMhz: Int? = null
        var wifiRssi: Int? = null
        if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) {
            try {
                val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                @Suppress("DEPRECATION")
                val wifiInfo = wm?.connectionInfo
                if (wifiInfo != null) {
                    if (wifiInfo.linkSpeed > 0) wifiLinkMbps = wifiInfo.linkSpeed
                    if (wifiInfo.frequency > 0) wifiFreqMhz = wifiInfo.frequency
                    if (wifiInfo.rssi in -120..-1) wifiRssi = wifiInfo.rssi
                }
            } catch (_: SecurityException) {
                // Gracefully omit Wi-Fi details if restricted
            }
        }

        val hasUsagePerm = PermissionHelper.hasUsageStatsPermission(context)
        val perAppList = if (includePerAppStats && hasUsagePerm) {
            collectPerAppNetworkUsage()
        } else {
            emptyList()
        }

        return NetworkSnapshot(
            downloadBytesPerSec = downSpeed,
            uploadBytesPerSec = upSpeed,
            connectionType = connectionType,
            isConnected = isConnected,
            isMetered = isMetered,
            totalRxBytesSinceBoot = rawRx,
            totalTxBytesSinceBoot = rawTx,
            mobileRxBytesSinceBoot = mobileRx,
            mobileTxBytesSinceBoot = mobileTx,
            wifiLinkSpeedMbps = wifiLinkMbps,
            wifiFrequencyMhz = wifiFreqMhz,
            wifiRssiDbm = wifiRssi,
            osLinkDownstreamKbps = osDownKbps,
            osLinkUpstreamKbps = osUpKbps,
            perAppUsage = perAppList,
            hasUsagePermission = hasUsagePerm
        )
    }

    @Suppress("DEPRECATION")
    private fun collectPerAppNetworkUsage(): List<AppNetworkUsage> {
        val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as? NetworkStatsManager
            ?: return emptyList()
        val pm = context.packageManager

        val endTime = System.currentTimeMillis()
        val cal = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -7)
        }
        val startTime = cal.timeInMillis

        val wifiByUid = mutableMapOf<Int, Long>()
        val mobileByUid = mutableMapOf<Int, Long>()

        try {
            queryNetworkType(nsm, ConnectivityManager.TYPE_WIFI, startTime, endTime, wifiByUid)
        } catch (_: Exception) {
        }
        try {
            queryNetworkType(nsm, ConnectivityManager.TYPE_MOBILE, startTime, endTime, mobileByUid)
        } catch (_: Exception) {
        }

        val allUids = (wifiByUid.keys + mobileByUid.keys).filter { it >= 10000 }
        val results = mutableListOf<AppNetworkUsage>()
        for (uid in allUids) {
            val wifi = wifiByUid[uid] ?: 0L
            val mobile = mobileByUid[uid] ?: 0L
            if (wifi + mobile <= 0L) continue
            val pkg = pm.getPackagesForUid(uid)?.firstOrNull() ?: continue
            val appName = try {
                val ai = pm.getApplicationInfo(pkg, 0)
                pm.getApplicationLabel(ai).toString()
            } catch (_: Exception) {
                pkg.substringAfterLast('.')
            }
            results.add(
                AppNetworkUsage(
                    appName = appName,
                    packageName = pkg,
                    wifiBytes = wifi,
                    mobileBytes = mobile
                )
            )
        }
        return results.sortedByDescending { it.totalBytes }.take(20)
    }

    private fun queryNetworkType(
        nsm: NetworkStatsManager,
        networkType: Int,
        startTime: Long,
        endTime: Long,
        target: MutableMap<Int, Long>
    ) {
        val subscriberId: String? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) null else ""
        val stats: NetworkStats = nsm.querySummary(networkType, subscriberId, startTime, endTime)
        val bucket = NetworkStats.Bucket()
        while (stats.hasNextBucket()) {
            stats.getNextBucket(bucket)
            val total = bucket.rxBytes + bucket.txBytes
            if (total > 0L) {
                target[bucket.uid] = (target[bucket.uid] ?: 0L) + total
            }
        }
        stats.close()
    }
}
