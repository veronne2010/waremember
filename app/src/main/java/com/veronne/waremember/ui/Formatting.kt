package com.veronne.waremember.ui

import com.veronne.waremember.data.Reminder
import com.veronne.waremember.time.TimeSource
import com.veronne.waremember.time.description
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.Locale

/** Frase che spiega da dove viene l'orario ("Orario ricavato dal messaggio: «domani alle 15»"). */
fun originText(source: TimeSource, matchedText: String?): String = when (source) {
    TimeSource.HEURISTIC -> "Nessun orario nel messaggio: orario migliore stimato"
    TimeSource.MANUAL -> "Orario impostato a mano"
    TimeSource.SNOOZED -> "Promemoria rimandato"
    else -> {
        val base = source.description().replaceFirstChar { it.uppercase(Locale.ITALIAN) }
        if (!matchedText.isNullOrBlank()) "$base: «$matchedText»" else base
    }
}

fun reminderOriginText(reminder: Reminder): String = originText(reminder.timeSource, reminder.matchedText)

/** "09:05" */
fun formatClock(hour: Int, minute: Int): String = String.format(Locale.ITALIAN, "%02d:%02d", hour, minute)

private val SHORT_MONTHS = listOf(
    "gen", "feb", "mar", "apr", "mag", "giu", "lug", "ago", "set", "ott", "nov", "dic",
)

/** Etichetta compatta per il pulsante della data: "Oggi", "Domani", "16 mar" o "5 gen 2027". */
fun formatDateButton(date: LocalDate, today: LocalDate): String = when (date) {
    today -> "Oggi"
    today.plusDays(1) -> "Domani"
    today.minusDays(1) -> "Ieri"
    else -> buildString {
        append(date.dayOfMonth).append(' ').append(SHORT_MONTHS[date.monthValue - 1])
        if (date.year != today.year) append(' ').append(date.year)
    }
}

/** "Oggi alle 15:30", riusando il formattatore principale. */
fun formatDateTime(time: ZonedDateTime, now: ZonedDateTime = ZonedDateTime.now(time.zone)): String =
    com.veronne.waremember.time.ReminderTimeFormatter.format(time, now)

/** Iniziale per l'avatar (prima lettera o simbolo). */
fun initialOf(name: String): String {
    val trimmed = name.trim()
    if (trimmed.isEmpty()) return "?"
    return trimmed.substring(0, 1).uppercase(Locale.ITALIAN)
}

/** Utile per i testi "1 app" / "2 app". */
fun pluralize(count: Int, singular: String, plural: String): String = if (count == 1) singular else plural

/** Data + ora locali correnti (per i calcoli di anteprima). */
fun ZonedDateTime.withTime(hour: Int, minute: Int): ZonedDateTime =
    with(LocalTime.of(hour, minute))
