package com.freshcart.admin.ui.vendor;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ImageView;
import android.text.TextWatcher;
import android.text.Editable;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.SwitchCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.freshcart.admin.R;
import com.freshcart.admin.data.Inventory;
import com.freshcart.admin.data.Order;
import com.freshcart.admin.databinding.FragmentVendorDashboardBinding;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.util.ArrayList;
import java.util.List;
import com.github.mikephil.charting.charts.BarChart;
import com.github.mikephil.charting.charts.PieChart;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.data.BarData;
import com.github.mikephil.charting.data.BarDataSet;
import com.github.mikephil.charting.data.BarEntry;
import com.github.mikephil.charting.data.PieData;
import com.github.mikephil.charting.data.PieDataSet;
import com.github.mikephil.charting.data.PieEntry;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;
import com.github.mikephil.charting.utils.ColorTemplate;
import android.widget.Spinner;
import android.widget.ArrayAdapter;
import android.widget.AdapterView;
import java.util.HashMap;
import java.util.Map;
import com.freshcart.admin.ui.vendor.KotlinInventoryManagerFragment;


public class VendorDashboardFragment extends Fragment {

    private FragmentVendorDashboardBinding binding;
    private FirebaseFirestore db;
    private FirebaseAuth auth;
    private CollectionReference inventoryRef;
    private CollectionReference ordersRef;

    private String vendorId;
    private List<Inventory> inventoryList = new ArrayList<>();
    // Fast Stock Recycler and Search fields removed

    // Charts & UI
    private com.github.mikephil.charting.charts.LineChart lineChartRevenue;
    private PieChart pieChartProducts;
    private BarChart barChartOrderStatus;


    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentVendorDashboardBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        db = FirebaseFirestore.getInstance();
        auth = FirebaseAuth.getInstance();
        inventoryRef = db.collection("products");
        ordersRef = db.collection("orders");

        // Use current UID as vendor ID or fallback to mockup vendor ID
        vendorId = auth.getCurrentUser() != null ? auth.getCurrentUser().getUid() : "vendor-6Va4jyl4LgaovWg8auplIhN8fGN2";

        // Removed Fast Stock Recycler and Search

        // Pull to refresh setup
        binding.swipeRefresh.setOnRefreshListener(this::loadVendorData);

        
        // Setup Charts
        pieChartProducts = view.findViewById(R.id.pieChartCategories);
        barChartOrderStatus = view.findViewById(R.id.barChartOrders);
        lineChartRevenue = view.findViewById(R.id.lineChartRevenue);
        
        setupCharts();

        // Setup store status toggle action
        setupStoreStatusToggle();

        // Setup Global Quick Actions
        setupGlobalActions();
        
        // Product Management Actions (Moved to Quick Actions)

        // Load stats & lists
        loadVendorData();
    }

    private void loadVendorData() {
        showLoading(true);

        // 1. Fetch Inventory for fast stock out-of-stock toggling
        inventoryRef.get().addOnSuccessListener(queryDocumentSnapshots -> {
            if (binding == null) return;
            
            new Thread(() -> {
                List<Inventory> newInventoryList = new ArrayList<>();
                boolean foundVendorItems = false;
                
                for (QueryDocumentSnapshot doc : queryDocumentSnapshots) {
                    Inventory item = doc.toObject(Inventory.class);
                    if (item.getProductId() == null) {
                        item.setProductId(doc.getId());
                    }
                    // Default vendorId for demo products
                    if (item.getVendorId() == null || item.getVendorId().isEmpty()) {
                        item.setVendorId("vendor-6Va4jyl4LgaovWg8auplIhN8fGN2");
                    }
                    if (vendorId.equals(item.getVendorId()) && item.isActive()) {
                        newInventoryList.add(item);
                        foundVendorItems = true;
                    }
                }

                // Removed fallback loading all active products
                
                if (getActivity() == null) return;
                getActivity().runOnUiThread(() -> {
                    if (binding == null) return;
                    inventoryList.clear();
                    inventoryList.addAll(newInventoryList);
                    updateProductPieChart();
                });
            }).start();

            // 2. Fetch Orders for KPIs
            ordersRef.get().addOnSuccessListener(orderDocs -> {
                if (binding == null) return;
                
                new Thread(() -> {
                    int todayOrdersTemp = 0;
                    int pendingItemsTemp = 0;
                    double dailyRevenueTemp = 0;
                    boolean hasSpecificOrdersTemp = false;
                    List<Order> vendorOrdersTemp = new ArrayList<>();

                    // Parse all orders once
                    List<Order> parsedOrders = new ArrayList<>();
                    for (QueryDocumentSnapshot doc : orderDocs) {
                        parsedOrders.add(doc.toObject(Order.class));
                    }

                    for (Order order : parsedOrders) {
                        if (vendorId.equals(order.getVendorId())) {
                            todayOrdersTemp++;
                            String status = order.getOrderStatus();
                            if ("placed".equalsIgnoreCase(status) || "preparing".equalsIgnoreCase(status) || "ready_for_pickup".equalsIgnoreCase(status)) {
                                pendingItemsTemp += (order.getItems() != null ? order.getItems().size() : 0);
                            }
                            if ("delivered".equalsIgnoreCase(status) || "picked_up".equalsIgnoreCase(status)) {
                                dailyRevenueTemp += order.getTotalAmount();
                            }
                            vendorOrdersTemp.add(order);
                        }
                    }

                    final int todayOrders = todayOrdersTemp;
                    final int pendingItems = pendingItemsTemp;
                    final double dailyRevenue = dailyRevenueTemp;
                    
                    final int finalTodayOrders = todayOrdersTemp;
                    final int finalPendingItems = pendingItemsTemp;
                    final double finalDailyRevenue = dailyRevenueTemp;

                    if (getActivity() == null) return;
                    getActivity().runOnUiThread(() -> {
                        if (binding == null) return;
                        
                        binding.tvTodayOrders.setText(String.valueOf(finalTodayOrders));
                        binding.tvPendingItems.setText(String.valueOf(finalPendingItems));
                        binding.tvDailyRevenue.setText(String.format("₹%.2f", finalDailyRevenue));
                        
                        updateOrderBarChart(vendorOrdersTemp);

                        showLoading(false);
                        binding.swipeRefresh.setRefreshing(false);
                    });
                }).start();
            }).addOnFailureListener(e -> {
                if (binding == null) return;
                showLoading(false);
                binding.swipeRefresh.setRefreshing(false);
                Toast.makeText(getContext(), "Error loading stats: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            });

        }).addOnFailureListener(e -> {
            if (binding == null) return;
            showLoading(false);
            binding.swipeRefresh.setRefreshing(false);
            Toast.makeText(getContext(), "Error loading stock: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        });
    }

    
    private void setupCharts() {
        if (pieChartProducts == null || barChartOrderStatus == null || lineChartRevenue == null || getContext() == null) return;
        int textColor = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_primary);
        int textSecondary = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_secondary);
        int gridColor = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.border_dark);

        // Pie Chart config
        pieChartProducts.getDescription().setEnabled(false);
        pieChartProducts.setDrawHoleEnabled(true);
        pieChartProducts.setHoleColor(android.graphics.Color.TRANSPARENT);
        pieChartProducts.setHoleRadius(56f);
        pieChartProducts.setTransparentCircleRadius(61f);
        pieChartProducts.setTransparentCircleColor(android.graphics.Color.parseColor("#22000000"));
        pieChartProducts.setDrawCenterText(true);
        pieChartProducts.setCenterTextColor(textColor);
        pieChartProducts.setCenterTextSize(13f);
        pieChartProducts.setDrawEntryLabels(false); // Eliminates overlapping category text on small slices!
        pieChartProducts.setRotationEnabled(true);
        pieChartProducts.setHighlightPerTapEnabled(true);

        com.github.mikephil.charting.components.Legend pieLegend = pieChartProducts.getLegend();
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
        barChartOrderStatus.getDescription().setEnabled(false);
        barChartOrderStatus.setDrawGridBackground(false);
        barChartOrderStatus.getAxisRight().setEnabled(false);
        barChartOrderStatus.getLegend().setTextColor(textSecondary);

        XAxis barX = barChartOrderStatus.getXAxis();
        barX.setPosition(XAxis.XAxisPosition.BOTTOM);
        barX.setDrawGridLines(false);
        barX.setTextColor(textSecondary);
        barX.setTextSize(11f);
        barX.setAxisLineColor(gridColor);

        com.github.mikephil.charting.components.YAxis barY = barChartOrderStatus.getAxisLeft();
        barY.setTextColor(textSecondary);
        barY.setGridColor(gridColor);
        barY.setAxisLineColor(gridColor);
        barY.setTextSize(11f);

        // Line Chart config
        lineChartRevenue.getDescription().setEnabled(false);
        lineChartRevenue.setDrawGridBackground(false);
        lineChartRevenue.getAxisRight().setEnabled(false);
        lineChartRevenue.getLegend().setTextColor(textSecondary);

        XAxis lineX = lineChartRevenue.getXAxis();
        lineX.setPosition(XAxis.XAxisPosition.BOTTOM);
        lineX.setDrawGridLines(false);
        lineX.setTextColor(textSecondary);
        lineX.setTextSize(11f);
        lineX.setAxisLineColor(gridColor);

        com.github.mikephil.charting.components.YAxis lineY = lineChartRevenue.getAxisLeft();
        lineY.setTextColor(textSecondary);
        lineY.setGridColor(gridColor);
        lineY.setAxisLineColor(gridColor);
        lineY.setTextSize(11f);
        
        updateRevenueLineChart();
    }

    private void updateRevenueLineChart() {
        if (lineChartRevenue == null || getContext() == null) return;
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

        com.github.mikephil.charting.data.LineDataSet dataSet = new com.github.mikephil.charting.data.LineDataSet(entries, "Revenue (₹)");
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
        lineChartRevenue.setData(data);
        
        List<String> labels = new ArrayList<>();
        labels.add("Mon"); labels.add("Tue"); labels.add("Wed"); labels.add("Thu"); labels.add("Fri"); labels.add("Sat"); labels.add("Sun");
        lineChartRevenue.getXAxis().setValueFormatter(new IndexAxisValueFormatter(labels));
        lineChartRevenue.invalidate();
    }

    private void updateProductPieChart() {
        if (inventoryList == null || inventoryList.isEmpty() || pieChartProducts == null || getContext() == null) return;
        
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
        pieChartProducts.setData(data);
        pieChartProducts.setCenterText("Total\n" + totalItems + " Items");
        pieChartProducts.setCenterTextColor(textPrimary);
        
        pieChartProducts.setOnChartValueSelectedListener(new com.github.mikephil.charting.listener.OnChartValueSelectedListener() {
            @Override
            public void onValueSelected(com.github.mikephil.charting.data.Entry e, com.github.mikephil.charting.highlight.Highlight h) {
                if (e instanceof PieEntry) {
                    PieEntry pe = (PieEntry) e;
                    int count = (int) pe.getValue();
                    int pct = (int) Math.round((count * 100.0) / totalItems);
                    pieChartProducts.setCenterText(pe.getLabel() + "\n" + count + " (" + pct + "%)");
                }
            }

            @Override
            public void onNothingSelected() {
                pieChartProducts.setCenterText("Total\n" + totalItems + " Items");
            }
        });

        pieChartProducts.invalidate();
    }

    private void updateOrderBarChart(List<Order> orders) {
        if (orders == null || orders.isEmpty() || barChartOrderStatus == null || getContext() == null) return;
        
        Map<String, Integer> statusCounts = new HashMap<>();
        String[] statuses = {"placed", "preparing", "ready_for_pickup", "out_for_delivery", "delivered", "cancelled"};
        for (String s : statuses) {
            statusCounts.put(s, 0);
        }
        
        for (Order order : orders) {
            String st = order.getOrderStatus() != null ? order.getOrderStatus().toLowerCase() : "unknown";
            statusCounts.put(st, statusCounts.getOrDefault(st, 0) + 1);
        }

        List<BarEntry> entries = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        int index = 0;
        for (String s : statuses) {
            entries.add(new BarEntry(index, statusCounts.get(s)));
            labels.add(s.substring(0, min(4, s.length())));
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

        BarDataSet dataSet = new BarDataSet(entries, "Orders");
        dataSet.setColors(barColors);
        dataSet.setValueTextColor(textPrimary);
        dataSet.setValueTextSize(11f);
        
        BarData data = new BarData(dataSet);
        data.setBarWidth(0.85f);
        
        barChartOrderStatus.setData(data);
        barChartOrderStatus.getXAxis().setValueFormatter(new IndexAxisValueFormatter(labels));
        barChartOrderStatus.invalidate();
    }
    
    private int min(int a, int b) { return a < b ? a : b; }
    
    private void setupGlobalActions() {
        if (binding == null) return;
        View root = binding.getRoot();
        
        // Add Product
        View btnAdd = root.findViewById(R.id.btnQuickAddProduct);
        if (btnAdd != null) {
            btnAdd.setOnClickListener(v -> {
                KotlinInventoryManagerFragment fragment = new KotlinInventoryManagerFragment();
                Bundle args = new Bundle();
                args.putBoolean("auto_open_add_product", true);
                fragment.setArguments(args);
                getParentFragmentManager().beginTransaction()
                        .setCustomAnimations(R.anim.fade_in, R.anim.fade_out, R.anim.slide_in_right, R.anim.slide_out_left)
                        .replace(R.id.container_dashboard, fragment)
                        .addToBackStack(null)
                        .commit();
            });
        }

        // Manage Inventory
        View btnManage = root.findViewById(R.id.btnQuickManageStock);
        if (btnManage != null) {
            btnManage.setOnClickListener(v -> {
                getParentFragmentManager().beginTransaction()
                        .setCustomAnimations(R.anim.fade_in, R.anim.fade_out, R.anim.slide_in_right, R.anim.slide_out_left)
                        .replace(R.id.container_dashboard, new KotlinInventoryManagerFragment())
                        .addToBackStack(null)
                        .commit();
            });
        }
    }

    private void showLoading(boolean isLoading) {
        if (binding == null) return;
        binding.swipeRefresh.setRefreshing(isLoading);
    }

    private void setupStoreStatusToggle() {
        if (auth.getCurrentUser() == null) return;

        // Sync Store Open flag from current user's profile
        db.collection("users").document(auth.getCurrentUser().getUid()).get()
                .addOnSuccessListener(documentSnapshot -> {
                    if (binding == null) return;
                    if (documentSnapshot.exists()) {
                        Boolean open = documentSnapshot.getBoolean("storeOpen");
                        binding.switchStoreStatus.setChecked(open != null && open);
                        binding.tvStoreStatusSubtitle.setText(open != null && open ? "Store OPEN (Receiving orders)" : "Store CLOSED (Not receiving orders)");
                    } else {
                        binding.switchStoreStatus.setChecked(true);
                        binding.tvStoreStatusSubtitle.setText("Store OPEN (Receiving orders)");
                    }
                });

        binding.switchStoreStatus.setOnCheckedChangeListener((buttonView, isChecked) -> {
            db.collection("users").document(auth.getCurrentUser().getUid())
                    .update("storeOpen", isChecked)
                    .addOnSuccessListener(aVoid -> {
                        if (binding == null) return;
                        binding.tvStoreStatusSubtitle.setText(isChecked ? "Store OPEN (Receiving orders)" : "Store CLOSED (Not receiving orders)");
                        Toast.makeText(getContext(), isChecked ? "Store is now online!" : "Store is offline. Ordering hidden from users.", Toast.LENGTH_SHORT).show();
                    });
        });
    }

    /**
     * QoL Barcode Scanner dialog simulator.
     */
    private void showBarcodeScannerDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(getContext());
        View view = LayoutInflater.from(getContext()).inflate(R.layout.dialog_generic_input, null);
        builder.setView(view);

        AlertDialog dialog = builder.create();

        // Customise dialog layout for barcode scanner simulation
        TextView tvTitle = view.findViewById(R.id.tvTitle);
        TextView tvSub = view.findViewById(R.id.tvSubTitle);
        EditText etName = view.findViewById(R.id.etName);
        EditText etPhone = view.findViewById(R.id.etPhone);
        Button btnSave = view.findViewById(R.id.btnSave);
        Button btnCancel = view.findViewById(R.id.btnCancel);

        tvTitle.setText("Barcode/QR Inventory Scanner");
        tvSub.setText("Enter mock code/product name to search. Try 'Organic Bananas' or 'Fresh Milk'.");
        etName.setHint("Barcode / Product Name");
        etPhone.setVisibility(View.GONE); // unused here
        btnSave.setText("Simulate Scan");

        btnCancel.setOnClickListener(v -> dialog.dismiss());

        btnSave.setOnClickListener(v -> {
            String query = etName.getText().toString().trim();
            if (query.isEmpty()) {
                Toast.makeText(getContext(), "Please scan or enter barcode details", Toast.LENGTH_SHORT).show();
                return;
            }

            // Search database for scanned item
            inventoryRef.get().addOnSuccessListener(queryDocumentSnapshots -> {
                if (binding == null) return;
                boolean found = false;
                for (QueryDocumentSnapshot doc : queryDocumentSnapshots) {
                    Inventory item = doc.toObject(Inventory.class);
                    if (item.getProductName() != null && item.getProductName().equalsIgnoreCase(query)) {
                        found = true;
                        dialog.dismiss();
                        showInventoryUpdateDialog(doc.getId(), item);
                        break;
                    }
                }
                if (!found) {
                    Toast.makeText(getContext(), "Scanned item '" + query + "' not found in inventory.", Toast.LENGTH_LONG).show();
                }
            });
        });

        dialog.show();
    }

    private void showInventoryUpdateDialog(String docId, Inventory item) {
        AlertDialog.Builder builder = new AlertDialog.Builder(getContext());
        builder.setTitle("Product Details Found")
                .setMessage(String.format("Name: %s\nCategory: %s\nCurrent Stock: %d units\nPrice: ₹%.2f",
                        item.getProductName(), item.getCategory(), item.getStockQuantity(), item.getUnitPrice()))
                .setPositiveButton("Add +10 Stock", (dialog, which) -> {
                    inventoryRef.document(docId)
                            .update("stockQuantity", item.getStockQuantity() + 10)
                            .addOnSuccessListener(aVoid -> {
                                if (binding == null) return;
                                Toast.makeText(getContext(), "+10 stock added via simulated scan!", Toast.LENGTH_SHORT).show();
                                loadVendorData();
                            });
                })
                .setNegativeButton("Mark In-Stock", (dialog, which) -> {
                    inventoryRef.document(docId)
                            .update("stockQuantity", 15)
                            .addOnSuccessListener(aVoid -> {
                                if (binding == null) return;
                                Toast.makeText(getContext(), "Stock reset to 15 (In Stock)!", Toast.LENGTH_SHORT).show();
                                loadVendorData();
                            });
                })
                .setNeutralButton("Cancel", null)
                .show();
    }

    /**
     * QoL Bluetooth Print Simulator dialog.
     */
    private void showPrintSimulatorDialog() {
        ordersRef.get().addOnSuccessListener(queryDocumentSnapshots -> {
            if (binding == null) return;
            List<Order> vendorOrders = new ArrayList<>();
            List<String> orderItemsSummary = new ArrayList<>();

            for (QueryDocumentSnapshot doc : queryDocumentSnapshots) {
                Order order = doc.toObject(Order.class);
                if (vendorId.equals(order.getVendorId())) {
                    vendorOrders.add(order);
                    orderItemsSummary.add("Order #" + order.getOrderId() + " - " + order.getGuestName() + " (₹" + String.format("%.2f", order.getTotalAmount()) + ")");
                }
            }

            if (vendorOrders.isEmpty()) {
                Toast.makeText(getContext(), "No orders found to print", Toast.LENGTH_SHORT).show();
                return;
            }

            new AlertDialog.Builder(getContext())
                    .setTitle("Select Order to Print Ticket")
                    .setItems(orderItemsSummary.toArray(new String[0]), (dialog, which) -> {
                        Order selected = vendorOrders.get(which);
                        sendSimulatedPrintIntent(selected);
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        });
    }

    private void sendSimulatedPrintIntent(Order order) {
        String receipt = String.format(
                "--- FRESHCART RECEIPT ---\n" +
                "Order ID: %s\n" +
                "Guest: %s\n" +
                "Amount: ₹%.2f\n" +
                "Status: %s\n" +
                "Items:\n%s\n" +
                "-------------------------",
                order.getOrderId(), order.getGuestName(), order.getTotalAmount(), order.getOrderStatus(), order.getItemsAsString()
        );

        AlertDialog.Builder builder = new AlertDialog.Builder(getContext());
        builder.setTitle("Thermal Printer Simulator")
                .setMessage(receipt)
                .setPositiveButton("Print", (dialog, which) -> {
                    Toast.makeText(getContext(), "Sending auto-print layout to Bluetooth Thermal Receipt Printer...", Toast.LENGTH_LONG).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }

}



