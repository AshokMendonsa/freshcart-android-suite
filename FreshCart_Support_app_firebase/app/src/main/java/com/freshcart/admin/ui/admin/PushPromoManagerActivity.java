package com.freshcart.admin.ui.admin;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.freshcart.admin.R;
import com.freshcart.admin.data.PushPromo;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.firestore.SetOptions;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class PushPromoManagerActivity extends AppCompatActivity {

    private RecyclerView rvPushPromos;
    private ProgressBar progressBar;
    private TextView tvNoPromos;
    private PushPromoAdapter adapter;
    private FirebaseFirestore db;
    private final String COLLECTION_PROMOS = "promotions";
    private final String CONFIG_DOC = "app_config/promotions";

    private SwitchMaterial switchMasterPushPromo;
    private TextView tvMasterPromoStatus;
    private boolean isMasterUpdating = false;

    private ListenerRegistration configListener;
    private ListenerRegistration promosListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_push_promo_manager);

        ImageView btnBack = findViewById(R.id.btnBack);
        if (btnBack != null) {
            btnBack.setOnClickListener(v -> finish());
        }

        db = FirebaseFirestore.getInstance();

        switchMasterPushPromo = findViewById(R.id.switchMasterPushPromo);
        tvMasterPromoStatus = findViewById(R.id.tvMasterPromoStatus);
        rvPushPromos = findViewById(R.id.rvPushPromos);
        progressBar = findViewById(R.id.progressBar);
        tvNoPromos = findViewById(R.id.tvNoPromos);
        FloatingActionButton fabAddPromo = findViewById(R.id.fabAddPromo);

        setupMasterToggle();

        if (rvPushPromos != null) {
            rvPushPromos.setLayoutManager(new LinearLayoutManager(this));
            adapter = new PushPromoAdapter(new PushPromoAdapter.OnPromoClickListener() {
                @Override
                public void onEditClick(PushPromo promo) {
                    showPromoDialog(promo);
                }

                @Override
                public void onDeleteClick(PushPromo promo) {
                    deletePromo(promo);
                }

                @Override
                public void onToggleActive(PushPromo promo, boolean active) {
                    togglePromoActive(promo, active);
                }
            });
            rvPushPromos.setAdapter(adapter);
        }

        if (fabAddPromo != null) {
            fabAddPromo.setOnClickListener(v -> showPromoDialog(null));
        }

        loadPromos();
    }

    private void setupMasterToggle() {
        if (switchMasterPushPromo == null) return;

        configListener = db.document(CONFIG_DOC).addSnapshotListener((snapshot, error) -> {
            if (isFinishing() || isDestroyed()) return;
            if (error != null) return;
            if (snapshot != null && snapshot.exists()) {
                isMasterUpdating = true;
                Boolean enabled = snapshot.getBoolean("enabled");
                if (enabled == null) enabled = true;
                switchMasterPushPromo.setChecked(enabled);
                updateMasterStatusText(enabled);
                isMasterUpdating = false;
            }
        });

        switchMasterPushPromo.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isMasterUpdating || isFinishing() || isDestroyed()) return;
            updateMasterStatusText(isChecked);
            Map<String, Object> data = new HashMap<>();
            data.put("enabled", isChecked);
            data.put("lastUpdated", System.currentTimeMillis());
            db.document(CONFIG_DOC).set(data, SetOptions.merge())
                    .addOnSuccessListener(aVoid -> {
                        if (!isFinishing() && !isDestroyed()) {
                            Toast.makeText(this, isChecked ? "Push Promos ENABLED in Main App" : "Push Promos DISABLED in Main App", Toast.LENGTH_SHORT).show();
                        }
                    })
                    .addOnFailureListener(e -> {
                        if (!isFinishing() && !isDestroyed()) {
                            Toast.makeText(this, "Failed to update configuration: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                        }
                    });
        });
    }

    private void updateMasterStatusText(boolean enabled) {
        if (tvMasterPromoStatus != null) {
            tvMasterPromoStatus.setText(enabled ? "Promotions are active and visible in customer app" : "Promotions are HIDDEN across customer main app");
        }
    }

    private void togglePromoActive(PushPromo promo, boolean active) {
        if (promo == null || promo.getId() == null || promo.getId().isEmpty()) return;
        db.collection(COLLECTION_PROMOS).document(promo.getId())
                .update("active", active)
                .addOnSuccessListener(aVoid -> {
                    if (!isFinishing() && !isDestroyed()) {
                        Toast.makeText(this, active ? "Promo Activated" : "Promo Deactivated", Toast.LENGTH_SHORT).show();
                    }
                })
                .addOnFailureListener(e -> {
                    if (!isFinishing() && !isDestroyed()) {
                        Toast.makeText(this, "Failed to update status", Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void loadPromos() {
        if (progressBar != null) progressBar.setVisibility(View.VISIBLE);

        promosListener = db.collection(COLLECTION_PROMOS)
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .addSnapshotListener((value, error) -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (progressBar != null) progressBar.setVisibility(View.GONE);

                    if (error != null) {
                        // Fallback without orderBy in case of indexing errors
                        loadPromosWithoutOrder();
                        return;
                    }

                    if (value != null) {
                        List<PushPromo> list = new ArrayList<>();
                        for (QueryDocumentSnapshot doc : value) {
                            PushPromo p = parsePushPromoSafely(doc);
                            if (p != null) {
                                list.add(p);
                            }
                        }
                        if (adapter != null) adapter.submitList(list);
                        if (tvNoPromos != null) tvNoPromos.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
                    }
                });
    }

    private void loadPromosWithoutOrder() {
        db.collection(COLLECTION_PROMOS).get().addOnSuccessListener(value -> {
            if (isFinishing() || isDestroyed() || value == null) return;
            List<PushPromo> list = new ArrayList<>();
            for (QueryDocumentSnapshot doc : value) {
                PushPromo p = parsePushPromoSafely(doc);
                if (p != null) list.add(p);
            }
            // Sort in memory by timestamp descending
            list.sort((a, b) -> Long.compare(b.getTimestamp(), a.getTimestamp()));
            if (adapter != null) adapter.submitList(list);
            if (tvNoPromos != null) tvNoPromos.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
        }).addOnFailureListener(e -> {
            if (!isFinishing() && !isDestroyed()) {
                Toast.makeText(this, "Error loading promos: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private PushPromo parsePushPromoSafely(QueryDocumentSnapshot doc) {
        try {
            PushPromo p = new PushPromo();
            p.setId(doc.getId());
            p.setTitle(doc.getString("title") != null ? doc.getString("title") : "");
            p.setMessage(doc.getString("message") != null ? doc.getString("message") : "");
            p.setImageUrl(doc.getString("imageUrl") != null ? doc.getString("imageUrl") : "");
            
            if (doc.contains("active")) {
                Boolean act = doc.getBoolean("active");
                p.setActive(act != null ? act : true);
            } else {
                p.setActive(true);
            }

            if (doc.contains("timestamp")) {
                Object tsObj = doc.get("timestamp");
                if (tsObj instanceof Number) {
                    p.setTimestamp(((Number) tsObj).longValue());
                } else if (tsObj instanceof Timestamp) {
                    p.setTimestamp(((Timestamp) tsObj).toDate().getTime());
                } else {
                    p.setTimestamp(System.currentTimeMillis());
                }
            } else {
                p.setTimestamp(System.currentTimeMillis());
            }
            return p;
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    private void showPromoDialog(PushPromo existingPromo) {
        if (isFinishing() || isDestroyed()) return;

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_push_promo_editor, null);
        builder.setView(dialogView);
        AlertDialog dialog = builder.create();

        TextView tvDialogTitle = dialogView.findViewById(R.id.tvDialogTitle);
        TextInputEditText etTitle = dialogView.findViewById(R.id.etPromoTitle);
        TextInputEditText etMessage = dialogView.findViewById(R.id.etPromoMessage);
        TextInputEditText etImageUrl = dialogView.findViewById(R.id.etPromoImageUrl);
        SwitchMaterial switchDialogActive = dialogView.findViewById(R.id.switchDialogPromoActive);
        ImageView ivPromoImagePreview = dialogView.findViewById(R.id.ivPromoImagePreview);
        MaterialButton btnCancel = dialogView.findViewById(R.id.btnCancel);
        MaterialButton btnSave = dialogView.findViewById(R.id.btnSave);

        if (existingPromo != null) {
            if (tvDialogTitle != null) tvDialogTitle.setText("Edit Push Promo");
            if (etTitle != null) etTitle.setText(existingPromo.getTitle());
            if (etMessage != null) etMessage.setText(existingPromo.getMessage());
            if (etImageUrl != null) etImageUrl.setText(existingPromo.getImageUrl());
            if (switchDialogActive != null) {
                switchDialogActive.setChecked(existingPromo.isActive());
            }
            if (btnSave != null) btnSave.setText("Update");
            
            if (existingPromo.getImageUrl() != null && !existingPromo.getImageUrl().trim().isEmpty() && ivPromoImagePreview != null) {
                ivPromoImagePreview.setVisibility(View.VISIBLE);
                try {
                    Glide.with(this).load(existingPromo.getImageUrl().trim()).into(ivPromoImagePreview);
                } catch (Exception ignored) {}
            }
        }
        
        if (etImageUrl != null && ivPromoImagePreview != null) {
            etImageUrl.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    String url = s != null ? s.toString().trim() : "";
                    if (!url.isEmpty()) {
                        ivPromoImagePreview.setVisibility(View.VISIBLE);
                        try {
                            if (!isFinishing() && !isDestroyed()) {
                                Glide.with(PushPromoManagerActivity.this).load(url).into(ivPromoImagePreview);
                            }
                        } catch (Exception ignored) {}
                    } else {
                        ivPromoImagePreview.setVisibility(View.GONE);
                    }
                }

                @Override
                public void afterTextChanged(Editable s) {}
            });
        }

        if (btnCancel != null) {
            btnCancel.setOnClickListener(v -> dialog.dismiss());
        }
        
        if (btnSave != null) {
            btnSave.setOnClickListener(v -> {
                String title = etTitle != null && etTitle.getText() != null ? etTitle.getText().toString().trim() : "";
                String message = etMessage != null && etMessage.getText() != null ? etMessage.getText().toString().trim() : "";
                String imageUrl = etImageUrl != null && etImageUrl.getText() != null ? etImageUrl.getText().toString().trim() : "";
                boolean active = switchDialogActive == null || switchDialogActive.isChecked();

                if (title.isEmpty() || message.isEmpty()) {
                    Toast.makeText(this, "Title and Message are required", Toast.LENGTH_SHORT).show();
                    return;
                }

                savePromo(existingPromo, title, message, imageUrl, active);
                dialog.dismiss();
            });
        }

        dialog.show();
    }

    private void savePromo(PushPromo promo, String title, String message, String imageUrl, boolean active) {
        if (promo == null) {
            // Add new
            String id = db.collection(COLLECTION_PROMOS).document().getId();
            PushPromo newPromo = new PushPromo(id, title, message, imageUrl, System.currentTimeMillis(), active);
            db.collection(COLLECTION_PROMOS).document(id).set(newPromo)
                    .addOnSuccessListener(aVoid -> {
                        if (!isFinishing() && !isDestroyed()) {
                            Toast.makeText(this, "Promo Sent!", Toast.LENGTH_SHORT).show();
                        }
                    })
                    .addOnFailureListener(e -> {
                        if (!isFinishing() && !isDestroyed()) {
                            Toast.makeText(this, "Failed to send: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                        }
                    });
        } else {
            // Update
            promo.setTitle(title);
            promo.setMessage(message);
            promo.setImageUrl(imageUrl);
            promo.setActive(active);
            db.collection(COLLECTION_PROMOS).document(promo.getId()).set(promo)
                    .addOnSuccessListener(aVoid -> {
                        if (!isFinishing() && !isDestroyed()) {
                            Toast.makeText(this, "Promo Updated", Toast.LENGTH_SHORT).show();
                        }
                    })
                    .addOnFailureListener(e -> {
                        if (!isFinishing() && !isDestroyed()) {
                            Toast.makeText(this, "Failed to update: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                        }
                    });
        }
    }

    private void deletePromo(PushPromo promo) {
        if (promo == null || promo.getId() == null || promo.getId().isEmpty()) return;
        new AlertDialog.Builder(this)
                .setTitle("Delete Promo")
                .setMessage("Are you sure you want to delete this promotional notification?")
                .setPositiveButton("Delete", (dialog, which) -> {
                    db.collection(COLLECTION_PROMOS).document(promo.getId()).delete()
                            .addOnSuccessListener(aVoid -> {
                                if (!isFinishing() && !isDestroyed()) {
                                    Toast.makeText(this, "Deleted", Toast.LENGTH_SHORT).show();
                                }
                            });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (configListener != null) {
            configListener.remove();
            configListener = null;
        }
        if (promosListener != null) {
            promosListener.remove();
            promosListener = null;
        }
    }
}
