package com.example.system

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.model.PermissionMatrixItem

object PermissionHelper {

    fun hasUsageStatsPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun openUsageAccessSettings(context: Context) {
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            val fallback = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
        }
    }

    fun buildPermissionMatrix(context: Context, hasSafFolder: Boolean): List<PermissionMatrixItem> {
        val usageGranted = hasUsageStatsPermission(context)
        val notifGranted = hasNotificationPermission(context)
        return listOf(
            PermissionMatrixItem(
                title = "Usage Access (Special App Op)",
                permissionKey = "PACKAGE_USAGE_STATS",
                isGranted = usageGranted,
                isRequiredForCore = false,
                purpose = "Allows Android's UsageStatsManager, StorageStatsManager, and NetworkStatsManager to report daily screen time, app launches, per-app storage totals, and per-app network totals locally.",
                modulesAffected = "Screen Time · Storage Apps · Per-App Network"
            ),
            PermissionMatrixItem(
                title = "Post Notifications",
                permissionKey = "POST_NOTIFICATIONS",
                isGranted = notifGranted,
                isRequiredForCore = false,
                purpose = "Required only if you opt in to the persistent live telemetry notification in your status bar.",
                modulesAffected = "Persistent Monitor Notification"
            ),
            PermissionMatrixItem(
                title = "User-Selected Folder (SAF)",
                permissionKey = "OPEN_DOCUMENT_TREE",
                isGranted = hasSafFolder,
                isRequiredForCore = false,
                purpose = "Zero-broad-permission Storage Access Framework grant scoped strictly to a single folder you choose for file-type and largest-file analysis.",
                modulesAffected = "Storage Category & Largest Files"
            ),
            PermissionMatrixItem(
                title = "Local Network & Wi-Fi State",
                permissionKey = "ACCESS_NETWORK_STATE / ACCESS_WIFI_STATE",
                isGranted = true,
                isRequiredForCore = true,
                purpose = "Install-time read-only access to active Wi-Fi/cellular transport type, link speed, and metered status. No INTERNET permission is declared.",
                modulesAffected = "Network Monitor · System Info"
            )
        )
    }
}
