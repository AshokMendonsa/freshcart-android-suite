package com.freshcart.admin.ui.admin;

import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;
import com.freshcart.admin.R;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class TransactionAdapter extends RecyclerView.Adapter<TransactionAdapter.TransactionViewHolder> {

    private List<TransactionModel> transactionList;
    private final Set<String> expandedTxIds = new HashSet<>();

    public TransactionAdapter(List<TransactionModel> transactionList) {
        this.transactionList = transactionList;
    }

    // Constructor with listener kept for backwards compatibility if needed
    public TransactionAdapter(List<TransactionModel> transactionList, Object ignoredListener) {
        this.transactionList = transactionList;
    }

    public void updateList(List<TransactionModel> newList) {
        this.transactionList = newList;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public TransactionViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.list_item_transaction, parent, false);
        return new TransactionViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull TransactionViewHolder holder, int position) {
        TransactionModel tx = transactionList.get(position);
        String txId = tx.id != null ? tx.id : ("tx_" + position);

        holder.tvTransactionOrderId.setText(tx.title != null && !tx.title.isEmpty() ? tx.title : ("Order #" + tx.id));
        holder.tvTransactionDate.setText(tx.date != null ? tx.date : "Recent");
        holder.tvTransactionAmount.setText(com.freshcart.admin.utils.CurrencyUtils.formatRupee(tx.amount));
        holder.tvTransactionUserName.setText(tx.userName != null ? tx.userName : "Unknown");

        // Role vs VIP Plan label
        if ("VIP".equalsIgnoreCase(tx.category) || (tx.userRole != null && (tx.userRole.contains("Month") || tx.userRole.contains("Year") || tx.userRole.contains("Week")))) {
            holder.tvLabelRole.setText("Plan");
            holder.tvTransactionRole.setText(tx.userRole != null ? tx.userRole : "VIP Member");
            holder.tvTransactionRole.setTextColor(Color.parseColor("#EAB308")); // Gold VIP
        } else {
            holder.tvLabelRole.setText("Role");
            String role = tx.userRole != null ? tx.userRole : "Customer";
            holder.tvTransactionRole.setText(role.substring(0, 1).toUpperCase() + role.substring(1));
            holder.tvTransactionRole.setTextColor(ContextCompat.getColor(holder.itemView.getContext(), R.color.info_blue));
        }

        // Method
        String method = tx.paymentMethod != null && !tx.paymentMethod.isEmpty() ? tx.paymentMethod : "Online";
        holder.tvTransactionMethod.setText(method);

        // Status badge & details
        String status = tx.paymentStatus != null ? tx.paymentStatus.toUpperCase() : "PAID";
        holder.tvTransactionStatusBadge.setText("STATUS: " + status);
        if ("REFUNDED".equals(status)) {
            holder.tvTransactionStatusBadge.setBackgroundColor(Color.parseColor("#FEE2E2"));
            holder.tvTransactionStatusBadge.setTextColor(Color.parseColor("#DC2626"));
        } else if ("PENDING".equals(status)) {
            holder.tvTransactionStatusBadge.setBackgroundColor(Color.parseColor("#FEF3C7"));
            holder.tvTransactionStatusBadge.setTextColor(Color.parseColor("#D97706"));
        } else if ("FAILED".equals(status)) {
            holder.tvTransactionStatusBadge.setBackgroundColor(Color.parseColor("#FEE2E2"));
            holder.tvTransactionStatusBadge.setTextColor(Color.parseColor("#DC2626"));
        } else {
            holder.tvTransactionStatusBadge.setBackgroundColor(Color.parseColor("#DCFCE7"));
            holder.tvTransactionStatusBadge.setTextColor(Color.parseColor("#166534"));
        }

        // Expansion logic
        boolean isExpanded = expandedTxIds.contains(txId);
        holder.llExpandedTransactionDetails.setVisibility(isExpanded ? View.VISIBLE : View.GONE);
        holder.ivTransactionExpand.setRotation(isExpanded ? 90f : 0f);

        holder.tvTransactionRefId.setText("Transaction Ref: " + (tx.referenceId != null && !tx.referenceId.isEmpty() ? tx.referenceId : txId));
        holder.tvTransactionDetails.setText(tx.details != null && !tx.details.isEmpty() ? tx.details : ("Payment verified via " + method + " • " + tx.date));

        holder.itemView.setOnClickListener(v -> {
            int pos = holder.getAdapterPosition();
            if (pos != RecyclerView.NO_POSITION && pos < transactionList.size()) {
                String id = transactionList.get(pos).id != null ? transactionList.get(pos).id : ("tx_" + pos);
                if (expandedTxIds.contains(id)) {
                    expandedTxIds.remove(id);
                } else {
                    expandedTxIds.add(id);
                }
                notifyItemChanged(pos);
            }
        });
    }

    @Override
    public int getItemCount() {
        return transactionList != null ? transactionList.size() : 0;
    }

    public static class TransactionViewHolder extends RecyclerView.ViewHolder {
        TextView tvTransactionOrderId, tvTransactionDate, tvTransactionAmount;
        TextView tvTransactionUserName, tvLabelRole, tvTransactionRole, tvTransactionMethod;
        TextView tvTransactionRefId, tvTransactionStatusBadge, tvTransactionDetails;
        ImageView ivTransactionExpand;
        LinearLayout llExpandedTransactionDetails;

        public TransactionViewHolder(@NonNull View itemView) {
            super(itemView);
            tvTransactionOrderId = itemView.findViewById(R.id.tvTransactionOrderId);
            tvTransactionDate = itemView.findViewById(R.id.tvTransactionDate);
            tvTransactionAmount = itemView.findViewById(R.id.tvTransactionAmount);
            tvTransactionUserName = itemView.findViewById(R.id.tvTransactionUserName);
            tvLabelRole = itemView.findViewById(R.id.tvLabelRole);
            tvTransactionRole = itemView.findViewById(R.id.tvTransactionRole);
            tvTransactionMethod = itemView.findViewById(R.id.tvTransactionMethod);
            tvTransactionRefId = itemView.findViewById(R.id.tvTransactionRefId);
            tvTransactionStatusBadge = itemView.findViewById(R.id.tvTransactionStatusBadge);
            tvTransactionDetails = itemView.findViewById(R.id.tvTransactionDetails);
            ivTransactionExpand = itemView.findViewById(R.id.ivTransactionExpand);
            llExpandedTransactionDetails = itemView.findViewById(R.id.llExpandedTransactionDetails);
        }
    }
}

