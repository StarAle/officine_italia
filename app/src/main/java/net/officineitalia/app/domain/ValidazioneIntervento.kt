package net.officineitalia.app.domain

import net.officineitalia.app.util.formattaData
import net.officineitalia.app.util.formattaKm
import net.officineitalia.app.util.parseData
import java.time.LocalDate

/**
 * Controlli di coerenza del form intervento, prima di scrivere nel DB locale.
 *
 * Riproduce le regole del server (D37) e ne aggiunge una propria: un richiamo
 * è per definizione una cosa futura, quindi la sua data deve essere successiva
 * a oggi. Il server non può imporre la stessa regola senza rompere
 * l'inserimento storico dal backoffice; l'app la impone nel punto in cui
 * l'utente sceglie la data.
 *
 * È un oggetto puro: nessun accesso a DB o Android, così i casi limite si
 * possono testare sulla JVM.
 */
object ValidazioneIntervento {

    /** Intervento già registrato, ridotto alla data e al km massimo delle operazioni. */
    data class InterventoConKm(val data: String, val km: Int)

    /**
     * Errori per campo. `righeKmNonValide` contiene gli indici delle operazioni
     * (0-based) il cui km viola un limite, per evidenziare la riga giusta.
     */
    data class Esito(
        val dataRichiamo: String? = null,
        val kmRichiamo: String? = null,
        val km: String? = null,
        val righeKmNonValide: Set<Int> = emptySet(),
        val generale: String? = null
    ) {
        val valido: Boolean
            get() = dataRichiamo == null && kmRichiamo == null && km == null
    }

    fun valida(
        dataIntervento: String,
        dataRichiamo: String?,
        kmRichiamo: Int?,
        kmOperazioni: List<Int?>,
        altriInterventi: List<InterventoConKm>,
        oggi: LocalDate = LocalDate.now()
    ): Esito {
        val data = parseData(dataIntervento)

        // --- richiamo: deve guardare avanti, non indietro ------------------
        val erroreDataRichiamo = if (dataRichiamo.isNullOrBlank()) {
            null
        } else {
            val richiamo = parseData(dataRichiamo)
            when {
                richiamo == null -> "Data di richiamo non valida."
                !richiamo.isAfter(oggi) -> "Deve essere successiva a oggi."
                data != null && richiamo.isBefore(data) ->
                    "Non può precedere la data dell’intervento."
                else -> null
            }
        }

        val kmMax = kmOperazioni.filterNotNull().maxOrNull()

        // --- km del richiamo: deve venire dopo i km dell'intervento --------
        val erroreKmRichiamo = if (kmRichiamo != null && kmMax != null && kmRichiamo <= kmMax) {
            "Deve essere superiore a ${formattaKm(kmMax)} km (km dell’intervento)."
        } else {
            null
        }

        // --- km delle operazioni: tra il precedente e il successivo --------
        var erroreKm: String? = null
        val righeNonValide = mutableSetOf<Int>()

        if (data != null) {
            val precedenti = altriInterventi.filter { parseData(it.data)?.isBefore(data) == true }
            val successivi = altriInterventi.filter { parseData(it.data)?.isAfter(data) == true }
            val massimoPrecedente = precedenti.maxByOrNull { it.km }
            val minimoSuccessivo = successivi.minByOrNull { it.km }

            kmOperazioni.forEachIndexed { indice, km ->
                if (km == null) return@forEachIndexed

                if (massimoPrecedente != null && km < massimoPrecedente.km) {
                    righeNonValide += indice
                    if (erroreKm == null) {
                        erroreKm = "Non può essere inferiore a ${formattaKm(massimoPrecedente.km)} km " +
                            "(intervento del ${formattaData(massimoPrecedente.data)})."
                    }
                }
                if (minimoSuccessivo != null && km > minimoSuccessivo.km) {
                    righeNonValide += indice
                    if (erroreKm == null) {
                        erroreKm = "Non può essere superiore a ${formattaKm(minimoSuccessivo.km)} km " +
                            "(intervento del ${formattaData(minimoSuccessivo.data)})."
                    }
                }
            }
        }

        return Esito(
            dataRichiamo = erroreDataRichiamo,
            kmRichiamo = erroreKmRichiamo,
            km = erroreKm,
            righeKmNonValide = righeNonValide,
            generale = erroreDataRichiamo ?: erroreKmRichiamo ?: erroreKm
        )
    }
}
