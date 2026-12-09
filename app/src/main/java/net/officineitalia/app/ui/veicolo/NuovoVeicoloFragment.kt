package net.officineitalia.app.ui.veicolo

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.fragment.app.Fragment
import net.officineitalia.app.OfficineApp
import net.officineitalia.app.R
import net.officineitalia.app.databinding.FragmentNuovoVeicoloBinding
import net.officineitalia.app.ui.MainActivity
import net.officineitalia.app.util.parseKm

/**
 * Rivendicazione di un veicolo personale (D51).
 *
 * Solo la targa è obbligatoria: gli altri dati servono a rendere il libretto
 * utile fin da subito. Se la targa esiste già nel sistema il server risponde
 * 422 e spieghiamo che serve la validazione di un'officina.
 */
class NuovoVeicoloFragment : Fragment() {

    private var _binding: FragmentNuovoVeicoloBinding? = null
    private val binding get() = _binding!!
    private val repository get() = (requireActivity().application as OfficineApp).repository

    private val alimentazioni = listOf(
        "benzina" to "Benzina",
        "diesel" to "Diesel",
        "gpl" to "GPL",
        "metano" to "Metano",
        "ibrida" to "Ibrida",
        "elettrica" to "Elettrica",
        "altro" to "Altro"
    )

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
        binding.alimentazione.tag = alimentazioni.associate { it.second to it.first }

        binding.btnSalva.setOnClickListener { salva() }
    }

    private fun salva() {
        hideErrore()
        binding.campoTarga.error = null

        val targa = binding.targa.text?.toString()?.trim().orEmpty()
        if (targa.isEmpty()) {
            binding.campoTarga.error = getString(R.string.veicolo_targa_obbligatoria)
            return
        }

        val etichettaAlimentazione = binding.alimentazione.text?.toString()?.trim().orEmpty()
        val mappa = binding.alimentazione.tag as? Map<*, *>
        val codiceAlimentazione = etichettaAlimentazione.takeIf { it.isNotEmpty() }?.let {
            mappa?.get(it) as? String ?: it.lowercase()
        }

        // Salvataggio LOCALE (D55): l'app funziona senza account e senza rete.
        val esito = repository.aggiungiVeicolo(
            targa = targa,
            marca = binding.marca.text?.toString(),
            modello = binding.modello.text?.toString(),
            anno = parseKm(binding.anno.text?.toString()),
            vin = binding.vin.text?.toString(),
            colore = binding.colore.text?.toString(),
            alimentazione = codiceAlimentazione
        )

        if (esito == null) {
            binding.campoTarga.error = getString(R.string.veicolo_targa_gia_presente)
            mostraErrore(getString(R.string.veicolo_targa_gia_presente))
            return
        }

        (activity as? MainActivity)?.entraNellApp()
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
        _binding = null
    }
}
