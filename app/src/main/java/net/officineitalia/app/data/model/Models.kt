package net.officineitalia.app.data.model

import com.google.gson.annotations.SerializedName

/**
 * Modelli speculari alle risposte di /api/v1.
 * I nomi dei campi usano @SerializedName perché il JSON è in italiano.
 */

data class Customer(
    val id: String,
    val email: String?,
    val nome: String?,
    val cognome: String?,
    val telefono: String?,
    val stato: String?,
    @SerializedName("two_factor_enabled") val twoFactorEnabled: Boolean = false
)

data class LoginResponse(
    val customer: Customer,
    val token: String,
    @SerializedName("expires_at") val expiresAt: String?
)

data class RegisterRequest(
    val email: String,
    val password: String,
    @SerializedName("password_confirm") val passwordConfirm: String,
    val nome: String,
    val cognome: String,
    val telefono: String?
)

data class LoginRequest(
    val email: String,
    val password: String
)

data class MeResponse(
    val id: String,
    val email: String?,
    val nome: String?,
    val cognome: String?,
    val telefono: String?,
    val stato: String?,
    @SerializedName("veicoli_count") val veicoliCount: Int = 0
)

data class Veicolo(
    val id: Int,
    val targa: String,
    val marca: String?,
    val modello: String?,
    val anno: Int?,
    val vin: String?,
    val colore: String?,
    val alimentazione: String?,
    @SerializedName("km_attuale") val kmAttuale: Int?,
    @SerializedName("km_aggiornato_il") val kmAggiornatoIl: String?,
    @SerializedName("prossimo_richiamo") val prossimoRichiamo: String?,
    @SerializedName("prossima_scadenza") val prossimaScadenza: String?,
    val aziende: List<AziendaVeicolo>? = null
) {
    val titolo: String
        get() = listOfNotNull(marca, modello).joinToString(" ").ifBlank { "Veicolo" }
}

data class AziendaVeicolo(
    val id: Int,
    val denominazione: String?,
    val sede: String?
)

data class Operazione(
    val id: Int?,
    val tipo: String?,
    val descrizione: String?,
    val km: Int?,
    val costo: Double?,
    val ordine: Int?
)

data class Intervento(
    val id: Int,
    @SerializedName("veicolo_id") val veicoloId: Int?,
    val fonte: String?,
    @SerializedName("data_intervento") val dataIntervento: String?,
    @SerializedName("data_richiamo") val dataRichiamo: String?,
    @SerializedName("km_richiamo") val kmRichiamo: Int?,
    /** Presente solo sui propri interventi: serve alla sync per non duplicarli. */
    @SerializedName("client_uuid") val clientUuid: String? = null,
    @SerializedName("costo_totale") val costo_totale: Double?,
    val operazioni: List<Operazione>?,
    val azienda: String?,
    val sede: String?,
    val modificabile: Boolean = false
) {
    val operazioniSicure: List<Operazione> get() = operazioni ?: emptyList()
}

data class Scadenza(
    val id: Int,
    @SerializedName("veicolo_id") val veicoloId: Int?,
    val fonte: String?,
    val tipo: String?,
    @SerializedName("data_scadenza") val dataScadenza: String?,
    @SerializedName("km_scadenza") val kmScadenza: Int?,
    val descrizione: String?,
    val stato: String?,
    @SerializedName("completata_il") val completataIl: String?,
    val azienda: String?,
    val sede: String?,
    val modificabile: Boolean = false
)

data class Libretto(
    val veicolo: Veicolo,
    val interventi: List<Intervento> = emptyList(),
    val scadenze: List<Scadenza> = emptyList()
)

data class Richiamo(
    val id: Int,
    @SerializedName("veicolo_id") val veicoloId: Int?,
    @SerializedName("data_richiamo") val dataRichiamo: String?,
    @SerializedName("km_richiamo") val kmRichiamo: Int?,
    @SerializedName("km_attuale") val kmAttuale: Int?,
    val descrizione: String?,
    val tipo: String?,
    val targa: String?,
    val marca: String?,
    val modello: String?,
    val azienda: String?,
    val sede: String?
)

data class RichiamiResponse(
    val oggi: String?,
    val data: RichiamiData
)

data class RichiamiData(
    val dovuti: List<Richiamo> = emptyList(),
    val futuri: List<Richiamo> = emptyList()
)

data class ListaResponse<T>(
    val data: List<T> = emptyList(),
    val meta: Meta? = null
)

data class Meta(
    val page: Int?,
    val perPage: Int?,
    @SerializedName("per_page") val perPageAlt: Int?,
    val total: Int?,
    @SerializedName("total_pages") val totalPages: Int?
)

data class DataResponse<T>(val data: T)

data class Azienda(
    val id: Int,
    val denominazione: String?,
    val sedi: List<SedeAzienda>? = null
)

data class SedeAzienda(
    val id: Int,
    val etichetta: String?
)

/** Corpo di POST /collegamento (D55). */
data class RichiestaCollegamento(
    val codice: String,
    val email: String,
    val veicolo: VeicoloLocaleBody,
    val interventi: List<InterventoLocaleBody>
)

data class VeicoloLocaleBody(
    val marca: String?,
    val modello: String?,
    val anno: Int?,
    val vin: String?,
    val colore: String?,
    val alimentazione: String?
)

data class InterventoLocaleBody(
    @SerializedName("data_intervento") val dataIntervento: String,
    @SerializedName("data_richiamo") val dataRichiamo: String?,
    @SerializedName("km_richiamo") val kmRichiamo: Int?,
    @SerializedName("client_uuid") val clientUuid: String,
    val operazioni: List<OperazioneLocaleBody>
)

data class OperazioneLocaleBody(
    val tipo: String,
    val descrizione: String,
    val km: Int?,
    val costo: Double?
)

/** Convalida di un codice di collegamento (D55), lato API. */
data class VerificaCollegamento(
    val valido: Boolean = false,
    val targa: String = "",
    val nome: String? = null,
    val cognome: String? = null,
    @SerializedName("azienda_id") val aziendaId: Int? = null,
    @SerializedName("scade_il") val scadeIl: String? = null
)

/** Risposta completa di POST /collegamento. */
data class CollegamentoResponse(
    val customer: Customer,
    val token: String,
    @SerializedName("expires_at") val expiresAt: String?,
    @SerializedName("veicolo_id") val veicoloId: Int?,
    @SerializedName("interventi_importati") val interventiImportati: Int = 0,
    @SerializedName("interventi_scartati") val interventiScartati: Int = 0
)

/** Corpo per creare un intervento manuale. */
data class NuovoInterventoRequest(
    @SerializedName("data_intervento") val dataIntervento: String,
    @SerializedName("data_richiamo") val dataRichiamo: String?,
    @SerializedName("km_richiamo") val kmRichiamo: Int?,
    @SerializedName("client_uuid") val clientUuid: String,
    val operazioni: List<NuovaOperazioneRequest>
)

data class NuovaOperazioneRequest(
    val tipo: String,
    val descrizione: String,
    val km: Int?,
    val costo: Double?
)

data class EsitoCreazione(val id: Int, val messaggio: String?)

/** Risposta di PATCH/DELETE su un intervento: `{id, messaggio}`. */
data class EsitoOperazione(val id: Int?, val messaggio: String?)

/** Errore standard dell'API. */
data class ApiErrorEnvelope(val error: ApiErrorBody?)

data class ApiErrorBody(
    val code: String?,
    val message: String?,
    val fields: Map<String, String>?
)
