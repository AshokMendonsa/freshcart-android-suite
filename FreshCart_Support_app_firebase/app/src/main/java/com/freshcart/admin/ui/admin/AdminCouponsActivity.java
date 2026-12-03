package com.freshcart.admin.ui.admin;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.freshcart.admin.R;
import com.freshcart.admin.models.Coupon;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.firestore.SetOptions;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class AdminCouponsActivity extends AppCompatActivity {

    private RecyclerView rvCoupons;
    private ProgressBar progressBar;
    private LinearLayout layoutEmptyCoupons;
    private TextView tvCouponsCount;
    private FloatingActionButton fabAddCoupon;
    private MaterialButton btnCreateFirstCoupon;

    private AdminCouponAdapter adapter;
    private FirebaseFirestore db;
    private CollectionReference couponsRef;
    private ListenerRegistration couponsListener;

    private final List<Coupon> couponList = new ArrayList<>();

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_coupons);

        db = FirebaseFirestore.getInstance();
        couponsRef = db.collection("coupons");

        initializeViews();
        setupRecyclerView();
        listenToCoupons();
    }

    private void initializeViews() {
        ImageView btnBack = findViewById(R.id.btnBack);
        if (btnBack != null) {
            btnBack.setOnClickListener(v -> finish());
        }

        rvCoupons = findViewById(R.id.rvCoupons);
        progressBar = findViewById(R.id.progressBar);
        layoutEmptyCoupons = findViewById(R.id.layoutEmptyCoupons);
        tvCouponsCount = findViewById(R.id.tvCouponsCount);
        fabAddCoupon = findViewById(R.id.fabAddCoupon);
        btnCreateFirstCoupon = findViewById(R.id.btnCreateFirstCoupon);

        View.OnClickListener addListener = v -> showCouponDialog(null);
        if (fabAddCoupon != null) fabAddCoupon.setOnClickListener(addListener);
        if (btnCreateFirstCoupon != null) btnCreateFirstCoupon.setOnClickListener(addListener);
    }

    private void setupRecyclerView() {
        rvCoupons.setLayoutManager(new LinearLayoutManager(this));
        adapter = new AdminCouponAdapter(new AdminCouponAdapter.OnCouponClickListener() {
            @Override
            public void onEdit(Coupon coupon) {
                showCouponDialog(coupon);
            }

            @Override
            public void onDelete(Coupon coupon) {
                confirmDeleteCoupon(coupon);
            }

            @Override
            public void onToggleActive(Coupon coupon, boolean isActive) {
                toggleCouponActive(coupon, isActive);
            }
        });
        rvCoupons.setAdapter(adapter);
    }

    private void listenToCoupons() {
        if (progressBar != null) progressBar.setVisibility(View.VISIBLE);

        // Listen to entire collection without query filtering so no items get omitted
        couponsListener = couponsRef.addSnapshotListener((snapshots, e) -> {
            if (progressBar != null) progressBar.setVisibility(View.GONE);

            if (e != null) {
                Toast.makeText(AdminCouponsActivity.this, "Error loading coupons: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                return;
            }

            couponList.clear();
            if (snapshots != null && !snapshots.isEmpty()) {
                for (QueryDocumentSnapshot doc : snapshots) {
                    try {
                        Coupon coupon = doc.toObject(Coupon.class);
                        if (coupon == null) coupon = new Coupon();
                        coupon.setId(doc.getId());
                        if (coupon.getCode() == null || coupon.getCode().isEmpty()) {
                            coupon.setCode(doc.getId());
                        }
                        if (doc.contains("active")) {
                            Boolean act = doc.getBoolean("active");
                            if (act != null) coupon.setActive(act);
                        }
                        if (doc.contains("createdAt")) {
                            Long ca = doc.getLong("createdAt");
                            if (ca != null) coupon.setCreatedAt(ca);
                        }
                        couponList.add(coupon);
                    } catch (Exception ex) {
                        Coupon coupon = new Coupon();
                        coupon.setId(doc.getId());
                        coupon.setCode(doc.getString("code") != null ? doc.getString("code") : doc.getId());
                        coupon.setDescription(doc.getString("description") != null ? doc.getString("description") : "");
                        coupon.setDiscountType(doc.getString("discountType") != null ? doc.getString("discountType") : "PERCENTAGE");
                        Double val = doc.getDouble("discountValue");
                        if (val != null) coupon.setDiscountValue(val);
                        Double min = doc.getDouble("minOrderValue");
                        if (min != null) coupon.setMinOrderValue(min);
                        Double max = doc.getDouble("maxDiscountAmount");
                        if (max != null) coupon.setMaxDiscountAmount(max);
                        Boolean act = doc.getBoolean("active");
                        coupon.setActive(act != null ? act : true);
                        Long created = doc.getLong("createdAt");
                        if (created != null) coupon.setCreatedAt(created);
                        couponList.add(coupon);
                    }
                }
            }

            // Sort descending by creation date in memory
            Collections.sort(couponList, (c1, c2) -> Long.compare(c2.getCreatedAt(), c1.getCreatedAt()));

            if (couponList.isEmpty()) {
                seedDefaultStarterCoupons();
            } else {
                updateUI();
            }
        });
    }

    private void updateUI() {
        adapter.setCoupons(couponList);
        if (couponList.isEmpty()) {
            layoutEmptyCoupons.setVisibility(View.VISIBLE);
            rvCoupons.setVisibility(View.GONE);
            tvCouponsCount.setText("0 Coupons configured");
        } else {
            layoutEmptyCoupons.setVisibility(View.GONE);
            rvCoupons.setVisibility(View.VISIBLE);
            long activeCount = 0;
            for (Coupon c : couponList) {
                if (c.isActive()) activeCount++;
            }
            tvCouponsCount.setText(couponList.size() + " Coupons (" + activeCount + " Active)");
        }
    }

    /**
     * Seeds initial default coupons if the collection is empty.
     */
    private void seedDefaultStarterCoupons() {
        long now = System.currentTimeMillis();
        Coupon c1 = new Coupon("FRESH20", "FRESH20", "20% off on your entire grocery basket!", "PERCENTAGE", 20.0, 0.0, 100.0, true);
        c1.setCreatedAt(now);
        Coupon c2 = new Coupon("WELCOME10", "WELCOME10", "10% welcome discount on any order!", "PERCENTAGE", 10.0, 0.0, 50.0, true);
        c2.setCreatedAt(now - 1000);
        Coupon c3 = new Coupon("SAVE50", "SAVE50", "15% discount for smart shoppers!", "PERCENTAGE", 15.0, 0.0, 75.0, true);
        c3.setCreatedAt(now - 2000);
        Coupon c4 = new Coupon("WELCOME50", "WELCOME50", "Flat ₹50 OFF on orders above ₹500", "FLAT", 50.0, 500.0, 0.0, true);
        c4.setCreatedAt(now - 3000);

        couponsRef.document("FRESH20").set(c1, SetOptions.merge());
        couponsRef.document("WELCOME10").set(c2, SetOptions.merge());
        couponsRef.document("SAVE50").set(c3, SetOptions.merge());
        couponsRef.document("WELCOME50").set(c4, SetOptions.merge());
    }

    private void toggleCouponActive(Coupon coupon, boolean isActive) {
        if (coupon.getId() == null) return;
        coupon.setActive(isActive);
        couponsRef.document(coupon.getId())
                .update("active", isActive)
                .addOnSuccessListener(aVoid -> {
                    String status = isActive ? "enabled" : "disabled";
                    Toast.makeText(AdminCouponsActivity.this, "Coupon '" + coupon.getCode() + "' " + status, Toast.LENGTH_SHORT).show();
                    updateUI();
                })
                .addOnFailureListener(err -> {
                    // Fallback to set with merge if document field didn't exist
                    Map<String, Object> updateMap = new HashMap<>();
                    updateMap.put("active", isActive);
                    couponsRef.document(coupon.getId()).set(updateMap, SetOptions.merge())
                            .addOnSuccessListener(aVoid -> {
                                String status = isActive ? "enabled" : "disabled";
                                Toast.makeText(AdminCouponsActivity.this, "Coupon '" + coupon.getCode() + "' " + status, Toast.LENGTH_SHORT).show();
                                updateUI();
                            })
                            .addOnFailureListener(e2 -> Toast.makeText(AdminCouponsActivity.this, "Failed: " + e2.getMessage(), Toast.LENGTH_SHORT).show());
                });
    }

    private void confirmDeleteCoupon(Coupon coupon) {
        new AlertDialog.Builder(this)
                .setTitle("Delete Coupon")
                .setMessage("Are you sure you want to permanently delete coupon code '" + coupon.getCode() + "'?")
                .setPositiveButton("Delete", (dialog, which) -> {
                    if (coupon.getId() != null) {
                        couponsRef.document(coupon.getId()).delete()
                                .addOnSuccessListener(aVoid -> Toast.makeText(AdminCouponsActivity.this, "Coupon deleted", Toast.LENGTH_SHORT).show())
                                .addOnFailureListener(err -> Toast.makeText(AdminCouponsActivity.this, "Delete failed: " + err.getMessage(), Toast.LENGTH_SHORT).show());
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showCouponDialog(@Nullable Coupon existingCoupon) {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_coupon_editor, null);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(dialogView)
                .setCancelable(true)
                .create();

        TextView tvDialogTitle = dialogView.findViewById(R.id.tvDialogTitle);
        TextInputEditText etCouponCode = dialogView.findViewById(R.id.etCouponCode);
        RadioGroup rgDiscountType = dialogView.findViewById(R.id.rgDiscountType);
        RadioButton rbPercentage = dialogView.findViewById(R.id.rbPercentage);
        RadioButton rbFlat = dialogView.findViewById(R.id.rbFlat);
        TextInputEditText etDiscountValue = dialogView.findViewById(R.id.etDiscountValue);
        TextInputEditText etMinOrderValue = dialogView.findViewById(R.id.etMinOrderValue);
        TextInputEditText etMaxDiscountCap = dialogView.findViewById(R.id.etMaxDiscountCap);
        TextInputEditText etDescription = dialogView.findViewById(R.id.etDescription);
        SwitchMaterial switchDialogActive = dialogView.findViewById(R.id.switchDialogActive);
        MaterialButton btnDialogCancel = dialogView.findViewById(R.id.btnDialogCancel);
        MaterialButton btnDialogSave = dialogView.findViewById(R.id.btnDialogSave);

        boolean isEdit = existingCoupon != null;
        if (isEdit) {
            tvDialogTitle.setText("Edit Coupon");
            etCouponCode.setText(existingCoupon.getCode());
            etCouponCode.setEnabled(false); // Code cannot be renamed once created
            if ("FLAT".equalsIgnoreCase(existingCoupon.getDiscountType())) {
                rbFlat.setChecked(true);
            } else {
                rbPercentage.setChecked(true);
            }
            etDiscountValue.setText(String.valueOf(existingCoupon.getDiscountValue()));
            etMinOrderValue.setText(String.valueOf(existingCoupon.getMinOrderValue()));
            etMaxDiscountCap.setText(String.valueOf(existingCoupon.getMaxDiscountAmount()));
            etDescription.setText(existingCoupon.getDescription());
            switchDialogActive.setChecked(existingCoupon.isActive());
        }

        btnDialogCancel.setOnClickListener(v -> dialog.dismiss());

        btnDialogSave.setOnClickListener(v -> {
            String code = etCouponCode.getText() != null ? etCouponCode.getText().toString().trim().toUpperCase() : "";
            if (TextUtils.isEmpty(code)) {
                etCouponCode.setError("Coupon code is required");
                return;
            }

            String discountValStr = etDiscountValue.getText() != null ? etDiscountValue.getText().toString().trim() : "";
            double discountVal = 0.0;
            try {
                discountVal = Double.parseDouble(discountValStr);
            } catch (Exception ignored) {}

            if (discountVal <= 0) {
                etDiscountValue.setError("Enter a valid discount value greater than 0");
                return;
            }

            String discountType = rbFlat.isChecked() ? "FLAT" : "PERCENTAGE";

            double minOrder = 0.0;
            try {
                if (etMinOrderValue.getText() != null && !TextUtils.isEmpty(etMinOrderValue.getText().toString().trim())) {
                    minOrder = Double.parseDouble(etMinOrderValue.getText().toString().trim());
                }
            } catch (Exception ignored) {}

            double maxCap = 0.0;
            try {
                if (etMaxDiscountCap.getText() != null && !TextUtils.isEmpty(etMaxDiscountCap.getText().toString().trim())) {
                    maxCap = Double.parseDouble(etMaxDiscountCap.getText().toString().trim());
                }
            } catch (Exception ignored) {}

            String desc = etDescription.getText() != null ? etDescription.getText().toString().trim() : "";
            boolean active = switchDialogActive.isChecked();

            Map<String, Object> data = new HashMap<>();
            data.put("code", code);
            data.put("discountType", discountType);
            data.put("discountValue", discountVal);
            data.put("minOrderValue", minOrder);
            data.put("maxDiscountAmount", maxCap);
            data.put("description", desc);
            data.put("active", active);
            if (isEdit && existingCoupon != null && existingCoupon.getCreatedAt() > 0) {
                data.put("createdAt", existingCoupon.getCreatedAt());
            } else {
                data.put("createdAt", System.currentTimeMillis());
            }

            String docId = (isEdit && existingCoupon != null && !TextUtils.isEmpty(existingCoupon.getId()))
                    ? existingCoupon.getId() : code;

            couponsRef.document(docId).set(data, SetOptions.merge())
                    .addOnSuccessListener(aVoid -> {
                        Toast.makeText(AdminCouponsActivity.this, "Coupon saved successfully!", Toast.LENGTH_SHORT).show();
                        dialog.dismiss();
                    })
                    .addOnFailureListener(err -> {
                        Toast.makeText(AdminCouponsActivity.this, "Error saving coupon: " + err.getMessage(), Toast.LENGTH_SHORT).show();
                    });
        });

        dialog.show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (couponsListener != null) {
            couponsListener.remove();
        }
    }
}
