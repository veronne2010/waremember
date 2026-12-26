package com.veronne.waremember.notifications

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.veronne.waremember.data.ReminderStore
import com.veronne.waremember.data.SettingsStore
import com.veronne.waremember.prompt.PromptCoordinator

/**
 * Servizio di sistema che ascolta le notifiche: per ogni messaggio delle app
 * selezionate chiede se trasformarlo in promemoria.
 */
class MessageNotificationListener : NotificationListenerService() {

    private var connectedAt = 0L

    override fun onListenerConnected() {
        super.onListenerConnected()
        connectedAt = System.currentTimeMillis()
        ReminderStore.get(applicationContext).pruneExpiredPrompts()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val app = applicationContext
        val message = MessageExtractor.extract(app, sbn) ?: return
        if (!SettingsStore.get(app).isMonitored(message.packageName)) return

        // Quando il servizio si collega, il sistema può rimandare notifiche già
        // esistenti: non devono diventare nuove proposte.
        if (connectedAt > 0L && message.postedAt < connectedAt - CONNECT_GRACE_MS) return
        if (System.currentTimeMillis() - message.postedAt > MAX_NOTIFICATION_AGE_MS) return

        PromptCoordinator.handleIncoming(app, message)
    }

    private companion object {
        const val CONNECT_GRACE_MS = 60_000L
        const val MAX_NOTIFICATION_AGE_MS = 10 * 60_000L
    }
}
