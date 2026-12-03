package com.example.freshcart.activities;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.example.freshcart.R;
import com.example.freshcart.adapters.RecommendedAdapter;
import com.example.freshcart.firebase.ProductRepository;
import com.example.freshcart.firebase.UserRepository;
import com.example.freshcart.models.Product;
import com.example.freshcart.utils.CartManager;
import com.example.freshcart.utils.WishlistManager;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;

import java.util.ArrayList;
import java.util.List;

public class ProductDetailsActivity extends AppCompatActivity implements RecommendedAdapter.RecommendedInteractionListener {

    private ImageView imgDetailsProduct;
    private TextView txtDetailsAvailableQty, txtDetailsProductName, txtDetailsPrice, txtDetailsUnit, txtDetailsDescription, txtBottomDetailsPrice;
    private View btnDetailsBackCard, btnDetailsShare;
    private MaterialButton btnDetailsAddToCart;
    private MaterialButton btnDetailsBuyNow;
    private RecyclerView rvRecommendedProducts;

    private Product product;
    private List<Product> recommendedList = new ArrayList<>();
    private RecommendedAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_product_details);

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            );
        }

        retrieveProductData();
        CartManager.addToRecentlyViewed(product);

        initializeViews();
        bindProductData();
        setupRecommendedList();
        setupRecommendedRecycler();
        setupListeners();
    }

    private com.google.firebase.firestore.ListenerRegistration cartBadgeListener;

    @Override
    protected void onResume() {
        super.onResume();
        if (cartBadgeListener == null) {
            cartBadgeListener = com.example.freshcart.utils.FirebaseCartManager.setupCartBadge(this, R.id.tvDetailsCartBadge);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (cartBadgeListener != null) {
            cartBadgeListener.remove();
        }
    }

    private void retrieveProductData() {
        Intent intent = getIntent();
        if (intent != null) {
            product = (Product) intent.getSerializableExtra("product");
        }
        
        if (product == null) {
            product = new Product("1", "Fresh Apple", 120.0, "kg", "apple", true);
        }
    }

    private void initializeViews() {
        imgDetailsProduct = findViewById(R.id.imgDetailsProduct);
        txtDetailsAvailableQty = findViewById(R.id.txtDetailsAvailableQty);
        txtDetailsProductName = findViewById(R.id.txtDetailsProductName);
        txtDetailsPrice = findViewById(R.id.txtDetailsPrice);
        txtDetailsUnit = findViewById(R.id.txtDetailsUnit);
        txtDetailsDescription = findViewById(R.id.txtDetailsDescription);
        txtBottomDetailsPrice = findViewById(R.id.txtBottomDetailsPrice);
        btnDetailsBackCard = findViewById(R.id.btnDetailsBack);
        // btnDetailsShare = findViewById(R.id.btnDetailsShare);
        btnDetailsAddToCart = findViewById(R.id.btnDetailsAddToCart);
        btnDetailsBuyNow = findViewById(R.id.btnDetailsBuyNow);
        rvRecommendedProducts = findViewById(R.id.rvRecommendedProducts);

        View btnTopCart = findViewById(R.id.btnDetailsTopCart);
        if (btnTopCart != null) {
            btnTopCart.setOnClickListener(v -> com.example.freshcart.utils.NavigationUtils.openCartTab(this));
        }
    }

    private void bindProductData() {
        txtDetailsProductName.setText(product.getName());
        txtDetailsPrice.setText(com.example.freshcart.utils.CurrencyUtils.INSTANCE.formatRupee(product.getPrice()));
        txtDetailsUnit.setText("/ " + (product.getUnit() != null ? product.getUnit() : "unit"));
        txtBottomDetailsPrice.setText(com.example.freshcart.utils.CurrencyUtils.INSTANCE.formatRupee(product.getPrice()));

        if (product.isInStock()) {
            int stock = product.getStockQuantity();
            if (stock <= 5 && stock > 0) {
                if (txtDetailsAvailableQty != null) {
                    txtDetailsAvailableQty.setText("⚠️ Hurry! Only " + stock + " units left in stock");
                    txtDetailsAvailableQty.setTextColor(0xFFD97706);
                    txtDetailsAvailableQty.setVisibility(View.VISIBLE);
                }
            } else {
                if (txtDetailsAvailableQty != null) {
                    txtDetailsAvailableQty.setText("✓ " + stock + " units available in stock");
                    txtDetailsAvailableQty.setTextColor(getResources().getColor(android.R.color.holo_green_dark));
                    txtDetailsAvailableQty.setVisibility(View.VISIBLE);
                }
            }
            btnDetailsAddToCart.setEnabled(true);
            btnDetailsAddToCart.setAlpha(1.0f);
            if (btnDetailsBuyNow != null) {
                btnDetailsBuyNow.setEnabled(true);
                btnDetailsBuyNow.setAlpha(1.0f);
            }
        } else {
            if (txtDetailsAvailableQty != null) {
                txtDetailsAvailableQty.setText("✕ Currently out of stock (0 available)");
                txtDetailsAvailableQty.setTextColor(0xFFEF4444);
                txtDetailsAvailableQty.setVisibility(View.VISIBLE);
            }
            btnDetailsAddToCart.setEnabled(false);
            btnDetailsAddToCart.setAlpha(0.4f);
            if (btnDetailsBuyNow != null) {
                btnDetailsBuyNow.setEnabled(false);
                btnDetailsBuyNow.setAlpha(0.4f);
            }
        }

        if (product.getDescription() != null && !product.getDescription().isEmpty()) {
            txtDetailsDescription.setText(product.getDescription());
        } else {
            txtDetailsDescription.setText("Selected premium " + product.getName().toLowerCase() + " sourced directly from certified organic farms. Packed fresh under strict hygienic conditions. Ideal for standard household consumption, rich in essential nutrients and fiber.");
        }

        String imageUrl = product.getImageUrl();
        if (imageUrl != null && !imageUrl.isEmpty()) {
            Glide.with(this)
                    .load(imageUrl)
                    .placeholder(R.drawable.apple)
                    .error(R.drawable.apple)
                    .fitCenter()
                    .into(imgDetailsProduct);
        } else {
            String imgName = product.getImageName();
            if (imgName != null && !imgName.isEmpty()) {
                int resId = getResources().getIdentifier(imgName, "drawable", getPackageName());
                if (resId != 0) {
                    imgDetailsProduct.setImageResource(resId);
                } else {
                    imgDetailsProduct.setImageResource(R.drawable.apple);
                }
            } else {
                imgDetailsProduct.setImageResource(R.drawable.apple);
            }
        }
    }

    private void setupRecommendedList() {
        ProductRepository.fetchAllProducts(products -> {
            recommendedList.clear();
            if (products != null) {
                for (Product p : products) {
                    if (product == null || !p.getId().equals(product.getId())) {
                        recommendedList.add(p);
                    }
                }
            }
            if (adapter != null) {
                adapter.notifyDataSetChanged();
            }
        });
    }

    private void setupRecommendedRecycler() {
        rvRecommendedProducts.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        adapter = new RecommendedAdapter(recommendedList, this);
        rvRecommendedProducts.setAdapter(adapter);
    }

    private void setupListeners() {
        btnDetailsBackCard.setOnClickListener(v -> finish());
        
        // btnDetailsShare.setOnClickListener(v -> 
        //     Toast.makeText(this, "Product link copied to clipboard!", Toast.LENGTH_SHORT).show()
        // );

        btnDetailsAddToCart.setOnClickListener(v -> {
            if (product.isInStock()) {
                CartManager.addToCart(this, product);
                Toast.makeText(this, product.getName() + " added to cart!", Toast.LENGTH_SHORT).show();
            }
        });

        if (btnDetailsBuyNow != null) {
            btnDetailsBuyNow.setOnClickListener(v -> {
                if (product.isInStock()) {
                    double price = product.getPrice() > 0 ? product.getPrice() : product.getUnitPrice();
                    double deliveryFee = price >= 299.0 ? 0.0 : 30.0;
                    Intent intent = new Intent(this, com.example.freshcart.ui.cart.KotlinCheckoutActivity.class);
                    intent.putExtra("isDirectBuy", true);
                    intent.putExtra("directProduct", product);
                    intent.putExtra("directProductId", product.getProductId() != null ? product.getProductId() : product.getId());
                    intent.putExtra("directProductName", product.getName());
                    intent.putExtra("directUnitPrice", price);
                    intent.putExtra("directUnit", product.getUnit() != null ? product.getUnit() : "unit");
                    intent.putExtra("directImageUrl", product.getImageUrl());
                    intent.putExtra("directVendorId", product.getVendorId() != null ? product.getVendorId() : "");
                    intent.putExtra("directQuantity", 1);
                    intent.putExtra("subtotal", price);
                    intent.putExtra("delivery", deliveryFee);
                    intent.putExtra("discount", 0.0);
                    intent.putExtra("total", price + deliveryFee);
                    startActivity(intent);
                } else {
                    Toast.makeText(this, "Sorry, this item is out of stock!", Toast.LENGTH_SHORT).show();
                }
            });
        }
    }

    @Override
    public void onProductClick(Product selectedProduct) {
        CartManager.addToRecentlyViewed(selectedProduct);

        Intent intent = new Intent(this, ProductDetailsActivity.class);
        intent.putExtra("product", selectedProduct);
        startActivity(intent);
        finish();
    }

    @Override
    public void onAddClick(Product selectedProduct) {
        CartManager.addToCart(this, selectedProduct);
        Toast.makeText(this, selectedProduct.getName() + " added to cart!", Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onWishlistClick(Product selectedProduct) {
        if (selectedProduct == null) return;
        String productId = selectedProduct.getProductId() != null ? selectedProduct.getProductId() : selectedProduct.getId();
        if (productId == null || productId.isEmpty()) return;

        boolean willBeWishlisted = !WishlistManager.isWishlisted(this, productId);
        WishlistManager.toggleWishlist(this, productId);

        if (willBeWishlisted) {
            Toast.makeText(this, selectedProduct.getName() + " added to wishlist!", Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, "Removed from wishlist", Toast.LENGTH_SHORT).show();
        }
    }
}
