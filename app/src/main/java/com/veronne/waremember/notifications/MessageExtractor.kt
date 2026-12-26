package com.veronne.waremember.notifications

import android.app.Notification
import android.app.Person
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.service.notification.StatusBarNotification

/** Messaggio estratto da una notifica di messaggistica. */
data class ExtractedMessage(
    val packageName: String,
    val appLabel: String,
    val sender: String,
    val conversation: String?,
    val text: String,
    val postedAt: Long,
    val signature: String,
)

/**
 * Estrae mittente e testo da una notifica, scartando quelle che non sono messaggi
 * (chiamate, download, riepiloghi di gruppo, anteprime vuote, ...).
 */
object MessageExtractor {

    private const val MAX_TEXT_LENGTH = 500

    /** Categorie che non rappresentano un messaggio da trasformare in promemoria. */
    private val BLOCKED_CATEGORIES = setOf(
        Notification.CATEGORY_CALL,
        Notification.CATEGORY_MISSED_CALL,
        Notification.CATEGORY_TRANSPORT,
        Notification.CATEGORY_PROGRESS,
        Notification.CATEGORY_SERVICE,
        Notification.CATEGORY_ALARM,
        Notification.CATEGORY_EVENT,
        Notification.CATEGORY_SYSTEM,
        Notification.CATEGORY_NAVIGATION,
        Notification.CATEGORY_STATUS,
        Notification.CATEGORY_REMINDER,
        Notification.CATEGORY_STOPWATCH,
        Notification.CATEGORY_WORKOUT,
        Notification.CATEGORY_ERROR,
        Notification.CATEGORY_PROMO,
        Notification.CATEGORY_RECOMMENDATION,
    )

    @Suppress("DEPRECATION")
    fun extract(context: Context, sbn: StatusBarNotification): ExtractedMessage? {
        val notification = sbn.notification ?: return null
        val packageName = sbn.packageName ?: return null
        if (packageName == context.packageName) return null

        val flags = notification.flags
        if (flags and Notification.FLAG_GROUP_SUMMARY != 0) return null
        if (flags and Notification.FLAG_ONGOING_EVENT != 0) return null
        if (flags and Notification.FLAG_FOREGROUND_SERVICE != 0) return null

        val category = notification.category
        if (category != null && category in BLOCKED_CATEGORIES) return null

        val extras = notification.extras ?: return null
        // Necessario per deserializzare in modo sicuro eventuali Parcelable annidati.
        extras.classLoader = Bundle::class.java.classLoader

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val conversationTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)
            ?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()?.takeIf { it.isNotEmpty() }

        // Se l'app usa MessagingStyle, l'ultimo messaggio è quello più recente.
        var messageSender: String? = null
        var lastMessage: String? = null
        val messages = runCatching { extras.getParcelableArray(Notification.EXTRA_MESSAGES) }.getOrNull()
        if (messages != null) {
            for (item in messages) {
                val bundle = item as? Bundle ?: continue
                val msgText = bundle.getCharSequence("text")?.toString()?.trim()
                if (msgText.isNullOrEmpty()) continue
                lastMessage = msgText
                // Il mittente può mancare o essere di un tipo non leggibile: non è essenziale.
                messageSender = runCatching { senderName(bundle) }.getOrNull() ?: messageSender
            }
        }

        val body = (lastMessage ?: bigText ?: text)?.trim().orEmpty()
        if (body.isEmpty()) return null

        val sender = messageSender?.takeIf { it.isNotBlank() } ?: conversationTitle ?: title
        if (sender.isBlank()) return null

        val conversation = when {
            conversationTitle != null && conversationTitle != sender -> conversationTitle
            title.isNotBlank() && title != sender -> title
            else -> null
        }

        val cleanBody = body.replace(Regex("\\s+"), " ").take(MAX_TEXT_LENGTH)
        val cleanSender = sender.take(80)
        val postedAt = if (notification.`when` > 0L) notification.`when` else sbn.postTime
        val appLabel = runCatching {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
        }.getOrDefault(packageName)

        return ExtractedMessage(
            packageName = packageName,
            appLabel = appLabel,
            sender = cleanSender,
            conversation = conversation?.take(80),
            text = cleanBody,
            postedAt = postedAt,
            signature = "$packageName|$cleanSender|$cleanBody",
        )
    }

    @Suppress("DEPRECATION")
    private fun senderName(bundle: Bundle): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val person: Person? = bundle.getParcelable("sender_person")
            person?.name?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        }
        return bundle.getCharSequence("sender")?.toString()?.trim()
            ?.takeIf { it.isNotEmpty() && it != "null" }
    }
}
