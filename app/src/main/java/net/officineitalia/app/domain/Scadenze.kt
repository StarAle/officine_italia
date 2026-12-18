package net.officineitalia.app.domain

import net.officineitalia.app.util.parseData
import java.time.LocalDate

/**
 * Regole delle scadenze personali.
 *
 * Una scadenza può essere ricorrente (bollo, assicurazione, revisione): dopo
 * il rinnovo si sposta in avanti dell'intervallo scelto. Gli avvisi sono
 * multipli e si riferiscono alla singola occorrenza: il giorno stesso, un
 * giorno prima, una settimana prima, un mese prima (30 giorni).
 */
object Scadenze {

    data class Ricorrenza(val mesi: Int?, val etichetta: String)

    /** `mesi = -1` è il segnaposto dell'interfaccia per la voce personalizzata. */
    val ricorrenze: List<Ricorrenza> = listOf(
        Ricorrenza(null, "Nessuna"),
        Ricorrenza(6, "6 mesi"),
        Ricorrenza(12, "1 anno"),
        Ricorrenza(24, "2 anni"),
        Ricorrenza(60, "5 anni"),
        Ricorrenza(-1, "Personalizzata")
    )

    val avvisi: List<Pair<Int, String>> = listOf(
        30 to "1 mese prima",
        7 to "1 settimana prima",
        1 to "1 giorno prima",
        0 to "Il giorno stesso"
    )

    /** Default per una nuova scadenza: un mese prima e il giorno stesso. */
    val avvisiDefault: List<Int> = listOf(30, 0)

    fun modificabile(
        dataScadenza: String,
        stato: String,
        oggi: LocalDate = LocalDate.now()
    ): Boolean {
        if (stato != "attiva") return false
        val data = parseData(dataScadenza) ?: return false

        return !data.isBefore(oggi)
    }

    fun daRinnovare(
        dataScadenza: String,
        ricorrenzaMesi: Int?,
        stato: String,
        oggi: LocalDate = LocalDate.now()
    ): Boolean {
        if (stato != "attiva" || ricorrenzaMesi == null || ricorrenzaMesi <= 0) return false
        val data = parseData(dataScadenza) ?: return false

        return !data.isAfter(oggi)
    }

    /**
     * Prossima occorrenza dopo un rinnovo. Parte dalla data della scadenza
     * (non da oggi), così l'anniversario resta quello del bollo/assicurazione;
     * se nel frattempo sono passati più periodi, salta fino alla prima data
     * futura.
     */
    fun prossimaData(
        dataScadenza: String,
        ricorrenzaMesi: Int,
        oggi: LocalDate = LocalDate.now()
    ): String? {
        if (ricorrenzaMesi <= 0) return null
        val base = parseData(dataScadenza) ?: return null
        var giri = 1

        // Si parte sempre dalla data originale: con una ricorrenza mensile
        // il 31 gennaio non deve diventare il 28 marzo dopo il primo mese.
        var data = base.plusMonths(ricorrenzaMesi.toLong() * giri)
        while (!data.isAfter(oggi)) {
            giri++
            if (giri > 600) return null
            data = base.plusMonths(ricorrenzaMesi.toLong() * giri)
        }

        return data.toString()
    }

    fun descrizioneRicorrenza(mesi: Int?): String = when {
        mesi == null || mesi <= 0 -> "Nessuna"
        mesi == 12 -> "1 anno"
        mesi % 12 == 0 -> "${mesi / 12} anni"
        mesi == 1 -> "1 mese"
        else -> "$mesi mesi"
    }

    fun descrizioneAvvisi(giorni: List<Int>): String {
        if (giorni.isEmpty()) return "Nessun avviso"
        return avvisi
            .filter { it.first in giorni }
            .joinToString(" · ") { it.second }
            .ifEmpty { "Nessun avviso" }
    }

    fun descrizionePromemoria(ricorrenzaMesi: Int?, avvisiGiorni: List<Int>): String {
        val ricorrenza = if (ricorrenzaMesi == null || ricorrenzaMesi <= 0) {
            "Una tantum"
        } else {
            "Ogni ${descrizioneRicorrenza(ricorrenzaMesi).lowercase()}"
        }

        return "$ricorrenza · ${descrizioneAvvisi(avvisiGiorni)}"
    }

    /** Converte il valore salvato in SQLite (`"30,0"`) in una lista ordinata. */
    fun parseAvvisi(raw: String?): List<Int> {
        if (raw.isNullOrBlank()) return emptyList()

        return raw.split(',')
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in 0..365 }
            .distinct()
            .sortedDescending()
    }

    fun serializzaAvvisi(giorni: List<Int>): String =
        giorni.filter { it in 0..365 }.distinct().sortedDescending().joinToString(",")

    /** La data in cui scatta l'avviso, oppure null se la data non è valida. */
    fun dataAvviso(dataScadenza: String, giorniPrima: Int): LocalDate? =
        parseData(dataScadenza)?.minusDays(giorniPrima.toLong())

    /** L'avviso è dovuto da oggi in poi, anche se l'app è stata aperta in ritardo. */
    fun avvisoDovuto(
        dataScadenza: String,
        giorniPrima: Int,
        oggi: LocalDate = LocalDate.now()
    ): Boolean {
        val trigger = dataAvviso(dataScadenza, giorniPrima) ?: return false
        return !oggi.isBefore(trigger)
    }
}
