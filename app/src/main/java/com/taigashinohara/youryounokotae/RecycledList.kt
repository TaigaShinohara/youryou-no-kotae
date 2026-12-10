package com.taigashinohara.youryounokotae

import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.recyclerview.widget.RecyclerView

/**
 * A RecyclerView adapter that renders each item with a view built
 * by [factory], held in a recycled container (v0.16).
 *
 * Why this exists: until v0.15 the category / kept / trash /
 * sleeping-app lists were built by inflating EVERY item's card
 * into a LinearLayout inside a ScrollView. At the user's device
 * scale — 62,702 old downloads — that meant 62,702 card
 * hierarchies created and measured on the main thread, and the
 * app died (OutOfMemoryError, reproduced on the JVM with the
 * exact count; docs/FIX_v0.16.md). A list's DATA may be huge; its
 * VIEWS must be a window. This adapter is that window: holders
 * are created only for the visible rows and recycled on scroll,
 * while [items] always holds the full data set.
 *
 * The factory builds a complete, self-contained item view (the
 * existing card builders, unchanged), so binding stays honest:
 * a recycled container is emptied and refilled, never half-bound.
 * The card's own layout margins are carried over to the container
 * slot, so spacing is exactly what the builders specified.
 */
class RecycledViewAdapter<T>(
    items: List<T>,
    private val factory: (T) -> View,
) : RecyclerView.Adapter<RecycledViewAdapter.Holder>() {

    var items: List<T> = items
        private set

    /** Replace the data (after a keep / pick / reload changed it)
     *  and rebind the visible window in place. */
    fun submit(newItems: List<T>) {
        items = newItems
        notifyDataSetChanged()
    }

    class Holder(val container: FrameLayout) : RecyclerView.ViewHolder(container)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val container = FrameLayout(parent.context).apply {
            layoutParams = RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            )
        }
        return Holder(container)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val child = factory(items[position])
        // The builders set their own LayoutParams (with the card
        // margins) for a LinearLayout parent; translate the margins
        // into the container's slot so the visual spacing is the
        // same as it was in the old column.
        val src = child.layoutParams as? ViewGroup.MarginLayoutParams
        val lp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        )
        if (src != null) {
            lp.setMargins(src.leftMargin, src.topMargin, src.rightMargin, src.bottomMargin)
        }
        holder.container.removeAllViews()
        holder.container.addView(child, lp)
    }

    override fun getItemCount(): Int = items.size
}
