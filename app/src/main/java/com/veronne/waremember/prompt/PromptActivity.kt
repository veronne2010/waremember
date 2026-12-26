package com.veronne.waremember.prompt

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.veronne.waremember.data.Prompt
import com.veronne.waremember.data.ReminderStore
import com.veronne.waremember.ui.PromptDialog
import com.veronne.waremember.ui.theme.WarememberTheme

/**
 * Popup della proposta: dialog a tutta finestra, sopra le altre app e (se il sistema
 * lo consente) anche sopra il blocco schermo.
 */
class PromptActivity : ComponentActivity() {

    private var currentPrompt by mutableStateOf<Prompt?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockScreen()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )

        loadPrompt(intent)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                declineCurrent()
            }
        })

        setContent {
            WarememberTheme {
                val prompt = currentPrompt
                if (prompt == null) {
                    finish()
                } else {
                    PromptDialog(
                        prompt = prompt,
                        onAccept = { acceptCurrent() },
                        onDecline = { declineCurrent() },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        loadPrompt(intent)
    }

    override fun onStart() {
        super.onStart()
        isVisible = true
    }

    override fun onStop() {
        super.onStop()
        isVisible = false
    }

    private fun loadPrompt(intent: Intent?) {
        val promptId = intent?.getStringExtra(EXTRA_PROMPT_ID)
        val prompt = promptId?.let { ReminderStore.get(applicationContext).prompt(it) }
        currentPrompt = prompt
        if (prompt == null) finish()
    }

    private fun acceptCurrent() {
        val prompt = currentPrompt ?: return
        currentPrompt = null
        PromptCoordinator.accept(applicationContext, prompt.id)
        finish()
    }

    private fun declineCurrent() {
        val prompt = currentPrompt ?: run {
            finish()
            return
        }
        currentPrompt = null
        PromptCoordinator.decline(applicationContext, prompt.id)
        finish()
    }

    private fun showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
    }

    companion object {
        private const val EXTRA_PROMPT_ID = "prompt_id"
        private const val EXTRA_FULL_SCREEN = "full_screen"

        /** True mentre il popup è in primo piano (evita il doppio suono della notifica). */
        @Volatile
        var isVisible: Boolean = false
            private set

        fun intent(context: Context, promptId: String, fullScreen: Boolean): Intent =
            Intent(context, PromptActivity::class.java).apply {
                putExtra(EXTRA_PROMPT_ID, promptId)
                putExtra(EXTRA_FULL_SCREEN, fullScreen)
                // data diverso = PendingIntent diverso (notifica vs full-screen intent)
                data = Uri.parse("waremember://prompt/${Uri.encode(promptId)}/${if (fullScreen) "fullscreen" else "open"}")
            }
    }
}
