package net.officineitalia.app.domain

import net.officineitalia.app.data.local.InterventoLocale
import net.officineitalia.app.data.local.VeicoloLocale
import java.time.LocalDate

/**
 * Calcolo dei richiami dai dati presenti nel telefono (D16).
 *
 * Un richiamo è dovuto quando la data è arrivata **oppure** quando il
 * chilometraggio attuale ha raggiunto quello indicato nell'intervento. Il
 * calcolo è puro e testabile: non legge il DB e non tocca Android.
 */
data class RichiamoCalcolato(
    /** Identificativo stabile del richiamo: il `client_uuid` dell'intervento. */
    val chiave: String,
    val veicoloLocaleId: Long,
    val targa: String,
    val veicolo: String,
    val descrizione: String,
    val dataRichiamo: String?,
    val kmRichiamo: Int?,
    val kmAttuale: Int?,
    val dovuto: Boolean,
    val ignorato: Boolean
)

object RichiamoEngine {

    fun calcola(
        veicoli: List<VeicoloLocale>,
        interventiPerVeicolo: Map<Long, List<InterventoLocale>>,
        ignorati: Set<String>,
        oggi: LocalDate = LocalDate.now()
    ): List<RichiamoCalcolato> {
        val risultato = mutableListOf<RichiamoCalcolato>()

        for (veicolo in veicoli) {
            val interventi = interventiPerVeicolo[veicolo.id] ?: continue
            val etichettaVeicolo = listOfNotNull(veicolo.marca, veicolo.modello)
                .joinToString(" ")
                .ifBlank { "Veicolo" }

            for (intervento in interventi) {
                if (intervento.dataRichiamo.isNullOrBlank() && intervento.kmRichiamo == null) {
                    continue
                }

                val chiave = intervento.clientUuid.ifBlank { "intervento-${intervento.id}" }
                val scadenzaData = intervento.dataRichiamo
                    ?.let { data -> runCatching { LocalDate.parse(data) }.getOrNull() }
                val scadenzaKm = intervento.kmRichiamo
                val kmAttuale = veicolo.kmAttuale

                val dataRaggiunta = scadenzaData != null && !scadenzaData.isAfter(oggi)
                val kmRaggiunti = scadenzaKm != null && kmAttuale != null && kmAttuale >= scadenzaKm

                risultato.add(
                    RichiamoCalcolato(
                        chiave = chiave,
                        veicoloLocaleId = veicolo.id,
                        targa = veicolo.targa,
                        veicolo = etichettaVeicolo,
                        descrizione = descrizioneRichiamo(intervento),
                        dataRichiamo = intervento.dataRichiamo,
                        kmRichiamo = scadenzaKm,
                        kmAttuale = kmAttuale,
                        dovuto = dataRaggiunta || kmRaggiunti,
                        ignorato = ignorati.contains(chiave)
                    )
                )
            }
        }

        // Prima i richiami da fare, poi i futuri; dentro, prima le date e poi i km.
        return risultato.sortedWith(
            compareBy<RichiamoCalcolato> { !it.dovuto }
                .thenBy { it.ignorato }
                .thenBy(nullsLast()) { it.dataRichiamo }
                .thenBy(nullsLast()) { it.kmRichiamo }
                .thenBy { it.targa }
        )
    }

    private fun descrizioneRichiamo(intervento: InterventoLocale): String {
        val prima = intervento.operazioni.firstOrNull()
        return prima?.descrizione?.trim()?.takeIf { it.isNotBlank() }
            ?: prima?.tipo?.trim()?.takeIf { it.isNotBlank() }
            ?: "Richiamo"
    }
}
