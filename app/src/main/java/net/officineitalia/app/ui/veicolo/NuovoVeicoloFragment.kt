package net.officineitalia.app.ui.veicolo

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.fragment.app.Fragment
import net.officineitalia.app.OfficineApp
import net.officineitalia.app.R
import net.officineitalia.app.data.EsitoModificaVeicolo
import net.officineitalia.app.databinding.FragmentNuovoVeicoloBinding
import net.officineitalia.app.domain.ModificaVeicolo
import net.officineitalia.app.ui.MainActivity
import net.officineitalia.app.util.formattaKm
import net.officineitalia.app.util.parseKm

/**
 * Inserimento e modifica dei dati del veicolo.
 *
 * Un veicolo **locale** è modificabile in tutto, targa e km compresi. Su un
 * veicolo **collegato** targa e km sono del server e restano in sola lettura;
 * gli altri dati si possono correggere localmente.
 */
class NuovoVeicoloFragment : Fragment() {

    private var _binding: FragmentNuovoVeicoloBinding? = null
    private val binding get() = _binding!!
    private val repository get() = (requireActivity().application as OfficineApp).repository

    private var veicoloId: Long = 0

    private val alimentazioni = listOf(
        "benzina" to "Benzina",
        "diesel" to "Diesel",
        "gpl" to "GPL",
        "metano" to "Metano",
        "ibrida" to "Ibrida",
        "elettrica" to "Elettrica",
        "altro" to "Altro"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        veicoloId = arguments?.getLong(ARG_VEICOLO, 0L) ?: 0L
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentNuovoVeicoloBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.btnChiudi.setOnClickListener {
            requireActivity().supportFragmentManager.popBackStack()
        }

        val adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_dropdown_item_1line,
            alimentazioni.map { it.second }
        )
        binding.alimentazione.setAdapter(adapter)
        // L'alimentazione è un valore del dominio, non testo libero.
        binding.alimentazione.keyListener = null
        binding.alimentazione.setOnClickListener { binding.alimentazione.showDropDown() }
        binding.alimentazione.tag = alimentazioni.associate { it.second to it.first }

        binding.btnSalva.setOnClickListener { salva() }

        if (savedInstanceState == null && veicoloId > 0) {
            preparaModifica()
        }
    }

    private fun preparaModifica() {
        val veicolo = repository.veicolo(veicoloId)
        if (veicolo == null) {
            requireActivity().supportFragmentManager.popBackStack()
            return
        }

        binding.titolo.setText(R.string.veicolo_modifica_titolo)
        binding.sottotitolo.setText(R.string.veicolo_modifica_testo)
        binding.btnSalva.setText(R.string.veicolo_modifica_azione)

        binding.targa.setText(veicolo.targa)
        binding.marca.setText(veicolo.marca.orEmpty())
        binding.modello.setText(veicolo.modello.orEmpty())
        binding.anno.setText(veicolo.anno?.toString().orEmpty())
        binding.colore.setText(veicolo.colore.orEmpty())
        binding.vin.setText(veicolo.vin.orEmpty())
        binding.km.setText(veicolo.kmAttuale?.toString().orEmpty())
        binding.alimentazione.setText(etichettaAlimentazione(veicolo.alimentazione), false)

        if (!ModificaVeicolo.targaModificabile(veicolo.collegato)) {
            binding.targa.isEnabled = false
            binding.campoTarga.helperText = getString(R.string.veicolo_targa_bloccata)
        }
        if (!ModificaVeicolo.kmModificabile(veicolo.collegato)) {
            binding.km.isEnabled = false
            binding.campoKm.helperText = getString(R.string.veicolo_km_bloccato)
        }
    }

    private fun etichettaAlimentazione(codice: String?): String? {
        if (codice.isNullOrBlank()) return null

        return alimentazioni.firstOrNull { it.first == codice }?.second
            ?: codice.replaceFirstChar { it.uppercase() }
    }

    private fun salva() {
        hideErrore()
        binding.campoTarga.error = null
        binding.campoKm.error = null

        val targa = binding.targa.text?.toString()?.trim().orEmpty()
        if (targa.isEmpty()) {
            binding.campoTarga.error = getString(R.string.veicolo_targa_obbligatoria)
            return
        }

        val kmTesto = binding.km.text?.toString()?.trim().orEmpty()
        val km = parseKm(kmTesto)
        if (kmTesto.isNotEmpty() && km == null) {
            val messaggio = getString(R.string.veicolo_km_non_valido)
            binding.campoKm.error = messaggio
            mostraErrore(messaggio)
            return
        }

        val etichettaAlimentazione = binding.alimentazione.text?.toString()?.trim().orEmpty()
        val mappa = binding.alimentazione.tag as? Map<*, *>
        val codiceAlimentazione = if (etichettaAlimentazione.isEmpty()) {
            null
        } else {
            mappa?.get(etichettaAlimentazione) as? String
        }
        if (etichettaAlimentazione.isNotEmpty() && codiceAlimentazione == null) {
            val messaggio = getString(R.string.veicolo_alimentazione_non_valida)
            mostraErrore(messaggio)
            return
        }

        if (veicoloId > 0) {
            when (val esito = repository.aggiornaVeicolo(
                veicoloId = veicoloId,
                targa = targa,
                marca = binding.marca.text?.toString(),
                modello = binding.modello.text?.toString(),
                anno = parseKm(binding.anno.text?.toString()),
                vin = binding.vin.text?.toString(),
                colore = binding.colore.text?.toString(),
                alimentazione = codiceAlimentazione,
                kmAttuale = km
            )) {
                EsitoModificaVeicolo.Ok ->
                    requireActivity().supportFragmentManager.popBackStack()

                EsitoModificaVeicolo.TargaDuplicata -> {
                    val messaggio = getString(R.string.veicolo_targa_gia_presente)
                    binding.campoTarga.error = messaggio
                    mostraErrore(messaggio)
                }
                EsitoModificaVeicolo.TargaNonValida -> {
                    val messaggio = getString(R.string.veicolo_targa_obbligatoria)
                    binding.campoTarga.error = messaggio
                    mostraErrore(messaggio)
                }
                is EsitoModificaVeicolo.KmSottoInterventi -> {
                    val messaggio = getString(
                        R.string.veicolo_km_sotto_interventi,
                        formattaKm(esito.km)
                    )
                    binding.campoKm.error = messaggio
                    mostraErrore(messaggio)
                }
                EsitoModificaVeicolo.NonTrovato ->
                    requireActivity().supportFragmentManager.popBackStack()
            }
            return
        }

        // Nuovo veicolo LOCALE: nessuna rete, nessun account (D55).
        val esito = repository.aggiungiVeicolo(
            targa = targa,
            marca = binding.marca.text?.toString(),
            modello = binding.modello.text?.toString(),
            anno = parseKm(binding.anno.text?.toString()),
            vin = binding.vin.text?.toString(),
            colore = binding.colore.text?.toString(),
            alimentazione = codiceAlimentazione,
            kmAttuale = km
        )

        if (esito == null) {
            binding.campoTarga.error = getString(R.string.veicolo_targa_gia_presente)
            mostraErrore(getString(R.string.veicolo_targa_gia_presente))
            return
        }

        (activity as? MainActivity)?.entraNellApp()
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

        fun nuovo(): NuovoVeicoloFragment = NuovoVeicoloFragment()

        fun modifica(veicoloId: Long): NuovoVeicoloFragment =
            NuovoVeicoloFragment().apply {
                arguments = Bundle().apply { putLong(ARG_VEICOLO, veicoloId) }
            }
    }
}
