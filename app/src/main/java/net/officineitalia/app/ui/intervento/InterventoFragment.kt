package net.officineitalia.app.ui.intervento

import android.app.DatePickerDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import net.officineitalia.app.OfficineApp
import net.officineitalia.app.R
import net.officineitalia.app.data.local.OperazioneLocale
import net.officineitalia.app.databinding.FragmentInterventoBinding
import net.officineitalia.app.databinding.RigaOperazioneFormBinding
import net.officineitalia.app.util.formattaData
import net.officineitalia.app.util.oggiIso
import net.officineitalia.app.util.parseCosto
import net.officineitalia.app.util.parseData
import net.officineitalia.app.util.parseKm
import java.time.LocalDate

/**
 * Inserimento di un intervento manuale.
 *
 * Le operazioni sono righe dinamiche: se ne può togliere una qualsiasi
 * (tranne l'ultima rimasta) e aggiungere altre. I tipi sono quelli di sistema,
 * gli stessi accettati dall'API per i record dei clienti.
 */
class InterventoFragment : Fragment() {

    private var _binding: FragmentInterventoBinding? = null
    private val binding get() = _binding!!
    private val repository get() = (requireActivity().application as OfficineApp).repository

    private var veicoloId: Long = 0
    private val righe = mutableListOf<RigaOperazioneFormBinding>()
    private var dataSelezionata: String = oggiIso()
    private var dataRichiamo: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        veicoloId = requireArguments().getLong(ARG_VEICOLO)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentInterventoBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.btnChiudi.setOnClickListener {
            requireActivity().supportFragmentManager.popBackStack()
        }

        binding.sottotitolo.text = getString(R.string.intervento_sottotitolo)

        binding.data.setText(formattaData(dataSelezionata))
        binding.data.setOnClickListener { scegliData(principale = true) }

        binding.dataRichiamo.setOnClickListener { scegliData(principale = false) }

        binding.btnAggiungiOperazione.setOnClickListener { aggiungiRiga() }

        binding.btnSalva.setOnClickListener { salva() }

        if (savedInstanceState == null) {
            aggiungiRiga()
        }
    }

    private fun aggiungiRiga() {
        val riga = RigaOperazioneFormBinding.inflate(layoutInflater, binding.operazioni, false)
        riga.numero.text = getString(R.string.intervento_operazione_n, righe.size + 1)

        val tipi = listOf(
            "tagliando" to "Tagliando",
            "riparazione" to "Riparazione",
            "revisione" to "Revisione",
            "gomme" to "Gomme",
            "carrozzeria" to "Carrozzeria",
            "impianto_gpl" to "Impianto GPL",
            "altro" to "Altro"
        )
        val adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_dropdown_item_1line,
            tipi.map { it.second }
        )
        riga.tipo.setAdapter(adapter)
        riga.tipo.setText("Tagliando", false)
        // Il codice stabile viaggia con la riga: lo risolviamo al salvataggio.
        riga.tipo.tag = tipi.associate { it.second to it.first }

        riga.btnRimuovi.setOnClickListener {
            if (righe.size <= 1) {
                mostraErrore(getString(R.string.intervento_almeno_una))
                return@setOnClickListener
            }
            binding.operazioni.removeView(riga.root)
            righe.remove(riga)
            aggiornaNumeri()
        }

        binding.operazioni.addView(riga.root)
        righe += riga
        aggiornaNumeri()
    }

    private fun aggiornaNumeri() {
        righe.forEachIndexed { indice, riga ->
            riga.numero.text = getString(R.string.intervento_operazione_n, indice + 1)
        }
    }

    private fun scegliData(principale: Boolean) {
        val corrente = parseData(if (principale) dataSelezionata else dataRichiamo)
            ?: LocalDate.now()
        DatePickerDialog(
            requireContext(),
            { _, anno, mese, giorno ->
                val iso = LocalDate.of(anno, mese + 1, giorno).toString()
                if (principale) {
                    dataSelezionata = iso
                    binding.data.setText(formattaData(iso))
                } else {
                    dataRichiamo = iso
                    binding.dataRichiamo.setText(formattaData(iso))
                }
            },
            corrente.year,
            corrente.monthValue - 1,
            corrente.dayOfMonth
        ).show()
    }

    private fun salva() {
        hideErrore()

        val operazioni = mutableListOf<OperazioneLocale>()
        for (riga in righe) {
            val tipoEtichetta = riga.tipo.text?.toString()?.trim().orEmpty()
            val mappa = riga.tipo.tag as? Map<*, *>
            val tipoCodice = (mappa?.get(tipoEtichetta) as? String)
                ?: tipoEtichetta.lowercase().replace(' ', '_')
            val descrizione = riga.descrizione.text?.toString()?.trim().orEmpty()

            if (descrizione.isEmpty()) {
                riga.descrizione.error = getString(R.string.intervento_descrizione_obbligatoria)
                mostraErrore(getString(R.string.intervento_descrizione_obbligatoria))
                return
            }
            operazioni += OperazioneLocale(
                tipo = tipoCodice,
                descrizione = descrizione,
                km = parseKm(riga.km.text?.toString()),
                costo = parseCosto(riga.costo.text?.toString())
            )
        }

        if (operazioni.isEmpty()) {
            mostraErrore(getString(R.string.intervento_almeno_una))
            return
        }

        // Salvataggio LOCALE (D55): nessuna rete, nessun account.
        repository.salvaIntervento(
            veicoloId = veicoloId,
            dataIntervento = dataSelezionata,
            dataRichiamo = dataRichiamo,
            kmRichiamo = parseKm(binding.kmRichiamo.text?.toString()),
            operazioni = operazioni
        )

        requireActivity().supportFragmentManager.popBackStack()
    }

    private fun setCaricamento(attivo: Boolean) {
        binding.btnSalva.isEnabled = !attivo
        binding.progresso.visibility = if (attivo) View.VISIBLE else View.GONE
    }

    private fun mostraErrore(testo: String) {
        binding.errore.text = testo
        binding.errore.visibility = View.VISIBLE
    }

    private fun hideErrore() {
        binding.errore.visibility = View.GONE
    }

    override fun onDestroyView() {
        super.onDestroyView()
        righe.clear()
        _binding = null
    }

    companion object {
        private const val ARG_VEICOLO = "veicolo_id"

        fun nuovo(veicoloId: Long): InterventoFragment = InterventoFragment().apply {
            arguments = Bundle().apply { putLong(ARG_VEICOLO, veicoloId) }
        }
    }
}
