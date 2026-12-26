package com.veronne.waremember.prompt

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Riceve le risposte "Sì" e "No" dalla notifica di proposta. */
class PromptActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val promptId = intent.getStringExtra(EXTRA_PROMPT_ID) ?: return
        when (intent.action) {
            ACTION_ACCEPT -> PromptCoordinator.accept(context, promptId)
            ACTION_DECLINE -> PromptCoordinator.decline(context, promptId)
        }
    }

    companion object {
        const val ACTION_ACCEPT = "com.veronne.waremember.action.PROMPT_ACCEPT"
        const val ACTION_DECLINE = "com.veronne.waremember.action.PROMPT_DECLINE"
        const val EXTRA_PROMPT_ID = "prompt_id"
    }
}
