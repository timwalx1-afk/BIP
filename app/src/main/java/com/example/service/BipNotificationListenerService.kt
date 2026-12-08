package com.example.service

import android.app.Notification
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CapturedNotification(
    val key: String,
    val appName: String,
    val title: String,
    val text: String,
    val postTime: Long
)

object NotificationBridge {
    private val _notifications = MutableStateFlow<List<CapturedNotification>>(emptyList())
    val notifications: StateFlow<List<CapturedNotification>> = _notifications.asStateFlow()

    internal fun update(items: List<CapturedNotification>) {
        _notifications.value = items
    }

    fun isAccessGranted(context: Context): Boolean {
        return NotificationManagerCompat.getEnabledListenerPackages(context)
            .contains(context.packageName)
    }

    fun openNotificationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    }
}

class BipNotificationListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        refreshSnapshot()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        refreshSnapshot()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
        refreshSnapshot()
    }

    private fun refreshSnapshot() {
        try {
            val pm = packageManager
            val items = activeNotifications.orEmpty()
                .filter { it.packageName != packageName && !it.isOngoing }
                .sortedByDescending { it.postTime }
                .take(15)
                .mapNotNull { sbn ->
                    val extras = sbn.notification.extras
                    val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
                    val body = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty().trim()
                    if (title.isBlank() && body.isBlank()) return@mapNotNull null
                    val appLabel = try {
                        val appInfo = pm.getApplicationInfo(sbn.packageName, 0)
                        pm.getApplicationLabel(appInfo).toString()
                    } catch (_: Exception) {
                        sbn.packageName.substringAfterLast('.')
                    }
                    CapturedNotification(
                        key = sbn.key,
                        appName = appLabel,
                        title = title,
                        text = body,
                        postTime = sbn.postTime
                    )
                }
            NotificationBridge.update(items)
        } catch (_: Exception) {
        }
    }
}
