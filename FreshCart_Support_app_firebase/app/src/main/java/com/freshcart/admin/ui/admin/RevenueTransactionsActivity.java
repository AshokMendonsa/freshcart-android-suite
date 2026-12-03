package com.freshcart.admin.ui.admin;

import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.freshcart.admin.R;
import com.freshcart.admin.data.Order;
import com.google.android.material.chip.ChipGroup;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class RevenueTransactionsActivity extends AppCompatActivity {

    private FirebaseFirestore db;
    private RecyclerView recyclerTransactions;
    private ProgressBar progressTransactions;
    private TextView tvNoTransactions;
    private ChipGroup chipGroupRoles;

    private List<TransactionModel> allTransactions = new ArrayList<>();
    private List<TransactionModel> filteredTransactions = new ArrayList<>();
    private TransactionAdapter adapter;
    private Map<String, DocumentSnapshot> userCache = new HashMap<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_revenue_transactions);

        db = FirebaseFirestore.getInstance();

        ImageView btnBack = findViewById(R.id.btnTransactionsBack);
        if (btnBack != null) {
            btnBack.setOnClickListener(v -> finish());
        }

        recyclerTransactions = findViewById(R.id.recyclerTransactions);
        progressTransactions = findViewById(R.id.progressTransactions);
        tvNoTransactions = findViewById(R.id.tvNoTransactions);
        chipGroupRoles = findViewById(R.id.chipGroupRoles);

        recyclerTransactions.setLayoutManager(new LinearLayoutManager(this));
        adapter = new TransactionAdapter(filteredTransactions);
        recyclerTransactions.setAdapter(adapter);

        chipGroupRoles.setOnCheckedStateChangeListener((group, checkedIds) -> {
            filterTransactions();
        });

        loadTransactions();
    }

    private void loadTransactions() {
        progressTransactions.setVisibility(View.VISIBLE);
        recyclerTransactions.setVisibility(View.GONE);
        tvNoTransactions.setVisibility(View.GONE);

        // Fetch user data first to cache it
        db.collection("users").get().addOnCompleteListener(userTask -> {
            if (userTask.isSuccessful() && userTask.getResult() != null) {
                for (QueryDocumentSnapshot doc : userTask.getResult()) {
                    userCache.put(doc.getId(), doc);
                }
            }

            // 1. Fetch Orders
            db.collection("orders")
                    .orderBy("timestampPlaced", Query.Direction.DESCENDING)
                    .limit(100)
                    .get()
                    .addOnCompleteListener(orderTask -> {
                        allTransactions.clear();
                        SimpleDateFormat sdf = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault());

                        if (orderTask.isSuccessful() && orderTask.getResult() != null) {
                            for (QueryDocumentSnapshot doc : orderTask.getResult()) {
                                Order order = doc.toObject(Order.class);

                                String userId = doc.contains("userId") ? doc.getString("userId") : (doc.contains("vendorId") ? doc.getString("vendorId") : null);

                                String userName = "Guest Customer";
                                String userRole = "Customer";
                                if (userId != null && userCache.containsKey(userId)) {
                                    DocumentSnapshot userDoc = userCache.get(userId);
                                    if (userDoc != null) {
                                        if (userDoc.contains("name") && userDoc.getString("name") != null) userName = userDoc.getString("name");
                                        else if (userDoc.contains("email") && userDoc.getString("email") != null) userName = userDoc.getString("email");
                                        if (userDoc.contains("role") && userDoc.getString("role") != null) userRole = userDoc.getString("role");
                                    }
                                } else if (doc.contains("guestName") && doc.getString("guestName") != null) {
                                    userName = doc.getString("guestName");
                                    userRole = "Guest";
                                }

                                // Extract real paymentMethod vs paymentStatus
                                String method = "Online";
                                if (doc.contains("paymentMethod") && doc.getString("paymentMethod") != null && !doc.getString("paymentMethod").isEmpty()) {
                                    method = doc.getString("paymentMethod");
                                } else if (doc.contains("method") && doc.getString("method") != null && !doc.getString("method").isEmpty()) {
                                    method = doc.getString("method");
                                } else if (doc.contains("paymentType") && doc.getString("paymentType") != null) {
                                    method = doc.getString("paymentType");
                                }

                                String status = "PAID";
                                if (doc.contains("paymentStatus") && doc.getString("paymentStatus") != null) {
                                    status = doc.getString("paymentStatus");
                                } else if (doc.contains("status") && doc.getString("status") != null) {
                                    String ordStatus = doc.getString("status");
                                    if ("cancelled".equalsIgnoreCase(ordStatus) || "refunded".equalsIgnoreCase(ordStatus)) {
                                        status = "REFUNDED";
                                    }
                                }

                                // If method ended up being "PAID" or "PENDING" due to legacy data, normalize it
                                if ("PAID".equalsIgnoreCase(method) || "COMPLETED".equalsIgnoreCase(method)) {
                                    method = "Online Payment";
                                } else if ("COD".equalsIgnoreCase(method) || "Cash on Delivery".equalsIgnoreCase(method)) {
                                    method = "Cash on Delivery";
                                }

                                double amount = order.getTotalPrice();
                                if (amount == 0.0 && doc.contains("totalAmount") && doc.get("totalAmount") != null) {
                                    try {
                                        amount = doc.getDouble("totalAmount");
                                    } catch (Exception ignored) {}
                                }

                                String dateStr = sdf.format(new Date());
                                if (doc.contains("timestampPlaced") && doc.get("timestampPlaced") != null) {
                                    try {
                                        long ts = doc.getLong("timestampPlaced");
                                        if (ts > 0) dateStr = sdf.format(new Date(ts));
                                    } catch (Exception ignored) {}
                                }

                                String itemsSummary = order.getItemsAsString();
                                if (itemsSummary == null || itemsSummary.isEmpty()) {
                                    itemsSummary = "Order #" + doc.getId();
                                }

                                String title = "Order #" + (doc.getId().length() > 6 ? doc.getId().substring(doc.getId().length() - 6) : doc.getId());

                                allTransactions.add(new TransactionModel(
                                        doc.getId(),
                                        title,
                                        dateStr,
                                        amount,
                                        userName,
                                        userRole,
                                        method,
                                        status,
                                        "ORDER",
                                        itemsSummary,
                                        doc.getId()
                                ));
                            }
                        }

                        // 2. Fetch VIP Subscriptions into Global Transactions
                        db.collection("payments")
                                .orderBy("timestamp", Query.Direction.DESCENDING)
                                .limit(50)
                                .get()
                                .addOnCompleteListener(paymentTask -> {
                                    progressTransactions.setVisibility(View.GONE);
                                    if (paymentTask.isSuccessful() && paymentTask.getResult() != null) {
                                        for (QueryDocumentSnapshot doc : paymentTask.getResult()) {
                                            boolean isVip = "VIP_SUBSCRIPTION".equalsIgnoreCase(doc.getString("type"))
                                                    || (doc.contains("plan") && !doc.contains("orderId"));

                                            if (isVip) {
                                                String plan = doc.getString("plan");
                                                if (plan == null || plan.isEmpty()) plan = "VIP Member";

                                                String userId = doc.getString("userId");
                                                String userName = "VIP Member";
                                                if (userId != null && userCache.containsKey(userId)) {
                                                    DocumentSnapshot userDoc = userCache.get(userId);
                                                    if (userDoc != null && userDoc.contains("name") && userDoc.getString("name") != null) {
                                                        userName = userDoc.getString("name");
                                                    }
                                                }

                                                String method = doc.getString("method");
                                                if (method == null || method.isEmpty()) method = "Stripe";

                                                String status = doc.getString("status");
                                                if (status == null || status.isEmpty()) status = "PAID";

                                                double amount = 0.0;
                                                if (doc.contains("amount") && doc.get("amount") != null) {
                                                    try { amount = doc.getDouble("amount"); } catch (Exception ignored) {}
                                                }

                                                String dateStr = sdf.format(new Date());
                                                if (doc.contains("timestamp") && doc.get("timestamp") != null) {
                                                    try {
                                                        long ts = doc.getLong("timestamp");
                                                        if (ts > 0) dateStr = sdf.format(new Date(ts));
                                                    } catch (Exception ignored) {}
                                                }

                                                String refId = doc.getString("stripePaymentIntentId");
                                                if (refId == null || refId.isEmpty()) refId = doc.getId();

                                                allTransactions.add(new TransactionModel(
                                                        doc.getId(),
                                                        "VIP Subscription • " + plan,
                                                        dateStr,
                                                        amount,
                                                        userName,
                                                        "VIP",
                                                        method,
                                                        status,
                                                        "VIP",
                                                        "Subscription Plan: " + plan,
                                                        refId
                                                ));
                                            }
                                        }
                                    }

                                    // Filter and show
                                    filterTransactions();
                                });
                    });
        });
    }

    private void filterTransactions() {
        filteredTransactions.clear();
        String selectedRole = "All";

        int checkedId = chipGroupRoles.getCheckedChipId();
        if (checkedId == R.id.chipRoleCustomer) selectedRole = "Customer";
        else if (checkedId == R.id.chipRoleVip) selectedRole = "VIP";
        else if (checkedId == R.id.chipRoleVendor) selectedRole = "Vendor";
        else if (checkedId == R.id.chipRoleDelivery) selectedRole = "Delivery";
        else if (checkedId == R.id.chipRoleAdmin) selectedRole = "Admin";

        for (TransactionModel tx : allTransactions) {
            if ("All".equals(selectedRole)) {
                filteredTransactions.add(tx);
            } else if ("VIP".equalsIgnoreCase(selectedRole)) {
                if ("VIP".equalsIgnoreCase(tx.category) || "VIP".equalsIgnoreCase(tx.userRole)) {
                    filteredTransactions.add(tx);
                }
            } else if ("Customer".equalsIgnoreCase(selectedRole)) {
                if ("ORDER".equalsIgnoreCase(tx.category) && ("Customer".equalsIgnoreCase(tx.userRole) || "Guest".equalsIgnoreCase(tx.userRole))) {
                    filteredTransactions.add(tx);
                }
            } else {
                if (tx.userRole != null && tx.userRole.equalsIgnoreCase(selectedRole)) {
                    filteredTransactions.add(tx);
                }
            }
        }

        adapter.updateList(filteredTransactions);

        if (filteredTransactions.isEmpty()) {
            tvNoTransactions.setText("No transactions found for filter.");
            tvNoTransactions.setVisibility(View.VISIBLE);
            recyclerTransactions.setVisibility(View.GONE);
        } else {
            tvNoTransactions.setVisibility(View.GONE);
            recyclerTransactions.setVisibility(View.VISIBLE);
        }
    }
}
