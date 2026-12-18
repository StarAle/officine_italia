package net.officineitalia.app.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import net.officineitalia.app.R
import net.officineitalia.app.data.local.ScadenzaNotifica
import net.officineitalia.app.domain.Scadenze
import net.officineitalia.app.domain.TipiScadenza
import net.officineitalia.app.ui.MainActivity
import net.officineitalia.app.util.formattaData
import net.officineitalia.app.util.formattaTarga
import net.officineitalia.app.util.parseData
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Notifiche locali delle scadenze personali.
 *
 * Come i richiami, non passano dal server: il controllo gira sul telefono
 * (WorkManager giornaliero e apertura dell'app). Ogni avviso è identificato
 * da scadenza + data + giorni di anticipo, così il rinnovo di una ricorrenza
 * produce nuovi avvisi senza ripetere i vecchi.
 */
class ScadenzeNotifiche(private val context: Context) {

    private val manager = NotificationManagerCompat.from(context)
    private val preferenze = context.getSharedPreferences(PREFERENZE, Context.MODE_PRIVATE)

    fun creaCanale() {
        val canale = NotificationChannel(
            CANALE,
            context.getString(R.string.scadenze_canale_nome),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.scadenze_canale_descrizione)
        }
        manager.createNotificationChannel(canale)
    }

    /**
     * Notifica l'avviso più vicino alla scadenza tra quelli non ancora
     * notificati. Se l'app è rimasta chiusa per giorni non si accumulano
     * quattro avvisi: si mostra quello del traguardo più recente.
     */
    fun notifica(
        scadenze: List<ScadenzaNotifica>,
        oggi: LocalDate = LocalDate.now()
    ) {
        creaCanale()

        scadenze.forEach { voce ->
            val scadenza = voce.scadenza
            if (scadenza.stato != "attiva") {
                return@forEach
            }
            val data = parseData(scadenza.dataScadenza) ?: return@forEach

            val daNotificare = scadenza.avvisiGiorni
                .filter { Scadenze.avvisoDovuto(scadenza.dataScadenza, it, oggi) }
                .sorted()
                .firstOrNull { offset ->
                    !preferenze.getBoolean(
                        CHIAVE_NOTIFICATO + chiave(scadenza.id, scadenza.dataScadenza, offset),
                        false
                    )
                } ?: return@forEach

            val chiaveAvviso = chiave(scadenza.id, scadenza.dataScadenza, daNotificare)
            if (mostra(voce, daNotificare, data, oggi)) {
                preferenze.edit().putBoolean(CHIAVE_NOTIFICATO + chiaveAvviso, true).apply()
            }
        }
    }

    /**
     * Cancella gli avvisi di una scadenza. Va chiamato quando la scadenza
     * viene eliminata, modificata o rinnovata: la vecchia occorrenza non deve
     * restare nella tendina.
     */
    fun cancellaPerId(id: Long) {
        val editor = preferenze.edit()
        preferenze.all.keys
            .filter { it.startsWith(CHIAVE_NOTIFICATO + "$id:") }
            .forEach { chiavePref ->
                val chiaveAvviso = chiavePref.removePrefix(CHIAVE_NOTIFICATO)
                manager.cancel(chiaveAvviso.hashCode())
                editor.remove(chiavePref)
            }
        editor.apply()
    }

    private fun mostra(
        voce: ScadenzaNotifica,
        giorniPrima: Int,
        data: LocalDate,
        oggi: LocalDate
    ): Boolean {
        if (!manager.areNotificationsEnabled()) {
            return false
        }
        val scadenza = voce.scadenza
        val giorni = ChronoUnit.DAYS.between(oggi, data)
        val tipo = TipiScadenza.etichetta(scadenza.tipo)
            ?: scadenza.tipo.replaceFirstChar { it.uppercase() }
        val dettaglio = when {
            giorni < 0 -> context.getString(
                R.string.scadenza_notifica_scaduta,
                formattaData(scadenza.dataScadenza).orEmpty()
            )
            giorni == 0L -> context.getString(R.string.scadenza_notifica_oggi)
            else -> context.resources.getQuantityString(
                R.plurals.scadenza_notifica_tra_giorni,
                giorni.toInt(),
                giorni.toInt()
            )
        }
        val descrizione = scadenza.descrizione.orEmpty().trim()
        val testo = if (descrizione.isEmpty()) {
            dettaglio
        } else {
            "$descrizione\n$dettaglio"
        }

        val notifica = NotificationCompat.Builder(context, CANALE)
            .setSmallIcon(R.drawable.ic_notifica)
            .setContentTitle("$tipo · ${formattaTarga(voce.targa)}")
            .setContentText(dettaglio)
            .setStyle(NotificationCompat.BigTextStyle().bigText(testo))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(intentVeicolo(scadenza.veicoloId, chiave(scadenza.id, scadenza.dataScadenza, giorniPrima)))
            .build()

        return try {
            manager.notify(
                chiave(scadenza.id, scadenza.dataScadenza, giorniPrima).hashCode(),
                notifica
            )
            true
        } catch (e: SecurityException) {
            // Permesso notifiche negato: la scadenza resta visibile in app.
            false
        }
    }

    private fun chiave(id: Long, dataScadenza: String, giorniPrima: Int): String =
        "$id:$dataScadenza:$giorniPrima"

    private fun intentVeicolo(veicoloId: Long, chiaveAvviso: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(RichiamiNotifiche.EXTRA_VEICOLO, veicoloId)
            putExtra(EXTRA_TAB, 1)
        }

        return PendingIntent.getActivity(
            context,
            chiaveAvviso.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val CANALE = "scadenze"
        const val EXTRA_TAB = "veicolo_tab"

        private const val PREFERENZE = "scadenze_notifiche"
        private const val CHIAVE_NOTIFICATO = "notificato:"
    }
}
