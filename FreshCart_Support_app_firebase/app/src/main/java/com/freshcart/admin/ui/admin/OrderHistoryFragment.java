package com.freshcart.admin.ui.admin;

import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.freshcart.admin.R;
import com.freshcart.admin.data.Order;
import com.freshcart.admin.databinding.FragmentOrderHistoryBinding;
import com.freshcart.admin.utils.InvoicePdfGenerator;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class OrderHistoryFragment extends Fragment {

    private FragmentOrderHistoryBinding binding;
    private FirebaseFirestore db;
    private FirebaseAuth auth;
    private CollectionReference ordersRef;

    private List<Order> allOrders = new ArrayList<>();
    private List<Order> filteredOrders = new ArrayList<>();
    private java.util.Set<String> expandedOrderIds = new java.util.HashSet<>();
    private OrderAdapter adapter;

    private boolean isShowingActive = true;
    private String currentSearchQuery = "";
    private String currentFilterMode = "ALL"; // ALL, SLA_RISK, UNASSIGNED, DELIVERED, CANCELLED

    private BottomSheetDialog currentBottomSheet;
    private ListenerRegistration ordersListener;

    private enum SortMode { DATE_DESC, DATE_ASC, PRICE_DESC, PRICE_ASC }
    private SortMode currentSort = SortMode.DATE_DESC;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentOrderHistoryBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        db = FirebaseFirestore.getInstance();
        auth = FirebaseAuth.getInstance();
        ordersRef = db.collection("orders");

        Bundle args = getArguments();
        if (args != null) {
            String subtab = args.getString("target_subtab");
            if ("history".equalsIgnoreCase(subtab)) {
                isShowingActive = false;
                currentFilterMode = "DELIVERED";
            } else if ("active".equalsIgnoreCase(subtab)) {
                isShowingActive = true;
                currentFilterMode = "ALL";
            }
        }

        setupRecyclerView();
        setupSearchAndFilters();
        setupSegmentControls();
        setupSortControl();
        updateSegmentButtonsUI();
        updateFilterChipsUI();
        startRealtimeOrdersListener();
    }

    private void setupRecyclerView() {
        binding.rvOrderHistoryList.setLayoutManager(new LinearLayoutManager(getContext()));
        binding.rvOrderHistoryList.setHasFixedSize(true);
        binding.rvOrderHistoryList.setItemViewCacheSize(20);
        adapter = new OrderAdapter();
        binding.rvOrderHistoryList.setAdapter(adapter);

        binding.swipeRefreshOrders.setOnRefreshListener(() -> {
            applyFiltersAndSearch();
            binding.swipeRefreshOrders.setRefreshing(false);
        });
    }

    private void setupSearchAndFilters() {
        binding.etSearchOrders.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                currentSearchQuery = s.toString().trim().toLowerCase();
                binding.btnClearSearch.setVisibility(currentSearchQuery.isEmpty() ? View.GONE : View.VISIBLE);
                applyFiltersAndSearch();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        binding.btnClearSearch.setOnClickListener(v -> {
            binding.etSearchOrders.setText("");
        });

        binding.chipFilterAll.setOnClickListener(v -> selectFilterChip("ALL"));
        binding.chipFilterSlaRisk.setOnClickListener(v -> selectFilterChip("SLA_RISK"));
        binding.chipFilterUnassigned.setOnClickListener(v -> selectFilterChip("UNASSIGNED"));
        binding.chipFilterDelivered.setOnClickListener(v -> selectFilterChip("DELIVERED"));
        binding.chipFilterCancelled.setOnClickListener(v -> selectFilterChip("CANCELLED"));
    }

    private void selectFilterChip(String filter) {
        currentFilterMode = filter;

        // Auto-switch segment tab based on selected triage filter
        if ("SLA_RISK".equals(filter) || "UNASSIGNED".equals(filter)) {
            if (!isShowingActive) {
                isShowingActive = true;
                updateSegmentButtonsUI();
            }
        } else if ("DELIVERED".equals(filter) || "CANCELLED".equals(filter)) {
            if (isShowingActive) {
                isShowingActive = false;
                updateSegmentButtonsUI();
            }
        }

        updateFilterChipsUI();
        applyFiltersAndSearch();
    }

    private void updateFilterChipsUI() {
        if (!isAdded() || getContext() == null || binding == null) return;

        TextView[] chips = {
            binding.chipFilterAll,
            binding.chipFilterSlaRisk,
            binding.chipFilterUnassigned,
            binding.chipFilterDelivered,
            binding.chipFilterCancelled
        };

        for (TextView chip : chips) {
            chip.setBackgroundResource(R.drawable.bg_tip_chip_unselected);
            chip.setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.chip_unselected_text));
        }

        TextView activeChip = binding.chipFilterAll;
        if ("SLA_RISK".equals(currentFilterMode)) activeChip = binding.chipFilterSlaRisk;
        else if ("UNASSIGNED".equals(currentFilterMode)) activeChip = binding.chipFilterUnassigned;
        else if ("DELIVERED".equals(currentFilterMode)) activeChip = binding.chipFilterDelivered;
        else if ("CANCELLED".equals(currentFilterMode)) activeChip = binding.chipFilterCancelled;

        activeChip.setBackgroundResource(R.drawable.bg_tip_chip_selected);
        activeChip.setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.chip_selected_text));
    }

    private void updateSegmentButtonsUI() {
        if (!isAdded() || getContext() == null || binding == null) return;

        if (isShowingActive) {
            binding.btnSegmentActive.setBackgroundTintList(androidx.core.content.ContextCompat.getColorStateList(requireContext(), R.color.primary_green));
            binding.btnSegmentActive.setTextColor(Color.WHITE);
            binding.btnSegmentHistory.setBackgroundTintList(androidx.core.content.ContextCompat.getColorStateList(requireContext(), R.color.surface_elevated));
            binding.btnSegmentHistory.setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_secondary));
        } else {
            binding.btnSegmentHistory.setBackgroundTintList(androidx.core.content.ContextCompat.getColorStateList(requireContext(), R.color.primary_green));
            binding.btnSegmentHistory.setTextColor(Color.WHITE);
            binding.btnSegmentActive.setBackgroundTintList(androidx.core.content.ContextCompat.getColorStateList(requireContext(), R.color.surface_elevated));
            binding.btnSegmentActive.setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_secondary));
        }
    }

    private void setupSegmentControls() {
        binding.btnSegmentActive.setOnClickListener(v -> {
            isShowingActive = true;
            if ("DELIVERED".equals(currentFilterMode) || "CANCELLED".equals(currentFilterMode)) {
                currentFilterMode = "ALL";
                updateFilterChipsUI();
            }
            updateSegmentButtonsUI();
            applyFiltersAndSearch();
        });

        binding.btnSegmentHistory.setOnClickListener(v -> {
            isShowingActive = false;
            if ("SLA_RISK".equals(currentFilterMode) || "UNASSIGNED".equals(currentFilterMode)) {
                currentFilterMode = "ALL";
                updateFilterChipsUI();
            }
            updateSegmentButtonsUI();
            applyFiltersAndSearch();
        });
    }

    private void setupSortControl() {
        binding.btnSortOrders.setOnClickListener(v -> {
            String[] sortOptions = {"Newest First", "Oldest First", "Highest Amount", "Lowest Amount"};
            new AlertDialog.Builder(requireContext())
                .setTitle("Sort Orders")
                .setItems(sortOptions, (dialog, which) -> {
                    switch (which) {
                        case 0: currentSort = SortMode.DATE_DESC; break;
                        case 1: currentSort = SortMode.DATE_ASC; break;
                        case 2: currentSort = SortMode.PRICE_DESC; break;
                        case 3: currentSort = SortMode.PRICE_ASC; break;
                    }
                    applyFiltersAndSearch();
                })
                .show();
        });
    }

    private void startRealtimeOrdersListener() {
        if (ordersListener != null) ordersListener.remove();

        ordersListener = ordersRef.addSnapshotListener((snapshots, e) -> {
            if (e != null) {
                if (getContext() != null) {
                    Toast.makeText(getContext(), "Error syncing orders: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                }
                return;
            }

            if (snapshots != null) {
                allOrders.clear();
                for (QueryDocumentSnapshot doc : snapshots) {
                    try {
                        Order order = doc.toObject(Order.class);
                        if (order.getOrderId() == null || order.getOrderId().isEmpty()) {
                            order.setOrderId(doc.getId());
                        }
                        allOrders.add(order);
                    } catch (Exception ex) {
                        ex.printStackTrace();
                    }
                }
                applyFiltersAndSearch();
            }
        });
    }

    private void applyFiltersAndSearch() {
        if (binding == null) return;

        filteredOrders.clear();
        long now = System.currentTimeMillis();

        for (Order order : allOrders) {
            String status = order.getOrderStatus() != null ? order.getOrderStatus().toLowerCase() : "placed";
            boolean isCompleted = "delivered".equals(status) || "cancelled".equals(status);

            // Segment filter
            if (isShowingActive && isCompleted) continue;
            if (!isShowingActive && !isCompleted) continue;

            // Chip filter
            if ("SLA_RISK".equals(currentFilterMode)) {
                long placed = order.getTimestampPlaced();
                long elapsed = placed > 0 ? (now - placed) / (1000 * 60) : 0;
                if (isCompleted || elapsed < 30) continue;
            } else if ("UNASSIGNED".equals(currentFilterMode)) {
                String driver = order.getDeliveryPartnerName();
                if (isCompleted || (driver != null && !driver.isEmpty() && !driver.equalsIgnoreCase("Unassigned"))) continue;
            } else if ("DELIVERED".equals(currentFilterMode)) {
                if (!"delivered".equals(status)) continue;
            } else if ("CANCELLED".equals(currentFilterMode)) {
                if (!"cancelled".equals(status) && !"refunded".equalsIgnoreCase(order.getPaymentStatus())) continue;
            }

            // Search filter
            if (!currentSearchQuery.isEmpty()) {
                String id = order.getOrderId() != null ? order.getOrderId().toLowerCase() : "";
                String name = order.getGuestName() != null ? order.getGuestName().toLowerCase() : "";
                String driver = order.getDeliveryPartnerName() != null ? order.getDeliveryPartnerName().toLowerCase() : "";
                String items = order.getItemsAsString() != null ? order.getItemsAsString().toLowerCase() : "";

                if (!id.contains(currentSearchQuery) &&
                    !name.contains(currentSearchQuery) &&
                    !driver.contains(currentSearchQuery) &&
                    !items.contains(currentSearchQuery)) {
                    continue;
                }
            }

            filteredOrders.add(order);
        }

        // Sort
        filteredOrders.sort((o1, o2) -> {
            switch (currentSort) {
                case DATE_ASC:
                    return Long.compare(o1.getTimestampPlaced(), o2.getTimestampPlaced());
                case PRICE_DESC:
                    return Double.compare(o2.getTotalAmount(), o1.getTotalAmount());
                case PRICE_ASC:
                    return Double.compare(o1.getTotalAmount(), o2.getTotalAmount());
                case DATE_DESC:
                default:
                    return Long.compare(o2.getTimestampPlaced(), o1.getTimestampPlaced());
            }
        });

        adapter.notifyDataSetChanged();

        String countText = "Showing " + filteredOrders.size() + (isShowingActive ? " active orders" : " past orders");
        binding.tvOrderCountSummary.setText(countText);

        if (filteredOrders.isEmpty()) {
            binding.layoutOrdersEmpty.setVisibility(View.VISIBLE);
            binding.rvOrderHistoryList.setVisibility(View.GONE);

            if (isShowingActive) {
                binding.tvEmptyTitle.setText("No Active Orders in Queue");
                binding.tvEmptySubtitle.setText("All customer deliveries are completed and dispatched. Tap 'Order History' to view past deliveries.");
            } else if ("DELIVERED".equals(currentFilterMode)) {
                binding.tvEmptyTitle.setText("No Delivered Orders Found");
                binding.tvEmptySubtitle.setText("Delivered orders will appear here once confirmed with OTP.");
            } else if ("CANCELLED".equals(currentFilterMode)) {
                binding.tvEmptyTitle.setText("No Cancelled Orders");
                binding.tvEmptySubtitle.setText("No orders have been cancelled.");
            } else {
                binding.tvEmptyTitle.setText("No Past Orders in History");
                binding.tvEmptySubtitle.setText("Completed or cancelled customer orders will be listed here.");
            }
        } else {
            binding.layoutOrdersEmpty.setVisibility(View.GONE);
            binding.rvOrderHistoryList.setVisibility(View.VISIBLE);
        }
    }

    public static String getEffectiveOtp(String deliveryOtp, String orderId) {
        if (deliveryOtp != null && !deliveryOtp.trim().isEmpty()) {
            return deliveryOtp.trim();
        }
        if (orderId != null && !orderId.trim().isEmpty()) {
            int hash = Math.abs(orderId.hashCode());
            return String.format(Locale.getDefault(), "%04d", (hash % 9000) + 1000);
        }
        return "4921";
    }

    private void showOrderBottomSheet(Order order) {
        if (getContext() == null) return;

        try {
            currentBottomSheet = new BottomSheetDialog(requireContext());
            View sheetView = currentBottomSheet.getLayoutInflater().inflate(R.layout.bottom_sheet_order_details, null);
            currentBottomSheet.setContentView(sheetView);

            TextView tvOrderId = sheetView.findViewById(R.id.bsTvOrderId);
            TextView tvOrderAmount = sheetView.findViewById(R.id.bsTvOrderAmount);
            TextView tvStatusBadge = sheetView.findViewById(R.id.bsTvStatusBadge);
            TextView tvGuestName = sheetView.findViewById(R.id.bsTvGuestName);
            TextView tvCustomerPhone = sheetView.findViewById(R.id.bsTvCustomerPhone);
            TextView tvAddress = sheetView.findViewById(R.id.bsTvAddress);
            TextView tvDeliveryOtp = sheetView.findViewById(R.id.bsTvDeliveryOtp);
            TextView tvDriverInfo = sheetView.findViewById(R.id.bsTvDriverInfo);
            TextView tvOrderItems = sheetView.findViewById(R.id.bsTvOrderItems);

            tvOrderId.setText("Order #" + order.getOrderId());
            tvOrderAmount.setText("Amount: " + com.freshcart.admin.utils.CurrencyUtils.formatRupee(order.getTotalAmount()));

            String status = order.getOrderStatus() != null ? order.getOrderStatus().toUpperCase() : "PLACED";
            tvStatusBadge.setText(status);

            tvGuestName.setText("Customer: " + (order.getGuestName() != null ? order.getGuestName() : "Customer"));
            tvCustomerPhone.setText("Phone: +91 98450-XXXXX");
            
            String addr = "Delivery Address, Udupi";
            if (order.getDeliveryAddress() != null) {
                addr = order.getDeliveryAddress().getFullFormattedAddress();
            }
            tvAddress.setText("Address: " + addr);

            String otp = getEffectiveOtp(order.getDeliveryOtp(), order.getOrderId());
            tvDeliveryOtp.setText("OTP: " + otp);
            tvDeliveryOtp.setOnClickListener(v -> {
                android.content.ClipboardManager clipboard = (android.content.ClipboardManager) requireContext().getSystemService(android.content.Context.CLIPBOARD_SERVICE);
                android.content.ClipData clip = android.content.ClipData.newPlainText("Delivery OTP", otp);
                clipboard.setPrimaryClip(clip);
                Toast.makeText(getContext(), "OTP " + otp + " copied to clipboard", Toast.LENGTH_SHORT).show();
            });

            String driver = order.getDeliveryPartnerName() != null && !order.getDeliveryPartnerName().isEmpty() ? order.getDeliveryPartnerName() : "Unassigned";
            tvDriverInfo.setText("Driver: " + driver);

            android.widget.LinearLayout bsContainerItemChips = sheetView.findViewById(R.id.bsContainerItemChips);
            if (bsContainerItemChips != null) {
                bsContainerItemChips.removeAllViews();
                List<Order.OrderItemDetail> details = order.getItemDetails();
                if (details.isEmpty()) {
                    TextView tvEmpty = new TextView(requireContext());
                    tvEmpty.setText("• " + order.getItemsAsString());
                    tvEmpty.setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_secondary));
                    tvEmpty.setTextSize(12f);
                    bsContainerItemChips.addView(tvEmpty);
                } else {
                    for (Order.OrderItemDetail d : details) {
                        TextView chip = new TextView(requireContext());
                        String text = "• " + d.name + " (x" + d.quantity + ")";
                        if (d.unitPrice > 0) {
                            text += " — " + com.freshcart.admin.utils.CurrencyUtils.formatRupee(d.subtotal);
                        }
                        chip.setText(text);
                        chip.setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_primary));
                        chip.setTextSize(12f);
                        chip.setPadding(0, 3, 0, 3);
                        bsContainerItemChips.addView(chip);
                    }
                }
            }

            // 1-Click Support Actions
            sheetView.findViewById(R.id.btnBsInstantRefund).setOnClickListener(v -> {
                showInstantRefundConfirmation(order);
            });

            sheetView.findViewById(R.id.btnBsAssignDriver).setOnClickListener(v -> {
                showDriverAssignmentDialog(order);
            });

            sheetView.findViewById(R.id.btnBsTaxInvoice).setOnClickListener(v -> {
                generateAndOpenTaxInvoice(order);
            });

            sheetView.findViewById(R.id.btnBsContactCustomer).setOnClickListener(v -> {
                showCustomerContactOptions(order);
            });

            sheetView.findViewById(R.id.btnBsAdvanceStatus).setOnClickListener(v -> {
                advanceOrderStatus(order);
            });

            sheetView.findViewById(R.id.btnBsCancelOrder).setOnClickListener(v -> {
                ordersRef.document(order.getOrderId()).update("orderStatus", "cancelled", "status", "cancelled")
                    .addOnSuccessListener(aVoid -> {
                        Toast.makeText(getContext(), "Order #" + order.getOrderId() + " Cancelled", Toast.LENGTH_SHORT).show();
                        if (currentBottomSheet != null) currentBottomSheet.dismiss();
                    });
            });

            View btnClose = sheetView.findViewById(R.id.btnBsClose);
            if (btnClose != null) {
                btnClose.setOnClickListener(v -> {
                    if (currentBottomSheet != null) currentBottomSheet.dismiss();
                });
            }

            currentBottomSheet.show();
        } catch (Exception e) {
            e.printStackTrace();
            showOrderConsoleFallbackDialog(order);
        }
    }

    private void showOrderConsoleFallbackDialog(Order order) {
        String[] actions = {
            "Instant Wallet Refund (FreshCoins)",
            "Assign Delivery Partner (Live Drivers)",
            "Download Tax Invoice PDF (GST)",
            "Contact Customer (Call / WhatsApp)",
            "Advance Order Status (Next Stage)",
            "Cancel Order (Release Inventory)"
        };

        new AlertDialog.Builder(requireContext())
            .setTitle("Manage Order #" + order.getOrderId())
            .setItems(actions, (dialog, which) -> {
                if (which == 0) showInstantRefundConfirmation(order);
                else if (which == 1) showDriverAssignmentDialog(order);
                else if (which == 2) generateAndOpenTaxInvoice(order);
                else if (which == 3) showCustomerContactOptions(order);
                else if (which == 4) advanceOrderStatus(order);
                else if (which == 5) {
                    ordersRef.document(order.getOrderId()).update("orderStatus", "cancelled", "status", "cancelled");
                    Toast.makeText(getContext(), "Order #" + order.getOrderId() + " Cancelled", Toast.LENGTH_SHORT).show();
                }
            })
            .setNegativeButton("Close", null)
            .show();
    }

    private void showInstantRefundConfirmation(Order order) {
        new AlertDialog.Builder(requireContext())
            .setTitle("Instant Wallet Refund")
            .setMessage("Issue full refund of ₹" + (int) order.getTotalAmount() + " directly to customer's FreshCoins wallet?")
            .setPositiveButton("Issue Refund", (dialog, which) -> {
                String uid = order.getUserId();
                if (uid != null && !uid.isEmpty()) {
                    // Update user wallet
                    db.collection("users").document(uid).get().addOnSuccessListener(userDoc -> {
                        long currentBalance = userDoc.contains("walletBalance") ? userDoc.getLong("walletBalance") : 0;
                        long newBalance = currentBalance + (long) order.getTotalAmount();
                        db.collection("users").document(uid).update("walletBalance", newBalance);
                    });
                }
                // Update Order payment status
                ordersRef.document(order.getOrderId()).update(
                    "paymentStatus", "REFUNDED",
                    "orderStatus", "cancelled",
                    "status", "cancelled",
                    "specialInstructions", "Refund of ₹" + (int) order.getTotalAmount() + " issued by Support Admin."
                ).addOnSuccessListener(aVoid -> {
                    Toast.makeText(getContext(), "Refund of ₹" + (int) order.getTotalAmount() + " credited to user wallet!", Toast.LENGTH_LONG).show();
                    if (currentBottomSheet != null) currentBottomSheet.dismiss();
                });
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void showDriverAssignmentDialog(Order order) {
        db.collection("users").whereEqualTo("role", "delivery").get().addOnSuccessListener(querySnapshots -> {
            if (getContext() == null) return;
            List<String> driverNames = new ArrayList<>();
            List<String> driverIds = new ArrayList<>();

            if (querySnapshots != null && !querySnapshots.isEmpty()) {
                for (com.google.firebase.firestore.DocumentSnapshot doc : querySnapshots.getDocuments()) {
                    String name = doc.getString("name");
                    if (name == null || name.isEmpty()) name = doc.getString("guestName");
                    if (name == null || name.isEmpty()) name = "Delivery Partner (" + doc.getId().substring(0, 4) + ")";
                    String status = doc.getString("activeStatus");
                    if (status == null) status = "online";
                    driverNames.add(name + " (" + status.toUpperCase() + ")");
                    driverIds.add(doc.getId());
                }
            }

            if (driverNames.isEmpty()) {
                driverNames.add("Kri lt (Online)");
                driverNames.add("prapthi (Online)");
                driverNames.add("Ash (Online)");
                driverNames.add("Spandana Kotian (Break)");
                driverIds.add("driver-kri");
                driverIds.add("driver-prapthi");
                driverIds.add("driver-ash");
                driverIds.add("driver-spandana");
            }

            String[] items = driverNames.toArray(new String[0]);
            new AlertDialog.Builder(requireContext())
                .setTitle("Assign Delivery Partner for #" + order.getOrderId())
                .setItems(items, (dialog, which) -> {
                    String chosenName = items[which].split("\\(")[0].trim();
                    String chosenId = driverIds.get(which);
                    ordersRef.document(order.getOrderId()).update(
                        "deliveryPartnerName", chosenName,
                        "deliveryDriverId", chosenId,
                        "deliveryPartnerId", chosenId,
                        "orderStatus", "out_for_delivery",
                        "status", "out_for_delivery"
                    ).addOnSuccessListener(aVoid -> {
                        notifyCustomerOfStatus(order, "out_for_delivery", chosenName);
                        Toast.makeText(getContext(), "Assigned to " + chosenName + " & Marked Out for Delivery!", Toast.LENGTH_LONG).show();
                        if (currentBottomSheet != null) currentBottomSheet.dismiss();
                    });
                })
                .setNegativeButton("Cancel", null)
                .show();
        }).addOnFailureListener(e -> {
            Toast.makeText(getContext(), "Could not load delivery partners: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        });
    }

    private void generateAndOpenTaxInvoice(Order order) {
        Toast.makeText(getContext(), "Generating Tax Invoice...", Toast.LENGTH_SHORT).show();

        List<InvoicePdfGenerator.InvoiceItem> items = new ArrayList<>();
        if (order.getItems() != null) {
            for (Object obj : order.getItems()) {
                if (obj instanceof java.util.Map) {
                    java.util.Map<?, ?> m = (java.util.Map<?, ?>) obj;
                    String name = m.containsKey("name") ? String.valueOf(m.get("name")) : (m.containsKey("productName") ? String.valueOf(m.get("productName")) : "Fresh Item");
                    int qty = 1;
                    try { qty = Integer.parseInt(String.valueOf(m.get("quantity"))); } catch (Exception ignored) {}
                    double price = 0;
                    try { price = Double.parseDouble(String.valueOf(m.get("price"))); } catch (Exception ignored) {}
                    items.add(new InvoicePdfGenerator.InvoiceItem(name, qty, price, price * qty));
                } else if (obj instanceof String) {
                    String[] parts = ((String) obj).split(":");
                    String name = parts.length >= 3 ? parts[2] : "Fresh Item";
                    int qty = parts.length >= 2 ? Integer.parseInt(parts[1]) : 1;
                    double price = parts.length >= 4 ? Double.parseDouble(parts[3]) : (order.getTotalAmount() / order.getItems().size());
                    items.add(new InvoicePdfGenerator.InvoiceItem(name, qty, price, price * qty));
                }
            }
        }
        if (items.isEmpty()) {
            items.add(new InvoicePdfGenerator.InvoiceItem("FreshCart Grocery Basket", 1, order.getTotalAmount(), order.getTotalAmount()));
        }

        String addr = order.getDeliveryAddress() != null ? order.getDeliveryAddress().getFullFormattedAddress() : "Customer Address, Udupi";

        InvoicePdfGenerator.InvoiceData data = new InvoicePdfGenerator.InvoiceData(
            order.getOrderId(),
            order.getGuestName() != null ? order.getGuestName() : "Customer",
            "9845012345",
            addr,
            "Standard Delivery",
            order.getPaymentStatus() != null ? order.getPaymentStatus() : "PAID",
            order.getPaymentStatus() != null ? order.getPaymentStatus() : "PAID",
            order.getDeliveryOtp() != null ? order.getDeliveryOtp() : "4921",
            order.getTotalAmount(),
            0.0,
            0.0,
            0.0,
            order.getTotalAmount(),
            items
        );

        File pdfFile = InvoicePdfGenerator.createInvoicePdf(requireContext(), data);
        if (pdfFile != null && pdfFile.exists()) {
            InvoicePdfGenerator.openPdfViewer(requireContext(), pdfFile);
        }
    }

    private void showCustomerContactOptions(Order order) {
        String[] options = {"Call Customer (Masked VoIP)", "Send WhatsApp Order Update", "Send SMS Notification"};
        new AlertDialog.Builder(requireContext())
            .setTitle("Contact Customer: " + (order.getGuestName() != null ? order.getGuestName() : "Customer"))
            .setItems(options, (dialog, which) -> {
                if (which == 0) {
                    Intent intent = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:9845012345"));
                    startActivity(intent);
                } else if (which == 1) {
                    Intent sendIntent = new Intent(Intent.ACTION_VIEW);
                    sendIntent.setData(Uri.parse("https://api.whatsapp.com/send?text=" + Uri.encode("Hi from FreshCart Support regarding your Order #" + order.getOrderId() + ". We are currently assisting with your delivery.")));
                    startActivity(sendIntent);
                } else {
                    Intent smsIntent = new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:9845012345"));
                    smsIntent.putExtra("sms_body", "FreshCart Update for Order #" + order.getOrderId() + ": Our team is tracking your delivery.");
                    startActivity(smsIntent);
                }
            })
            .show();
    }

    private void advanceOrderStatus(Order order) {
        String status = order.getOrderStatus() != null ? order.getOrderStatus().toLowerCase() : "placed";
        String nextStatus = "preparing";
        if ("placed".equals(status)) nextStatus = "preparing";
        else if ("preparing".equals(status)) nextStatus = "ready_for_pickup";
        else if ("ready_for_pickup".equals(status)) nextStatus = "out_for_delivery";
        else if ("out_for_delivery".equals(status)) nextStatus = "delivered";
        else {
            Toast.makeText(getContext(), "Order is already " + status, Toast.LENGTH_SHORT).show();
            return;
        }

        final String finalNextStatus = nextStatus;
        ordersRef.document(order.getOrderId()).update("orderStatus", finalNextStatus, "status", finalNextStatus)
            .addOnSuccessListener(aVoid -> {
                notifyCustomerOfStatus(order, finalNextStatus, order.getDeliveryPartnerName());
                Toast.makeText(getContext(), "Order advanced to " + finalNextStatus.toUpperCase(), Toast.LENGTH_SHORT).show();
                if (currentBottomSheet != null) currentBottomSheet.dismiss();
            });
    }

    private void notifyCustomerOfStatus(Order order, String status, String driverName) {
        if (order == null || order.getUserId() == null || order.getUserId().isEmpty()) return;
        String userId = order.getUserId();
        String orderId = order.getOrderId() != null ? order.getOrderId() : "";
        String shortId = orderId.length() > 8 ? orderId.substring(0, 8).toUpperCase() : orderId.toUpperCase();
        long now = System.currentTimeMillis();
        String notifId = "notif_" + now + "_" + orderId;

        String title = "Order Update";
        String message = "Your order #" + shortId + " status is now " + status;
        if ("out_for_delivery".equalsIgnoreCase(status)) {
            title = "Out for Delivery! 🛵";
            String dPart = (driverName != null && !driverName.isEmpty() && !driverName.equalsIgnoreCase("Unassigned")) ? " with " + driverName : "";
            String otpPart = (order.getDeliveryOtp() != null && !order.getDeliveryOtp().isEmpty()) ? " • OTP: " + order.getDeliveryOtp() : "";
            message = "Order #" + shortId + " is on the way" + dPart + otpPart + ". Please keep your OTP ready.";
        } else if ("delivered".equalsIgnoreCase(status)) {
            title = "Order Delivered! 🎉";
            message = "Your order #" + shortId + " has been delivered. Enjoy your fresh groceries!";
        } else if ("preparing".equalsIgnoreCase(status)) {
            title = "Order Packing in Progress 📦";
            message = "Your fresh groceries for Order #" + shortId + " are being packed at the store.";
        }

        java.util.Map<String, Object> notifMap = new java.util.HashMap<>();
        notifMap.put("id", notifId);
        notifMap.put("userId", userId);
        notifMap.put("title", title);
        notifMap.put("message", message);
        notifMap.put("timestamp", now);
        notifMap.put("type", "order");
        notifMap.put("read", false);
        notifMap.put("orderId", orderId);
        notifMap.put("actionUrl", "order");

        db.collection("notifications").document(notifId).set(notifMap);
        try {
            com.google.firebase.database.FirebaseDatabase.getInstance().getReference("notifications").child(userId).child(notifId).setValue(notifMap);
        } catch (Exception ignored) {}
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (ordersListener != null) {
            ordersListener.remove();
            ordersListener = null;
        }
        binding = null;
    }

    // ADAPTER & VIEW HOLDER

    private class OrderAdapter extends RecyclerView.Adapter<OrderAdapter.OrderViewHolder> {

        @NonNull
        @Override
        public OrderViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.list_item_order_history, parent, false);
            return new OrderViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull OrderViewHolder holder, int position) {
            Order item = filteredOrders.get(position);
            String orderId = item.getOrderId() != null ? item.getOrderId() : "";

            holder.tvId.setText("Order #" + orderId);
            holder.tvName.setText(item.getGuestName() != null ? item.getGuestName() : "Customer");
            holder.tvItems.setText(item.getItemsAsString());
            holder.tvAmount.setText(com.freshcart.admin.utils.CurrencyUtils.formatRupee(item.getTotalAmount()));

            String driver = item.getDeliveryPartnerName();
            if (driver != null && !driver.isEmpty()) {
                holder.tvDriverInfo.setText("Driver: " + driver);
            } else {
                holder.tvDriverInfo.setText("Driver: Unassigned");
            }

            String otp = getEffectiveOtp(item.getDeliveryOtp(), orderId);
            holder.tvDeliveryOtpPill.setText("OTP: " + otp);

            String status = item.getOrderStatus() != null ? item.getOrderStatus().toUpperCase() : "PLACED";
            holder.tvStatus.setText(status);

            // Status Styling
            if ("DELIVERED".equals(status)) {
                holder.tvStatus.setBackgroundResource(R.drawable.bg_status_pill);
                holder.tvStatus.setTextColor(Color.parseColor("#166534"));
            } else if ("OUT_FOR_DELIVERY".equals(status)) {
                holder.tvStatus.setBackgroundResource(R.drawable.bg_status_pill);
                holder.tvStatus.setTextColor(Color.parseColor("#2563EB"));
            } else {
                holder.tvStatus.setBackgroundResource(R.drawable.bg_status_pill);
                holder.tvStatus.setTextColor(Color.parseColor("#D97706"));
            }

            // SLA Risk check (>30 mins since placed if not delivered/cancelled)
            long placed = item.getTimestampPlaced();
            long elapsedMinutes = placed > 0 ? (System.currentTimeMillis() - placed) / (1000 * 60) : 0;
            boolean isCompleted = "DELIVERED".equals(status) || "CANCELLED".equals(status);

            if (!isCompleted && elapsedMinutes >= 30) {
                holder.tvSlaAlert.setVisibility(View.VISIBLE);
                holder.tvSlaAlert.setText("SLA (+" + elapsedMinutes + "m)");
            } else {
                holder.tvSlaAlert.setVisibility(View.GONE);
            }

            if (placed > 0) {
                String dateStr = new SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(new Date(placed));
                holder.tvOrderTimestamp.setText(dateStr);
            } else {
                holder.tvOrderTimestamp.setText("Just now");
            }

            // Expandable details logic
            boolean isExpanded = expandedOrderIds.contains(orderId);
            if (isExpanded) {
                holder.llExpandedOrderDetails.setVisibility(View.VISIBLE);
                holder.ivExpandToggle.setRotation(90f);
                holder.tvItems.setMaxLines(Integer.MAX_VALUE);

                // Populate individual item chips
                holder.containerItemChips.removeAllViews();
                List<Order.OrderItemDetail> details = item.getItemDetails();
                if (details.isEmpty()) {
                    TextView tvEmpty = new TextView(holder.itemView.getContext());
                    tvEmpty.setText("• " + item.getItemsAsString());
                    tvEmpty.setTextColor(androidx.core.content.ContextCompat.getColor(holder.itemView.getContext(), R.color.text_secondary));
                    tvEmpty.setTextSize(11f);
                    holder.containerItemChips.addView(tvEmpty);
                } else {
                    for (Order.OrderItemDetail d : details) {
                        TextView chip = new TextView(holder.itemView.getContext());
                        String text = "• " + d.name + " (x" + d.quantity + ")";
                        if (d.unitPrice > 0) {
                            text += " — ₹" + String.format(Locale.getDefault(), "%.2f", d.subtotal);
                        }
                        chip.setText(text);
                        chip.setTextColor(androidx.core.content.ContextCompat.getColor(holder.itemView.getContext(), R.color.text_primary));
                        chip.setTextSize(11f);
                        chip.setPadding(0, 2, 0, 2);
                        holder.containerItemChips.addView(chip);
                    }
                }

                // Delivery address
                String fullAddress = item.getDeliveryAddress() != null ? item.getDeliveryAddress().getFullFormattedAddress() : "Delivery Location, Udupi";
                holder.tvExpandedAddress.setText("📍 " + fullAddress);

                // Payment Status
                String payment = item.getPaymentStatus() != null ? item.getPaymentStatus().toUpperCase() : "PAID";
                holder.tvExpandedPayment.setText("💳 Payment: " + payment);
                if ("REFUNDED".equalsIgnoreCase(payment)) {
                    holder.tvExpandedPayment.setTextColor(Color.parseColor("#EF4444"));
                } else {
                    holder.tvExpandedPayment.setTextColor(androidx.core.content.ContextCompat.getColor(holder.itemView.getContext(), R.color.primary_green));
                }
            } else {
                holder.llExpandedOrderDetails.setVisibility(View.GONE);
                holder.ivExpandToggle.setRotation(0f);
                holder.tvItems.setMaxLines(1);
            }

            // Click on customer header, customer name, or chevron to toggle expand
            View.OnClickListener toggleExpand = v -> {
                int pos = holder.getAdapterPosition();
                if (pos != RecyclerView.NO_POSITION && pos < filteredOrders.size()) {
                    String oid = filteredOrders.get(pos).getOrderId();
                    if (oid != null) {
                        if (expandedOrderIds.contains(oid)) {
                            expandedOrderIds.remove(oid);
                        } else {
                            expandedOrderIds.add(oid);
                        }
                        notifyItemChanged(pos);
                    }
                }
            };
            holder.llCustomerHeader.setOnClickListener(toggleExpand);
            holder.tvName.setOnClickListener(toggleExpand);
            holder.ivExpandToggle.setOnClickListener(toggleExpand);

            holder.btnCardAction.setOnClickListener(v -> showOrderBottomSheet(item));
            holder.btnCardInvoice.setOnClickListener(v -> generateAndOpenTaxInvoice(item));
        }

        @Override
        public int getItemCount() {
            return filteredOrders.size();
        }

        class OrderViewHolder extends RecyclerView.ViewHolder {
            TextView tvId, tvName, tvItems, tvAmount, tvStatus, tvSlaAlert, tvDriverInfo, tvDeliveryOtpPill, tvOrderTimestamp;
            TextView tvExpandedAddress, tvExpandedPayment;
            View btnCardAction, btnCardInvoice, llCustomerHeader, llExpandedOrderDetails;
            android.widget.ImageView ivExpandToggle;
            android.widget.LinearLayout containerItemChips;

            public OrderViewHolder(@NonNull View itemView) {
                super(itemView);
                tvId = itemView.findViewById(R.id.tvId);
                tvName = itemView.findViewById(R.id.tvName);
                tvItems = itemView.findViewById(R.id.tvItems);
                tvAmount = itemView.findViewById(R.id.tvAmount);
                tvStatus = itemView.findViewById(R.id.tvStatus);
                tvSlaAlert = itemView.findViewById(R.id.tvSlaAlert);
                tvDriverInfo = itemView.findViewById(R.id.tvDriverInfo);
                tvDeliveryOtpPill = itemView.findViewById(R.id.tvDeliveryOtpPill);
                tvOrderTimestamp = itemView.findViewById(R.id.tvOrderTimestamp);
                btnCardAction = itemView.findViewById(R.id.btnCardAction);
                btnCardInvoice = itemView.findViewById(R.id.btnCardInvoice);
                llCustomerHeader = itemView.findViewById(R.id.llCustomerHeader);
                ivExpandToggle = itemView.findViewById(R.id.ivExpandToggle);
                llExpandedOrderDetails = itemView.findViewById(R.id.llExpandedOrderDetails);
                containerItemChips = itemView.findViewById(R.id.containerItemChips);
                tvExpandedAddress = itemView.findViewById(R.id.tvExpandedAddress);
                tvExpandedPayment = itemView.findViewById(R.id.tvExpandedPayment);
            }
        }
    }
}