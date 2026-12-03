package com.example.freshcart.ui.vendor;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.SwitchCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.example.freshcart.R;
import com.example.freshcart.models.Product;

import java.util.ArrayList;
import java.util.List;

public class VendorProductAdapter extends RecyclerView.Adapter<VendorProductAdapter.ViewHolder> {

    private List<Product> productList = new ArrayList<>();
    private final OnProductActionListener listener;

    public interface OnProductActionListener {
        void onStockToggle(Product product, boolean inStock);
        void onEditClick(Product product);
        void onDeleteClick(Product product);
    }

    public VendorProductAdapter(OnProductActionListener listener) {
        this.listener = listener;
    }

    public void setProductList(List<Product> list) {
        this.productList = list != null ? list : new ArrayList<>();
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_vendor_product, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Product p = productList.get(position);
        Context ctx = holder.itemView.getContext();

        holder.txtName.setText(p.getName());
        holder.txtPrice.setText("₹" + (int) p.getPrice() + " / " + (p.getUnit() != null ? p.getUnit() : "unit"));
        holder.txtCategory.setText(p.getCategory() != null ? p.getCategory() : "General");

        int fallback = getCategoryFallback(p.getCategory());
        String imgUrl = p.getCustomImageUrl() != null && !p.getCustomImageUrl().isEmpty() ? p.getCustomImageUrl() : p.getImageUrl();
        com.example.freshcart.utils.ImageUtils.loadProductImage(ctx, imgUrl, holder.imgProduct, fallback);

        boolean inStock = p.isInStock();
        holder.txtStockLabel.setText(inStock ? "In Stock" : "Out of Stock");
        holder.txtStockLabel.setTextColor(inStock ? 0xFF16A34A : 0xFF9CA3AF);

        holder.switchStock.setOnCheckedChangeListener(null);
        holder.switchStock.setChecked(inStock);

        holder.switchStock.setOnCheckedChangeListener((buttonView, isChecked) -> {
            holder.txtStockLabel.setText(isChecked ? "In Stock" : "Out of Stock");
            holder.txtStockLabel.setTextColor(isChecked ? 0xFF16A34A : 0xFF9CA3AF);
            if (listener != null) {
                listener.onStockToggle(p, isChecked);
            }
        });

        holder.btnEdit.setOnClickListener(v -> {
            if (listener != null) listener.onEditClick(p);
        });

        holder.btnDelete.setOnClickListener(v -> {
            if (listener != null) listener.onDeleteClick(p);
        });
    }

    @Override
    public int getItemCount() {
        return productList.size();
    }

    private int getCategoryFallback(String category) {
        if (category == null) return R.drawable.apple;
        String c = category.toLowerCase();
        if (c.contains("fruit")) return R.drawable.fruit_category;
        if (c.contains("vegetable") || c.contains("veggie")) return R.drawable.vegetable_category;
        if (c.contains("dairy")) return R.drawable.dairy_category;
        return R.drawable.apple;
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        ImageView imgProduct, btnEdit, btnDelete;
        TextView txtName, txtPrice, txtCategory, txtStockLabel;
        SwitchCompat switchStock;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            imgProduct = itemView.findViewById(R.id.imgVendorProduct);
            txtName = itemView.findViewById(R.id.txtVendorProdName);
            txtPrice = itemView.findViewById(R.id.txtVendorProdPrice);
            txtCategory = itemView.findViewById(R.id.txtVendorProdCategory);
            txtStockLabel = itemView.findViewById(R.id.txtVendorStockLabel);
            switchStock = itemView.findViewById(R.id.switchVendorStock);
            btnEdit = itemView.findViewById(R.id.btnVendorEdit);
            btnDelete = itemView.findViewById(R.id.btnVendorDelete);
        }
    }
}
