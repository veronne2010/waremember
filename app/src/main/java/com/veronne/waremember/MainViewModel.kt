package com.veronne.waremember

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.veronne.waremember.data.Reminder
import com.veronne.waremember.data.ReminderStore
import com.veronne.waremember.data.SettingsStore
import com.veronne.waremember.notifications.NotificationHelper
import com.veronne.waremember.prompt.PromptCoordinator
import com.veronne.waremember.reminders.ReminderScheduler
import com.veronne.waremember.time.TimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID

/** App installata mostrata nella schermata "App ascoltate". */
data class AppEntry(
    val label: String,
    val packageName: String,
    val recommended: Boolean,
)

/** Stato dei permessi/accessi richiesti dall'app. */
data class PermissionStatus(
    val listenerEnabled: Boolean = false,
    val notificationsGranted: Boolean = false,
    val exactAlarms: Boolean = true,
    val fullScreenAllowed: Boolean = true,
) {
    /** I permessi indispensabili per il funzionamento base. */
    val requiredReady: Boolean get() = listenerEnabled && notificationsGranted && exactAlarms
}

data class UiState(
    val reminders: List<Reminder> = emptyList(),
    val monitoredPackages: Set<String> = emptySet(),
    val installedApps: List<AppEntry> = emptyList(),
    val appsLoaded: Boolean = false,
    val popupEnabled: Boolean = true,
    val delayMinutes: Int = SettingsStore.DEFAULT_DELAY_MINUTES,
    val permissions: PermissionStatus = PermissionStatus(),
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app: Application = application.applicationContext as Application
    private val store = ReminderStore.get(app)
    private val settings = SettingsStore.get(app)

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    // Le scritture arrivano anche da receiver/servizi: un listener sulle preferenze
    // tiene l'interfaccia sempre aggiornata (es. proposta accettata dalla tendina).
    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> refresh() }
    private val observedPrefs: List<SharedPreferences> = listOf(
        app.getSharedPreferences("waremember_store", Application.MODE_PRIVATE),
        app.getSharedPreferences("waremember_settings", Application.MODE_PRIVATE),
    )

    init {
        observedPrefs.forEach { it.registerOnSharedPreferenceChangeListener(prefsListener) }
        refresh()
        loadApps()
    }

    override fun onCleared() {
        observedPrefs.forEach { it.unregisterOnSharedPreferenceChangeListener(prefsListener) }
        super.onCleared()
    }

    // ------------------------------------------------------------ lettura stato

    fun refresh() {
        _state.value = _state.value.copy(
            reminders = store.reminders(),
            monitoredPackages = settings.monitoredPackages,
            popupEnabled = settings.popupEnabled,
            delayMinutes = settings.delayMinutes,
            permissions = readPermissions(),
        )
    }

    private fun readPermissions(): PermissionStatus {
        val listener = NotificationManagerCompat.getEnabledListenerPackages(app).contains(app.packageName)
        val notifications = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        val exactAlarms = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            app.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true
        return PermissionStatus(
            listenerEnabled = listener,
            notificationsGranted = notifications,
            exactAlarms = exactAlarms,
            fullScreenAllowed = NotificationHelper.canUseFullScreenIntent(app),
        )
    }

    // ------------------------------------------------------------ app installate

    private fun loadApps() {
        viewModelScope.launch {
            val apps = withContext(Dispatchers.IO) { queryLaunchableApps() }
            _state.value = _state.value.copy(installedApps = apps, appsLoaded = true)
        }
    }

    private fun queryLaunchableApps(): List<AppEntry> {
        val pm = app.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = runCatching { pm.queryIntentActivities(intent, 0) }.getOrDefault(emptyList())
        val byPackage = LinkedHashMap<String, AppEntry>()
        for (info in resolved) {
            val pkg = info.activityInfo?.packageName ?: continue
            if (pkg == app.packageName) continue
            val label = runCatching { info.loadLabel(pm).toString() }.getOrDefault(pkg).trim().ifEmpty { pkg }
            val recommended = pkg in SettingsStore.RECOMMENDED_APPS
            if (pkg !in byPackage) byPackage[pkg] = AppEntry(label, pkg, recommended)
        }
        return byPackage.values.sortedWith(
            compareBy<AppEntry> { it.label.lowercase(Locale.ITALIAN) }.thenBy { it.packageName },
        )
    }

    // ------------------------------------------------------------ azioni utente

    fun setMonitored(packageName: String, monitored: Boolean) {
        val updated = settings.monitoredPackages.toMutableSet()
        if (monitored) updated.add(packageName) else updated.remove(packageName)
        settings.monitoredPackages = updated
        _state.value = _state.value.copy(monitoredPackages = updated)
    }

    /** Riporta le app ascoltate ai preset consigliati. */
    fun resetMonitoredToRecommended() {
        val defaults = SettingsStore.DEFAULT_PACKAGES
        settings.monitoredPackages = defaults
        _state.value = _state.value.copy(monitoredPackages = defaults)
    }

    fun setPopupEnabled(enabled: Boolean) {
        settings.popupEnabled = enabled
        _state.value = _state.value.copy(popupEnabled = enabled, permissions = readPermissions())
    }

    fun setDelayMinutes(minutes: Int) {
        settings.delayMinutes = minutes
        _state.value = _state.value.copy(delayMinutes = settings.delayMinutes)
    }

    /** "Fatto" o "Elimina": il promemoria sparisce e l'allarme viene annullato. */
    fun completeReminder(id: String) {
        store.remove(id)
        ReminderScheduler.cancel(app, id)
        NotificationHelper.cancelReminder(app, id)
        refresh()
    }

    fun snoozeReminder(id: String, minutes: Int = 10) {
        val reminder = store.reminder(id) ?: return
        val updated = reminder.copy(
            triggerAt = System.currentTimeMillis() + minutes * 60_000L,
            timeSource = TimeSource.SNOOZED,
        )
        store.upsert(updated)
        ReminderScheduler.schedule(app, updated)
        NotificationHelper.cancelReminder(app, id)
        refresh()
    }

    /** Imposta un nuovo orario scelto a mano. False se l'orario non è nel futuro. */
    fun rescheduleReminder(id: String, triggerAtMillis: Long): Boolean {
        val reminder = store.reminder(id) ?: return false
        if (triggerAtMillis <= System.currentTimeMillis() + 5_000L) return false
        val updated = reminder.copy(
            triggerAt = triggerAtMillis,
            timeSource = TimeSource.MANUAL,
            matchedText = null,
        )
        store.upsert(updated)
        ReminderScheduler.schedule(app, updated)
        // Se il promemoria era già scaduto, nasconde la vecchia notifica.
        NotificationHelper.cancelReminder(app, id)
        refresh()
        return true
    }

    /** Crea una proposta come se fosse arrivato un messaggio (senza notifica reale). */
    fun simulateMessage(sender: String, message: String): Boolean =
        PromptCoordinator.handleIncoming(app, PromptCoordinator.demoMessage(sender, message))

    /** Pianifica un promemoria di prova che scatta tra un minuto. */
    fun scheduleTestReminder() {
        val now = System.currentTimeMillis()
        val reminder = Reminder(
            id = UUID.randomUUID().toString(),
            sender = "Waremember",
            conversation = null,
            message = "Promemoria di prova: se vedi questa notifica, funziona tutto!",
            packageName = PromptCoordinator.DEMO_PACKAGE,
            appLabel = "Test",
            createdAt = now,
            triggerAt = now + 60_000L,
            timeSource = TimeSource.MANUAL,
            matchedText = null,
        )
        store.upsert(reminder)
        ReminderScheduler.schedule(app, reminder)
        refresh()
    }
}
