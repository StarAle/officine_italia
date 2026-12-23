package net.officineitalia.app.data

import android.content.Context
import net.officineitalia.app.data.api.ApiClient
import net.officineitalia.app.data.api.ApiResult
import net.officineitalia.app.data.api.chiamataApi
import net.officineitalia.app.data.api.mapOk
import net.officineitalia.app.data.local.EsitoCollegamento
import net.officineitalia.app.data.local.LibrettoLocale
import net.officineitalia.app.data.local.InterventoServizio
import net.officineitalia.app.data.local.OperazioneLocale
import net.officineitalia.app.data.local.SessionStore
import net.officineitalia.app.data.local.VeicoloLocale
import net.officineitalia.app.data.local.VerificaCodice
import net.officineitalia.app.data.model.InterventoLocaleBody
import net.officineitalia.app.data.model.NuovaOperazioneRequest
import net.officineitalia.app.data.model.OperazioneLocaleBody
import net.officineitalia.app.data.model.RichiestaCollegamento
import net.officineitalia.app.data.model.VeicoloLocaleBody
import net.officineitalia.app.data.model.NuovoInterventoRequest
import net.officineitalia.app.domain.ModificaVeicolo
import net.officineitalia.app.domain.RichiamoCalcolato
import net.officineitalia.app.domain.RichiamoEngine
import net.officineitalia.app.domain.TargaNormalizer
import net.officineitalia.app.domain.TipiIntervento
import java.time.LocalDate

/**
 * Unico punto d'accesso ai dati (D55: offline-first).
 *
 * Regola: la UI legge e scrive **sempre** dal DB locale. Il server entra in
 * gioco solo per due cose:
 *   - il collegamento con un'officina (codice monouso);
 *   - la sincronizzazione dei veicoli già collegati.
 *
 * Un veicolo "locale" non lascia mai il telefono.
 */
/** Esito della modifica dei dati del veicolo. */
sealed interface EsitoModificaVeicolo {
    data object Ok : EsitoModificaVeicolo
    data object TargaNonValida : EsitoModificaVeicolo
    data object TargaDuplicata : EsitoModificaVeicolo
    data class KmSottoInterventi(val km: Int) : EsitoModificaVeicolo
    data object NonTrovato : EsitoModificaVeicolo
}

class LibrettoRepository(context: Context) {

    private val appContext = context.applicationContext
    private val api = ApiClient.crea(appContext)
    private val session = SessionStore(appContext)
    private val locale = LibrettoLocale(appContext)

    /** Esiste un collegamento con il server? Non è un login: è un legame. */
    val collegato: Boolean get() = session.isLoggedIn

    fun nomeCompleto(): String {
        val nome = session.nome.orEmpty().trim()
        val cognome = session.cognome.orEmpty().trim()
        return listOf(nome, cognome).filter { it.isNotEmpty() }.joinToString(" ")
    }

    fun emailCollegata(): String? = session.email

    // ------------------------------------------------------ libretto locale

    fun veicoli(): List<VeicoloLocale> = locale.veicoli()

    fun veicolo(id: Long): VeicoloLocale? = locale.veicolo(id)

    fun interventi(veicoloId: Long) = locale.interventi(veicoloId)

    /**
     * Aggiunge un veicolo al libretto locale. **Non contatta il server.**
     * Restituisce null se la targa è già presente sul telefono.
     */
    fun aggiungiVeicolo(
        targa: String,
        marca: String?,
        modello: String?,
        anno: Int?,
        vin: String?,
        colore: String?,
        alimentazione: String?,
        kmAttuale: Int? = null
    ): Long? {
        val norm = TargaNormalizer.normalizza(targa)
        if (norm.isEmpty()) return null
        if (locale.veicoloPerTarga(norm) != null) return null

        return locale.salvaVeicolo(
            targa = TargaNormalizer.formatta(targa),
            targaNorm = norm,
            marca = marca?.trim()?.ifBlank { null },
            modello = modello?.trim()?.ifBlank { null },
            anno = anno,
            vin = vin?.trim()?.ifBlank { null }?.uppercase(),
            colore = colore?.trim()?.ifBlank { null },
            alimentazione = alimentazione?.trim()?.ifBlank { null },
            kmAttuale = kmAttuale
        )
    }

    /**
     * Modifica i dati del veicolo.
     *
     * Su un veicolo **locale** si può correggere tutto, targa compresa, e i km
     * non possono scendere sotto il massimo degli interventi già registrati.
     * Su un veicolo **collegato** targa e km restano quelli del server: gli
     * altri dati si aggiornano solo sul telefono.
     */
    fun aggiornaVeicolo(
        veicoloId: Long,
        targa: String,
        marca: String?,
        modello: String?,
        anno: Int?,
        vin: String?,
        colore: String?,
        alimentazione: String?,
        kmAttuale: Int?
    ): EsitoModificaVeicolo {
        val esistente = locale.veicolo(veicoloId)
            ?: return EsitoModificaVeicolo.NonTrovato
        val norm = TargaNormalizer.normalizza(targa)
        if (norm.isEmpty()) return EsitoModificaVeicolo.TargaNonValida

        val aggiornaTarga = ModificaVeicolo.targaModificabile(esistente.collegato)
        val aggiornaKm = ModificaVeicolo.kmModificabile(esistente.collegato)

        if (aggiornaTarga) {
            val altra = locale.veicoloPerTarga(norm)
            if (altra != null && altra.id != veicoloId) {
                return EsitoModificaVeicolo.TargaDuplicata
            }
        }

        if (aggiornaKm) {
            val kmMax = locale.interventi(veicoloId)
                .mapNotNull { intervento ->
                    intervento.operazioni.mapNotNull { it.km }.maxOrNull()
                }
                .maxOrNull()
            if (kmMax != null && !ModificaVeicolo.kmAccettabile(kmAttuale, kmMax)) {
                return EsitoModificaVeicolo.KmSottoInterventi(kmMax)
            }
        }

        val aggiornato = locale.aggiornaVeicolo(
            veicoloId = veicoloId,
            targa = if (aggiornaTarga) TargaNormalizer.formatta(targa) else esistente.targa,
            targaNorm = if (aggiornaTarga) norm else esistente.targaNorm,
            marca = marca?.trim()?.ifBlank { null },
            modello = modello?.trim()?.ifBlank { null },
            anno = anno,
            vin = vin?.trim()?.ifBlank { null }?.uppercase(),
            colore = colore?.trim()?.ifBlank { null },
            alimentazione = alimentazione?.trim()?.ifBlank { null },
            kmAttuale = if (aggiornaKm) kmAttuale else esistente.kmAttuale,
            aggiornaTarga = aggiornaTarga,
            aggiornaKm = aggiornaKm
        )

        return if (aggiornato) EsitoModificaVeicolo.Ok else EsitoModificaVeicolo.NonTrovato
    }

    /**
     * Elimina un veicolo **solo se è locale** (D56).
     *
     * Un veicolo collegato ha uno storico che appartiene anche all'officina:
     * cancellarlo dal telefono non deve farlo sparire dal server, e lasciarlo
     * sparire solo qui creerebbe due verità divergenti. Il controllo è qui,
     * non solo nel pulsante.
     *
     * @return true se eliminato, false se il veicolo è collegato o assente
     */
    fun eliminaVeicolo(veicoloId: Long): Boolean {
        val veicolo = locale.veicolo(veicoloId) ?: return false
        if (veicolo.collegato) return false

        locale.eliminaVeicolo(veicoloId)
        return true
    }

    fun salvaIntervento(
        veicoloId: Long,
        dataIntervento: String,
        dataRichiamo: String?,
        kmRichiamo: Int?,
        operazioni: List<OperazioneLocale>
    ): Long = locale.salvaIntervento(
        veicoloId = veicoloId,
        dataIntervento = dataIntervento,
        dataRichiamo = dataRichiamo,
        kmRichiamo = kmRichiamo,
        operazioni = operazioni
    )

    fun intervento(id: Long) =
        locale.intervento(id)?.copy(operazioni = locale.operazioni(id))

    // --------------------------------------------------------- scadenze

    fun scadenze(veicoloId: Long) = locale.scadenze(veicoloId)

    fun scadenza(id: Long) = locale.scadenza(id)

    fun salvaScadenza(
        veicoloId: Long,
        tipo: String,
        dataScadenza: String,
        descrizione: String?,
        kmScadenza: Int?,
        ricorrenzaMesi: Int? = null,
        avvisiGiorni: List<Int> = listOf(0),
        uuid: String? = null,
        stato: String = "attiva"
    ): Long = locale.salvaScadenza(
        veicoloId, tipo, dataScadenza, descrizione, kmScadenza, ricorrenzaMesi,
        avvisiGiorni, uuid, stato
    )

    fun aggiornaScadenza(
        id: Long,
        tipo: String,
        dataScadenza: String,
        descrizione: String?,
        kmScadenza: Int?,
        ricorrenzaMesi: Int? = null,
        avvisiGiorni: List<Int> = listOf(0)
    ): Boolean = locale.aggiornaScadenza(
        id, tipo, dataScadenza, descrizione, kmScadenza, ricorrenzaMesi, avvisiGiorni
    )

    fun eliminaScadenza(id: Long) = locale.eliminaScadenza(id)

    fun rinnovaScadenza(id: Long): String? = locale.rinnovaScadenza(id)

    fun esisteScadenzaPerTipo(veicoloId: Long, tipo: String, escludiId: Long = 0): Boolean =
        locale.esisteScadenzaPerTipo(veicoloId, tipo, escludiId)

    /** Scadenze attive con veicolo, per le notifiche locali. */
    fun scadenzeNotificabili() = locale.scadenzeNotificabili()

    /**
     * Aggiorna un intervento dell'utente.
     *
     * - veicolo locale o intervento non ancora sincronizzato → solo DB locale;
     * - veicolo collegato e intervento già sul server → PATCH, poi DB locale.
     *   Offline l'operazione non viene finta: si restituisce `Rete` e i dati
     *   restano quelli attuali, per non creare due verità divergenti.
     */
    suspend fun aggiornaIntervento(
        interventoId: Long,
        dataIntervento: String,
        dataRichiamo: String?,
        kmRichiamo: Int?,
        operazioni: List<OperazioneLocale>
    ): ApiResult<Unit> {
        val intervento = locale.intervento(interventoId)
            ?: return ApiResult.Errore(404, "not_found", "Intervento non trovato.")
        if (intervento.fonte != "cliente") {
            return ApiResult.Errore(403, "forbidden", "Non puoi modificare un intervento dell’officina.")
        }

        val veicolo = locale.veicolo(intervento.veicoloId)
        val serverId = intervento.serverId
        if (veicolo?.collegato == true && intervento.sincronizzato && serverId != null) {
            when (val esito = chiamataApi {
                api.modificaIntervento(
                    serverId,
                    NuovoInterventoRequest(
                        dataIntervento = dataIntervento,
                        dataRichiamo = dataRichiamo,
                        kmRichiamo = kmRichiamo,
                        clientUuid = intervento.clientUuid,
                        operazioni = operazioni.map { op ->
                            NuovaOperazioneRequest(
                                tipo = op.tipo,
                                descrizione = op.descrizione,
                                km = op.km,
                                costo = op.costo
                            )
                        }
                    )
                )
            }) {
                is ApiResult.Ok -> Unit
                is ApiResult.Errore -> return esito
                ApiResult.Rete -> return ApiResult.Rete
                ApiResult.NonAutenticato -> return ApiResult.NonAutenticato
            }
        }

        return if (locale.aggiornaIntervento(
                interventoId = interventoId,
                dataIntervento = dataIntervento,
                dataRichiamo = dataRichiamo,
                kmRichiamo = kmRichiamo,
                operazioni = operazioni
            )
        ) {
            ApiResult.Ok(Unit)
        } else {
            ApiResult.Errore(409, "non_aggiornato", "Non è stato possibile aggiornare l’intervento.")
        }
    }

    /** Elimina un intervento dell'utente, dal server (se già inviato) e in locale. */
    suspend fun eliminaIntervento(id: Long): ApiResult<Unit> {
        val intervento = locale.intervento(id) ?: return ApiResult.Ok(Unit)
        if (intervento.fonte != "cliente") {
            return ApiResult.Errore(403, "forbidden", "Non puoi eliminare un intervento dell’officina.")
        }

        val veicolo = locale.veicolo(intervento.veicoloId)
        val serverId = intervento.serverId
        if (veicolo?.collegato == true && intervento.sincronizzato && serverId != null) {
            when (val esito = chiamataApi { api.eliminaIntervento(serverId) }) {
                is ApiResult.Ok -> Unit
                is ApiResult.Errore -> return esito
                ApiResult.Rete -> return ApiResult.Rete
                ApiResult.NonAutenticato -> return ApiResult.NonAutenticato
            }
        }

        return if (locale.eliminaIntervento(id)) {
            ApiResult.Ok(Unit)
        } else {
            ApiResult.Errore(409, "non_eliminato", "Non è stato possibile eliminare l’intervento.")
        }
    }

    // -------------------------------------------------------------- richiami

    /** Richiami calcolati dai dati locali (D16). */
    fun richiami(oggi: LocalDate = LocalDate.now()): List<RichiamoCalcolato> {
        val veicoli = locale.veicoli()
        val interventi = veicoli.associate { veicolo -> veicolo.id to locale.interventi(veicolo.id) }
        val ignorati = locale.preferenzeConPrefisso(PREFISSO_RICHIAMO_IGNORATO)
            .map { it.removePrefix(PREFISSO_RICHIAMO_IGNORATO) }
            .toSet()

        return RichiamoEngine.calcola(veicoli, interventi, ignorati, oggi)
    }

    fun ignoraRichiamo(chiave: String) =
        locale.impostaPreferenza(PREFISSO_RICHIAMO_IGNORATO + chiave, "1")

    fun ripristinaRichiamo(chiave: String) =
        locale.impostaPreferenza(PREFISSO_RICHIAMO_IGNORATO + chiave, null)

    // ----------------------------------------------------- export/import JSON

    /**
     * Tutti i veicoli con interventi e scadenze, in JSON versione 2 (D58).
     * Non contatta il server: è un backup del telefono.
     */
    fun esportaJson(versioneApp: String): String {
        val veicoli = locale.veicoli().map { veicolo ->
            net.officineitalia.app.data.backup.LibrettoJson.VeicoloDaEsportare(
                targa = veicolo.targa,
                marca = veicolo.marca,
                modello = veicolo.modello,
                anno = veicolo.anno,
                vin = veicolo.vin,
                colore = veicolo.colore,
                alimentazione = veicolo.alimentazione,
                kmAttuale = veicolo.kmAttuale,
                interventi = locale.interventi(veicolo.id).map { intervento ->
                    net.officineitalia.app.data.backup.LibrettoJson.InterventoDaEsportare(
                        clientUuid = intervento.clientUuid,
                        dataIntervento = intervento.dataIntervento,
                        dataRichiamo = intervento.dataRichiamo,
                        kmRichiamo = intervento.kmRichiamo,
                        operazioni = intervento.operazioni.map { op ->
                            net.officineitalia.app.data.backup.LibrettoJson.OperazioneDaEsportare(
                                tipo = op.tipo,
                                descrizione = op.descrizione,
                                km = op.km,
                                costo = op.costo
                            )
                        }
                    )
                },
                scadenze = locale.scadenze(veicolo.id).map { scadenza ->
                    net.officineitalia.app.data.backup.LibrettoJson.ScadenzaDaEsportare(
                        uuid = scadenza.uuid,
                        tipo = scadenza.tipo,
                        dataScadenza = scadenza.dataScadenza,
                        descrizione = scadenza.descrizione,
                        kmScadenza = scadenza.kmScadenza,
                        stato = scadenza.stato,
                        ricorrenzaMesi = scadenza.ricorrenzaMesi,
                        avvisiGiorni = scadenza.avvisiGiorni
                    )
                }
            )
        }

        return net.officineitalia.app.data.backup.LibrettoJson.serializza(
            veicoli = veicoli,
            esportatoIl = java.time.OffsetDateTime.now()
                .format(java.time.format.DateTimeFormatter.ISO_OFFSET_DATE_TIME),
            versioneApp = versioneApp
        )
    }

    /** Esito dell'importazione, da mostrare all'utente. */
    data class EsitoImport(
        val veicoliCreati: Int,
        val veicoliAggiornati: Int,
        val veicoliCollegatiSaltati: Int,
        val interventiImportati: Int,
        val interventiDuplicati: Int,
        val interventiScartati: Int,
        val scadenzeImportate: Int,
        val scadenzeDuplicati: Int,
        val scadenzeScartate: Int
    ) {
        val vuoto: Boolean
            get() = interventiImportati == 0 && interventiDuplicati == 0 &&
                scadenzeImportate == 0 && scadenzeDuplicati == 0 && scadenzeScartate == 0
    }

    sealed class Importazione {
        data class Fatto(val esito: EsitoImport) : Importazione()
        data class Rifiutata(val motivo: String) : Importazione()
    }

    /**
     * Importa un libretto esportato (D58).
     *
     * Regole:
     *  - deduplica per `client_uuid`: reimportare lo stesso file non duplica;
     *  - le targhe **collegate** a un'officina non si toccano (D54): lo storico
     *    è anche del server, un import locale creerebbe due verità;
     *  - i dati del veicolo (marca, modello…) completano i vuoti, non li
     *    sovrascrivono.
     */
    fun importaJson(testo: String): Importazione {
        val analisi = net.officineitalia.app.data.backup.LibrettoJson.analizza(testo)
        val documento = when (analisi) {
            is net.officineitalia.app.data.backup.LibrettoJson.Analisi.NonValido ->
                return Importazione.Rifiutata(analisi.motivo)
            is net.officineitalia.app.data.backup.LibrettoJson.Analisi.Valido -> analisi.documento
        }

        var creati = 0
        var aggiornati = 0
        var collegatiSaltati = 0
        var importati = 0
        var duplicati = 0
        var scadenzeImportate = 0
        var scadenzeDuplicati = 0
        var scadenzeScartate = 0

        fun importaScadenze(
            veicoloId: Long,
            scadenze: List<net.officineitalia.app.data.backup.LibrettoJson.ScadenzaDaEsportare>
        ) {
            scadenze.forEach { scadenza ->
                if (locale.esisteScadenzaUuid(scadenza.uuid)) {
                    scadenzeDuplicati++
                    return@forEach
                }
                if (locale.esisteScadenzaPerTipo(veicoloId, scadenza.tipo)) {
                    // Il veicolo ha già una scadenza di quel tipo con un altro
                    // UUID: non creiamo un doppione.
                    scadenzeScartate++
                    return@forEach
                }

                locale.salvaScadenza(
                    veicoloId = veicoloId,
                    tipo = scadenza.tipo,
                    dataScadenza = scadenza.dataScadenza,
                    descrizione = scadenza.descrizione,
                    kmScadenza = scadenza.kmScadenza,
                    ricorrenzaMesi = scadenza.ricorrenzaMesi,
                    avvisiGiorni = scadenza.avvisiGiorni,
                    uuid = scadenza.uuid,
                    stato = scadenza.stato
                )
                scadenzeImportate++
            }
        }

        documento.veicoli.forEach { daImportare ->
            val norm = TargaNormalizer.normalizza(daImportare.targa)
            if (norm.isEmpty()) return@forEach

            val esistente = locale.veicoloPerTarga(norm)
            if (esistente != null && esistente.collegato) {
                // Gli interventi di un veicolo collegato restano al server,
                // ma le scadenze sono solo locali: vanno ripristinate anche qui.
                collegatiSaltati++
                importaScadenze(esistente.id, daImportare.scadenze)
                return@forEach
            }

            val veicoloId = if (esistente == null) {
                val nuovo = locale.salvaVeicolo(
                    targa = TargaNormalizer.formatta(daImportare.targa),
                    targaNorm = norm,
                    marca = daImportare.marca,
                    modello = daImportare.modello,
                    anno = daImportare.anno,
                    vin = daImportare.vin,
                    colore = daImportare.colore,
                    alimentazione = daImportare.alimentazione,
                    kmAttuale = daImportare.kmAttuale
                )
                if (nuovo <= 0L) return@forEach
                creati++
                nuovo
            } else {
                locale.completaDatiVeicolo(
                    esistente.id,
                    daImportare.marca,
                    daImportare.modello,
                    daImportare.anno,
                    daImportare.vin,
                    daImportare.colore,
                    daImportare.alimentazione
                )
                aggiornati++
                esistente.id
            }

            locale.aggiornaKmAttuale(veicoloId, daImportare.kmAttuale)

            daImportare.interventi.forEach { intervento ->
                // `client_uuid` assente: se ne genera uno stabile dal contenuto,
                // così anche un secondo import dello stesso file non duplica.
                val uuid = intervento.clientUuid.ifBlank {
                    val impronta = "$norm|${intervento.dataIntervento}|" +
                        intervento.operazioni.joinToString("|") {
                            "${it.tipo}:${it.descrizione}:${it.km}:${it.costo}"
                        }
                    java.util.UUID.nameUUIDFromBytes(impronta.toByteArray(Charsets.UTF_8)).toString()
                }

                if (locale.esisteClientUuid(uuid)) {
                    duplicati++
                    return@forEach
                }

                locale.salvaIntervento(
                    veicoloId = veicoloId,
                    dataIntervento = intervento.dataIntervento,
                    dataRichiamo = intervento.dataRichiamo,
                    kmRichiamo = intervento.kmRichiamo,
                    operazioni = intervento.operazioni.map { op ->
                        OperazioneLocale(
                            tipo = op.tipo,
                            descrizione = op.descrizione,
                            km = op.km,
                            costo = op.costo
                        )
                    },
                    clientUuid = uuid
                )
                importati++
            }

            importaScadenze(veicoloId, daImportare.scadenze)
        }

        return Importazione.Fatto(
            EsitoImport(
                veicoliCreati = creati,
                veicoliAggiornati = aggiornati,
                veicoliCollegatiSaltati = collegatiSaltati,
                interventiImportati = importati,
                interventiDuplicati = duplicati,
                interventiScartati = documento.interventiScartati,
                scadenzeImportate = scadenzeImportate,
                scadenzeDuplicati = scadenzeDuplicati,
                scadenzeScartate = scadenzeScartate + documento.scadenzeScartate
            )
        )
    }

    // --------------------------------------------------------- collegamento

    /** Convalida il codice senza consumarlo: mostra la targa all'utente. */
    suspend fun verificaCodice(codice: String, email: String): ApiResult<VerificaCodice> =
        chiamataApi { api.verificaCollegamento(mapOf("codice" to codice, "email" to email)) }
            .mapOk {
                VerificaCodice(
                    targa = it.targa,
                    nome = it.nome,
                    cognome = it.cognome
                )
            }

    /**
     * Collega il libretto locale all'officina.
     *
     * Invia il codice, l'email e i dati della **sola targa indicata
     * dall'operatore**. Le altre targhe del telefono restano locali.
     */
    suspend fun collega(codice: String, email: String, targa: String): ApiResult<EsitoCollegamento> {
        val norm = TargaNormalizer.normalizza(targa)

        // Il veicolo può NON essere nel telefono: è il caso normale di chi
        // installa l'app in officina e non ha ancora caricato targhe. Il codice
        // dell'operatore basta; il server crea il veicolo e l'app se lo salva.
        val veicoloLocale = locale.veicoloPerTarga(norm)
        val interventiLocali = veicoloLocale?.let { locale.interventi(it.id) } ?: emptyList()

        // Il server accetta solo i tipi di sistema: un tipo inventato farebbe
        // scartare l'intero intervento in import. Meglio fermarsi prima, con
        // un messaggio che dice cosa correggere.
        val tipoNonValido = interventiLocali
            .filter { it.fonte == "cliente" }
            .any { intervento -> intervento.operazioni.any { !TipiIntervento.valido(it.tipo) } }
        if (tipoNonValido) {
            return ApiResult.Errore(
                422,
                "tipo_non_valido",
                "Uno o più interventi usano un tipo non riconosciuto. Apri l’intervento, " +
                    "scegli un tipo dall’elenco e riprova."
            )
        }

        val corpo = RichiestaCollegamento(
            codice = codice.trim(),
            email = email.trim(),
            veicolo = VeicoloLocaleBody(
                marca = veicoloLocale?.marca,
                modello = veicoloLocale?.modello,
                anno = veicoloLocale?.anno,
                vin = veicoloLocale?.vin,
                colore = veicoloLocale?.colore,
                alimentazione = veicoloLocale?.alimentazione
            ),
            interventi = interventiLocali.map { intervento ->
                InterventoLocaleBody(
                    dataIntervento = intervento.dataIntervento,
                    dataRichiamo = intervento.dataRichiamo,
                    kmRichiamo = intervento.kmRichiamo,
                    clientUuid = intervento.clientUuid,
                    operazioni = intervento.operazioni.map { op ->
                        OperazioneLocaleBody(
                            tipo = op.tipo,
                            descrizione = op.descrizione,
                            km = op.km,
                            costo = op.costo
                        )
                    }
                )
            }
        )

        val esito = chiamataApi { api.collega(corpo) }
        if (esito !is ApiResult.Ok) {
            return when (esito) {
                is ApiResult.Errore -> esito
                ApiResult.Rete -> ApiResult.Rete
                else -> ApiResult.NonAutenticato
            }
        }

        val risposta = esito.value
        session.token = risposta.token
        session.customerId = risposta.customer.id
        session.nome = risposta.customer.nome
        session.cognome = risposta.customer.cognome
        session.email = risposta.customer.email

        val veicoloCreato = veicoloLocale == null
        val veicoloId = veicoloLocale?.id ?: locale.salvaVeicolo(
            targa = TargaNormalizer.formatta(targa),
            targaNorm = norm,
            marca = null,
            modello = null,
            anno = null,
            vin = null,
            colore = null,
            alimentazione = null,
            kmAttuale = null
        )

        locale.segnaCollegato(veicoloId, risposta.veicoloId)
        // Quelli appena importati sono già sul server: niente doppio invio.
        interventiLocali.forEach { locale.segnaSincronizzato(it.id, null) }

        return ApiResult.Ok(
            EsitoCollegamento(
                veicoloLocaleId = veicoloId,
                veicoloIdServer = risposta.veicoloId,
                interventiImportati = risposta.interventiImportati,
                interventiScartati = risposta.interventiScartati,
                veicoloCreato = veicoloCreato
            )
        )
    }

    /** Veicolo già presente in questo telefono, se c'è. */
    fun veicoloLocale(targa: String): VeicoloLocale? =
        locale.veicoloPerTarga(TargaNormalizer.normalizza(targa))

    /**
     * Rimuove il legame col server. I dati locali restano.
     *
     * Lo scollegamento è consentito solo se il server riesce a revocare il
     * token: in caso di errore di rete il collegamento resta intatto, così
     * l'app e la web app non possono mostrare stati diversi. Se il token è
     * già scaduto/revocato (401), il server ha già fatto il suo lavoro e si
     * può completare la pulizia locale.
     */
    suspend fun scollega(): ApiResult<Unit> {
        if (!session.isLoggedIn) {
            locale.scollegaTutti()
            session.clear()
            return ApiResult.Ok(Unit)
        }

        return when (val esito = chiamataApi { api.logout() }) {
            is ApiResult.Ok, is ApiResult.NonAutenticato -> {
                locale.scollegaTutti()
                session.clear()
                ApiResult.Ok(Unit)
            }
            is ApiResult.Errore -> esito
            is ApiResult.Rete -> esito
        }
    }

    /**
     * Cancella l'account sul server (GDPR). Gli account collegati non hanno
     * password: il server richiede la conferma esplicita «ELIMINA». I veicoli
     * restano sul telefono come locali.
     */
    suspend fun eliminaAccount(): ApiResult<Unit> {
        val esito = chiamataApi { api.eliminaAccount(mapOf("conferma" to "ELIMINA")) }
        if (esito is ApiResult.Ok) {
            locale.scollegaTutti()
            session.clear()
        }

        return esito
    }

    // ------------------------------------------------------ sincronizzazione

    /**
     * Invia al server gli interventi non sincronizzati dei veicoli collegati.
     * Idempotente: `client_uuid` impedisce i doppioni anche dopo un retry.
     *
     * @return numero di interventi inviati
     */
    suspend fun sincronizza(): Int {
        if (!session.isLoggedIn) return 0

        var inviati = 0
        for (intervento in locale.interventiDaSincronizzare()) {
            val veicolo = locale.veicolo(intervento.veicoloId) ?: continue
            val serverId = veicolo.serverId ?: continue

            val esito = chiamataApi {
                api.creaIntervento(
                    serverId,
                    NuovoInterventoRequest(
                        dataIntervento = intervento.dataIntervento,
                        dataRichiamo = intervento.dataRichiamo,
                        kmRichiamo = intervento.kmRichiamo,
                        clientUuid = intervento.clientUuid,
                        operazioni = intervento.operazioni.map { op ->
                            NuovaOperazioneRequest(
                                tipo = op.tipo,
                                descrizione = op.descrizione,
                                km = op.km,
                                costo = op.costo
                            )
                        }
                    )
                )
            }
            when (esito) {
                is ApiResult.Ok -> {
                    locale.segnaSincronizzato(intervento.id, esito.value.id)
                    inviati++
                }
                is ApiResult.NonAutenticato -> return inviati
                else -> Unit // riproveremo al prossimo giro
            }
        }

        // Dopo l'invio si scarica il libretto aggiornato: è ciò che porta nel
        // telefono gli interventi dell'officina e quindi i loro richiami.
        aggiornaLibretti()

        return inviati
    }

    /**
     * Scarica dal server il libretto dei veicoli collegati e allinea il DB
     * locale. Gli interventi in coda restano finché non vengono inviati.
     */
    private suspend fun aggiornaLibretti() {
        if (!session.isLoggedIn) {
            return
        }

        for (veicolo in locale.veicoli()) {
            if (!veicolo.collegato) {
                continue
            }
            val serverId = veicolo.serverId ?: continue

            val esito = chiamataApi { api.libretto(serverId) }
            when (esito) {
                is ApiResult.Ok -> {
                    val libretto = esito.value
                    val interventi = libretto.interventi.mapNotNull { intervento ->
                        val data = intervento.dataIntervento?.takeIf { it.isNotBlank() }
                            ?: return@mapNotNull null
                        InterventoServizio(
                            serverId = intervento.id,
                            fonte = intervento.fonte,
                            dataIntervento = data,
                            dataRichiamo = intervento.dataRichiamo,
                            kmRichiamo = intervento.kmRichiamo,
                            clientUuid = intervento.clientUuid,
                            operazioni = intervento.operazioniSicure.mapNotNull { op ->
                                val descrizione = (op.descrizione ?: "").trim()
                                if (descrizione.isEmpty()) {
                                    null
                                } else {
                                    OperazioneLocale(
                                        tipo = op.tipo ?: "altro",
                                        descrizione = descrizione,
                                        km = op.km,
                                        costo = op.costo
                                    )
                                }
                            }
                        )
                    }

                    locale.sincronizzaVeicolo(
                        veicoloId = veicolo.id,
                        marca = libretto.veicolo.marca,
                        modello = libretto.veicolo.modello,
                        anno = libretto.veicolo.anno,
                        vin = libretto.veicolo.vin,
                        colore = libretto.veicolo.colore,
                        alimentazione = libretto.veicolo.alimentazione,
                        kmAttuale = libretto.veicolo.kmAttuale,
                        interventi = interventi
                    )
                }
                is ApiResult.NonAutenticato -> return
                else -> Unit // rete: si riproverà al prossimo giro
            }
        }
    }

    companion object {
        const val PREFISSO_RICHIAMO_IGNORATO = "richiamo_ignorato:"
    }
}
