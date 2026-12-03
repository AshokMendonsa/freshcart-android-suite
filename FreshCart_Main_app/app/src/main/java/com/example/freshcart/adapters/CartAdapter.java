package com.example.freshcart.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.freshcart.R;
import com.example.freshcart.models.CartItem;

import java.util.List;

/**
 * Adapter to bind the list of active cart items to the RecyclerView in CartActivity.
 * Includes callbacks to handle quantity updates, saving items for later, or deleting them.
 */
public class CartAdapter extends RecyclerView.Adapter<CartAdapter.CartViewHolder> {

    private List<CartItem> cartItems;
    private CartInteractionListener listener;

    /**
     * Interface for communication between Adapter and CartActivity.
     */
    public interface CartInteractionListener {
        void onQuantityChanged(CartItem item, int newQuantity);
        void onSaveForLater(CartItem item);
        void onRemoveItem(CartItem item);
        void onProductClicked(CartItem item);
    }

    public CartAdapter(List<CartItem> cartItems, CartInteractionListener listener) {
        this.cartItems = cartItems;
        this.listener = listener;
    }

    @NonNull
    @Override
    public CartViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_cart_product, parent, false);
        return new CartViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull CartViewHolder holder, int position) {
        CartItem item = cartItems.get(position);
        
        // Bind product details
        holder.txtProductName.setText(item.getProduct().getName());
        holder.txtPrice.setText("₹" + (int)item.getProduct().getPrice() + "/" + item.getProduct().getUnit());
        holder.txtQuantity.setText(String.valueOf(item.getQuantity()));

        // Product click navigation
        View.OnClickListener openProduct = v -> {
            if (listener != null) {
                listener.onProductClicked(item);
            }
        };
        holder.imgProduct.setOnClickListener(openProduct);
        holder.txtProductName.setOnClickListener(openProduct);
        
        // Calculate and display item subtotal
        int subtotal = (int)(item.getProduct().getPrice() * item.getQuantity());
        holder.txtItemSubtotal.setText("₹" + subtotal);

        // Resolve product image by matching name keywords (local placeholder logic)
        String productName = item.getProduct().getName().toLowerCase();
        if (productName.contains("banana")) {
            holder.imgProduct.setImageResource(R.drawable.banana);
        } else if (productName.contains("apple")) {
            holder.imgProduct.setImageResource(R.drawable.apple);
        } else {
            // Tomato, Milk, Bread, Eggs all use apple as placeholder until dedicated assets are added
            holder.imgProduct.setImageResource(R.drawable.apple);
        }

        // Plus button click: increments quantity
        holder.btnPlus.setOnClickListener(v -> {
            int maxStock = item.getProduct() != null ? item.getProduct().getStockQuantity() : 100;
            if (maxStock > 0 && item.getQuantity() >= maxStock) {
                android.widget.Toast.makeText(holder.itemView.getContext(), "Maximum available stock (" + maxStock + ") reached.", android.widget.Toast.LENGTH_SHORT).show();
                return;
            }
            int newQuantity = item.getQuantity() + 1;
            item.setQuantity(newQuantity);
            notifyItemChanged(position);
            if (listener != null) {
                listener.onQuantityChanged(item, newQuantity);
            }
        });

        // Minus button click: decrements quantity or confirms removal at 1
        holder.btnMinus.setOnClickListener(v -> {
            if (item.getQuantity() > 1) {
                int newQuantity = item.getQuantity() - 1;
                item.setQuantity(newQuantity);
                notifyItemChanged(position);
                if (listener != null) {
                    listener.onQuantityChanged(item, newQuantity);
                }
            } else {
                if (listener != null) {
                    listener.onRemoveItem(item);
                }
            }
        });

        // Save for later click (Icon-only heart)
        holder.btnSaveForLater.setText("");
        holder.btnSaveForLater.setOnClickListener(v -> {
            if (listener != null) {
                listener.onSaveForLater(item);
            }
        });

        // Remove item click
        holder.btnRemove.setOnClickListener(v -> {
            if (listener != null) {
                listener.onRemoveItem(item);
            }
        });
    }

    @Override
    public int getItemCount() {
        return cartItems.size();
    }

    public static class CartViewHolder extends RecyclerView.ViewHolder {
        ImageView imgProduct, btnMinus, btnPlus, btnRemove;
        TextView txtProductName, txtPrice, txtQuantity, btnSaveForLater, txtItemSubtotal;

        public CartViewHolder(@NonNull View itemView) {
            super(itemView);
            imgProduct = itemView.findViewById(R.id.imgProduct);
            btnMinus = itemView.findViewById(R.id.btnMinus);
            btnPlus = itemView.findViewById(R.id.btnPlus);
            btnRemove = itemView.findViewById(R.id.btnRemove);
            txtProductName = itemView.findViewById(R.id.txtProductName);
            txtPrice = itemView.findViewById(R.id.txtPrice);
            txtQuantity = itemView.findViewById(R.id.txtQuantity);
            btnSaveForLater = itemView.findViewById(R.id.btnSaveForLater);
            txtItemSubtotal = itemView.findViewById(R.id.txtItemSubtotal);
        }
    }
}
