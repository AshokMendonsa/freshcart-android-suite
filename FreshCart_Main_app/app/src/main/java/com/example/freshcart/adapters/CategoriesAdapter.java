package com.example.freshcart.adapters;

import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.freshcart.R;

import java.util.List;

/**
 * Adapter to bind the list of grocery categories to the grid in CategoriesActivity.
 */
public class CategoriesAdapter extends RecyclerView.Adapter<CategoriesAdapter.CategoryViewHolder> {

    private List<CategoryItem> categoryList;
    private CategoryInteractionListener listener;

    public interface CategoryInteractionListener {
        void onCategoryClick(CategoryItem item);
    }

    public static class CategoryItem {
        public String name;
        public String imageName;
        public String hexColor;

        public CategoryItem(String name, String imageName, String hexColor) {
            this.name = name;
            this.imageName = imageName;
            this.hexColor = hexColor;
        }
    }

    public CategoriesAdapter(List<CategoryItem> categoryList, CategoryInteractionListener listener) {
        this.categoryList = categoryList;
        this.listener = listener;
    }

    @NonNull
    @Override
    public CategoryViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_category_grid, parent, false);
        return new CategoryViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull CategoryViewHolder holder, int position) {
        CategoryItem item = categoryList.get(position);

        holder.txtCategoryName.setText(item.name);
        holder.layoutCategoryBg.setBackgroundColor(Color.parseColor(item.hexColor));

        // Bind image drawable dynamically or fallback
        int resId = holder.itemView.getContext().getResources().getIdentifier(
                item.imageName, "drawable", holder.itemView.getContext().getPackageName());
        if (resId != 0) {
            holder.imgCategoryIcon.setImageResource(resId);
        } else {
            holder.imgCategoryIcon.setImageResource(R.drawable.fruit_category);
        }

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onCategoryClick(item);
            }
        });
    }

    public void filterList(List<CategoryItem> filteredList) {
        this.categoryList = filteredList;
        notifyDataSetChanged();
    }

    @Override
    public int getItemCount() {
        return categoryList.size();
    }

    public static class CategoryViewHolder extends RecyclerView.ViewHolder {
        View layoutCategoryBg;
        ImageView imgCategoryIcon;
        TextView txtCategoryName;

        public CategoryViewHolder(@NonNull View itemView) {
            super(itemView);
            layoutCategoryBg = itemView.findViewById(R.id.layoutCategoryBg);
            imgCategoryIcon = itemView.findViewById(R.id.imgCategoryIcon);
            txtCategoryName = itemView.findViewById(R.id.txtCategoryName);
        }
    }
}
