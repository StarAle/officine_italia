package net.officineitalia.app.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import net.officineitalia.app.OfficineApp
import java.util.concurrent.TimeUnit

/**
 * Controllo giornaliero dei richiami (D16).
 *
 * Funziona anche offline: sincronizza se c'è un collegamento e poi calcola i
 * richiami dal DB locale. Non usa vincoli di rete, così il controllo avviene
 * comunque; se il server non risponde, si riproverà al giro successivo.
 */
class RichiamiWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as OfficineApp
        app.repository.sincronizza()
        RichiamiNotifiche(applicationContext).notifica(app.repository.richiami())
        ScadenzeNotifiche(applicationContext).notifica(app.repository.scadenzeNotificabili())

        return Result.success()
    }
}

object RichiamiPianificazione {
    private const val NOME = "richiami_giornalieri"

    /** Un controllo al giorno, silenzioso, sostituendo l'eventuale precedente. */
    fun pianifica(context: Context) {
        val richiesta = PeriodicWorkRequestBuilder<RichiamiWorker>(1, TimeUnit.DAYS).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            NOME,
            ExistingPeriodicWorkPolicy.UPDATE,
            richiesta
        )
    }
}
