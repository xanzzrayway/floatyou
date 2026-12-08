package com.floatyou.app

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.color.MaterialColors

class AppAdapter(
    private var items: List<AppItem>,
    private val onClick: (AppItem) -> Unit,
    private val onRemove: ((AppItem) -> Unit)? = null
) : RecyclerView.Adapter<AppAdapter.VH>() {

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val icon: ImageView = v.findViewById(R.id.icon)
        val name: TextView = v.findViewById(R.id.name)
        val pkg: TextView = v.findViewById(R.id.pkg)
        val remove: ImageButton = v.findViewById(R.id.remove)
    }

    fun submit(list: List<AppItem>) {
        items = list
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_app, parent, false))

    override fun getItemCount() = items.size

    override fun onBindViewHolder(h: VH, position: Int) {
        val item = items[position]
        h.icon.clearColorFilter()
        if (AppStore.isVirtual(item.pkg)) {
            h.icon.setImageResource(R.drawable.ic_web)
            h.icon.setColorFilter(
                MaterialColors.getColor(h.icon, com.google.android.material.R.attr.colorPrimary)
            )
            h.pkg.text = if (item.pkg.startsWith("web:")) item.pkg.substringAfter("|") else "Bawaan FloatYou"
        } else {
            try {
                h.icon.setImageDrawable(h.itemView.context.packageManager.getApplicationIcon(item.pkg))
            } catch (e: Exception) {
                h.icon.setImageResource(R.drawable.ic_apps)
            }
            h.pkg.text = item.pkg
        }
        h.name.text = item.label
        h.itemView.setOnClickListener { onClick(item) }
        if (onRemove != null) {
            h.remove.visibility = View.VISIBLE
            h.remove.setOnClickListener { onRemove.invoke(item) }
        } else {
            h.remove.visibility = View.GONE
        }
    }
}
