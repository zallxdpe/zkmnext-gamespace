package com.zallxdpe.fpsfloat

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.zallxdpe.fpsfloat.databinding.ItemAppPickerBinding

/** Daftar aplikasi pada dialog pemilih (bisa difilter lewat kolom cari). */
class AppPickerAdapter(
    private val onClick: (AppEntry) -> Unit,
) : RecyclerView.Adapter<AppPickerAdapter.VH>() {

    private var all: List<AppEntry> = emptyList()
    private var shown: List<AppEntry> = emptyList()

    fun submit(list: List<AppEntry>) {
        all = list
        shown = list
        @Suppress("NotifyDataSetChanged")
        notifyDataSetChanged()
    }

    fun filter(query: String) {
        val q = query.trim().lowercase()
        shown = if (q.isEmpty()) all else all.filter {
            it.label.lowercase().contains(q) || it.pkg.lowercase().contains(q)
        }
        @Suppress("NotifyDataSetChanged")
        notifyDataSetChanged()
    }

    fun isEmpty(): Boolean = shown.isEmpty()

    class VH(val b: ItemAppPickerBinding) : RecyclerView.ViewHolder(b.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(ItemAppPickerBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun getItemCount(): Int = shown.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val e = shown[position]
        holder.b.tvName.text = e.label
        holder.b.tvPkg.text = e.pkg
        AppIcons.bind(holder.b.ivIcon, e.icon)
        holder.b.root.setOnClickListener { onClick(e) }
    }
}
