package com.freshcart.admin.ui.admin;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.freshcart.admin.R;
import com.freshcart.admin.data.Inventory;
import com.freshcart.admin.ui.utils.ImageUtils;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class FlashSaleManagerActivity extends AppCompatActivity {

    private SwitchMaterial switchVisibility;
    private MaterialCardView btnPickTime;
    private TextView tvSelectedTime;
    private EditText etSaleTitle;
    private EditText etSaleSubtitle;
    private EditText etBannerUrl;
    private EditText etDiscountPercentage;
    private AutoCompleteTextView spinBannerColor;
    private AutoCompleteTextView spinRedirectPage;
    private MaterialButton btnSave;
    private ImageView btnBack;

    // Live Preview elements
    private MaterialCardView cardImagePreview;
    private ImageView ivUrlPreview;
    private TextView tvPreviewTitle;
    private TextView tvPreviewSubtitle;
    private TextView tvPreviewStatus;

    // Flash Sale Products Section
    private TextView tvProductsSectionTitle;
    private MaterialButton btnAddProducts;
    private MaterialCardView cardEmptyProducts;
    private RecyclerView rvSelectedProducts;

    private final List<Inventory> allAvailableProducts = new ArrayList<>();
    private final List<String> selectedProductIds = new ArrayList<>();
    private final List<Inventory> selectedProducts = new ArrayList<>();
    private SelectedProductsAdapter selectedAdapter;

    private long selectedTimeMillis = 0;
    private FirebaseFirestore db;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_flash_sale_manager);

        db = FirebaseFirestore.getInstance();

        switchVisibility = findViewById(R.id.switchVisibility);
        btnPickTime = findViewById(R.id.btnPickTime);
        tvSelectedTime = findViewById(R.id.tvSelectedTime);
        etSaleTitle = findViewById(R.id.etSaleTitle);
        etSaleSubtitle = findViewById(R.id.etSaleSubtitle);
        etBannerUrl = findViewById(R.id.etBannerUrl);
        etDiscountPercentage = findViewById(R.id.etDiscountPercentage);
        spinBannerColor = findViewById(R.id.spinBannerColor);
        spinRedirectPage = findViewById(R.id.spinRedirectPage);
        btnSave = findViewById(R.id.btnSave);
        btnBack = findViewById(R.id.btnBack);

        // Preview views
        cardImagePreview = findViewById(R.id.cardImagePreview);
        ivUrlPreview = findViewById(R.id.ivUrlPreview);
        tvPreviewTitle = findViewById(R.id.tvPreviewTitle);
        tvPreviewSubtitle = findViewById(R.id.tvPreviewSubtitle);
        tvPreviewStatus = findViewById(R.id.tvPreviewStatus);

        // Products Section views
        tvProductsSectionTitle = findViewById(R.id.tvProductsSectionTitle);
        btnAddProducts = findViewById(R.id.btnAddProducts);
        cardEmptyProducts = findViewById(R.id.cardEmptyProducts);
        rvSelectedProducts = findViewById(R.id.rvSelectedProducts);

        btnBack.setOnClickListener(v -> finish());

        // Setup Dropdowns
        String[] colors = new String[]{"Red", "Purple", "Blue", "Green", "Orange", "Pink", "Teal", "Indigo", "Dark"};
        spinBannerColor.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, colors));

        String[] redirects = new String[]{"All Products", "Flash Sale Page"};
        spinRedirectPage.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, redirects));

        setupLivePreviewListeners();
        setupProductsSection();

        loadAllAvailableProducts();
        loadCurrentConfig();

        btnPickTime.setOnClickListener(v -> showDateTimePicker());
        btnSave.setOnClickListener(v -> saveConfig());
    }

    private void setupProductsSection() {
        rvSelectedProducts.setLayoutManager(new LinearLayoutManager(this));
        selectedAdapter = new SelectedProductsAdapter(this, selectedProducts, this::onRemoveProduct);
        rvSelectedProducts.setAdapter(selectedAdapter);

        btnAddProducts.setOnClickListener(v -> showProductSelectionDialog());
    }

    private void setupLivePreviewListeners() {
        etBannerUrl.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                updateImagePreview(s.toString().trim());
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        etSaleTitle.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String t = s.toString().trim();
                tvPreviewTitle.setText(t.isEmpty() ? "⚡ FLASH SALE" : t);
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        etSaleSubtitle.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String sub = s.toString().trim();
                tvPreviewSubtitle.setText(sub.isEmpty() ? "Header Live Preview" : sub);
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        spinBannerColor.setOnItemClickListener((parent, view, position, id) -> {
            String selectedColor = (String) parent.getItemAtPosition(position);
            applyPreviewThemeColor(selectedColor);
        });
    }

    private void updateImagePreview(String url) {
        if (url == null || url.trim().isEmpty()) {
            cardImagePreview.setVisibility(View.GONE);
            if (ivUrlPreview != null) {
                ivUrlPreview.setImageDrawable(null);
            }
            return;
        }

        cardImagePreview.setVisibility(View.VISIBLE);
        String currentTitle = etSaleTitle.getText().toString().trim();
        String currentSubtitle = etSaleSubtitle.getText().toString().trim();
        tvPreviewTitle.setText(currentTitle.isEmpty() ? "⚡ FLASH SALE" : currentTitle);
        tvPreviewSubtitle.setText(currentSubtitle.isEmpty() ? "Header Live Preview" : currentSubtitle);

        applyPreviewThemeColor(spinBannerColor.getText().toString().trim());

        tvPreviewStatus.setText("Loading...");
        tvPreviewStatus.setTextColor(0xFFFFFFFF);

        Glide.with(this)
            .load(url.trim())
            .centerCrop()
            .listener(new RequestListener<Drawable>() {
                @Override
                public boolean onLoadFailed(@Nullable GlideException e, Object model, Target<Drawable> target, boolean isFirstResource) {
                    tvPreviewStatus.setText("⚠ Invalid Link");
                    tvPreviewStatus.setTextColor(0xFFFF6B6B);
                    return false;
                }

                @Override
                public boolean onResourceReady(Drawable resource, Object model, Target<Drawable> target, DataSource dataSource, boolean isFirstResource) {
                    tvPreviewStatus.setText("✓ Valid Preview");
                    tvPreviewStatus.setTextColor(0xFF4ADE80);
                    return false;
                }
            })
            .into(ivUrlPreview);
    }

    private void applyPreviewThemeColor(String colorStyle) {
        int[] colors;
        String color = colorStyle != null ? colorStyle.toLowerCase() : "green";
        switch (color) {
            case "purple":
                colors = new int[]{0xFF8B5CF6, 0xFF6D28D9};
                break;
            case "blue":
                colors = new int[]{0xFF3B82F6, 0xFF1D4ED8};
                break;
            case "green":
                colors = new int[]{0xFF10B981, 0xFF047857};
                break;
            case "orange":
                colors = new int[]{0xFFF97316, 0xFFC2410C};
                break;
            case "pink":
                colors = new int[]{0xFFEC4899, 0xFFBE185D};
                break;
            case "teal":
                colors = new int[]{0xFF14B8A6, 0xFF0F766E};
                break;
            case "indigo":
                colors = new int[]{0xFF6366F1, 0xFF4338CA};
                break;
            case "dark":
                colors = new int[]{0xFF1F2937, 0xFF111827};
                break;
            default:
                colors = new int[]{0xFFEF4444, 0xFF991B1B};
                break;
        }

        GradientDrawable gradient = new GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            colors
        );
        gradient.setCornerRadius(getResources().getDisplayMetrics().density * 16f);
        if (ivUrlPreview != null) {
            ivUrlPreview.setBackground(gradient);
        }
    }

    private void loadAllAvailableProducts() {
        db.collection("products").get().addOnSuccessListener(snapshot -> {
            allAvailableProducts.clear();
            if (snapshot != null && !snapshot.isEmpty()) {
                for (DocumentSnapshot doc : snapshot.getDocuments()) {
                    Inventory item = parseInventoryDoc(doc);
                    if (item != null) {
                        allAvailableProducts.add(item);
                    }
                }
            }

            // Also check inventory collection for backward compatibility
            db.collection("inventory").get().addOnSuccessListener(invSnapshot -> {
                if (invSnapshot != null && !invSnapshot.isEmpty()) {
                    for (DocumentSnapshot doc : invSnapshot.getDocuments()) {
                        String id = doc.getId();
                        boolean exists = false;
                        for (Inventory p : allAvailableProducts) {
                            if (id.equals(p.getProductId())) {
                                exists = true;
                                break;
                            }
                        }
                        if (!exists) {
                            Inventory item = parseInventoryDoc(doc);
                            if (item != null) {
                                allAvailableProducts.add(item);
                            }
                        }
                    }
                }
                updateSelectedProductsList();
            }).addOnFailureListener(e -> updateSelectedProductsList());
        }).addOnFailureListener(e -> {
            db.collection("inventory").get().addOnSuccessListener(invSnapshot -> {
                allAvailableProducts.clear();
                if (invSnapshot != null && !invSnapshot.isEmpty()) {
                    for (DocumentSnapshot doc : invSnapshot.getDocuments()) {
                        Inventory item = parseInventoryDoc(doc);
                        if (item != null) {
                            allAvailableProducts.add(item);
                        }
                    }
                }
                updateSelectedProductsList();
            });
        });
    }

    private Inventory parseInventoryDoc(DocumentSnapshot doc) {
        if (doc == null || !doc.exists()) return null;
        try {
            String id = doc.getString("productId");
            if (id == null || id.trim().isEmpty()) id = doc.getId();

            String name = doc.getString("productName");
            if (name == null || name.trim().isEmpty()) name = doc.getString("name");
            if (name == null || name.trim().isEmpty()) name = "Product #" + id;

            String category = doc.getString("category");
            if (category == null || category.trim().isEmpty()) category = "Produce";

            String desc = doc.getString("description");
            if (desc == null) desc = "";

            Double price = doc.getDouble("unitPrice");
            if (price == null || price <= 0) price = doc.getDouble("price");
            if (price == null) price = 0.0;

            Long stock = doc.getLong("stockQuantity");
            if (stock == null) stock = doc.getLong("stock");
            int stockQty = stock != null ? stock.intValue() : 10;

            String img = doc.getString("customImageUrl");
            if (img == null || img.trim().isEmpty()) img = doc.getString("imageUrl");
            if (img == null || img.trim().isEmpty()) img = doc.getString("imageName");

            String unit = doc.getString("unit");
            if (unit == null || unit.trim().isEmpty()) unit = "1 kg";

            String brand = doc.getString("brand");
            if (brand == null) brand = "";

            Boolean active = doc.getBoolean("isActive");
            if (active == null) active = doc.getBoolean("inStock");
            if (active == null) active = true;

            return new Inventory(id, name, category, desc, price, stockQty, "", active, System.currentTimeMillis(), img != null ? img : "", unit, brand);
        } catch (Exception e) {
            return null;
        }
    }

    private void updateSelectedProductsList() {
        selectedProducts.clear();
        for (String id : selectedProductIds) {
            for (Inventory item : allAvailableProducts) {
                if (id.equals(item.getProductId())) {
                    selectedProducts.add(item);
                    break;
                }
            }
        }

        if (tvProductsSectionTitle != null) {
            tvProductsSectionTitle.setText("Flash Sale Products (" + selectedProducts.size() + ")");
        }

        if (selectedProducts.isEmpty()) {
            if (cardEmptyProducts != null) cardEmptyProducts.setVisibility(View.VISIBLE);
            if (rvSelectedProducts != null) rvSelectedProducts.setVisibility(View.GONE);
        } else {
            if (cardEmptyProducts != null) cardEmptyProducts.setVisibility(View.GONE);
            if (rvSelectedProducts != null) rvSelectedProducts.setVisibility(View.VISIBLE);
        }

        if (selectedAdapter != null) {
            selectedAdapter.notifyDataSetChanged();
        }
    }

    private void onRemoveProduct(String productId) {
        if (productId != null) {
            selectedProductIds.remove(productId);
            updateSelectedProductsList();
            Toast.makeText(this, "Product removed from Flash Sale", Toast.LENGTH_SHORT).show();
        }
    }

    private void showProductSelectionDialog() {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_select_flash_sale_products, null);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(dialogView)
                .setCancelable(true)
                .create();

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(android.graphics.Color.TRANSPARENT));
        }

        TextView tvSelectCount = dialogView.findViewById(R.id.tvSelectCount);
        ImageButton btnCloseDialog = dialogView.findViewById(R.id.btnCloseDialog);
        EditText etSearchProducts = dialogView.findViewById(R.id.etSearchProducts);
        TextView btnSelectAll = dialogView.findViewById(R.id.btnSelectAll);
        TextView btnClearAll = dialogView.findViewById(R.id.btnClearAll);
        ProgressBar pbLoadingProducts = dialogView.findViewById(R.id.pbLoadingProducts);
        RecyclerView rvAvailableProducts = dialogView.findViewById(R.id.rvAvailableProducts);
        MaterialButton btnCancelSelection = dialogView.findViewById(R.id.btnCancelSelection);
        MaterialButton btnConfirmSelection = dialogView.findViewById(R.id.btnConfirmSelection);

        final Set<String> tempCheckedIds = new HashSet<>(selectedProductIds);
        final List<Inventory> filteredDialogList = new ArrayList<>(allAvailableProducts);

        Runnable updateCountLabel = () -> {
            if (tvSelectCount != null) {
                tvSelectCount.setText(tempCheckedIds.size() + " selected");
            }
        };
        updateCountLabel.run();

        rvAvailableProducts.setLayoutManager(new LinearLayoutManager(this));
        ProductSelectionDialogAdapter dialogAdapter = new ProductSelectionDialogAdapter(
                this,
                filteredDialogList,
                tempCheckedIds,
                updateCountLabel
        );
        rvAvailableProducts.setAdapter(dialogAdapter);

        // Search text watcher
        etSearchProducts.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String query = s.toString().trim().toLowerCase();
                filteredDialogList.clear();
                if (query.isEmpty()) {
                    filteredDialogList.addAll(allAvailableProducts);
                } else {
                    for (Inventory item : allAvailableProducts) {
                        String name = item.getProductName() != null ? item.getProductName().toLowerCase() : "";
                        String category = item.getCategory() != null ? item.getCategory().toLowerCase() : "";
                        if (name.contains(query) || category.contains(query)) {
                            filteredDialogList.add(item);
                        }
                    }
                }
                dialogAdapter.notifyDataSetChanged();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        btnSelectAll.setOnClickListener(v -> {
            for (Inventory item : filteredDialogList) {
                if (item.getProductId() != null) {
                    tempCheckedIds.add(item.getProductId());
                }
            }
            dialogAdapter.notifyDataSetChanged();
            updateCountLabel.run();
        });

        btnClearAll.setOnClickListener(v -> {
            tempCheckedIds.clear();
            dialogAdapter.notifyDataSetChanged();
            updateCountLabel.run();
        });

        btnCloseDialog.setOnClickListener(v -> dialog.dismiss());
        btnCancelSelection.setOnClickListener(v -> dialog.dismiss());

        btnConfirmSelection.setOnClickListener(v -> {
            selectedProductIds.clear();
            selectedProductIds.addAll(tempCheckedIds);
            updateSelectedProductsList();
            dialog.dismiss();
            Toast.makeText(this, selectedProductIds.size() + " products selected for Flash Sale", Toast.LENGTH_SHORT).show();
        });

        dialog.show();
    }

    private void loadCurrentConfig() {
        db.collection("appConfig").document("flashSale").get()
            .addOnSuccessListener(documentSnapshot -> {
                if (documentSnapshot.exists()) {
                    Boolean isVisible = documentSnapshot.getBoolean("isVisible");
                    Long timerEndMillis = documentSnapshot.getLong("timerEndMillis");
                    String title = documentSnapshot.getString("title");
                    String subtitle = documentSnapshot.getString("subtitle");
                    String bannerUrl = documentSnapshot.getString("bannerUrl");
                    Long discountPercentage = documentSnapshot.getLong("discountPercentage");
                    String bannerColor = documentSnapshot.getString("bannerColor");
                    String redirectPage = documentSnapshot.getString("redirectPage");

                    if (isVisible != null) {
                        switchVisibility.setChecked(isVisible);
                    }
                    if (timerEndMillis != null) {
                        selectedTimeMillis = timerEndMillis;
                        updateTimeTextView();
                    }
                    if (title != null) etSaleTitle.setText(title);
                    if (subtitle != null) etSaleSubtitle.setText(subtitle);
                    if (discountPercentage != null) etDiscountPercentage.setText(String.valueOf(discountPercentage));
                    if (bannerColor != null) {
                        spinBannerColor.setText(bannerColor, false);
                        applyPreviewThemeColor(bannerColor);
                    }
                    if (bannerUrl != null && !bannerUrl.trim().isEmpty()) {
                        etBannerUrl.setText(bannerUrl);
                        updateImagePreview(bannerUrl);
                    }
                    if (redirectPage != null) spinRedirectPage.setText(redirectPage, false);

                    // Load saved product IDs for flash sale
                    List<String> pIds = (List<String>) documentSnapshot.get("productIds");
                    if (pIds == null) {
                        pIds = (List<String>) documentSnapshot.get("flashSaleProductIds");
                    }
                    selectedProductIds.clear();
                    if (pIds != null) {
                        selectedProductIds.addAll(pIds);
                    }
                    updateSelectedProductsList();
                }
            })
            .addOnFailureListener(e -> Toast.makeText(this, "Failed to load config", Toast.LENGTH_SHORT).show());
    }

    private void showDateTimePicker() {
        Calendar calendar = Calendar.getInstance();
        if (selectedTimeMillis != 0) {
            calendar.setTimeInMillis(selectedTimeMillis);
        }

        new DatePickerDialog(this, (view, year, month, dayOfMonth) -> {
            calendar.set(Calendar.YEAR, year);
            calendar.set(Calendar.MONTH, month);
            calendar.set(Calendar.DAY_OF_MONTH, dayOfMonth);

            new TimePickerDialog(this, (timeView, hourOfDay, minute) -> {
                calendar.set(Calendar.HOUR_OF_DAY, hourOfDay);
                calendar.set(Calendar.MINUTE, minute);
                calendar.set(Calendar.SECOND, 0);

                selectedTimeMillis = calendar.getTimeInMillis();
                updateTimeTextView();

            }, calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE), false).show();

        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void updateTimeTextView() {
        if (selectedTimeMillis == 0) return;
        SimpleDateFormat sdf = new SimpleDateFormat("MMM dd, yyyy  hh:mm a", Locale.getDefault());
        tvSelectedTime.setText(sdf.format(selectedTimeMillis));
    }

    private void saveConfig() {
        boolean isVisible = switchVisibility.isChecked();
        if (isVisible && selectedTimeMillis <= System.currentTimeMillis()) {
            // Default to 24 hours from now if no valid time is selected but visibility is ON
            selectedTimeMillis = System.currentTimeMillis() + (24L * 60L * 60L * 1000L);
        }
        String title = etSaleTitle.getText().toString().trim();
        String subtitle = etSaleSubtitle.getText().toString().trim();
        String bannerUrl = etBannerUrl.getText().toString().trim();
        String bannerColor = spinBannerColor.getText().toString().trim();
        String redirectPage = spinRedirectPage.getText().toString().trim();
        
        long discountPercentage = 0;
        try {
            discountPercentage = Long.parseLong(etDiscountPercentage.getText().toString().trim());
        } catch (NumberFormatException ignored) {}

        Map<String, Object> config = new HashMap<>();
        config.put("isVisible", isVisible);
        config.put("timerEndMillis", selectedTimeMillis);
        config.put("title", title);
        config.put("subtitle", subtitle);
        config.put("bannerUrl", bannerUrl);
        config.put("bannerColor", bannerColor);
        config.put("redirectPage", redirectPage);
        config.put("discountPercentage", discountPercentage);
        config.put("productIds", new ArrayList<>(selectedProductIds));
        config.put("flashSaleProductIds", new ArrayList<>(selectedProductIds));

        btnSave.setEnabled(false);
        btnSave.setText("Saving...");

        db.collection("appConfig").document("flashSale")
            .set(config)
            .addOnSuccessListener(aVoid -> {
                Toast.makeText(this, "Flash Sale Configuration & Products Saved!", Toast.LENGTH_SHORT).show();
                btnSave.setEnabled(true);
                btnSave.setText("Save Configuration");
            })
            .addOnFailureListener(e -> {
                Toast.makeText(this, "Error saving config", Toast.LENGTH_SHORT).show();
                btnSave.setEnabled(true);
                btnSave.setText("Save Configuration");
            });
    }

    // Adapters

    public interface OnProductRemoveListener {
        void onRemove(String productId);
    }

    private static class SelectedProductsAdapter extends RecyclerView.Adapter<SelectedProductsAdapter.ViewHolder> {

        private final Context context;
        private final List<Inventory> products;
        private final OnProductRemoveListener removeListener;

        public SelectedProductsAdapter(Context context, List<Inventory> products, OnProductRemoveListener removeListener) {
            this.context = context;
            this.products = products;
            this.removeListener = removeListener;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_flash_sale_selected_product, parent, false);
            return new ViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            Inventory item = products.get(position);

            holder.tvProductName.setText(item.getProductName());

            String unit = item.getUnit() != null && !item.getUnit().isEmpty() ? item.getUnit() : "unit";
            String cat = item.getCategory() != null && !item.getCategory().isEmpty() ? item.getCategory() : "Produce";
            holder.tvProductDetails.setText(String.format(Locale.getDefault(), "₹%.0f/%s • %s", item.getUnitPrice(), unit, cat));

            ImageUtils.loadProductImage(context, item.getCustomImageUrl(), holder.ivProductImage);

            holder.btnRemoveProduct.setOnClickListener(v -> {
                if (removeListener != null) {
                    removeListener.onRemove(item.getProductId());
                }
            });
        }

        @Override
        public int getItemCount() {
            return products != null ? products.size() : 0;
        }

        static class ViewHolder extends RecyclerView.ViewHolder {
            ImageView ivProductImage;
            TextView tvProductName;
            TextView tvProductDetails;
            ImageButton btnRemoveProduct;

            public ViewHolder(@NonNull View itemView) {
                super(itemView);
                ivProductImage = itemView.findViewById(R.id.ivProductImage);
                tvProductName = itemView.findViewById(R.id.tvProductName);
                tvProductDetails = itemView.findViewById(R.id.tvProductDetails);
                btnRemoveProduct = itemView.findViewById(R.id.btnRemoveProduct);
            }
        }
    }

    private static class ProductSelectionDialogAdapter extends RecyclerView.Adapter<ProductSelectionDialogAdapter.ViewHolder> {

        private final Context context;
        private final List<Inventory> products;
        private final Set<String> checkedIds;
        private final Runnable onToggleCallback;

        public ProductSelectionDialogAdapter(Context context, List<Inventory> products, Set<String> checkedIds, Runnable onToggleCallback) {
            this.context = context;
            this.products = products;
            this.checkedIds = checkedIds;
            this.onToggleCallback = onToggleCallback;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_product_select_row, parent, false);
            return new ViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            Inventory item = products.get(position);
            String pId = item.getProductId();

            holder.tvProductName.setText(item.getProductName());

            String unit = item.getUnit() != null && !item.getUnit().isEmpty() ? item.getUnit() : "unit";
            String cat = item.getCategory() != null && !item.getCategory().isEmpty() ? item.getCategory() : "Produce";
            holder.tvProductDetails.setText(String.format(Locale.getDefault(), "₹%.0f/%s • %s", item.getUnitPrice(), unit, cat));

            ImageUtils.loadProductImage(context, item.getCustomImageUrl(), holder.ivProductImage);

            boolean isChecked = checkedIds.contains(pId);
            holder.cbSelectProduct.setChecked(isChecked);

            holder.itemView.setOnClickListener(v -> {
                if (checkedIds.contains(pId)) {
                    checkedIds.remove(pId);
                    holder.cbSelectProduct.setChecked(false);
                } else {
                    checkedIds.add(pId);
                    holder.cbSelectProduct.setChecked(true);
                }
                if (onToggleCallback != null) {
                    onToggleCallback.run();
                }
            });
        }

        @Override
        public int getItemCount() {
            return products != null ? products.size() : 0;
        }

        static class ViewHolder extends RecyclerView.ViewHolder {
            MaterialCheckBox cbSelectProduct;
            ImageView ivProductImage;
            TextView tvProductName;
            TextView tvProductDetails;

            public ViewHolder(@NonNull View itemView) {
                super(itemView);
                cbSelectProduct = itemView.findViewById(R.id.cbSelectProduct);
                ivProductImage = itemView.findViewById(R.id.ivProductImage);
                tvProductName = itemView.findViewById(R.id.tvProductName);
                tvProductDetails = itemView.findViewById(R.id.tvProductDetails);
            }
        }
    }
}

