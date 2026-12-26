package com.veronne.waremember.time

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class ReminderTimeParserTest {

    private val zone: ZoneId = ZoneId.of("Europe/Rome")

    /** Martedì 10 marzo 2026, 14:07. */
    private val now: ZonedDateTime = t(2026, 3, 10, 14, 7)

    private fun t(y: Int, m: Int, d: Int, h: Int, min: Int): ZonedDateTime =
        ZonedDateTime.of(y, m, d, h, min, 0, 0, zone)

    private fun parse(text: String, base: ZonedDateTime = now, delay: Int = 60): ParsedReminderTime =
        ReminderTimeParser.parse(text, base, delay)

    private fun assertParsed(
        text: String,
        expected: ZonedDateTime,
        source: TimeSource,
        matched: String? = null,
        checkMatched: Boolean = matched != null,
        base: ZonedDateTime = now,
        delay: Int = 60,
    ) {
        val result = parse(text, base, delay)
        assertEquals("orario per «$text»", expected, result.time)
        assertEquals("fonte per «$text»", source, result.source)
        if (checkMatched) assertEquals("frammento per «$text»", matched, result.matchedText)
    }

    // ------------------------------------------------------------ durata relativa

    @Test
    fun `durata relativa in ore e minuti`() {
        assertParsed("Ci vediamo tra 2 ore", t(2026, 3, 10, 16, 7), TimeSource.EXPLICIT, "tra 2 ore")
        assertParsed("tra 30 minuti", t(2026, 3, 10, 14, 37), TimeSource.EXPLICIT, "tra 30 minuti")
        assertParsed("rispondi fra mezz'ora", t(2026, 3, 10, 14, 37), TimeSource.EXPLICIT, "fra mezz'ora")
        assertParsed("tra un'ora", t(2026, 3, 10, 15, 7), TimeSource.EXPLICIT, "tra un'ora")
        assertParsed("tra un’ora", t(2026, 3, 10, 15, 7), TimeSource.EXPLICIT, "tra un'ora")
        assertParsed("tra un'ora e mezza", t(2026, 3, 10, 15, 37), TimeSource.EXPLICIT)
        assertParsed("tra 2 ore e un quarto", t(2026, 3, 10, 16, 22), TimeSource.EXPLICIT)
        assertParsed("tra 2 ore e 15 minuti", t(2026, 3, 10, 16, 22), TimeSource.EXPLICIT)
        assertParsed("tra 10 min", t(2026, 3, 10, 14, 17), TimeSource.EXPLICIT)
        assertParsed("tra un quarto d'ora", t(2026, 3, 10, 14, 22), TimeSource.EXPLICIT, "tra un quarto d'ora")
    }

    @Test
    fun `durata relativa in giorni settimane e mesi`() {
        assertParsed("tra 1 giorno", t(2026, 3, 11, 14, 7), TimeSource.EXPLICIT, "tra 1 giorno")
        assertParsed("tra due settimane", t(2026, 3, 24, 14, 7), TimeSource.EXPLICIT)
        assertParsed("tra un mese", t(2026, 4, 10, 14, 7), TimeSource.EXPLICIT)
        assertParsed("tra 0 minuti", t(2026, 3, 10, 14, 8), TimeSource.EXPLICIT)
        assertParsed("tra 10 minuti", t(2026, 3, 10, 14, 17), TimeSource.EXPLICIT, checkMatched = false)
    }

    @Test
    fun `durata relativa attraverso il cambio dell'ora legale`() {
        val beforeDst = t(2026, 3, 28, 23, 30)
        assertParsed("tra 3 ore", t(2026, 3, 29, 3, 30), TimeSource.EXPLICIT, base = beforeDst)
        assertParsed("tra 1 giorno", t(2026, 3, 29, 23, 30), TimeSource.EXPLICIT, base = beforeDst)
    }

    // ------------------------------------------------------------ ora esplicita

    @Test
    fun `ora esplicita nella stessa giornata`() {
        assertParsed("Ci vediamo alle 18:30", t(2026, 3, 10, 18, 30), TimeSource.EXPLICIT, "alle 18:30")
        assertParsed("alle 15.45", t(2026, 3, 10, 15, 45), TimeSource.EXPLICIT, "alle 15.45")
        assertParsed("ore 17", t(2026, 3, 10, 17, 0), TimeSource.EXPLICIT, "ore 17")
        assertParsed("h 16", t(2026, 3, 10, 16, 0), TimeSource.EXPLICIT, "h 16")
        assertParsed("h16", t(2026, 3, 10, 16, 0), TimeSource.EXPLICIT, "h16")
        assertParsed("alle 20", t(2026, 3, 10, 20, 0), TimeSource.EXPLICIT, "alle 20")
        assertParsed("15:30", t(2026, 3, 10, 15, 30), TimeSource.EXPLICIT, "15:30")
        assertParsed("entro le 18", t(2026, 3, 10, 18, 0), TimeSource.EXPLICIT, "entro le 18")
        assertParsed("per le 17:15", t(2026, 3, 10, 17, 15), TimeSource.EXPLICIT, "per le 17:15")
    }

    @Test
    fun `ora esplicita gia passata slitta a domani`() {
        assertParsed("alle 9", t(2026, 3, 11, 9, 0), TimeSource.EXPLICIT, "alle 9")
        assertParsed("passo alle 09:05", t(2026, 3, 11, 9, 5), TimeSource.EXPLICIT, "alle 09:05")
        assertParsed("12:00", t(2026, 3, 11, 12, 0), TimeSource.EXPLICIT, "12:00")
        assertParsed("all'una", t(2026, 3, 11, 13, 0), TimeSource.EXPLICIT, "all'una")
        assertParsed("all'una", t(2026, 3, 10, 13, 0), TimeSource.EXPLICIT, base = t(2026, 3, 10, 11, 0))
        assertParsed("alle 15", t(2026, 3, 10, 15, 0), TimeSource.EXPLICIT, base = t(2026, 3, 10, 14, 59, ))
    }

    @Test
    fun `ora non valida non viene interpretata`() {
        assertParsed("alle 25", t(2026, 3, 10, 15, 15), TimeSource.HEURISTIC, checkMatched = false)
        assertParsed("alle 15:75", t(2026, 3, 10, 15, 15), TimeSource.HEURISTIC, checkMatched = false)
    }

    @Test
    fun `vince la prima ora citata nel messaggio`() {
        assertParsed(
            "Ci vediamo alle 15 e poi alle 20",
            t(2026, 3, 10, 15, 0),
            TimeSource.EXPLICIT,
            "alle 15",
        )
        assertParsed(
            "dalle 9 alle 17 sono in ufficio",
            t(2026, 3, 11, 9, 0),
            TimeSource.EXPLICIT,
            "dalle 9",
        )
    }

    // ------------------------------------------------------------ parole chiave del giorno

    @Test
    fun `oggi domani e dopodomani con ora`() {
        assertParsed("domani alle 15", t(2026, 3, 11, 15, 0), TimeSource.EXPLICIT, "domani alle 15")
        assertParsed("domani alle 9:30", t(2026, 3, 11, 9, 30), TimeSource.EXPLICIT, "domani alle 9:30")
        assertParsed("dopodomani alle 9:30", t(2026, 3, 12, 9, 30), TimeSource.EXPLICIT, "dopodomani alle 9:30")
        assertParsed("dopo domani alle 9:30", t(2026, 3, 12, 9, 30), TimeSource.EXPLICIT, "dopo domani alle 9:30")
        assertParsed("oggi alle 18", t(2026, 3, 10, 18, 0), TimeSource.EXPLICIT, "oggi alle 18")
        assertParsed("oggi alle 9", t(2026, 3, 11, 9, 0), TimeSource.EXPLICIT, "oggi alle 9")
        assertParsed("Ciao\nci vediamo domani\nalle 15", t(2026, 3, 11, 15, 0), TimeSource.EXPLICIT, "domani alle 15")
    }

    @Test
    fun `solo il giorno senza ora usa le nove del mattino`() {
        assertParsed("domani", t(2026, 3, 11, 9, 0), TimeSource.TEXT_INFERRED, "domani")
        assertParsed("Ci vediamo domani!", t(2026, 3, 11, 9, 0), TimeSource.TEXT_INFERRED, "domani")
        assertParsed("dopodomani", t(2026, 3, 12, 9, 0), TimeSource.TEXT_INFERRED, "dopodomani")
    }

    // ------------------------------------------------------------ fasce della giornata

    @Test
    fun `stasera e le altre fasce con ora`() {
        assertParsed("stasera alle 20:30", t(2026, 3, 10, 20, 30), TimeSource.EXPLICIT, "stasera alle 20:30")
        assertParsed("stasera alle 8", t(2026, 3, 10, 20, 0), TimeSource.EXPLICIT, "stasera alle 8")
        assertParsed("domani mattina alle 8", t(2026, 3, 11, 8, 0), TimeSource.EXPLICIT, "domani mattina alle 8")
        assertParsed("domani pomeriggio alle 4", t(2026, 3, 11, 16, 0), TimeSource.EXPLICIT, "domani pomeriggio alle 4")
        assertParsed("alle 9 di sera", t(2026, 3, 10, 21, 0), TimeSource.EXPLICIT, "alle 9 di sera")
        assertParsed("questa sera alle 21", t(2026, 3, 10, 21, 0), TimeSource.EXPLICIT, "questa sera alle 21")
        assertParsed("a cena alle 9", t(2026, 3, 10, 21, 0), TimeSource.EXPLICIT, "a cena alle 9")
        assertParsed("domani alle 3", t(2026, 3, 11, 3, 0), TimeSource.EXPLICIT, "domani alle 3")
        assertParsed("all'una di notte", t(2026, 3, 11, 1, 0), TimeSource.EXPLICIT, "all'una di notte")
    }

    @Test
    fun `fasce senza ora usano l'orario tipico`() {
        assertParsed("stasera", t(2026, 3, 10, 20, 0), TimeSource.TEXT_INFERRED, "stasera")
        assertParsed("domani sera", t(2026, 3, 11, 20, 0), TimeSource.TEXT_INFERRED, "domani sera")
        assertParsed("domani in mattinata", t(2026, 3, 11, 9, 0), TimeSource.TEXT_INFERRED, "domani in mattinata")
        assertParsed("domani pomeriggio", t(2026, 3, 11, 15, 0), TimeSource.TEXT_INFERRED, "domani pomeriggio")
        assertParsed("domani notte", t(2026, 3, 11, 23, 0), TimeSource.TEXT_INFERRED, "domani notte")
        assertParsed("a pranzo", t(2026, 3, 10, 14, 40), TimeSource.TEXT_INFERRED, "a pranzo")
        assertParsed("a pranzo", t(2026, 3, 10, 12, 30), TimeSource.TEXT_INFERRED, "a pranzo", base = t(2026, 3, 10, 11, 0))
        assertParsed("a cena", t(2026, 3, 10, 20, 0), TimeSource.TEXT_INFERRED, "a cena")
        assertParsed("domani a cena", t(2026, 3, 11, 20, 0), TimeSource.TEXT_INFERRED, "domani a cena")
    }

    @Test
    fun `fascia ormai passata oggi viene proposta tra poco`() {
        assertParsed("stamattina", t(2026, 3, 10, 9, 0), TimeSource.TEXT_INFERRED, base = t(2026, 3, 10, 8, 0))
        assertParsed("stamattina", t(2026, 3, 10, 10, 30), TimeSource.TEXT_INFERRED, base = t(2026, 3, 10, 10, 0))
        assertParsed("stasera", t(2026, 3, 11, 0, 10), TimeSource.TEXT_INFERRED, base = t(2026, 3, 10, 23, 40))
    }

    // ------------------------------------------------------------ giorni della settimana

    @Test
    fun `giorni della settimana`() {
        assertParsed("lunedì alle 9", t(2026, 3, 16, 9, 0), TimeSource.EXPLICIT, "lunedì alle 9")
        assertParsed("LUNEDÌ alle 9", t(2026, 3, 16, 9, 0), TimeSource.EXPLICIT, "lunedì alle 9")
        assertParsed("martedì alle 10", t(2026, 3, 17, 10, 0), TimeSource.EXPLICIT, "martedì alle 10")
        assertParsed("giovedì alle 9", t(2026, 3, 12, 9, 0), TimeSource.EXPLICIT, "giovedì alle 9")
        assertParsed("venerdì sera alle 20", t(2026, 3, 13, 20, 0), TimeSource.EXPLICIT, "venerdì sera alle 20")
        assertParsed("domenica", t(2026, 3, 15, 9, 0), TimeSource.TEXT_INFERRED, "domenica")
        assertParsed("ci vediamo martedì prossimo alle 10", t(2026, 3, 17, 10, 0), TimeSource.EXPLICIT, "martedì, alle 10")
    }

    @Test
    fun `giorni ricorrenti o passati non contano`() {
        assertParsed("ogni lunedì alle 9", t(2026, 3, 11, 9, 0), TimeSource.EXPLICIT, "alle 9")
        assertParsed("lunedì scorso alle 15", t(2026, 3, 10, 15, 0), TimeSource.EXPLICIT, "alle 15")
    }

    // ------------------------------------------------------------ date esplicite

    @Test
    fun `date numeriche`() {
        assertParsed("25/12 alle 10", t(2026, 12, 25, 10, 0), TimeSource.EXPLICIT, "25/12 alle 10")
        assertParsed("il 25/12 alle 10", t(2026, 12, 25, 10, 0), TimeSource.EXPLICIT, "il 25/12 alle 10")
        assertParsed("5/1", t(2027, 1, 5, 9, 0), TimeSource.TEXT_INFERRED, "5/1")
        assertParsed("25/12/2026 alle 18:30", t(2026, 12, 25, 18, 30), TimeSource.EXPLICIT, "25/12/2026 alle 18:30")
        assertParsed("25/12/26 alle 18:30", t(2026, 12, 25, 18, 30), TimeSource.EXPLICIT, "25/12/26 alle 18:30")
        assertParsed("31/12/2026 alle 23:30", t(2026, 12, 31, 23, 30), TimeSource.EXPLICIT)
        assertParsed("29/02/2028", t(2028, 2, 29, 9, 0), TimeSource.TEXT_INFERRED, "29/02/2028")
        assertParsed("il 5/1/2027", t(2027, 1, 5, 9, 0), TimeSource.TEXT_INFERRED, "il 5/1/2027")
    }

    @Test
    fun `date con il nome del mese`() {
        assertParsed("il 5 gennaio alle 9", t(2027, 1, 5, 9, 0), TimeSource.EXPLICIT, "il 5 gennaio alle 9")
        assertParsed("1 maggio", t(2026, 5, 1, 9, 0), TimeSource.TEXT_INFERRED, "1 maggio")
        assertParsed("il primo giugno alle 10", t(2026, 6, 1, 10, 0), TimeSource.EXPLICIT, "il primo giugno alle 10")
        assertParsed("15 dicembre 2026 alle 20", t(2026, 12, 15, 20, 0), TimeSource.EXPLICIT, "15 dicembre 2026 alle 20")
    }

    @Test
    fun `date inesistenti o gia passate vengono ignorate`() {
        assertParsed("31/02", t(2026, 3, 10, 15, 15), TimeSource.HEURISTIC, checkMatched = false)
        assertParsed("29/02/2026", t(2026, 3, 10, 15, 15), TimeSource.HEURISTIC, checkMatched = false)
        assertParsed("25/12/2024", t(2026, 3, 10, 15, 15), TimeSource.HEURISTIC, checkMatched = false)
    }

    // ------------------------------------------------------------ mezzogiorno, mezzanotte, una

    @Test
    fun `mezzogiorno e mezzanotte`() {
        assertParsed("a mezzogiorno", t(2026, 3, 11, 12, 0), TimeSource.EXPLICIT, "a mezzogiorno")
        assertParsed("domani a mezzogiorno", t(2026, 3, 11, 12, 0), TimeSource.EXPLICIT, "domani a mezzogiorno")
        assertParsed("per mezzogiorno", t(2026, 3, 11, 12, 0), TimeSource.EXPLICIT, "per mezzogiorno")
        assertParsed("a mezzanotte", t(2026, 3, 11, 0, 0), TimeSource.EXPLICIT, "a mezzanotte")
        assertParsed("stasera a mezzanotte", t(2026, 3, 11, 0, 0), TimeSource.EXPLICIT, "stasera a mezzanotte")
        assertParsed("domani a mezzanotte", t(2026, 3, 12, 0, 0), TimeSource.EXPLICIT, "domani a mezzanotte")
        assertParsed("domani alle 00:00", t(2026, 3, 11, 0, 0), TimeSource.EXPLICIT, "domani alle 00:00")
    }

    // ------------------------------------------------------------ fallback "orario migliore"

    @Test
    fun `senza riferimenti temporali si usa la proposta migliore`() {
        val result = parse("Mi chiami quando puoi?")
        assertEquals(t(2026, 3, 10, 15, 15), result.time)
        assertEquals(TimeSource.HEURISTIC, result.source)
        assertNull(result.matchedText)

        assertEquals(t(2026, 3, 10, 14, 45), parse("ok", delay = 30).time)
        assertEquals(t(2026, 3, 10, 15, 45), parse("ok", delay = 90).time)
        assertParsed("", t(2026, 3, 10, 15, 15), TimeSource.HEURISTIC, checkMatched = false)
        assertParsed("tra poco", t(2026, 3, 10, 15, 15), TimeSource.HEURISTIC, checkMatched = false)
        assertParsed("Ho 2 gatti e 3 cani", t(2026, 3, 10, 15, 15), TimeSource.HEURISTIC, checkMatched = false)
        assertParsed("ti scrivo per 2 ore", t(2026, 3, 10, 15, 15), TimeSource.HEURISTIC, checkMatched = false)
        assertParsed("entro 2 giorni", t(2026, 3, 10, 15, 15), TimeSource.HEURISTIC, checkMatched = false)
    }

    @Test
    fun `bestTime rispetta la fascia 8-21`() {
        assertEquals(t(2026, 3, 10, 8, 0), ReminderTimeParser.bestTime(t(2026, 3, 10, 6, 0)).time)
        assertEquals(t(2026, 3, 10, 8, 0), ReminderTimeParser.bestTime(t(2026, 3, 10, 7, 30), 15).time)
        assertEquals(t(2026, 3, 10, 20, 45), ReminderTimeParser.bestTime(t(2026, 3, 10, 19, 45)).time)
        assertEquals(t(2026, 3, 10, 21, 0), ReminderTimeParser.bestTime(t(2026, 3, 10, 20, 0)).time)
        assertEquals(t(2026, 3, 11, 8, 0), ReminderTimeParser.bestTime(t(2026, 3, 10, 20, 30)).time)
        assertEquals(t(2026, 3, 11, 8, 0), ReminderTimeParser.bestTime(t(2026, 3, 10, 22, 0)).time)
        assertEquals(t(2026, 3, 11, 8, 0), ReminderTimeParser.bestTime(t(2026, 3, 10, 23, 45), 15).time)
        assertEquals(TimeSource.HEURISTIC, ReminderTimeParser.bestTime(now).source)
    }

    // ------------------------------------------------------------ frammento e casi misti

    @Test
    fun `frammento estratto dal messaggio`() {
        assertParsed(
            "Ciao! Domani sera alle 20:30 andiamo al cinema",
            t(2026, 3, 11, 20, 30),
            TimeSource.EXPLICIT,
            "domani sera alle 20:30",
        )
        assertParsed(
            "ok ci vediamo stasera alle 8 in centro",
            t(2026, 3, 10, 20, 0),
            TimeSource.EXPLICIT,
            "stasera alle 8",
        )
        assertParsed(
            "Passo a prenderti alle 19:15",
            t(2026, 3, 10, 19, 15),
            TimeSource.EXPLICIT,
            "alle 19:15",
        )
    }

    @Test
    fun `normalizzazione del testo`() {
        assertEquals("lunedi alle 9", ReminderTimeParser.normalize("  LUNEDÌ   alle\n9  "))
        assertEquals("un'ora", ReminderTimeParser.normalize("un’ora"))
    }
}
