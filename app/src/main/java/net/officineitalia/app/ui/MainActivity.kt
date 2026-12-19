package net.officineitalia.app.ui

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.fragment.app.commit
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import net.officineitalia.app.OfficineApp
import net.officineitalia.app.R
import net.officineitalia.app.databinding.ActivityMainBinding
import net.officineitalia.app.notifications.RichiamiNotifiche
import net.officineitalia.app.notifications.RichiamiPianificazione
import net.officineitalia.app.notifications.ScadenzeNotifiche
import net.officineitalia.app.ui.home.HomeFragment
import net.officineitalia.app.ui.profilo.ProfiloFragment
import net.officineitalia.app.ui.richiami.RichiamiFragment
import net.officineitalia.app.ui.veicolo.VeicoloFragment

/**
 * Unica Activity: cambia solo il contenuto.
 *
 * - senza token → login
 * - con token → tre sezioni (veicoli, richiami, profilo) più le schermate
 *   secondarie (dettaglio veicolo, nuovo intervento) a tutto schermo.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val repository get() = (application as OfficineApp).repository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Android 15+ disegna l'app anche sotto le barre di sistema. Gestiamo
        // gli inset una volta sola qui: contenuto, barra inferiore e FAB
        // restano sempre sopra la barra di navigazione (anche a 3 pulsanti).
        //
        // Non usiamo enableEdgeToEdge(): la sua implementazione di
        // compatibilità richiama API deprecate su Android < 15. Qui usiamo
        // solo API non deprecate, mantenendo Android 11 compatibile.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        WindowInsetsControllerCompat(window, binding.root).apply {
            // L'app è sempre scura: icone chiare anche se il sistema è chiaro.
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { vista, insets ->
            val barre = insets.getInsets(
                WindowInsetsCompat.Type.systemBars()
                    or WindowInsetsCompat.Type.displayCutout()
                    or WindowInsetsCompat.Type.ime()
            )
            vista.updatePadding(
                left = barre.left,
                top = barre.top,
                right = barre.right,
                bottom = barre.bottom
            )
            insets
        }

        binding.nav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_veicoli -> {
                    mostraPrincipale(HomeFragment())
                    true
                }
                R.id.nav_richiami -> {
                    mostraPrincipale(RichiamiFragment())
                    true
                }
                R.id.nav_profilo -> {
                    mostraPrincipale(ProfiloFragment())
                    true
                }
                else -> false
            }
        }

        // La barra segue il tipo di schermata: quando si torna indietro dal
        // dettaglio o dal form, riappare senza logica sparsa nei fragment.
        supportFragmentManager.registerFragmentLifecycleCallbacks(
            object : androidx.fragment.app.FragmentManager.FragmentLifecycleCallbacks() {
                override fun onFragmentResumed(
                    fm: androidx.fragment.app.FragmentManager,
                    f: Fragment
                ) {
                    mostraBarra(
                        f is HomeFragment || f is RichiamiFragment || f is ProfiloFragment
                    )
                }
            },
            false
        )

        // Controllo giornaliero dei richiami e notifiche locali (D16).
        RichiamiPianificazione.pianifica(this)

        // Offline-first (D55): si entra sempre, senza alcun login.
        if (savedInstanceState == null) {
            // Metti sempre la home come base della back stack. Se si arriva
            // da una notifica, il dettaglio del veicolo viene aggiunto sopra:
            // la freccia indietro dell'app deve tornare alla home, non
            // lasciare un contenitore vuoto (schermata nera).
            mostraPrincipale(HomeFragment())
            gestisciIntent(intent)
            congedaAvvio()
            segnalaRichiami()
        } else {
            // Rotazione o ripristino: nessuno splash, si riparte dal contenuto.
            binding.avvio.visibility = View.GONE
        }
    }

    /**
     * Splash screen: il marchio e' gia' sullo schermo (stesso disegno dello
     * windowBackground), qui aggiungiamo solo la comparsa di nome e motto e la
     * dissolvenza. Resta visibile il minimo indispensabile: la home e' pronta
     * subito perche' legge dal DB locale, quindi non c'e' attesa da coprire.
     */
    private fun congedaAvvio() {
        val avvio = binding.avvio
        val animazioniAttive = animazioniAttive()

        if (!animazioniAttive) {
            avvio.visibility = View.GONE
            return
        }

        // Il disco e' gia' visibile nello windowBackground: resta fermo e opaco.
        // Solo nome e motto compaiono, così non c'e' alcun lampo.
        binding.avvioTesti.alpha = 0f
        binding.avvioTesti.animate()
            .alpha(1f)
            .setStartDelay(120).setDuration(300)
            .setInterpolator(DecelerateInterpolator())
            .start()

        avvio.postDelayed({
            // Sfumano solo i contenuti: il fondo resta opaco, così sotto non si
            // intravede la home mentre il marchio e' ancora visibile.
            val gruppo = AnimatorSet().apply {
                playTogether(
                    ObjectAnimator.ofFloat(binding.avvioMarchio, View.ALPHA, 1f, 0f),
                    ObjectAnimator.ofFloat(binding.avvioTesti, View.ALPHA, 1f, 0f)
                )
                duration = 200
            }
            gruppo.start()
            gruppo.addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    avvio.visibility = View.GONE
                }
            })
        }, 620)
    }

    /** Rispetta l'impostazione di sistema "rimuovi animazioni". */
    private fun animazioniAttive(): Boolean = try {
        Settings.Global.getFloat(
            contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) > 0f
    } catch (e: Exception) {
        true
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        gestisciIntent(intent)
    }

    /**
     * Apre la schermata richiesta da una notifica: il dettaglio del veicolo
     * oppure l'elenco dei richiami.
     */
    private fun gestisciIntent(intent: Intent?): Boolean {
        val veicoloId = intent?.getLongExtra(RichiamiNotifiche.EXTRA_VEICOLO, 0L) ?: 0L
        if (veicoloId > 0L && repository.veicolo(veicoloId) != null) {
            apriVeicolo(veicoloId, intent?.getIntExtra(ScadenzeNotifiche.EXTRA_TAB, 0) ?: 0)
            return true
        }

        if (intent?.getStringExtra(RichiamiNotifiche.EXTRA_SEZIONE) == RichiamiNotifiche.SEZIONE_RICHIAMI) {
            binding.nav.selectedItemId = R.id.nav_richiami
            return true
        }

        return false
    }

    /** Calcola e mostra i richiami dovuti dai dati locali. */
    private fun segnalaRichiami() {
        lifecycleScope.launch(Dispatchers.IO) {
            RichiamiNotifiche(applicationContext).notifica(repository.richiami())
            ScadenzeNotifiche(applicationContext).notifica(repository.scadenzeNotificabili())
        }
    }

    /** Schermata a tutto schermo (login, dettaglio, form). */
    fun mostraSchermoPieno(fragment: Fragment, aggiungiAlloStack: Boolean = true) {
        mostraBarra(false)
        supportFragmentManager.commit {
            setReorderingAllowed(true)
            replace(R.id.contenitore, fragment)
            if (aggiungiAlloStack) addToBackStack(fragment::class.java.simpleName)
        }
    }

    /** Sezione principale con barra di navigazione visibile. */
    fun mostraPrincipale(fragment: Fragment) {
        mostraBarra(true)
        supportFragmentManager.commit {
            setReorderingAllowed(true)
            replace(R.id.contenitore, fragment)
        }
    }

    /** Mostra o nasconde la barra di navigazione. */
    fun mostraBarra(visibile: Boolean) {
        binding.nav.visibility = if (visibile) android.view.View.VISIBLE else android.view.View.GONE
    }

    /** Schermata di collegamento con un'officina (D55). */
    fun mostraCollegamento() {
        mostraSchermoPieno(net.officineitalia.app.ui.collegamento.CollegamentoFragment())
    }

    /** Torna alla home dopo un'operazione conclusa. */
    fun entraNellApp() {
        binding.nav.selectedItemId = R.id.nav_veicoli
        supportFragmentManager.popBackStack(null, androidx.fragment.app.FragmentManager.POP_BACK_STACK_INCLUSIVE)
        mostraPrincipale(HomeFragment())
    }

    /** Apre il dettaglio di un veicolo. */
    fun apriVeicolo(veicoloId: Long, tab: Int = 0) {
        mostraSchermoPieno(VeicoloFragment.nuovo(veicoloId, tab))
    }

}
