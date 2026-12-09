package net.officineitalia.app.ui.richiami

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import net.officineitalia.app.R
import net.officineitalia.app.databinding.RigaRichiamoBinding
import net.officineitalia.app.databinding.RigaSezioneBinding
import net.officineitalia.app.domain.RichiamoCalcolato
import net.officineitalia.app.util.formattaData
import net.officineitalia.app.util.formattaKm
import net.officineitalia.app.util.formattaTarga

/**
 * Elenco dei richiami: sezioni "Da effettuare", "Ignorati" e "In programma".
 */
class RichiamiAdapter(
    private val contesto: Context,
    private val apriVeicolo: (Long) -> Unit,
    private val cambiaIgnorato: (RichiamoCalcolato) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private sealed class Elemento {
        data class Sezione(val titolo: String) : Elemento()
        data class Voce(val richiamo: RichiamoCalcolato) : Elemento()
    }

    private val elementi = mutableListOf<Elemento>()

    fun submit(richiami: List<RichiamoCalcolato>) {
        elementi.clear()

        val dovuti = richiami.filter { it.dovuto && !it.ignorato }
        val ignorati = richiami.filter { it.dovuto && it.ignorato }
        val futuri = richiami.filter { !it.dovuto }

        if (dovuti.isNotEmpty()) {
            elementi.add(Elemento.Sezione(contesto.getString(R.string.richiami_dovuti)))
            dovuti.forEach { elementi.add(Elemento.Voce(it)) }
        }
        if (ignorati.isNotEmpty()) {
            elementi.add(Elemento.Sezione(contesto.getString(R.string.richiami_sezione_ignorati)))
            ignorati.forEach { elementi.add(Elemento.Voce(it)) }
        }
        if (futuri.isNotEmpty()) {
            elementi.add(Elemento.Sezione(contesto.getString(R.string.richiami_futuri)))
            futuri.forEach { elementi.add(Elemento.Voce(it)) }
        }

        notifyDataSetChanged()
    }

    override fun getItemViewType(position: Int): Int =
        if (elementi[position] is Elemento.Sezione) TIPO_SEZIONE else TIPO_VOCE

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)

        return if (viewType == TIPO_SEZIONE) {
            SezioneHolder(RigaSezioneBinding.inflate(inflater, parent, false))
        } else {
            VoceHolder(RigaRichiamoBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val elemento = elementi[position]) {
            is Elemento.Sezione -> (holder as SezioneHolder).bind(elemento.titolo)
            is Elemento.Voce -> (holder as VoceHolder).bind(elemento.richiamo)
        }
    }

    override fun getItemCount(): Int = elementi.size

    private class SezioneHolder(
        private val binding: RigaSezioneBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(titolo: String) {
            binding.titolo.text = titolo.uppercase()
        }
    }

    private inner class VoceHolder(
        private val binding: RigaRichiamoBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(richiamo: RichiamoCalcolato) {
            binding.targa.text = formattaTarga(richiamo.targa)
            binding.veicolo.text = richiamo.veicolo
            binding.descrizione.text = richiamo.descrizione

            val parti = mutableListOf<String>()
            richiamo.dataRichiamo?.let {
                parti.add(contesto.getString(R.string.richiami_entro_il, formattaData(it)))
            }
            richiamo.kmRichiamo?.let {
                parti.add(contesto.getString(R.string.richiami_a_km, formattaKm(it)))
            }
            binding.dettaglio.text = parti.joinToString(" · ")

            binding.stato.visibility = if (richiamo.ignorato) View.VISIBLE else View.GONE
            binding.btnIgnora.setText(
                if (richiamo.ignorato) R.string.richiami_ripristina else R.string.richiami_ignora
            )

            binding.root.setOnClickListener { apriVeicolo(richiamo.veicoloLocaleId) }
            binding.btnIgnora.setOnClickListener { cambiaIgnorato(richiamo) }
        }
    }

    private companion object {
        const val TIPO_SEZIONE = 0
        const val TIPO_VOCE = 1
    }
}
