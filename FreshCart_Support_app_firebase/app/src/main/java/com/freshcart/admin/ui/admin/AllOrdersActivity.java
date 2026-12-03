package com.freshcart.admin.ui.admin;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.EditText;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.freshcart.admin.R;
import com.freshcart.admin.data.FirebaseOperations;
import com.freshcart.admin.data.Order;
import com.google.android.material.chip.ChipGroup;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Full-screen All Orders management page for the SuperAdmin.
 * Supports search by order ID / guest name and filter by status chip.
 * Also supports assigning real delivery drivers and shows real guest names.
 */
public class AllOrdersActivity extends AppCompatActivity {

    private FirebaseFirestore db;

    private List<Order> allOrders = new ArrayList<>();
    private List<Order> filteredOrders = new ArrayList<>();
    private OrdersAdapter adapter;
    private String currentSortKey = "newest"; // default

    // User lookup maps
    private final Map<String, String> guestNameMap = new HashMap<>();
    private final Map<String, String> driverNameMap   = new HashMap<>();
    private final List<Map<String, Object>> deliveryDriversList = new ArrayList<>();

    // Live listener - removed in onDestroy to prevent memory leaks
    private ListenerRegistration ordersListener;
    private DocumentSnapshot lastVisible;
    private boolean isLodingMore = false;
    private boolean isLastPage = false;
    private String searchQuery = "";
    private SwipeRefreshLayout swipeRefreshAllOrders;
    private EditText etAllOrdersSearch;
    private RecyclerView rvAllOrders;

    private androidx.swiperefreshlayout.widget.SwipeRefreshLayout swipeRefresh;
    private android.widget.EditText etSearch;
    private ChipGroup chipGroup;
    private RecyclerView rvOrders;
    private TextView tvCount;
    private TextView tvEmpty;
    private String initialFilterStatus = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_all_orders);

        db = FirebaseFirestore.getInstance();

        // Read optional intent extra for pre-filtering
        initialFilterStatus = getIntent().getStringExtra("filter_status");

        swipeRefresh = findViewById(R.id.swipeRefreshAllOrders);
        etSearch     = findViewById(R.id.etAllOrdersSearch);
        chipGroup    = findViewById(R.id.chipGroupAllOrdersStatus);
        rvOrders     = findViewById(R.id.rvAllOrders);
        tvCount      = findViewById(R.id.tvAllOrdersCount);
        tvEmpty      = findViewById(R.id.tvAllOrdersEmpty);

        // Back button
        findViewById(R.id.btnAllOrdersBack).setOnClickListener(v -> finish());

        // Sort button
        ImageView btnSort = findViewById(R.id.btnAllOrdersSort);
        if (btnSort != null) btnSort.setOnClickListener(v -> showSortDialog());

        // Pre-select chip if filter_status extra was passed
        if ("delivered".equals(initialFilterStatus)) {
            chipGroup.check(R.id.chipAllOrdersDelivered);
        }

        // RecyclerView
        rvOrders.setLayoutManager(new LinearLayoutManager(this));
        rvOrders.setHasFixedSize(false);
        adapter = new OrdersAdapter(filteredOrders);
        rvOrders.setAdapter(adapter);

        // Search
        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { applyFilters(); }
            @Override public void afterTextChanged(Editable s) {}
        });

        // Chip filter
        chipGroup.setOnCheckedChangeListener((group, checkedId) -> applyFilters());

        // Swipe refresh - with live listener, data is always current
        swipeRefresh.setOnRefreshListener(() -> {
            applyFilters();
            swipeRefresh.setRefreshing(false);
        });

        com.google.android.material.floatingactionbutton.FloatingActionButton fab = findViewById(R.id.fabScrollToTop);
        rvOrders.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                if (dy > 0 && fab.getVisibility() == View.GONE) {
                    fab.setVisibility(View.VISIBLE);
                } else if (dy < 0 && fab.getVisibility() == View.VISIBLE) {
                    if (!recyclerView.canScrollVertically(-1)) {
                        fab.setVisibility(View.GONE);
                    }
                }
                
                if (!recyclerView.canScrollVertically(-1)) {
                    fab.setVisibility(View.GONE);
                }
            }
        });
        fab.setOnClickListener(v -> rvOrders.smoothScrollToPosition(0));

        loadDriversAndAttachLiveOrders();
    }

    /**
     * Loads delivery drivers (one-time - doesn't change often), then attaches
     * a live snapshot listener on the orders collection.
     */
    private void loadDriversAndAttachLiveOrders() {
        swipeRefresh.setRefreshing(true);
        tvCount.setText("Loading…");

        // Fetch drivers for name resolution (one-time fetch is fine here)
        db.collection("users").whereEqualTo("role", "delivery").get()
                .addOnSuccessListener(userDocs -> {
                    guestNameMap.clear();
                    driverNameMap.clear();
                    deliveryDriversList.clear();
                    for (QueryDocumentSnapshot doc : userDocs) {
                        String uid  = doc.getId();
                        String name = doc.getString("name");
                        if (name == null) continue;
                        driverNameMap.put(uid, name);
                        Map<String, Object> d = new HashMap<>(doc.getData());
                        d.put("userId", uid);
                        deliveryDriversList.add(d);
                    }
                    attachLiveOrdersListener();
                })
                .addOnFailureListener(e -> attachLiveOrdersListener()); // Still attach even if drivers fail
    }

    /** Attaches a live Firestore listener on the orders collection. Auto-updates on any change. */
    private void attachLiveOrdersListener() {
        ordersListener = db.collection("orders").addSnapshotListener((value, error) -> {
            if (swipeRefresh != null) swipeRefresh.setRefreshing(false);
            if (error != null) {
                Toast.makeText(AllOrdersActivity.this, "Error fetching orders: " + error.getMessage(), Toast.LENGTH_SHORT).show();
                if (tvCount != null) tvCount.setText("Error loading");
                return;
            }
            if (value != null) {
                allOrders.clear();
                for (QueryDocumentSnapshot doc : value) {
                    try {
                        Order order = doc.toObject(Order.class);
                        // If orderId is missing, use doc ID
                        if (order.getOrderId() == null) {
                            order.setOrderId(doc.getId());
                        }
                        allOrders.add(order);
                    } catch (Exception e) {
                        // Skip unparseable orders
                    }
                }
                // Sort by timestamp descending (newest first)
                allOrders.sort((o1, o2) -> Long.compare(o2.getTimestampPlaced(), o1.getTimestampPlaced()));
                applyFilters();
            }
        });
    }

    private void applyFilters() {
        String query = etSearch.getText().toString().trim().toLowerCase();
        int checkedId = chipGroup.getCheckedChipId();

        String statusFilter = null;
        if (checkedId == R.id.chipAllOrdersOrdered)   statusFilter = "ordered";
        else if (checkedId == R.id.chipAllOrdersPreparing)  statusFilter = "preparing";
        else if (checkedId == R.id.chipAllOrdersReady)      statusFilter = "ready_for_pickup";
        else if (checkedId == R.id.chipAllOrdersDelivery)   statusFilter = "out_for_delivery";
        else if (checkedId == R.id.chipAllOrdersDelivered)  statusFilter = "delivered";
        else if (checkedId == R.id.chipAllOrdersCancelled)  statusFilter = "cancelled";

        filteredOrders.clear();
        for (Order order : allOrders) {
            String status = order.getStatus() != null ? order.getStatus().toLowerCase() : "";
            if (statusFilter != null && !statusFilter.equalsIgnoreCase(status)) continue;
            if (!query.isEmpty()) {
                String id       = order.getOrderId() != null ? order.getOrderId().toLowerCase() : "";
                String guest = order.getGuestName() != null ? order.getGuestName().toLowerCase() : "";
                if (!id.contains(query) && !guest.contains(query)) continue;
            }
            filteredOrders.add(order);
        }

        // Sort
        switch (currentSortKey) {
            case "oldest":      filteredOrders.sort((a, b) -> Long.compare(a.getTimestampPlaced(), b.getTimestampPlaced())); break;
            case "amount_desc": filteredOrders.sort((a, b) -> Double.compare(b.getTotalPrice(), a.getTotalPrice())); break;
            case "amount_asc":  filteredOrders.sort((a, b) -> Double.compare(a.getTotalPrice(), b.getTotalPrice())); break;
            case "status_az":   filteredOrders.sort((a, b) -> { String sa = a.getStatus() != null ? a.getStatus() : ""; String sb = b.getStatus() != null ? b.getStatus() : ""; return sa.compareToIgnoreCase(sb); }); break;
            default:            filteredOrders.sort((a, b) -> Long.compare(b.getTimestampPlaced(), a.getTimestampPlaced())); break;
        }

        adapter.notifyDataSetChanged();
        tvCount.setText(filteredOrders.size() + " order(s) shown");
        tvEmpty.setVisibility(filteredOrders.isEmpty() ? View.VISIBLE : View.GONE);
        rvOrders.setVisibility(filteredOrders.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void showSortDialog() {
        String[] options = {"Newest First", "Oldest First", "Highest Amount", "Lowest Amount", "By Status (A-Z)"};
        String[] keys    = {"newest",       "oldest",       "amount_desc",    "amount_asc",    "status_az"};
        int current = 0;
        for (int i = 0; i < keys.length; i++) if (keys[i].equals(currentSortKey)) { current = i; break; }

        new android.app.AlertDialog.Builder(this)
            .setTitle("Sort Orders")
            .setSingleChoiceItems(options, current, (dialog, which) -> {
                currentSortKey = keys[which];
                applyFilters();
                dialog.dismiss();
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    /** Returns the next logical status after the current one. */
    private String advanceStatus(String current) {
        if (current == null) return "preparing";
        switch (current.toLowerCase()) {
            case "ordered":          return "preparing";
            case "preparing":        return "ready_for_pickup";
            case "ready_for_pickup": return "out_for_delivery";
            case "out_for_delivery": return "delivered";
            default:                 return current;
        }
    }

    // Adapter

    private class OrdersAdapter extends RecyclerView.Adapter<OrdersAdapter.OrderViewHolder> {
        private final List<Order> list;

        OrdersAdapter(List<Order> list) { this.list = list; }

        @NonNull
        @Override
        public OrderViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.list_item_admin_order_row, parent, false);
            return new OrderViewHolder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull OrderViewHolder holder, int position) {
            Order order = list.get(position);
            String status = order.getStatus() != null ? order.getStatus() : "—";

            holder.tvOrderId.setText("#" + order.getOrderId());
            holder.tvAmount.setText(String.format("₹%.2f", order.getTotalPrice()));

            // Resolve guest name
            String guestName = order.getGuestName();
            if (guestName == null || guestName.isEmpty()) {
                guestName = guestNameMap.get(order.getGuestId());
            }
            if (guestName == null || guestName.isEmpty()) {
                guestName = order.getGuestId() != null ? order.getGuestId() : "Unknown";
            }
            holder.tvGuest.setText("👤  " + guestName);

            // Resolve driver name
            String driverId = order.getDeliveryDriverId();
            if (driverId != null && !driverId.isEmpty()) {
                String driverName = driverNameMap.getOrDefault(driverId, driverId);
                holder.tvDriver.setText("🚗  " + driverName);
                holder.btnAssignDriver.setText("Reassign");
            } else {
                holder.tvDriver.setText("Driver: Unassigned");
                holder.btnAssignDriver.setText("Assign");
            }

            // Status badge
            holder.tvStatus.setText(status.replace("_", " ").toUpperCase());
            int statusColor;
            switch (status.toLowerCase()) {
                case "ordered":          statusColor = 0xFF6366F1; break;
                case "preparing":        statusColor = 0xFFF59E0B; break;
                case "ready_for_pickup": statusColor = 0xFF3B82F6; break;
                case "out_for_delivery": statusColor = 0xFF8B5CF6; break;
                case "delivered":        statusColor = 0xFF10B981; break;
                case "cancelled":        statusColor = 0xFFEF4444; break;
                default:                 statusColor = 0xFF6B7280; break;
            }
            holder.tvStatus.setBackgroundTintList(
                    android.content.res.ColorStateList.valueOf(statusColor));
            holder.tvStatus.setTextColor(0xFFFFFFFF);

            // Disable Cancel & Advance for terminal statuses
            boolean isFinal = "delivered".equalsIgnoreCase(status) || "cancelled".equalsIgnoreCase(status);
            holder.btnCancel.setEnabled(!isFinal);
            holder.btnAdvance.setEnabled(!isFinal);
            holder.btnCancel.setAlpha(isFinal ? 0.4f : 1f);
            holder.btnAdvance.setAlpha(isFinal ? 0.4f : 1f);

            // Assign Driver
            holder.btnAssignDriver.setOnClickListener(v -> {
                int pos = holder.getAdapterPosition();
                if (pos == RecyclerView.NO_ID) return;
                if (deliveryDriversList.isEmpty()) {
                    Toast.makeText(AllOrdersActivity.this, "No delivery drivers registered yet.", Toast.LENGTH_SHORT).show();
                    return;
                }
                String[] driverNames = new String[deliveryDriversList.size()];
                String[] driverIds   = new String[deliveryDriversList.size()];
                for (int i = 0; i < deliveryDriversList.size(); i++) {
                    Map<String, Object> d = deliveryDriversList.get(i);
                    driverNames[i] = (String) d.get("name");
                    driverIds[i]   = (String) d.get("userId");
                    String email = (String) d.get("email");
                    if (email != null) driverNames[i] += "\n" + email;
                }
                new AlertDialog.Builder(AllOrdersActivity.this)
                        .setTitle("Assign Delivery Driver")
                        .setItems(driverNames, (dialog, which) -> {
                            String selectedId   = driverIds[which];
                            String selectedName = (String) deliveryDriversList.get(which).get("name");
                            Map<String, Object> updates = new HashMap<>();
                            updates.put("deliveryDriverId", selectedId);
                            updates.put("deliveryPartnerId", selectedId);
                            updates.put("deliveryPartnerName", selectedName);
                            updates.put("lastUpdated", System.currentTimeMillis());

                            db.collection("orders").document(order.getOrderId())
                                    .update(updates)
                                    .addOnSuccessListener(aVoid -> {
                                        order.setDeliveryDriverId(selectedId);
                                        driverNameMap.put(selectedId, selectedName);
                                        notifyItemChanged(pos);
                                        Toast.makeText(AllOrdersActivity.this,
                                                "Driver " + selectedName + " assigned to #" + order.getOrderId(),
                                                Toast.LENGTH_SHORT).show();
                                    })
                                    .addOnFailureListener(e ->
                                            Toast.makeText(AllOrdersActivity.this,
                                                    "Failed: " + e.getMessage(), Toast.LENGTH_SHORT).show());
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
            });

            // Cancel with confirmation
            holder.btnCancel.setOnClickListener(v -> {
                int pos = holder.getAdapterPosition();
                if (pos == RecyclerView.NO_ID) return;
                new AlertDialog.Builder(AllOrdersActivity.this)
                        .setTitle("Cancel Order")
                        .setMessage("Cancel order #" + order.getOrderId() + "?")
                        .setPositiveButton("Yes, Cancel", (d, w) ->
                                FirebaseOperations.updateOrderControlStatus(order.getOrderId(), "cancelled",
                                        aVoid -> {
                                            order.setStatus("cancelled");
                                            notifyItemChanged(pos);
                                            Toast.makeText(AllOrdersActivity.this,
                                                    "Order #" + order.getOrderId() + " cancelled", Toast.LENGTH_SHORT).show();
                                        },
                                        e -> Toast.makeText(AllOrdersActivity.this,
                                                "Failed: " + e.getMessage(), Toast.LENGTH_SHORT).show()))
                        .setNegativeButton("No", null)
                        .show();
            });

            // Advance status
            holder.btnAdvance.setOnClickListener(v -> {
                int pos = holder.getAdapterPosition();
                if (pos == RecyclerView.NO_ID) return;
                String next = advanceStatus(order.getStatus());
                FirebaseOperations.updateOrderControlStatus(order.getOrderId(), next,
                        aVoid -> {
                            order.setStatus(next);
                            notifyItemChanged(pos);
                            Toast.makeText(AllOrdersActivity.this,
                                    "Order #" + order.getOrderId() + " → " + next.replace("_", " ").toUpperCase(),
                                    Toast.LENGTH_SHORT).show();
                        },
                        e -> Toast.makeText(AllOrdersActivity.this,
                                "Failed: " + e.getMessage(), Toast.LENGTH_SHORT).show());
            });

            // Reorder (clone)
            holder.btnReorder.setOnClickListener(v -> {
                String newId = "FC-RE-" + (int)(Math.random() * 90000 + 10000);
                Order newOrder = new Order(
                        newId, order.getGuestId(), order.getVendorId(), "",
                        order.getItems(), "paid", "ordered",
                        order.getDeliveryAddress(), order.getGuestName(),
                        order.getTotalPrice(), System.currentTimeMillis(), 0, 0, 0
                );
                db.collection("orders").document(newId).set(newOrder)
                        .addOnSuccessListener(aVoid -> {
                            allOrders.add(0, newOrder);
                            applyFilters();
                            Toast.makeText(AllOrdersActivity.this,
                                    "Cloned Order #" + newId, Toast.LENGTH_SHORT).show();
                        })
                        .addOnFailureListener(e -> Toast.makeText(AllOrdersActivity.this,
                                "Reorder failed: " + e.getMessage(), Toast.LENGTH_SHORT).show());
            });
        }

        @Override
        public int getItemCount() { return list.size(); }

        class OrderViewHolder extends RecyclerView.ViewHolder {
            TextView tvOrderId, tvAmount, tvStatus, tvGuest, tvDriver, btnAssignDriver;
            Button btnCancel, btnAdvance, btnReorder;

            OrderViewHolder(@NonNull View itemView) {
                super(itemView);
                tvOrderId       = itemView.findViewById(R.id.tvRowOrderId);
                tvAmount        = itemView.findViewById(R.id.tvRowAmount);
                tvStatus        = itemView.findViewById(R.id.tvRowStatus);
                tvGuest      = itemView.findViewById(R.id.tvRowGuest);
                tvDriver        = itemView.findViewById(R.id.tvRowDriver);
                btnAssignDriver = itemView.findViewById(R.id.btnRowAssignDriver);
                btnCancel       = itemView.findViewById(R.id.btnRowCancel);
                btnAdvance      = itemView.findViewById(R.id.btnRowForceStatus);
                btnReorder      = itemView.findViewById(R.id.btnRowReorder);
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // Remove live Firestore listener to prevent memory leaks
        if (ordersListener != null) {
            ordersListener.remove();
            ordersListener = null;
        }
    }
}
