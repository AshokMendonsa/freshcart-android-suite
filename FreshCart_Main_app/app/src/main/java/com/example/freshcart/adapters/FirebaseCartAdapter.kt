package com.example.freshcart.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.example.freshcart.R
import com.example.freshcart.utils.FirebaseCartManager.FirebaseCartItem

/**
 * Adapter for Firebase-backed cart items.
 * Supports both active cart items and "saved for later" items.
 * Loads product images from Firebase Storage via Glide.
 */
class FirebaseCartAdapter(
    private val items: MutableList<FirebaseCartItem>,
    private val listener: CartInteractionListener,
    private val isSavedMode: Boolean
) : RecyclerView.Adapter<FirebaseCartAdapter.CartViewHolder>() {

    interface CartInteractionListener {
        fun onQuantityChanged(item: FirebaseCartItem, newQuantity: Int)
        fun onSaveForLater(item: FirebaseCartItem)
        fun onRemoveItem(item: FirebaseCartItem)
        fun onMoveToCart(item: FirebaseCartItem)
        fun onRemoveSaved(item: FirebaseCartItem)
        fun onProductClicked(item: FirebaseCartItem)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CartViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_cart_product, parent, false)
        return CartViewHolder(view)
    }

    override fun onBindViewHolder(holder: CartViewHolder, position: Int) {
        val item = items[position]

        holder.txtProductName.text = item.productName
        holder.txtPrice.text = "₹${item.unitPrice.toInt()}/${item.unit}"
        holder.txtQuantity.text = item.quantity.toString()
        val subtotal = (item.unitPrice * item.quantity).toInt()
        holder.txtItemSubtotal.text = "₹$subtotal"

        // Clicking on thumbnail, card container, or title opens product details info page
        val openProductInfo = View.OnClickListener { listener.onProductClicked(item) }
        holder.imgProduct.setOnClickListener(openProductInfo)
        holder.cardProductImage?.setOnClickListener(openProductInfo)
        holder.txtProductName.setOnClickListener(openProductInfo)

        // Load image: prefer Firebase Storage URL, fallback to category drawable
        if (!item.customImageUrl.isNullOrEmpty()) {
            Glide.with(holder.itemView.context)
                .load(item.customImageUrl)
                .placeholder(getCategoryDrawable(item.category))
                .error(getCategoryDrawable(item.category))
                .centerInside()
                .into(holder.imgProduct)
        } else {
            holder.imgProduct.setImageResource(getCategoryDrawable(item.category))
        }

        // Quantity controls (only shown in active cart)
        if (isSavedMode) {
            holder.layoutQuantity.visibility = View.GONE
            holder.btnSaveForLater.layoutParams.width = ViewGroup.LayoutParams.WRAP_CONTENT
            holder.btnSaveForLater.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_cart, 0, 0, 0)
            
            if (item.inStock && item.stockQuantity > 0) {
                holder.btnSaveForLater.setTextColor(0xFF16A34A.toInt())
                holder.btnSaveForLater.text = " Move to Cart"
                holder.btnSaveForLater.alpha = 1.0f
                holder.txtItemSubtotal.text = "₹${(item.unitPrice * item.quantity).toInt()}"
                holder.txtItemSubtotal.setTextColor(0xFF111827.toInt())
            } else {
                holder.btnSaveForLater.setTextColor(0xFF9CA3AF.toInt())
                holder.btnSaveForLater.text = " Out of Stock"
                holder.btnSaveForLater.alpha = 0.6f
                holder.txtItemSubtotal.text = "Out of Stock"
                holder.txtItemSubtotal.setTextColor(0xFFEF4444.toInt())
            }
            
            holder.btnSaveForLater.setOnClickListener { 
                listener.onMoveToCart(item)
            }
            holder.btnRemove.setOnClickListener { listener.onRemoveSaved(item) }
        } else {
            holder.layoutQuantity.visibility = View.VISIBLE
            val sizePx = (32 * holder.itemView.resources.displayMetrics.density).toInt()
            holder.btnSaveForLater.layoutParams.width = sizePx
            holder.btnSaveForLater.layoutParams.height = sizePx
            holder.btnSaveForLater.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_bookmark_border, 0, 0, 0)
            holder.btnSaveForLater.text = ""
            
            holder.btnSaveForLater.setOnClickListener { listener.onSaveForLater(item) }
            holder.btnRemove.setOnClickListener { listener.onRemoveItem(item) }

            holder.btnPlus.setOnClickListener {
                if (item.quantity >= item.stockQuantity && item.stockQuantity > 0) {
                    android.widget.Toast.makeText(
                        holder.itemView.context,
                        "Maximum available stock (${item.stockQuantity}) reached.",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                } else {
                    listener.onQuantityChanged(item, item.quantity + 1)
                }
            }
            holder.btnMinus.setOnClickListener {
                if (item.quantity > 1) {
                    listener.onQuantityChanged(item, item.quantity - 1)
                } else {
                    listener.onRemoveItem(item)
                }
            }
        }
    }

    override fun getItemCount(): Int = items.size

    private fun getCategoryDrawable(category: String?): Int {
        return when (category?.lowercase()) {
            "fruits" -> R.drawable.apple
            "vegetables" -> R.drawable.apple
            "dairy" -> R.drawable.apple
            "bakery" -> R.drawable.apple
            "staples", "grains" -> R.drawable.apple
            "beverages" -> R.drawable.apple
            else -> R.drawable.apple
        }
    }

    inner class CartViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val cardProductImage: View? = view.findViewById(R.id.cardProductImage)
        val imgProduct: ImageView = view.findViewById(R.id.imgProduct)
        val txtProductName: TextView = view.findViewById(R.id.txtProductName)
        val txtPrice: TextView = view.findViewById(R.id.txtPrice)
        val txtQuantity: TextView = view.findViewById(R.id.txtQuantity)
        val txtItemSubtotal: TextView = view.findViewById(R.id.txtItemSubtotal)
        val btnMinus: ImageView = view.findViewById(R.id.btnMinus)
        val btnPlus: ImageView = view.findViewById(R.id.btnPlus)
        val btnRemove: ImageView = view.findViewById(R.id.btnRemove)
        val btnSaveForLater: TextView = view.findViewById(R.id.btnSaveForLater)
        val layoutQuantity: View = view.findViewById(R.id.layoutQuantity)
    }
}
