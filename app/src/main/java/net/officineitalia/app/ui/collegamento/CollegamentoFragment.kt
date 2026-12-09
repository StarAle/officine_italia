package net.officineitalia.app.ui.collegamento

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import net.officineitalia.app.OfficineApp
import net.officineitalia.app.R
import net.officineitalia.app.data.api.ApiResult
import net.officineitalia.app.databinding.FragmentCollegamentoBinding
import net.officineitalia.app.ui.MainActivity
import net.officineitalia.app.util.formattaTarga
import kotlinx.coroutines.launch

/**
 * Collegamento con un'officina (D55).
 *
 * Due passi espliciti: prima si **verifica** il codice (e l'app mostra quale
 * targa verrà caricata), poi si **collega**. Così l'utente sa esattamente
 * cosa sta uscendo dal telefono prima che accada.
 */
class CollegamentoFragment : Fragment() {

    private var _binding: FragmentCollegamentoBinding? = null
    private val binding get() = _binding!!
    private val repository get() = (requireActivity().application as OfficineApp).repository

    private var targaVerificata: String? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentCollegamentoBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.btnIndietro.setOnClickListener {
            requireActivity().supportFragmentManager.popBackStack()
        }
        binding.btnVerifica.setOnClickListener { verifica() }
        binding.btnCollega.setOnClickListener { collega() }
    }

    private fun verifica() {
        val codice = binding.codice.text?.toString()?.trim().orEmpty()
        val email = binding.email.text?.toString()?.trim().orEmpty()

        binding.campoCodice.error = null
        binding.campoEmail.error = null
        hideErrore()
        hideConferma()

        if (codice.isEmpty()) {
            binding.campoCodice.error = getString(R.string.collegamento_codice)
            return
        }
        if (email.isEmpty() || !email.contains('@')) {
            binding.campoEmail.error = getString(R.string.login_email)
            return
        }

        setCaricamento(true)
        lifecycleScope.launch {
            when (val esito = repository.verificaCodice(codice, email)) {
                is ApiResult.Ok -> {
                    targaVerificata = esito.value.targa
                    mostraRiepilogo(esito.value.targa, esito.value.nome, esito.value.cognome)
                }
                is ApiResult.Errore -> mostraErrore(esito.message)
                ApiResult.Rete -> mostraErrore(getString(R.string.errore_rete))
                ApiResult.NonAutenticato -> mostraErrore(getString(R.string.errore_generico))
            }
            setCaricamento(false)
        }
    }

    private fun mostraRiepilogo(targa: String, nome: String?, cognome: String?) {
        binding.riepilogo.visibility = View.VISIBLE
        binding.btnCollega.visibility = View.VISIBLE
        binding.targaRiepilogo.text = formattaTarga(targa)

        val cliente = listOfNotNull(cognome, nome).joinToString(" ").trim()
        binding.clienteRiepilogo.text = cliente
        binding.clienteRiepilogo.visibility = if (cliente.isEmpty()) View.GONE else View.VISIBLE

        binding.dettaglioRiepilogo.text = getString(
            if (repository.veicoloLocale(targa) == null) {
                R.string.collegamento_dettaglio_nuovo
            } else {
                R.string.collegamento_dettaglio
            }
        )
    }

    private fun collega() {
        val targa = targaVerificata ?: return
        val codice = binding.codice.text?.toString()?.trim().orEmpty()
        val email = binding.email.text?.toString()?.trim().orEmpty()

        hideErrore()
        setCaricamento(true)

        lifecycleScope.launch {
            when (val esito = repository.collega(codice, email, targa)) {
                is ApiResult.Ok -> {
                    val importati = esito.value.interventiImportati
                    val scartati = esito.value.interventiScartati
                    val messaggio = if (esito.value.veicoloCreato) {
                        getString(R.string.collegamento_fatto_nuovo)
                    } else {
                        getString(R.string.collegamento_fatto, importati) +
                            if (scartati > 0) " " + getString(R.string.collegamento_scartati, scartati) else ""
                    }
                    mostraConferma(messaggio)
                    // Dopo il successo il riquadro e il pulsante non servono più.
                    binding.btnCollega.visibility = View.GONE
                    binding.riepilogo.visibility = View.GONE
                    binding.btnVerifica.isEnabled = false
                    binding.codice.isEnabled = false
                    binding.email.isEnabled = false
                    // Sincronizza subito eventuali interventi rimasti in coda.
                    repository.sincronizza()
                }
                is ApiResult.Errore -> {
                    esito.fields["codice"]?.let { binding.campoCodice.error = it }
                    esito.fields["email"]?.let { binding.campoEmail.error = it }
                    mostraErrore(esito.message)
                }
                ApiResult.Rete -> mostraErrore(getString(R.string.errore_rete))
                ApiResult.NonAutenticato -> mostraErrore(getString(R.string.errore_generico))
            }
            setCaricamento(false)
        }
    }

    private fun setCaricamento(attivo: Boolean) {
        binding.progresso.visibility = if (attivo) View.VISIBLE else View.GONE
        binding.btnVerifica.isEnabled = !attivo
        binding.btnCollega.isEnabled = !attivo
    }

    private fun mostraErrore(testo: String) {
        binding.errore.text = testo
        binding.errore.visibility = View.VISIBLE
    }

    private fun hideErrore() {
        binding.errore.visibility = View.GONE
    }

    private fun mostraConferma(testo: String) {
        binding.conferma.text = testo
        binding.conferma.visibility = View.VISIBLE
    }

    private fun hideConferma() {
        binding.conferma.visibility = View.GONE
        binding.riepilogo.visibility = View.GONE
        binding.btnCollega.visibility = View.GONE
        targaVerificata = null
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
