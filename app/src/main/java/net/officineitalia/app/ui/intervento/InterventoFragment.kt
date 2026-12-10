package net.officineitalia.app.ui.intervento

import android.app.DatePickerDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import net.officineitalia.app.OfficineApp
import net.officineitalia.app.R
import net.officineitalia.app.data.api.ApiResult
import net.officineitalia.app.data.local.OperazioneLocale
import net.officineitalia.app.databinding.FragmentInterventoBinding
import net.officineitalia.app.databinding.RigaOperazioneFormBinding
import net.officineitalia.app.domain.TipiIntervento
import net.officineitalia.app.domain.ValidazioneIntervento
import net.officineitalia.app.util.formattaData
import net.officineitalia.app.util.oggiIso
import net.officineitalia.app.util.parseCosto
import net.officineitalia.app.util.parseData
import net.officineitalia.app.util.parseKm
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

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
    private var interventoId: Long = 0
    private val righe = mutableListOf<RigaOperazioneFormBinding>()
    private var dataSelezionata: String = oggiIso()
    private var dataRichiamo: String? = null

    private val tipi = TipiIntervento.valori

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        veicoloId = requireArguments().getLong(ARG_VEICOLO)
        interventoId = requireArguments().getLong(ARG_INTERVENTO, 0L)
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
        binding.btnElimina.setOnClickListener { confermaEliminazione() }

        if (savedInstanceState == null) {
            if (interventoId > 0) preparaModifica() else aggiungiRiga()
        }
    }

    /** Precompila il form con l'intervento da correggere. */
    private fun preparaModifica() {
        val intervento = repository.intervento(interventoId)
        if (intervento == null) {
            requireActivity().supportFragmentManager.popBackStack()
            return
        }

        dataSelezionata = intervento.dataIntervento
        binding.data.setText(formattaData(dataSelezionata))
        binding.km.setText(
            intervento.operazioni.mapNotNull { it.km }.maxOrNull()?.toString().orEmpty()
        )

        dataRichiamo = intervento.dataRichiamo
        intervento.dataRichiamo?.let { binding.dataRichiamo.setText(formattaData(it)) }
        binding.kmRichiamo.setText(intervento.kmRichiamo?.toString().orEmpty())

        binding.titolo.setText(R.string.intervento_modifica_titolo)
        binding.sottotitolo.setText(R.string.intervento_modifica_sottotitolo)
        binding.btnSalva.setText(R.string.intervento_salva_modifiche)
        binding.btnElimina.visibility = View.VISIBLE

        intervento.operazioni.forEach { aggiungiRiga(it) }
        if (intervento.operazioni.isEmpty()) aggiungiRiga()
    }

    private fun aggiungiRiga(op: OperazioneLocale? = null) {
        val riga = RigaOperazioneFormBinding.inflate(layoutInflater, binding.operazioni, false)
        riga.numero.text = getString(R.string.intervento_operazione_n, righe.size + 1)

        val adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_dropdown_item_1line,
            tipi.map { it.second }
        )
        riga.tipo.setAdapter(adapter)
        // Non editabile a mano: solo scelta dall'elenco.
        riga.tipo.keyListener = null
        riga.tipo.setText(TipiIntervento.etichetta(op?.tipo) ?: "Tagliando", false)
        // Il codice stabile viaggia con la riga: lo risolviamo al salvataggio.
        riga.tipo.tag = tipi.associate { it.second to it.first }
        // Il tipo si sceglie dall'elenco: niente testo libero, altrimenti il
        // server rifiuterebbe l'intervento al collegamento.
        riga.tipo.setOnClickListener { riga.tipo.showDropDown() }

        if (op != null) {
            riga.descrizione.setText(op.descrizione)
            riga.costo.setText(
                op.costo?.let { String.format(Locale.ITALY, "%.2f", it) }.orEmpty()
            )
        }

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
        val oggi = LocalDate.now()
        val corrente = parseData(if (principale) dataSelezionata else dataRichiamo)
            ?: if (principale) oggi else oggi.plusDays(1)

        val dialog = DatePickerDialog(
            requireContext(),
            { _, anno, mese, giorno ->
                val iso = LocalDate.of(anno, mese + 1, giorno).toString()
                if (principale) {
                    dataSelezionata = iso
                    binding.data.setText(formattaData(iso))
                } else {
                    dataRichiamo = iso
                    binding.dataRichiamo.setText(formattaData(iso))
                    binding.dataRichiamoLayout.error = null
                }
            },
            corrente.year,
            corrente.monthValue - 1,
            corrente.dayOfMonth
        )

        // Un richiamo è per definizione futuro: il calendario non consente
        // nemmeno di scegliere oggi o una data passata.
        if (!principale) {
            dialog.datePicker.minDate = oggi.plusDays(1)
                .atStartOfDay(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
        }

        dialog.show()
    }

    private fun salva() {
        pulisciErrori()

        val kmTesto = binding.km.text?.toString()?.trim().orEmpty()
        val kmIntervento = parseKm(kmTesto)
        if (kmTesto.isNotEmpty() && kmIntervento == null) {
            val messaggio = getString(R.string.intervento_km_non_valido)
            binding.kmLayout.error = messaggio
            mostraErrore(messaggio)
            return
        }

        val operazioni = mutableListOf<OperazioneLocale>()
        for (riga in righe) {
            val tipoEtichetta = riga.tipo.text?.toString()?.trim().orEmpty()
            val mappa = riga.tipo.tag as? Map<*, *>
            val tipoCodice = mappa?.get(tipoEtichetta) as? String
            if (tipoCodice == null || !TipiIntervento.valido(tipoCodice)) {
                val messaggio = getString(R.string.intervento_tipo_non_valido)
                riga.tipoLayout.error = messaggio
                mostraErrore(messaggio)
                return
            }
            val descrizione = riga.descrizione.text?.toString()?.trim().orEmpty()

            if (descrizione.isEmpty()) {
                riga.descrizione.error = getString(R.string.intervento_descrizione_obbligatoria)
                mostraErrore(getString(R.string.intervento_descrizione_obbligatoria))
                return
            }
            operazioni += OperazioneLocale(
                tipo = tipoCodice,
                descrizione = descrizione,
                // Il veicolo è fermo durante l'intervento: stesso km per tutte
                // le operazioni. Il server continua a salvare il km per riga.
                km = kmIntervento,
                costo = parseCosto(riga.costo.text?.toString())
            )
        }

        if (operazioni.isEmpty()) {
            mostraErrore(getString(R.string.intervento_almeno_una))
            return
        }

        val kmRichiamo = parseKm(binding.kmRichiamo.text?.toString())
        // In modifica l'intervento corrente non deve fare da limite a se stesso.
        val altriInterventi = repository.interventi(veicoloId)
            .filter { interventoId == 0L || it.id != interventoId }
            .mapNotNull { intervento ->
                val km = intervento.operazioni.mapNotNull { it.km }.maxOrNull()
                    ?: return@mapNotNull null
                ValidazioneIntervento.InterventoConKm(intervento.dataIntervento, km)
            }

        val esito = ValidazioneIntervento.valida(
            dataIntervento = dataSelezionata,
            dataRichiamo = dataRichiamo,
            kmRichiamo = kmRichiamo,
            kmOperazioni = operazioni.map { kmIntervento },
            altriInterventi = altriInterventi
        )
        if (!esito.valido) {
            binding.dataRichiamoLayout.error = esito.dataRichiamo
            binding.kmRichiamoLayout.error = esito.kmRichiamo
            binding.kmLayout.error = esito.km
            mostraErrore(esito.generale.orEmpty())
            return
        }

        if (interventoId > 0) {
            lifecycleScope.launch {
                setCaricamento(true)
                when (val risultato = repository.aggiornaIntervento(
                    interventoId = interventoId,
                    dataIntervento = dataSelezionata,
                    dataRichiamo = dataRichiamo,
                    kmRichiamo = kmRichiamo,
                    operazioni = operazioni
                )) {
                    is ApiResult.Ok -> requireActivity().supportFragmentManager.popBackStack()
                    is ApiResult.Errore -> {
                        setCaricamento(false)
                        mostraErrore(risultato.message)
                    }
                    ApiResult.Rete -> {
                        setCaricamento(false)
                        mostraErrore(getString(R.string.intervento_modifica_offline))
                    }
                    ApiResult.NonAutenticato -> {
                        setCaricamento(false)
                        mostraErrore(getString(R.string.intervento_modifica_offline))
                    }
                }
            }
            return
        }

        // Salvataggio LOCALE (D55): nessuna rete, nessun account.
        repository.salvaIntervento(
            veicoloId = veicoloId,
            dataIntervento = dataSelezionata,
            dataRichiamo = dataRichiamo,
            kmRichiamo = kmRichiamo,
            operazioni = operazioni
        )

        requireActivity().supportFragmentManager.popBackStack()
    }

    private fun confermaEliminazione() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.intervento_elimina_titolo)
            .setMessage(R.string.intervento_elimina_testo)
            .setNegativeButton(R.string.azione_annulla, null)
            .setPositiveButton(R.string.azione_elimina) { _, _ ->
                lifecycleScope.launch {
                    setCaricamento(true)
                    when (val risultato = repository.eliminaIntervento(interventoId)) {
                        is ApiResult.Ok -> requireActivity().supportFragmentManager.popBackStack()
                        is ApiResult.Errore -> {
                            setCaricamento(false)
                            mostraErrore(risultato.message)
                        }
                        ApiResult.Rete -> {
                            setCaricamento(false)
                            mostraErrore(getString(R.string.intervento_elimina_offline))
                        }
                        ApiResult.NonAutenticato -> {
                            setCaricamento(false)
                            mostraErrore(getString(R.string.intervento_elimina_offline))
                        }
                    }
                }
            }
            .show()
    }

    private fun pulisciErrori() {
        hideErrore()
        binding.kmLayout.error = null
        binding.dataRichiamoLayout.error = null
        binding.kmRichiamoLayout.error = null
        righe.forEach {
            it.tipoLayout.error = null
            it.descrizione.error = null
        }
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
        private const val ARG_INTERVENTO = "intervento_id"

        fun nuovo(veicoloId: Long): InterventoFragment = InterventoFragment().apply {
            arguments = Bundle().apply { putLong(ARG_VEICOLO, veicoloId) }
        }

        fun modifica(veicoloId: Long, interventoId: Long): InterventoFragment =
            InterventoFragment().apply {
                arguments = Bundle().apply {
                    putLong(ARG_VEICOLO, veicoloId)
                    putLong(ARG_INTERVENTO, interventoId)
                }
            }
    }
}
