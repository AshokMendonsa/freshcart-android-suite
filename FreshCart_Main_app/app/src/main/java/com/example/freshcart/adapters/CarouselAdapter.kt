package com.example.freshcart.adapters

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.example.freshcart.utils.LinkResolver
import com.example.freshcart.R
import com.example.freshcart.models.CarouselItem

class CarouselAdapter(
    private val context: Context,
    private val carouselItems: List<CarouselItem>,
    private val listener: OnItemClickListener
) : RecyclerView.Adapter<CarouselAdapter.CarouselViewHolder>() {

    interface OnItemClickListener {
        fun onItemClick(item: CarouselItem)
    }

    inner class CarouselViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val ivCarouselImage: ImageView = itemView.findViewById(R.id.ivCarouselImage)
        val tvCarouselTitle: TextView = itemView.findViewById(R.id.tvCarouselTitle)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CarouselViewHolder {
        val view = LayoutInflater.from(context).inflate(R.layout.item_carousel, parent, false)
        return CarouselViewHolder(view)
    }

    override fun onBindViewHolder(holder: CarouselViewHolder, position: Int) {
        val item = carouselItems[position]
        LinkResolver.resolveIfNecessary(item.imageUrl) { resolvedUrl ->
            Glide.with(context)
                .load(resolvedUrl)
                .placeholder(R.drawable.banner_offer)
                .into(holder.ivCarouselImage)
        }
        
        if (item.title.isNotEmpty()) {
            holder.tvCarouselTitle.visibility = View.VISIBLE
            holder.tvCarouselTitle.text = item.title
        } else {
            holder.tvCarouselTitle.visibility = View.GONE
        }
            
        holder.itemView.setOnClickListener {
            listener.onItemClick(item)
        }
    }

    override fun getItemCount(): Int {
        return carouselItems.size
    }
}
