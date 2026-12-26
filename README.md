# Waremember

App Android nativa (Kotlin + Jetpack Compose, interfaccia in italiano) che trasforma i messaggi in arrivo in promemoria.

Quando arriva un messaggio da una delle app ascoltate (WhatsApp, Telegram, SMS, ecc.), Waremember chiede:

> **Tizio ha scritto questo messaggio**
> «Ci vediamo domani alle 18:30 in centro»
> **Vuoi aggiungerlo come promemoria?** — **Sì** / **No**

Se rispondi **Sì**, il messaggio diventa un promemoria all'orario ricavato dal testo (oppure all'orario "migliore" stimato dall'app) e ricevi una notifica alla scadenza, con i pulsanti **Fatto** e **Rimanda 10 min**.

L'app funziona interamente sul telefono: **non chiede il permesso Internet** e non invia dati da nessuna parte.

---

## Come funziona

1. **Ascolto delle notifiche** — un `NotificationListenerService` legge le notifiche delle sole app selezionate dall'utente (di default i preset più comuni). Vengono ignorate notifiche di gruppo, chiamate, download, riepiloghi, anteprime vuote e notifiche già viste.
2. **Proposta** — per ogni nuovo messaggio viene mostrata una notifica ad alta priorità con **Sì** e **No**. Se il popup a schermo intero è attivo (e il sistema lo permette), il messaggio compare anche in un riquadro sopra le altre app e sul blocco schermo.
3. **Calcolo dell'orario** — il testo del messaggio viene interpretato dal motore `ReminderTimeParser`:
   - durate relative: «tra 2 ore», «fra mezz'ora», «tra 3 giorni»;
   - ora esplicita: «alle 15», «alle 9:30», «verso le 18»;
   - giorni: «oggi», «domani», «dopodomani», «stasera», «domani mattina», «nel pomeriggio»;
   - giorni della settimana: «martedì alle 10», «venerdì sera»;
   - date: «il 16 marzo alle 9», «il 5/1 alle 18»;
   - «mezzogiorno», «mezzanotte», «all'una»;
   - se il messaggio non contiene alcun orario, viene proposta la soluzione migliore: almeno l'anticipo impostato (default 60 minuti), arrotondato al quarto d'ora e spostato nella fascia 8:00–21:00.
4. **Promemoria** — rispondendo Sì nasce un promemoria, pianificato con `AlarmManager` (sveglia esatta se il permesso è concesso, altrimenti il sistema può ritardare di qualche minuto). Alla scadenza arriva la notifica.
5. **Gestione** — dalla schermata principale puoi vedere i promemoria attivi (con evidenza di quelli scaduti), **segna come fatto**, **rimanda di 10 minuti**, **modifica l'orario** (data + ora) o **elimina**. I promemoria vengono ripianificati al riavvio, al cambio di ora/fuso e dopo un aggiornamento dell'app.

### Prova senza aspettare messaggi reali

Nella sezione **Prova** della schermata principale:

- **Simula un messaggio**: scrivi mittente e testo (con esempi rapidi) e l'app mostra subito la proposta Sì/No.
- **Promemoria di prova tra 1 minuto**: pianifica un promemoria che scatta dopo un minuto.

---

## Permessi richiesti e perché

| Permesso / accesso | Perché | Obbligatorio |
| --- | --- | --- |
| **Accesso alle notifiche** (`NotificationListenerService`) | Per accorgersi dei messaggi in arrivo. Va attivato a mano dalle impostazioni di sistema. | Sì |
| **Notifiche** (`POST_NOTIFICATIONS`, Android 13+) | Per mostrare la domanda Sì/No e i promemoria. | Sì |
| **Sveglie e promemoria** (`SCHEDULE_EXACT_ALARM`, Android 12+) | Per far scattare i promemoria all'orario esatto. Senza, Android può ritardarli di qualche minuto. | Consigliato |
| **Popup a schermo intero** (`USE_FULL_SCREEN_INTENT`, Android 14+) | Per aprire il riquadro Sì/No sopra le altre app e a schermo bloccato. Senza, resta la notifica con Sì/No. | Facoltativo |
| **Avvio completato** (`RECEIVE_BOOT_COMPLETED`) | Per ripristinare i promemoria dopo il riavvio. | Automatico |

La schermata principale mostra un promemoria per ogni permesso mancante con il pulsante per aprire la schermata di sistema corrispondente.

---

## Privacy

- Nessun permesso `INTERNET`: l'app non può inviare né ricevere dati dalla rete.
- Messaggi, mittenti e promemoria sono salvati solo in locale (`SharedPreferences` + JSON) e non lasciano il dispositivo.
- Vengono lette solo le notifiche delle app scelte dall'utente e solo per creare la proposta.
- Nessuna libreria di analytics, nessun servizio esterno, nessun account.

---

## Compilare e installare

Requisiti: JDK 17 e Android SDK con piattaforma 35 (oppure Android Studio Ladybug o successivo).

```powershell
# Compila l'APK di debug
.\gradlew.bat assembleDebug

# Esegue i test unitari (25 test su parser e formattazione)
.\gradlew.bat testDebugUnitTest

# Analisi statica
.\gradlew.bat lintDebug
```

L'APK di debug viene creato in:

```
app\build\outputs\apk\debug\app-debug.apk
```

Installazione su un dispositivo/emulatore collegato:

```powershell
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

In alternativa apri la cartella del progetto con Android Studio e premi **Run**.

### Primi passi dopo l'installazione

1. Apri Waremember.
2. Segui le schede **Permessi** nella schermata principale: accesso alle notifiche, notifiche, sveglie esatte, popup a schermo intero.
3. Facoltativo: da **Impostazioni** scegli le app ascoltate, attiva/disattiva il popup e l'anticipo predefinito.
4. Premi **Simula un messaggio** per verificare il flusso completo.

> Su alcuni telefoni (Xiaomi, Huawei, Samsung, OPPO, ...) può essere utile disattivare l'ottimizzazione della batteria per Waremember, così il servizio di ascolto resta attivo e i promemoria non vengono ritardati.

---

## Struttura del progetto

```
app/src/main/java/com/veronne/waremember/
├── WarememberApp.kt              Application: crea i canali di notifica
├── MainActivity.kt               Activity unica Compose (Home / App / Impostazioni)
├── MainViewModel.kt              Stato UI, azioni su promemoria e permessi
├── data/
│   ├── Models.kt                 Reminder, Prompt + serializzazione JSON
│   ├── ReminderStore.kt          Archivio locale di promemoria e proposte
│   └── SettingsStore.kt          App ascoltate, popup, anticipo predefinito
├── time/
│   ├── ReminderTimeParser.kt     Motore puro Kotlin: testo → orario
│   ├── ReminderTimeFormatter.kt  Formattazione italiana ("Domani alle 09:00")
│   └── TimeSourceText.kt         Descrizioni delle fonti dell'orario
├── notifications/
│   ├── MessageNotificationListener.kt  NotificationListenerService
│   ├── MessageExtractor.kt       Estrazione di mittente e testo dalle notifiche
│   └── NotificationHelper.kt     Canali e notifiche (proposta, conferma, promemoria)
├── prompt/
│   ├── PromptCoordinator.kt      Flusso messaggio → proposta → promemoria
│   ├── PromptActionReceiver.kt   Azioni Sì / No
│   └── PromptActivity.kt         Popup a schermo intero (anche su blocco schermo)
├── reminders/
│   ├── ReminderScheduler.kt      Pianificazione con AlarmManager
│   ├── ReminderReceiver.kt       Scadenza, Fatto, Rimanda 10 min
│   └── BootReceiver.kt           Ripristino dopo riavvio / cambio ora
├── ui/                           Schermate Compose, dialoghi, tema Material 3
└── util/SystemSettings.kt        Apertura delle schermate di sistema

app/src/test/java/.../time/       Test JUnit di parser e formattazione
```

---

## Test

I test unitari coprono il motore degli orari (nessuna dipendenza Android):

- durate relative (ore, minuti, giorni, settimane, mesi), anche attraverso il cambio dell'ora legale;
- ore esplicite, ore già passate, ore non valide, prima ora citata;
- oggi / domani / dopodomani, fasce della giornata (mattina, pomeriggio, sera, notte, pranzo, cena);
- giorni della settimana, date numeriche e con il nome del mese, date inesistenti;
- mezzogiorno, mezzanotte, all'una;
- fallback "orario migliore" con fascia 8:00–21:00;
- normalizzazione del testo (accenti, apostrofi, spazi) e frammento estratto.

```powershell
.\gradlew.bat testDebugUnitTest
```

---

## Limitazioni note

- Le notifiche vengono lette tramite l'API pubblica di Android: app che non mostrano il contenuto del messaggio nella notifica (es. anteprime nascoste) non possono essere interpretate.
- Per i gruppi il mittente viene ricavato dai dati `MessagingStyle` quando disponibili; altrimenti viene usato il nome della chat.
- Le app di messaggistica non standard o aggiornate con formati di notifica insoliti possono richiedere aggiustamenti in `MessageExtractor`.
- Il popup a schermo intero è soggetto alle politiche di Android 14+ e alle personalizzazioni del produttore; in ogni caso la notifica con Sì/No resta disponibile.
- Senza il permesso «Sveglie e promemoria» la scadenza può slittare di qualche minuto.
- Il progetto è pensato per l'italiano: il parser riconosce testi in italiano.

---

## Licenza

Vedi il file [LICENSE](LICENSE).
