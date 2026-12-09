package net.officineitalia.app.notifications

/**
 * Segnala, dentro il processo dell'app, che lo stato dei richiami è cambiato.
 *
 * Serve all'azione "Ignora" della notifica: il ricevitore aggiorna il DB, la
 * schermata Richiami aperta in sottofondo si aggiorna senza riaprirla.
 */
object EventiRichiami {

    private val osservatori = mutableSetOf<() -> Unit>()

    fun osserva(osservatore: () -> Unit) {
        osservatori.add(osservatore)
    }

    fun rimuovi(osservatore: () -> Unit) {
        osservatori.remove(osservatore)
    }

    fun emetti() {
        osservatori.toList().forEach { it() }
    }
}
