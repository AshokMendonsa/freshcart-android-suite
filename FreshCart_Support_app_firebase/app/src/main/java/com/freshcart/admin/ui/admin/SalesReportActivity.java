package com.freshcart.admin.ui.admin;

import android.os.Bundle;
import androidx.core.content.ContextCompat;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.freshcart.admin.R;
import com.freshcart.admin.data.FirebaseOperations;
import com.freshcart.admin.data.SalesReport;
import com.freshcart.admin.databinding.ActivitySalesReportBinding;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import com.freshcart.admin.ui.utils.ThemeUtils;
import com.freshcart.admin.ui.common.DashboardActivity;
import com.freshcart.admin.ui.common.ProfileDialogFragment;
import com.freshcart.admin.ui.auth.LoginActivity;

public class SalesReportActivity extends AppCompatActivity {

    private ActivitySalesReportBinding binding;
    private FirebaseFirestore db;
    private CollectionReference ordersRef;
    private CollectionReference reportsRef;

    private List<SalesReport> reportsList = new ArrayList<>();
    private ReportAdapter adapter;

    private double totalSalesSum = 0.0;
    private int totalOrdersCount = 0;
    private String topSellingCategoryStr = "Fruits"; // Default mock top category
    private SimpleDateFormat dateStrFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());
    private com.google.firebase.firestore.ListenerRegistration reportsListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySalesReportBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        // Apply dynamic theme accent colors appwide
        ThemeUtils.applyTheme(this);

        // Initialize Firestore
        db = FirebaseFirestore.getInstance();
        ordersRef = db.collection("orders");
        reportsRef = db.collection("salesReports");

        // Setup RecyclerView with performance optimizations
        binding.rvReports.setLayoutManager(new LinearLayoutManager(this));
        binding.rvReports.setHasFixedSize(true);
        binding.rvReports.setItemViewCacheSize(20);
        adapter = new ReportAdapter(reportsList);
        binding.rvReports.setAdapter(adapter);

        // Fetch current orders to calculate live KPIs
        calculateLiveKpis();

        // Generate Report Button Click
        binding.btnGenerateReport.setOnClickListener(v -> generateAndSaveReport());

        // Return to admin panel button
        binding.btnBackHome.setOnClickListener(v -> finish());

        // Profile Button Click (top-right avatar)
        View btnProfile = binding.getRoot().findViewById(R.id.btnProfile);
        if (btnProfile != null) {
            btnProfile.setOnClickListener(v -> {
                ProfileDialogFragment.newInstance().show(getSupportFragmentManager(), "profile");
            });
        }

        // Setup Fixed Bottom Navigation Bar Click Listeners
        View navHome = findViewById(R.id.nav_home);
        View navMap = findViewById(R.id.nav_map);
        View navProfile = findViewById(R.id.nav_profile);
        View navLogout = findViewById(R.id.nav_logout);

        if (navHome != null) {
            navHome.setOnClickListener(v -> {
                android.content.Intent homeIntent = new android.content.Intent(SalesReportActivity.this, DashboardActivity.class);
                homeIntent.setFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP | android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP);
                startActivity(homeIntent);
                finish();
            });
        }

        if (navMap != null) {
            navMap.setOnClickListener(v -> {
                android.content.Intent mapIntent = new android.content.Intent(SalesReportActivity.this, DashboardActivity.class);
                mapIntent.setFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP | android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP);
                mapIntent.putExtra("targetTab", "maps");
                startActivity(mapIntent);
                finish();
            });
        }

        if (navProfile != null) {
            navProfile.setOnClickListener(v -> {
                ProfileDialogFragment.newInstance().show(getSupportFragmentManager(), "profile");
            });
        }

        if (navLogout != null) {
            navLogout.setOnClickListener(v -> {
                com.google.firebase.auth.FirebaseAuth.getInstance().signOut();
                Toast.makeText(SalesReportActivity.this, "Logged out successfully", Toast.LENGTH_SHORT).show();
                android.content.Intent loginIntent = new android.content.Intent(SalesReportActivity.this, LoginActivity.class);
                loginIntent.setFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK | android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(loginIntent);
                finish();
            });
        }
    }

    /**
     * Firebase Operation & Analytics Logic: Fetch orders, sum sales, count records in real-time
     */
    private void calculateLiveKpis() {
        ordersRef.get().addOnSuccessListener(queryDocumentSnapshots -> {
            totalSalesSum = 0.0;
            totalOrdersCount = 0;
            Map<String, Integer> categoryCounts = new HashMap<>();

            for (QueryDocumentSnapshot doc : queryDocumentSnapshots) {
                // Read price total
                Double total = doc.getDouble("totalAmount");
                if (total != null) {
                    totalSalesSum += total;
                }
                totalOrdersCount++;

                // Track category frequencies by analyzing items (supports List and legacy String representation)
                Object itemsObj = doc.get("items");
                if (itemsObj instanceof List) {
                    List<?> list = (List<?>) itemsObj;
                    for (Object itemObj : list) {
                        String item = String.valueOf(itemObj).toLowerCase();
                        categorizeItem(item, categoryCounts);
                    }
                } else if (itemsObj instanceof String) {
                    String items = ((String) itemsObj).toLowerCase();
                    categorizeItem(items, categoryCounts);
                }
            }

            // Find top selling category
            String topCategory = "Fruits"; // fallback
            int maxCount = 0;
            for (Map.Entry<String, Integer> entry : categoryCounts.entrySet()) {
                if (entry.getValue() > maxCount) {
                    maxCount = entry.getValue();
                    topCategory = entry.getKey();
                }
            }
            topSellingCategoryStr = topCategory;

            // Update UI widgets
            binding.tvKpiTotalSales.setText(com.freshcart.admin.utils.CurrencyUtils.formatRupee(totalSalesSum));
            binding.tvKpiTotalOrders.setText(String.valueOf(totalOrdersCount));
            binding.tvKpiTopCategory.setText(topSellingCategoryStr);

        }).addOnFailureListener(e -> {
            Toast.makeText(this, "Failed to compute live KPIs: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        });
    }

    private void categorizeItem(String item, Map<String, Integer> categoryCounts) {
        if (item.contains("milk") || item.contains("dairy")) {
            categoryCounts.put("Dairy", categoryCounts.getOrDefault("Dairy", 0) + 1);
        }
        if (item.contains("banana") || item.contains("apple") || item.contains("fruit") || item.contains("orange")) {
            categoryCounts.put("Fruits", categoryCounts.getOrDefault("Fruits", 0) + 1);
        }
        if (item.contains("bread") || item.contains("wheat") || item.contains("bakery")) {
            categoryCounts.put("Bakery", categoryCounts.getOrDefault("Bakery", 0) + 1);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        fetchReportsHistory();
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (reportsListener != null) {
            reportsListener.remove();
            reportsListener = null;
        }
    }

    /**
     * Firebase Operation: Fetch previously compiled reports using Snapshot Listener (real-time updates)
     */
    private void fetchReportsHistory() {
        if (reportsListener != null) {
            reportsListener.remove();
        }
        reportsListener = reportsRef.orderBy("reportDate", com.google.firebase.firestore.Query.Direction.DESCENDING)
                .addSnapshotListener((value, error) -> {
                    if (error != null) {
                        Toast.makeText(this, "Failed to load reports history: " + error.getMessage(), Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (value != null) {
                        reportsList.clear();
                        for (QueryDocumentSnapshot doc : value) {
                            SalesReport report = doc.toObject(SalesReport.class);
                            if (report.getReportId() == null) {
                                report.setReportId(doc.getId());
                            }
                            reportsList.add(report);
                        }
                        adapter.notifyDataSetChanged();
                    }
                });
    }

    /**
     * Firebase Operation: Save compiled aggregate statistics report to Firestore using centralized operations class
     */
    private void generateAndSaveReport() {
        if (totalOrdersCount == 0) {
            Toast.makeText(this, "No orders available to compile a report", Toast.LENGTH_SHORT).show();
            return;
        }

        String reportId = reportsRef.document().getId();
        String todayDateStr = dateStrFormat.format(new Date());

        SalesReport report = new SalesReport(
                reportId,
                todayDateStr,
                totalSalesSum,
                totalOrdersCount,
                topSellingCategoryStr
        );

        FirebaseOperations.saveSalesReport(report,
                aVoid -> {
                    Toast.makeText(SalesReportActivity.this, "Today's report saved successfully!", Toast.LENGTH_SHORT).show();
                    calculateLiveKpis(); // Refresh totals
                },
                e -> {
                    Toast.makeText(SalesReportActivity.this, "Failed to save report: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
    }

    /**
     * RecyclerView Adapter to render reports history list.
     */
    private class ReportAdapter extends RecyclerView.Adapter<ReportAdapter.ReportViewHolder> {
        private List<SalesReport> list;

        public ReportAdapter(List<SalesReport> list) {
            this.list = list;
        }

        @NonNull
        @Override
        public ReportViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(android.R.layout.simple_list_item_2, parent, false);
            return new ReportViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ReportViewHolder holder, int position) {
            SalesReport item = list.get(position);
            
            holder.text1.setText("Report: " + item.getReportDate());
            holder.text1.setTextColor(ContextCompat.getColor(holder.itemView.getContext(), android.R.color.white));
            holder.text2.setText("Revenue: ₹" + String.format("%.2f", item.getTotalRevenue()) + 
                    " | Orders: " + item.getTotalOrdersProcessed() + 
                    " | Top Category: " + item.getTopSellingCategory());
            holder.text2.setTextColor(ContextCompat.getColor(holder.itemView.getContext(), R.color.text_secondary));
        }

        @Override
        public int getItemCount() {
            return list.size();
        }

        class ReportViewHolder extends RecyclerView.ViewHolder {
            TextView text1;
            TextView text2;

            public ReportViewHolder(@NonNull View itemView) {
                super(itemView);
                text1 = itemView.findViewById(android.R.id.text1);
                text2 = itemView.findViewById(android.R.id.text2);
                
                itemView.setPadding(16, 24, 16, 24);
                itemView.setBackgroundColor(ContextCompat.getColor(itemView.getContext(), R.color.card_background));
            }
        }
    }
}
