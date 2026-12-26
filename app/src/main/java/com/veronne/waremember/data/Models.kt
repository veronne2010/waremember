package com.veronne.waremember.data

import com.veronne.waremember.time.TimeSource
import org.json.JSONObject

/** Un promemoria attivo (non ancora completato/eliminato). */
data class Reminder(
    val id: String,
    val sender: String,
    /** Nome della chat di gruppo, se il messaggio arriva da un gruppo. */
    val conversation: String?,
    val message: String,
    val packageName: String,
    val appLabel: String,
    val createdAt: Long,
    val triggerAt: Long,
    val timeSource: TimeSource,
    /** Frammento del messaggio da cui è stato ricavato l'orario, se esiste. */
    val matchedText: String?,
) {
    fun isOverdue(now: Long = System.currentTimeMillis()): Boolean = triggerAt <= now

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("sender", sender)
        put("conversation", conversation ?: JSONObject.NULL)
        put("message", message)
        put("packageName", packageName)
        put("appLabel", appLabel)
        put("createdAt", createdAt)
        put("triggerAt", triggerAt)
        put("timeSource", timeSource.name)
        put("matchedText", matchedText ?: JSONObject.NULL)
    }

    companion object {
        fun fromJson(json: JSONObject): Reminder? = runCatching {
            Reminder(
                id = json.getString("id"),
                sender = json.getString("sender"),
                conversation = json.stringOrNull("conversation"),
                message = json.getString("message"),
                packageName = json.optString("packageName", ""),
                appLabel = json.optString("appLabel", ""),
                createdAt = json.optLong("createdAt", 0L),
                triggerAt = json.getLong("triggerAt"),
                timeSource = TimeSource.entries.firstOrNull { it.name == json.optString("timeSource") }
                    ?: TimeSource.HEURISTIC,
                matchedText = json.stringOrNull("matchedText"),
            )
        }.getOrNull()
    }
}

/** Una proposta in attesa di risposta ("Sì" / "No") da parte dell'utente. */
data class Prompt(
    val id: String,
    val sender: String,
    val conversation: String?,
    val message: String,
    val packageName: String,
    val appLabel: String,
    val createdAt: Long,
    val proposedAt: Long,
    val timeSource: TimeSource,
    val matchedText: String?,
    val signature: String,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("sender", sender)
        put("conversation", conversation ?: JSONObject.NULL)
        put("message", message)
        put("packageName", packageName)
        put("appLabel", appLabel)
        put("createdAt", createdAt)
        put("proposedAt", proposedAt)
        put("timeSource", timeSource.name)
        put("matchedText", matchedText ?: JSONObject.NULL)
        put("signature", signature)
    }

    companion object {
        fun fromJson(json: JSONObject): Prompt? = runCatching {
            Prompt(
                id = json.getString("id"),
                sender = json.getString("sender"),
                conversation = json.stringOrNull("conversation"),
                message = json.getString("message"),
                packageName = json.optString("packageName", ""),
                appLabel = json.optString("appLabel", ""),
                createdAt = json.optLong("createdAt", 0L),
                proposedAt = json.getLong("proposedAt"),
                timeSource = TimeSource.entries.firstOrNull { it.name == json.optString("timeSource") }
                    ?: TimeSource.HEURISTIC,
                matchedText = json.stringOrNull("matchedText"),
                signature = json.optString("signature", ""),
            )
        }.getOrNull()
    }
}

internal fun JSONObject.stringOrNull(key: String): String? =
    if (isNull(key)) null else optString(key).takeIf { it.isNotEmpty() }
