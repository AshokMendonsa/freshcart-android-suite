package com.freshcart.admin.ui.admin;

import android.content.Intent;
import android.os.Bundle;
import androidx.core.content.ContextCompat;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.Toast;
import android.text.InputType;
import android.text.TextUtils;
import android.content.DialogInterface;
import android.app.AlertDialog;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.freshcart.admin.R;
import com.freshcart.admin.data.FirebaseOperations;
import com.freshcart.admin.data.Order;
import com.freshcart.admin.databinding.FragmentSuperadminDashboardBinding;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.firestore.WriteBatch;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import com.freshcart.admin.ui.admin.AllOrdersActivity;
import com.freshcart.admin.ui.common.DashboardActivity;
import com.freshcart.admin.ui.common.SupportTicketActivity;
import com.freshcart.admin.ui.admin.AllUsersActivity;

public class SuperadminDashboardFragment extends Fragment {

    private FragmentSuperadminDashboardBinding binding;
    private FirebaseFirestore db;
    private CollectionReference usersRef;
    private CollectionReference ordersRef;
    private CollectionReference inventoryRef;

    // Removed persistent listeners for memory optimization

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentSuperadminDashboardBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        db = FirebaseFirestore.getInstance();
        usersRef = db.collection("users");
        ordersRef = db.collection("orders");
        inventoryRef = db.collection("inventory");

        // Quick Actions - Navigations
        binding.actionSupportTickets.getRoot().setOnClickListener(v -> {
            startActivity(new Intent(getContext(), SupportTicketActivity.class));
        });

        binding.actionCustomerReviews.getRoot().setOnClickListener(v -> {
            startActivity(new Intent(getContext(), AdminReviewsActivity.class));
        });

        binding.actionVisualData.getRoot().setOnClickListener(v -> {
            VisualDataAdminFragment fragment = new VisualDataAdminFragment();
            getParentFragmentManager().beginTransaction()
                    .setCustomAnimations(R.anim.fade_in, R.anim.fade_out, R.anim.slide_in_right, R.anim.slide_out_left)
                    .replace(R.id.container_dashboard, fragment)
                    .addToBackStack(null)
                    .commit();
        });

        binding.actionManageCarousel.getRoot().setOnClickListener(v -> {
            startActivity(new Intent(getContext(), AdminCarouselManagerActivity.class));
        });

        binding.actionFlashSale.getRoot().setOnClickListener(v -> {
            startActivity(new Intent(getContext(), FlashSaleManagerActivity.class));
        });

        binding.actionVipPayments.getRoot().setOnClickListener(v -> {
            startActivity(new Intent(getContext(), VIPPaymentHistoryActivity.class));
        });

        binding.actionPushPromo.getRoot().setOnClickListener(v -> {
            startActivity(new Intent(getContext(), PushPromoManagerActivity.class));
        });

        binding.actionManageCoupons.getRoot().setOnClickListener(v -> {
            startActivity(new Intent(getContext(), AdminCouponsActivity.class));
        });

        binding.actionChangelog.getRoot().setOnClickListener(v -> {
            startActivity(new Intent(getContext(), AdminChangelogManagerActivity.class));
        });

        binding.actionAllProducts.getRoot().setOnClickListener(v -> {
            com.freshcart.admin.ui.vendor.KotlinInventoryManagerFragment fragment = new com.freshcart.admin.ui.vendor.KotlinInventoryManagerFragment();
            Bundle args = new Bundle();
            args.putBoolean("isAdmin", true);
            fragment.setArguments(args);
            getParentFragmentManager().beginTransaction()
                    .setCustomAnimations(R.anim.fade_in, R.anim.fade_out, R.anim.slide_in_right, R.anim.slide_out_left)
                    .replace(R.id.container_dashboard, fragment)
                    .addToBackStack(null)
                    .commit();
        });

        // Stat cards - clickable navigation
        binding.cardStatUsers.setOnClickListener(v -> {
            startActivity(new Intent(getContext(), AllUsersActivity.class));
        });

        binding.cardStatRevenue.setOnClickListener(v -> {
            startActivity(new Intent(getContext(), RevenueTransactionsActivity.class));
        });

        // Orders stat card → Orders Tab (Active Queue)
        binding.cardStatOrders.setOnClickListener(v -> {
            if (getActivity() instanceof DashboardActivity) {
                DashboardActivity activity = (DashboardActivity) getActivity();
                Bundle args = new Bundle();
                args.putString("target_subtab", "active");
                activity.loadOrdersFragmentWithArgs(args);
            }
        });

        // Delivered stat card → Orders Tab (Order History -> Delivered)
        binding.cardStatDelivered.setOnClickListener(v -> {
            if (getActivity() instanceof DashboardActivity) {
                DashboardActivity activity = (DashboardActivity) getActivity();
                Bundle args = new Bundle();
                args.putString("target_subtab", "history");
                args.putString("filter_status", "delivered");
                activity.loadOrdersFragmentWithArgs(args);
            }
        });

        // Setup labels and icons for quick actions
        setupQuickActionLabels(binding.actionAllProducts.getRoot(), R.drawable.ic_box_minimal, "All Products", android.graphics.Color.parseColor("#10B981"));
        setupQuickActionLabels(binding.actionSupportTickets.getRoot(), R.drawable.ic_support_minimal, "Support Tickets", android.graphics.Color.parseColor("#F59E0B"));
        setupQuickActionLabels(binding.actionCustomerReviews.getRoot(), R.drawable.ic_users, "Reviews", android.graphics.Color.parseColor("#EC4899"));
        setupQuickActionLabels(binding.actionVisualData.getRoot(), R.drawable.ic_bar_chart, "Visual Data", android.graphics.Color.parseColor("#06B6D4"));
        setupQuickActionLabels(binding.actionFlashSale.getRoot(), R.drawable.ic_bolt, "Flash Sale", android.graphics.Color.parseColor("#EF4444"));
        setupQuickActionLabels(binding.actionManageCarousel.getRoot(), R.drawable.ic_layers, "Carousel", android.graphics.Color.parseColor("#10B981"));
        setupQuickActionLabels(binding.actionVipPayments.getRoot(), R.drawable.ic_card_minimal, "VIP Payments", android.graphics.Color.parseColor("#F59E0B"));
        setupQuickActionLabels(binding.actionPushPromo.getRoot(), R.drawable.ic_chat_minimal, "Push Promo", android.graphics.Color.parseColor("#8B5CF6"));
        setupQuickActionLabels(binding.actionManageCoupons.getRoot(), R.drawable.ic_coupon_tag, "Coupons", android.graphics.Color.parseColor("#EC4899"));
        setupQuickActionLabels(binding.actionChangelog.getRoot(), R.drawable.ic_changelog, "Changelog", android.graphics.Color.parseColor("#3B82F6"));

        // Pull to refresh
        binding.swipeRefresh.setOnRefreshListener(this::fetchDashboardStats);

        setupEmergencyStoreToggle();
        setupMaintenanceModeToggle();

        fetchDashboardStats();
    }


    private void setupQuickActionLabels(View actionView, int iconResId, String title, int tintColor) {
        android.widget.ImageView icon = actionView.findViewById(R.id.ivActionIcon);
        android.widget.TextView tvTitle = actionView.findViewById(R.id.tvActionTitle);
        if (icon != null) {
            icon.setImageResource(iconResId);
            icon.setColorFilter(tintColor);
        }
        if (tvTitle != null) tvTitle.setText(title);
    }

    /**
     * Fetches dashboard stat counters.
     * Uses AggregateQuery for users to save memory/bandwidth.
     * Fetches orders once per refresh rather than keeping a heavy persistent listener in memory.
     */
    private void fetchDashboardStats() {
        binding.swipeRefresh.setRefreshing(true);

        // Optimized Live user count using Aggregate Query
        usersRef.count().get(com.google.firebase.firestore.AggregateSource.SERVER).addOnCompleteListener(task -> {
            if (binding == null) return;
            if (task.isSuccessful() && task.getResult() != null) {
                binding.tvActiveUsers.setText(String.valueOf(task.getResult().getCount()));
            }
        });

        // Orders stats & revenue - One time fetch to prevent memory leaks from persistent listeners
        ordersRef.limit(50).get().addOnCompleteListener(task -> {
            if (binding == null) return;
            if (task.isSuccessful() && task.getResult() != null) {
                double totalRevenue = 0;
                int activeOrdersCount = 0;
                int deliveredOrdersCount = 0;

                for (QueryDocumentSnapshot doc : task.getResult()) {
                    Order order = doc.toObject(Order.class);
                    String status = order.getStatus();

                    if ("delivered".equalsIgnoreCase(status)) {
                        totalRevenue += order.getTotalPrice();
                        deliveredOrdersCount++;
                    } else if (status != null && !status.isEmpty() && !"cancelled".equalsIgnoreCase(status)) {
                        activeOrdersCount++;
                    }
                }
                binding.tvRevenue.setText(com.freshcart.admin.utils.CurrencyUtils.formatRupee(totalRevenue));
                binding.tvActiveOrders.setText(String.valueOf(activeOrdersCount));
                binding.tvDeliveredOrders.setText(String.valueOf(deliveredOrdersCount));
            }
            binding.swipeRefresh.setRefreshing(false);
        });
    }

    private void checkLoadingState() {
        if (binding != null) binding.swipeRefresh.setRefreshing(false);
    }

    private void setupEmergencyStoreToggle() {
        db.collection("system").document("status").get()
            .addOnSuccessListener(doc -> {
                if (binding == null) return;
                if (doc.exists() && doc.getBoolean("storeActive") != null) {
                    boolean isActive = doc.getBoolean("storeActive");
                    binding.switchStoreEmergency.setOnCheckedChangeListener(null);
                    binding.switchStoreEmergency.setChecked(isActive);
                    updateSystemStatusUi(isActive);
                }
                setupSwitchListener();
            })
            .addOnFailureListener(e -> setupSwitchListener());
    }

    private void setupSwitchListener() {
        if (binding == null) return;
        binding.switchStoreEmergency.setOnCheckedChangeListener((buttonView, isChecked) -> {
            updateSystemStatusUi(isChecked);
            java.util.Map<String, Object> data = new java.util.HashMap<>();
            data.put("storeActive", isChecked);
            db.collection("system").document("status")
                .set(data, com.google.firebase.firestore.SetOptions.merge())
                .addOnFailureListener(e -> {
                    if (binding == null) return;
                    Toast.makeText(getContext(), "Failed to update store status", Toast.LENGTH_SHORT).show();
                    binding.switchStoreEmergency.setOnCheckedChangeListener(null);
                    binding.switchStoreEmergency.setChecked(!isChecked);
                    updateSystemStatusUi(!isChecked);
                    setupSwitchListener();
                });
        });
    }

    private void updateSystemStatusUi(boolean isActive) {
        if (binding == null) return;
        binding.tvSystemHealth.setText(isActive ? "ONLINE & ACTIVE" : "OFFLINE / EMERGENCY STOP");
        binding.tvSystemHealth.setTextColor(isActive ? ContextCompat.getColor(requireContext(), R.color.primary_green) : ContextCompat.getColor(requireContext(), R.color.error_red));
    }

    private boolean isUpdatingTime = false;

    private void setupMaintenanceModeToggle() {
        if (binding == null) return;
        
        // Sync logic for Days/Hours
        binding.etMaintenanceDays.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (isUpdatingTime) return;
                isUpdatingTime = true;
                try {
                    double days = s.length() > 0 ? Double.parseDouble(s.toString()) : 0;
                    binding.etMaintenanceHours.setText(String.valueOf(days * 24));
                } catch (NumberFormatException ignored) {}
                isUpdatingTime = false;
            }
        });

        binding.etMaintenanceHours.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (isUpdatingTime) return;
                isUpdatingTime = true;
                try {
                    double hours = s.length() > 0 ? Double.parseDouble(s.toString()) : 0;
                    binding.etMaintenanceDays.setText(String.valueOf(hours / 24.0));
                } catch (NumberFormatException ignored) {}
                isUpdatingTime = false;
            }
        });

        db.collection("config").document("app_settings").get()
            .addOnSuccessListener(documentSnapshot -> {
                if (binding == null) return;
                Boolean isMaintenance = documentSnapshot.getBoolean("maintenanceMode");
                binding.switchMaintenanceMode.setOnCheckedChangeListener(null);
                binding.switchMaintenanceMode.setChecked(isMaintenance != null && isMaintenance);
                setupMaintenanceSwitchListener();
            })
            .addOnFailureListener(e -> setupMaintenanceSwitchListener());
    }

    private void setupMaintenanceSwitchListener() {
        if (binding == null) return;
        binding.switchMaintenanceMode.setOnCheckedChangeListener((buttonView, isChecked) -> {
            java.util.Map<String, Object> updates = new java.util.HashMap<>();
            updates.put("maintenanceMode", isChecked);
            
            if (isChecked) {
                double hours = 0;
                try {
                    String hStr = binding.etMaintenanceHours.getText().toString();
                    if (!hStr.isEmpty()) {
                        hours = Double.parseDouble(hStr);
                    }
                } catch (Exception ignored) {}
                long endTime = System.currentTimeMillis() + (long) (hours * 3600000L);
                updates.put("maintenanceEndTime", endTime);
            }

            db.collection("config").document("app_settings")
                .set(updates, com.google.firebase.firestore.SetOptions.merge())
                .addOnSuccessListener(aVoid -> {
                    if (binding == null) return;
                    Toast.makeText(getContext(), isChecked ? "Maintenance Mode ON" : "Maintenance Mode OFF", Toast.LENGTH_SHORT).show();
                })
                .addOnFailureListener(e -> {
                    if (binding == null) return;
                    Toast.makeText(getContext(), "Failed to update maintenance mode", Toast.LENGTH_SHORT).show();
                    binding.switchMaintenanceMode.setOnCheckedChangeListener(null);
                    binding.switchMaintenanceMode.setChecked(!isChecked);
                    setupMaintenanceSwitchListener();
                });
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
