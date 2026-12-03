package com.example.freshcart.adapters;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.example.freshcart.utils.LinkResolver;
import com.example.freshcart.R;
import com.example.freshcart.models.Product;

import java.util.List;

/**
 * Adapter to bind horizontal recommended products list inside ProductDetailsActivity.
 * Uses Glide to render custom images from Firebase Storage URLs with fallback to local drawables.
 */
public class RecommendedAdapter extends RecyclerView.Adapter<RecommendedAdapter.RecommendedViewHolder> {

    private List<Product> recommendedList;
    private RecommendedInteractionListener listener;
    private java.util.List<String> wishlistProductIds = new java.util.ArrayList<>();

    public interface RecommendedInteractionListener {
        void onProductClick(Product product);
        void onAddClick(Product product);
        void onWishlistClick(Product product);
    }

    public RecommendedAdapter(List<Product> recommendedList, RecommendedInteractionListener listener) {
        this.recommendedList = recommendedList;
        this.listener = listener;
    }

    public void updateList(List<Product> newList) {
        this.recommendedList = newList;
        notifyDataSetChanged();
    }

    public void setWishlistProductIds(java.util.List<String> wishlistProductIds) {
        this.wishlistProductIds = wishlistProductIds;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public RecommendedViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_catalog_product, parent, false);

        float scale = parent.getContext().getResources().getDisplayMetrics().density;
        int widthInDp = 160;
        int widthInPx = (int) (widthInDp * scale + 0.5f);
        
        ViewGroup.LayoutParams layoutParams = view.getLayoutParams();
        if (layoutParams != null) {
            layoutParams.width = widthInPx;
            view.setLayoutParams(layoutParams);
        } else {
            view.setLayoutParams(new ViewGroup.LayoutParams(widthInPx, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        return new RecommendedViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull RecommendedViewHolder holder, int position) {
        Product product = recommendedList.get(position);
        Context ctx = holder.itemView.getContext();

        holder.txtProductName.setText(product.getName());
        holder.txtPrice.setText("\u20b9" + (int)product.getPrice() + "/" + (product.getUnit() != null ? product.getUnit() : "unit"));

        // Category-aware fallback drawable
        int fallbackResId = getFallbackDrawable(product);

        // Always clear pending Glide requests from recycled view
        Glide.with(ctx).clear(holder.imgProduct);

        String imageUrl = product.getImageUrl();
        if (imageUrl != null && !imageUrl.trim().isEmpty() && (imageUrl.startsWith("http://") || imageUrl.startsWith("https://"))) {
            Glide.with(ctx)
                    .load(imageUrl)
                    .placeholder(fallbackResId)
                    .error(fallbackResId)
                    .centerCrop()
                    .into(holder.imgProduct);
        } else {
            // Try imageName-based local drawable
            String imgName = product.getImageName();
            int resId = 0;
            if (imgName != null && !imgName.isEmpty() && !imgName.startsWith("http")) {
                String cleanName = imgName.trim().toLowerCase().replace(".png", "").replace(".jpg", "");
                resId = ctx.getResources().getIdentifier(cleanName, "drawable", ctx.getPackageName());
            }
            holder.imgProduct.setImageResource(resId != 0 ? resId : fallbackResId);
        }

        if (product.isInStock()) {
            holder.txtStock.setText("In Stock");
            holder.txtStock.setTextColor(0xFF16A34A);
            holder.btnCatalogAdd.setEnabled(true);
            holder.btnCatalogAdd.setAlpha(1.0f);
        } else {
            holder.txtStock.setText("Out of Stock");
            holder.txtStock.setTextColor(0xFF9CA3AF);
            holder.btnCatalogAdd.setEnabled(false);
            holder.btnCatalogAdd.setAlpha(0.4f);
        }

        String pId = product.getProductId() != null ? product.getProductId() : product.getId();
        boolean isWish = false;
        if (pId != null && !pId.isEmpty()) {
            isWish = (wishlistProductIds != null && (wishlistProductIds.contains(pId) || (product.getId() != null && wishlistProductIds.contains(product.getId())) || (product.getProductId() != null && wishlistProductIds.contains(product.getProductId()))))
                    || com.example.freshcart.utils.WishlistManager.isWishlisted(holder.itemView.getContext(), pId);
        }

        if (isWish) {
            holder.btnWishlist.setImageResource(R.drawable.ic_favorite_filled);
            holder.btnWishlist.setColorFilter(0xFFEF4444); // Red
        } else {
            holder.btnWishlist.setImageResource(R.drawable.ic_favorite_border);
            holder.btnWishlist.setColorFilter(0xFFD1D5DB); // Gray
        }

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onProductClick(product);
        });
        holder.btnCatalogAdd.setOnClickListener(v -> {
            if (listener != null && product.isInStock()) listener.onAddClick(product);
        });
        holder.btnWishlist.setOnClickListener(v -> {
            if (listener != null) {
                listener.onWishlistClick(product);
            } else if (pId != null) {
                com.example.freshcart.utils.WishlistManager.toggleWishlist(holder.itemView.getContext(), pId);
            }
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION) {
                notifyItemChanged(pos);
            }
        });
    }

    private int getFallbackDrawable(Product product) {
        String cat = product.getCategory();
        if (cat != null) {
            String c = cat.toLowerCase();
            if (c.contains("fruit")) return R.drawable.fruit_category;
            if (c.contains("vegetable") || c.contains("veggie")) return R.drawable.vegetable_category;
            if (c.contains("dairy")) return R.drawable.dairy_category;
            if (c.contains("grain") || c.contains("rice")) return R.drawable.vegetable_category;
        }
        return R.drawable.apple;
    }

    @Override
    public int getItemCount() {
        return recommendedList != null ? recommendedList.size() : 0;
    }

    public static class RecommendedViewHolder extends RecyclerView.ViewHolder {
        ImageView imgProduct;
        ImageView btnWishlist;
        TextView txtStock, txtProductName, txtPrice;
        View btnCatalogAdd;

        public RecommendedViewHolder(@NonNull View itemView) {
            super(itemView);
            imgProduct = itemView.findViewById(R.id.imgCatalogProduct);
            btnWishlist = itemView.findViewById(R.id.btnWishlist);
            txtStock = itemView.findViewById(R.id.txtCatalogStock);
            txtProductName = itemView.findViewById(R.id.txtCatalogProductName);
            txtPrice = itemView.findViewById(R.id.txtCatalogPrice);
            btnCatalogAdd = itemView.findViewById(R.id.btnCatalogAdd);
        }
    }
}
