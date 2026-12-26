package com.veronne.waremember.time

import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Formattazione "umana" in italiano degli orari dei promemoria. */
object ReminderTimeFormatter {

    private val WEEKDAYS = listOf(
        "lunedì", "martedì", "mercoledì", "giovedì", "venerdì", "sabato", "domenica",
    )
    private val MONTHS = listOf(
        "gennaio", "febbraio", "marzo", "aprile", "maggio", "giugno",
        "luglio", "agosto", "settembre", "ottobre", "novembre", "dicembre",
    )
    private val CLOCK: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ITALIAN)

    /** "15:30" */
    fun formatClock(time: ZonedDateTime): String = time.format(CLOCK)

    /**
     * Esempi:
     * - "Oggi alle 15:30"
     * - "Domani alle 09:00"
     * - "Dopodomani alle 09:00"
     * - "Ieri alle 18:00"
     * - "Lunedì 16 marzo alle 09:00"
     * - "Martedì 5 gennaio 2027 alle 09:00" (anno incluso solo se diverso da [now])
     */
    fun format(time: ZonedDateTime, now: ZonedDateTime = ZonedDateTime.now(time.zone)): String {
        val target = time.withZoneSameInstant(now.zone)
        val days = ChronoUnit.DAYS.between(now.toLocalDate(), target.toLocalDate())
        val dayPart = when (days) {
            0L -> "Oggi"
            1L -> "Domani"
            2L -> "Dopodomani"
            -1L -> "Ieri"
            else -> buildString {
                val weekday = WEEKDAYS[target.dayOfWeek.value - 1]
                append(weekday.replaceFirstChar { it.titlecase(Locale.ITALIAN) })
                append(' ').append(target.dayOfMonth).append(' ').append(MONTHS[target.monthValue - 1])
                if (target.year != now.year) append(' ').append(target.year)
            }
        }
        return "$dayPart alle ${target.format(CLOCK)}"
    }

    fun format(epochMillis: Long, now: ZonedDateTime = ZonedDateTime.now()): String =
        format(Instant.ofEpochMilli(epochMillis).atZone(now.zone), now)
}
