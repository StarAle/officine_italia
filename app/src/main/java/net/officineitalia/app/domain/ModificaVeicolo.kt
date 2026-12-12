package net.officineitalia.app.domain

/**
 * Regole di modifica dei dati del veicolo.
 *
 * Un veicolo **locale** è modificabile in tutto. Su un veicolo **collegato**
 * targa e km appartengono al server: restano in sola lettura, mentre gli altri
 * dati si possono correggere localmente. I km non possono scendere sotto il
 * massimo già registrato negli interventi.
 */
object ModificaVeicolo {

    fun targaModificabile(collegato: Boolean): Boolean = !collegato

    fun kmModificabile(collegato: Boolean): Boolean = !collegato

    fun kmAccettabile(km: Int?, kmMaxInterventi: Int?): Boolean {
        if (kmMaxInterventi == null) return true

        return km != null && km >= kmMaxInterventi
    }
}
