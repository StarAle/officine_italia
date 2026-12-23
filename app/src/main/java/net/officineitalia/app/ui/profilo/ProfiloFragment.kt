package net.officineitalia.app.ui.profilo

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import net.officineitalia.app.BuildConfig
import net.officineitalia.app.OfficineApp
import net.officineitalia.app.R
import net.officineitalia.app.databinding.FragmentProfiloBinding
import net.officineitalia.app.ui.MainActivity
import kotlinx.coroutines.launch

/**
 * Profilo: identità, backup, eliminazione account e scollegamento.
 */
class ProfiloFragment : Fragment() {

    private var _binding: FragmentProfiloBinding? = null
    private val binding get() = _binding!!
    private val repository get() = (requireActivity().application as OfficineApp).repository

    private companion object {
        const val PRIVACY_URL = "https://officineitalia.net/privacy"
    }

    /**
     * Esportazione: il file lo sceglie l'utente con il selettore di sistema
     * (Storage Access Framework). Nessun permesso di archiviazione: l'app
     * scrive solo dove l'utente indica.
     */
    private val salvaFile = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        scriviEsportazione(uri)
    }

    /** Importazione: si legge solo il file scelto, senza copiarlo. */
    private val apriFile = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        leggiImportazione(uri)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentProfiloBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.btnCollega.setOnClickListener {
            (activity as? MainActivity)?.mostraCollegamento()
        }
        binding.btnEsci.setOnClickListener { confermaUscita() }
        binding.btnEliminaAccount.setOnClickListener { confermaEliminazioneAccount() }
        binding.rigaEsporta.setOnClickListener {
            salvaFile.launch(nomeFileEsportazione())
        }
        binding.rigaImporta.setOnClickListener {
            // I provider dichiarano i JSON in modi diversi (application/json,
            // text/plain, application/octet-stream): si accetta ciò che arriva
            // e la validazione vera la fa LibrettoJson.
            apriFile.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
        }
        binding.rigaPrivacy.setOnClickListener { apriUrl(PRIVACY_URL) }
    }

    /** Link alla privacy policy: richiesto da Google Play anche dentro l'app. */
    private fun apriUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: Exception) {
            avviso(getString(R.string.profilo_privacy_errore))
        }
    }

    // ------------------------------------------------------ export / import

    private fun nomeFileEsportazione(): String {
        val data = java.time.LocalDate.now().toString()
        return "officineitalia-libretto-$data.json"
    }

    private fun scriviEsportazione(uri: Uri) {
        lifecycleScope.launch {
            val esito = withContext(Dispatchers.IO) {
                try {
                    val json = repository.esportaJson(BuildConfig.VERSION_NAME)
                    requireContext().contentResolver.openOutputStream(uri)?.use { flusso ->
                        flusso.write(json.toByteArray(Charsets.UTF_8))
                    } ?: return@withContext false
                    true
                } catch (e: Exception) {
                    false
                }
            }
            avviso(
                if (esito) getString(R.string.profilo_esporta_fatto)
                else getString(R.string.profilo_esporta_fallito)
            )
        }
    }

    private fun leggiImportazione(uri: Uri) {
        lifecycleScope.launch {
            val testo = withContext(Dispatchers.IO) {
                try {
                    requireContext().contentResolver.openInputStream(uri)?.use { flusso ->
                        // Difesa: oltre 5 MB non è un libretto, e non va letto tutto.
                        // (readNBytes è API 33: si legge a blocchi con un tetto.)
                        val limite = 5 * 1024 * 1024
                        val accumulatore = java.io.ByteArrayOutputStream()
                        val blocco = ByteArray(16 * 1024)
                        var totale = 0
                        while (true) {
                            val letti = flusso.read(blocco)
                            if (letti < 0) break
                            totale += letti
                            if (totale > limite) return@withContext null
                            accumulatore.write(blocco, 0, letti)
                        }
                        String(accumulatore.toByteArray(), Charsets.UTF_8)
                    }
                } catch (e: Exception) {
                    null
                }
            }

            if (testo == null) {
                avviso(getString(R.string.profilo_importa_fallito))
                return@launch
            }

            when (val esito = repository.importaJson(testo)) {
                is net.officineitalia.app.data.LibrettoRepository.Importazione.Rifiutata ->
                    avviso(getString(R.string.profilo_importa_rifiutato, esito.motivo))

                is net.officineitalia.app.data.LibrettoRepository.Importazione.Fatto -> {
                    val r = esito.esito
                    if (r.vuoto && r.veicoliCreati == 0 && r.veicoliAggiornati == 0 &&
                        r.interventiDuplicati == 0 && r.veicoliCollegatiSaltati == 0 &&
                        r.scadenzeImportate == 0 && r.scadenzeDuplicati == 0 &&
                        r.scadenzeScartate == 0
                    ) {
                        avviso(getString(R.string.profilo_importa_nulla))
                    } else {
                        val veicoli = testoPlurale(
                            R.plurals.profilo_importa_veicoli,
                            r.veicoliCreati + r.veicoliAggiornati
                        )
                        val interventi = testoPlurale(
                            R.plurals.profilo_importa_interventi,
                            r.interventiImportati
                        )
                        val scadenze = testoPlurale(
                            R.plurals.profilo_importa_scadenze,
                            r.scadenzeImportate
                        )
                        val dettagli = buildList {
                            if (r.interventiDuplicati > 0) {
                                add(testoPlurale(R.plurals.profilo_importa_duplicati, r.interventiDuplicati))
                            }
                            if (r.interventiScartati > 0) {
                                add(testoPlurale(R.plurals.profilo_importa_scartati, r.interventiScartati))
                            }
                            if (r.scadenzeDuplicati > 0) {
                                add(testoPlurale(R.plurals.profilo_importa_scadenze_duplicate, r.scadenzeDuplicati))
                            }
                            if (r.scadenzeScartate > 0) {
                                add(testoPlurale(R.plurals.profilo_importa_scadenze_scartate, r.scadenzeScartate))
                            }
                            if (r.veicoliCollegatiSaltati > 0) {
                                add(testoPlurale(R.plurals.profilo_importa_collegati, r.veicoliCollegatiSaltati))
                            }
                        }
                        avviso(
                            if (dettagli.isEmpty()) {
                                getString(R.string.profilo_importa_fatto, veicoli, interventi, scadenze)
                            } else {
                                getString(
                                    R.string.profilo_importa_fatto_parziale,
                                    veicoli,
                                    interventi,
                                    scadenze,
                                    dettagli.joinToString(", ")
                                )
                            }
                        )
                    }
                    aggiorna()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null) aggiorna()
    }

    private fun aggiorna() {
        val collegato = repository.collegato
        val nome = repository.nomeCompleto().ifBlank {
            if (collegato) getString(R.string.app_name) else getString(R.string.profilo_tu)
        }
        binding.nome.text = nome
        binding.iniziali.text = iniziali(nome)

        if (collegato) {
            binding.email.text = repository.emailCollegata().orEmpty()
            binding.email.visibility =
                if (repository.emailCollegata().isNullOrBlank()) View.GONE else View.VISIBLE
            binding.statoLibretto.setText(R.string.profilo_collegato)
            binding.statoLibretto.setTextColor(binding.root.context.getColor(R.color.ok_500))
            binding.statoLibretto.setBackgroundResource(R.drawable.bg_badge_ok)
            binding.btnCollega.visibility = View.GONE
            binding.btnEsci.visibility = View.VISIBLE
            binding.btnEsci.setText(R.string.profilo_scollega)
            binding.btnEliminaAccount.visibility = View.VISIBLE
        } else {
            binding.email.visibility = View.GONE
            binding.statoLibretto.setText(R.string.profilo_non_collegato)
            binding.statoLibretto.setTextColor(binding.root.context.getColor(R.color.warn_500))
            binding.statoLibretto.setBackgroundResource(R.drawable.bg_badge_warn)
            binding.btnCollega.visibility = View.VISIBLE
            // Senza account non c'è un legame da sciogliere.
            binding.btnEsci.visibility = View.GONE
            binding.btnEliminaAccount.visibility = View.GONE
        }

        binding.versione.text = getString(R.string.profilo_versione, BuildConfig.VERSION_NAME)
    }

    private fun iniziali(nome: String): String {
        val parti = nome.split(" ").filter { it.isNotBlank() }
        return parti.take(2).mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("")
            .ifBlank { "?" }
    }

    private fun confermaUscita() {
        val dialogo = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.profilo_scollega)
            .setMessage(R.string.profilo_scollega_conferma)
            .setNegativeButton(R.string.azione_annulla, null)
            .setPositiveButton(R.string.profilo_scollega, null)
            .create()

        dialogo.setOnShowListener {
            val pulsante = dialogo.getButton(AlertDialog.BUTTON_POSITIVE)
            pulsante.setOnClickListener {
                pulsante.isEnabled = false
                lifecycleScope.launch {
                    when (val esito = repository.scollega()) {
                        is net.officineitalia.app.data.api.ApiResult.Ok -> {
                            dialogo.dismiss()
                            aggiorna()
                            avviso(getString(R.string.profilo_scollega_fatto))
                        }
                        is net.officineitalia.app.data.api.ApiResult.Errore -> {
                            pulsante.isEnabled = true
                            avviso(esito.message)
                        }
                        net.officineitalia.app.data.api.ApiResult.Rete -> {
                            pulsante.isEnabled = true
                            avviso(getString(R.string.errore_rete))
                        }
                        net.officineitalia.app.data.api.ApiResult.NonAutenticato -> {
                            dialogo.dismiss()
                            aggiorna()
                            avviso(getString(R.string.profilo_scollega_fatto))
                        }
                    }
                }
            }
        }
        dialogo.show()
    }

    private fun confermaEliminazioneAccount() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.profilo_elimina_account)
            .setMessage(R.string.profilo_elimina_account_conferma)
            .setNegativeButton(R.string.azione_annulla, null)
            .setPositiveButton(R.string.profilo_elimina_account) { _, _ ->
                lifecycleScope.launch {
                    when (val esito = repository.eliminaAccount()) {
                        is net.officineitalia.app.data.api.ApiResult.Ok -> {
                            aggiorna()
                            avviso(getString(R.string.profilo_elimina_account_fatto))
                        }
                        is net.officineitalia.app.data.api.ApiResult.Errore ->
                            avviso(esito.message)
                        net.officineitalia.app.data.api.ApiResult.Rete ->
                            avviso(getString(R.string.errore_rete))
                        net.officineitalia.app.data.api.ApiResult.NonAutenticato ->
                            avviso(getString(R.string.profilo_elimina_account_fallito))
                    }
                }
            }
            .show()
    }

    private fun testoPlurale(id: Int, quantita: Int): String =
        resources.getQuantityString(id, quantita, quantita)

    private fun avviso(testo: String) {
        com.google.android.material.snackbar.Snackbar
            .make(binding.root, testo, com.google.android.material.snackbar.BaseTransientBottomBar.LENGTH_LONG)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
