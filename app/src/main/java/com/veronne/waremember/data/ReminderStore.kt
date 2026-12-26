package com.veronne.waremember.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * Archivio locale (SharedPreferences + JSON) di promemoria e proposte in attesa.
 * Tutto resta sul dispositivo: l'app non ha il permesso Internet.
 */
class ReminderStore private constructor(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val lock = Any()
    private var reminderCache: MutableList<Reminder>? = null
    private var promptCache: MutableList<Prompt>? = null

    fun reminders(): List<Reminder> = synchronized(lock) {
        loadReminders().sortedWith(compareBy<Reminder> { it.triggerAt }.thenBy { it.createdAt }).toList()
    }

    fun reminder(id: String): Reminder? = synchronized(lock) {
        loadReminders().firstOrNull { it.id == id }
    }

    fun upsert(reminder: Reminder) = synchronized(lock) {
        val list = loadReminders()
        val index = list.indexOfFirst { it.id == reminder.id }
        if (index >= 0) list[index] = reminder else list.add(reminder)
        saveReminders(list)
    }

    fun remove(id: String): Reminder? = synchronized(lock) {
        val list = loadReminders()
        val index = list.indexOfFirst { it.id == id }
        if (index < 0) return null
        val removed = list.removeAt(index)
        saveReminders(list)
        removed
    }

    fun prompts(): List<Prompt> = synchronized(lock) { loadPrompts().toList() }

    fun prompt(id: String): Prompt? = synchronized(lock) { loadPrompts().firstOrNull { it.id == id } }

    fun putPrompt(prompt: Prompt) = synchronized(lock) {
        val list = loadPrompts()
        list.removeAll { it.id == prompt.id }
        list.add(prompt)
        // Le proposte vecchie (oltre 24 ore) non servono più.
        list.removeAll { prompt.createdAt - it.createdAt > PROMPT_MAX_AGE_MS || it.createdAt > prompt.createdAt + 60_000 }
        savePrompts(list)
    }

    fun removePrompt(id: String): Prompt? = synchronized(lock) {
        val list = loadPrompts()
        val removed = list.firstOrNull { it.id == id } ?: return null
        list.removeAll { it.id == id }
        savePrompts(list)
        removed
    }

    fun pruneExpiredPrompts(now: Long = System.currentTimeMillis()) = synchronized(lock) {
        val list = loadPrompts()
        val before = list.size
        list.removeAll { now - it.createdAt > PROMPT_MAX_AGE_MS }
        if (list.size != before) savePrompts(list)
    }

    // ------------------------------------------------------------ persistenza

    private fun loadReminders(): MutableList<Reminder> {
        reminderCache?.let { return it }
        val list = mutableListOf<Reminder>()
        runCatching {
            val array = JSONArray(prefs.getString(KEY_REMINDERS, "[]"))
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                Reminder.fromJson(obj)?.let(list::add)
            }
        }
        reminderCache = list
        return list
    }

    private fun saveReminders(list: List<Reminder>) {
        val array = JSONArray()
        list.forEach { array.put(it.toJson()) }
        prefs.edit().putString(KEY_REMINDERS, array.toString()).commit()
    }

    private fun loadPrompts(): MutableList<Prompt> {
        promptCache?.let { return it }
        val list = mutableListOf<Prompt>()
        runCatching {
            val array = JSONArray(prefs.getString(KEY_PROMPTS, "[]"))
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                Prompt.fromJson(obj)?.let(list::add)
            }
        }
        promptCache = list
        return list
    }

    private fun savePrompts(list: List<Prompt>) {
        val array = JSONArray()
        list.forEach { array.put(it.toJson()) }
        prefs.edit().putString(KEY_PROMPTS, array.toString()).commit()
    }

    companion object {
        private const val PREFS_NAME = "waremember_store"
        private const val KEY_REMINDERS = "reminders"
        private const val KEY_PROMPTS = "prompts"
        private const val PROMPT_MAX_AGE_MS = 24 * 60 * 60 * 1000L

        @Volatile
        private var instance: ReminderStore? = null

        fun get(context: Context): ReminderStore =
            instance ?: synchronized(this) {
                instance ?: ReminderStore(context.applicationContext).also { instance = it }
            }
    }
}
