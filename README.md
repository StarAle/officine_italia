# App Android — OfficineItalia

Applicazione per i **clienti** delle officine: il libretto digitale sempre con sé.

- Kotlin 2.0.21 · AGP 8.7.3 · Gradle 8.9
- `minSdk 30` (Android 11) · `targetSdk 35` · package `net.officineitalia.app`
- **Nessuna dipendenza Google Play Services / Firebase** (CLAUDE.md D12)

## Compilazione

```powershell
$env:JAVA_HOME = "C:\workspace\software\android-toolchain\jdk\jdk-17.0.21.1+2"
$env:ANDROID_HOME = "C:\workspace\software\android-toolchain\sdk"
cd officine_android

.\gradlew.bat assembleDebug      # APK di debug
.\gradlew.bat testDebugUnitTest  # test JVM
.\gradlew.bat lintDebug          # analisi statica
.\gradlew.bat installDebug       # installa sull'emulatore/dispositivo
```

APK: `app/build/outputs/apk/debug/app-debug.apk`.

## API

| Build | Base URL |
|---|---|
| debug (default) | `http://10.0.2.2/officineitalia.net/api/v1/` (emulatore → host Windows, porta 80 Apache) |
| debug verso la produzione | si sceglie al momento della build |
| release | `https://officineitalia.net/api/v1/` |

Per collaudare l'API **pubblicata** senza creare un APK di release firmato:

```powershell
.\gradlew.bat assembleDebug -PapiBaseUrl=https://officineitalia.net/api/v1/
```

La proprietà vale **solo per la build di debug**; la release punta sempre e solo
alla produzione. Se manca la barra finale viene aggiunta da sola.

Il traffico in chiaro è consentito **solo in debug** verso `10.0.2.2`,
`localhost` e `127.0.0.1` (`src/debug/res/xml/network_security_config.xml`).
In release vale solo HTTPS; anche il debug verso la produzione usa HTTPS.

Se usi il server PHP integrato invece di Apache:
`php -S 0.0.0.0:8000 -t officine_public officine_public/index.php`
e passa `-PapiBaseUrl=http://10.0.2.2:8000/api/v1/`.

## Identità visiva

Stessa direzione del sito (CLAUDE.md D50):

- **carbonio** `#0C0F12` / `#121619` per le superfici
- **rosso racing** `#E10600` per l'azione principale e gli stati critici
- **Barlow** per il testo, **Barlow Condensed** per titoli, targhe e numeri
  (font vendorizzati in `res/font/`, nessuna chiamata a Google Fonts)
- tema **sempre scuro**: scelta di marca, non preferenza di sistema

L'elemento riconoscibile è la **targa**: resa come una targa italiana (fondo
chiaro, angoli netti, carattere condensato) in home, dettaglio e richiami.

### Marchio

Il marchio è il disco circolare fornito dal committente (CLAUDE.md D57):
fondo bianco, auto nera, anello verde `#2B9B30`/rosso. Le rese si generano dal
master con `python officine_tools/genera_marchio.py` (web + Android), mai a mano.

- **icona** adattiva: marchio a 66 dp nella safe zone, sfondo carbonio, layer
  `monochrome` per le icone a tema di Android 13+
- **splash screen** (`activity_main.xml`, overlay `avvio`): disco fermo al centro
  con nome e motto in dissolvenza. Il `windowBackground` di
  `Theme.OfficineItalia.Splash` disegna lo stesso disco sotto API 31; da Android
  12 si usano `windowSplashScreenBackground` e `windowSplashScreenAnimatedIcon`
  (`values-v31`). Lo splash compare solo all'avvio a freddo e rispetta
  "rimuovi animazioni" del sistema
- **dentro l'app**: testata della home (30 dp) e fondo del profilo (44 dp)

## Struttura

```
app/src/main/java/net/officineitalia/app/
├─ OfficineApp.kt              Application: crea il repository
├─ data/
│  ├─ LibrettoRepository.kt    unico accesso a API + sessione + cache
│  ├─ api/                     ApiService (Retrofit), ApiClient, ApiResult
│  ├─ local/                   LocalDb + LibrettoLocale (SQLite), SessionStore (cifrato)
│  └─ model/                   DTO speculari a /api/v1
├─ ui/
│  ├─ MainActivity.kt          contenitore, barra di navigazione
│  ├─ collegamento/            "Collegati a un’officina" (codice + email)
│  ├─ home/                    elenco veicoli
│  ├─ veicolo/                 dettaglio, timeline, eliminazione se locale
│  ├─ intervento/              inserimento intervento manuale
│  ├─ richiami/                sezioni Da effettuare / Ignorati / In programma
│  ├─ profilo/                 stato del libretto, collegamento, backup JSON
│  └─ common/                  helper UI condivisi
├─ notifications/              RichiamiNotifiche, RichiamiWorker, RichiamoReceiver
├─ domain/                     TargaNormalizer, RichiamoEngine
└─ util/                       formattazione date, km, euro, targhe
```

## Richiami e notifiche (M6)

I richiami si calcolano **dal DB locale**: un richiamo è dovuto quando la data
è arrivata oppure il chilometro attuale ha raggiunto quello indicato. Per i
veicoli collegati il libretto viene scaricato dal server dopo l'invio degli
interventi in coda, così arrivano nell'app anche gli interventi dell'officina
e i loro richiami.

- scheda **Richiami** nella barra in basso: Da effettuare, Ignorati, In programma
- azione **Ignora/Ripristina** locale al dispositivo; lo stato resta sul telefono
- notifiche del canale «Richiami», con azione **Ignora** direttamente dalla tendina
- al primo avvio con richiami già presenti parte un solo **riepilogo**, non N avvisi
- `WorkManager` controlla una volta al giorno; c'è anche un controllo all'avvio
- su Android 13+ serve il permesso notifiche: la schermata mostra un banner con
  il pulsante per attivarlo

La consegna non è garantita a schermo bloccato o con l'app chiusa: dipende dal
risparmio energetico di Android. Per notifiche garantite servirà il push remoto
(D17), non previsto in v1.

## Scelte tecniche

- **Libretto locale** in SQLite (`LocalDb`/`LibrettoLocale`), SQL esplicito senza
  Room né annotation processor. La UI legge e scrive sempre da qui.
- **Token** (solo dopo il collegamento) in `EncryptedSharedPreferences`
  (AES256-GCM): sopravvive al riavvio, si cancella con "Scollega".
- **Errori** normalizzati in `ApiResult`: `Ok`, `Errore` (con `fields` per i
  form), `Rete`, `NonAutenticato`. I `fields` di una 422 vanno sui campi.
- **Idempotenza**: ogni intervento manuale nasce con un `client_uuid` generato
  dal client, così un retry dopo un errore di rete non duplica nulla.

## Offline-first (D55)

L'app **non richiede alcun account**: al primo avvio si entra direttamente e i
veicoli vivono in un DB SQLite locale. Un veicolo è `locale` (solo telefono) o
`collegato` (sincronizzato con il server dopo il collegamento con un'officina).
Per collegarsi serve un **codice di 30 minuti** generato dall'operatore nella
pagina web "Collega utente": si inserisce codice + la stessa email, l'app
mostra quale targa sta per caricare, e solo quella viene inviata. Le altre
restano sul telefono.

Il telefono può essere **ancora vuoto**: è il caso di chi installa l'app in
officina senza aver caricato targhe. Il veicolo arriva dal codice, viene creato
sul server e salvato in locale come `collegato`; non compare alcun errore
«veicolo non presente».

## Export/import JSON (D58)

In **Profilo → DATI E BACKUP** l'app salva e ripristina l'intero libretto in un
file JSON: veicoli, interventi e operazioni. Usa il selettore di file di Android
(Storage Access Framework), quindi **non chiede permessi di archiviazione**: si
scrive solo dove l'utente indica e si legge solo il file scelto.

- Il file ha una **firma** (`"formato": "officineitalia.libretto"`) e una
  **versione**: un JSON qualsiasi viene rifiutato con un messaggio chiaro.
- L'import **deduplica per `client_uuid`**: reimportare lo stesso file non crea
  doppioni. Se l'uuid manca, se ne genera uno stabile dal contenuto.
- Gli interventi non validi (data impossibile, senza operazioni, richiamo
  malformato) vengono **scartati e contati** senza far fallire tutto.
- Le targhe **collegate** a un'officina **non** vengono toccate: lo storico è
  anche del server, e un import locale creerebbe due verità (D54/D56).
- I dati del veicolo completano i vuoti, non li sovrascrivono.

Implementazione: `data/backup/LibrettoJson.kt` (formato e validazione),
`LibrettoRepository::esportaJson()/importaJson()`. Test: `LibrettoJsonTest`.

## Limiti noti di M5

- La scheda **Scadenze** del veicolo mostra solo lo stato vuoto: le scadenze
  non sono ancora sincronizzate.
- Non è ancora possibile modificare un intervento dal dettaglio: l'eliminazione
  è disponibile con una pressione prolungata sui propri record.
- Un veicolo **collegato** non è eliminabile dall'app (D56): lo storico
  appartiene anche all'officina.
- L'app non riproduce Doze: i test delle notifiche a schermo bloccato
  richiedono un dispositivo fisico. WorkManager può rinviare il controllo
  giornaliero: per una consegna garantita serve il push remoto (D17).
- La splash di sistema di Android 12 è verificata solo per costruzione: l'emulatore
  disponibile è Android 11, quindi sul dispositivo vale il ramo `windowBackground`.

## Licenza

Il codice sorgente di questa app è distribuito con **Apache License 2.0**
(vedi `LICENSE`). Il nome, il logo e gli asset di marca **non** sono coperti
da una licenza di marchio: vedi `TRADEMARKS.md`.

I font **Barlow** e **Barlow Condensed** sono distribuiti con **SIL Open Font
License 1.1** (vedi `licenses/OFL-Barlow.txt`). Le librerie di terze parti sono
elencate in `THIRD-PARTY.md`.

Non pubblicare nel repository `keystore.properties`, la cartella `keystore/`,
`local.properties`, output di build o APK firmati. Il file `.gitignore` è già
predisposto per escluderli.

