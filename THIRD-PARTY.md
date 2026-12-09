# Componenti di terze parti

L'app Android usa le seguenti librerie e risorse. Le licenze indicate sono
quelle dei rispettivi progetti upstream.

## Librerie runtime

| Componente | Licenza |
|---|---|
| AndroidX Core, AppCompat, Activity, Fragment, Lifecycle, RecyclerView, WorkManager, Security Crypto | Apache License 2.0 |
| Material Components for Android | Apache License 2.0 |
| Kotlin Standard Library e Kotlin Coroutines | Apache License 2.0 |
| Retrofit 2 e converter Gson | Apache License 2.0 |
| OkHttp 3/4 e logging interceptor | Apache License 2.0 |
| Gson | Apache License 2.0 |

## Test

| Componente | Licenza |
|---|---|
| JUnit 4 | Eclipse Public License 1.0 |
| Kotlin Coroutines Test | Apache License 2.0 |

## Font

**Barlow** e **Barlow Condensed** — The Barlow Project Authors, distribuiti con
**SIL Open Font License 1.1**. Il testo completo è in `licenses/OFL-Barlow.txt`.

I file font sono copiati in `app/src/main/res/font/` senza modifiche.

## Build

Il Gradle Wrapper e l'Android Gradle Plugin sono strumenti di build con licenza
Apache License 2.0; non fanno parte del codice applicativo distribuito.

Le librerie vengono scaricate dalle rispettive fonti durante la build e non sono
vendorizzate nel repository, salvo i font indicati sopra.
