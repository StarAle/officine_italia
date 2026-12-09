package net.officineitalia.app.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import net.officineitalia.app.R
import net.officineitalia.app.domain.RichiamoCalcolato
import net.officineitalia.app.ui.MainActivity
import net.officineitalia.app.util.formattaData
import net.officineitalia.app.util.formattaKm
import net.officineitalia.app.util.formattaTarga

/**
 * Notifiche locali dei richiami (D16).
 *
 * Il server non c'entra: i richiami si calcolano dai dati nel telefono e le
 * notifiche vivono sul dispositivo. Le chiavi già notificate stanno nelle
 * preferenze, così non si ripetono a ogni avvio; "ignora" è una scelta locale.
 */
class RichiamiNotifiche(private val context: Context) {

    private val manager = NotificationManagerCompat.from(context)
    private val preferenze = context.getSharedPreferences(PREFERENZE, Context.MODE_PRIVATE)

    fun creaCanale() {
        val canale = NotificationChannel(
            CANALE,
            context.getString(R.string.richiami_canale_nome),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.richiami_canale_descrizione)
        }
        manager.createNotificationChannel(canale)
    }

    /**
     * Notifica i richiami dovuti e non ancora notificati.
     *
     * Al primo avvio dopo l'installazione non si mostrano decine di avvisi:
     * si manda un solo riepilogo che apre la schermata Richiami (D16).
     */
    fun notifica(richiami: List<RichiamoCalcolato>) {
        creaCanale()

        val dovuti = richiami.filter { it.dovuto && !it.ignorato }

        // Se un richiamo è stato ignorato, l'eventuale notifica sparisce.
        richiami.filter { it.ignorato }.forEach { cancella(it.chiave) }

        if (!preferenze.getBoolean(CHIAVE_IMPORTATO, false)) {
            if (dovuti.isNotEmpty()) {
                mostraRiepilogo(dovuti)
                dovuti.forEach { segnaNotificato(it.chiave) }
            }
            preferenze.edit().putBoolean(CHIAVE_IMPORTATO, true).apply()
            return
        }

        dovuti.forEach { richiamo ->
            if (preferenze.getBoolean(CHIAVE_NOTIFICATO + richiamo.chiave, false)) {
                return@forEach
            }
            mostra(richiamo)
            segnaNotificato(richiamo.chiave)
        }
    }

    fun cancella(chiave: String) {
        manager.cancel(chiave.hashCode())
    }

    private fun mostra(richiamo: RichiamoCalcolato) {
        val dettaglio = dettaglio(richiamo)
        val notifica = NotificationCompat.Builder(context, CANALE)
            .setSmallIcon(R.drawable.ic_notifica)
            .setContentTitle("${richiamo.veicolo} · ${formattaTarga(richiamo.targa)}")
            .setContentText(
                if (dettaglio.isEmpty()) richiamo.descrizione
                else "${richiamo.descrizione} — $dettaglio"
            )
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    if (dettaglio.isEmpty()) richiamo.descrizione
                    else "${richiamo.descrizione}\n$dettaglio"
                )
            )
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(intentVeicolo(richiamo.veicoloLocaleId))
            .addAction(
                0,
                context.getString(R.string.richiami_ignora),
                intentIgnora(richiamo.chiave)
            )
            .build()

        try {
            manager.notify(richiamo.chiave.hashCode(), notifica)
        } catch (e: SecurityException) {
            // Permesso notifiche negato: il richiamo resta visibile in app.
        }
    }

    private fun mostraRiepilogo(dovuti: List<RichiamoCalcolato>) {
        val titolo = context.resources.getQuantityString(
            R.plurals.richiami_riepilogo_titolo,
            dovuti.size,
            dovuti.size
        )
        val stile = NotificationCompat.InboxStyle().setBigContentTitle(titolo)
        dovuti.take(5).forEach { richiamo ->
            stile.addLine("${formattaTarga(richiamo.targa)} — ${richiamo.descrizione}")
        }
        if (dovuti.size > 5) {
            stile.setSummaryText(context.getString(R.string.richiami_riepilogo_altri, dovuti.size - 5))
        }

        val notifica = NotificationCompat.Builder(context, CANALE)
            .setSmallIcon(R.drawable.ic_notifica)
            .setContentTitle(titolo)
            .setContentText(context.getString(R.string.richiami_riepilogo_testo))
            .setStyle(stile)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(intentRichiami())
            .build()

        try {
            manager.notify(ID_RIEPILOGO, notifica)
        } catch (e: SecurityException) {
            // Niente permesso: nessun avviso di sistema.
        }
    }

    private fun dettaglio(richiamo: RichiamoCalcolato): String {
        val parti = mutableListOf<String>()
        if (richiamo.dataRichiamo != null) {
            parti.add(context.getString(R.string.richiami_entro_il, formattaData(richiamo.dataRichiamo)))
        }
        if (richiamo.kmRichiamo != null) {
            parti.add(context.getString(R.string.richiami_a_km, formattaKm(richiamo.kmRichiamo)))
        }

        return parti.joinToString(" · ")
    }

    private fun intentVeicolo(veicoloId: Long): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_VEICOLO, veicoloId)
        }

        return PendingIntent.getActivity(
            context,
            veicoloId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun intentRichiami(): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_SEZIONE, SEZIONE_RICHIAMI)
        }

        return PendingIntent.getActivity(
            context,
            ID_RIEPILOGO,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun intentIgnora(chiave: String): PendingIntent {
        val intent = Intent(context, RichiamoReceiver::class.java).apply {
            action = RichiamoReceiver.AZIONE_IGNORA
            putExtra(RichiamoReceiver.EXTRA_CHIAVE, chiave)
        }

        return PendingIntent.getBroadcast(
            context,
            chiave.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun segnaNotificato(chiave: String) {
        preferenze.edit().putBoolean(CHIAVE_NOTIFICATO + chiave, true).apply()
    }

    companion object {
        const val CANALE = "richiami"
        const val EXTRA_VEICOLO = "veicolo_id"
        const val EXTRA_SEZIONE = "sezione"
        const val SEZIONE_RICHIAMI = "richiami"

        private const val PREFERENZE = "richiami_notifiche"
        private const val CHIAVE_IMPORTATO = "storico_importato"
        private const val CHIAVE_NOTIFICATO = "notificato:"
        private const val ID_RIEPILOGO = 1_001
    }
}
