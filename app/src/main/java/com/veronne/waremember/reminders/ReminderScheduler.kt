package com.veronne.waremember.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.veronne.waremember.data.Reminder

/** Pianificazione degli allarmi dei promemoria tramite AlarmManager. */
object ReminderScheduler {

    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    fun schedule(context: Context, reminder: Reminder) {
        val app = context.applicationContext
        val alarmManager = app.getSystemService(AlarmManager::class.java) ?: return
        val pendingIntent = firePendingIntent(app, reminder.id)
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

        if (canExact) {
            try {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.triggerAt, pendingIntent)
                return
            } catch (_: SecurityException) {
                // Permesso revocato nel frattempo: si ripiega sull'allarme non esatto.
            }
        }
        // Senza permesso per le sveglie esatte il sistema può ritardare di qualche minuto.
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.triggerAt, pendingIntent)
    }

    fun cancel(context: Context, reminderId: String) {
        val app = context.applicationContext
        val alarmManager = app.getSystemService(AlarmManager::class.java) ?: return
        val pendingIntent = firePendingIntent(app, reminderId)
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    private fun firePendingIntent(context: Context, reminderId: String): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_FIRE
            putExtra(ReminderReceiver.EXTRA_REMINDER_ID, reminderId)
            data = Uri.parse("waremember://reminder/${Uri.encode(reminderId)}/fire")
        }
        return PendingIntent.getBroadcast(context, reminderId.hashCode(), intent, FLAGS)
    }
}
