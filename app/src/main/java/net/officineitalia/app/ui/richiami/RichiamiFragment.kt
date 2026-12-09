package net.officineitalia.app.ui.richiami

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationManagerCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import net.officineitalia.app.OfficineApp
import net.officineitalia.app.databinding.FragmentRichiamiBinding
import net.officineitalia.app.domain.RichiamoCalcolato
import net.officineitalia.app.notifications.EventiRichiami
import net.officineitalia.app.notifications.RichiamiNotifiche
import net.officineitalia.app.ui.MainActivity

/**
 * Schermata Richiami (D16): dovuti, ignorati e in programma.
 *
 * I dati arrivano dal DB locale, quindi funziona senza rete. L'azione
 * "Ignora"/"Ripristina" è locale al dispositivo, come dice la decisione.
 */
class RichiamiFragment : Fragment() {

    private var _binding: FragmentRichiamiBinding? = null
    private val binding get() = _binding!!
    private val repository get() = (requireActivity().application as OfficineApp).repository
    private lateinit var adapter: RichiamiAdapter

    /** Ricarica se l'azione "Ignora" arriva dalla notifica. */
    private val osservatoreRichiami: () -> Unit = {
        if (_binding != null) carica()
    }

    private val richiestaPermesso = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        aggiornaBannerPermesso()
        if (permessoConcesso()) {
            RichiamiNotifiche(requireContext()).notifica(repository.richiami())
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRichiamiBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        adapter = RichiamiAdapter(
            requireContext(),
            { veicoloId -> (activity as? MainActivity)?.apriVeicolo(veicoloId) },
            { richiamo -> cambiaIgnorato(richiamo) }
        )

        binding.lista.layoutManager = LinearLayoutManager(requireContext())
        binding.lista.adapter = adapter

        binding.btnPermesso.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                richiestaPermesso.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                // Su Android 11/12 il permesso non esiste: si aprono le
                // impostazioni delle notifiche dell'app.
                startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, requireContext().packageName)
                )
            }
        }

        aggiornaBannerPermesso()
        carica()
    }

    override fun onStart() {
        super.onStart()
        EventiRichiami.osserva(osservatoreRichiami)
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null) {
            carica()
            aggiornaBannerPermesso()
        }
    }

    override fun onStop() {
        EventiRichiami.rimuovi(osservatoreRichiami)
        super.onStop()
    }

    private fun carica() {
        val richiami = repository.richiami()
        adapter.submit(richiami)

        binding.vuoto.visibility = if (richiami.isEmpty()) View.VISIBLE else View.GONE
        binding.lista.visibility = if (richiami.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun cambiaIgnorato(richiamo: RichiamoCalcolato) {
        if (richiamo.ignorato) {
            repository.ripristinaRichiamo(richiamo.chiave)
        } else {
            repository.ignoraRichiamo(richiamo.chiave)
            RichiamiNotifiche(requireContext()).cancella(richiamo.chiave)
        }
        carica()
    }

    private fun permessoConcesso(): Boolean =
        NotificationManagerCompat.from(requireContext()).areNotificationsEnabled()

    private fun aggiornaBannerPermesso() {
        binding.bannerPermesso.visibility =
            if (permessoConcesso()) View.GONE else View.VISIBLE
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
