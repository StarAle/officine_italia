package net.officineitalia.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import net.officineitalia.app.OfficineApp

/**
 * Azione "Da ignorare" dalla notifica (D16).
 *
 * Lo stato è locale al dispositivo: la notifica sparisce e il richiamo resta
 * nella schermata Richiami, da dove si può ripristinare.
 */
class RichiamoReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AZIONE_IGNORA) {
            return
        }
        val chiave = intent.getStringExtra(EXTRA_CHIAVE)?.takeIf { it.isNotBlank() } ?: return

        val app = context.applicationContext as OfficineApp
        app.repository.ignoraRichiamo(chiave)
        RichiamiNotifiche(context).cancella(chiave)
        EventiRichiami.emetti()
    }

    companion object {
        const val AZIONE_IGNORA = "net.officineitalia.app.action.IGNORA_RICHIAMO"
        const val EXTRA_CHIAVE = "chiave"
    }
}
