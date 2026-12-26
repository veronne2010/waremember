package com.veronne.waremember.data

import android.content.Context
import android.content.SharedPreferences

/** Impostazioni dell'app: app ascoltate, popup, anticipo predefinito. */
class SettingsStore private constructor(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** App di messaggistica osservate. Di default i preset più comuni. */
    var monitoredPackages: Set<String>
        get() = prefs.getStringSet(KEY_MONITORED, null)?.toSet() ?: DEFAULT_PACKAGES
        set(value) {
            prefs.edit().putStringSet(KEY_MONITORED, value.toSet()).commit()
        }

    fun isMonitored(packageName: String): Boolean = packageName in monitoredPackages

    /** Se true (e il permesso c'è) il messaggio apre un popup a schermo intero. */
    var popupEnabled: Boolean
        get() = prefs.getBoolean(KEY_POPUP_ENABLED, true)
        set(value) {
            prefs.edit().putBoolean(KEY_POPUP_ENABLED, value).commit()
        }

    /** Minuti di anticipo usati quando il messaggio non contiene un orario. */
    var delayMinutes: Int
        get() = prefs.getInt(KEY_DELAY_MINUTES, DEFAULT_DELAY_MINUTES).coerceIn(1, 24 * 60)
        set(value) {
            prefs.edit().putInt(KEY_DELAY_MINUTES, value.coerceIn(1, 24 * 60)).commit()
        }

    companion object {
        private const val PREFS_NAME = "waremember_settings"
        private const val KEY_MONITORED = "monitored_packages"
        private const val KEY_POPUP_ENABLED = "popup_enabled"
        private const val KEY_DELAY_MINUTES = "delay_minutes"

        const val DEFAULT_DELAY_MINUTES = 60
        val DELAY_CHOICES = listOf(15, 30, 60, 120)

        /** App di messaggistica più diffuse, attive di default. */
        val RECOMMENDED_APPS: Map<String, String> = linkedMapOf(
            "com.whatsapp" to "WhatsApp",
            "com.whatsapp.w4b" to "WhatsApp Business",
            "org.telegram.messenger" to "Telegram",
            "org.telegram.messenger.web" to "Telegram Web",
            "com.google.android.apps.messaging" to "Messaggi Google",
            "com.android.mms" to "Messaggi",
            "com.samsung.android.messaging" to "Messaggi Samsung",
            "com.facebook.orca" to "Messenger",
            "com.instagram.android" to "Instagram",
            "org.thoughtcrime.securesms" to "Signal",
        )

        val DEFAULT_PACKAGES: Set<String> = RECOMMENDED_APPS.keys

        @Volatile
        private var instance: SettingsStore? = null

        fun get(context: Context): SettingsStore =
            instance ?: synchronized(this) {
                instance ?: SettingsStore(context.applicationContext).also { instance = it }
            }
    }
}
