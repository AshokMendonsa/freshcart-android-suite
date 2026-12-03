package com.example.freshcart.ui.home;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.example.freshcart.R;
import com.example.freshcart.adapters.CatalogAdapter;
import com.example.freshcart.firebase.ProductRepository;
import com.example.freshcart.models.Product;
import com.example.freshcart.utils.CartManager;
import com.example.freshcart.utils.WishlistManager;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.List;

public class FlashSaleActivity extends AppCompatActivity {

    private ImageView ivFlashSaleHeader;
    private TextView tvPageTitle;
    private TextView tvPageSubtitle;
    private RecyclerView rvFlashSaleProducts;
    private View layoutFlashSaleEmpty;
    private CatalogAdapter adapter;

    private final List<Product> allProducts = new ArrayList<>();
    private final List<Product> displayedProducts = new ArrayList<>();
    private List<String> configuredProductIds = null;

    private ListenerRegistration configListener;
    private ListenerRegistration productsListener;
    private ListenerRegistration cartBadgeListenerTop;
    private kotlin.jvm.functions.Function0<kotlin.Unit> wishlistCallback;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_flash_sale);

        WishlistManager.init(this);

        ImageView btnBack = findViewById(R.id.btnBack);
        if (btnBack != null) {
            btnBack.setOnClickListener(v -> finish());
        }

        View btnHeaderCart = findViewById(R.id.btnHeaderCart);
        if (btnHeaderCart != null) {
            btnHeaderCart.setOnClickListener(v -> com.example.freshcart.utils.NavigationUtils.openCartTab(this));
        }
        
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            getWindow().getDecorView().setSystemUiVisibility(android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }

        View root = findViewById(android.R.id.content);
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            androidx.core.graphics.Insets systemBars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars());
            View header = findViewById(R.id.layoutHeader);
            if (header != null) {
                float density = getResources().getDisplayMetrics().density;
                int pHoriz = (int)(16 * density);
                int pVert = (int)(12 * density);
                header.setPadding(pHoriz, systemBars.top + pVert, pHoriz, pVert);
            }
            return insets;
        });

        ivFlashSaleHeader = findViewById(R.id.ivFlashSaleHeader);
        tvPageTitle = findViewById(R.id.tvPageTitle);
        tvPageSubtitle = findViewById(R.id.tvPageSubtitle);
        rvFlashSaleProducts = findViewById(R.id.rvFlashSaleProducts);
        layoutFlashSaleEmpty = findViewById(R.id.layoutFlashSaleEmpty);

        View btnBrowseCatalog = findViewById(R.id.btnBrowseCatalog);
        if (btnBrowseCatalog != null) {
            btnBrowseCatalog.setOnClickListener(v -> {
                Intent intent = new Intent(FlashSaleActivity.this, com.example.freshcart.activities.CatalogActivity.class);
                startActivity(intent);
                finish();
            });
        }

        setupRecyclerView();
        setupWishlistListener();
        listenFlashSaleConfig();
        loadFlashSaleProducts();
    }

    private void setupRecyclerView() {
        rvFlashSaleProducts.setLayoutManager(new GridLayoutManager(this, 2));
        rvFlashSaleProducts.setNestedScrollingEnabled(false);
        adapter = new CatalogAdapter(displayedProducts, new CatalogAdapter.CatalogInteractionListener() {
            @Override
            public void onProductClick(Product product) {
                Intent intent = new Intent(FlashSaleActivity.this, com.example.freshcart.ui.catalog.KotlinProductDetailsActivity.class);
                intent.putExtra("product", product);
                startActivity(intent);
            }

            @Override
            public void onAddClick(Product product) {
                CartManager.addToCart(FlashSaleActivity.this, product);
                Toast.makeText(FlashSaleActivity.this, product.getName() + " added to cart!", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onWishlistClick(Product product) {
                if (product == null) return;
                String productId = product.getProductId() != null ? product.getProductId() : product.getId();
                if (productId == null || productId.isEmpty()) return;

                boolean willBeWishlisted = !WishlistManager.isWishlisted(FlashSaleActivity.this, productId);
                WishlistManager.toggleWishlist(FlashSaleActivity.this, productId, null);

                if (adapter != null) {
                    adapter.notifyDataSetChanged();
                }

                if (willBeWishlisted) {
                    Toast.makeText(FlashSaleActivity.this, product.getName() + " added to wishlist!", Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(FlashSaleActivity.this, "Removed from wishlist", Toast.LENGTH_SHORT).show();
                }
            }
        });
        rvFlashSaleProducts.setAdapter(adapter);
    }

    private void setupWishlistListener() {
        wishlistCallback = () -> {
            runOnUiThread(() -> {
                if (adapter != null) {
                    adapter.notifyDataSetChanged();
                }
            });
            return kotlin.Unit.INSTANCE;
        };
        WishlistManager.addListener(wishlistCallback);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (cartBadgeListenerTop == null) {
            cartBadgeListenerTop = com.example.freshcart.utils.FirebaseCartManager.setupCartBadge(this, R.id.tvFlashSaleCartBadge);
        }
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
    }

    private void listenFlashSaleConfig() {
        configListener = FirebaseFirestore.getInstance().collection("appConfig").document("flashSale")
            .addSnapshotListener((documentSnapshot, error) -> {
                if (error != null || documentSnapshot == null || !documentSnapshot.exists()) return;

                String title = documentSnapshot.getString("title");
                String subtitle = documentSnapshot.getString("subtitle");
                String bannerUrl = documentSnapshot.getString("bannerUrl");
                String bannerColor = documentSnapshot.getString("bannerColor");

                if (title != null && !title.trim().isEmpty()) {
                    tvPageTitle.setText(title);
                }
                if (subtitle != null && !subtitle.trim().isEmpty()) {
                    tvPageSubtitle.setText(subtitle);
                }

                // Always apply theme gradient to the header background
                applyHeaderColor(bannerColor);

                if (bannerUrl != null && !bannerUrl.trim().isEmpty()) {
                    Glide.with(this)
                        .load(bannerUrl.trim())
                        .centerCrop()
                        .into(ivFlashSaleHeader);
                } else {
                    if (ivFlashSaleHeader != null) {
                        ivFlashSaleHeader.setImageDrawable(null);
                    }
                }

                // Load product IDs assigned by Admin in Support App
                List<String> productIds = (List<String>) documentSnapshot.get("productIds");
                if (productIds == null) {
                    productIds = (List<String>) documentSnapshot.get("flashSaleProductIds");
                }
                configuredProductIds = productIds;
                filterAndDisplayProducts();
            });
    }

    private void applyHeaderColor(String colorStyle) {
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

        android.graphics.drawable.GradientDrawable gradient = new android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
            colors
        );
        gradient.setCornerRadius(getResources().getDisplayMetrics().density * 24f);
        if (ivFlashSaleHeader != null) {
            ivFlashSaleHeader.setBackground(gradient);
        }
    }

    private void loadFlashSaleProducts() {
        if (productsListener != null) {
            productsListener.remove();
        }
        productsListener = ProductRepository.listenToLiveProducts(products -> {
            allProducts.clear();
            if (products != null) {
                allProducts.addAll(products);
            }
            filterAndDisplayProducts();
        });
    }

    private void filterAndDisplayProducts() {
        displayedProducts.clear();
        if (configuredProductIds != null && !configuredProductIds.isEmpty()) {
            for (String id : configuredProductIds) {
                for (Product p : allProducts) {
                    String pId = p.getProductId() != null ? p.getProductId() : p.getId();
                    if (id != null && id.equals(pId)) {
                        displayedProducts.add(p);
                        break;
                    }
                }
            }
        } else if (configuredProductIds == null) {
            // If no specific product list configured yet in Firestore, show all available products
            displayedProducts.addAll(allProducts);
        }

        if (adapter != null) {
            adapter.updateProducts(displayedProducts);
        }

        if (layoutFlashSaleEmpty != null && rvFlashSaleProducts != null) {
            if (displayedProducts.isEmpty()) {
                layoutFlashSaleEmpty.setVisibility(View.VISIBLE);
                rvFlashSaleProducts.setVisibility(View.GONE);
            } else {
                layoutFlashSaleEmpty.setVisibility(View.GONE);
                rvFlashSaleProducts.setVisibility(View.VISIBLE);
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (wishlistCallback != null) {
            WishlistManager.removeListener(wishlistCallback);
        }
        if (cartBadgeListenerTop != null) {
            cartBadgeListenerTop.remove();
            cartBadgeListenerTop = null;
        }
        if (configListener != null) {
            configListener.remove();
        }
        if (productsListener != null) {
            productsListener.remove();
        }
    }
}

