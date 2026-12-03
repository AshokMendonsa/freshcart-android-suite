package com.example.freshcart.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.freshcart.R;
import com.example.freshcart.models.Order;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class OrderHistoryAdapter extends RecyclerView.Adapter<OrderHistoryAdapter.OrderViewHolder> {

    private List<Order> orderList;
    private OrderInteractionListener listener;

    public interface OrderInteractionListener {
        void onTrackClick(Order order);
        default void onInvoiceClick(Order order) {}
        default void onSupportClick(Order order) {}
    }

    public OrderHistoryAdapter(List<Order> orderList, OrderInteractionListener listener) {
        this.orderList = orderList;
        this.listener = listener;
    }

    public void setOrderList(List<Order> orderList) {
        this.orderList = orderList;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public OrderViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_order_history, parent, false);
        return new OrderViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull OrderViewHolder holder, int position) {
        Order order = orderList.get(position);

        String orderIdText = "Order #" + (order.getOrderId() != null ? order.getOrderId() : "N/A");
        if (order.getDeliveryOtp() != null && !order.getDeliveryOtp().isEmpty()) {
            orderIdText += "  [OTP: " + order.getDeliveryOtp() + "]";
        }
        holder.txtOrderId.setText(orderIdText);
        
        String status = order.getOrderStatus() != null ? order.getOrderStatus().toUpperCase() : "PLACED";
        holder.txtStatus.setText(status);

        if ("DELIVERED".equalsIgnoreCase(status)) {
            holder.txtStatus.setBackgroundColor(0xFFDCFCE7);
            holder.txtStatus.setTextColor(0xFF166534);
        } else {
            holder.txtStatus.setBackgroundColor(0xFFFEF3C7);
            holder.txtStatus.setTextColor(0xFF92400E);
        }

        long time = order.getTimestampPlaced() > 0 ? order.getTimestampPlaced() : System.currentTimeMillis();
        String dateStr = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(new Date(time));
        holder.txtDate.setText(dateStr);

        holder.layoutOrderImages.removeAllViews();
        List<Object> items = order.getItems();
        if (items != null) {
            for (Object itemObj : items) {
                String productId = "";
                String qtyStr = "1";
                String name = "Item";
                
                if (itemObj instanceof java.util.Map) {
                    java.util.Map<?, ?> map = (java.util.Map<?, ?>) itemObj;
                    productId = map.containsKey("productId") ? String.valueOf(map.get("productId")) : "";
                    qtyStr = map.containsKey("quantity") ? String.valueOf(map.get("quantity")) : "1";
                    name = map.containsKey("name") ? String.valueOf(map.get("name")) : 
                          (map.containsKey("productName") ? String.valueOf(map.get("productName")) : "Item");
                } else if (itemObj instanceof String) {
                    String[] parts = ((String) itemObj).split(":");
                    if (parts.length >= 2) {
                        productId = parts[0];
                        qtyStr = parts[1];
                        name = parts.length >= 3 ? parts[2] : "Item";
                    } else {
                        continue;
                    }
                } else {
                    continue;
                }

                if (!productId.isEmpty()) {
                    com.google.android.material.card.MaterialCardView cardView = new com.google.android.material.card.MaterialCardView(holder.itemView.getContext());
                    android.widget.LinearLayout.LayoutParams params = new android.widget.LinearLayout.LayoutParams(110, 110);
                    params.setMargins(0, 0, 16, 0);
                    cardView.setLayoutParams(params);
                    cardView.setRadius(24f);
                    cardView.setCardElevation(0f);
                    cardView.setStrokeWidth(2);
                    cardView.setStrokeColor(0xFFE5E7EB);
                    cardView.setCardBackgroundColor(0xFFF9FAFB);

                    ImageView imgPreview = new ImageView(holder.itemView.getContext());
                    imgPreview.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                    imgPreview.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    imgPreview.setPadding(8, 8, 8, 8);
                    imgPreview.setImageResource(R.drawable.splash_grocery_bag);

                    cardView.addView(imgPreview);
                    holder.layoutOrderImages.addView(cardView);

                    com.google.firebase.firestore.FirebaseFirestore.getInstance()
                            .collection("products")
                            .document(productId)
                            .get()
                            .addOnSuccessListener(documentSnapshot -> {
                                if (documentSnapshot.exists()) {
                                    com.example.freshcart.models.Product product = documentSnapshot.toObject(com.example.freshcart.models.Product.class);
                                    if (product != null) {
                                        String imgUrl = product.getImageUrl();
                                        if (imgUrl == null || imgUrl.isEmpty()) { 
                                            imgPreview.setImageResource(R.drawable.splash_grocery_bag); 
                                        } else {
                                            if (imgUrl.startsWith("http")) {
                                                com.bumptech.glide.Glide.with(holder.itemView.getContext())
                                                        .load(imgUrl)
                                                        .placeholder(R.drawable.splash_grocery_bag)
                                                        .into(imgPreview);
                                            } else {
                                                int resId = holder.itemView.getContext().getResources().getIdentifier(
                                                        imgUrl, "drawable", holder.itemView.getContext().getPackageName());
                                                if (resId != 0) imgPreview.setImageResource(resId);
                                            }
                                        }
                                    }
                                }
                            });
                }
            }
        }

        holder.txtTotal.setText("₹" + (int) order.getTotalAmount());

        holder.btnTrack.setOnClickListener(v -> {
            if (listener != null) {
                listener.onTrackClick(order);
            }
        });

        if (holder.btnInvoice != null) {
            holder.btnInvoice.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onInvoiceClick(order);
                }
            });
        }

        if (holder.btnSupport != null) {
            holder.btnSupport.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onSupportClick(order);
                }
            });
        }
    }

    @Override
    public int getItemCount() {
        return orderList != null ? orderList.size() : 0;
    }

    public static class OrderViewHolder extends RecyclerView.ViewHolder {
        TextView txtOrderId, txtStatus, txtDate, txtTotal;
        Button btnTrack, btnInvoice;
        ImageView btnSupport;
        android.widget.LinearLayout layoutOrderImages;

        public OrderViewHolder(@NonNull View itemView) {
            super(itemView);
            txtOrderId = itemView.findViewById(R.id.txtOrderHistoryId);
            txtStatus = itemView.findViewById(R.id.txtOrderHistoryStatus);
            txtDate = itemView.findViewById(R.id.txtOrderHistoryDate);
            layoutOrderImages = itemView.findViewById(R.id.layoutOrderImages);
            txtTotal = itemView.findViewById(R.id.txtOrderHistoryTotal);
            btnTrack = itemView.findViewById(R.id.btnTrackOrder);
            btnInvoice = itemView.findViewById(R.id.btnOrderInvoice);
            btnSupport = itemView.findViewById(R.id.btnOrderSupport);
        }
    }
}