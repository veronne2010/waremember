package com.veronne.waremember.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.veronne.waremember.data.ReminderStore

/**
 * Gli allarmi di AlarmManager vengono azzerati al riavvio e non tengono conto
 * di cambi di ora/fuso: qui vengono tutti ripianificati.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in HANDLED_ACTIONS) return
        val app = context.applicationContext
        val store = ReminderStore.get(app)
        // Se un promemoria è scaduto mentre il telefono era spento, l'allarme
        // nel passato scatta subito e la notifica viene mostrata.
        store.reminders().forEach { ReminderScheduler.schedule(app, it) }
        store.pruneExpiredPrompts()
    }

    private companion object {
        val HANDLED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
        )
    }
}
