package net.officineitalia.app.ui.scadenza

import android.app.DatePickerDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.fragment.app.Fragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import net.officineitalia.app.OfficineApp
import net.officineitalia.app.R
import net.officineitalia.app.databinding.FragmentNuovaScadenzaBinding
import net.officineitalia.app.domain.Scadenze
import net.officineitalia.app.domain.TipiScadenza
import net.officineitalia.app.util.formattaData
import net.officineitalia.app.util.oggiIso
import net.officineitalia.app.util.parseData
import net.officineitalia.app.util.parseKm
import java.time.LocalDate
import java.time.ZoneId

/**
 * Inserimento e modifica di una scadenza personale (bollo, assicurazione,
 * revisione…). Le scadenze vivono sul telefono: nessuna rete, nessun account.
 */
class NuovaScadenzaFragment : Fragment() {

    private var _binding: FragmentNuovaScadenzaBinding? = null
    private val binding get() = _binding!!
    private val repository get() = (requireActivity().application as OfficineApp).repository

    private var veicoloId: Long = 0
    private var scadenzaId: Long = 0
    private var dataSelezionata: String = oggiIso()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        veicoloId = requireArguments().getLong(ARG_VEICOLO)
        scadenzaId = requireArguments().getLong(ARG_SCADENZA, 0L)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentNuovaScadenzaBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_dropdown_item_1line,
            TipiScadenza.valori.map { it.second }
        )
        binding.tipo.setAdapter(adapter)
        // Il tipo si sceglie dall'elenco: niente testo libero.
        binding.tipo.keyListener = null
        binding.tipo.setOnClickListener { binding.tipo.showDropDown() }
        binding.tipo.tag = TipiScadenza.valori.associate { it.second to it.first }

        binding.btnChiudi.setOnClickListener {
            requireActivity().supportFragmentManager.popBackStack()
        }
        binding.data.setOnClickListener { scegliData() }
        binding.btnSalva.setOnClickListener { salva() }
        binding.btnElimina.setOnClickListener { confermaEliminazione() }

        if (savedInstanceState == null) {
            if (scadenzaId > 0) preparaModifica() else impostaDefault()
        }
    }

    private fun impostaDefault() {
        dataSelezionata = oggiIso()
        binding.data.setText(formattaData(dataSelezionata))
        binding.tipo.setText(TipiScadenza.etichetta("bollo") ?: "Bollo", false)
    }

    private fun preparaModifica() {
        val scadenza = repository.scadenza(scadenzaId)
        if (scadenza == null || !Scadenze.modificabile(scadenza.dataScadenza, scadenza.stato)) {
            // Le scadenze passate si possono eliminare, non modificare.
            requireActivity().supportFragmentManager.popBackStack()
            return
        }

        dataSelezionata = scadenza.dataScadenza
        binding.data.setText(formattaData(dataSelezionata))
        binding.tipo.setText(
            TipiScadenza.etichetta(scadenza.tipo)
                ?: scadenza.tipo.replaceFirstChar { it.uppercase() },
            false
        )
        binding.km.setText(scadenza.kmScadenza?.toString().orEmpty())
        binding.descrizione.setText(scadenza.descrizione.orEmpty())

        binding.titolo.setText(R.string.scadenza_modifica_titolo)
        binding.sottotitolo.setText(R.string.scadenza_sottotitolo)
        binding.btnSalva.setText(R.string.scadenza_modifica_salva)
        binding.btnElimina.visibility = View.VISIBLE
    }

    private fun scegliData() {
        val oggi = LocalDate.now()
        val corrente = parseData(dataSelezionata) ?: oggi
        val dialog = DatePickerDialog(
            requireContext(),
            { _, anno, mese, giorno ->
                dataSelezionata = LocalDate.of(anno, mese + 1, giorno).toString()
                binding.data.setText(formattaData(dataSelezionata))
            },
            corrente.year,
            corrente.monthValue - 1,
            corrente.dayOfMonth
        )

        // Una scadenza è un termine futuro: oggi è il minimo selezionabile.
        dialog.datePicker.minDate = oggi
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        dialog.show()
    }

    private fun salva() {
        pulisciErrori()

        val etichettaTipo = binding.tipo.text?.toString()?.trim().orEmpty()
        val mappa = binding.tipo.tag as? Map<*, *>
        val tipo = mappa?.get(etichettaTipo) as? String
        if (tipo == null || !TipiScadenza.valido(tipo)) {
            val messaggio = getString(R.string.scadenza_tipo_non_valido)
            binding.tipoLayout.error = messaggio
            mostraErrore(messaggio)
            return
        }

        val dataScadenza = parseData(dataSelezionata)
        if (dataScadenza == null) {
            val messaggio = getString(R.string.scadenza_data_non_valida)
            mostraErrore(messaggio)
            return
        }
        if (dataScadenza.isBefore(LocalDate.now())) {
            val messaggio = getString(R.string.scadenza_data_passata)
            mostraErrore(messaggio)
            return
        }

        val kmTesto = binding.km.text?.toString()?.trim().orEmpty()
        val km = parseKm(kmTesto)
        if (kmTesto.isNotEmpty() && km == null) {
            val messaggio = getString(R.string.scadenza_km_non_valido)
            mostraErrore(messaggio)
            return
        }

        val descrizione = binding.descrizione.text?.toString()?.trim().orEmpty()
        if (descrizione.length > 255) {
            val messaggio = getString(R.string.scadenza_descrizione_lunga)
            binding.descrizioneLayout.error = messaggio
            mostraErrore(messaggio)
            return
        }

        if (scadenzaId > 0) {
            repository.aggiornaScadenza(
                id = scadenzaId,
                tipo = tipo,
                dataScadenza = dataSelezionata,
                descrizione = descrizione.ifBlank { null },
                kmScadenza = km
            )
        } else {
            repository.salvaScadenza(
                veicoloId = veicoloId,
                tipo = tipo,
                dataScadenza = dataSelezionata,
                descrizione = descrizione.ifBlank { null },
                kmScadenza = km
            )
        }

        requireActivity().supportFragmentManager.popBackStack()
    }

    private fun confermaEliminazione() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.scadenza_elimina_titolo)
            .setMessage(R.string.scadenza_elimina_testo)
            .setNegativeButton(R.string.azione_annulla, null)
            .setPositiveButton(R.string.azione_elimina) { _, _ ->
                repository.eliminaScadenza(scadenzaId)
                requireActivity().supportFragmentManager.popBackStack()
            }
            .show()
    }

    private fun pulisciErrori() {
        hideErrore()
        binding.tipoLayout.error = null
        binding.descrizioneLayout.error = null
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
        _binding = null
    }

    companion object {
        private const val ARG_VEICOLO = "veicolo_id"
        private const val ARG_SCADENZA = "scadenza_id"

        fun nuovo(veicoloId: Long): NuovaScadenzaFragment =
            NuovaScadenzaFragment().apply {
                arguments = Bundle().apply { putLong(ARG_VEICOLO, veicoloId) }
            }

        fun modifica(veicoloId: Long, scadenzaId: Long): NuovaScadenzaFragment =
            NuovaScadenzaFragment().apply {
                arguments = Bundle().apply {
                    putLong(ARG_VEICOLO, veicoloId)
                    putLong(ARG_SCADENZA, scadenzaId)
                }
            }
    }
}
