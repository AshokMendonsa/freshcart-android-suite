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

public class VIPPaymentHistoryActivity extends AppCompatActivity {

    private FirebaseFirestore db;
    private RecyclerView recyclerTransactions;
    private ProgressBar progressTransactions;
    private TextView tvNoTransactions;

    private List<TransactionModel> allTransactions = new ArrayList<>();
    private TransactionAdapter adapter;
    private Map<String, DocumentSnapshot> userCache = new HashMap<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_vip_payment_history);

        db = FirebaseFirestore.getInstance();

        ImageView btnBack = findViewById(R.id.btnTransactionsBack);
        if (btnBack != null) {
            btnBack.setOnClickListener(v -> finish());
        }

        recyclerTransactions = findViewById(R.id.recyclerTransactions);
        progressTransactions = findViewById(R.id.progressTransactions);
        tvNoTransactions = findViewById(R.id.tvNoTransactions);

        recyclerTransactions.setLayoutManager(new LinearLayoutManager(this));
        adapter = new TransactionAdapter(allTransactions);
        recyclerTransactions.setAdapter(adapter);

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

            // After getting users, fetch payments
            db.collection("payments")
                    .orderBy("timestamp", Query.Direction.DESCENDING)
                    .limit(100)
                    .get()
                    .addOnCompleteListener(paymentTask -> {
                        progressTransactions.setVisibility(View.GONE);
                        if (paymentTask.isSuccessful() && paymentTask.getResult() != null) {
                            allTransactions.clear();
                            SimpleDateFormat sdf = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault());

                            for (QueryDocumentSnapshot doc : paymentTask.getResult()) {
                                // Strictly check if this record is a VIP subscription
                                boolean isVipRecord = false;
                                String type = doc.getString("type");
                                String plan = doc.getString("plan");
                                String orderId = doc.getString("orderId");

                                if ("VIP_SUBSCRIPTION".equalsIgnoreCase(type)) {
                                    isVipRecord = true;
                                } else if (plan != null && !plan.isEmpty() && orderId == null) {
                                    isVipRecord = true;
                                }

                                if (!isVipRecord) {
                                    // Skip grocery orders / other transactions
                                    continue;
                                }

                                String userId = doc.getString("userId");
                                String userName = "VIP Member";
                                String userEmail = "";
                                if (userId != null && userCache.containsKey(userId)) {
                                    DocumentSnapshot userDoc = userCache.get(userId);
                                    if (userDoc != null) {
                                        if (userDoc.contains("name") && userDoc.getString("name") != null) {
                                            userName = userDoc.getString("name");
                                        } else if (userDoc.contains("email")) {
                                            userName = userDoc.getString("email");
                                        }
                                        if (userDoc.contains("email")) {
                                            userEmail = userDoc.getString("email");
                                        }
                                    }
                                }

                                String method = doc.getString("method");
                                if (method == null || method.isEmpty()) method = "Stripe";

                                if (plan == null || plan.isEmpty()) plan = "3 Months";

                                double amount = 0.0;
                                if (doc.contains("amount") && doc.get("amount") != null) {
                                    try {
                                        amount = doc.getDouble("amount");
                                    } catch (Exception e) {
                                        amount = 399.0;
                                    }
                                }

                                String dateStr = sdf.format(new Date());
                                if (doc.contains("timestamp") && doc.get("timestamp") != null) {
                                    try {
                                        long ts = doc.getLong("timestamp");
                                        if (ts > 0) dateStr = sdf.format(new Date(ts));
                                    } catch (Exception ignored) {}
                                }

                                String status = doc.getString("status");
                                if (status == null || status.isEmpty()) status = "PAID";

                                String title = "VIP Subscription • " + plan;
                                String details = "Subscription Plan: " + plan + (userEmail.isEmpty() ? "" : ("\nAccount: " + userEmail));
                                String refId = doc.getString("stripePaymentIntentId");
                                if (refId == null || refId.isEmpty()) refId = doc.getId();

                                allTransactions.add(new TransactionModel(
                                        doc.getId(),
                                        title,
                                        dateStr,
                                        amount,
                                        userName,
                                        plan, // Plan shown in role field
                                        method,
                                        status,
                                        "VIP",
                                        details,
                                        refId
                                ));
                            }

                            adapter.notifyDataSetChanged();
                            if (allTransactions.isEmpty()) {
                                tvNoTransactions.setText("No VIP subscription records found.");
                                tvNoTransactions.setVisibility(View.VISIBLE);
                                recyclerTransactions.setVisibility(View.GONE);
                            } else {
                                tvNoTransactions.setVisibility(View.GONE);
                                recyclerTransactions.setVisibility(View.VISIBLE);
                            }
                        } else {
                            Toast.makeText(this, "Failed to load VIP payments", Toast.LENGTH_SHORT).show();
                        }
                    });
        });
    }
}
