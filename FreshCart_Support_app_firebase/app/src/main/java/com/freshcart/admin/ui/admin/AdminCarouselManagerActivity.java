package com.freshcart.admin.ui.admin;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;
import com.bumptech.glide.Glide;
import com.freshcart.admin.ui.utils.LinkResolver;
import android.text.TextWatcher;
import android.text.Editable;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.ImageButton;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.freshcart.admin.R;
import com.freshcart.admin.data.CarouselRepository;
import com.freshcart.admin.models.CarouselItem;
import com.freshcart.admin.ui.admin.adapters.AdminCarouselAdapter;
import com.freshcart.admin.ui.utils.ThemeUtils;
import com.google.android.material.floatingactionbutton.FloatingActionButton;

import java.util.ArrayList;
import java.util.List;
import com.google.firebase.firestore.FirebaseFirestore;

public class AdminCarouselManagerActivity extends AppCompatActivity {

    private RecyclerView recyclerView;
    private AdminCarouselAdapter adapter;
    private List<CarouselItem> carouselList;
    private SwipeRefreshLayout swipeRefresh;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_carousel_manager);
        
        ThemeUtils.applyThemeToView(findViewById(android.R.id.content), this);

        recyclerView = findViewById(R.id.rvCarouselItems);
        swipeRefresh = findViewById(R.id.swipeRefresh);
        FloatingActionButton fabAdd = findViewById(R.id.fabAddCarousel);
        
        
        ImageButton btnSettings = findViewById(R.id.btnSettings);
        if (btnSettings != null) {
            btnSettings.setOnClickListener(v -> showSettingsDialog());
        }
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());


        carouselList = new ArrayList<>();
        adapter = new AdminCarouselAdapter(this, carouselList, new AdminCarouselAdapter.OnItemClickListener() {
            @Override
            public void onEdit(CarouselItem item) {
                showEditDialog(item);
            }

            @Override
            public void onDelete(CarouselItem item) {
                new AlertDialog.Builder(AdminCarouselManagerActivity.this)
                        .setTitle("Delete Banner")
                        .setMessage("Are you sure you want to delete this banner?")
                        .setPositiveButton("Delete", (d, w) -> {
                            CarouselRepository.deleteCarouselItem(item.getId(),
                                    () -> {
                                        Toast.makeText(AdminCarouselManagerActivity.this, "Deleted", Toast.LENGTH_SHORT).show();
                                        loadCarousels();
                                    },
                                    () -> Toast.makeText(AdminCarouselManagerActivity.this, "Failed to delete", Toast.LENGTH_SHORT).show());
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
            }
        });

        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        recyclerView.setAdapter(adapter);

        swipeRefresh.setOnRefreshListener(this::loadCarousels);
        fabAdd.setOnClickListener(v -> showEditDialog(null));

        loadCarousels();
    }

    private void loadCarousels() {
        swipeRefresh.setRefreshing(true);
        CarouselRepository.fetchCarouselItems(items -> {
            swipeRefresh.setRefreshing(false);
            carouselList.clear();
            if (items != null) {
                carouselList.addAll(items);
            }
            adapter.notifyDataSetChanged();
        });
    }

    
    private void showSettingsDialog() {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_edit_carousel, null);
        view.findViewById(R.id.etImageUrl).setVisibility(View.GONE);
        view.findViewById(R.id.etCategory).setVisibility(View.GONE);
        TextView tvTitle = view.findViewById(R.id.tvTitleLabel);
        if (tvTitle != null) tvTitle.setText("Cycle Speed (Seconds)");
        
        EditText etSpeed = view.findViewById(R.id.etTitle);
        etSpeed.setHint("e.g. 3");
        etSpeed.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        
        FirebaseFirestore.getInstance().collection("carousel_settings").document("config")
                .get().addOnSuccessListener(doc -> {
                    if (doc.exists() && doc.contains("interval_ms")) {
                        long ms = doc.getLong("interval_ms");
                        etSpeed.setText(String.valueOf(ms / 1000));
                    }
                });

        new AlertDialog.Builder(this)
                .setTitle("Carousel Settings")
                .setView(view)
                .setPositiveButton("Save", (d, w) -> {
                    String val = etSpeed.getText().toString();
                    if (!val.isEmpty()) {
                        long ms = Long.parseLong(val) * 1000;
                        java.util.Map<String, Object> data = new java.util.HashMap<>();
                        data.put("interval_ms", ms);
                        FirebaseFirestore.getInstance().collection("carousel_settings").document("config")
                                .set(data)
                                .addOnSuccessListener(aVoid -> Toast.makeText(this, "Saved speed", Toast.LENGTH_SHORT).show());
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showEditDialog(CarouselItem itemToEdit) {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_edit_carousel, null);
        EditText etTitle = view.findViewById(R.id.etTitle);
        EditText etImageUrl = view.findViewById(R.id.etImageUrl);
        EditText etCategory = view.findViewById(R.id.etCategory);

        ImageView ivPreview = view.findViewById(R.id.ivPreview);
        etImageUrl.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                String url = s.toString().trim();
                if (!url.isEmpty()) {
                    ivPreview.setVisibility(View.VISIBLE);
                    LinkResolver.resolveIfNecessary(url, resolvedUrl -> {
                        if (!url.equals(resolvedUrl) && s.toString().trim().equals(url)) {
                            // Update the EditText with the resolved URL to save it
                            etImageUrl.setText(resolvedUrl);
                        }
                        try {
                            Glide.with(AdminCarouselManagerActivity.this).load(resolvedUrl).into(ivPreview);
                        } catch(Exception e) {}
                    });
                } else {
                    ivPreview.setVisibility(View.GONE);
                }
            }
        });

        if (itemToEdit != null) {
            etTitle.setText(itemToEdit.getTitle());
            etImageUrl.setText(itemToEdit.getImageUrl());
            etCategory.setText(itemToEdit.getCategory());
        }

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(itemToEdit == null ? "Add Banner" : "Edit Banner")
                .setView(view)
                .setPositiveButton("Save", null)
                .setNegativeButton("Cancel", null)
                .create();

        dialog.show();

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String title = etTitle.getText().toString().trim();
            String imageUrl = etImageUrl.getText().toString().trim();
            String category = etCategory.getText().toString().trim();

            if (imageUrl.isEmpty()) {
                Toast.makeText(this, "Image URL is required", Toast.LENGTH_SHORT).show();
                return;
            }

            CarouselItem item = itemToEdit != null ? itemToEdit : new CarouselItem();
            item.setTitle(title);
            item.setImageUrl(imageUrl);
            item.setCategory(category);

            CarouselRepository.saveCarouselItem(item,
                    () -> {
                        Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show();
                        dialog.dismiss();
                        loadCarousels();
                    },
                    () -> Toast.makeText(this, "Failed to save", Toast.LENGTH_SHORT).show());
        });
    }
}
