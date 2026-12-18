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
import net.officineitalia.app.data.api.ApiResult
import net.officineitalia.app.databinding.FragmentVeicoloBinding
import net.officineitalia.app.ui.MainActivity
import net.officineitalia.app.ui.common.vestiDaOfficineItalia
import net.officineitalia.app.ui.intervento.InterventoFragment
import net.officineitalia.app.ui.scadenza.NuovaScadenzaFragment
import net.officineitalia.app.notifications.ScadenzeNotifiche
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
    private var tabSelezionato: Int = 0
    private lateinit var interventiAdapter: InterventoAdapter
    private lateinit var scadenzeAdapter: ScadenzaAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        veicoloId = requireArguments().getLong(ARG_ID)
        tabSelezionato = savedInstanceState?.getInt(ARG_TAB)
            ?: requireArguments().getInt(ARG_TAB, 0)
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
        interventiAdapter = InterventoAdapter(
            onModifica = { intervento ->
                (activity as? MainActivity)?.mostraSchermoPieno(
                    InterventoFragment.modifica(veicoloId, intervento.id)
                )
            },
            onElimina = { intervento -> confermaEliminazione(intervento.id) }
        )

        binding.listaInterventi.layoutManager = LinearLayoutManager(requireContext())
        binding.listaInterventi.adapter = interventiAdapter

        scadenzeAdapter = ScadenzaAdapter(
            onModifica = { scadenza ->
                (activity as? MainActivity)?.mostraSchermoPieno(
                    NuovaScadenzaFragment.modifica(veicoloId, scadenza.id)
                )
            },
            onElimina = { scadenza -> confermaEliminazioneScadenza(scadenza) },
            onRinnova = { scadenza -> confermaRinnovoScadenza(scadenza) }
        )
        binding.listaScadenze.layoutManager = LinearLayoutManager(requireContext())
        binding.listaScadenze.adapter = scadenzeAdapter

        binding.btnIndietro.setOnClickListener {
            val fm = requireActivity().supportFragmentManager
            if (fm.backStackEntryCount > 0) {
                fm.popBackStack()
            } else {
                // Difesa: un dettaglio aperto senza base non deve lasciare
                // una schermata nera. Si torna alla home.
                (activity as? MainActivity)?.entraNellApp()
            }
        }

        binding.tabs.addTab(binding.tabs.newTab().setText(R.string.veicolo_interventi))
        binding.tabs.addTab(binding.tabs.newTab().setText(R.string.veicolo_scadenze))
        binding.tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                tabSelezionato = tab.position
                val interventi = tab.position == 0
                binding.contenitoreInterventi.visibility = if (interventi) View.VISIBLE else View.GONE
                binding.contenitoreScadenze.visibility = if (interventi) View.GONE else View.VISIBLE
                binding.fabAggiungi.setText(
                    if (interventi) R.string.veicolo_aggiungi_intervento
                    else R.string.veicolo_aggiungi_scadenza
                )
            }

            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })

        // Tornando dal form la view può essere ricreata: ripristina la scheda.
        if (tabSelezionato == 1) {
            binding.tabs.getTabAt(1)?.select()
        }

        binding.fabAggiungi.setOnClickListener {
            val schermata = if (binding.tabs.selectedTabPosition == 1) {
                NuovaScadenzaFragment.nuovo(veicoloId)
            } else {
                InterventoFragment.nuovo(veicoloId)
            }
            (activity as? MainActivity)?.mostraSchermoPieno(schermata)
        }

        binding.swipe.vestiDaOfficineItalia()
        binding.swipe.setOnRefreshListener {
            sincronizza()
            carica()
            binding.swipe.isRefreshing = false
        }

        binding.btnModificaVeicolo.setOnClickListener {
            (activity as? MainActivity)?.mostraSchermoPieno(
                NuovoVeicoloFragment.modifica(veicoloId)
            )
        }
        binding.btnEliminaVeicolo.setOnClickListener { confermaEliminazioneVeicolo() }

        carica()
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null) {
            carica()
            sincronizza()
            ScadenzeNotifiche(requireContext())
                .notifica(repository.scadenzeNotificabili())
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

        val scadenze = repository.scadenze(veicoloId)
        scadenzeAdapter.submitList(scadenze)
        binding.scadenzeVuote.visibility =
            if (scadenze.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun confermaEliminazioneScadenza(scadenza: net.officineitalia.app.data.local.ScadenzaLocale) {
        com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.scadenza_elimina_titolo)
            .setMessage(R.string.scadenza_elimina_testo)
            .setNegativeButton(R.string.azione_annulla, null)
            .setPositiveButton(R.string.azione_elimina) { _, _ ->
                ScadenzeNotifiche(requireContext()).cancellaPerId(scadenza.id)
                repository.eliminaScadenza(scadenza.id)
                carica()
            }
            .show()
    }

    private fun confermaRinnovoScadenza(
        scadenza: net.officineitalia.app.data.local.ScadenzaLocale
    ) {
        val prossima = scadenza.ricorrenzaMesi?.let {
            net.officineitalia.app.domain.Scadenze.prossimaData(scadenza.dataScadenza, it)
        }
        if (prossima == null) {
            return
        }

        com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.scadenza_rinnova_titolo)
            .setMessage(getString(R.string.scadenza_rinnova_testo, formattaDataLocale(prossima)))
            .setNegativeButton(R.string.azione_annulla, null)
            .setPositiveButton(R.string.scadenza_rinnova) { _, _ ->
                ScadenzeNotifiche(requireContext()).cancellaPerId(scadenza.id)
                repository.rinnovaScadenza(scadenza.id)
                carica()
                ScadenzeNotifiche(requireContext())
                    .notifica(repository.scadenzeNotificabili())
            }
            .show()
    }

    private fun formattaDataLocale(iso: String): String =
        net.officineitalia.app.util.formattaData(iso) ?: iso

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
                lifecycleScope.launch {
                    when (val esito = repository.eliminaIntervento(id)) {
                        is ApiResult.Ok -> carica()
                        is ApiResult.Errore -> avviso(esito.message)
                        ApiResult.Rete -> avviso(getString(R.string.intervento_elimina_offline))
                        ApiResult.NonAutenticato -> avviso(getString(R.string.intervento_elimina_offline))
                    }
                }
            }
            .show()
    }

    private fun avviso(testo: String) {
        com.google.android.material.snackbar.Snackbar
            .make(binding.root, testo,
                com.google.android.material.snackbar.BaseTransientBottomBar.LENGTH_LONG)
            .show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(ARG_TAB, tabSelezionato)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_ID = "veicolo_id"
        private const val ARG_TAB = "tab_selezionato"

        fun nuovo(veicoloId: Long, tab: Int = 0): VeicoloFragment = VeicoloFragment().apply {
            arguments = Bundle().apply {
                putLong(ARG_ID, veicoloId)
                putInt(ARG_TAB, tab)
            }
        }
    }
}
