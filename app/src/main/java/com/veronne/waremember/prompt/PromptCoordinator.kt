package com.veronne.waremember.prompt

import android.content.Context
import com.veronne.waremember.data.Prompt
import com.veronne.waremember.data.Reminder
import com.veronne.waremember.data.ReminderStore
import com.veronne.waremember.data.SettingsStore
import com.veronne.waremember.notifications.ExtractedMessage
import com.veronne.waremember.notifications.NotificationHelper
import com.veronne.waremember.reminders.ReminderScheduler
import com.veronne.waremember.time.ReminderTimeFormatter
import com.veronne.waremember.time.ReminderTimeParser
import java.time.ZonedDateTime
import java.util.UUID

/**
 * Cuore del flusso: messaggio in arrivo -> proposta (Sì/No) -> promemoria pianificato.
 */
object PromptCoordinator {

    /** Pacchetto fittizio usato dalla funzione "Simula messaggio". */
    const val DEMO_PACKAGE = "com.veronne.waremember.demo"

    private const val DEDUPE_WINDOW_MS = 90_000L
    private const val RECOMPUTE_MARGIN_MS = 5_000L

    /** Firma -> istante in cui è stata vista: evita di chiedere due volte lo stesso messaggio. */
    private val recentSignatures = HashMap<String, Long>()

    /**
     * Interpreta il messaggio, calcola l'orario e mostra la proposta.
     * @return true se la proposta è stata creata, false se era un duplicato.
     */
    @Synchronized
    fun handleIncoming(
        context: Context,
        incoming: ExtractedMessage,
        now: ZonedDateTime = ZonedDateTime.now(),
    ): Boolean {
        val app = context.applicationContext
        val store = ReminderStore.get(app)
        val nowMs = now.toInstant().toEpochMilli()

        val lastSeen = recentSignatures[incoming.signature]
        if (lastSeen != null && nowMs - lastSeen in 0..DEDUPE_WINDOW_MS) return false

        // Dedupe anche dopo un riavvio del processo: guarda le proposte ancora in attesa.
        val alreadyPending = store.prompts().any {
            it.signature == incoming.signature && nowMs - it.createdAt in 0..DEDUPE_WINDOW_MS
        }
        if (alreadyPending) return false
        if (recentSignatures.size > 256) {
            recentSignatures.entries.removeAll { nowMs - it.value > DEDUPE_WINDOW_MS }
        }
        recentSignatures[incoming.signature] = nowMs

        val settings = SettingsStore.get(app)
        val parsed = ReminderTimeParser.parse(incoming.text, now, settings.delayMinutes)
        val prompt = Prompt(
            id = UUID.randomUUID().toString(),
            sender = incoming.sender,
            conversation = incoming.conversation,
            message = incoming.text,
            packageName = incoming.packageName,
            appLabel = incoming.appLabel,
            createdAt = nowMs,
            proposedAt = parsed.time.toInstant().toEpochMilli(),
            timeSource = parsed.source,
            matchedText = parsed.matchedText,
            signature = incoming.signature,
        )
        store.putPrompt(prompt)
        NotificationHelper.showPrompt(app, prompt)
        return true
    }

    /** L'utente ha risposto "Sì": crea e pianifica il promemoria. */
    fun accept(context: Context, promptId: String, now: ZonedDateTime = ZonedDateTime.now()): Reminder? {
        val app = context.applicationContext
        val store = ReminderStore.get(app)
        val prompt = store.removePrompt(promptId) ?: return null
        NotificationHelper.cancelPrompt(app, promptId)

        val nowMs = now.toInstant().toEpochMilli()
        // Se l'utente tocca "Sì" quando l'orario proposto è ormai passato
        // (es. molto tempo dopo), l'orario viene ricalcolato adesso.
        val recompute = prompt.proposedAt <= nowMs + RECOMPUTE_MARGIN_MS
        val parsed = if (recompute) {
            ReminderTimeParser.parse(prompt.message, now, SettingsStore.get(app).delayMinutes)
        } else {
            null
        }
        val reminder = Reminder(
            id = UUID.randomUUID().toString(),
            sender = prompt.sender,
            conversation = prompt.conversation,
            message = prompt.message,
            packageName = prompt.packageName,
            appLabel = prompt.appLabel,
            createdAt = nowMs,
            triggerAt = parsed?.time?.toInstant()?.toEpochMilli() ?: prompt.proposedAt,
            timeSource = parsed?.source ?: prompt.timeSource,
            matchedText = if (parsed != null) parsed.matchedText else prompt.matchedText,
        )
        store.upsert(reminder)
        ReminderScheduler.schedule(app, reminder)
        NotificationHelper.showConfirmation(app, reminder)
        return reminder
    }

    /** L'utente ha risposto "No": la proposta viene scartata. */
    fun decline(context: Context, promptId: String) {
        val app = context.applicationContext
        ReminderStore.get(app).removePrompt(promptId)
        NotificationHelper.cancelPrompt(app, promptId)
    }

    /** Messaggio fittizio per provare il flusso senza aspettare notifiche reali. */
    fun demoMessage(sender: String, text: String): ExtractedMessage {
        val senderClean = sender.trim().ifEmpty { "Tizio" }.take(80)
        val textClean = text.trim().replace(Regex("\\s+"), " ").take(500)
        return ExtractedMessage(
            packageName = DEMO_PACKAGE,
            appLabel = "Demo",
            sender = senderClean,
            conversation = null,
            text = textClean,
            postedAt = System.currentTimeMillis(),
            signature = "$DEMO_PACKAGE|$senderClean|$textClean",
        )
    }

    fun formatProposal(proposedAt: Long, now: ZonedDateTime = ZonedDateTime.now()): String =
        ReminderTimeFormatter.format(proposedAt, now)
}
