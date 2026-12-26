package com.veronne.waremember.time

/** Descrizione leggibile (in italiano) di come è stato scelto l'orario. */
fun TimeSource.description(): String = when (this) {
    TimeSource.EXPLICIT -> "orario ricavato dal messaggio"
    TimeSource.TEXT_INFERRED -> "orario stimato dal testo"
    TimeSource.HEURISTIC -> "orario migliore stimato"
    TimeSource.MANUAL -> "orario impostato a mano"
    TimeSource.SNOOZED -> "promemoria rimandato"
}
