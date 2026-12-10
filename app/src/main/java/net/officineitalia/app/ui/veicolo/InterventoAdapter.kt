package net.officineitalia.app.ui.veicolo

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import net.officineitalia.app.R
import net.officineitalia.app.data.local.InterventoLocale
import net.officineitalia.app.databinding.RigaInterventoBinding
import net.officineitalia.app.util.formattaEuro
import net.officineitalia.app.util.giornoBreve
import net.officineitalia.app.util.meseAnno
import net.officineitalia.app.util.parseData

/**
 * Timeline degli interventi dal DB locale (D55).
 *
 * Tutti gli interventi qui sono dell'utente: quelli dell'officina arriveranno
 * con la sincronizzazione e saranno etichettati di conseguenza (M6).
 */
class InterventoAdapter(
    private val onModifica: (InterventoLocale) -> Unit = {},
    private val onElimina: (InterventoLocale) -> Unit = {}
) : ListAdapter<InterventoLocale, InterventoAdapter.Holder>(Diff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val binding = RigaInterventoBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return Holder(binding)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.bind(getItem(position), onModifica, onElimina)
    }

    class Holder(private val binding: RigaInterventoBinding) : RecyclerView.ViewHolder(binding.root) {

        fun bind(
            intervento: InterventoLocale,
            onModifica: (InterventoLocale) -> Unit,
            onElimina: (InterventoLocale) -> Unit
        ) {
            val data = parseData(intervento.dataIntervento)
            binding.giorno.text = giornoBreve(intervento.dataIntervento) ?: "—"
            binding.anno.text = data?.year?.toString().orEmpty()

            binding.origine.setText(
                when (intervento.fonte) {
                    "officina" -> R.string.veicolo_fonte_officina
                    "cliente" -> R.string.veicolo_fonte_cliente
                    else -> R.string.veicolo_fonte_manuale
                }
            )

            val totale = intervento.operazioni.mapNotNull { it.costo }.sum()
            val costo = formattaEuro(totale.takeIf { it > 0 })
            binding.costo.text = costo.orEmpty()
            binding.costo.visibility = if (costo != null) View.VISIBLE else View.GONE

            binding.operazioni.text = intervento.operazioni
                .mapNotNull { it.descrizione.takeIf { d -> d.isNotBlank() } }
                .joinToString(" · ")

            binding.luogo.text = null
            binding.luogo.visibility = View.GONE

            val mese = meseAnno(intervento.dataRichiamo)
            val kmR = intervento.kmRichiamo
            val testoRichiamo = when {
                mese != null && kmR != null -> "Richiamo entro $mese oppure $kmR km"
                mese != null -> "Richiamo entro $mese"
                kmR != null -> "Richiamo a $kmR km"
                else -> null
            }
            binding.richiamo.text = testoRichiamo.orEmpty()
            binding.richiamo.visibility = if (testoRichiamo != null) View.VISIBLE else View.GONE

            val modificabile = intervento.fonte == "cliente"
            binding.azioni.visibility = if (modificabile) View.VISIBLE else View.GONE
            binding.azioneModifica.setOnClickListener { onModifica(intervento) }
            binding.azioneElimina.setOnClickListener { onElimina(intervento) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<InterventoLocale>() {
        override fun areItemsTheSame(oldItem: InterventoLocale, newItem: InterventoLocale): Boolean =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: InterventoLocale, newItem: InterventoLocale): Boolean =
            oldItem == newItem
    }
}
