package com.veronne.waremember.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

/** Apertura delle schermate di sistema per i permessi necessari. */
object SystemSettings {

    const val ACTION_MANAGE_FULL_SCREEN_INTENT = "android.settings.MANAGE_APP_USE_FULL_SCREEN_INTENT"

    /** Accesso alle notifiche (NotificationListenerService). */
    fun openNotificationListenerSettings(context: Context) {
        launch(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    /** Impostazioni delle notifiche dell'app (fallback per il permesso POST_NOTIFICATIONS). */
    fun openAppNotificationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        if (!launch(context, intent)) openAppDetailsSettings(context)
    }

    /** Permesso speciale "Sveglie e promemoria" (Android 12+). */
    fun openExactAlarmSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                .setData(Uri.parse("package:${context.packageName}"))
            if (launch(context, intent)) return
        }
        openAppDetailsSettings(context)
    }

    /** Permesso "Popup a schermo intero" (Android 14+). */
    fun openFullScreenIntentSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val intent = Intent(ACTION_MANAGE_FULL_SCREEN_INTENT)
                .setData(Uri.parse("package:${context.packageName}"))
            if (launch(context, intent)) return
        }
        openAppDetailsSettings(context)
    }

    fun openAppDetailsSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            .setData(Uri.parse("package:${context.packageName}"))
        launch(context, intent)
    }

    private fun launch(context: Context, intent: Intent): Boolean {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
