package com.veronne.waremember.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.veronne.waremember.MainActivity
import com.veronne.waremember.R
import com.veronne.waremember.data.Prompt
import com.veronne.waremember.data.Reminder
import com.veronne.waremember.data.SettingsStore
import com.veronne.waremember.prompt.PromptActionReceiver
import com.veronne.waremember.prompt.PromptActivity
import com.veronne.waremember.reminders.ReminderReceiver
import com.veronne.waremember.time.ReminderTimeFormatter
import com.veronne.waremember.time.description

/** Costruzione di canali e notifiche: proposta (Sì/No), conferma e promemoria. */
object NotificationHelper {

    const val CHANNEL_PROMPTS = "prompts"
    const val CHANNEL_REMINDERS = "reminders"
    const val CHANNEL_CONFIRMATIONS = "confirmations"

    private const val PROMPT_TIMEOUT_MS = 10 * 60 * 1000L
    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    // ------------------------------------------------------------ canali

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val prompts = NotificationChannel(
            CHANNEL_PROMPTS,
            context.getString(R.string.channel_prompts_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.channel_prompts_desc)
            enableVibration(true)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }
        val reminders = NotificationChannel(
            CHANNEL_REMINDERS,
            context.getString(R.string.channel_reminders_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.channel_reminders_desc)
            enableVibration(true)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }
        val confirmations = NotificationChannel(
            CHANNEL_CONFIRMATIONS,
            context.getString(R.string.channel_confirmations_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.channel_confirmations_desc)
        }
        nm.createNotificationChannels(listOf(prompts, reminders, confirmations))
    }

    /** True se l'app può mostrare notifiche (permesso concesso e notifiche non disattivate). */
    fun canPostNotifications(context: Context): Boolean {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        return granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /** True se il sistema consente i popup a schermo intero (full-screen intent). */
    fun canUseFullScreenIntent(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return false
            return nm.canUseFullScreenIntent()
        }
        return true
    }

    // ------------------------------------------------------------ proposta

    fun showPrompt(context: Context, prompt: Prompt) {
        createChannels(context)
        if (!canPostNotifications(context)) return

        val timeText = ReminderTimeFormatter.format(prompt.proposedAt)
        val sourceLabel = prompt.timeSource.description()
        val title = if (!prompt.conversation.isNullOrBlank() && prompt.conversation != prompt.sender) {
            context.getString(R.string.prompt_title_conversation, prompt.sender, prompt.conversation)
        } else {
            context.getString(R.string.prompt_title, prompt.sender)
        }
        val builder = NotificationCompat.Builder(context, CHANNEL_PROMPTS)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(title)
            .setContentText(context.getString(R.string.prompt_text, prompt.message))
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    context.getString(R.string.prompt_big_text, prompt.message, timeText, sourceLabel),
                ),
            )
            .setSubText(prompt.appLabel)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setTimeoutAfter(PROMPT_TIMEOUT_MS)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(
                PendingIntent.getActivity(
                    context,
                    prompt.id.hashCode(),
                    PromptActivity.intent(context, prompt.id, fullScreen = false),
                    FLAGS,
                ),
            )
            .addAction(
                R.drawable.ic_stat_check,
                context.getString(R.string.prompt_action_yes),
                promptActionIntent(context, prompt.id, PromptActionReceiver.ACTION_ACCEPT),
            )
            .addAction(
                R.drawable.ic_stat_close,
                context.getString(R.string.prompt_action_no),
                promptActionIntent(context, prompt.id, PromptActionReceiver.ACTION_DECLINE),
            )

        // Popup a schermo intero (solo se l'utente lo ha abilitato e il sistema lo permette).
        if (SettingsStore.get(context).popupEnabled && canUseFullScreenIntent(context)) {
            // Se il popup è già in primo piano, la notifica non deve suonare una seconda volta.
            builder.setFullScreenIntent(
                PendingIntent.getActivity(
                    context,
                    prompt.id.hashCode() + 1,
                    PromptActivity.intent(context, prompt.id, fullScreen = true),
                    FLAGS,
                ),
                true,
            )
            if (PromptActivity.isVisible) builder.setSilent(true)
        }

        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(notificationId("prompt", prompt.id), builder.build())
    }

    fun cancelPrompt(context: Context, promptId: String) {
        NotificationManagerCompat.from(context).cancel(notificationId("prompt", promptId))
    }

    // ------------------------------------------------------------ conferma

    fun showConfirmation(context: Context, reminder: Reminder) {
        createChannels(context)
        if (!canPostNotifications(context)) return

        val timeText = ReminderTimeFormatter.format(reminder.triggerAt)
        val builder = NotificationCompat.Builder(context, CHANNEL_CONFIRMATIONS)
            .setSmallIcon(R.drawable.ic_stat_check)
            .setContentTitle(context.getString(R.string.confirm_title, timeText))
            .setContentText(context.getString(R.string.confirm_text, reminder.sender, reminder.message))
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    context.getString(R.string.confirm_big_text, reminder.sender, reminder.message),
                ),
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setSilent(true) // è solo una conferma: non deve fare rumore
            .setContentIntent(mainActivityIntent(context))

        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(notificationId("confirm", reminder.id), builder.build())
    }

    // ------------------------------------------------------------ promemoria alla scadenza

    fun showReminder(context: Context, reminder: Reminder) {
        createChannels(context)
        if (!canPostNotifications(context)) return

        val timeText = ReminderTimeFormatter.format(reminder.triggerAt)
        val builder = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(context.getString(R.string.reminder_title, reminder.sender))
            .setContentText(context.getString(R.string.reminder_text, reminder.message))
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    context.getString(R.string.reminder_big_text, reminder.message, timeText),
                ),
            )
            .setSubText(timeText)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(mainActivityIntent(context))
            .addAction(
                R.drawable.ic_stat_check,
                context.getString(R.string.reminder_action_done),
                reminderActionIntent(context, reminder.id, ReminderReceiver.ACTION_DONE, 0),
            )
            .addAction(
                R.drawable.ic_stat_snooze,
                context.getString(R.string.reminder_action_snooze),
                reminderActionIntent(
                    context,
                    reminder.id,
                    ReminderReceiver.ACTION_SNOOZE,
                    ReminderReceiver.SNOOZE_MINUTES,
                ),
            )

        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(notificationId("reminder", reminder.id), builder.build())
    }

    fun cancelReminder(context: Context, reminderId: String) {
        NotificationManagerCompat.from(context).cancel(notificationId("reminder", reminderId))
    }

    // ------------------------------------------------------------ helper

    private fun notificationId(type: String, id: String): Int = "$type:$id".hashCode()

    private fun promptActionIntent(context: Context, promptId: String, action: String): PendingIntent {
        val intent = Intent(context, PromptActionReceiver::class.java).apply {
            this.action = action
            putExtra(PromptActionReceiver.EXTRA_PROMPT_ID, promptId)
            data = Uri.parse("waremember://prompt/${Uri.encode(promptId)}/${action.substringAfterLast('.')}")
        }
        return PendingIntent.getBroadcast(context, (promptId + action).hashCode(), intent, FLAGS)
    }

    private fun reminderActionIntent(
        context: Context,
        reminderId: String,
        action: String,
        snoozeMinutes: Int,
    ): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            this.action = action
            putExtra(ReminderReceiver.EXTRA_REMINDER_ID, reminderId)
            if (snoozeMinutes > 0) putExtra(ReminderReceiver.EXTRA_SNOOZE_MINUTES, snoozeMinutes)
            data = Uri.parse("waremember://reminder/${Uri.encode(reminderId)}/${action.substringAfterLast('.')}")
        }
        return PendingIntent.getBroadcast(context, (reminderId + action).hashCode(), intent, FLAGS)
    }

    private fun mainActivityIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(context, 0, intent, FLAGS)
    }
}
