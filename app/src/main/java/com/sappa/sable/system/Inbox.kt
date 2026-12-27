package com.sappa.sable.system

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.service.notification.NotificationListenerService
import androidx.compose.runtime.Immutable
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** One notification. It is only ever held in memory. */
@Immutable
data class InboxItem(
    val id: String,
    val packageName: String,
    val user: Long,
    val title: String,
    val text: String,
    val time: Long,
    /** Whether Android would remove it once it is opened. */
    val clearsWhenOpened: Boolean,
    internal val target: PendingIntent?,
)

/**
 * The notifications on the phone right now, for the keypad phone's own inbox.
 *
 * [InboxService] fills this while the user allows notification access. Without that it stays empty.
 */
class Inbox(private val context: Context) {
    private val _items = MutableStateFlow<Map<String, InboxItem>>(emptyMap())
    val items: StateFlow<Map<String, InboxItem>> = _items.asStateFlow()

    private var service: InboxService? = null

    fun isAllowed(): Boolean =
        context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)

    /** After an update of Sable, Android doesn't always reconnect the service by itself. */
    fun reconnect() {
        if (service == null && isAllowed()) NotificationListenerService.requestRebind(component())
    }

    /** Opens Android's page for notification access. Only the user can turn it on. */
    fun askForAccess(activity: Context) {
        val list = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        val page = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component().flattenToString())
        } else {
            list
        }
        for (intent in listOf(page, list, Intent(Settings.ACTION_SETTINGS))) {
            try {
                activity.startActivity(intent)
                return
            } catch (_: ActivityNotFoundException) {
                continue
            }
        }
    }

    /** Returns false if the notification has nothing to open. */
    fun open(item: InboxItem): Boolean {
        try {
            (item.target ?: return false).send(context, 0, null, null, null, null, allowOpening())
        } catch (_: PendingIntent.CanceledException) {
            return false
        }
        if (item.clearsWhenOpened) clear(item)
        return true
    }

    fun clear(item: InboxItem) {
        service?.cancelNotification(item.id)
    }

    internal fun connected(service: InboxService, current: List<InboxItem>) {
        this.service = service
        _items.value = current.associateBy { it.id }
    }

    internal fun disconnected() {
        service = null
        _items.value = emptyMap()
    }

    internal fun posted(id: String, item: InboxItem?) = _items.update { if (item == null) it - id else it + (id to item) }

    internal fun removed(id: String) = _items.update { it - id }

    /** Since Android 14, the sender has to say that the notification may open a screen. */
    private fun allowOpening(): Bundle? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return null
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_IF_VISIBLE
        } else {
            @Suppress("DEPRECATION")
            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
        }
        return ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(mode).toBundle()
    }

    private fun component() = ComponentName(context, InboxService::class.java)
}
