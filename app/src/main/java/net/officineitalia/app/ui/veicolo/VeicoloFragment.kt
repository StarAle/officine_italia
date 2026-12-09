package net.officineitalia.app.ui.veicolo

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.tabs.TabLayout
import net.officineitalia.app.OfficineApp
import net.officineitalia.app.R
import net.officineitalia.app.databinding.FragmentVeicoloBinding
import net.officineitalia.app.ui.MainActivity
import net.officineitalia.app.ui.common.vestiDaOfficineItalia
import net.officineitalia.app.ui.intervento.InterventoFragment
import net.officineitalia.app.util.formattaKm
import net.officineitalia.app.util.formattaTarga
import kotlinx.coroutines.launch

/**
 * Dettaglio veicolo dal libretto locale (D55).
 *
 * Funziona identico con o senza rete: legge dal DB del telefono. Se il veicolo
 * è collegato, in background svuota la coda degli interventi.
 */
class VeicoloFragment : Fragment() {

    private var _binding: FragmentVeicoloBinding? = null
    private val binding get() = _binding!!
    private val repository get() = (requireActivity().application as OfficineApp).repository

    private var veicoloId: Long = 0
    private lateinit var interventiAdapter: InterventoAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        veicoloId = requireArguments().getLong(ARG_ID)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentVeicoloBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        interventiAdapter = InterventoAdapter { intervento ->
            confermaEliminazione(intervento.id)
        }

        binding.listaInterventi.layoutManager = LinearLayoutManager(requireContext())
        binding.listaInterventi.adapter = interventiAdapter

        binding.btnIndietro.setOnClickListener {
            requireActivity().supportFragmentManager.popBackStack()
        }

        binding.tabs.addTab(binding.tabs.newTab().setText(R.string.veicolo_interventi))
        binding.tabs.addTab(binding.tabs.newTab().setText(R.string.veicolo_scadenze))
        binding.tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                val interventi = tab.position == 0
                binding.contenitoreInterventi.visibility = if (interventi) View.VISIBLE else View.GONE
                binding.contenitoreScadenze.visibility = if (interventi) View.GONE else View.VISIBLE
            }

            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })

        binding.fabAggiungi.setOnClickListener {
            (activity as? MainActivity)?.mostraSchermoPieno(InterventoFragment.nuovo(veicoloId))
        }

        binding.swipe.vestiDaOfficineItalia()
        binding.swipe.setOnRefreshListener {
            sincronizza()
            carica()
            binding.swipe.isRefreshing = false
        }

        // Le scadenze arriveranno dal server in M6: qui il locale non ne ha.
        binding.btnEliminaVeicolo.setOnClickListener { confermaEliminazioneVeicolo() }

        binding.scadenzeVuote.visibility = View.VISIBLE
        carica()
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null) {
            carica()
            sincronizza()
        }
    }

    private fun carica() {
        val veicolo = repository.veicolo(veicoloId)
        if (veicolo == null) {
            requireActivity().supportFragmentManager.popBackStack()
            return
        }

        binding.progresso.visibility = View.GONE
        binding.targa.text = formattaTarga(veicolo.targa)
        binding.vettura.text = listOfNotNull(veicolo.marca, veicolo.modello)
            .joinToString(" ").ifBlank { "Veicolo" }
        binding.km.text = formattaKm(veicolo.kmAttuale)?.let { "$it km" } ?: "—"
        binding.anno.text = veicolo.anno?.toString() ?: "—"
        binding.alimentazione.text = veicolo.alimentazione
            ?.replaceFirstChar { it.uppercase() }
            ?: "—"

        // D56: si elimina solo ciò che vive solo qui.
        binding.btnEliminaVeicolo.visibility =
            if (veicolo.collegato) View.GONE else View.VISIBLE

        val interventi = repository.interventi(veicoloId)
        interventiAdapter.submitList(interventi)
        binding.interventiVuoti.visibility =
            if (interventi.isEmpty()) View.VISIBLE else View.GONE
    }

    /** Solo per i veicoli collegati: i locali non hanno nulla da inviare. */
    private fun sincronizza() {
        val veicolo = repository.veicolo(veicoloId) ?: return
        if (!repository.collegato || !veicolo.collegato) return

        lifecycleScope.launch {
            repository.sincronizza()
            carica()
        }
    }

    /** Eliminazione del veicolo: solo se locale (D56). */
    private fun confermaEliminazioneVeicolo() {
        val veicolo = repository.veicolo(veicoloId) ?: return
        if (veicolo.collegato) {
            com.google.android.material.snackbar.Snackbar
                .make(binding.root, R.string.veicolo_elimina_collegato,
                    com.google.android.material.snackbar.BaseTransientBottomBar.LENGTH_LONG)
                .show()
            return
        }

        com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.veicolo_elimina_titolo)
            .setMessage(R.string.veicolo_elimina_testo)
            .setNegativeButton(R.string.azione_annulla, null)
            .setPositiveButton(R.string.azione_elimina) { _, _ ->
                if (repository.eliminaVeicolo(veicoloId)) {
                    requireActivity().supportFragmentManager.popBackStack()
                }
            }
            .show()
    }

    private fun confermaEliminazione(id: Long) {
        com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.intervento_elimina_titolo)
            .setMessage(R.string.intervento_elimina_testo)
            .setNegativeButton(R.string.azione_annulla, null)
            .setPositiveButton(R.string.azione_elimina) { _, _ ->
                repository.eliminaIntervento(id)
                carica()
            }
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_ID = "veicolo_id"

        fun nuovo(veicoloId: Long): VeicoloFragment = VeicoloFragment().apply {
            arguments = Bundle().apply { putLong(ARG_ID, veicoloId) }
        }
    }
}
