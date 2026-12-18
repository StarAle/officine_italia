package net.officineitalia.app.ui.veicolo

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import net.officineitalia.app.R
import net.officineitalia.app.data.local.ScadenzaLocale
import net.officineitalia.app.databinding.RigaScadenzaBinding
import net.officineitalia.app.domain.Scadenze
import net.officineitalia.app.domain.TipiScadenza
import net.officineitalia.app.util.formattaKm
import net.officineitalia.app.util.giorniDaOggi
import net.officineitalia.app.util.giornoBreve
import net.officineitalia.app.util.parseData

/**
 * Timeline delle scadenze personali (bollo, assicurazione, revisione…).
 *
 * Lo stato è calcolato dalla data: scaduta, in scadenza entro 30 giorni, ok.
 */
class ScadenzaAdapter(
    private val onModifica: (ScadenzaLocale) -> Unit = {},
    private val onElimina: (ScadenzaLocale) -> Unit = {},
    private val onRinnova: (ScadenzaLocale) -> Unit = {}
) : ListAdapter<ScadenzaLocale, ScadenzaAdapter.Holder>(Diff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val binding = RigaScadenzaBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return Holder(binding)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.bind(getItem(position), onModifica, onElimina, onRinnova)
    }

    class Holder(private val binding: RigaScadenzaBinding) : RecyclerView.ViewHolder(binding.root) {

        fun bind(
            scadenza: ScadenzaLocale,
            onModifica: (ScadenzaLocale) -> Unit,
            onElimina: (ScadenzaLocale) -> Unit,
            onRinnova: (ScadenzaLocale) -> Unit
        ) {
            val data = parseData(scadenza.dataScadenza)
            binding.giorno.text = giornoBreve(scadenza.dataScadenza) ?: "—"
            binding.anno.text = data?.year?.toString().orEmpty()

            binding.tipo.text = TipiScadenza.etichetta(scadenza.tipo)
                ?: scadenza.tipo.replaceFirstChar { it.uppercase() }

            val giorni = giorniDaOggi(scadenza.dataScadenza)
            val contesto = binding.root.context
            when {
                scadenza.stato != "attiva" -> {
                    binding.stato.setText(R.string.scadenza_completata)
                    binding.stato.setTextColor(contesto.getColor(R.color.ink_400))
                    binding.stato.setBackgroundResource(R.drawable.bg_badge_neutral)
                }
                giorni == null -> {
                    binding.stato.visibility = View.GONE
                }
                giorni < 0 -> {
                    binding.stato.setText(R.string.scadenza_scaduta)
                    binding.stato.setTextColor(contesto.getColor(R.color.red_500))
                    binding.stato.setBackgroundResource(R.drawable.bg_badge_red)
                }
                giorni <= 30 -> {
                    binding.stato.setText(R.string.scadenza_imminente)
                    binding.stato.setTextColor(contesto.getColor(R.color.warn_500))
                    binding.stato.setBackgroundResource(R.drawable.bg_badge_warn)
                }
                else -> {
                    binding.stato.setText(R.string.scadenza_ok)
                    binding.stato.setTextColor(contesto.getColor(R.color.ok_500))
                    binding.stato.setBackgroundResource(R.drawable.bg_badge_ok)
                }
            }
            binding.stato.visibility =
                if (giorni == null && scadenza.stato == "attiva") View.GONE else View.VISIBLE

            val descrizione = scadenza.descrizione.orEmpty().trim()
            binding.descrizione.text = descrizione
            binding.descrizione.visibility = if (descrizione.isEmpty()) View.GONE else View.VISIBLE

            binding.ricorrenza.text = Scadenze.descrizionePromemoria(
                scadenza.ricorrenzaMesi,
                scadenza.avvisiGiorni
            )

            val km = formattaKm(scadenza.kmScadenza)
            binding.km.text = km?.let { binding.root.context.getString(R.string.scadenza_km_riga, it) }
            binding.km.visibility = if (km != null) View.VISIBLE else View.GONE

            // Le scadenze passate si possono eliminare, non modificare.
            val modificabile = Scadenze.modificabile(scadenza.dataScadenza, scadenza.stato)
            binding.azioneModifica.visibility = if (modificabile) View.VISIBLE else View.GONE
            binding.azioneModifica.setOnClickListener { onModifica(scadenza) }
            binding.azioneElimina.setOnClickListener { onElimina(scadenza) }

            val rinnovabile = Scadenze.daRinnovare(
                scadenza.dataScadenza,
                scadenza.ricorrenzaMesi,
                scadenza.stato
            )
            binding.azioneRinnova.visibility = if (rinnovabile) View.VISIBLE else View.GONE
            binding.azioneRinnova.setOnClickListener { onRinnova(scadenza) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<ScadenzaLocale>() {
        override fun areItemsTheSame(oldItem: ScadenzaLocale, newItem: ScadenzaLocale): Boolean =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: ScadenzaLocale, newItem: ScadenzaLocale): Boolean =
            oldItem == newItem
    }
}
