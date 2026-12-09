package net.officineitalia.app.ui.home

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import net.officineitalia.app.R
import net.officineitalia.app.data.local.VeicoloLocale
import net.officineitalia.app.databinding.RigaVeicoloBinding
import net.officineitalia.app.util.formattaKm
import net.officineitalia.app.util.formattaTarga

/**
 * Elenco veicoli dal DB locale (D55).
 * Il badge distingue ciò che vive solo sul telefono da ciò che è collegato.
 */
class VeicoloAdapter(
    private val onClick: (VeicoloLocale) -> Unit
) : ListAdapter<VeicoloLocale, VeicoloAdapter.Holder>(Diff) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val binding = RigaVeicoloBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return Holder(binding)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.bind(getItem(position), onClick)
    }

    class Holder(private val binding: RigaVeicoloBinding) : RecyclerView.ViewHolder(binding.root) {

        fun bind(veicolo: VeicoloLocale, onClick: (VeicoloLocale) -> Unit) {
            binding.targa.text = formattaTarga(veicolo.targa)
            binding.vettura.text = listOfNotNull(veicolo.marca, veicolo.modello)
                .joinToString(" ").ifBlank { "Veicolo" }

            val km = formattaKm(veicolo.kmAttuale)
            binding.km.text = if (km != null) "$km km" else null
            binding.km.visibility = if (km != null) View.VISIBLE else View.GONE
            binding.punto.visibility = View.GONE
            binding.scadenza.visibility = View.GONE

            // Stato del legame: locale o collegato (D55).
            binding.avvisoRichiamo.setText(
                if (veicolo.collegato) R.string.veicolo_collegato_badge
                else R.string.veicolo_locale_badge
            )
            binding.avvisoRichiamo.visibility = View.VISIBLE
            if (veicolo.collegato) {
                binding.avvisoRichiamo.setTextColor(binding.root.context.getColor(R.color.ok_500))
                binding.avvisoRichiamo.setBackgroundResource(R.drawable.bg_badge_ok)
            } else {
                binding.avvisoRichiamo.setTextColor(binding.root.context.getColor(R.color.warn_500))
                binding.avvisoRichiamo.setBackgroundResource(R.drawable.bg_badge_warn)
            }

            binding.root.setOnClickListener { onClick(veicolo) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<VeicoloLocale>() {
        override fun areItemsTheSame(oldItem: VeicoloLocale, newItem: VeicoloLocale): Boolean =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: VeicoloLocale, newItem: VeicoloLocale): Boolean =
            oldItem == newItem
    }
}
