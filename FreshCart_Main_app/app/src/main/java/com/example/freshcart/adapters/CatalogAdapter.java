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
import com.example.freshcart.R;
import com.example.freshcart.models.Product;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * High-performance Adapter to bind products to the 2-column grid in CatalogActivity and Home Tab.
 * Uses cached drawable lookups to avoid reflection lag during scrolling and tab switching.
 */
public class CatalogAdapter extends RecyclerView.Adapter<CatalogAdapter.CatalogViewHolder> {

    private static final Map<String, Integer> DRAWABLE_RES_CACHE = new ConcurrentHashMap<>();

    private List<Product> productList;
    private final CatalogInteractionListener listener;
    private List<String> wishlistProductIds;

    public interface CatalogInteractionListener {
        void onProductClick(Product product);
        void onAddClick(Product product);
        void onWishlistClick(Product product);
    }

    public CatalogAdapter(List<Product> productList, CatalogInteractionListener listener) {
        this.productList = productList != null ? new ArrayList<>(productList) : new ArrayList<>();
        this.listener = listener;
    }

    public void updateProducts(List<Product> newProducts) {
        this.productList = newProducts != null ? new ArrayList<>(newProducts) : new ArrayList<>();
        notifyDataSetChanged();
    }

    public void updateProducts(List<Product> newProducts, List<String> wishlistIds) {
        this.productList = newProducts != null ? new ArrayList<>(newProducts) : new ArrayList<>();
        this.wishlistProductIds = wishlistIds != null ? new ArrayList<>(wishlistIds) : new ArrayList<>();
        notifyDataSetChanged();
    }
    
    public void setWishlistProductIds(List<String> wishlistProductIds) {
        this.wishlistProductIds = wishlistProductIds;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public CatalogViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_catalog_product, parent, false);
        return new CatalogViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull CatalogViewHolder holder, int position) {
        Product product = productList.get(position);
        Context context = holder.itemView.getContext();

        holder.txtCatalogProductName.setText(product.getName());
        String priceText = String.format("₹%d/%s", (int) product.getPrice(), product.getUnit() != null ? product.getUnit() : "unit");
        holder.txtCatalogPrice.setText(priceText);

        // Always clear pending Glide requests from recycled view to prevent image glitching
        Glide.with(context).clear(holder.imgCatalogProduct);

        int fallbackRes = resolveDrawableRes(context, product.getImageName(), product.getName(), product.getCategory());

        String imageUrl = product.getImageUrl();
        if (imageUrl != null && !imageUrl.trim().isEmpty() && (imageUrl.startsWith("http://") || imageUrl.startsWith("https://"))) {
            Glide.with(context)
                    .load(imageUrl)
                    .placeholder(fallbackRes)
                    .error(fallbackRes)
                    .into(holder.imgCatalogProduct);
        } else if (imageUrl != null && !imageUrl.trim().isEmpty()) {
            int customLocalRes = resolveDrawableRes(context, imageUrl, product.getName(), product.getCategory());
            holder.imgCatalogProduct.setImageResource(customLocalRes != 0 ? customLocalRes : fallbackRes);
        } else {
            holder.imgCatalogProduct.setImageResource(fallbackRes);
        }

        if (product.isInStock()) {
            holder.txtCatalogStock.setText("20% OFF");
            holder.txtCatalogStock.setVisibility(View.VISIBLE);
            holder.btnCatalogAdd.setEnabled(true);
            holder.btnCatalogAdd.setAlpha(1.0f);
        } else {
            holder.txtCatalogStock.setText("Out of Stock");
            holder.txtCatalogStock.setVisibility(View.VISIBLE);
            holder.btnCatalogAdd.setEnabled(false);
            holder.btnCatalogAdd.setAlpha(0.4f);
        }

        // Card click opens product details smoothly
        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onProductClick(product);
            }
        });

        // Add button clicks
        holder.btnCatalogAdd.setOnClickListener(v -> {
            if (listener != null && product.isInStock()) {
                listener.onAddClick(product);
            }
        });

        String pId = product.getProductId() != null ? product.getProductId() : product.getId();
        boolean isWish = false;
        if (pId != null && !pId.isEmpty()) {
            isWish = (wishlistProductIds != null && (wishlistProductIds.contains(pId) || (product.getId() != null && wishlistProductIds.contains(product.getId())) || (product.getProductId() != null && wishlistProductIds.contains(product.getProductId()))))
                    || com.example.freshcart.utils.WishlistManager.isWishlisted(context, pId);
        }

        if (isWish) {
            holder.btnWishlist.setImageResource(R.drawable.ic_favorite_filled);
            holder.btnWishlist.setColorFilter(0xFFEF4444); // Red
        } else {
            holder.btnWishlist.setImageResource(R.drawable.ic_favorite_border);
            holder.btnWishlist.setColorFilter(0xFFD1D5DB); // Gray
        }

        // Wishlist heart button clicks
        holder.btnWishlist.setOnClickListener(v -> {
            if (listener != null) {
                listener.onWishlistClick(product);
            } else if (pId != null) {
                com.example.freshcart.utils.WishlistManager.toggleWishlist(context, pId);
                int pos = holder.getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION) {
                    notifyItemChanged(pos);
                }
            }
        });
    }

    private int resolveDrawableRes(Context context, String imgName, String productName, String category) {
        if (imgName != null && !imgName.trim().isEmpty()) {
            String cleanName = imgName.trim().toLowerCase().replace(".png", "").replace(".jpg", "").replace(".jpeg", "");
            if (DRAWABLE_RES_CACHE.containsKey(cleanName)) {
                int res = DRAWABLE_RES_CACHE.get(cleanName);
                if (res != 0) return res;
            } else {
                try {
                    int resId = context.getResources().getIdentifier(cleanName, "drawable", context.getPackageName());
                    DRAWABLE_RES_CACHE.put(cleanName, resId);
                    if (resId != 0) return resId;
                } catch (Exception ignored) {
                    DRAWABLE_RES_CACHE.put(cleanName, 0);
                }
            }
        }

        if (productName != null && !productName.trim().isEmpty()) {
            String pLower = productName.trim().toLowerCase();
            if (pLower.contains("fuji apple") || pLower.contains("apple")) return R.drawable.apple;
            if (pLower.contains("banana")) return R.drawable.banana;
            if (pLower.contains("bread") || pLower.contains("bakery")) return R.drawable.bakery_category;
        }

        return getCategoryFallback(category);
    }

    @Override
    public int getItemCount() {
        return productList != null ? productList.size() : 0;
    }

    public static class CatalogViewHolder extends RecyclerView.ViewHolder {
        ImageView imgCatalogProduct, btnWishlist;
        TextView txtCatalogStock, txtCatalogProductName, txtCatalogPrice;
        View btnCatalogAdd, cardCatalogImage, llProductDetails;

        public CatalogViewHolder(@NonNull View itemView) {
            super(itemView);
            imgCatalogProduct = itemView.findViewById(R.id.imgCatalogProduct);
            btnWishlist = itemView.findViewById(R.id.btnWishlist);
            txtCatalogStock = itemView.findViewById(R.id.txtCatalogStock);
            txtCatalogProductName = itemView.findViewById(R.id.txtCatalogProductName);
            txtCatalogPrice = itemView.findViewById(R.id.txtCatalogPrice);
            btnCatalogAdd = itemView.findViewById(R.id.btnCatalogAdd);
            cardCatalogImage = itemView.findViewById(R.id.cardCatalogImage);
            llProductDetails = itemView.findViewById(R.id.llProductDetails);
        }
    }

    private int getCategoryFallback(String category) {
        if (category == null) return R.drawable.all_category;
        String c = category.toLowerCase();
        if (c.contains("fruit")) return R.drawable.fruit_category;
        if (c.contains("vegetable") || c.contains("veggie") || c.contains("onion") || c.contains("tomato") || c.contains("spinach") || c.contains("potato")) return R.drawable.vegetable_category;
        if (c.contains("dairy") || c.contains("milk")) return R.drawable.dairy_category;
        if (c.contains("bakery") || c.contains("bread")) return R.drawable.bakery_category;
        return R.drawable.all_category;
    }
}
