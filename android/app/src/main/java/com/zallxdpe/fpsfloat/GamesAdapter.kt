package com.zallxdpe.fpsfloat

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.zallxdpe.fpsfloat.databinding.ItemGameBinding

/** Daftar game di kartu Launch Game. */
class GamesAdapter(
    private val onClick: (AppEntry) -> Unit,
    private val onDelete: (AppEntry) -> Unit,
) : RecyclerView.Adapter<GamesAdapter.VH>() {

    private var items: List<AppEntry> = emptyList()

    fun submit(list: List<AppEntry>) {
        items = list
        @Suppress("NotifyDataSetChanged")
        notifyDataSetChanged()
    }

    class VH(val b: ItemGameBinding) : RecyclerView.ViewHolder(b.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(ItemGameBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val e = items[position]
        holder.b.tvName.text = e.label
        holder.b.tvPkg.text = e.pkg
        AppIcons.bind(holder.b.ivIcon, e.icon)
        holder.b.root.setOnClickListener { onClick(e) }
        holder.b.btnDelete.setOnClickListener { onDelete(e) }
    }
}
