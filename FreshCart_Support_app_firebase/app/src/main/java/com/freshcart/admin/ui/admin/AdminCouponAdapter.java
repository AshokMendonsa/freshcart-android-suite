package com.freshcart.admin.ui.admin;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.freshcart.admin.R;
import com.freshcart.admin.models.Coupon;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.switchmaterial.SwitchMaterial;

import java.util.ArrayList;
import java.util.List;

public class AdminCouponAdapter extends RecyclerView.Adapter<AdminCouponAdapter.CouponViewHolder> {

    public interface OnCouponClickListener {
        void onEdit(Coupon coupon);
        void onDelete(Coupon coupon);
        void onToggleActive(Coupon coupon, boolean isActive);
    }

    private List<Coupon> couponList = new ArrayList<>();
    private final OnCouponClickListener listener;

    public AdminCouponAdapter(OnCouponClickListener listener) {
        this.listener = listener;
    }

    public void setCoupons(List<Coupon> list) {
        this.couponList = list != null ? list : new ArrayList<>();
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public CouponViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_coupon_admin, parent, false);
        return new CouponViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull CouponViewHolder holder, int position) {
        Coupon coupon = couponList.get(position);
        holder.bind(coupon, listener);
    }

    @Override
    public int getItemCount() {
        return couponList.size();
    }

    static class CouponViewHolder extends RecyclerView.ViewHolder {
        private final TextView tvCouponCode;
        private final TextView tvDiscountBadge;
        private final TextView tvCouponDescription;
        private final TextView tvMinOrder;
        private final TextView tvMaxDiscount;
        private final TextView tvStatusText;
        private final SwitchMaterial switchCouponActive;
        private final MaterialButton btnEditCoupon;
        private final MaterialButton btnDeleteCoupon;

        public CouponViewHolder(@NonNull View itemView) {
            super(itemView);
            tvCouponCode = itemView.findViewById(R.id.tvCouponCode);
            tvDiscountBadge = itemView.findViewById(R.id.tvDiscountBadge);
            tvCouponDescription = itemView.findViewById(R.id.tvCouponDescription);
            tvMinOrder = itemView.findViewById(R.id.tvMinOrder);
            tvMaxDiscount = itemView.findViewById(R.id.tvMaxDiscount);
            tvStatusText = itemView.findViewById(R.id.tvStatusText);
            switchCouponActive = itemView.findViewById(R.id.switchCouponActive);
            btnEditCoupon = itemView.findViewById(R.id.btnEditCoupon);
            btnDeleteCoupon = itemView.findViewById(R.id.btnDeleteCoupon);
        }

        public void bind(Coupon coupon, OnCouponClickListener listener) {
            tvCouponCode.setText(coupon.getCode());
            tvDiscountBadge.setText(coupon.getFormattedDiscount());
            tvCouponDescription.setText(coupon.getDescription() != null && !coupon.getDescription().isEmpty()
                    ? coupon.getDescription() : "Standard discount coupon.");

            // Min order display
            if (coupon.getMinOrderValue() > 0) {
                tvMinOrder.setText("Min: ₹" + (int) coupon.getMinOrderValue());
            } else {
                tvMinOrder.setText("No Min Order");
            }

            // Max cap display
            if ("PERCENTAGE".equalsIgnoreCase(coupon.getDiscountType()) && coupon.getMaxDiscountAmount() > 0) {
                tvMaxDiscount.setText("Max Cap: ₹" + (int) coupon.getMaxDiscountAmount());
                tvMaxDiscount.setVisibility(View.VISIBLE);
            } else {
                tvMaxDiscount.setText("No Max Cap");
                tvMaxDiscount.setVisibility(View.VISIBLE);
            }

            // Active Switch & Status text
            switchCouponActive.setOnCheckedChangeListener(null);
            switchCouponActive.setChecked(coupon.isActive());

            if (coupon.isActive()) {
                tvStatusText.setText("ACTIVE");
                tvStatusText.setTextColor(ContextCompat.getColor(itemView.getContext(), R.color.primary_green));
                itemView.setAlpha(1.0f);
            } else {
                tvStatusText.setText("DISABLED");
                tvStatusText.setTextColor(ContextCompat.getColor(itemView.getContext(), R.color.danger_red));
                itemView.setAlpha(0.6f);
            }

            switchCouponActive.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (buttonView.isPressed() && listener != null) {
                    listener.onToggleActive(coupon, isChecked);
                }
            });

            btnEditCoupon.setOnClickListener(v -> {
                if (listener != null) listener.onEdit(coupon);
            });

            btnDeleteCoupon.setOnClickListener(v -> {
                if (listener != null) listener.onDelete(coupon);
            });
        }
    }
}
