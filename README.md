# App Android — OfficineItalia

Applicazione per i **clienti delle officine**: il libretto digitale sempre con sé.

- Kotlin 2.0.21 · AGP 8.7.3 · Gradle 8.9
- `minSdk 30` (Android 11) · `targetSdk 36` · package `net.officineitalia.app`
- Nessuna dipendenza Google Play Services / Firebase

> Questo repository contiene **solo il client Android**. Il backend web e il
> database del servizio non sono inclusi e non sono distribuiti con questa
> licenza.

## Requisiti e compilazione

Servono **JDK 17** e **Android SDK 36**. Imposta i percorsi del tuo ambiente,
poi usa il wrapper Gradle incluso:

```bash
export JAVA_HOME=/percorso/del/jdk-17
export ANDROID_HOME=/percorso/dell/android-sdk

./gradlew assembleDebug      # APK di debug
./gradlew testDebugUnitTest  # test JVM
./gradlew lintDebug          # analisi statica
./gradlew installDebug       # installa su emulatore/dispositivo
```

APK di debug: `app/build/outputs/apk/debug/app-debug.apk`.

La build **release** richiede un keystore locale (`keystore.properties`, non
incluso nel repository). Senza keystore la release non è firmata e non va
distribuita.

## API

Il client parla con l'API del servizio. Il backend non è compreso in questo
repository: per usare l'app in locale serve un server compatibile.

| Build | Base URL |
|---|---|
| debug (default) | `http://10.0.2.2/officineitalia.net/api/v1/` (emulatore → host locale) |
| debug verso la produzione | si sceglie al momento della build |
| release | `https://officineitalia.net/api/v1/` |

Per provare l'API pubblica senza creare una release firmata:

```bash
./gradlew assembleDebug -PapiBaseUrl=https://officineitalia.net/api/v1/
```

La proprietà vale **solo per la build di debug**; la release punta sempre alla
produzione. Se manca la barra finale viene aggiunta automaticamente.

Il traffico in chiaro è consentito **solo in debug** verso `10.0.2.2`,
`localhost` e `127.0.0.1` (`src/debug/res/xml/network_security_config.xml`).
In release è ammesso solo HTTPS.

## Identità visiva

- **Carbonio** `#0C0F12` / `#121619` per le superfici
- **Rosso racing** `#E10600` per l'azione principale e gli stati critici
- **Barlow** per il testo, **Barlow Condensed** per titoli, targhe e numeri
  (font in `res/font/`, nessuna chiamata a Google Fonts)
- Tema **sempre scuro**: scelta di marca, non preferenza di sistema

L'elemento riconoscibile è la **targa**, resa come una targa italiana (fondo
chiaro, angoli netti, carattere condensato) in home, dettaglio e richiami.

### Marchio

Il marchio è il disco circolare con auto, anello verde e rosso. Le immagini
sono incluse nel progetto come asset di marca:

- **icona adattiva**: marchio nella safe zone, sfondo carbonio, layer
  `monochrome` per le icone a tema di Android 13+
- **splash screen** (`activity_main.xml`, overlay `avvio`): disco fermo al
  centro con nome e motto in dissolvenza. Il `windowBackground` disegna lo
  stesso disco sotto API 31; da Android 12 si usano
  `windowSplashScreenBackground` e `windowSplashScreenAnimatedIcon`
  (`values-v31`). Lo splash compare solo all'avvio a freddo e rispetta
  l'impostazione di sistema «rimuovi animazioni»
- **dentro l'app**: testata della home e fondo del profilo

Il nome e il logo non sono concessi come marchio: vedi `TRADEMARKS.md`.

## Struttura

```
app/src/main/java/net/officineitalia/app/
├─ OfficineApp.kt              Application: crea il repository
├─ data/
│  ├─ LibrettoRepository.kt    unico accesso a API + sessione + cache
│  ├─ api/                     ApiService (Retrofit), ApiClient, ApiResult
│  ├─ local/                   LocalDb + LibrettoLocale (SQLite), SessionStore (cifrato)
│  └─ model/                   DTO dell'API
├─ ui/
│  ├─ MainActivity.kt          contenitore, barra di navigazione
│  ├─ collegamento/            "Collegati a un’officina" (codice + email)
│  ├─ home/                    elenco veicoli
│  ├─ veicolo/                 dettaglio, timeline, eliminazione se locale
│  ├─ intervento/              inserimento intervento manuale
│  ├─ richiami/                Da effettuare / Ignorati / In programma
│  ├─ profilo/                 stato del libretto, collegamento, backup JSON
│  └─ common/                  helper UI condivisi
├─ notifications/              RichiamiNotifiche, RichiamiWorker, RichiamoReceiver
├─ domain/                     TargaNormalizer, RichiamoEngine
└─ util/                       formattazione date, km, euro, targhe
```

## Richiami e notifiche

I richiami si calcolano **dal DB locale**: un richiamo è dovuto quando la data
è arrivata oppure il chilometro attuale ha raggiunto quello indicato. Per i
veicoli collegati il libretto viene scaricato dal server dopo l'invio degli
interventi in coda, così arrivano nell'app anche gli interventi dell'officina
e i loro richiami.

- scheda **Richiami** nella barra in basso: Da effettuare, Ignorati, In programma
- azione **Ignora/Ripristina** locale al dispositivo; lo stato resta sul telefono
- notifiche del canale «Richiami», con azione **Ignora** dalla tendina
- al primo avvio con richiami già presenti parte un unico **riepilogo**
- `WorkManager` controlla una volta al giorno e c'è un controllo all'avvio
- su Android 13+ serve il permesso notifiche: la schermata mostra un banner
  con il pulsante per attivarlo

La consegna non è garantita a schermo bloccato o con l'app chiusa: dipende dal
risparmio energetico di Android. Per notifiche garantite serve il push remoto,
non previsto in questa versione.

## Scelte tecniche

- **Libretto locale** in SQLite (`LocalDb`/`LibrettoLocale`), SQL esplicito
  senza Room né annotation processor. La UI legge e scrive sempre da qui.
- **Token** (solo dopo il collegamento) in `EncryptedSharedPreferences`
  (AES256-GCM): sopravvive al riavvio, si cancella con «Scollega».
- **Errori** normalizzati in `ApiResult`: `Ok`, `Errore` (con `fields` per i
  form), `Rete`, `NonAutenticato`. I `fields` di una 422 vanno sui campi.
- **Idempotenza**: ogni intervento manuale nasce con un `client_uuid` generato
  dal client, così un retry dopo un errore di rete non duplica nulla.

## Offline-first

L'app **non richiede alcun account**: al primo avvio si entra direttamente e i
veicoli vivono in un DB SQLite locale. Un veicolo è `locale` (solo telefono) o
`collegato` (sincronizzato con il server dopo il collegamento con un'officina).

Per collegarsi serve un **codice di 30 minuti** generato dall'operatore nella
procedura «Collega utente» del backoffice: si inserisce codice + la stessa
email, l'app mostra quale targa sta per caricare e solo quella viene inviata.
Le altre restano sul telefono.

Il telefono può essere **ancora vuoto**: è il caso di chi installa l'app in
officina senza aver caricato targhe. Il veicolo arriva dal codice, viene creato
sul server e salvato in locale come `collegato`; non compare alcun errore
«veicolo non presente».

## Export/import JSON

In **Profilo → DATI E BACKUP** l'app salva e ripristina il libretto in un file
JSON: veicoli, interventi e operazioni. Usa il selettore di file di Android
(Storage Access Framework), quindi non chiede permessi di archiviazione.

- Il file ha una **firma** (`"formato": "officineitalia.libretto"`) e una
  **versione**: un JSON qualsiasi viene rifiutato con un messaggio chiaro.
- L'import **deduplica per `client_uuid`**: reimportare lo stesso file non crea
  doppioni. Se l'uuid manca, se ne genera uno stabile dal contenuto.
- Gli interventi non validi vengono **scartati e contati** senza far fallire
  tutto.
- Le targhe **collegate** a un'officina **non** vengono toccate: lo storico è
  anche del server e un import locale creerebbe due verità.
- I dati del veicolo completano i vuoti, non li sovrascrivono.

Implementazione: `data/backup/LibrettoJson.kt` e
`LibrettoRepository::esportaJson()/importaJson()`. Test: `LibrettoJsonTest`.

## Limiti noti

- La scheda **Scadenze** del veicolo mostra solo lo stato vuoto: le scadenze
  non sono ancora sincronizzate.
- Non è ancora possibile modificare un intervento dal dettaglio: l'eliminazione
  è disponibile con una pressione prolungata sui propri record.
- Un veicolo **collegato** non è eliminabile dall'app: lo storico appartiene
  anche all'officina.
- L'app non riproduce Doze: i test delle notifiche a schermo bloccato
  richiedono un dispositivo fisico. WorkManager può rinviare il controllo
  giornaliero: per una consegna garantita serve il push remoto.
- La splash di sistema di Android 12 è verificata solo per costruzione:
  l'emulatore disponibile è Android 11.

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
