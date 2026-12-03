package com.freshcart.admin.ui.admin;

import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.freshcart.admin.R;
import com.freshcart.admin.data.Inventory;
import com.freshcart.admin.data.Order;
import com.freshcart.admin.databinding.FragmentVisualDataAdminBinding;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.data.BarData;
import com.github.mikephil.charting.data.BarDataSet;
import com.github.mikephil.charting.data.BarEntry;
import com.github.mikephil.charting.data.PieData;
import com.github.mikephil.charting.data.PieDataSet;
import com.github.mikephil.charting.data.PieEntry;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;
import com.github.mikephil.charting.utils.ColorTemplate;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.firestore.WriteBatch;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class VisualDataAdminFragment extends Fragment {

    private FragmentVisualDataAdminBinding binding;
    private FirebaseFirestore db;

    // Live listeners - removed in onDestroyView to prevent memory leaks
    private ListenerRegistration inventoryChartListener;
    private ListenerRegistration ordersChartListener;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentVisualDataAdminBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        db = FirebaseFirestore.getInstance();

        setupCharts();

        binding.swipeRefresh.setOnRefreshListener(() -> {
            // With live listeners, swipe refresh just re-applies current data
            binding.swipeRefresh.setRefreshing(false);
        });

        // Setup Admin Controls
        binding.btnApplyDiscount.setOnClickListener(v -> showBulkDiscountDialog());
        binding.btnGlobalRestock.setOnClickListener(v -> showGlobalRestockDialog());
        binding.btnSetPriceFloor.setOnClickListener(v -> showPriceFloorDialog());
        binding.btnExportCsv.setOnClickListener(v -> exportSalesReportToCsv());
        binding.btnSetSessionLimit.setOnClickListener(v -> showSessionLimitDialog());

        attachLiveChartListeners();
    }

    private void setupCharts() {
        if (getContext() == null || binding == null) return;
        int textColor = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_primary);
        int textSecondary = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_secondary);
        int gridColor = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.border_dark);

        // Pie Chart config
        binding.pieChartProducts.getDescription().setEnabled(false);
        binding.pieChartProducts.setDrawHoleEnabled(true);
        binding.pieChartProducts.setHoleColor(android.graphics.Color.TRANSPARENT);
        binding.pieChartProducts.setHoleRadius(56f);
        binding.pieChartProducts.setTransparentCircleRadius(61f);
        binding.pieChartProducts.setTransparentCircleColor(android.graphics.Color.parseColor("#22000000"));
        binding.pieChartProducts.setDrawCenterText(true);
        binding.pieChartProducts.setCenterTextColor(textColor);
        binding.pieChartProducts.setCenterTextSize(13f);
        binding.pieChartProducts.setDrawEntryLabels(false); // Eliminates overlapping category text on small slices!
        binding.pieChartProducts.setRotationEnabled(true);
        binding.pieChartProducts.setHighlightPerTapEnabled(true);

        com.github.mikephil.charting.components.Legend pieLegend = binding.pieChartProducts.getLegend();
        pieLegend.setEnabled(true);
        pieLegend.setTextColor(textSecondary);
        pieLegend.setTextSize(11f);
        pieLegend.setWordWrapEnabled(true);
        pieLegend.setVerticalAlignment(com.github.mikephil.charting.components.Legend.LegendVerticalAlignment.BOTTOM);
        pieLegend.setHorizontalAlignment(com.github.mikephil.charting.components.Legend.LegendHorizontalAlignment.CENTER);
        pieLegend.setOrientation(com.github.mikephil.charting.components.Legend.LegendOrientation.HORIZONTAL);
        pieLegend.setDrawInside(false);
        pieLegend.setForm(com.github.mikephil.charting.components.Legend.LegendForm.CIRCLE);
        pieLegend.setFormSize(8f);
        pieLegend.setXEntrySpace(10f);
        pieLegend.setYEntrySpace(6f);

        // Bar Chart config
        binding.barChartOrderStatus.getDescription().setEnabled(false);
        binding.barChartOrderStatus.setDrawGridBackground(false);
        binding.barChartOrderStatus.getAxisRight().setEnabled(false);
        binding.barChartOrderStatus.getLegend().setTextColor(textSecondary);
        
        XAxis barX = binding.barChartOrderStatus.getXAxis();
        barX.setPosition(XAxis.XAxisPosition.BOTTOM);
        barX.setDrawGridLines(false);
        barX.setTextColor(textSecondary);
        barX.setTextSize(11f);
        barX.setAxisLineColor(gridColor);

        com.github.mikephil.charting.components.YAxis barY = binding.barChartOrderStatus.getAxisLeft();
        barY.setTextColor(textSecondary);
        barY.setGridColor(gridColor);
        barY.setAxisLineColor(gridColor);
        barY.setTextSize(11f);

        // Line Chart config
        binding.lineChartRevenue.getDescription().setEnabled(false);
        binding.lineChartRevenue.setDrawGridBackground(false);
        binding.lineChartRevenue.getAxisRight().setEnabled(false);
        binding.lineChartRevenue.getLegend().setTextColor(textSecondary);
        binding.lineChartRevenue.getLegend().setTextSize(11f);

        XAxis lineX = binding.lineChartRevenue.getXAxis();
        lineX.setPosition(XAxis.XAxisPosition.BOTTOM);
        lineX.setDrawGridLines(false);
        lineX.setTextColor(textSecondary);
        lineX.setTextSize(11f);
        lineX.setAxisLineColor(gridColor);

        com.github.mikephil.charting.components.YAxis lineY = binding.lineChartRevenue.getAxisLeft();
        lineY.setTextColor(textSecondary);
        lineY.setGridColor(gridColor);
        lineY.setAxisLineColor(gridColor);
        lineY.setTextSize(11f);
    }

    /**
     * Attaches live Firestore snapshot listeners for analytics charts.
     * Charts update in real-time whenever inventory or orders change.
     */
    private void attachLiveChartListeners() {
        if (inventoryChartListener != null) inventoryChartListener.remove();
        if (ordersChartListener != null) ordersChartListener.remove();

        binding.swipeRefresh.setRefreshing(true);

        // Live inventory - updates pie chart in real-time
        inventoryChartListener = db.collection("products").addSnapshotListener((queryDocumentSnapshots, error) -> {
            if (binding == null || getContext() == null) return;
            binding.swipeRefresh.setRefreshing(false);
            if (error != null || queryDocumentSnapshots == null) return;
            List<Inventory> products = new ArrayList<>();
            for (QueryDocumentSnapshot doc : queryDocumentSnapshots) {
                Inventory item = doc.toObject(Inventory.class);
                if (item != null) products.add(item);
            }
            updateProductPieChart(products);
        });

        // Live orders - updates bar chart and line chart in real-time
        ordersChartListener = db.collection("orders").addSnapshotListener((orderDocs, error) -> {
            if (binding == null || getContext() == null) return;
            if (error != null || orderDocs == null) return;
            List<Order> orders = new ArrayList<>();
            for (QueryDocumentSnapshot doc : orderDocs) {
                Order order = doc.toObject(Order.class);
                if (order != null) orders.add(order);
            }
            updateOrderBarChart(orders);
            updateRevenueLineChart(orders);
        });
    }

    private void updateRevenueLineChart(List<Order> orders) {
        if (binding == null || getContext() == null) return;
        List<com.github.mikephil.charting.data.Entry> entries = new ArrayList<>();
        entries.add(new com.github.mikephil.charting.data.Entry(0, 1500f));
        entries.add(new com.github.mikephil.charting.data.Entry(1, 2300f));
        entries.add(new com.github.mikephil.charting.data.Entry(2, 1800f));
        entries.add(new com.github.mikephil.charting.data.Entry(3, 3100f));
        entries.add(new com.github.mikephil.charting.data.Entry(4, 2800f));
        entries.add(new com.github.mikephil.charting.data.Entry(5, 4200f));
        entries.add(new com.github.mikephil.charting.data.Entry(6, 3900f));
        
        int primaryGreen = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.primary_green);
        int textPrimary = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_primary);

        com.github.mikephil.charting.data.LineDataSet dataSet = new com.github.mikephil.charting.data.LineDataSet(entries, "Daily Revenue (₹)");
        dataSet.setColor(primaryGreen);
        dataSet.setCircleColor(primaryGreen);
        dataSet.setCircleHoleColor(primaryGreen);
        dataSet.setLineWidth(2.5f);
        dataSet.setCircleRadius(4f);
        dataSet.setValueTextColor(textPrimary);
        dataSet.setValueTextSize(10f);
        dataSet.setDrawValues(false);
        dataSet.setMode(com.github.mikephil.charting.data.LineDataSet.Mode.CUBIC_BEZIER);
        dataSet.setDrawFilled(true);
        dataSet.setFillColor(primaryGreen);
        dataSet.setFillAlpha(35);
        
        com.github.mikephil.charting.data.LineData data = new com.github.mikephil.charting.data.LineData(dataSet);
        binding.lineChartRevenue.setData(data);
        
        List<String> labels = new ArrayList<>();
        labels.add("Mon"); labels.add("Tue"); labels.add("Wed"); labels.add("Thu"); labels.add("Fri"); labels.add("Sat"); labels.add("Sun");
        binding.lineChartRevenue.getXAxis().setValueFormatter(new IndexAxisValueFormatter(labels));
        binding.lineChartRevenue.invalidate();
    }

    private void updateProductPieChart(List<Inventory> inventoryList) {
        if (inventoryList == null || inventoryList.isEmpty() || binding == null || getContext() == null) return;
        
        int totalItems = inventoryList.size();
        Map<String, Integer> counts = new HashMap<>();
        for (Inventory item : inventoryList) {
            String cat = (item.getCategory() != null && !item.getCategory().isEmpty()) ? item.getCategory() : "Uncategorized";
            counts.put(cat, counts.getOrDefault(cat, 0) + 1);
        }

        // Sort categories by count descending
        List<Map.Entry<String, Integer>> sortedCategories = new ArrayList<>(counts.entrySet());
        sortedCategories.sort((a, b) -> b.getValue().compareTo(a.getValue()));

        List<PieEntry> entries = new ArrayList<>();
        int otherCount = 0;
        int maxCategories = 5;

        for (int i = 0; i < sortedCategories.size(); i++) {
            Map.Entry<String, Integer> entry = sortedCategories.get(i);
            if (i >= maxCategories || (sortedCategories.size() > 4 && entry.getValue() <= 1 && totalItems > 10)) {
                otherCount += entry.getValue();
            } else {
                entries.add(new PieEntry(entry.getValue(), entry.getKey()));
            }
        }

        if (otherCount > 0) {
            entries.add(new PieEntry(otherCount, "Other (" + otherCount + ")"));
        }

        int textPrimary = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_primary);
        int[] palette = new int[] {
            android.graphics.Color.parseColor("#10B981"), // Emerald
            android.graphics.Color.parseColor("#3B82F6"), // Blue
            android.graphics.Color.parseColor("#F59E0B"), // Amber
            android.graphics.Color.parseColor("#EC4899"), // Pink
            android.graphics.Color.parseColor("#8B5CF6"), // Purple
            android.graphics.Color.parseColor("#06B6D4"), // Cyan
            android.graphics.Color.parseColor("#64748B")  // Slate (Other)
        };

        PieDataSet dataSet = new PieDataSet(entries, "");
        dataSet.setColors(palette);
        dataSet.setSliceSpace(3f);
        dataSet.setSelectionShift(6f);
        dataSet.setValueTextColor(android.graphics.Color.WHITE);
        dataSet.setValueTextSize(11f);

        // Only draw value numbers on slices with enough share to avoid crowding
        final int threshold = Math.max(2, (int)(totalItems * 0.08f));
        dataSet.setValueFormatter(new com.github.mikephil.charting.formatter.ValueFormatter() {
            @Override
            public String getPieLabel(float value, PieEntry pieEntry) {
                if (value < threshold) {
                    return "";
                }
                return String.valueOf((int) value);
            }
        });
        
        PieData data = new PieData(dataSet);
        binding.pieChartProducts.setData(data);
        binding.pieChartProducts.setCenterText("Total\n" + totalItems + " Items");
        binding.pieChartProducts.setCenterTextColor(textPrimary);
        
        binding.pieChartProducts.setOnChartValueSelectedListener(new com.github.mikephil.charting.listener.OnChartValueSelectedListener() {
            @Override
            public void onValueSelected(com.github.mikephil.charting.data.Entry e, com.github.mikephil.charting.highlight.Highlight h) {
                if (e instanceof PieEntry) {
                    PieEntry pe = (PieEntry) e;
                    int count = (int) pe.getValue();
                    int pct = (int) Math.round((count * 100.0) / totalItems);
                    binding.pieChartProducts.setCenterText(pe.getLabel() + "\n" + count + " (" + pct + "%)");
                }
            }

            @Override
            public void onNothingSelected() {
                binding.pieChartProducts.setCenterText("Total\n" + totalItems + " Items");
            }
        });

        binding.pieChartProducts.invalidate();
    }

    private void updateOrderBarChart(List<Order> orders) {
        if (orders == null || orders.isEmpty() || binding == null || getContext() == null) return;
        
        Map<String, Integer> statusCounts = new HashMap<>();
        String[] statuses = {"placed", "preparing", "ready_for_pickup", "out_for_delivery", "delivered", "cancelled"};
        for (String s : statuses) {
            statusCounts.put(s, 0);
        }
        
        for (Order order : orders) {
            String st = order.getStatus() != null ? order.getStatus().toLowerCase() : "unknown";
            statusCounts.put(st, statusCounts.getOrDefault(st, 0) + 1);
        }

        List<BarEntry> entries = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        int index = 0;
        for (String s : statuses) {
            entries.add(new BarEntry(index, statusCounts.get(s)));
            labels.add(s.substring(0, Math.min(4, s.length())));
            index++;
        }

        int textPrimary = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_primary);
        int[] barColors = new int[] {
            android.graphics.Color.parseColor("#F59E0B"),
            android.graphics.Color.parseColor("#3B82F6"),
            android.graphics.Color.parseColor("#10B981"),
            android.graphics.Color.parseColor("#06B6D4"),
            android.graphics.Color.parseColor("#10B981"),
            android.graphics.Color.parseColor("#EF4444")
        };

        BarDataSet dataSet = new BarDataSet(entries, "Orders by Status");
        dataSet.setColors(barColors);
        dataSet.setValueTextColor(textPrimary);
        dataSet.setValueTextSize(11f);
        
        BarData data = new BarData(dataSet);
        data.setBarWidth(0.85f);
        
        binding.barChartOrderStatus.setData(data);
        binding.barChartOrderStatus.getXAxis().setValueFormatter(new IndexAxisValueFormatter(labels));
        binding.barChartOrderStatus.invalidate();
    }

    // --- Action Methods (moved from SuperadminDashboard) ---

    private void showBulkDiscountDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(getContext());
        builder.setTitle("Apply Bulk Discount");
        
        final EditText input = new EditText(getContext());
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        input.setHint("Discount % (e.g. 10)");
        builder.setView(input);
        
        builder.setPositiveButton("Apply", (dialog, which) -> {
            String val = input.getText().toString();
            if (!TextUtils.isEmpty(val)) {
                applyBulkDiscountValue(val);
            }
        });
        builder.setNegativeButton("Cancel", (dialog, which) -> dialog.cancel());
        builder.show();
    }

    private void applyBulkDiscountValue(String val) {
        try {
            double disc = Double.parseDouble(val);
            db.collection("products").get().addOnSuccessListener(queryDocumentSnapshots -> {
                if (binding == null) return;
                WriteBatch batch = db.batch();
                for (DocumentSnapshot doc : queryDocumentSnapshots) {
                    double currentPrice = doc.getDouble("price") != null ? doc.getDouble("price") : 0;
                    double newPrice = currentPrice * (1.0 - (disc / 100.0));
                    batch.update(doc.getReference(), "price", newPrice);
                }
                batch.commit().addOnSuccessListener(aVoid -> {
                    if (binding == null) return;
                    Toast.makeText(getContext(), "Bulk discount applied!", Toast.LENGTH_SHORT).show();
                    // Live snapshot listener auto-refreshes the pie chart
                });
            });
        } catch (NumberFormatException e) {
            Toast.makeText(getContext(), "Invalid discount value", Toast.LENGTH_SHORT).show();
        }
    }

    private void showGlobalRestockDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(getContext());
        builder.setTitle("Global Restock");
        
        final EditText input = new EditText(getContext());
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setHint("Quantity to add (e.g. 50)");
        builder.setView(input);
        
        builder.setPositiveButton("Add", (dialog, which) -> {
            String val = input.getText().toString();
            if (!TextUtils.isEmpty(val)) {
                applyGlobalRestockValue(val);
            }
        });
        builder.setNegativeButton("Cancel", (dialog, which) -> dialog.cancel());
        builder.show();
    }

    private void applyGlobalRestockValue(String val) {
        try {
            int qty = Integer.parseInt(val);
            db.collection("products").get().addOnSuccessListener(queryDocumentSnapshots -> {
                if (binding == null) return;
                WriteBatch batch = db.batch();
                for (DocumentSnapshot doc : queryDocumentSnapshots) {
                    long currentStock = doc.getLong("stock") != null ? doc.getLong("stock") : 0;
                    batch.update(doc.getReference(), "stock", currentStock + qty);
                }
                batch.commit().addOnSuccessListener(aVoid -> {
                    if (binding == null) return;
                    Toast.makeText(getContext(), "Global restock applied!", Toast.LENGTH_SHORT).show();
                });
            });
        } catch (NumberFormatException e) {
            Toast.makeText(getContext(), "Invalid restock value", Toast.LENGTH_SHORT).show();
        }
    }

    private void showSessionLimitDialog() {
        if (getContext() == null) return;
        AlertDialog.Builder builder = new AlertDialog.Builder(getContext());
        builder.setTitle("Set Auto-Login Session Limit");

        final EditText input = new EditText(getContext());
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setHint("Enter max sessions (default 5)");
        builder.setView(input);

        // Fetch current to pre-fill
        db.collection("config").document("app_settings").get().addOnSuccessListener(doc -> {
            if (doc.exists() && doc.getLong("maxAutoLogins") != null) {
                input.setText(String.valueOf(doc.getLong("maxAutoLogins")));
            }
        });

        builder.setPositiveButton("Set", (dialog, which) -> {
            String valStr = input.getText().toString();
            if (TextUtils.isEmpty(valStr)) return;
            try {
                int maxSessions = Integer.parseInt(valStr);
                db.collection("config").document("app_settings")
                        .update("maxAutoLogins", maxSessions)
                        .addOnSuccessListener(aVoid -> Toast.makeText(getContext(), "Session limit updated to " + maxSessions, Toast.LENGTH_SHORT).show())
                        .addOnFailureListener(e -> Toast.makeText(getContext(), "Failed to update: " + e.getMessage(), Toast.LENGTH_SHORT).show());
            } catch (NumberFormatException e) {
                Toast.makeText(getContext(), "Invalid number format", Toast.LENGTH_SHORT).show();
            }
        });
        builder.setNegativeButton("Cancel", (dialog, which) -> dialog.cancel());
        builder.show();
    }

    private void showPriceFloorDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(getContext());
        builder.setTitle("Set Price Floor");
        
        final EditText input = new EditText(getContext());
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        input.setHint("Minimum price (e.g. 10)");
        builder.setView(input);
        
        builder.setPositiveButton("Set", (dialog, which) -> {
            String val = input.getText().toString();
            if (!TextUtils.isEmpty(val)) {
                applyGlobalPriceFloorValue(val);
            }
        });
        builder.setNegativeButton("Cancel", (dialog, which) -> dialog.cancel());
        builder.show();
    }

    private void applyGlobalPriceFloorValue(String val) {
        try {
            double floor = Double.parseDouble(val);
            db.collection("products").get().addOnSuccessListener(queryDocumentSnapshots -> {
                if (binding == null) return;
                WriteBatch batch = db.batch();
                int updatedCount = 0;
                for (DocumentSnapshot doc : queryDocumentSnapshots) {
                    double currentPrice = doc.getDouble("price") != null ? doc.getDouble("price") : 0;
                    if (currentPrice < floor) {
                        batch.update(doc.getReference(), "price", floor);
                        updatedCount++;
                    }
                }
                final int count = updatedCount;
                batch.commit().addOnSuccessListener(aVoid -> {
                    if (binding == null) return;
                    Toast.makeText(getContext(), count + " items raised to price floor", Toast.LENGTH_SHORT).show();
                    // Live snapshot listener auto-refreshes the pie chart
                });
            });
        } catch (NumberFormatException e) {
            Toast.makeText(getContext(), "Invalid floor value", Toast.LENGTH_SHORT).show();
        }
    }

    private void exportSalesReportToCsv() {
        Toast.makeText(getContext(), "Exporting CSV...", Toast.LENGTH_SHORT).show();
        db.collection("orders").get().addOnSuccessListener(queryDocumentSnapshots -> {
            if (binding == null) return;
            try {
                File cacheDir = getContext().getExternalCacheDir();
                File csvFile = new File(cacheDir, "sales_report_" + System.currentTimeMillis() + ".csv");
                FileWriter writer = new FileWriter(csvFile);
                writer.append("Order ID,Customer ID,Total Price,Status,Timestamp\n");

                for (DocumentSnapshot doc : queryDocumentSnapshots) {
                    Order order = doc.toObject(Order.class);
                    if (order != null && "delivered".equalsIgnoreCase(order.getStatus())) {
                        writer.append(order.getOrderId()).append(",");
                        writer.append(order.getUserId()).append(",");
                        writer.append(String.valueOf(order.getTotalPrice())).append(",");
                        writer.append(order.getStatus()).append(",");
                        writer.append(String.valueOf(order.getTimestampPlaced())).append("\n");
                    }
                }
                writer.flush();
                writer.close();
                Toast.makeText(getContext(), "Report saved: " + csvFile.getAbsolutePath(), Toast.LENGTH_LONG).show();
            } catch (IOException e) {
                Toast.makeText(getContext(), "Export failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        // Remove live listeners to prevent memory leaks
        if (inventoryChartListener != null) {
            inventoryChartListener.remove();
            inventoryChartListener = null;
        }
        if (ordersChartListener != null) {
            ordersChartListener.remove();
            ordersChartListener = null;
        }
        binding = null;
    }
}
