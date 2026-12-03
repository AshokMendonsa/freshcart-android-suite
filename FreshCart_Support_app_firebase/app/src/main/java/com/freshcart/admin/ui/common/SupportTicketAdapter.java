package com.freshcart.admin.ui.common;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.text.format.DateFormat;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.freshcart.admin.R;
import com.freshcart.admin.data.SupportTicket;
import com.freshcart.admin.ui.utils.ImageUtils;
import com.google.android.material.chip.Chip;

import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class SupportTicketAdapter extends RecyclerView.Adapter<SupportTicketAdapter.TicketViewHolder> {

    private final List<SupportTicket> ticketList;
    private final OnTicketActionListener listener;
    private final Set<String> expandedTicketIds = new HashSet<>();

    public interface OnTicketActionListener {
        void onUpdateStatus(SupportTicket ticket);
        void onDeleteTicket(SupportTicket ticket);
    }

    public SupportTicketAdapter(List<SupportTicket> ticketList, OnTicketActionListener listener) {
        this.ticketList = ticketList;
        this.listener = listener;
    }

    @NonNull
    @Override
    public TicketViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_support_ticket, parent, false);
        return new TicketViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull TicketViewHolder holder, int position) {
        SupportTicket ticket = ticketList.get(position);
        Context context = holder.itemView.getContext();

        // 1. Subject / Issue Type
        String subject = (ticket.getTitle() != null && !ticket.getTitle().trim().isEmpty())
                ? ticket.getTitle()
                : ((ticket.getIssueType() != null && !ticket.getIssueType().trim().isEmpty()) ? ticket.getIssueType() : "Support Ticket");
        holder.tvSubject.setText(subject);

        // 2. Message / Description
        holder.tvMessage.setText(ticket.getDescription() != null ? ticket.getDescription() : "No description provided.");

        // 3. User Name / Guest
        String userName = (ticket.getUserName() != null && !ticket.getUserName().trim().isEmpty())
                ? ticket.getUserName()
                : ((ticket.getGuestName() != null && !ticket.getGuestName().trim().isEmpty()) ? ticket.getGuestName() : "Customer");
        holder.tvGuestName.setText(userName);

        // 4. Date formatting
        if (ticket.getTimestamp() > 0) {
            String dateStr = DateFormat.format("MMM dd, yyyy - hh:mm a", new Date(ticket.getTimestamp())).toString();
            holder.tvDate.setText(dateStr);
        } else if (ticket.getCreatedAt() != null) {
            String dateStr = DateFormat.format("MMM dd, yyyy - hh:mm a", ticket.getCreatedAt().toDate()).toString();
            holder.tvDate.setText(dateStr);
        } else {
            holder.tvDate.setText("Recently");
        }

        // 5. Status Badge
        String status = ticket.getStatus() != null ? ticket.getStatus().toUpperCase() : "OPEN";
        holder.chipStatus.setText(status);
        if ("RESOLVED".equals(status)) {
            holder.chipStatus.setChipBackgroundColorResource(R.color.ticket_resolved);
            holder.chipStatus.setTextColor(Color.WHITE);
        } else if ("IN_PROGRESS".equals(status) || "PENDING".equals(status)) {
            holder.chipStatus.setChipBackgroundColorResource(R.color.warning_amber);
            holder.chipStatus.setTextColor(Color.WHITE);
        } else {
            holder.chipStatus.setChipBackgroundColorResource(R.color.ticket_open);
            holder.chipStatus.setTextColor(Color.WHITE);
        }

        // 6. Priority Badge
        String priority = ticket.getPriority() != null ? ticket.getPriority() : "Normal";
        holder.chipPriority.setText(priority);
        if ("urgent".equalsIgnoreCase(priority) || "critical".equalsIgnoreCase(priority) || "high".equalsIgnoreCase(priority)) {
            holder.chipPriority.setChipBackgroundColorResource(R.color.danger_red_light);
            holder.chipPriority.setTextColor(ContextCompat.getColor(context, R.color.danger_red));
        } else if ("low".equalsIgnoreCase(priority)) {
            holder.chipPriority.setChipBackgroundColorResource(R.color.info_blue_light);
            holder.chipPriority.setTextColor(ContextCompat.getColor(context, R.color.info_blue));
        } else {
            holder.chipPriority.setChipBackgroundColorResource(R.color.surface_elevated);
            holder.chipPriority.setTextColor(ContextCompat.getColor(context, R.color.text_secondary));
        }

        // 7. Attached Image Thumbnail (supports Base64 & Web URLs)
        String imageSrc = ticket.getImageUrl();
        if (imageSrc != null && !imageSrc.trim().isEmpty()) {
            holder.ivAttachedImage.setVisibility(View.VISIBLE);
            ImageUtils.loadProductImage(context, imageSrc, holder.ivAttachedImage);
            holder.ivAttachedImage.setOnClickListener(v -> showFullImageDialog(context, imageSrc));
        } else {
            holder.ivAttachedImage.setVisibility(View.GONE);
        }

        // 8. Action Buttons
        holder.btnUpdate.setOnClickListener(v -> {
            if (listener != null) listener.onUpdateStatus(ticket);
        });

        if (holder.btnDelete != null) {
            holder.btnDelete.setOnClickListener(v -> {
                if (listener != null) listener.onDeleteTicket(ticket);
            });
        }

        // 9. Card Expand / Collapse
        boolean isExpanded = expandedTicketIds.contains(ticket.getId());
        if (isExpanded) {
            holder.layoutExpandedDetails.setVisibility(View.VISIBLE);
            holder.tvMessage.setMaxLines(Integer.MAX_VALUE);
            holder.tvMessage.setEllipsize(null);

            if (ticket.getUserEmail() != null && !ticket.getUserEmail().isEmpty()) {
                holder.tvUserEmail.setVisibility(View.VISIBLE);
                holder.tvUserEmail.setText("Email: " + ticket.getUserEmail());
            } else {
                holder.tvUserEmail.setVisibility(View.GONE);
            }

            if (ticket.getOrderId() != null && !ticket.getOrderId().isEmpty()) {
                holder.tvOrderId.setVisibility(View.VISIBLE);
                holder.tvOrderId.setText("Order ID: " + ticket.getOrderId());
            } else {
                holder.tvOrderId.setVisibility(View.GONE);
            }

            holder.tvIssueType.setVisibility(View.VISIBLE);
            holder.tvIssueType.setText("Issue Type: " + ticket.getIssueType());
        } else {
            holder.layoutExpandedDetails.setVisibility(View.GONE);
            holder.tvMessage.setMaxLines(2);
            holder.tvMessage.setEllipsize(android.text.TextUtils.TruncateAt.END);
        }

        holder.itemView.setOnClickListener(v -> {
            if (isExpanded) {
                expandedTicketIds.remove(ticket.getId());
            } else {
                expandedTicketIds.add(ticket.getId());
            }
            notifyItemChanged(position);
        });
    }

    private void showFullImageDialog(Context context, String imageSrc) {
        Dialog dialog = new Dialog(context);
        View dialogView = LayoutInflater.from(context).inflate(R.layout.dialog_image_preview, null, false);
        dialog.setContentView(dialogView);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        ImageView ivFull = dialogView.findViewById(R.id.ivFullPreview);
        View btnClose = dialogView.findViewById(R.id.btnClosePreview);

        if (ivFull != null) {
            ImageUtils.loadProductImage(context, imageSrc, ivFull);
        }
        if (btnClose != null) {
            btnClose.setOnClickListener(v -> dialog.dismiss());
        }
        dialog.show();
    }

    @Override
    public int getItemCount() {
        return ticketList.size();
    }

    static class TicketViewHolder extends RecyclerView.ViewHolder {
        TextView tvSubject, tvMessage, tvGuestName, tvDate;
        Chip chipStatus, chipPriority;
        Button btnUpdate;
        ImageButton btnDelete;
        ImageView ivAttachedImage;
        View layoutExpandedDetails;
        TextView tvUserEmail, tvOrderId, tvIssueType;

        public TicketViewHolder(@NonNull View itemView) {
            super(itemView);
            tvSubject = itemView.findViewById(R.id.tvSubject);
            tvMessage = itemView.findViewById(R.id.tvMessage);
            tvGuestName = itemView.findViewById(R.id.tvGuestName);
            tvDate = itemView.findViewById(R.id.tvCreatedAt);
            chipStatus = itemView.findViewById(R.id.chipStatus);
            chipPriority = itemView.findViewById(R.id.chipPriority);
            btnUpdate = itemView.findViewById(R.id.btnUpdateStatus);
            btnDelete = itemView.findViewById(R.id.btnDeleteTicket);
            ivAttachedImage = itemView.findViewById(R.id.ivAttachedImage);
            layoutExpandedDetails = itemView.findViewById(R.id.layoutExpandedDetails);
            tvUserEmail = itemView.findViewById(R.id.tvUserEmail);
            tvOrderId = itemView.findViewById(R.id.tvOrderId);
            tvIssueType = itemView.findViewById(R.id.tvIssueType);
        }
    }
}
