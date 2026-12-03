package com.freshcart.admin.ui.common;

import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.freshcart.admin.R;
import com.freshcart.admin.data.SupportTicket;
import com.freshcart.admin.utils.StripeRefundManager;
import com.google.android.material.chip.ChipGroup;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class SupportTicketActivity extends AppCompatActivity {

    private FirebaseFirestore db;
    private RecyclerView rvTickets;
    private SupportTicketAdapter adapter;
    private List<SupportTicket> allTickets = new ArrayList<>();
    private List<SupportTicket> filteredTickets = new ArrayList<>();
    
    private TextView tvTicketCount, chipCriticalCount;
    private ChipGroup chipGroupTicketStatus;
    
    private ListenerRegistration ticketsListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_support_tickets);
        
        db = FirebaseFirestore.getInstance();
        
        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        
        tvTicketCount = findViewById(R.id.tvTicketCount);
        chipCriticalCount = findViewById(R.id.chipCriticalCount);
        chipGroupTicketStatus = findViewById(R.id.chipGroupTicketStatus);
        
        rvTickets = findViewById(R.id.rvSupportTickets);
        rvTickets.setLayoutManager(new LinearLayoutManager(this));
        adapter = new SupportTicketAdapter(filteredTickets, new SupportTicketAdapter.OnTicketActionListener() {
            @Override
            public void onUpdateStatus(SupportTicket ticket) {
                showUpdateStatusDialog(ticket);
            }

            @Override
            public void onDeleteTicket(SupportTicket ticket) {
                deleteTicket(ticket);
            }
        });
        rvTickets.setAdapter(adapter);
        
        chipGroupTicketStatus.setOnCheckedChangeListener((group, checkedId) -> applyFilters());
        
        fetchTickets();
    }
    
    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
    
    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (ticketsListener != null) {
            ticketsListener.remove();
            ticketsListener = null;
        }
    }
    
    private void fetchTickets() {
        findViewById(R.id.progressBar).setVisibility(View.VISIBLE);
        ticketsListener = db.collection("supportTickets")
                .orderBy("timestamp", com.google.firebase.firestore.Query.Direction.DESCENDING)
                .addSnapshotListener((value, error) -> {
                    findViewById(R.id.progressBar).setVisibility(View.GONE);
                    if (error != null) {
                        Toast.makeText(this, "Failed to load tickets: " + error.getMessage(), Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (value != null) {
                        allTickets.clear();
                        int criticalCount = 0;
                        for (DocumentSnapshot doc : value.getDocuments()) {
                            SupportTicket ticket = doc.toObject(SupportTicket.class);
                            if (ticket != null) {
                                ticket.setId(doc.getId());
                                allTickets.add(ticket);
                                
                                String priority = ticket.getPriority();
                                if (("urgent".equalsIgnoreCase(priority) || "critical".equalsIgnoreCase(priority)) 
                                    && !"resolved".equalsIgnoreCase(ticket.getStatus())) {
                                    criticalCount++;
                                }
                            }
                        }
                        
                        chipCriticalCount.setText(criticalCount + " Critical");
                        chipCriticalCount.setVisibility(criticalCount > 0 ? View.VISIBLE : View.GONE);
                        
                        applyFilters();
                    }
                });
    }
    
    private void applyFilters() {
        filteredTickets.clear();
        
        int checkedChipId = chipGroupTicketStatus.getCheckedChipId();
        String selectedStatus = "all";
        if (checkedChipId == R.id.chipTicketOpen) selectedStatus = "open";
        else if (checkedChipId == R.id.chipTicketPending) selectedStatus = "in_progress";
        else if (checkedChipId == R.id.chipTicketResolved) selectedStatus = "resolved";
        
        for (SupportTicket ticket : allTickets) {
            String st = ticket.getStatus() != null ? ticket.getStatus().toLowerCase() : "open";
            if ("all".equals(selectedStatus)) {
                filteredTickets.add(ticket);
            } else if ("open".equals(selectedStatus) && "open".equals(st)) {
                filteredTickets.add(ticket);
            } else if ("in_progress".equals(selectedStatus) && ("in progress".equals(st) || "in_progress".equals(st) || "pending".equals(st))) {
                filteredTickets.add(ticket);
            } else if ("resolved".equals(selectedStatus) && ("resolved".equals(st) || "closed".equals(st))) {
                filteredTickets.add(ticket);
            }
        }
        
        tvTicketCount.setText(filteredTickets.size() + " tickets");
        adapter.notifyDataSetChanged();
    }
    
    /**
     * Shows dialog to update ticket status - now with "Refund" option.
     */
    private void showUpdateStatusDialog(SupportTicket ticket) {
        String[] options = {"Open", "In Progress", "Resolved", "💸 Issue Full Refund", "💸 Issue Partial Refund"};
        
        new AlertDialog.Builder(this)
            .setTitle("Manage Ticket: " + ticket.getIssueType())
            .setItems(options, (dialog, which) -> {
                switch (which) {
                    case 0: updateTicketStatus(ticket, "open"); break;
                    case 1: updateTicketStatus(ticket, "pending"); break;
                    case 2: updateTicketStatus(ticket, "resolved"); break;
                    case 3: confirmFullRefund(ticket); break;
                    case 4: showPartialRefundDialog(ticket); break;
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void updateTicketStatus(SupportTicket ticket, String newStatus) {
        db.collection("supportTickets").document(ticket.getId())
            .update("status", newStatus)
            .addOnSuccessListener(aVoid -> Toast.makeText(this, "Status updated to " + newStatus, Toast.LENGTH_SHORT).show())
            .addOnFailureListener(e -> Toast.makeText(this, "Failed to update status", Toast.LENGTH_SHORT).show());
    }

    /** Prompt admin to confirm a full Stripe refund */
    private void confirmFullRefund(SupportTicket ticket) {
        String orderId = ticket.getOrderId() != null ? ticket.getOrderId() : "(no order)";
        
        new AlertDialog.Builder(this)
            .setTitle("Issue Full Refund?")
            .setMessage("This will look up the Stripe PaymentIntent for Order: " + orderId
                + "\nand issue a full refund to the customer's card."
                + "\n\nThis action cannot be undone.")
            .setPositiveButton("Issue Refund", (d, w) -> lookupAndRefund(ticket, -1))
            .setNegativeButton("Cancel", null)
            .show();
    }

    /** Show dialog to enter partial refund amount */
    private void showPartialRefundDialog(SupportTicket ticket) {
        EditText input = new EditText(this);
        input.setHint("Refund amount in ₹ (e.g. 150)");
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        
        new AlertDialog.Builder(this)
            .setTitle("Partial Refund Amount")
            .setView(input)
            .setPositiveButton("Issue Refund", (d, w) -> {
                String amountStr = input.getText().toString().trim();
                if (amountStr.isEmpty()) {
                    Toast.makeText(this, "Enter an amount", Toast.LENGTH_SHORT).show();
                    return;
                }
                int amountInPaise = (int)(Double.parseDouble(amountStr) * 100);
                lookupAndRefund(ticket, amountInPaise);
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    /**
     * Looks up the PaymentIntent ID from the `payments` Firestore collection
     * using the order ID stored in the ticket, then calls StripeRefundManager.
     *
     * @param amountInPaise  -1 for full refund, positive for partial refund
     */
    private void lookupAndRefund(SupportTicket ticket, int amountInPaise) {
        String orderId = ticket.getOrderId();
        if (orderId == null || orderId.isEmpty()) {
            // No order linked - show input for manual PaymentIntent ID
            showManualPaymentIntentInput(ticket, amountInPaise);
            return;
        }

        Toast.makeText(this, "Looking up payment...", Toast.LENGTH_SHORT).show();

        db.collection("payments")
            .whereEqualTo("orderId", orderId)
            .limit(1)
            .get()
            .addOnSuccessListener(snapshot -> {
                if (snapshot.isEmpty()) {
                    // Payment record not found - ask admin to enter it manually
                    showManualPaymentIntentInput(ticket, amountInPaise);
                } else {
                    DocumentSnapshot doc = snapshot.getDocuments().get(0);
                    String paymentIntentId = doc.getString("stripePaymentIntentId");
                    if (paymentIntentId == null || paymentIntentId.isEmpty()) {
                        // PaymentIntent ID not stored - ask admin
                        showManualPaymentIntentInput(ticket, amountInPaise);
                    } else {
                        executeRefund(ticket, paymentIntentId, amountInPaise, doc.getId());
                    }
                }
            })
            .addOnFailureListener(e -> showManualPaymentIntentInput(ticket, amountInPaise));
    }

    /** Ask admin to manually enter Stripe PaymentIntent ID */
    private void showManualPaymentIntentInput(SupportTicket ticket, int amountInPaise) {
        EditText input = new EditText(this);
        input.setHint("Stripe PaymentIntent ID (pi_xxx...)");
        
        new AlertDialog.Builder(this)
            .setTitle("Enter Payment Intent ID")
            .setMessage("No automatic record found. Paste the Stripe PaymentIntent ID from your Stripe Dashboard.")
            .setView(input)
            .setPositiveButton("Proceed", (d, w) -> {
                String piId = input.getText().toString().trim();
                if (!piId.startsWith("pi_")) {
                    Toast.makeText(this, "Invalid PaymentIntent ID", Toast.LENGTH_SHORT).show();
                    return;
                }
                executeRefund(ticket, piId, amountInPaise, null);
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    /** Calls StripeRefundManager and updates Firestore on success */
    private void executeRefund(SupportTicket ticket, String paymentIntentId, int amountInPaise, String paymentDocId) {
        Toast.makeText(this, "Processing refund...", Toast.LENGTH_SHORT).show();

        if (amountInPaise <= 0) {
            // Full refund
            StripeRefundManager.issueFullRefund(
                paymentIntentId,
                "requested_by_customer",
                new StripeRefundManager.RefundCallback() {
                    @Override
                    public void onSuccess(String refundId) {
                        runOnUiThread(() -> onRefundSuccess(ticket, refundId, paymentDocId, "REFUNDED"));
                    }
                    @Override
                    public void onFailure(String error) {
                        runOnUiThread(() -> Toast.makeText(SupportTicketActivity.this, "Refund failed: " + error, Toast.LENGTH_LONG).show());
                    }
                }
            );
        } else {
            // Partial refund
            StripeRefundManager.issuePartialRefund(
                paymentIntentId,
                amountInPaise,
                "requested_by_customer",
                new StripeRefundManager.RefundCallback() {
                    @Override
                    public void onSuccess(String refundId) {
                        runOnUiThread(() -> onRefundSuccess(ticket, refundId, paymentDocId, "PARTIAL_REFUND"));
                    }
                    @Override
                    public void onFailure(String error) {
                        runOnUiThread(() -> Toast.makeText(SupportTicketActivity.this, "Partial refund failed: " + error, Toast.LENGTH_LONG).show());
                    }
                }
            );
        }
    }

    private void onRefundSuccess(SupportTicket ticket, String refundId, String paymentDocId, String newPaymentStatus) {
        Toast.makeText(this, "Refund issued! ID: " + refundId, Toast.LENGTH_LONG).show();

        // Update ticket to "resolved" with refund note
        Map<String, Object> ticketUpdate = new HashMap<>();
        ticketUpdate.put("status", "resolved");
        ticketUpdate.put("refundId", refundId);
        ticketUpdate.put("refundedAt", System.currentTimeMillis());
        db.collection("supportTickets").document(ticket.getId()).update(ticketUpdate);

        // Update payment record status if we have the doc ID
        if (paymentDocId != null) {
            Map<String, Object> paymentUpdate = new HashMap<>();
            paymentUpdate.put("status", newPaymentStatus);
            paymentUpdate.put("refundId", refundId);
            db.collection("payments").document(paymentDocId).update(paymentUpdate);
        }
    }

    private void deleteTicket(SupportTicket ticket) {
        new AlertDialog.Builder(this)
                .setTitle("Delete Ticket")
                .setMessage("Are you sure you want to delete this support ticket? This action cannot be undone.")
                .setPositiveButton("Delete", (dialog, which) -> {
                    findViewById(R.id.progressBar).setVisibility(View.VISIBLE);
                    db.collection("supportTickets").document(ticket.getId())
                            .delete()
                            .addOnSuccessListener(aVoid -> {
                                findViewById(R.id.progressBar).setVisibility(View.GONE);
                                Toast.makeText(SupportTicketActivity.this, "Ticket deleted successfully", Toast.LENGTH_SHORT).show();
                            })
                            .addOnFailureListener(e -> {
                                findViewById(R.id.progressBar).setVisibility(View.GONE);
                                Toast.makeText(SupportTicketActivity.this, "Failed to delete ticket: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                            });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
