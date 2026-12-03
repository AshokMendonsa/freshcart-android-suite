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
 * Adapter to bind the list of 'Save for Later' items to the RecyclerView in CartActivity.
 * Includes callbacks to move items back into the active cart or delete them.
 */
public class SavedForLaterAdapter extends RecyclerView.Adapter<SavedForLaterAdapter.SavedViewHolder> {

    private List<CartItem> savedItems;
    private SavedInteractionListener listener;

    /**
     * Interface for communication between Adapter and CartActivity.
     */
    public interface SavedInteractionListener {
        void onMoveToCart(CartItem item);
        void onRemoveSaved(CartItem item);
    }

    public SavedForLaterAdapter(List<CartItem> savedItems, SavedInteractionListener listener) {
        this.savedItems = savedItems;
        this.listener = listener;
    }

    @NonNull
    @Override
    public SavedViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_saved_product, parent, false);
        return new SavedViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull SavedViewHolder holder, int position) {
        CartItem item = savedItems.get(position);

        // Bind product details
        holder.txtSavedProductName.setText(item.getProduct().getName());
        holder.txtSavedPrice.setText("₹" + (int)item.getProduct().getPrice() + "/" + item.getProduct().getUnit());

        // Bind image (uses apple resource or fallback based on name)
        if ("banana".equalsIgnoreCase(item.getProduct().getImageName())) {
            holder.imgSavedProduct.setImageResource(R.drawable.banana);
        } else {
            holder.imgSavedProduct.setImageResource(R.drawable.apple);
        }

        // Move back to cart click
        holder.btnMoveToCart.setOnClickListener(v -> {
            if (listener != null) {
                listener.onMoveToCart(item);
            }
        });

        // Remove item click
        holder.btnSavedRemove.setOnClickListener(v -> {
            if (listener != null) {
                listener.onRemoveSaved(item);
            }
        });
    }

    @Override
    public int getItemCount() {
        return savedItems.size();
    }

    public static class SavedViewHolder extends RecyclerView.ViewHolder {
        ImageView imgSavedProduct, btnSavedRemove;
        TextView txtSavedProductName, txtSavedPrice;
        View btnMoveToCart;

        public SavedViewHolder(@NonNull View itemView) {
            super(itemView);
            imgSavedProduct = itemView.findViewById(R.id.imgSavedProduct);
            btnSavedRemove = itemView.findViewById(R.id.btnSavedRemove);
            txtSavedProductName = itemView.findViewById(R.id.txtSavedProductName);
            txtSavedPrice = itemView.findViewById(R.id.txtSavedPrice);
            btnMoveToCart = itemView.findViewById(R.id.btnMoveToCart);
        }
    }
}
