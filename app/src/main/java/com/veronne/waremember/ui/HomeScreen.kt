package com.veronne.waremember.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.veronne.waremember.R
import com.veronne.waremember.UiState
import com.veronne.waremember.data.Reminder
import com.veronne.waremember.time.ReminderTimeFormatter
import com.veronne.waremember.util.SystemSettings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.ZonedDateTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: UiState,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenApps: () -> Unit,
    onComplete: (String) -> Unit,
    onSnooze: (String) -> Unit,
    onReschedule: (String, Long) -> Boolean,
    onSimulate: (String, String) -> Boolean,
    onTestReminder: () -> Unit,
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<Reminder?>(null) }
    var showDemoDialog by remember { mutableStateOf(false) }
    var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }

    // Aggiorna lo stato "Scaduto" anche se la schermata resta aperta.
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { onRefresh() }

    val p = state.permissions
    val needsFullScreen =
        state.popupEnabled && !p.fullScreenAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
    val hasPermissionWork = !p.listenerEnabled || !p.notificationsGranted || !p.exactAlarms || needsFullScreen

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Waremember", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Impostazioni")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { HeroCard() }

            if (hasPermissionWork) {
                item { SectionTitle("Permessi") }

                if (!p.listenerEnabled) {
                    item {
                        SetupCard(
                            icon = Icons.Default.Notifications,
                            title = "Accesso alle notifiche",
                            text = "Serve per accorgersi dei messaggi in arrivo. Nella schermata che si apre, cerca «Waremember» e attivalo.",
                            actionLabel = "Apri impostazioni",
                            onAction = { SystemSettings.openNotificationListenerSettings(context) },
                        )
                    }
                }

                if (!p.notificationsGranted) {
                    item {
                        SetupCard(
                            icon = Icons.Default.Warning,
                            title = "Notifiche non attive",
                            text = "Servono per mostrarti la domanda «Vuoi aggiungerlo come promemoria?» e i promemoria alla scadenza.",
                            actionLabel = "Consenti notifiche",
                            onAction = {
                                val canAsk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.POST_NOTIFICATIONS,
                                    ) != PackageManager.PERMISSION_GRANTED
                                if (canAsk) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    SystemSettings.openAppNotificationSettings(context)
                                }
                            },
                        )
                    }
                }

                if (!p.exactAlarms) {
                    item {
                        SetupCard(
                            icon = Icons.Default.Warning,
                            title = "Sveglie esatte",
                            text = "Senza questo permesso Android può ritardare i promemoria di qualche minuto. Si attiva da «Sveglie e promemoria».",
                            actionLabel = "Apri impostazioni",
                            onAction = { SystemSettings.openExactAlarmSettings(context) },
                        )
                    }
                }

                if (needsFullScreen) {
                    item {
                        SetupCard(
                            icon = Icons.Default.Warning,
                            title = "Popup a schermo intero",
                            text = "Android 14 e successivi richiedono un permesso extra per aprire il popup sopra le altre app e sul blocco schermo. Senza, resta comunque la notifica con Sì/No.",
                            actionLabel = "Consenti popup",
                            onAction = { SystemSettings.openFullScreenIntentSettings(context) },
                        )
                    }
                }
            }

            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("Prossimi promemoria", modifier = Modifier.weight(1f))
                    val count = state.reminders.size
                    if (count > 0) {
                        PillBadge(pluralize(count, "1 attivo", "$count attivi"))
                    }
                }
            }

            if (state.reminders.isEmpty()) {
                item { EmptyRemindersCard() }
            } else {
                items(state.reminders, key = { it.id }) { reminder ->
                    ReminderCard(
                        reminder = reminder,
                        nowMillis = nowMillis,
                        onDone = { onComplete(reminder.id) },
                        onDelete = { onComplete(reminder.id) },
                        onSnooze = { onSnooze(reminder.id) },
                        onEdit = { editing = reminder },
                    )
                }
            }

            item { SectionTitle("Prova", modifier = Modifier.padding(top = 8.dp)) }

            item {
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
                    ) {
                        Text(
                            text = "Non aspettare un messaggio vero: simulane uno e rispondi Sì o No.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = { showDemoDialog = true },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Simula un messaggio") }
                        OutlinedButton(
                            onClick = {
                                onTestReminder()
                                scope.launch {
                                    snackbarHostState.showSnackbar("Promemoria di prova impostato: scatterà tra 1 minuto.")
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Promemoria di prova tra 1 minuto") }
                    }
                }
            }

            item {
                Text(
                    text = "Le app ascoltate: ${pluralize(state.monitoredPackages.size, "1 app", "${state.monitoredPackages.size} app")}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                TextButton(onClick = onOpenApps, contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)) {
                    Text("Scegli quali app ascoltare")
                }
            }
        }
    }

    editing?.let { reminder ->
        ReminderEditDialog(
            reminder = reminder,
            onDismiss = { editing = null },
            onConfirm = { millis -> onReschedule(reminder.id, millis) },
        )
    }

    if (showDemoDialog) {
        DemoMessageDialog(
            onDismiss = { showDemoDialog = false },
            onSend = { sender, message ->
                val ok = onSimulate(sender, message)
                if (ok) {
                    showDemoDialog = false
                    scope.launch {
                        snackbarHostState.showSnackbar("Messaggio simulato: rispondi Sì o No dalla notifica o dal popup.")
                    }
                }
                ok
            },
        )
    }
}

// ------------------------------------------------------------ componenti

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = modifier,
    )
}

@Composable
private fun HeroCard() {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "Trasforma i messaggi in promemoria",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "Quando arriva un messaggio dalle app scelte ti chiedo se aggiungerlo come promemoria, all'orario scritto nel testo o a quello più adatto.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f),
            )
        }
    }
}

@Composable
private fun EmptyRemindersCard() {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_stat_snooze),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(30.dp),
            )
            Text(
                text = "Nessun promemoria in programma",
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = "Quando rispondi Sì a una proposta, il promemoria compare qui. Puoi anche simularne uno dalla sezione Prova.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReminderCard(
    reminder: Reminder,
    nowMillis: Long,
    onDone: () -> Unit,
    onDelete: () -> Unit,
    onSnooze: () -> Unit,
    onEdit: () -> Unit,
) {
    val now = java.time.Instant.ofEpochMilli(nowMillis).atZone(java.time.ZoneId.systemDefault())
    val overdue = reminder.triggerAt <= nowMillis
    val timeText = ReminderTimeFormatter.format(reminder.triggerAt, now)

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        border = BorderStroke(
            width = 1.dp,
            color = if (overdue) MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                InitialAvatar(
                    name = reminder.sender,
                    containerColor = if (overdue) MaterialTheme.colorScheme.errorContainer
                    else MaterialTheme.colorScheme.primaryContainer,
                    contentColor = if (overdue) MaterialTheme.colorScheme.onErrorContainer
                    else MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = reminder.sender,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitle = buildString {
                        append(reminder.appLabel.ifBlank { "Messaggio" })
                        if (!reminder.conversation.isNullOrBlank() && reminder.conversation != reminder.sender) {
                            append(" · ").append(reminder.conversation)
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (overdue) {
                    Spacer(Modifier.width(8.dp))
                    PillBadge(
                        text = "Scaduto",
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }

            Text(
                text = "«${reminder.message}»",
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(R.drawable.ic_stat_snooze),
                    contentDescription = null,
                    tint = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
            }

            Text(
                text = reminderOriginText(reminder),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                TextButton(onClick = onDone) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Fatto")
                }
                TextButton(onClick = onSnooze) { Text("Rimanda 10 min") }
                TextButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Modifica")
                }
                TextButton(onClick = onDelete) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Elimina", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DemoMessageDialog(
    onDismiss: () -> Unit,
    onSend: (String, String) -> Boolean,
) {
    var sender by remember { mutableStateOf("Tizio") }
    var message by remember { mutableStateOf("Ciao! Ci vediamo domani alle 18:30 in centro") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Simula un messaggio") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Scrivi un messaggio come se arrivasse da un'app: l'app proporrà di aggiungerlo come promemoria.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = sender,
                    onValueChange = {
                        sender = it
                        error = null
                    },
                    label = { Text("Mittente") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = message,
                    onValueChange = {
                        message = it
                        error = null
                    },
                    label = { Text("Messaggio") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    val examples = listOf(
                        "Stasera alle 20:30",
                        "Domani alle 9",
                        "Tra 2 ore",
                        "Venerdì alle 10",
                        "Passa a prendere il pacco",
                    )
                    examples.forEach { example ->
                        AssistChip(
                            onClick = {
                                message = example
                                error = null
                            },
                            label = { Text(example, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
                error?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (message.isBlank()) {
                        error = "Scrivi un messaggio."
                    } else if (!onSend(sender, message)) {
                        error = "Questo messaggio è già stato proposto da poco: modificalo per riprovare."
                    }
                },
            ) { Text("Simula") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annulla") }
        },
    )
}
