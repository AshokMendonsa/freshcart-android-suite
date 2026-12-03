package com.freshcart.admin.ui.vendor;

import android.os.Bundle;
import androidx.core.content.ContextCompat;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.freshcart.admin.R;
import com.freshcart.admin.data.Order;
import com.freshcart.admin.databinding.FragmentVendorOrderHistoryBinding;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import com.freshcart.admin.ui.utils.ImageUtils;
import com.freshcart.admin.ui.delivery.DeliveryActivity;
import com.freshcart.admin.ui.vendor.KotlinInventoryManagerFragment;

public class VendorOrderHistoryFragment extends Fragment {

    private FragmentVendorOrderHistoryBinding binding;
    private FirebaseFirestore db;
    private FirebaseAuth auth;
    private CollectionReference ordersRef;
    private DocumentReference vendorRef;
    private String vendorId;

    private List<Order> allOrders = new ArrayList<>();
    private List<Order> activeOrders = new ArrayList<>();
    private List<Order> historicalOrders = new ArrayList<>();
    private List<Order> displayedOrders = new ArrayList<>();
    private OrderAdapter adapter;

    private boolean isShowingActive = true;
    private Order selectedOrder = null;
    private com.google.android.material.bottomsheet.BottomSheetDialog currentBottomSheet;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentVendorOrderHistoryBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        db = FirebaseFirestore.getInstance();
        auth = FirebaseAuth.getInstance();
        ordersRef = db.collection("orders");

        vendorId = auth.getCurrentUser() != null ? auth.getCurrentUser().getUid() : "vendor-6Va4jyl4LgaovWg8auplIhN8fGN2";
        vendorRef = db.collection("users").document(vendorId);

        // Setup RecyclerView
        binding.rvOrderHistoryList.setLayoutManager(new LinearLayoutManager(getContext()));
        binding.rvOrderHistoryList.setHasFixedSize(true);
        binding.rvOrderHistoryList.setItemViewCacheSize(20);
        adapter = new OrderAdapter();
        binding.rvOrderHistoryList.setAdapter(adapter);

        // Swipe refresh
        binding.swipeRefreshOrders.setOnRefreshListener(this::loadOrders);

        // Segment controls
        binding.btnSegmentActive.setOnClickListener(v -> {
            isShowingActive = true;
            updateSegmentUI();
            applySegmentFilter();
        });

        binding.btnSegmentHistory.setOnClickListener(v -> {
            isShowingActive = false;
            updateSegmentUI();
            applySegmentFilter();
        });

        // Config Save Button
        binding.btnSaveConfigs.setOnClickListener(v -> saveVendorConfigs());



        // Load data
        loadVendorConfigs();
        loadOrders();
    }

    private void updateSegmentUI() {
        if (isShowingActive) {
            binding.btnSegmentActive.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.primary_green));
            binding.btnSegmentActive.setTextColor(ContextCompat.getColor(requireContext(), android.R.color.white));
            binding.btnSegmentHistory.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.border_dark));
            binding.btnSegmentHistory.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
        } else {
            binding.btnSegmentHistory.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.primary_green));
            binding.btnSegmentHistory.setTextColor(ContextCompat.getColor(requireContext(), android.R.color.white));
            binding.btnSegmentActive.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.border_dark));
            binding.btnSegmentActive.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
        }
    }

    private void loadVendorConfigs() {
        vendorRef.get().addOnSuccessListener(doc -> {
            if (binding == null) return;
            if (doc.exists()) {
                Long limit = doc.getLong("maxOrderLimit");
                Long buffer = doc.getLong("prepBufferTime");
                Double balance = doc.getDouble("payoutBalance");

                if (limit != null) {
                    binding.etMaxOrderLimit.setText(String.valueOf(limit));
                }
                if (buffer != null) {
                    binding.etPrepBufferTime.setText(String.valueOf(buffer));
                }
                if (balance != null) {
                    binding.tvPayoutReports.setText("Total Unpaid Balance: " + com.freshcart.admin.utils.CurrencyUtils.formatRupee(balance));
                } else {
                    binding.tvPayoutReports.setText("Total Unpaid Balance: ₹0");
                }
            }
        });
    }

    private void saveVendorConfigs() {
        String limitStr = binding.etMaxOrderLimit.getText().toString().trim();
        String bufferStr = binding.etPrepBufferTime.getText().toString().trim();

        if (TextUtils.isEmpty(limitStr) || TextUtils.isEmpty(bufferStr)) {
            Toast.makeText(getContext(), "Fields cannot be empty", Toast.LENGTH_SHORT).show();
            return;
        }

        try {
            int limit = Integer.parseInt(limitStr);
            int buffer = Integer.parseInt(bufferStr);

            vendorRef.update("maxOrderLimit", limit, "prepBufferTime", buffer)
                    .addOnSuccessListener(aVoid -> {
                        if (binding == null) return;
                        Toast.makeText(getContext(), "Configs updated successfully!", Toast.LENGTH_SHORT).show();
                    })
                    .addOnFailureListener(e -> {
                        if (binding == null) return;
                        Toast.makeText(getContext(), "Failed to save: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    });
        } catch (NumberFormatException e) {
            Toast.makeText(getContext(), "Invalid numbers entered", Toast.LENGTH_SHORT).show();
        }
    }

    private void loadOrders() {
        binding.swipeRefreshOrders.setRefreshing(true);
        ordersRef.limit(50).get().addOnSuccessListener(queryDocumentSnapshots -> {
            if (binding == null) return;
            new Thread(() -> {
                List<Order> newAllOrders = new ArrayList<>();
                List<Order> newActiveOrders = new ArrayList<>();
                List<Order> newHistoricalOrders = new ArrayList<>();
                boolean foundVendorOrders = false;

                for (QueryDocumentSnapshot doc : queryDocumentSnapshots) {
                    Order order = doc.toObject(Order.class);
                    if (order.getOrderId() == null) {
                        order.setOrderId(doc.getId());
                    }

                    // Default vendorId for demo orders
                    if (order.getVendorId() == null || order.getVendorId().isEmpty()) {
                        order.setVendorId("vendor-6Va4jyl4LgaovWg8auplIhN8fGN2");
                    }

                    if (vendorId.equals(order.getVendorId())) {
                        newAllOrders.add(order);
                        String status = order.getOrderStatus() != null ? order.getOrderStatus().toLowerCase() : "";
                        if ("delivered".equals(status) || "cancelled".equals(status)) {
                            newHistoricalOrders.add(order);
                        } else {
                            newActiveOrders.add(order);
                        }
                        foundVendorOrders = true;
                    }
                }

                if (!foundVendorOrders) {
                    // Fallback: load all orders if none match this vendorId specifically
                    for (QueryDocumentSnapshot doc : queryDocumentSnapshots) {
                        Order order = doc.toObject(Order.class);
                        if (order.getOrderId() == null) {
                            order.setOrderId(doc.getId());
                        }
                        newAllOrders.add(order);
                        String status = order.getOrderStatus() != null ? order.getOrderStatus().toLowerCase() : "";
                        if ("delivered".equals(status) || "cancelled".equals(status)) {
                            newHistoricalOrders.add(order);
                        } else {
                            newActiveOrders.add(order);
                        }
                    }
                }

                if (getActivity() == null) return;
                getActivity().runOnUiThread(() -> {
                    if (binding == null) return;
                    allOrders.clear();
                    activeOrders.clear();
                    historicalOrders.clear();
                    allOrders.addAll(newAllOrders);
                    activeOrders.addAll(newActiveOrders);
                    historicalOrders.addAll(newHistoricalOrders);

            applySegmentFilter();
            
            // If the selected order is updated and the bottom sheet is open, reload its timeline
            if (selectedOrder != null && currentBottomSheet != null && currentBottomSheet.isShowing()) {
                boolean found = false;
                for (Order o : allOrders) {
                    if (o.getOrderId().equals(selectedOrder.getOrderId())) {
                        currentBottomSheet.dismiss();
                        selectOrder(o);
                        found = true;
                        break;
                    }
                }
                if (!found) {
                    selectedOrder = null;
                }
            } else if (selectedOrder != null && (currentBottomSheet == null || !currentBottomSheet.isShowing())) {
                // Clear selected order so it doesn't randomly open later
                selectedOrder = null;
            }

            binding.swipeRefreshOrders.setRefreshing(false);
                });
            }).start();
        }).addOnFailureListener(e -> {
            if (binding == null) return;
            binding.swipeRefreshOrders.setRefreshing(false);
            Toast.makeText(getContext(), "Failed to fetch orders: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        });
    }

    private void applySegmentFilter() {
        displayedOrders.clear();
        if (isShowingActive) {
            displayedOrders.addAll(activeOrders);
        } else {
            displayedOrders.addAll(historicalOrders);
        }
        adapter.notifyDataSetChanged();
    }

    private void updateOrderStatus(String newStatus) {
        if (selectedOrder == null) return;

        java.util.Map<String, Object> updates = new java.util.HashMap<>();
        updates.put("orderStatus", newStatus);

        if ("preparing".equals(newStatus)) {
            updates.put("timestampAccepted", System.currentTimeMillis());
        } else if ("ready_for_pickup".equals(newStatus)) {
            // Wait for driver assignment
        } else if ("out_for_delivery".equals(newStatus)) {
            updates.put("timestampPickedUp", System.currentTimeMillis());
            updates.put("deliveryDriverId", "driver-mock-99");
        } else if ("delivered".equals(newStatus)) {
            updates.put("timestampCompleted", System.currentTimeMillis());
        }

        ordersRef.document(selectedOrder.getOrderId())
                .update(updates)
                .addOnSuccessListener(aVoid -> {
                    if (binding == null) return;
                    Toast.makeText(getContext(), "Order updated to " + newStatus, Toast.LENGTH_SHORT).show();
                    loadOrders();
                })
                .addOnFailureListener(e -> {
                    if (binding == null) return;
                    Toast.makeText(getContext(), "Failed to update order: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
    }

    private void selectOrder(Order order) {
        if (getContext() == null) return;
        selectedOrder = order;
        
        currentBottomSheet = new com.google.android.material.bottomsheet.BottomSheetDialog(requireContext());
        View bottomSheetView = currentBottomSheet.getLayoutInflater().inflate(R.layout.bottom_sheet_order_details, null);
        currentBottomSheet.setContentView(bottomSheetView);

        // Map views
        android.widget.TextView tvOrderId = bottomSheetView.findViewById(R.id.bsTvOrderId);
        android.widget.TextView tvAmount = bottomSheetView.findViewById(R.id.bsTvOrderAmount);
        android.widget.TextView tvGuest = bottomSheetView.findViewById(R.id.bsTvGuestName);
        android.widget.TextView tvDriver = bottomSheetView.findViewById(R.id.bsTvDriverInfo);
        android.widget.TextView tvAddress = bottomSheetView.findViewById(R.id.bsTvAddress);
        android.widget.TextView tvItems = bottomSheetView.findViewById(R.id.bsTvOrderItems);
        android.widget.ImageView ivPreview = bottomSheetView.findViewById(R.id.bsIvOrderPreview);

        if (tvOrderId != null) tvOrderId.setText("Order #" + order.getOrderId());
        if (tvAmount != null) tvAmount.setText(String.format(Locale.getDefault(), "Amount: ₹%.2f", order.getTotalAmount()));
        if (tvGuest != null) tvGuest.setText("Guest: " + (order.getGuestName() != null ? order.getGuestName() : "Customer"));
        
        String driver = order.getDeliveryDriverId();
        if (tvDriver != null) {
            if (driver == null || driver.isEmpty()) {
                tvDriver.setText("Driver: Unassigned");
            } else {
                tvDriver.setText("Driver ID: " + driver);
            }
        }

        com.freshcart.admin.data.DeliveryAddress addr = order.getDeliveryAddress();
        if (tvAddress != null) {
            if (addr != null && addr.getAddressLine() != null && !addr.getAddressLine().isEmpty()) {
                tvAddress.setText("Delivery Address: " + addr.getAddressLine());
            } else {
                tvAddress.setText("Delivery Address: Not provided");
            }
        }

        if (tvItems != null) tvItems.setText(order.getItemsAsString());
        
        if (ivPreview != null) {
            if (order.getItems() != null && !order.getItems().isEmpty()) {
                String imageUrl = KotlinInventoryManagerFragment.getProductImageUrl("grocery", String.valueOf(order.getItems().get(0)));
                ImageUtils.loadProductImage(getContext(), imageUrl, ivPreview);
            } else {
                ivPreview.setImageResource(R.drawable.ic_box_minimal);
            }
        }



        android.widget.TextView tvDeliveryOtp = bottomSheetView.findViewById(R.id.bsTvDeliveryOtp);
        View btnAdvance = bottomSheetView.findViewById(R.id.btnBsAdvanceStatus);
        View btnCancel = bottomSheetView.findViewById(R.id.btnBsCancelOrder);

        String otp = order.getDeliveryOtp();
        if (tvDeliveryOtp != null) {
            if (otp != null && !otp.isEmpty()) {
                tvDeliveryOtp.setText("Delivery OTP: " + otp);
            } else {
                tvDeliveryOtp.setText("Delivery OTP: Pending");
            }
        }

        String status = order.getOrderStatus() != null ? order.getOrderStatus().toLowerCase() : "";

        if (btnAdvance != null) {
            btnAdvance.setOnClickListener(v -> {
                btnAdvance.setEnabled(false);
                String nextStatus = "preparing";
                if ("placed".equals(status)) nextStatus = "preparing";
                else if ("preparing".equals(status)) nextStatus = "ready_for_pickup";
                else if ("ready_for_pickup".equals(status)) nextStatus = "out_for_delivery";
                else if ("out_for_delivery".equals(status)) nextStatus = "delivered";
                else if ("delivered".equals(status) || "cancelled".equals(status)) {
                    Toast.makeText(getContext(), "Cannot advance from " + status, Toast.LENGTH_SHORT).show();
                    currentBottomSheet.dismiss();
                    return;
                }
                updateOrderStatus(nextStatus);
                currentBottomSheet.dismiss();
            });
        }
        
        if (btnCancel != null) {
            btnCancel.setOnClickListener(v -> {
                btnCancel.setEnabled(false);
                updateOrderStatus("cancelled");
                currentBottomSheet.dismiss();
            });
        }

        currentBottomSheet.show();
    }

    private void showEditItemsDialog(Order order, android.widget.TextView tvItems) {
        if (getContext() == null) return;
        
        android.widget.EditText editText = new android.widget.EditText(getContext());
        editText.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        editText.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
        editText.setLines(8);
        editText.setMaxLines(15);
        editText.setPadding(32, 32, 32, 32);
        
        // Populate current items
        StringBuilder currentItems = new StringBuilder();
        if (order.getItems() != null) {
            for (Object itemObj : order.getItems()) {
                String item = String.valueOf(itemObj);
                currentItems.append(item).append("\n");
            }
        }
        editText.setText(currentItems.toString().trim());

        new androidx.appcompat.app.AlertDialog.Builder(getContext())
            .setTitle("Edit Product Details")
            .setMessage("Enter items, one per line:")
            .setView(editText)
            .setPositiveButton("Save", (dialog, which) -> {
                String updatedText = editText.getText().toString().trim();
                List<Object> newItems = new ArrayList<>();
                if (!updatedText.isEmpty()) {
                    for (String line : updatedText.split("\n")) {
                        if (!line.trim().isEmpty()) {
                            newItems.add(line.trim());
                        }
                    }
                }
                
                // Update Firestore
                ordersRef.document(order.getOrderId()).update("items", newItems)
                    .addOnSuccessListener(aVoid -> {
                        if (binding == null) return;
                        Toast.makeText(getContext(), "Items updated", Toast.LENGTH_SHORT).show();
                        order.setItems(newItems);
                        tvItems.setText(order.getItemsAsString());
                        adapter.notifyDataSetChanged();
                    })
                    .addOnFailureListener(e -> {
                        if (binding == null) return;
                        Toast.makeText(getContext(), "Failed to update items: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    });
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private String formatTime(long timestamp) {
        if (timestamp <= 0) return "--";
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());
        return sdf.format(new Date(timestamp));
    }

    private class OrderAdapter extends RecyclerView.Adapter<OrderAdapter.OrderViewHolder> {

        @NonNull
        @Override
        public OrderViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.list_item_order_history, parent, false);
            return new OrderViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull OrderViewHolder holder, int position) {
            Order item = displayedOrders.get(position);

            holder.tvId.setText("Order #" + item.getOrderId());
            holder.tvName.setText("Guest: " + item.getGuestName());
            holder.tvItems.setText(item.getItemsAsString());
            holder.tvAmount.setText(com.freshcart.admin.utils.CurrencyUtils.formatRupee(item.getTotalAmount()));
            
            String status = item.getOrderStatus() != null ? item.getOrderStatus() : "";
            holder.tvStatus.setText(status.toUpperCase());
            
            // Status-specific color formatting
            int colorRes = R.color.text_secondary;
            if ("placed".equalsIgnoreCase(status)) {
                colorRes = R.color.status_pending;
            } else if ("confirmed".equalsIgnoreCase(status) || "preparing".equalsIgnoreCase(status)) {
                colorRes = R.color.status_preparing;
            } else if ("ready_for_pickup".equalsIgnoreCase(status) || "out_for_delivery".equalsIgnoreCase(status)) {
                colorRes = R.color.status_ready;
            } else if ("delivered".equalsIgnoreCase(status)) {
                colorRes = R.color.status_delivered;
            }
            holder.tvStatus.setTextColor(ContextCompat.getColor(holder.itemView.getContext(), colorRes));
            
            holder.tvTime.setText(formatTime(item.getTimestampPlaced()));

            // Load Product Image Preview
            if (item.getItems() != null && !item.getItems().isEmpty()) {
                String firstItemName = String.valueOf(item.getItems().get(0));
                String imageUrl = KotlinInventoryManagerFragment.getProductImageUrl("grocery", firstItemName);
                ImageUtils.loadProductImage(holder.itemView.getContext(), imageUrl, holder.ivPreview);
            } else {
                holder.ivPreview.setImageResource(R.drawable.ic_box_minimal);
            }

            // Always show the action container for vendor (vendor manages status too)
            holder.actionContainer.setVisibility(View.VISIBLE);
            
            // Vendors shouldn't assign drivers directly or reorder, hide them
            holder.btnAssignInline.setVisibility(View.GONE);
            holder.btnReorderInline.setVisibility(View.GONE);

            holder.btnCancelInline.setOnClickListener(v -> {
                v.setEnabled(false);
                selectedOrder = item;
                updateOrderStatus("cancelled");
            });

            holder.btnAdvanceInline.setOnClickListener(v -> {
                v.setEnabled(false);
                selectedOrder = item;
                String nextStatus = getNextStatus(status);
                if (nextStatus != null) {
                    updateOrderStatus(nextStatus);
                } else {
                    Toast.makeText(holder.itemView.getContext(), "Cannot advance status", Toast.LENGTH_SHORT).show();
                    v.setEnabled(true);
                }
            });

            holder.itemView.setOnClickListener(v -> selectOrder(item));
        }

        private String getNextStatus(String currentStatus) {
            if (currentStatus == null) return "confirmed";
            switch (currentStatus.toLowerCase()) {
                case "placed": return "confirmed";
                case "confirmed":
                case "preparing": return "ready_for_pickup";
                case "ready_for_pickup": return "out_for_delivery";
                case "out_for_delivery": return "delivered";
                default: return null;
            }
        }

        @Override
        public int getItemCount() {
            return displayedOrders.size();
        }

        class OrderViewHolder extends RecyclerView.ViewHolder {
            android.widget.TextView tvId, tvName, tvItems, tvAmount, tvStatus, tvTime;
            com.google.android.material.imageview.ShapeableImageView ivPreview;
            android.view.View actionContainer;
            android.widget.Button btnCancelInline, btnAdvanceInline, btnAssignInline, btnReorderInline;

            public OrderViewHolder(@NonNull View itemView) {
                super(itemView);
                tvId = itemView.findViewById(R.id.tvId);
                tvName = itemView.findViewById(R.id.tvName);
                tvItems = itemView.findViewById(R.id.tvItems);
                tvAmount = itemView.findViewById(R.id.tvAmount);
                tvStatus = itemView.findViewById(R.id.tvStatus);
                tvTime = itemView.findViewById(R.id.tvOrderTimestamp);
                ivPreview = itemView.findViewById(R.id.ivOrderPreview);
                actionContainer = itemView.findViewById(R.id.btnCardAction);
            }
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}


