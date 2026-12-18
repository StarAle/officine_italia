package net.officineitalia.app.data.backup

import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.officineitalia.app.domain.TargaNormalizer
import net.officineitalia.app.domain.TipiScadenza
import java.time.LocalDate
import java.util.UUID

/**
 * Esportazione e importazione del libretto in JSON (D58).
 *
 * Il file contiene **tutti i veicoli del telefono** con i loro interventi, le
 * operazioni e le scadenze personali: serve per backup, cambio dispositivo e portabilità GDPR. Non è
 * un canale per spostare lo storico da una persona all'altra: quando una
 * targa viene validata, lo storico è già visibile a chi ne diventa
 * proprietario.
 *
 * Il parsing è esplicito (Gson `JsonParser`, nessuna reflection): così i
 * messaggi d'errore sono in italiano e il formato resta stabile.
 */
object LibrettoJson {

    /** Firma del file: un JSON qualsiasi non deve essere importato. */
    const val FORMATO = "officineitalia.libretto"

    /** Versione 2: scadenze incluse. La versione 1 non è più supportata. */
    const val VERSIONE = 2

    const val MAX_BYTE = 5 * 1024 * 1024
    const val MAX_VEICOLI = 200
    const val MAX_INTERVENTI_VEICOLO = 2000
    const val MAX_SCADENZE_VEICOLO = 200

    // ------------------------------------------------------------ esportazione

    data class VeicoloDaEsportare(
        val targa: String,
        val marca: String?,
        val modello: String?,
        val anno: Int?,
        val vin: String?,
        val colore: String?,
        val alimentazione: String?,
        val kmAttuale: Int?,
        val interventi: List<InterventoDaEsportare>,
        val scadenze: List<ScadenzaDaEsportare> = emptyList()
    )

    data class ScadenzaDaEsportare(
        val uuid: String,
        val tipo: String,
        val dataScadenza: String,
        val descrizione: String?,
        val kmScadenza: Int?,
        val stato: String,
        val ricorrenzaMesi: Int?,
        val avvisiGiorni: List<Int>
    )

    data class InterventoDaEsportare(
        val clientUuid: String,
        val dataIntervento: String,
        val dataRichiamo: String?,
        val kmRichiamo: Int?,
        val operazioni: List<OperazioneDaEsportare>
    )

    data class OperazioneDaEsportare(
        val tipo: String,
        val descrizione: String,
        val km: Int?,
        val costo: Double?
    )

    /** @return il JSON indentato, pronto da scrivere su file. */
    fun serializza(
        veicoli: List<VeicoloDaEsportare>,
        esportatoIl: String,
        versioneApp: String
    ): String {
        val radice = JsonObject()
        radice.addProperty("formato", FORMATO)
        radice.addProperty("versione", VERSIONE)
        radice.addProperty("esportato_il", esportatoIl)
        radice.addProperty("app", versioneApp)

        val elencoVeicoli = JsonArray()
        veicoli.forEach { veicolo ->
            val voce = JsonObject()
            voce.addProperty("targa", veicolo.targa)
            voce.addProperty("marca", veicolo.marca)
            voce.addProperty("modello", veicolo.modello)
            voce.addProperty("anno", veicolo.anno)
            voce.addProperty("vin", veicolo.vin)
            voce.addProperty("colore", veicolo.colore)
            voce.addProperty("alimentazione", veicolo.alimentazione)
            voce.addProperty("km_attuale", veicolo.kmAttuale)

            val elencoInterventi = JsonArray()
            veicolo.interventi.forEach { intervento ->
                val voceIntervento = JsonObject()
                voceIntervento.addProperty("client_uuid", intervento.clientUuid)
                voceIntervento.addProperty("data_intervento", intervento.dataIntervento)
                voceIntervento.addProperty("data_richiamo", intervento.dataRichiamo)
                voceIntervento.addProperty("km_richiamo", intervento.kmRichiamo)

                val elencoOperazioni = JsonArray()
                intervento.operazioni.forEach { operazione ->
                    val voceOperazione = JsonObject()
                    voceOperazione.addProperty("tipo", operazione.tipo)
                    voceOperazione.addProperty("descrizione", operazione.descrizione)
                    voceOperazione.addProperty("km", operazione.km)
                    voceOperazione.addProperty("costo", operazione.costo)
                    elencoOperazioni.add(voceOperazione)
                }
                voceIntervento.add("operazioni", elencoOperazioni)

                elencoInterventi.add(voceIntervento)
            }
            voce.add("interventi", elencoInterventi)

            val elencoScadenze = JsonArray()
            veicolo.scadenze.forEach { scadenza ->
                val voceScadenza = JsonObject()
                voceScadenza.addProperty("uuid", scadenza.uuid)
                voceScadenza.addProperty("tipo", scadenza.tipo)
                voceScadenza.addProperty("data_scadenza", scadenza.dataScadenza)
                voceScadenza.addProperty("descrizione", scadenza.descrizione)
                voceScadenza.addProperty("km_scadenza", scadenza.kmScadenza)
                voceScadenza.addProperty("stato", scadenza.stato)
                voceScadenza.addProperty("ricorrenza_mesi", scadenza.ricorrenzaMesi)
                val avvisi = JsonArray()
                scadenza.avvisiGiorni.forEach { avvisi.add(it) }
                voceScadenza.add("avvisi_giorni", avvisi)
                elencoScadenze.add(voceScadenza)
            }
            voce.add("scadenze", elencoScadenze)

            elencoVeicoli.add(voce)
        }
        radice.add("veicoli", elencoVeicoli)

        return GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(radice)
    }

    // ------------------------------------------------------------ importazione

    data class Documento(
        val veicoli: List<VeicoloDaEsportare>,
        /** Interventi presenti nel file ma scartati perché non validi. */
        val interventiScartati: Int,
        /** Scadenze presenti nel file ma scartate perché non valide. */
        val scadenzeScartate: Int = 0
    )

    sealed class Analisi {
        data class Valido(val documento: Documento) : Analisi()
        data class NonValido(val motivo: String) : Analisi()
    }

    /**
     * Legge e valida un file esportato.
     *
     * Gli errori di struttura rifiutano tutto il file ("non idoneo"); i singoli
     * interventi incoerenti vengono scartati e contati, come fa il server
     * nell'import del collegamento (D55).
     */
    fun analizza(testo: String): Analisi {
        if (testo.isBlank()) {
            return Analisi.NonValido("Il file è vuoto.")
        }
        if (testo.toByteArray(Charsets.UTF_8).size > MAX_BYTE) {
            return Analisi.NonValido("Il file supera i 5 MB: non sembra un libretto.")
        }

        val radice = try {
            JsonParser.parseString(testo)
        } catch (e: Exception) {
            return Analisi.NonValido("Il file non è un JSON valido.")
        }
        if (!radice.isJsonObject) {
            return Analisi.NonValido("Il file non contiene un libretto OfficineItalia.")
        }
        val oggetto = radice.asJsonObject

        val formato = oggetto.stringa("formato")
        if (formato != FORMATO) {
            return Analisi.NonValido("Il file non è un libretto OfficineItalia esportato da questa app.")
        }

        val versione = oggetto.intero("versione")
            ?: return Analisi.NonValido("Manca la versione del formato.")
        if (versione > VERSIONE) {
            return Analisi.NonValido("Il file è stato creato con una versione più recente dell'app: aggiorna l'app e riprova.")
        }
        if (versione < VERSIONE) {
            return Analisi.NonValido("I backup della versione precedente non sono più supportati: esporta di nuovo il libretto con questa versione dell'app.")
        }

        val elenco = oggetto.get("veicoli")
        if (elenco == null || !elenco.isJsonArray) {
            return Analisi.NonValido("Manca l'elenco dei veicoli.")
        }
        val voci = elenco.asJsonArray
        if (voci.size() > MAX_VEICOLI) {
            return Analisi.NonValido("Il file contiene troppi veicoli (massimo $MAX_VEICOLI).")
        }

        val veicoli = mutableListOf<VeicoloDaEsportare>()
        var scartati = 0
        var scadenzeScartate = 0

        voci.forEach { voce ->
            if (!voce.isJsonObject) {
                return@forEach
            }
            val oggettoVeicolo = voce.asJsonObject
            val targa = oggettoVeicolo.stringa("targa")
            if (targa.isNullOrBlank() || !TargaNormalizer.isValida(targa)) {
                return@forEach
            }

            val interventi = mutableListOf<InterventoDaEsportare>()
            val vociInterventi = oggettoVeicolo.get("interventi")
            if (vociInterventi != null && vociInterventi.isJsonArray) {
                val array = vociInterventi.asJsonArray
                if (array.size() > MAX_INTERVENTI_VEICOLO) {
                    return Analisi.NonValido(
                        "Il veicolo $targa ha troppi interventi (massimo $MAX_INTERVENTI_VEICOLO)."
                    )
                }
                array.forEach { voceIntervento ->
                    val intervento = interventoValido(voceIntervento)
                    if (intervento == null) {
                        scartati++
                    } else {
                        interventi.add(intervento)
                    }
                }
            }

            val scadenze = mutableListOf<ScadenzaDaEsportare>()
            val vociScadenze = oggettoVeicolo.get("scadenze")
            if (vociScadenze != null && vociScadenze.isJsonArray) {
                if (vociScadenze.asJsonArray.size() > MAX_SCADENZE_VEICOLO) {
                    return Analisi.NonValido(
                        "Il veicolo $targa ha troppe scadenze (massimo $MAX_SCADENZE_VEICOLO)."
                    )
                }
                vociScadenze.asJsonArray.forEach { voceScadenza ->
                    val scadenza = scadenzaValida(voceScadenza)
                    if (scadenza == null) {
                        scadenzeScartate++
                    } else {
                        scadenze.add(scadenza)
                    }
                }
            }

            veicoli.add(
                VeicoloDaEsportare(
                    targa = TargaNormalizer.normalizza(targa),
                    marca = oggettoVeicolo.stringa("marca")?.trim()?.ifBlank { null },
                    modello = oggettoVeicolo.stringa("modello")?.trim()?.ifBlank { null },
                    anno = oggettoVeicolo.intero("anno")?.takeIf { it in 1900..2100 },
                    vin = oggettoVeicolo.stringa("vin")?.trim()?.ifBlank { null }?.uppercase(),
                    colore = oggettoVeicolo.stringa("colore")?.trim()?.ifBlank { null },
                    alimentazione = oggettoVeicolo.stringa("alimentazione")?.trim()?.ifBlank { null },
                    kmAttuale = oggettoVeicolo.intero("km_attuale")?.takeIf { it >= 0 },
                    interventi = interventi,
                    scadenze = scadenze
                )
            )
        }

        if (veicoli.isEmpty()) {
            return Analisi.NonValido("Il file non contiene veicoli leggibili.")
        }

        return Analisi.Valido(Documento(veicoli, scartati, scadenzeScartate))
    }

    /** Un intervento è valido solo se ha data corretta e almeno un'operazione. */
    private fun interventoValido(voce: JsonElement): InterventoDaEsportare? {
        if (!voce.isJsonObject) {
            return null
        }
        val oggetto = voce.asJsonObject

        val data = oggetto.stringa("data_intervento") ?: return null
        if (!dataValida(data)) {
            return null
        }

        val richiamo = oggetto.stringa("data_richiamo")?.takeIf { it.isNotBlank() }
        if (richiamo != null && !dataValida(richiamo)) {
            return null
        }

        val vociOperazioni = oggetto.get("operazioni")
        if (vociOperazioni == null || !vociOperazioni.isJsonArray) {
            return null
        }

        val operazioni = mutableListOf<OperazioneDaEsportare>()
        vociOperazioni.asJsonArray.forEach { voceOperazione ->
            if (!voceOperazione.isJsonObject) {
                return@forEach
            }
            val oggettoOperazione = voceOperazione.asJsonObject
            val descrizione = oggettoOperazione.stringa("descrizione")?.trim().orEmpty()
            if (descrizione.isEmpty()) {
                return@forEach
            }
            val tipo = oggettoOperazione.stringa("tipo")?.trim().orEmpty()
            operazioni.add(
                OperazioneDaEsportare(
                    tipo = tipo.ifEmpty { "altro" }.take(60),
                    descrizione = descrizione.take(2000),
                    km = oggettoOperazione.intero("km")?.takeIf { it >= 0 },
                    costo = oggettoOperazione.decimale("costo")?.takeIf { it >= 0 }
                )
            )
        }
        if (operazioni.isEmpty()) {
            return null
        }

        val uuid = oggetto.stringa("client_uuid")?.trim().orEmpty()
        if (uuid.isNotEmpty() && uuid.length > 64) {
            return null
        }

        return InterventoDaEsportare(
            clientUuid = uuid,
            dataIntervento = data,
            dataRichiamo = richiamo,
            kmRichiamo = oggetto.intero("km_richiamo")?.takeIf { it >= 0 },
            operazioni = operazioni
        )
    }

    private fun scadenzaValida(voce: JsonElement): ScadenzaDaEsportare? {
        if (!voce.isJsonObject) return null
        val oggetto = voce.asJsonObject

        val uuid = oggetto.stringa("uuid")?.trim().orEmpty()
        if (!uuidValido(uuid)) return null

        val tipo = oggetto.stringa("tipo")?.trim().orEmpty()
        if (!TipiScadenza.valido(tipo)) return null

        val data = oggetto.stringa("data_scadenza")?.trim().orEmpty()
        if (!dataValida(data)) return null

        val stato = oggetto.stringa("stato")?.trim()
            ?.takeIf { it in setOf("attiva", "completata", "annullata") }
            ?: "attiva"
        val ricorrenza = oggetto.intero("ricorrenza_mesi")?.takeIf { it in 1..120 }
        val avvisi = mutableListOf<Int>()
        val vociAvvisi = oggetto.get("avvisi_giorni")
        if (vociAvvisi != null && vociAvvisi.isJsonArray) {
            vociAvvisi.asJsonArray.forEach { voceAvviso ->
                if (voceAvviso.isJsonPrimitive) {
                    try {
                        val giorni = voceAvviso.asInt
                        if (giorni in 0..365) avvisi.add(giorni)
                    } catch (e: Exception) {
                        // Un singolo avviso malformato non invalida la scadenza.
                    }
                }
            }
        }

        return ScadenzaDaEsportare(
            uuid = uuid,
            tipo = tipo,
            dataScadenza = data,
            descrizione = oggetto.stringa("descrizione")?.trim()?.ifBlank { null }?.take(255),
            kmScadenza = oggetto.intero("km_scadenza")?.takeIf { it >= 0 },
            stato = stato,
            ricorrenzaMesi = ricorrenza,
            avvisiGiorni = avvisi.distinct().sortedDescending()
        )
    }

    private fun uuidValido(valore: String): Boolean = try {
        UUID.fromString(valore)
        valore.length == 36
    } catch (e: Exception) {
        false
    }

    /** Date ISO `YYYY-MM-DD` reali (non "2026-02-31"). */
    fun dataValida(valore: String): Boolean = try {
        LocalDate.parse(valore)
        valore.length == 10
    } catch (e: Exception) {
        false
    }

    // ------------------------------------------------------------- helper JSON

    private fun JsonObject.stringa(nome: String): String? {
        val valore = get(nome) ?: return null
        if (valore.isJsonNull || !valore.isJsonPrimitive) {
            return null
        }
        return try {
            valore.asString
        } catch (e: Exception) {
            null
        }
    }

    private fun JsonObject.intero(nome: String): Int? {
        val valore = get(nome) ?: return null
        if (valore.isJsonNull || !valore.isJsonPrimitive) {
            return null
        }
        return try {
            valore.asInt
        } catch (e: Exception) {
            null
        }
    }

    private fun JsonObject.decimale(nome: String): Double? {
        val valore = get(nome) ?: return null
        if (valore.isJsonNull || !valore.isJsonPrimitive) {
            return null
        }
        return try {
            valore.asDouble
        } catch (e: Exception) {
            null
        }
    }
}
