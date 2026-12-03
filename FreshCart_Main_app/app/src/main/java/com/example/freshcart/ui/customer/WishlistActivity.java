package com.example.freshcart.ui.customer;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.freshcart.R;
import com.example.freshcart.adapters.CatalogAdapter;
import com.example.freshcart.firebase.ProductRepository;
import com.example.freshcart.models.Product;
import com.example.freshcart.ui.catalog.KotlinCatalogActivity;
import com.example.freshcart.ui.catalog.KotlinProductDetailsActivity;
import com.example.freshcart.utils.CartManager;
import com.example.freshcart.utils.NavigationUtils;
import com.example.freshcart.utils.WindowUtils;
import com.example.freshcart.utils.WishlistManager;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.List;
import kotlin.Unit;
import kotlin.jvm.functions.Function0;

public class WishlistActivity extends AppCompatActivity implements CatalogAdapter.CatalogInteractionListener {

    private RecyclerView rvWishlist;
    private View layoutEmptyWishlist;
    private View layoutWishlistContent;
    private TextView txtWishlistCount;
    private ProgressBar progressBar;
    private CatalogAdapter adapter;

    private final List<Product> allAvailableProducts = new ArrayList<>();
    private final List<Product> wishlistProducts = new ArrayList<>();
    private final List<String> wishlistIds = new ArrayList<>();

    private ListenerRegistration liveProductsListener;
    private Function0<Unit> wishlistUpdateListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_wishlist);

        WindowUtils.setLightStatusBar(this);

        // Header Navigation
        findViewById(R.id.btnWishlistBack).setOnClickListener(v -> finish());
        View btnHeaderCart = findViewById(R.id.btnHeaderCart);
        if (btnHeaderCart != null) {
            btnHeaderCart.setOnClickListener(v -> NavigationUtils.openCartTab(this));
        }

        rvWishlist = findViewById(R.id.rvWishlist);
        layoutEmptyWishlist = findViewById(R.id.layoutEmptyWishlist);
        layoutWishlistContent = findViewById(R.id.layoutWishlistContent);
        txtWishlistCount = findViewById(R.id.txtWishlistCount);
        progressBar = findViewById(R.id.wishlistProgressBar);

        GridLayoutManager glm = new GridLayoutManager(this, 2);
        rvWishlist.setLayoutManager(glm);
        rvWishlist.setHasFixedSize(true);
        rvWishlist.setItemViewCacheSize(20);

        adapter = new CatalogAdapter(wishlistProducts, this);
        rvWishlist.setAdapter(adapter);

        View btnExplore = findViewById(R.id.btnExploreWishlistProducts);
        if (btnExplore != null) {
            btnExplore.setOnClickListener(v -> {
                Intent intent = new Intent(this, KotlinCatalogActivity.class);
                startActivity(intent);
                finish();
            });
        }

        WishlistManager.init(this);
        wishlistIds.clear();
        wishlistIds.addAll(WishlistManager.getWishlistIds(this));
        adapter.setWishlistProductIds(wishlistIds);

        wishlistUpdateListener = () -> {
            runOnUiThread(this::onWishlistDataChanged);
            return Unit.INSTANCE;
        };
        WishlistManager.addListener(wishlistUpdateListener);

        if (progressBar != null) progressBar.setVisibility(View.VISIBLE);

        listenToLiveProducts();
    }

    @Override
    protected void onResume() {
        super.onResume();
        onWishlistDataChanged();
    }

    private void onWishlistDataChanged() {
        wishlistIds.clear();
        wishlistIds.addAll(WishlistManager.getWishlistIds(this));
        filterWishlistProducts();
    }

    private void listenToLiveProducts() {
        if (liveProductsListener != null) {
            liveProductsListener.remove();
        }

        liveProductsListener = ProductRepository.listenToLiveProducts(products -> {
            allAvailableProducts.clear();
            if (products != null && !products.isEmpty()) {
                allAvailableProducts.addAll(products);
            } else {
                loadLocalFallback();
            }
            filterWishlistProducts();
        });
    }

    private void loadLocalFallback() {
        try (com.example.freshcart.database.DatabaseHelper dbHelper = new com.example.freshcart.database.DatabaseHelper(this);
             android.database.Cursor cursor = dbHelper.getAllProducts()) {
            if (cursor != null) {
                while (cursor.moveToNext()) {
                    String id = String.valueOf(cursor.getInt(cursor.getColumnIndexOrThrow(com.example.freshcart.database.DatabaseHelper.COLUMN_ID)));
                    String name = cursor.getString(cursor.getColumnIndexOrThrow(com.example.freshcart.database.DatabaseHelper.COLUMN_NAME));
                    double price = cursor.getDouble(cursor.getColumnIndexOrThrow(com.example.freshcart.database.DatabaseHelper.COLUMN_PRICE));
                    String unit = cursor.getString(cursor.getColumnIndexOrThrow(com.example.freshcart.database.DatabaseHelper.COLUMN_UNIT));
                    String image = cursor.getString(cursor.getColumnIndexOrThrow(com.example.freshcart.database.DatabaseHelper.COLUMN_IMAGE));
                    int stock = cursor.getInt(cursor.getColumnIndexOrThrow(com.example.freshcart.database.DatabaseHelper.COLUMN_STOCK));

                    allAvailableProducts.add(new Product(id, name, price, unit, image, stock > 0));
                }
            }
        } catch (Exception ignored) {}
    }

    private void filterWishlistProducts() {
        if (progressBar != null) progressBar.setVisibility(View.GONE);

        wishlistProducts.clear();
        if (!allAvailableProducts.isEmpty() && !wishlistIds.isEmpty()) {
            for (Product product : allAvailableProducts) {
                String pId = product.getProductId() != null ? product.getProductId() : product.getId();
                if (pId != null && (wishlistIds.contains(pId) || (product.getId() != null && wishlistIds.contains(product.getId())) || (product.getProductId() != null && wishlistIds.contains(product.getProductId())))) {
                    wishlistProducts.add(product);
                }
            }
        }
        updateUI();
    }

    private void updateUI() {
        adapter.updateProducts(wishlistProducts, wishlistIds);
        int count = wishlistProducts.size();
        if (txtWishlistCount != null) {
            txtWishlistCount.setText("Saved Items (" + count + ")");
        }

        if (count == 0) {
            layoutEmptyWishlist.setVisibility(View.VISIBLE);
            layoutWishlistContent.setVisibility(View.GONE);
        } else {
            layoutEmptyWishlist.setVisibility(View.GONE);
            layoutWishlistContent.setVisibility(View.VISIBLE);
        }
    }

    @Override
    public void onProductClick(Product product) {
        if (product == null) return;
        CartManager.addToRecentlyViewed(product);
        Intent intent = new Intent(this, KotlinProductDetailsActivity.class);
        intent.putExtra("product", product);
        intent.putExtra("productId", product.getProductId() != null ? product.getProductId() : product.getId());
        startActivity(intent);
    }

    @Override
    public void onAddClick(Product product) {
        if (product == null) return;
        if (!product.isInStock()) {
            Toast.makeText(this, "Sorry, " + product.getName() + " is out of stock!", Toast.LENGTH_SHORT).show();
            return;
        }
        CartManager.addToCart(this, product);
        Toast.makeText(this, product.getName() + " added to cart!", Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onWishlistClick(Product product) {
        if (product == null) return;

        String pId = product.getProductId() != null ? product.getProductId() : product.getId();
        if (pId == null || pId.isEmpty()) return;

        if (product.getProductId() != null) WishlistManager.removeFromWishlist(this, product.getProductId());
        if (product.getId() != null) WishlistManager.removeFromWishlist(this, product.getId());
        WishlistManager.removeFromWishlist(this, pId);

        // Immediate optimistic UI removal
        wishlistProducts.remove(product);
        wishlistIds.remove(pId);
        if (product.getProductId() != null) wishlistIds.remove(product.getProductId());
        if (product.getId() != null) wishlistIds.remove(product.getId());
        updateUI();

        Toast.makeText(this, product.getName() + " removed from wishlist", Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (liveProductsListener != null) {
            liveProductsListener.remove();
        }
        if (wishlistUpdateListener != null) {
            WishlistManager.removeListener(wishlistUpdateListener);
        }
    }
}
