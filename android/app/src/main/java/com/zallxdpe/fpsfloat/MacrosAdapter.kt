package com.zallxdpe.fpsfloat

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.zallxdpe.fpsfloat.databinding.ItemMacroBinding

/** Daftar makro di kartu Makro & Keymapper. */
class MacrosAdapter(
    private val onEdit: (Macro) -> Unit,
    private val onDelete: (Macro) -> Unit,
) : RecyclerView.Adapter<MacrosAdapter.VH>() {

    private var items: List<Macro> = emptyList()

    fun submit(list: List<Macro>) {
        items = list
        @Suppress("NotifyDataSetChanged")
        notifyDataSetChanged()
    }

    class VH(val b: ItemMacroBinding) : RecyclerView.ViewHolder(b.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(ItemMacroBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val m = items[position]
        holder.b.tvInitial.text = m.label.trim().take(1).uppercase().ifEmpty { "M" }
        holder.b.tvName.text = m.label
        holder.b.tvSummary.text = m.summary()
        holder.b.root.setOnClickListener { onEdit(m) }
        holder.b.btnEdit.setOnClickListener { onEdit(m) }
        holder.b.btnDelete.setOnClickListener { onDelete(m) }
    }
}
