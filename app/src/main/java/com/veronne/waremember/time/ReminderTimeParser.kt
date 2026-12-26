package com.veronne.waremember.time

import java.text.Normalizer
import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.Locale

/** Da dove nasce l'orario proposto per un promemoria. */
enum class TimeSource {
    /** Orario ricavato esplicitamente dal testo ("domani alle 15", "tra 2 ore"). */
    EXPLICIT,

    /** Solo il giorno o la fascia della giornata erano nel testo ("stasera", "domani"). */
    TEXT_INFERRED,

    /** Nessun orario nel messaggio: è la proposta "migliore" calcolata dall'app. */
    HEURISTIC,

    /** Orario modificato a mano dall'utente. */
    MANUAL,

    /** Promemoria rimandato. */
    SNOOZED,
}

/** Risultato dell'interpretazione di un messaggio. */
data class ParsedReminderTime(
    val time: ZonedDateTime,
    val source: TimeSource,
    /** Frammento di testo da cui è stato ricavato l'orario, se presente. */
    val matchedText: String? = null,
)

/**
 * Motore che trasforma il testo di un messaggio in un orario per il promemoria.
 *
 * È puro Kotlin (nessuna dipendenza da Android) così può essere testato sulla JVM.
 * Tutte le date vengono risolte nel fuso orario di [now].
 */
object ReminderTimeParser {

    /** Un promemoria non viene mai pianificato "adesso": serve almeno questo margine. */
    private const val MIN_LEAD_SECONDS = 20L

    /** Fascia "sana" in cui collocare un promemoria quando il messaggio non indica un'ora. */
    private const val BEST_WINDOW_START_HOUR = 8
    private const val BEST_WINDOW_END_HOUR = 21

    private val NUMBER_WORDS = mapOf(
        "un" to 1.0, "una" to 1.0, "uno" to 1.0, "un'" to 1.0,
        "mezz'" to 0.5, "mezza" to 0.5, "mezzo" to 0.5,
        "due" to 2.0, "tre" to 3.0, "quattro" to 4.0, "cinque" to 5.0, "sei" to 6.0,
        "sette" to 7.0, "otto" to 8.0, "nove" to 9.0, "dieci" to 10.0,
        "undici" to 11.0, "dodici" to 12.0, "quindici" to 15.0,
        "venti" to 20.0, "trenta" to 30.0, "quaranta" to 40.0, "cinquanta" to 50.0,
    )

    private val MONTHS = mapOf(
        "gennaio" to 1, "febbraio" to 2, "marzo" to 3, "aprile" to 4,
        "maggio" to 5, "giugno" to 6, "luglio" to 7, "agosto" to 8,
        "settembre" to 9, "ottobre" to 10, "novembre" to 11, "dicembre" to 12,
    )

    private val WEEKDAYS = mapOf(
        "lunedi" to DayOfWeek.MONDAY,
        "martedi" to DayOfWeek.TUESDAY,
        "mercoledi" to DayOfWeek.WEDNESDAY,
        "giovedi" to DayOfWeek.THURSDAY,
        "venerdi" to DayOfWeek.FRIDAY,
        "sabato" to DayOfWeek.SATURDAY,
        "domenica" to DayOfWeek.SUNDAY,
    )

    private val ACCENT_FIXES = listOf(
        "lunedi" to "lunedì",
        "martedi" to "martedì",
        "mercoledi" to "mercoledì",
        "giovedi" to "giovedì",
        "venerdi" to "venerdì",
    )

    // ---------------------------------------------------------------- regex

    private val relativeRegex = Regex(
        "\\b(?:tra|fra)\\s+(?<n>\\d+|un'|un|una|uno|mezz'|mezza|mezzo|due|tre|quattro|cinque|sei|sette|otto|nove|dieci|undici|dodici|quindici|venti|trenta|quaranta|cinquanta)\\s*" +
            "(?<unit>minut[oi]|min|or[ae]|giorn[oi]|giornat[ae]|settiman[ae]|mes[ei])\\b" +
            "(?:\\s+e\\s+(?:(?<half>mezz[ao]|un\\s+quarto)|(?<extra>\\d+)\\s+minut[oi]))?"
    )

    private val quarterHourRegex = Regex("\\b(?:tra|fra)\\s+un\\s+quarto\\s+d'ora\\b")
    private val simpleDayRegex = Regex("\\b(dopodomani|dopo\\s+domani|domani|oggi)\\b")
    private val weekdayRegex = Regex("\\b(lunedi|martedi|mercoledi|giovedi|venerdi|sabato|domenica)\\b")
    private val everyPrefixRegex = Regex("(?:\\bogni|\\btutti\\s+i|\\btutte\\s+le)\\s+(?:il\\s+|la\\s+)?$")
    private val pastSuffixRegex = Regex("^\\s+(?:scors[oa]|passat[oa])\\b")

    private val numericDateRegex = Regex(
        "(?<![\\d/])(?:(?:\\bil)\\s+)?(?<d>0?[1-9]|[12]\\d|3[01])/(?<m>0?[1-9]|1[0-2])(?:/(?<y>\\d{4}|\\d{2}))?(?![\\d/])"
    )
    private val monthNameDateRegex = Regex(
        "(?:(?:\\bil)\\s+)?(?<d>primo|0?[1-9]|[12]\\d|3[01])\\s+" +
            "(?<mon>gennaio|febbraio|marzo|aprile|maggio|giugno|luglio|agosto|settembre|ottobre|novembre|dicembre)" +
            "(?:\\s+(?<y>\\d{4}))?\\b"
    )

    private val stamattinaRegex = Regex("\\bstamattina\\b|\\bstamani\\b")
    private val stanotteRegex = Regex("\\bstanotte\\b")
    private val staseraRegex = Regex("\\bstasera\\b")
    private val morningPartRegex = Regex("\\b(?:questa|di|della|in)\\s+mattina(?:ta)?\\b")
    private val afternoonPartRegex = Regex("\\b(?:questo|nel|di|del|in)\\s+pomeriggio\\b")
    private val eveningPartRegex = Regex("\\b(?:questa|di|della|in)\\s+sera(?:ta)?\\b")
    private val nightPartRegex = Regex("\\b(?:questa|di|della|in|durante\\s+la)\\s+notte\\b")
    private val lunchPartRegex = Regex("\\b(?:a|per|ora\\s+di)\\s+pranzo\\b")
    private val dinnerPartRegex = Regex("\\b(?:a|per|ora\\s+di)\\s+cena\\b")
    private val dayWithPartRegex = Regex(
        "\\b(?:oggi|domani|dopodomani|dopo\\s+domani|lunedi|martedi|mercoledi|giovedi|venerdi|sabato|domenica)" +
            "\\s+(?:in\\s+|di\\s+)?(?<part>mattina|mattino|mattinata|pomeriggio|sera|serata|notte)\\b"
    )

    private val noonRegex = Regex("\\b(?:(?:a|verso|per|entro|dopo)\\s+(?:le\\s+)?)?mezzogiorno\\b")
    private val midnightRegex = Regex("\\b(?:(?:a|verso|per|entro|dopo)\\s+(?:le\\s+)?)?mezzanotte\\b")
    private val oneAmRegex = Regex("\\ball'una\\b")
    private val prepositionClockRegex = Regex(
        "\\b(?<prep>prima\\s+delle|prima\\s+le|verso\\s+le|entro\\s+le|circa\\s+le|dopo\\s+le|per\\s+le|all'|alle|dalle|ore|h)" +
            "\\s*(?:ore\\s+)?(?<h>[01]?\\d|2[0-3])(?:[:.,](?<m>[0-5]\\d)|(?![.,:/]\\d))(?!\\d)"
    )
    private val bareClockRegex = Regex("(?<![\\d:])(?<h>[01]?\\d|2[0-3]):(?<m>[0-5]\\d)(?![\\d:])")

    // ---------------------------------------------------------------- tipi interni

    private data class TextSpan(val start: Int, val end: Int, val text: String)

    private enum class DayAnchor { TODAY, TOMORROW, DAY_AFTER_TOMORROW, WEEKDAY, DATE }

    private data class DayMatch(val date: LocalDate, val anchor: DayAnchor, val span: TextSpan)

    private enum class Daypart(val defaultHour: Int, val defaultMinute: Int) {
        MORNING(9, 0),
        AFTERNOON(15, 0),
        EVENING(20, 0),
        NIGHT(23, 0),
        LUNCH(12, 30),
        DINNER(20, 0),
    }

    private data class DaypartMatch(val part: Daypart, val span: TextSpan)

    private data class ClockMatch(
        val hour: Int,
        val minute: Int,
        val span: TextSpan,
        val isMidnight: Boolean = false,
        /** "all'una" / "all'1" si riferiscono di norma all'una del pomeriggio. */
        val eveningByDefault: Boolean = false,
    )

    // ---------------------------------------------------------------- API pubblica

    /**
     * Interpreta [text] e restituisce l'orario del promemoria.
     *
     * Ordine di priorità:
     * 1. durata relativa ("tra 2 ore", "fra mezz'ora");
     * 2. giorno / data / fascia oraria / ora esplicita presenti nel testo;
     * 3. [bestTime] se il messaggio non contiene alcun riferimento temporale.
     *
     * @param defaultDelayMinutes anticipo usato dal fallback [bestTime].
     */
    fun parse(
        text: String,
        now: ZonedDateTime = ZonedDateTime.now(),
        defaultDelayMinutes: Int = 60,
    ): ParsedReminderTime {
        val normalized = normalize(text)
        relativeDuration(normalized, now)?.let { return it }

        val day = findDay(normalized, now)
        val daypart = findDaypart(normalized)
        val clock = findClock(normalized)
        if (day == null && daypart == null && clock == null) {
            return bestTime(now, defaultDelayMinutes)
        }
        return build(now, normalized, day, daypart, clock)
    }

    /**
     * "Orario migliore" quando il messaggio non contiene indicazioni temporali:
     * almeno [defaultDelayMinutes] da adesso, arrotondato al quarto d'ora successivo
     * e spostato nella fascia 08:00–21:00 (se necessario al giorno seguente alle 08:00).
     */
    fun bestTime(now: ZonedDateTime, defaultDelayMinutes: Int = 60): ParsedReminderTime {
        val delay = defaultDelayMinutes.coerceIn(1, 24 * 60)
        val zone = now.zone
        var candidate = roundUpToQuarter(now.plusMinutes(delay.toLong()))
        val day = candidate.toLocalDate()
        val windowStart = day.atTime(BEST_WINDOW_START_HOUR, 0).atZone(zone)
        val windowEnd = day.atTime(BEST_WINDOW_END_HOUR, 0).atZone(zone)
        candidate = when {
            candidate.isBefore(windowStart) -> windowStart
            candidate.isAfter(windowEnd) ->
                day.plusDays(1).atTime(BEST_WINDOW_START_HOUR, 0).atZone(zone)
            else -> candidate
        }
        if (!candidate.isAfter(now)) {
            candidate = roundUpToQuarter(now.plusMinutes(1))
        }
        return ParsedReminderTime(candidate, TimeSource.HEURISTIC, null)
    }

    // ---------------------------------------------------------------- normalizzazione

    /**
     * Minuscolo, senza accenti e con spazi compattati: rende le regex semplici e
     * indipendenti dalle varianti tipografiche ("lunedì" / "lunedi", "’" / "'").
     */
    internal fun normalize(text: String): String {
        val lowered = text.lowercase(Locale.ITALIAN).replace('’', '\'').replace('‘', '\'')
        val decomposed = Normalizer.normalize(lowered, Normalizer.Form.NFD)
        val ascii = buildString(decomposed.length) {
            for (ch in decomposed) {
                if (Character.getType(ch) != Character.NON_SPACING_MARK.toInt()) append(ch)
            }
        }
        return ascii.replace(Regex("[\\s\\u00A0]+"), " ").trim()
    }

    private fun prettify(text: String): String {
        var out = text
        for ((plain, accented) in ACCENT_FIXES) {
            out = out.replace(Regex("\\b$plain\\b"), accented)
        }
        return out
    }

    // ---------------------------------------------------------------- durata relativa

    private fun relativeDuration(text: String, now: ZonedDateTime): ParsedReminderTime? {
        quarterHourRegex.find(text)?.let { m ->
            return ParsedReminderTime(now.plusMinutes(15), TimeSource.EXPLICIT, m.value.trim())
        }
        val m = relativeRegex.find(text) ?: return null
        val numberToken = m.groups["n"]!!.value
        val n = numberToken.toDoubleOrNull() ?: NUMBER_WORDS[numberToken] ?: return null
        val unit = m.groups["unit"]!!.value
        var result: ZonedDateTime = when {
            unit.startsWith("min") -> now.plusSeconds((n * 60).toLong())
            unit.startsWith("or") -> now.plusSeconds((n * 3600).toLong())
            unit.startsWith("giorn") -> now.plusDays(n.toLong())
            unit.startsWith("settiman") -> now.plusWeeks(n.toLong())
            unit.startsWith("mes") -> now.plusMonths(n.toLong())
            else -> return null
        }
        val isHourUnit = unit.startsWith("or")
        if (isHourUnit && n >= 1.0) {
            when (val half = m.groups["half"]?.value) {
                null -> Unit
                "un quarto" -> result = result.plusMinutes(15)
                else -> if (half.startsWith("mezz")) result = result.plusMinutes(30)
            }
            m.groups["extra"]?.value?.toLongOrNull()?.let { result = result.plusMinutes(it) }
        }
        val minTime = now.plusSeconds(MIN_LEAD_SECONDS)
        if (!result.isAfter(minTime)) {
            result = now.plusMinutes(1).withSecond(0).withNano(0)
        }
        return ParsedReminderTime(result, TimeSource.EXPLICIT, prettify(m.value.trim()))
    }

    // ---------------------------------------------------------------- giorno / data

    private fun findDay(text: String, now: ZonedDateTime): DayMatch? {
        val today = now.toLocalDate()
        val candidates = mutableListOf<DayMatch>()

        simpleDayRegex.find(text)?.let { m ->
            val word = m.value.replace(Regex("\\s+"), " ")
            val (date, anchor) = when (word) {
                "oggi" -> today to DayAnchor.TODAY
                "domani" -> today.plusDays(1) to DayAnchor.TOMORROW
                else -> today.plusDays(2) to DayAnchor.DAY_AFTER_TOMORROW
            }
            candidates += DayMatch(date, anchor, m.toSpan(text))
        }

        val weekdayMatch = weekdayRegex.findAll(text).firstNotNullOfOrNull { m ->
            val prefix = text.substring(0, m.range.first)
            val suffix = text.substring(m.range.last + 1)
            // "ogni lunedì" è ricorrente, "lunedì scorso" è passato: non sono un promemoria.
            if (everyPrefixRegex.containsMatchIn(prefix) || pastSuffixRegex.containsMatchIn(suffix)) {
                return@firstNotNullOfOrNull null
            }
            val dow = WEEKDAYS[m.value] ?: return@firstNotNullOfOrNull null
            val daysAhead = ((dow.value - today.dayOfWeek.value) + 7) % 7
            val delta = if (daysAhead == 0) 7L else daysAhead.toLong()
            DayMatch(today.plusDays(delta), DayAnchor.WEEKDAY, m.toSpan(text))
        }
        if (weekdayMatch != null) candidates += weekdayMatch

        numericDateRegex.findAll(text).forEach { m ->
            val day = m.groups["d"]!!.value.toInt()
            val month = m.groups["m"]!!.value.toInt()
            val yearToken = m.groups["y"]?.value
            val date = resolveDate(today, day, month, yearToken) ?: return@forEach
            candidates += DayMatch(date, DayAnchor.DATE, m.toSpan(text))
        }

        monthNameDateRegex.findAll(text).forEach { m ->
            val day = m.groups["d"]!!.value.let { if (it == "primo") 1 else it.toInt() }
            val month = MONTHS[m.groups["mon"]!!.value] ?: return@forEach
            val yearToken = m.groups["y"]?.value
            val date = resolveDate(today, day, month, yearToken) ?: return@forEach
            candidates += DayMatch(date, DayAnchor.DATE, m.toSpan(text))
        }

        return candidates.minByOrNull { it.span.start }
    }

    private fun resolveDate(today: LocalDate, day: Int, month: Int, yearToken: String?): LocalDate? {
        return try {
            val explicitYear = when {
                yearToken == null -> null
                yearToken.length == 2 -> 2000 + yearToken.toInt()
                else -> yearToken.toInt()
            }
            val date = if (explicitYear != null) {
                LocalDate.of(explicitYear, month, day)
            } else {
                val sameYear = LocalDate.of(today.year, month, day)
                if (sameYear.isBefore(today)) sameYear.plusYears(1) else sameYear
            }
            if (date.isBefore(today)) null else date
        } catch (e: DateTimeException) {
            null
        }
    }

    // ---------------------------------------------------------------- fascia della giornata

    private fun findDaypart(text: String): DaypartMatch? {
        val candidates = mutableListOf<DaypartMatch>()

        fun add(regex: Regex, part: Daypart) {
            val m = regex.find(text) ?: return
            candidates += DaypartMatch(part, m.toSpan(text))
        }

        add(stamattinaRegex, Daypart.MORNING)
        add(stanotteRegex, Daypart.NIGHT)
        add(staseraRegex, Daypart.EVENING)
        add(morningPartRegex, Daypart.MORNING)
        add(afternoonPartRegex, Daypart.AFTERNOON)
        add(eveningPartRegex, Daypart.EVENING)
        add(nightPartRegex, Daypart.NIGHT)
        add(lunchPartRegex, Daypart.LUNCH)
        add(dinnerPartRegex, Daypart.DINNER)

        dayWithPartRegex.find(text)?.let { m ->
            val word = m.groups["part"]!!.value
            val part = when {
                word.startsWith("matt") -> Daypart.MORNING
                word.startsWith("pome") -> Daypart.AFTERNOON
                word.startsWith("sera") -> Daypart.EVENING
                else -> Daypart.NIGHT
            }
            candidates += DaypartMatch(part, m.toSpan(text))
        }

        return candidates.minByOrNull { it.span.start }
    }

    // ---------------------------------------------------------------- ora

    private fun findClock(text: String): ClockMatch? {
        val candidates = mutableListOf<ClockMatch>()

        noonRegex.find(text)?.let {
            candidates += ClockMatch(12, 0, it.toSpan(text))
        }
        midnightRegex.find(text)?.let {
            candidates += ClockMatch(0, 0, it.toSpan(text), isMidnight = true)
        }
        oneAmRegex.find(text)?.let {
            candidates += ClockMatch(1, 0, it.toSpan(text), eveningByDefault = true)
        }
        prepositionClockRegex.find(text)?.let { m ->
            val hour = m.groups["h"]!!.value.toInt()
            val minute = m.groups["m"]?.value?.toInt() ?: 0
            val prep = m.groups["prep"]!!.value
            candidates += ClockMatch(
                hour = hour,
                minute = minute,
                span = m.toSpan(text),
                eveningByDefault = prep == "all'" && hour in 1..7,
            )
        }
        bareClockRegex.find(text)?.let { m ->
            candidates += ClockMatch(
                hour = m.groups["h"]!!.value.toInt(),
                minute = m.groups["m"]!!.value.toInt(),
                span = m.toSpan(text),
            )
        }

        return candidates.minByOrNull { it.span.start }
    }

    // ---------------------------------------------------------------- composizione

    private fun build(
        now: ZonedDateTime,
        text: String,
        day: DayMatch?,
        daypart: DaypartMatch?,
        clock: ClockMatch?,
    ): ParsedReminderTime {
        val zone = now.zone
        val date = day?.date ?: now.toLocalDate()
        val part = daypart?.part

        val hour: Int
        val minute: Int
        val source: TimeSource
        if (clock != null) {
            hour = adjustHour(clock.hour, part, clock.eveningByDefault)
            minute = clock.minute
            source = TimeSource.EXPLICIT
        } else if (part != null) {
            hour = part.defaultHour
            minute = part.defaultMinute
            source = TimeSource.TEXT_INFERRED
        } else {
            hour = 9
            minute = 0
            source = TimeSource.TEXT_INFERRED
        }

        var candidate = ZonedDateTime.of(date, LocalTime.of(hour, minute), zone)
        val minLead = now.plusSeconds(MIN_LEAD_SECONDS)
        val todayLike = day == null || day.anchor == DayAnchor.TODAY

        if (clock != null) {
            if (!candidate.isAfter(minLead)) {
                candidate = candidate.plusDays(1)
            }
            if (clock.isMidnight && !todayLike) {
                // "domani a mezzanotte" = fine della giornata di domani.
                candidate = candidate.plusDays(1)
            }
        } else if (!candidate.isAfter(minLead)) {
            if (todayLike && part != null) {
                // "stasera" detto a tarda sera o "a pranzo" nel pomeriggio:
                // meglio fra 30 minuti (arrotondati) che saltare al giorno dopo.
                candidate = roundUpToFive(now.plusMinutes(30))
            } else {
                candidate = candidate.plusDays(1)
            }
        }

        if (!candidate.isAfter(minLead)) {
            candidate = now.plusMinutes(1).withSecond(0).withNano(0)
        }

        return ParsedReminderTime(
            time = candidate,
            source = source,
            matchedText = combineSpans(text, day?.span, daypart?.span, clock?.span)?.let(::prettify),
        )
    }

    private fun adjustHour(hour: Int, part: Daypart?, eveningByDefault: Boolean): Int {
        if (eveningByDefault) {
            return if (part == Daypart.NIGHT || part == Daypart.MORNING) hour else hour + 12
        }
        return when (part) {
            Daypart.AFTERNOON, Daypart.EVENING, Daypart.DINNER -> if (hour in 1..11) hour + 12 else hour
            Daypart.LUNCH -> if (hour in 1..5) hour + 12 else hour
            Daypart.NIGHT -> if (hour in 6..11) hour + 12 else hour
            Daypart.MORNING, null -> hour
        }.let { if (it in 0..23) it else hour }
    }

    /**
     * Unisce i frammenti trovati ("domani", "sera", "alle 20") in un'unica
     * espressione leggibile ("domani sera alle 20"), saltando le sovrapposizioni.
     */
    private fun combineSpans(text: String, vararg spans: TextSpan?): String? {
        val sorted = spans.filterNotNull().sortedWith(compareBy({ it.start }, { it.end }))
        if (sorted.isEmpty()) return null
        val out = StringBuilder()
        var cursorEnd = -1
        for (span in sorted) {
            if (cursorEnd < 0) {
                out.append(span.text)
                cursorEnd = span.end
                continue
            }
            if (span.start < cursorEnd) {
                if (span.end > cursorEnd) {
                    val extra = text.substring(cursorEnd, span.end).trim()
                    if (extra.isNotEmpty()) {
                        if (out.isNotEmpty()) out.append(' ')
                        out.append(extra)
                    }
                    cursorEnd = span.end
                }
                continue
            }
            val gap = span.start - cursorEnd
            out.append(if (gap <= 1) ' ' else ", ").append(span.text)
            cursorEnd = span.end
        }
        return out.toString().trim().take(80).ifEmpty { null }
    }

    private fun roundUpToQuarter(time: ZonedDateTime): ZonedDateTime {
        val base = time.withSecond(0).withNano(0)
        val remainder = base.minute % 15
        return if (remainder == 0) base else base.plusMinutes((15 - remainder).toLong())
    }

    private fun roundUpToFive(time: ZonedDateTime): ZonedDateTime {
        val base = time.withSecond(0).withNano(0)
        val remainder = base.minute % 5
        return if (remainder == 0) base else base.plusMinutes((5 - remainder).toLong())
    }

    private fun MatchResult.toSpan(source: String): TextSpan {
        val start = range.first
        val end = range.last + 1
        return TextSpan(start, end, source.substring(start, end))
    }
}
