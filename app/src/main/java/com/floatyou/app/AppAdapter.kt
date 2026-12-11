package com.floatyou.app

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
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
    private val onRemove: ((AppItem) -> Unit)? = null,
    private val onAdd: ((AppItem, View) -> Unit)? = null,
    private val isAdded: (String) -> Boolean = { false },
    private val tile: Boolean = false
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
        VH(LayoutInflater.from(parent.context).inflate(if (tile) R.layout.item_app_tile else R.layout.item_app, parent, false))

    override fun getItemCount() = items.size

    override fun onBindViewHolder(h: VH, position: Int) {
        val item = items[position]
        h.icon.clearColorFilter()
        h.icon.setPadding(0, 0, 0, 0)
        h.icon.tag = item.pkg
        if (AppStore.isVirtual(item.pkg)) {
            h.icon.setImageResource(AppStore.iconRes(item.pkg))
            h.icon.setColorFilter(
                MaterialColors.getColor(h.icon, com.google.android.material.R.attr.colorPrimary)
            )
            h.pkg.text = if (item.pkg.startsWith("web:")) item.pkg.substringAfter("|") else "Bawaan BubbleYou"
            h.icon.tag = item.pkg
            val host = if (item.pkg.startsWith("web:")) Favicons.host(item.pkg) else null
            if (host != null) {
                val pad = (6 * h.icon.resources.displayMetrics.density).toInt()
                Favicons.get(h.itemView.context, host) { bmp ->
                    if (h.icon.tag == item.pkg) {
                        h.icon.clearColorFilter()
                        h.icon.setPadding(pad, pad, pad, pad)
                        h.icon.setImageBitmap(bmp)
                    }
                }
            }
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

        when {
            onAdd != null -> {
                // Mode tambah: tombol + kecil (jadi centang kalau sudah ada di panel)
                val added = isAdded(item.pkg)
                val d = h.itemView.resources.displayMetrics.density
                val size = ((if (tile) 22 else 36) * d).toInt()
                h.remove.layoutParams = h.remove.layoutParams.apply { width = size; height = size }
                h.remove.visibility = View.VISIBLE
                h.remove.setImageResource(if (added) R.drawable.ic_check else R.drawable.ic_add)
                val pad = ((if (tile) 4 else 8) * d).toInt()
                h.remove.setPadding(pad, pad, pad, pad)
                h.remove.setColorFilter(
                    MaterialColors.getColor(h.remove, com.google.android.material.R.attr.colorOnSecondaryContainer, Color.BLACK)
                )
                h.remove.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(MaterialColors.getColor(h.remove, com.google.android.material.R.attr.colorSecondaryContainer, Color.LTGRAY))
                }
                h.remove.isEnabled = !added
                h.remove.alpha = if (added) 0.5f else 1f
                h.remove.setOnClickListener { if (!isAdded(item.pkg)) onAdd.invoke(item, h.icon) }
                h.itemView.setOnClickListener { if (!isAdded(item.pkg)) onAdd.invoke(item, h.icon) }
            }
            onRemove != null -> {
                h.remove.visibility = View.VISIBLE
                h.remove.setOnClickListener { onRemove.invoke(item) }
            }
            else -> h.remove.visibility = View.GONE
        }
    }
}
