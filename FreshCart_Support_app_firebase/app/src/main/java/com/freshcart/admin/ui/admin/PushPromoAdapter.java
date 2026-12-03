package com.freshcart.admin.ui.admin;

import android.app.Activity;
import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.freshcart.admin.R;
import com.freshcart.admin.data.PushPromo;
import com.google.android.material.button.MaterialButton;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import com.google.android.material.switchmaterial.SwitchMaterial;

public class PushPromoAdapter extends RecyclerView.Adapter<PushPromoAdapter.ViewHolder> {

    private List<PushPromo> promoList = new ArrayList<>();
    private final OnPromoClickListener listener;
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("MMM d, yyyy h:mm a", Locale.getDefault());

    public interface OnPromoClickListener {
        void onEditClick(PushPromo promo);
        void onDeleteClick(PushPromo promo);
        void onToggleActive(PushPromo promo, boolean active);
    }

    public PushPromoAdapter(OnPromoClickListener listener) {
        this.listener = listener;
    }

    public void submitList(List<PushPromo> list) {
        this.promoList = list != null ? list : new ArrayList<>();
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_push_promo, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        PushPromo promo = promoList.get(position);
        if (promo == null) return;
        
        holder.tvTitle.setText(promo.getTitle() != null ? promo.getTitle() : "Promotional Notice");
        holder.tvMessage.setText(promo.getMessage() != null ? promo.getMessage() : "");
        
        try {
            long ts = promo.getTimestamp();
            if (ts <= 0) ts = System.currentTimeMillis();
            holder.tvDate.setText(dateFormat.format(new Date(ts)));
        } catch (Exception e) {
            holder.tvDate.setText("Recently");
        }

        if (promo.getImageUrl() != null && !promo.getImageUrl().trim().isEmpty()) {
            holder.ivImage.setVisibility(View.VISIBLE);
            try {
                Context ctx = holder.itemView.getContext();
                if (ctx instanceof Activity && (((Activity) ctx).isFinishing() || ((Activity) ctx).isDestroyed())) {
                    // Avoid loading on finished activity
                } else {
                    Glide.with(ctx)
                         .load(promo.getImageUrl().trim())
                         .centerCrop()
                         .placeholder(R.drawable.ic_chat_minimal)
                         .error(R.drawable.ic_chat_minimal)
                         .into(holder.ivImage);
                }
            } catch (Exception ignored) {
                holder.ivImage.setVisibility(View.GONE);
            }
        } else {
            holder.ivImage.setVisibility(View.GONE);
        }

        // Active Switch Binding
        holder.switchActive.setOnCheckedChangeListener(null);
        holder.switchActive.setChecked(promo.isActive());
        holder.switchActive.setText(promo.isActive() ? "Active" : "Inactive");
        holder.switchActive.setOnCheckedChangeListener((buttonView, isChecked) -> {
            holder.switchActive.setText(isChecked ? "Active" : "Inactive");
            promo.setActive(isChecked);
            if (listener != null) {
                listener.onToggleActive(promo, isChecked);
            }
        });

        holder.btnEdit.setOnClickListener(v -> {
            if (listener != null) listener.onEditClick(promo);
        });
        holder.btnDelete.setOnClickListener(v -> {
            if (listener != null) listener.onDeleteClick(promo);
        });
    }

    @Override
    public int getItemCount() {
        return promoList.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvTitle, tvMessage, tvDate;
        ImageView ivImage;
        MaterialButton btnEdit, btnDelete;
        SwitchMaterial switchActive;

        ViewHolder(View itemView) {
            super(itemView);
            tvTitle = itemView.findViewById(R.id.tvPromoTitle);
            tvMessage = itemView.findViewById(R.id.tvPromoMessage);
            tvDate = itemView.findViewById(R.id.tvPromoDate);
            ivImage = itemView.findViewById(R.id.ivPromoImage);
            btnEdit = itemView.findViewById(R.id.btnEdit);
            btnDelete = itemView.findViewById(R.id.btnDelete);
            switchActive = itemView.findViewById(R.id.switchPromoActive);
        }
    }
}
