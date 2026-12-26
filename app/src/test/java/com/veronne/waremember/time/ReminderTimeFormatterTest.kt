package com.veronne.waremember.time

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class ReminderTimeFormatterTest {

    private val zone: ZoneId = ZoneId.of("Europe/Rome")
    private val now: ZonedDateTime = ZonedDateTime.of(2026, 3, 10, 14, 7, 0, 0, zone)

    private fun t(y: Int, m: Int, d: Int, h: Int, min: Int): ZonedDateTime =
        ZonedDateTime.of(y, m, d, h, min, 0, 0, zone)

    @Test
    fun `giorni relativi`() {
        assertEquals("Oggi alle 14:07", ReminderTimeFormatter.format(now, now))
        assertEquals("Oggi alle 18:00", ReminderTimeFormatter.format(t(2026, 3, 10, 18, 0), now))
        assertEquals("Domani alle 09:05", ReminderTimeFormatter.format(t(2026, 3, 11, 9, 5), now))
        assertEquals("Dopodomani alle 20:30", ReminderTimeFormatter.format(t(2026, 3, 12, 20, 30), now))
        assertEquals("Ieri alle 18:00", ReminderTimeFormatter.format(t(2026, 3, 9, 18, 0), now))
    }

    @Test
    fun `date piu lontane`() {
        assertEquals("Lunedì 16 marzo alle 09:00", ReminderTimeFormatter.format(t(2026, 3, 16, 9, 0), now))
        assertEquals("Martedì 7 aprile alle 15:30", ReminderTimeFormatter.format(t(2026, 4, 7, 15, 30), now))
        assertEquals(
            "Martedì 5 gennaio 2027 alle 09:00",
            ReminderTimeFormatter.format(t(2027, 1, 5, 9, 0), now),
        )
        assertEquals("Giovedì 31 dicembre alle 23:59", ReminderTimeFormatter.format(t(2026, 12, 31, 23, 59), now))
    }

    @Test
    fun `formatta anche epoch millis`() {
        val target = t(2026, 3, 11, 9, 5)
        assertEquals("Domani alle 09:05", ReminderTimeFormatter.format(target.toInstant().toEpochMilli(), now))
    }
}
