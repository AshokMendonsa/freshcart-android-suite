package com.freshcart.admin.ui.admin.adapters;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.freshcart.admin.R;
import com.freshcart.admin.models.CarouselItem;

import java.util.List;

public class AdminCarouselAdapter extends RecyclerView.Adapter<AdminCarouselAdapter.ViewHolder> {

    private final Context context;
    private final List<CarouselItem> items;
    private final OnItemClickListener clickListener;

    public interface OnItemClickListener {
        void onEdit(CarouselItem item);
        void onDelete(CarouselItem item);
    }

    public AdminCarouselAdapter(Context context, List<CarouselItem> items, OnItemClickListener listener) {
        this.context = context;
        this.items = items;
        this.clickListener = listener;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_admin_carousel, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        CarouselItem item = items.get(position);
        holder.tvTitle.setText(item.getTitle());
        holder.tvCategory.setText("Target: " + item.getCategory());

        Glide.with(context)
                .load(item.getImageUrl())
                .placeholder(R.color.border_dark)
                .into(holder.ivBanner);

        holder.btnEdit.setOnClickListener(v -> clickListener.onEdit(item));
        holder.btnDelete.setOnClickListener(v -> clickListener.onDelete(item));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        ImageView ivBanner;
        TextView tvTitle;
        TextView tvCategory;
        ImageButton btnEdit;
        ImageButton btnDelete;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            ivBanner = itemView.findViewById(R.id.ivBannerImage);
            tvTitle = itemView.findViewById(R.id.tvBannerTitle);
            tvCategory = itemView.findViewById(R.id.tvBannerCategory);
            btnEdit = itemView.findViewById(R.id.btnEditBanner);
            btnDelete = itemView.findViewById(R.id.btnDeleteBanner);
        }
    }
}
