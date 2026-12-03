package com.example.freshcart.ui.customer

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.freshcart.R
import com.example.freshcart.models.DeliveryAddress

class DeliveryAddressAdapter(
    private var addresses: List<DeliveryAddress>,
    private val onAddressSelected: (DeliveryAddress) -> Unit
) : RecyclerView.Adapter<DeliveryAddressAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvTitle: TextView = view.findViewById(R.id.tvAddressTitle)
        val tvLine: TextView = view.findViewById(R.id.tvAddressLine)
        val tvCityZip: TextView = view.findViewById(R.id.tvAddressCityZip)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_address, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val address = addresses[position]
        holder.tvTitle.text = address.title ?: "Address"
        holder.tvLine.text = address.addressLine ?: ""
        holder.tvCityZip.text = "${address.city ?: ""}, ${address.zipCode ?: ""}"
        
        holder.itemView.setOnClickListener {
            onAddressSelected(address)
        }
    }

    override fun getItemCount() = addresses.size

    fun updateAddresses(newAddresses: List<DeliveryAddress>) {
        addresses = newAddresses
        notifyDataSetChanged()
    }
}
