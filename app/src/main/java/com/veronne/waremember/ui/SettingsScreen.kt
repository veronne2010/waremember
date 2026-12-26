package com.veronne.waremember.ui

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.veronne.waremember.UiState
import com.veronne.waremember.data.SettingsStore
import com.veronne.waremember.util.SystemSettings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: UiState,
    onPopupEnabledChange: (Boolean) -> Unit,
    onDelayChange: (Int) -> Unit,
    onOpenApps: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val needsFullScreenPermission =
        state.popupEnabled && !state.permissions.fullScreenAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Impostazioni", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Indietro")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SettingsCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Popup a schermo intero",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Spacer(Modifier.padding(top = 2.dp))
                        Text(
                            text = "Oltre alla notifica, apre un riquadro sopra le altre app (anche a schermo bloccato) con il messaggio e i pulsanti Sì e No.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = state.popupEnabled,
                        onCheckedChange = onPopupEnabledChange,
                    )
                }
                if (needsFullScreenPermission) {
                    Text(
                        text = "Android richiede un permesso speciale per il popup a schermo intero: senza, vedrai solo la notifica con Sì/No.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                    OutlinedButton(onClick = { SystemSettings.openFullScreenIntentSettings(context) }) {
                        Text("Consenti popup a schermo intero")
                    }
                }
                if (!state.popupEnabled) {
                    Text(
                        text = "Con il popup disattivato ricevi comunque la notifica con i pulsanti Sì e No.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            SettingsCard {
                Text(
                    text = "Orario quando il messaggio non ne indica uno",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = "Il promemoria viene proposto dopo questo anticipo, arrotondato al quarto d'ora successivo e spostato nella fascia 8:00–21:00.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                DelayChoices(
                    selected = state.delayMinutes,
                    onSelect = onDelayChange,
                )
            }

            SettingsCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "App ascoltate",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Spacer(Modifier.padding(top = 2.dp))
                        Text(
                            text = "Ascolto ${pluralize(state.monitoredPackages.size, "1 app", "${state.monitoredPackages.size} app")}. Tocca per scegliere quali app possono generare proposte.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                OutlinedButton(onClick = onOpenApps) {
                    Text("Gestisci app")
                }
            }

            SettingsCard {
                Text(
                    text = "Come funziona",
                    style = MaterialTheme.typography.titleSmall,
                )
                InfoBullet("1", "Quando arriva un messaggio dalle app ascoltate, Waremember chiede se vuoi aggiungerlo come promemoria.")
                InfoBullet("2", "Se rispondi Sì, l'orario viene ricavato dal testo: «domani alle 15», «tra 2 ore», «stasera», «venerdì alle 10»… Se il testo non contiene orari, viene scelto l'orario migliore stimato.")
                InfoBullet("3", "Alla scadenza ricevi una notifica con «Fatto» e «Rimanda 10 min». Dall'elenco principale puoi anche modificare l'orario o eliminare il promemoria.")
            }

            SettingsCard {
                Text(
                    text = "Privacy",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = "Tutti i dati restano sul telefono: l'app non ha il permesso di accedere a Internet. I messaggi vengono letti solo per creare la proposta e non vengono inviati da nessuna parte.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = { content() },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DelayChoices(
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        SettingsStore.DELAY_CHOICES.forEach { minutes ->
            val label = when (minutes) {
                60 -> "1 ora"
                120 -> "2 ore"
                else -> "$minutes min"
            }
            FilterChip(
                selected = selected == minutes,
                onClick = { onSelect(minutes) },
                label = { Text(label) },
                leadingIcon = if (selected == minutes) {
                    {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(FilterChipDefaults.IconSize),
                        )
                    }
                } else {
                    null
                },
            )
        }
    }
}

@Composable
private fun InfoBullet(number: String, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(24.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = number,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
    }
}
