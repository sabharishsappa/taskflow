package com.sappa.sable.system

import android.app.Notification
import android.app.NotificationManager
import android.os.UserManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.sappa.sable.SableApp

/** Receives notifications from Android and passes them to [Inbox]. Nothing is stored or sent anywhere. */
class InboxService : NotificationListenerService() {
    private val inbox get() = (application as SableApp).container.inbox
    private val users by lazy { getSystemService(UserManager::class.java) }

    override fun onListenerConnected() {
        val current = try {
            activeNotifications.orEmpty().mapNotNull { it.toItem(currentRanking) }
        } catch (_: SecurityException) {
            // Access was taken away again while connecting.
            emptyList()
        }
        inbox.connected(this, current)
    }

    override fun onListenerDisconnected() = inbox.disconnected()

    override fun onDestroy() {
        inbox.disconnected()
        super.onDestroy()
    }

    override fun onNotificationPosted(posted: StatusBarNotification, ranking: RankingMap) =
        inbox.posted(posted.key, posted.toItem(ranking))

    override fun onNotificationRemoved(removed: StatusBarNotification) = inbox.removed(removed.key)

    /** Null for what doesn't belong in an inbox: running services, group headings and silent background notes. */
    private fun StatusBarNotification.toItem(ranking: RankingMap?): InboxItem? {
        val isHeading = notification.flags and Notification.FLAG_GROUP_SUMMARY != 0
        if (isOngoing || !isClearable || isHeading) return null
        val rank = Ranking()
        if (ranking?.getRanking(key, rank) == true && rank.importance <= NotificationManager.IMPORTANCE_MIN) return null

        val title = notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
        val text = notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty().trim()
        if (title.isEmpty() && text.isEmpty()) return null
        return InboxItem(
            id = key,
            packageName = packageName,
            user = users.getSerialNumberForUser(user),
            title = title,
            text = text,
            time = postTime,
            clearsWhenOpened = notification.flags and Notification.FLAG_AUTO_CANCEL != 0,
            target = notification.contentIntent,
        )
    }
}
