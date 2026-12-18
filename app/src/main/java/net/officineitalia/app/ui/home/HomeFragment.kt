package net.officineitalia.app.ui.home

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import net.officineitalia.app.OfficineApp
import net.officineitalia.app.R
import net.officineitalia.app.databinding.FragmentHomeBinding
import net.officineitalia.app.ui.MainActivity
import net.officineitalia.app.ui.common.vestiDaOfficineItalia
import net.officineitalia.app.ui.veicolo.NuovoVeicoloFragment
import kotlinx.coroutines.launch

/**
 * Home: i veicoli del telefono (D55).
 *
 * Nessuna chiamata di rete per mostrare la lista: legge dal DB locale, quindi
 * funziona sempre. Se c'è un collegamento attivo, in background svuota la coda
 * degli interventi e riallinea i veicoli collegati.
 */
class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!
    private val repository get() = (requireActivity().application as OfficineApp).repository
    private lateinit var adapter: VeicoloAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        adapter = VeicoloAdapter { veicolo ->
            (activity as? MainActivity)?.apriVeicolo(veicolo.id)
        }

        binding.lista.layoutManager = LinearLayoutManager(requireContext())
        binding.lista.adapter = adapter
        binding.swipe.vestiDaOfficineItalia()
        binding.swipe.setOnRefreshListener {
            sincronizza()
            binding.swipe.isRefreshing = false
        }
        binding.btnRiprova.setOnClickListener { carica() }
        binding.fabAggiungiVeicolo.setOnClickListener {
            (activity as? MainActivity)?.mostraSchermoPieno(NuovoVeicoloFragment())
        }

        // Senza collegamento non c'e' un nome: il marchio in testata basta,
        // ripetere "OfficineItalia" in grande sarebbe solo rumore.
        val nome = repository.nomeCompleto()
        binding.nomeUtente.text = nome
        binding.nomeUtente.visibility = if (nome.isBlank()) View.GONE else View.VISIBLE

        carica()
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null) {
            carica()
            sincronizza()
        }
    }

    /** Rilegge dal DB locale: sempre disponibile, anche senza rete. */
    private fun carica() {
        val veicoli = repository.veicoli()
        adapter.submitList(veicoli)
        binding.progresso.visibility = View.GONE
        binding.vuoto.visibility = if (veicoli.isEmpty()) View.VISIBLE else View.GONE
        binding.errore.visibility = View.GONE
        // Il banner resta finché il libretto non è collegato a un'officina.
        binding.bannerOffline.visibility = if (repository.collegato) View.GONE else View.VISIBLE
    }

    /** Best effort: senza rete non succede nulla di visibile. */
    private fun sincronizza() {
        if (!repository.collegato) return

        lifecycleScope.launch {
            repository.sincronizza()
            carica()
            net.officineitalia.app.notifications.RichiamiNotifiche(requireContext())
                .notifica(repository.richiami())
            net.officineitalia.app.notifications.ScadenzeNotifiche(requireContext())
                .notifica(repository.scadenzeNotificabili())
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
