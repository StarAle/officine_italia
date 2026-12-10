package net.officineitalia.app.domain

import net.officineitalia.app.util.parseData
import java.time.LocalDate

/** Regole delle scadenze personali. */
object Scadenze {

    /**
     * Una scadenza già passata non si modifica più: resta consultabile e
     * eliminabile. Quella di oggi è ancora modificabile.
     */
    fun modificabile(
        dataScadenza: String,
        stato: String,
        oggi: LocalDate = LocalDate.now()
    ): Boolean {
        if (stato != "attiva") return false
        val data = parseData(dataScadenza) ?: return false

        return !data.isBefore(oggi)
    }
}
