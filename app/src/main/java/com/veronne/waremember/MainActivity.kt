package com.veronne.waremember

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.veronne.waremember.ui.AppsScreen
import com.veronne.waremember.ui.HomeScreen
import com.veronne.waremember.ui.SettingsScreen
import com.veronne.waremember.ui.theme.WarememberTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            WarememberTheme {
                WarememberRoot(viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Tornando dalle impostazioni di sistema i permessi possono essere cambiati.
        viewModel.refresh()
    }
}

private enum class Screen { HOME, APPS, SETTINGS }

@Composable
private fun WarememberRoot(viewModel: MainViewModel) {
    val state by viewModel.state.collectAsState()
    var screen by rememberSaveable { mutableStateOf(Screen.HOME) }

    when (screen) {
        Screen.HOME -> HomeScreen(
            state = state,
            onRefresh = viewModel::refresh,
            onOpenSettings = { screen = Screen.SETTINGS },
            onOpenApps = { screen = Screen.APPS },
            onComplete = viewModel::completeReminder,
            onSnooze = { id -> viewModel.snoozeReminder(id) },
            onReschedule = viewModel::rescheduleReminder,
            onSimulate = viewModel::simulateMessage,
            onTestReminder = viewModel::scheduleTestReminder,
        )

        Screen.APPS -> AppsScreen(
            state = state,
            onToggle = viewModel::setMonitored,
            onResetRecommended = viewModel::resetMonitoredToRecommended,
            onBack = { screen = Screen.HOME },
        )

        Screen.SETTINGS -> SettingsScreen(
            state = state,
            onPopupEnabledChange = viewModel::setPopupEnabled,
            onDelayChange = viewModel::setDelayMinutes,
            onOpenApps = { screen = Screen.APPS },
            onBack = { screen = Screen.HOME },
        )
    }

    BackHandler(enabled = screen != Screen.HOME) { screen = Screen.HOME }
}
