package com.example.freshcart.ui.vendor;

import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.freshcart.R;
import com.example.freshcart.models.DeliveryAddress;
import com.example.freshcart.models.Order;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class VendorOrderAdapter extends RecyclerView.Adapter<VendorOrderAdapter.ViewHolder> {

    private List<Order> orderList = new ArrayList<>();
    private final OnOrderActionListener listener;
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("MMM dd, yyyy • hh:mm a", Locale.getDefault());

    public interface OnOrderActionListener {
        void onAdvanceStatus(Order order, String nextStatus);
        void onTrackDriver(Order order);
        void onOrderClick(Order order);
    }

    public VendorOrderAdapter(OnOrderActionListener listener) {
        this.listener = listener;
    }

    public void setOrderList(List<Order> list) {
        this.orderList = list != null ? list : new ArrayList<>();
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_vendor_order, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Order order = orderList.get(position);

        String idDisplay = order.getOrderId() != null ? "#" + (order.getOrderId().length() > 8 ? order.getOrderId().substring(0, 8).toUpperCase() : order.getOrderId().toUpperCase()) : "#ORD-UNKNOWN";
        holder.txtOrderId.setText("Order " + idDisplay);

        long time = order.getTimestampPlaced();
        holder.txtDate.setText(time > 0 ? dateFormat.format(new Date(time)) : "Recent Order");

        String custName = order.getGuestName();
        if (custName == null || custName.isEmpty()) custName = "Customer (" + (order.getUserId() != null ? (order.getUserId().length() > 6 ? order.getUserId().substring(0, 6) : order.getUserId()) : "User") + ")";
        holder.txtCustomerName.setText("Customer: " + custName);
        holder.txtCustomerPhone.setText("Phone: Customer Contact");

        DeliveryAddress addr = order.getDeliveryAddress();
        if (addr != null && addr.getAddressLine() != null && !addr.getAddressLine().isEmpty()) {
            holder.txtCustomerAddress.setText("Delivery: " + addr.getAddressLine() + (addr.getCity() != null ? ", " + addr.getCity() : ""));
        } else {
            holder.txtCustomerAddress.setText("Delivery: Standard Shipping Address");
        }

        double total = order.getTotalPrice() > 0 ? order.getTotalPrice() : order.getTotalAmount();
        holder.txtAmount.setText(com.example.freshcart.utils.CurrencyUtils.formatRupee(total));

        String status = order.getStatus() != null ? order.getStatus().toLowerCase() : "placed";
        if (status.isEmpty() && order.getOrderStatus() != null) status = order.getOrderStatus().toLowerCase();

        String nextStatus = "";
        if (status.equals("placed") || status.equals("new") || status.equals("pending")) {
            holder.txtStatus.setText("Placed (New)");
            holder.txtStatus.setBackgroundTintList(ColorStateList.valueOf(0xFFFEF3C7));
            holder.txtStatus.setTextColor(0xFF92400E);

            holder.btnAction.setVisibility(View.VISIBLE);
            holder.btnAction.setText("Accept & Confirm");
            holder.btnAction.setBackgroundTintList(ColorStateList.valueOf(0xFF059669));
            nextStatus = "confirmed";

        } else if (status.equals("confirmed") || status.equals("preparing") || status.equals("accepted")) {
            holder.txtStatus.setText("Auto-Accepted (Confirmed)");
            holder.txtStatus.setBackgroundTintList(ColorStateList.valueOf(0xFFDCFCE7));
            holder.txtStatus.setTextColor(0xFF15803D);

            holder.btnAction.setVisibility(View.VISIBLE);
            holder.btnAction.setText("Mark Out for Delivery");
            holder.btnAction.setBackgroundTintList(ColorStateList.valueOf(0xFF2563EB));
            nextStatus = "out_for_delivery";

        } else if (status.equals("out_for_delivery") || status.equals("dispatched") || status.equals("shipped")) {
            holder.txtStatus.setText("Out for Delivery");
            holder.txtStatus.setBackgroundTintList(ColorStateList.valueOf(0xFFF3E8FF));
            holder.txtStatus.setTextColor(0xFF6B21A8);

            holder.btnAction.setVisibility(View.VISIBLE);
            holder.btnAction.setText("Mark as Delivered");
            holder.btnAction.setBackgroundTintList(ColorStateList.valueOf(0xFF7C3AED));
            nextStatus = "delivered";

        } else {
            holder.txtStatus.setText("Delivered");
            holder.txtStatus.setBackgroundTintList(ColorStateList.valueOf(0xFFDCFCE7));
            holder.txtStatus.setTextColor(0xFF166534);

            holder.btnAction.setVisibility(View.VISIBLE);
            holder.btnAction.setText("Order Completed");
            holder.btnAction.setBackgroundTintList(ColorStateList.valueOf(0xFF6B7280));
            holder.btnAction.setEnabled(false);
        }

        final String targetNext = nextStatus;
        holder.btnAction.setOnClickListener(v -> {
            if (listener != null && !targetNext.isEmpty()) {
                listener.onAdvanceStatus(order, targetNext);
            }
        });

        if (status.equals("out_for_delivery") || status.equals("dispatched") || status.equals("shipped")) {
            holder.btnTrackDriver.setVisibility(View.VISIBLE);
            if (order.getDeliveryPartnerName() != null && !order.getDeliveryPartnerName().trim().isEmpty()) {
                holder.btnTrackDriver.setText("Track " + order.getDeliveryPartnerName());
            } else {
                holder.btnTrackDriver.setText("Track Driver");
            }
            holder.btnTrackDriver.setOnClickListener(v -> {
                if (listener != null) listener.onTrackDriver(order);
            });
        } else {
            holder.btnTrackDriver.setVisibility(View.GONE);
        }

        holder.rootView.setOnClickListener(v -> {
            if (listener != null) listener.onOrderClick(order);
        });
    }

    @Override
    public int getItemCount() {
        return orderList.size();
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView txtOrderId, txtDate, txtCustomerName, txtCustomerPhone, txtCustomerAddress, txtAmount, txtStatus, btnAction, btnTrackDriver;
        View rootView;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            txtOrderId = itemView.findViewById(R.id.txtVendorOrderId);
            txtDate = itemView.findViewById(R.id.txtVendorOrderDate);
            txtCustomerName = itemView.findViewById(R.id.txtVendorCustomerName);
            txtCustomerPhone = itemView.findViewById(R.id.txtVendorCustomerPhone);
            txtCustomerAddress = itemView.findViewById(R.id.txtVendorCustomerAddress);
            txtAmount = itemView.findViewById(R.id.txtVendorOrderAmount);
            txtStatus = itemView.findViewById(R.id.txtVendorOrderStatus);
            btnAction = itemView.findViewById(R.id.btnVendorOrderAction);
            btnTrackDriver = itemView.findViewById(R.id.btnVendorTrackDriver);
            rootView = itemView.findViewById(R.id.rootVendorOrder);
        }
    }
}
