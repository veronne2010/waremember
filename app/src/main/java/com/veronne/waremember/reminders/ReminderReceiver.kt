package com.veronne.waremember.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.veronne.waremember.data.ReminderStore
import com.veronne.waremember.notifications.NotificationHelper
import com.veronne.waremember.time.TimeSource

/**
 * Riceve:
 * - ACTION_FIRE: è scaduto un promemoria -> mostra la notifica;
 * - ACTION_DONE: l'utente ha toccato "Fatto" -> elimina il promemoria;
 * - ACTION_SNOOZE: l'utente ha toccato "Rimanda 10 min" -> riprogramma.
 */
class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val reminderId = intent.getStringExtra(EXTRA_REMINDER_ID) ?: return
        val store = ReminderStore.get(app)

        when (intent.action) {
            ACTION_FIRE -> {
                val reminder = store.reminder(reminderId) ?: return
                if (reminder.triggerAt > System.currentTimeMillis() + 1_500L) {
                    // L'orario è stato spostato in avanti dopo la pianificazione.
                    ReminderScheduler.schedule(app, reminder)
                    return
                }
                NotificationHelper.showReminder(app, reminder)
            }

            ACTION_DONE -> {
                store.remove(reminderId)
                ReminderScheduler.cancel(app, reminderId)
                NotificationHelper.cancelReminder(app, reminderId)
            }

            ACTION_SNOOZE -> {
                val reminder = store.reminder(reminderId)
                if (reminder == null) {
                    NotificationHelper.cancelReminder(app, reminderId)
                    return
                }
                val minutes = intent.getIntExtra(EXTRA_SNOOZE_MINUTES, SNOOZE_MINUTES).coerceIn(1, 24 * 60)
                val updated = reminder.copy(
                    triggerAt = System.currentTimeMillis() + minutes * 60_000L,
                    timeSource = TimeSource.SNOOZED,
                )
                store.upsert(updated)
                ReminderScheduler.schedule(app, updated)
                NotificationHelper.cancelReminder(app, reminderId)
            }
        }
    }

    companion object {
        const val ACTION_FIRE = "com.veronne.waremember.action.REMINDER_FIRE"
        const val ACTION_DONE = "com.veronne.waremember.action.REMINDER_DONE"
        const val ACTION_SNOOZE = "com.veronne.waremember.action.REMINDER_SNOOZE"
        const val EXTRA_REMINDER_ID = "reminder_id"
        const val EXTRA_SNOOZE_MINUTES = "snooze_minutes"
        const val SNOOZE_MINUTES = 10
    }
}
